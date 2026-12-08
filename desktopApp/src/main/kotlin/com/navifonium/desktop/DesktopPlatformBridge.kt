package com.navifonium.desktop

import com.navifonium.shared.cast.UpnpProtocol
import com.navifonium.shared.domain.model.*
import com.navifonium.shared.dsp.DspPipeline64
import com.navifonium.shared.platform.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.BufferedInputStream
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.*
import kotlin.math.log10

/**
 * Full Desktop JVM (macOS / Windows / Linux) platform bridge:
 * - Real-time Java Sound API PCM playback routed through shared 64-bit DspPipeline64
 * - Automatic ffmpeg PCM decoding for FLAC/MP3/OPUS/AAC/HTTP streams (auto-resolves Homebrew/system paths)
 * - UPnP / DLNA SSDP discovery & AVTransport SOAP remote casting
 * - Local ~/Music folder scanner & ~/.navifonium/ persistent storage
 */
class DesktopPlatformBridge : PlatformBridge {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val appDir = File(System.getProperty("user.home"), ".navifonium").apply { mkdirs() }
    private val cacheDir = File(appDir, "offline_cache").apply { mkdirs() }

    private val dspPipeline = DspPipeline64()
    @Volatile private var currentDsp: DspSettings = DspSettings()
    @Volatile private var currentTrack: Track? = null
    @Volatile private var currentUri: String? = null
    @Volatile private var activeSampleRateHz: Int = 44100
    @Volatile private var volumeLevel: Float = 1.0f

    private val isPaused = AtomicBoolean(false)
    private val isStopped = AtomicBoolean(true)
    private val seekRequestMs = AtomicLong(-1L)
    private val playbackSessionId = AtomicLong(0L)

    @Volatile private var playJob: Job? = null
    @Volatile private var activeLine: SourceDataLine? = null
    @Volatile private var activeFfmpegProc: Process? = null
    @Volatile private var onTrackEnded: (() -> Unit)? = null

    private val _playbackState = MutableStateFlow(
        EnginePlaybackState(
            audioOutputType = AudioOutputType.SPEAKER,
            audioOutputName = detectDesktopAudioDevice()
        )
    )
    override val playbackState: StateFlow<EnginePlaybackState> = _playbackState.asStateFlow()

    private val _networkState = MutableStateFlow(NetworkState(isOnline = true, isWifi = true))
    override val networkState: StateFlow<NetworkState> = _networkState.asStateFlow()

    private val _castDevices = MutableStateFlow<List<CastDevice>>(emptyList())
    override val castDevices: StateFlow<List<CastDevice>> = _castDevices.asStateFlow()

    private val _activeCastDevice = MutableStateFlow<CastDevice?>(null)
    override val activeCastDevice: StateFlow<CastDevice?> = _activeCastDevice.asStateFlow()

    private fun detectDesktopAudioDevice(): String {
        val mixer = AudioSystem.getMixerInfo().firstOrNull {
            it.name.contains("Default", true) || it.description.contains("Playback", true)
        }
        return mixer?.name ?: "Desktop Audio (${System.getProperty("os.name")})"
    }

    private fun resolveFfmpegExecutable(): String? {
        val isWindows = System.getProperty("os.name")?.contains("win", ignoreCase = true) == true
        val binName = if (isWindows) "ffmpeg.exe" else "ffmpeg"

        // Check common install paths first (macOS .app bundles strip /opt/homebrew/bin & /usr/local/bin from PATH)
        val candidates = buildList {
            if (!isWindows) {
                add("/opt/homebrew/bin/ffmpeg")
                add("/usr/local/bin/ffmpeg")
                add("/opt/local/bin/ffmpeg")
                add("/usr/bin/ffmpeg")
            }
            val pathEnv = System.getenv("PATH").orEmpty()
            pathEnv.split(File.pathSeparatorChar).forEach { dir ->
                if (dir.isNotBlank()) add(File(dir, binName).absolutePath)
            }
        }
        return candidates.firstOrNull { path ->
            val f = File(path)
            f.isFile && f.canExecute()
        }
    }

