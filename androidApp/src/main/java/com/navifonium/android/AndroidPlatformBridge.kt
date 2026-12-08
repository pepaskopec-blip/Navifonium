package com.navifonium.android

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes as AndroidAudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.work.*
import com.navifonium.android.audio.NavifoniumDspAudioProcessor
import com.navifonium.android.audio.PlaybackService
import com.navifonium.android.cast.AndroidCastAndUpnpManager
import com.navifonium.android.offline.OfflineDownloadWorker
import com.navifonium.android.widget.CompactPlayerWidget
import com.navifonium.android.widget.ExpandedPlayerWidget
import com.navifonium.shared.cast.UpnpProtocol
import com.navifonium.shared.domain.model.*
import com.navifonium.shared.platform.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File

@OptIn(UnstableApi::class)
class AndroidPlatformBridge(private val context: Context) : PlatformBridge {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val dspProcessor = NavifoniumDspAudioProcessor()
    private val castManager = AndroidCastAndUpnpManager(context)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    val exoPlayer: ExoPlayer by lazy {
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(dspProcessor))
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }
        ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also {
                exoPlayerInitialized = true
                attachPlayerListener(it)
            }
    }

    private val _playbackState = MutableStateFlow(EnginePlaybackState())
    override val playbackState: StateFlow<EnginePlaybackState> = _playbackState.asStateFlow()

    private val _networkState = MutableStateFlow(NetworkState())
    override val networkState: StateFlow<NetworkState> = _networkState.asStateFlow()

    private val _castDevices = MutableStateFlow<List<CastDevice>>(emptyList())
    override val castDevices: StateFlow<List<CastDevice>> = _castDevices.asStateFlow()

    private val _activeCastDevice = MutableStateFlow<CastDevice?>(null)
    override val activeCastDevice: StateFlow<CastDevice?> = _activeCastDevice.asStateFlow()

    private val _downloadResults = MutableSharedFlow<DownloadResultEvent>(extraBufferCapacity = 32)
    override val downloadResults: SharedFlow<DownloadResultEvent> = _downloadResults.asSharedFlow()

    private var onEndedListener: (() -> Unit)? = null
    private var currentDsp: DspSettings = DspSettings()
    private var exoPlayerInitialized = false

    fun emitDownloadResult(trackId: String, destPath: String, success: Boolean, errorMessage: String?) {
        _downloadResults.tryEmit(DownloadResultEvent(trackId, destPath, success, errorMessage))
    }

    init {
        refreshAudioOutputDevice()
        registerAudioDeviceMonitor()
        registerNetworkMonitor()
        startPositionTicker()
    }

    private fun attachPlayerListener(player: ExoPlayer) {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playbackState.update { it.copy(isPlaying = isPlaying) }
                refreshWidgets()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _playbackState.update {
                    it.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        durationMs = player.duration.takeIf { d -> d > 0 } ?: it.durationMs
                    )
                }
                if (playbackState == Player.STATE_ENDED) {
                    onEndedListener?.invoke()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _playbackState.update { it.copy(errorMessage = error.message, isPlaying = false) }
                refreshWidgets()
            }
        })
    }

    private fun startPositionTicker() {
        scope.launch {
            while (isActive) {
                if (exoPlayerInitialized && _activeCastDevice.value == null && exoPlayer.isPlaying) {
                    _playbackState.update {
                        it.copy(
                            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                            durationMs = exoPlayer.duration.takeIf { d -> d > 0 } ?: it.durationMs
                        )
                    }
                }
                delay(400L)
            }
        }
    }

    private fun registerAudioDeviceMonitor() {
        audioManager.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refreshAudioOutputDevice()
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refreshAudioOutputDevice()
        }, Handler(Looper.getMainLooper()))
    }

    private fun refreshAudioOutputDevice() {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val usbDac = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        val bt = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
        val wired = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }
        val (type, name) = when {
            usbDac != null -> AudioOutputType.USB_DAC to (usbDac.productName?.toString() ?: "USB DAC")
            bt != null -> AudioOutputType.BLUETOOTH to (bt.productName?.toString() ?: "Bluetooth Audio")
            wired != null -> AudioOutputType.WIRED to (wired.productName?.toString() ?: "Wired Headphones")
            else -> AudioOutputType.SPEAKER to "Android Speaker"
        }

        var bitPerfect = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && usbDac != null) {
            val mediaAttrs = AndroidAudioAttributes.Builder()
                .setUsage(AndroidAudioAttributes.USAGE_MEDIA)
                .setContentType(AndroidAudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            runCatching {
                if (currentDsp.usbBitPerfectEnabled) {
                    val supported = audioManager.getSupportedMixerAttributes(usbDac)
                    val bpAttr = supported.firstOrNull {
                        it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
                    }
                    if (bpAttr != null) {
                        bitPerfect = audioManager.setPreferredMixerAttributes(mediaAttrs, usbDac, bpAttr)
                    }
                } else {
                    audioManager.clearPreferredMixerAttributes(mediaAttrs, usbDac)
                }
            }
        }

        // Only bypass DSP when bit-perfect USB DAC mode is genuinely active on a connected USB DAC
        dspProcessor.setBitPerfectBypass(bitPerfect)

        _playbackState.update {
            it.copy(audioOutputType = type, audioOutputName = name, isBitPerfectActive = bitPerfect)
        }
    }

    private fun registerNetworkMonitor() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        fun updateNow(explicitCaps: NetworkCapabilities? = null) {
            val caps = explicitCaps ?: cm.getNetworkCapabilities(cm.activeNetwork)
            val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            val ssid = if (wifi && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                (caps.transportInfo as? WifiInfo)?.ssid
                    ?.trim('"')
                    ?.takeIf { it.isNotBlank() && !it.equals("<unknown ssid>", ignoreCase = true) }
            } else null
            _networkState.value = NetworkState(isOnline = online, isWifi = wifi, wifiSsid = ssid)
        }
        updateNow()
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = updateNow()
                override fun onLost(network: Network) = updateNow()
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = updateNow(caps)
            })
        }
    }

    private fun refreshWidgets() {
        scope.launch(Dispatchers.IO) {
            runCatching {
                CompactPlayerWidget().updateAll(context)
                ExpandedPlayerWidget().updateAll(context)
            }
        }
    }

    // ==================== STORAGE ====================

    override fun readTextFile(relativePath: String): String? {
        val f = File(context.filesDir, relativePath)
        return if (f.exists()) runCatching { f.readText() }.getOrNull() else null
    }

    override fun writeTextFile(relativePath: String, content: String) {
        val f = File(context.filesDir, relativePath)
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, "${f.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(f)) {
            f.writeText(content)
            tmp.delete()
        }
    }

    private fun cacheDir(): File = File(context.filesDir, "offline_cache").apply { mkdirs() }

    override fun offlineCacheFilePath(trackId: String, extension: String): String =
        File(cacheDir(), "$trackId.$extension").absolutePath

    override fun fileExists(absolutePath: String): Boolean = File(absolutePath).exists()
    override fun fileSizeBytes(absolutePath: String): Long = File(absolutePath).takeIf { it.exists() }?.length() ?: 0L

    override fun writeBinaryFile(absolutePath: String, bytes: ByteArray) {
        val f = File(absolutePath)
        f.parentFile?.mkdirs()
        f.writeBytes(bytes)
    }

    override fun deleteFile(absolutePath: String): Boolean = File(absolutePath).delete()

    override fun totalCacheSizeBytes(): Long =
        cacheDir().walkTopDown().filter { it.isFile }.sumOf { it.length() }

    override fun clearOfflineCacheFiles() {
        cacheDir().listFiles()?.forEach { it.deleteRecursively() }
    }

    // ==================== PLAYBACK & DSP ====================

    private fun ensurePlaybackServiceRunning() {
        runCatching {
            val intent = Intent(context, PlaybackService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }.onFailure {
            runCatching { context.startService(Intent(context, PlaybackService::class.java)) }
        }
    }

    override fun playTrack(track: Track, resolvedUri: String, startPositionMs: Long) {
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol != CastProtocol.LOCAL_DEVICE && resolvedUri.startsWith("http", true)) {
            scope.launch {
                if (exoPlayerInitialized) exoPlayer.pause()
                val ok = castManager.castTrackToDevice(cast, track, resolvedUri, startPositionMs)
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

        scope.launch {
            ensurePlaybackServiceRunning()
            val uri = if (resolvedUri.startsWith("http", true) || resolvedUri.startsWith("content://", true)) {
                Uri.parse(resolvedUri)
            } else {
                Uri.fromFile(File(resolvedUri))
            }
            val item = MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .setArtworkUri(track.coverArtUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse))
                        .build()
                )
                .build()
            exoPlayer.setMediaItem(item, startPositionMs)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            _playbackState.update {
                it.copy(
                    currentTrackId = track.id,
                    isPlaying = true,
                    positionMs = startPositionMs,
                    durationMs = track.durationMs,
                    errorMessage = null
                )
            }
            refreshWidgets()
        }
    }

    override fun pause() {
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.UPNP_DLNA) {
            scope.launch { castManager.sendUpnpCommand(cast, "Pause", UpnpProtocol.buildPauseSoap()) }
            _playbackState.update { it.copy(isPlaying = false) }
            return
        }
        if (cast != null && cast.protocol == CastProtocol.CHROMECAST) {
            scope.launch { castManager.pauseChromecast() }
            _playbackState.update { it.copy(isPlaying = false) }
            return
        }
        scope.launch { if (exoPlayerInitialized) exoPlayer.pause() }
    }

    override fun resume() {
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.UPNP_DLNA) {
            scope.launch { castManager.sendUpnpCommand(cast, "Play", UpnpProtocol.buildPlaySoap()) }
            _playbackState.update { it.copy(isPlaying = true) }
            return
        }
        if (cast != null && cast.protocol == CastProtocol.CHROMECAST) {
            scope.launch { castManager.resumeChromecast() }
            _playbackState.update { it.copy(isPlaying = true) }
            return
        }
        scope.launch {
            ensurePlaybackServiceRunning()
            exoPlayer.play()
        }
    }

    override fun stop() {
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.UPNP_DLNA) {
            scope.launch { castManager.sendUpnpCommand(cast, "Stop", UpnpProtocol.buildStopSoap()) }
        } else if (cast != null && cast.protocol == CastProtocol.CHROMECAST) {
            scope.launch { castManager.pauseChromecast() }
        }
        scope.launch { if (exoPlayerInitialized) exoPlayer.stop() }
        _playbackState.update { it.copy(isPlaying = false, positionMs = 0L) }
        refreshWidgets()
    }

    override fun seekTo(positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.UPNP_DLNA) {
            scope.launch { castManager.sendUpnpCommand(cast, "Seek", UpnpProtocol.buildSeekSoap(safePos)) }
            _playbackState.update { it.copy(positionMs = safePos) }
            return
        }
        if (cast != null && cast.protocol == CastProtocol.CHROMECAST) {
            scope.launch { castManager.seekChromecast(safePos) }
            _playbackState.update { it.copy(positionMs = safePos) }
            return
        }
        scope.launch {
            if (exoPlayerInitialized) exoPlayer.seekTo(safePos)
            _playbackState.update { it.copy(positionMs = safePos) }
        }
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        val cast = _activeCastDevice.value
        if (cast != null && cast.protocol == CastProtocol.CHROMECAST) {
            scope.launch { castManager.setChromecastVolume(clamped) }
            return
        }
        scope.launch { if (exoPlayerInitialized) exoPlayer.volume = clamped }
    }

    override fun updateDspSettings(settings: DspSettings, track: Track?) {
        currentDsp = settings
        dspProcessor.updateSettings(settings, track)
        scope.launch {
            if (exoPlayerInitialized) {
                exoPlayer.skipSilenceEnabled = settings.skipSilence
                exoPlayer.playbackParameters = PlaybackParameters(
                    settings.playbackSpeed.coerceIn(0.5f, 2.5f),
                    settings.playbackPitch.coerceIn(0.5f, 2.0f)
                )
            }
            refreshAudioOutputDevice()
        }
    }

    override fun setOnTrackEndedListener(listener: () -> Unit) {
        onEndedListener = listener
    }

    // ==================== LOCAL MEDIASTORE SCANNER ====================

    override suspend fun scanLocalAudio(customFolderPath: String?): List<Track> = withContext(Dispatchers.IO) {
        val list = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                "${MediaStore.Audio.Media.ARTIST} ASC, ${MediaStore.Audio.Media.ALBUM} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
                    val mime = cursor.getString(mimeCol).orEmpty()
                    val format = mime.substringAfter('/').uppercase().ifBlank { "AUDIO" }
                    list += Track(
                        id = "local:$id",
                        serverId = "local",
                        remoteId = id.toString(),
                        sourceType = SourceType.LOCAL,
                        title = cursor.getString(titleCol).orEmpty().ifBlank { "Track $id" },
                        artist = cursor.getString(artistCol).orEmpty().ifBlank { "Unknown Artist" },
                        album = cursor.getString(albumCol).orEmpty().ifBlank { "Local Album" },
                        albumId = "local:album:${cursor.getLong(albumIdCol)}",
                        artistId = "local:artist:${cursor.getString(artistCol).orEmpty().hashCode()}",
                        trackNumber = cursor.getInt(trackCol) % 1000,
                        year = cursor.getInt(yearCol),
                        durationMs = cursor.getLong(durCol),
                        fileSizeBytes = cursor.getLong(sizeCol),
                        format = format,
                        streamUrl = contentUri,
                        offlineStatus = OfflineStatus.CACHED,
                        offlinePath = contentUri
                    )
                }
            }
        }
        list
    }

    // ==================== CASTING & WORKMANAGER ====================

    override suspend fun scanCastDevices() {
        _castDevices.value = castManager.discoverAllDevices()
    }

    override suspend fun connectCastDevice(device: CastDevice) {
        if (device.protocol == CastProtocol.CHROMECAST) {
            castManager.connectChromecast(device)
        }
        _activeCastDevice.value = device.copy(isConnected = true)
    }

    override suspend fun disconnectCast() {
        val current = _activeCastDevice.value
        if (current != null && current.protocol == CastProtocol.UPNP_DLNA) {
            castManager.sendUpnpCommand(current, "Stop", UpnpProtocol.buildStopSoap())
        } else if (current != null && current.protocol == CastProtocol.CHROMECAST) {
            castManager.disconnectChromecast()
        }
        _activeCastDevice.value = null
        refreshAudioOutputDevice()
    }

    override suspend fun scheduleBackgroundDownload(
        track: Track,
        downloadUrl: String,
        destinationPath: String,
        wifiOnly: Boolean
    ): Boolean {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<OfflineDownloadWorker>()
            .setConstraints(constraints)
            .setInputData(
                workDataOf(
                    OfflineDownloadWorker.KEY_TRACK_ID to track.id,
                    OfflineDownloadWorker.KEY_URL to downloadUrl,
                    OfflineDownloadWorker.KEY_DEST_PATH to destinationPath,
                    OfflineDownloadWorker.KEY_TITLE to track.title
                )
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "offline_${track.id}",
            ExistingWorkPolicy.KEEP,
            request
        )
        return true
    }
}
