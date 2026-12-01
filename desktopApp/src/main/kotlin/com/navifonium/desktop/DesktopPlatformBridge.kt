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
 * - Automatic ffmpeg PCM decoding fallback for FLAC/MP3/OPUS/AAC/HTTP streams when ffmpeg is available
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
    @Volatile private var volumeLevel: Float = 1.0f

    private val isPaused = AtomicBoolean(false)
    private val isStopped = AtomicBoolean(true)
    private val seekRequestMs = AtomicLong(-1L)
    private var playJob: Job? = null
    private var activeLine: SourceDataLine? = null
    private var onTrackEnded: (() -> Unit)? = null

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

    // ==================== STORAGE ====================

    override fun readTextFile(relativePath: String): String? {
        val f = File(appDir, relativePath)
        return if (f.exists()) runCatching { f.readText() }.getOrNull() else null
    }

    override fun writeTextFile(relativePath: String, content: String) {
        val f = File(appDir, relativePath)
        f.parentFile?.mkdirs()
        f.writeText(content)
    }

    override fun offlineCacheFilePath(trackId: String, extension: String): String =
        File(cacheDir, "$trackId.$extension").absolutePath

    override fun fileExists(absolutePath: String): Boolean = File(absolutePath).exists()
    override fun fileSizeBytes(absolutePath: String): Long = File(absolutePath).takeIf { it.exists() }?.length() ?: 0L

    override fun writeBinaryFile(absolutePath: String, bytes: ByteArray) {
        val f = File(absolutePath)
        f.parentFile?.mkdirs()
        f.writeBytes(bytes)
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
            scope.launch {
                val ok = sendUpnpSoap(cast.controlUrl, "SetAVTransportURI", UpnpProtocol.buildSetAvTransportUriSoap(resolvedUri, track.title, track.artist)) &&
                    sendUpnpSoap(cast.controlUrl, "Play", UpnpProtocol.buildPlaySoap())
                _playbackState.update {
                    it.copy(
                        currentTrackId = track.id,
                        isPlaying = ok,
                        positionMs = 0L,
                        durationMs = track.durationMs,
                        audioOutputType = AudioOutputType.CAST,
                        audioOutputName = cast.name
                    )
                }
            }
            return
        }

        stopInternal()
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
            playStreamLoop(track, resolvedUri, startPositionMs)
        }
    }

    private suspend fun playStreamLoop(track: Track, uri: String, startPositionMs: Long) {
        var ffmpegProc: Process? = null
        try {
            val isDirectWav = !uri.startsWith("http", true) &&
                (uri.endsWith(".wav", true) || uri.endsWith(".aiff", true) || uri.endsWith(".au", true))

            val pcmStream: AudioInputStream
            val targetFormat: AudioFormat

            if (isDirectWav) {
                val baseStream = AudioSystem.getAudioInputStream(File(uri))
                val baseFmt = baseStream.format
                targetFormat = AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    baseFmt.sampleRate,
                    16,
                    baseFmt.channels.coerceIn(1, 2),
                    baseFmt.channels.coerceIn(1, 2) * 2,
                    baseFmt.sampleRate,
                    false
                )
                pcmStream = AudioSystem.getAudioInputStream(targetFormat, baseStream)
            } else {
                // Decode FLAC / MP3 / OPUS / AAC / HTTP streams to 16-bit 48kHz stereo PCM via ffmpeg if present
                val startSec = (startPositionMs / 1000.0).coerceAtLeast(0.0)
                val pb = ProcessBuilder(
                    "ffmpeg", "-v", "error",
                    "-ss", startSec.toString(),
                    "-i", uri,
                    "-f", "s16le", "-acodec", "pcm_s16le", "-ar", "48000", "-ac", "2", "pipe:1"
                )
                ffmpegProc = pb.start()
                targetFormat = AudioFormat(AudioFormat.Encoding.PCM_SIGNED, 48000f, 16, 2, 4, 48000f, false)
                pcmStream = AudioInputStream(BufferedInputStream(ffmpegProc.inputStream), targetFormat, AudioSystem.NOT_SPECIFIED.toLong())
            }

            dspPipeline.configure(targetFormat.sampleRate.toInt(), currentDsp, track)
            dspPipeline.reset()

            val bytesPerSecond = (targetFormat.sampleRate * targetFormat.frameSize).toLong().coerceAtLeast(1L)
            if (isDirectWav && startPositionMs > 0L) {
                val skipBytes = ((startPositionMs * bytesPerSecond) / 1000L) and (-targetFormat.frameSize.toLong())
                pcmStream.skip(skipBytes)
            }

            val lineInfo = DataLine.Info(SourceDataLine::class.java, targetFormat)
            val line = (AudioSystem.getLine(lineInfo) as SourceDataLine).apply {
                open(targetFormat, 16384)
                applyLineVolume(this, volumeLevel)
                start()
            }
            activeLine = line

            _playbackState.update { it.copy(isBuffering = false, isPlaying = true) }

            val chunkSize = 4096
            val buf = ByteArray(chunkSize)
            var bytesPlayed = (startPositionMs * bytesPerSecond) / 1000L

            while (!isStopped.get() && currentCoroutineContext().isActive) {
                val seekTarget = seekRequestMs.getAndSet(-1L)
                if (seekTarget >= 0L) {
                    line.flush()
                    pcmStream.close()
                    line.close()
                    ffmpegProc?.destroyForcibly()
                    playStreamLoop(track, uri, seekTarget)
                    return
                }

                if (isPaused.get()) {
                    delay(50L)
                    continue
                }

                val read = pcmStream.read(buf, 0, buf.size)
                if (read <= 0) break

                // Process through shared 64-bit DSP pipeline!
                if (currentDsp.enabled) {
                    dspPipeline.processPcm16LeInPlace(buf, read, targetFormat.channels)
                }

                line.write(buf, 0, read)
                bytesPlayed += read
                val posMs = (bytesPlayed * 1000L) / bytesPerSecond
                _playbackState.update {
                    it.copy(
                        positionMs = posMs,
                        durationMs = track.durationMs.coerceAtLeast(posMs)
                    )
                }
            }

            line.drain()
            line.stop()
            line.close()
            pcmStream.close()

            if (!isStopped.get()) {
                _playbackState.update { it.copy(isPlaying = false) }
                onTrackEnded?.invoke()
            }
        } catch (e: Exception) {
            if (!isStopped.get()) {
                _playbackState.update {
                    it.copy(isPlaying = false, isBuffering = false, errorMessage = e.message ?: "Desktop audio error")
                }
            }
        } finally {
            ffmpegProc?.destroyForcibly()
            activeLine = null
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
        isStopped.set(true)
        isPaused.set(false)
        playJob?.cancel()
        playJob = null
        runCatching { activeLine?.stop(); activeLine?.close() }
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
        _playbackState.update { it.copy(isPlaying = false) }
    }

    override fun resume() {
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.UPNP_DLNA) {
            scope.launch { sendUpnpSoap(cast.controlUrl, "Play", UpnpProtocol.buildPlaySoap()) }
            _playbackState.update { it.copy(isPlaying = true) }
            return
        }
        isPaused.set(false)
        _playbackState.update { it.copy(isPlaying = true) }
    }

    override fun stop() {
        stopInternal()
        _playbackState.update { it.copy(isPlaying = false, positionMs = 0L) }
    }

    override fun seekTo(positionMs: Long) {
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.UPNP_DLNA) {
            scope.launch { sendUpnpSoap(cast.controlUrl, "Seek", UpnpProtocol.buildSeekSoap(positionMs)) }
            _playbackState.update { it.copy(positionMs = positionMs) }
            return
        }
        seekRequestMs.set(positionMs.coerceAtLeast(0L))
        _playbackState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    override fun setVolume(volume: Float) {
        volumeLevel = volume.coerceIn(0f, 1f)
        activeLine?.let { applyLineVolume(it, volumeLevel) }
    }

    override fun updateDspSettings(settings: DspSettings, track: Track?) {
        currentDsp = settings
        if (track != null) currentTrack = track
        dspPipeline.configure(44100, settings, currentTrack)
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
            tracks += Track(
                id = "local:${file.absolutePath.hashCode()}",
                serverId = "local",
                remoteId = file.name,
                sourceType = SourceType.LOCAL,
                title = file.nameWithoutExtension,
                artist = artistName,
                album = albumName,
                albumId = "local:album:${albumName.hashCode()}",
                artistId = "local:artist:${artistName.hashCode()}",
                durationMs = 180_000L,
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
                    val xml = URL(loc).readText()
                    UpnpProtocol.parseDeviceDescription(loc, xml)?.let { results += it }
                }
            }
        }
        _castDevices.value = results.distinctBy { it.id }
    }

    override suspend fun connectCastDevice(device: CastDevice) {
        _activeCastDevice.value = device.copy(isConnected = true)
    }

    override suspend fun disconnectCast() {
        _activeCastDevice.value?.let { cast ->
            if (cast.protocol == CastProtocol.UPNP_DLNA) {
                sendUpnpSoap(cast.controlUrl, "Stop", UpnpProtocol.buildStopSoap())
            }
        }
        _activeCastDevice.value = null
        _playbackState.update { it.copy(audioOutputType = AudioOutputType.SPEAKER, audioOutputName = detectDesktopAudioDevice()) }
    }

    override suspend fun scheduleBackgroundDownload(track: Track, downloadUrl: String, destinationPath: String): Boolean = false

    private fun sendUpnpSoap(controlUrl: String, action: String, soapBody: String): Boolean {
        if (controlUrl.isBlank()) return false
        return runCatching {
            val conn = (URL(controlUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
                setRequestProperty("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"")
            }
            conn.outputStream.use { it.write(soapBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        }.getOrDefault(false)
    }
}