    // ==================== STORAGE ====================

    override fun readTextFile(relativePath: String): String? {
        val f = File(appDir, relativePath)
        return if (f.exists()) runCatching { f.readText() }.getOrNull() else null
    }

    override fun writeTextFile(relativePath: String, content: String) {
        val f = File(appDir, relativePath)
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, "${f.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(f)) {
            f.writeText(content)
            tmp.delete()
        }
    }

    override fun offlineCacheFilePath(trackId: String, extension: String): String =
        File(cacheDir, "$trackId.$extension").absolutePath

    override fun fileExists(absolutePath: String): Boolean = File(absolutePath).exists()
    override fun fileSizeBytes(absolutePath: String): Long = File(absolutePath).takeIf { it.exists() }?.length() ?: 0L

    override fun writeBinaryFile(absolutePath: String, bytes: ByteArray) {
        val f = File(absolutePath)
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, "${f.name}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) {
            f.writeBytes(bytes)
            tmp.delete()
        }
    }

    override fun deleteFile(absolutePath: String): Boolean = File(absolutePath).delete()

    override fun totalCacheSizeBytes(): Long =
        cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    override fun clearOfflineCacheFiles() {
        cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    // ==================== 64-BIT DSP AUDIO ENGINE ====================

    override fun playTrack(track: Track, resolvedUri: String, startPositionMs: Long) {
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.UPNP_DLNA && resolvedUri.startsWith("http", true)) {
            stopInternal()
            currentTrack = track
            currentUri = resolvedUri
            scope.launch {
                val ok = sendUpnpSoap(cast.controlUrl, "SetAVTransportURI", UpnpProtocol.buildSetAvTransportUriSoap(resolvedUri, track.title, track.artist)) &&
                    sendUpnpSoap(cast.controlUrl, "Play", UpnpProtocol.buildPlaySoap())
                if (ok && startPositionMs > 0L) {
                    sendUpnpSoap(cast.controlUrl, "Seek", UpnpProtocol.buildSeekSoap(startPositionMs))
                }
                _playbackState.update {
                    it.copy(
                        currentTrackId = track.id,
                        isPlaying = ok,
                        positionMs = startPositionMs,
                        durationMs = track.durationMs,
                        audioOutputType = AudioOutputType.CAST,
                        audioOutputName = cast.name,
                        errorMessage = if (ok) null else "Failed to cast to ${cast.name}"
                    )
                }
            }
            return
        }

        stopInternal()
        val sessionId = playbackSessionId.incrementAndGet()
        currentTrack = track
        currentUri = resolvedUri
        isPaused.set(false)
        isStopped.set(false)
        seekRequestMs.set(-1L)

        _playbackState.update {
            it.copy(
                currentTrackId = track.id,
                isPlaying = true,
                isBuffering = true,
                positionMs = startPositionMs,
                durationMs = track.durationMs,
                errorMessage = null
            )
        }

        playJob = scope.launch {
            playStreamLoop(sessionId, track, resolvedUri, startPositionMs)
        }
    }

    private suspend fun playStreamLoop(sessionId: Long, track: Track, uri: String, initialStartMs: Long) {
        var nextStartMs = initialStartMs.coerceAtLeast(0L)

        while (sessionId == playbackSessionId.get() && !isStopped.get() && currentCoroutineContext().isActive) {
            var baseStream: AudioInputStream? = null
            var pcmStream: AudioInputStream? = null
            var line: SourceDataLine? = null
            var ffmpegProc: Process? = null
            val stderrCapture = StringBuilder()
            var stderrDrainJob: Job? = null
            var requestedSeek = false

            try {
                val isDirectWav = !uri.startsWith("http", true) &&
                    (uri.endsWith(".wav", true) || uri.endsWith(".aiff", true) || uri.endsWith(".au", true))

                val targetFormat: AudioFormat

                if (isDirectWav) {
                    baseStream = AudioSystem.getAudioInputStream(File(uri))
                    val baseFmt = baseStream.format
                    val channels = baseFmt.channels.coerceIn(1, 2)
                    val sr = if (baseFmt.sampleRate > 0f) baseFmt.sampleRate else 44100f
                    targetFormat = AudioFormat(
                        AudioFormat.Encoding.PCM_SIGNED,
                        sr,
                        16,
                        channels,
                        channels * 2,
                        sr,
                        false
                    )
                    pcmStream = AudioSystem.getAudioInputStream(targetFormat, baseStream)
                } else {
                    val ffmpegBin = resolveFfmpegExecutable()
                        ?: throw IllegalStateException("ffmpeg not found. Install ffmpeg (e.g. 'brew install ffmpeg') to play FLAC/MP3/OPUS/streams.")

                    val cmd = mutableListOf(ffmpegBin, "-v", "error", "-nostdin")
                    if (nextStartMs > 0L && track.sourceType != SourceType.RADIO) {
                        cmd += listOf("-ss", (nextStartMs / 1000.0).toString())
                    }
                    cmd += listOf("-i", uri, "-f", "s16le", "-acodec", "pcm_s16le", "-ar", "48000", "-ac", "2", "pipe:1")

                    ffmpegProc = ProcessBuilder(cmd).start()
                    activeFfmpegProc = ffmpegProc

                    // Continuously drain stderr so ffmpeg can never deadlock on a full pipe buffer
                    val errStream = ffmpegProc.errorStream
                    stderrDrainJob = scope.launch {
                        runCatching {
                            errStream.bufferedReader().use { br ->
                                var lineText = br.readLine()
                                while (lineText != null) {
                                    if (stderrCapture.length < 1024) {
                                        if (stderrCapture.isNotEmpty()) stderrCapture.append(' ')
                                        stderrCapture.append(lineText)
                                    }
                                    lineText = br.readLine()
                                }
                            }
                        }
                    }

                    targetFormat = AudioFormat(AudioFormat.Encoding.PCM_SIGNED, 48000f, 16, 2, 4, 48000f, false)
                    pcmStream = AudioInputStream(BufferedInputStream(ffmpegProc.inputStream, 16384), targetFormat, AudioSystem.NOT_SPECIFIED.toLong())
                }

                val sampleRateInt = targetFormat.sampleRate.toInt().coerceAtLeast(8000)
                activeSampleRateHz = sampleRateInt
                dspPipeline.configure(sampleRateInt, currentDsp, track)
                dspPipeline.reset()

                val frameSize = targetFormat.frameSize.coerceAtLeast(2)
                val bytesPerSecond = (targetFormat.sampleRate * frameSize).toLong().coerceAtLeast(1L)

                if (isDirectWav && nextStartMs > 0L) {
                    val targetSkip = ((nextStartMs * bytesPerSecond) / 1000L).let { it - (it % frameSize) }
                    var remainingSkip = targetSkip
                    val skipDiscard = ByteArray(4096)
                    while (remainingSkip > 0L && sessionId == playbackSessionId.get() && !isStopped.get()) {
                        val skipped = pcmStream.skip(remainingSkip)
                        if (skipped > 0L) {
                            remainingSkip -= skipped
                        } else {
                            val r = pcmStream.read(skipDiscard, 0, minOf(skipDiscard.size.toLong(), remainingSkip).toInt())
                            if (r <= 0) break
                            remainingSkip -= r
                        }
                    }
                }

                if (sessionId != playbackSessionId.get() || isStopped.get()) break

                val lineInfo = DataLine.Info(SourceDataLine::class.java, targetFormat)
                val openedLine = (AudioSystem.getLine(lineInfo) as SourceDataLine).apply {
                    open(targetFormat, 16384)
                    applyLineVolume(this, volumeLevel)
                    if (!isPaused.get()) start()
                }
                line = openedLine
                activeLine = openedLine

                _playbackState.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = !isPaused.get(),
                        errorMessage = null
                    )
                }

                val chunkSize = 4096
                val buf = ByteArray(chunkSize + frameSize)
                var carryBytes = 0
                val startBytes = (nextStartMs * bytesPerSecond) / 1000L
                var bytesPlayed = startBytes
                var totalBytesReadFromStream = 0L
                var wasLineRunning = !isPaused.get()

                while (sessionId == playbackSessionId.get() && !isStopped.get() && currentCoroutineContext().isActive) {
                    val seekTarget = seekRequestMs.getAndSet(-1L)
                    if (seekTarget >= 0L) {
                        nextStartMs = seekTarget
                        requestedSeek = true
                        openedLine.flush()
                        break
                    }

                    if (isPaused.get()) {
                        if (wasLineRunning) {
                            runCatching { openedLine.stop() }
                            wasLineRunning = false
                        }
                        delay(40L)
                        continue
                    } else if (!wasLineRunning) {
                        runCatching { openedLine.start() }
                        wasLineRunning = true
                    }

                    val read = pcmStream.read(buf, carryBytes, chunkSize)
                    if (read <= 0) break

                    totalBytesReadFromStream += read
                    val totalAvailable = carryBytes + read
                    val alignedLen = totalAvailable - (totalAvailable % frameSize)
                    val leftover = totalAvailable - alignedLen

                    if (alignedLen > 0) {
                        // Process through shared 64-bit DSP pipeline with guaranteed frame alignment
                        if (currentDsp.enabled) {
                            dspPipeline.processPcm16LeInPlace(buf, alignedLen, targetFormat.channels)
                        }
                        openedLine.write(buf, 0, alignedLen)
                        bytesPlayed += alignedLen
                        val posMs = (bytesPlayed * 1000L) / bytesPerSecond
                        _playbackState.update {
                            it.copy(
                                positionMs = posMs,
                                durationMs = track.durationMs.coerceAtLeast(posMs)
                            )
                        }
                    }

                    if (leftover > 0) {
                        System.arraycopy(buf, alignedLen, buf, 0, leftover)
                    }
                    carryBytes = leftover
                }

                if (requestedSeek) {
                    continue
                }

                val stillActive = sessionId == playbackSessionId.get() && !isStopped.get()
                if (stillActive) {
                    // Check if ffmpeg exited with an error before treating EOF as natural track end
                    val ffmpegExitCode = if (ffmpegProc != null) {
                        runCatching { ffmpegProc.waitFor() }.getOrDefault(-1)
                    } else 0
                    stderrDrainJob?.join()

                    if (ffmpegExitCode != 0 && totalBytesReadFromStream == 0L) {
                        val detail = stderrCapture.toString().trim().ifBlank { "ffmpeg exited with code $ffmpegExitCode" }
                        _playbackState.update {
                            it.copy(isPlaying = false, isBuffering = false, errorMessage = detail)
                        }
                    } else {
                        runCatching { openedLine.drain() }
                        if (sessionId == playbackSessionId.get() && !isStopped.get()) {
                            _playbackState.update { it.copy(isPlaying = false) }
                            onTrackEnded?.invoke()
                        }
                    }
                }
                break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (sessionId == playbackSessionId.get() && !isStopped.get()) {
                    _playbackState.update {
                        it.copy(isPlaying = false, isBuffering = false, errorMessage = e.message ?: "Desktop audio error")
                    }
                }
                break
            } finally {
                stderrDrainJob?.cancel()
                ffmpegProc?.let { proc ->
                    runCatching { proc.destroyForcibly() }
                    if (activeFfmpegProc === proc) activeFfmpegProc = null
                }
                line?.let { l ->
                    runCatching {
                        l.flush()
                        l.stop()
                        l.close()
                    }
                    if (activeLine === l) activeLine = null
                }
                runCatching { pcmStream?.close() }
                runCatching { baseStream?.close() }
            }
        }
    }

    private fun applyLineVolume(line: SourceDataLine, volume: Float) {
        runCatching {
            if (line.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                val ctrl = line.getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
                val v = volume.coerceIn(0.0001f, 1.0f)
                val db = (20.0 * log10(v.toDouble())).toFloat().coerceIn(ctrl.minimum, ctrl.maximum)
                ctrl.value = db
            }
        }
    }

    private fun stopInternal() {
        playbackSessionId.incrementAndGet()
        isStopped.set(true)
        isPaused.set(false)
        seekRequestMs.set(-1L)
        playJob?.cancel()
        playJob = null
        activeFfmpegProc?.let { runCatching { it.destroyForcibly() } }
        activeFfmpegProc = null
        activeLine?.let { l ->
            runCatching {
                l.flush()
                l.stop()
                l.close()
            }
        }
        activeLine = null
    }

    override fun pause() {
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.UPNP_DLNA) {
            scope.launch { sendUpnpSoap(cast.controlUrl, "Pause", UpnpProtocol.buildPauseSoap()) }
            _playbackState.update { it.copy(isPlaying = false) }
            return
        }
        isPaused.set(true)
        runCatching { activeLine?.stop() }
        _playbackState.update { it.copy(isPlaying = false) }
    }

    override fun resume() {
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.UPNP_DLNA) {
            scope.launch { sendUpnpSoap(cast.controlUrl, "Play", UpnpProtocol.buildPlaySoap()) }
            _playbackState.update { it.copy(isPlaying = true) }
            return
        }
        val activeJob = playJob
        if (activeJob == null || !activeJob.isActive) {
            val tr = currentTrack
            val uri = currentUri
            if (tr != null && !uri.isNullOrBlank()) {
                val resumePos = _playbackState.value.positionMs
                playTrack(tr, uri, if (resumePos >= tr.durationMs && tr.durationMs > 0L) 0L else resumePos)
                return
            }
        }
        isPaused.set(false)
        runCatching { activeLine?.start() }
        _playbackState.update { it.copy(isPlaying = true) }
    }

    override fun stop() {
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.UPNP_DLNA) {
            scope.launch { sendUpnpSoap(cast.controlUrl, "Stop", UpnpProtocol.buildStopSoap()) }
        }
        stopInternal()
        _playbackState.update { it.copy(isPlaying = false, isBuffering = false, positionMs = 0L) }
    }

    override fun seekTo(positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.UPNP_DLNA) {
            scope.launch { sendUpnpSoap(cast.controlUrl, "Seek", UpnpProtocol.buildSeekSoap(safePos)) }
            _playbackState.update { it.copy(positionMs = safePos) }
            return
        }
        seekRequestMs.set(safePos)
        _playbackState.update { it.copy(positionMs = safePos) }
    }

    override fun setVolume(volume: Float) {
        volumeLevel = volume.coerceIn(0f, 1f)
        activeLine?.let { applyLineVolume(it, volumeLevel) }
    }

    override fun updateDspSettings(settings: DspSettings, track: Track?) {
        currentDsp = settings
        if (track != null) currentTrack = track
        dspPipeline.configure(activeSampleRateHz, settings, currentTrack)
    }

    override fun setOnTrackEndedListener(listener: () -> Unit) {
        onTrackEnded = listener
    }

    // ==================== LOCAL DESKTOP FOLDER SCANNER ====================

    override suspend fun scanLocalAudio(customFolderPath: String?): List<Track> = withContext(Dispatchers.IO) {
        val root = customFolderPath?.let { File(it) } ?: File(System.getProperty("user.home"), "Music")
        if (!root.exists() || !root.isDirectory) return@withContext emptyList()
        val supportedExt = setOf("flac", "wav", "mp3", "m4a", "aac", "ogg", "opus", "aiff")
        val tracks = mutableListOf<Track>()

        root.walkTopDown().maxDepth(5).filter { it.isFile && it.extension.lowercase() in supportedExt }.take(500).forEach { file ->
            val albumName = file.parentFile?.name ?: "Local Music"
            val artistName = file.parentFile?.parentFile?.takeIf { it != root }?.name ?: "Local Artist"
            val extLower = file.extension.lowercase()
            var durationMs = 0L
            var sampleRate = 44100
            var bitDepth = 16
            if (extLower == "wav" || extLower == "aiff") {
                runCatching {
                    val fmt = AudioSystem.getAudioFileFormat(file)
                    val sr = fmt.format.sampleRate
                    if (sr > 0f && fmt.frameLength > 0) {
                        durationMs = ((fmt.frameLength.toDouble() / sr) * 1000.0).toLong()
                        sampleRate = sr.toInt()
                        if (fmt.format.sampleSizeInBits > 0) bitDepth = fmt.format.sampleSizeInBits
                    }
                }
            }
            val stableHash = PureMd5.hex(file.absolutePath).take(16)
            tracks += Track(
                id = "local:$stableHash",
                serverId = "local",
                remoteId = file.name,
                sourceType = SourceType.LOCAL,
                title = file.nameWithoutExtension,
                artist = artistName,
                album = albumName,
                albumId = "local:album:${PureMd5.hex(albumName.lowercase()).take(12)}",
                artistId = "local:artist:${PureMd5.hex(artistName.lowercase()).take(12)}",
                durationMs = durationMs,
                sampleRateHz = sampleRate,
                bitDepth = bitDepth,
                format = file.extension.uppercase(),
                fileSizeBytes = file.length(),
                path = file.absolutePath,
                streamUrl = file.absolutePath,
                offlinePath = file.absolutePath,
                offlineStatus = OfflineStatus.CACHED
            )
        }
        tracks
    }

    // ==================== DESKTOP UPnP / DLNA CASTING ====================

    private fun fetchUrlTextWithTimeout(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (java.net.URI(urlStr).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    override suspend fun scanCastDevices() = withContext(Dispatchers.IO) {
        val results = mutableListOf<CastDevice>()
        val locations = linkedSetOf<String>()
        runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = 1600
                val payload = UpnpProtocol.M_SEARCH_AVTRANSPORT.toByteArray(Charsets.UTF_8)
                val group = InetAddress.getByName(UpnpProtocol.SSDP_MULTICAST_HOST)
                socket.send(DatagramPacket(payload, payload.size, group, UpnpProtocol.SSDP_PORT))
                val buf = ByteArray(4096)
                val endAt = System.currentTimeMillis() + 1800L
                while (System.currentTimeMillis() < endAt) {
                    val resp = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(resp)
                        UpnpProtocol.extractLocationHeader(String(resp.data, 0, resp.length, Charsets.UTF_8))?.let { locations += it }
                    } catch (_: Exception) {
                        break
                    }
                }
            }
            for (loc in locations) {
                runCatching {
                    val xml = fetchUrlTextWithTimeout(loc)
                    if (xml != null) {
                        UpnpProtocol.parseDeviceDescription(loc, xml)?.let { results += it }
                    }
                }
            }
        }
        _castDevices.value = results.distinctBy { it.id }
    }

    override suspend fun connectCastDevice(device: CastDevice) {
        _activeCastDevice.value = device.copy(isConnected = true)
    }

    override suspend fun disconnectCast() {
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.UPNP_DLNA) {
            withContext(Dispatchers.IO) {
                sendUpnpSoap(cast.controlUrl, "Stop", UpnpProtocol.buildStopSoap())
            }
        }
        _activeCastDevice.value = null
        _playbackState.update { it.copy(audioOutputType = AudioOutputType.SPEAKER, audioOutputName = detectDesktopAudioDevice()) }
    }

    override suspend fun scheduleBackgroundDownload(
        track: Track,
        downloadUrl: String,
        destinationPath: String,
        wifiOnly: Boolean
    ): Boolean = false

    private fun sendUpnpSoap(controlUrl: String, action: String, soapBody: String): Boolean {
        if (controlUrl.isBlank()) return false
        var conn: HttpURLConnection? = null
        return runCatching {
            val activeConn = (java.net.URI(controlUrl).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
                setRequestProperty("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"")
            }
            conn = activeConn
            activeConn.outputStream.use { it.write(soapBody.toByteArray(Charsets.UTF_8)) }
            val code = activeConn.responseCode
            code in 200..299
        }.getOrDefault(false).also {
            conn?.disconnect()
        }
    }
}
