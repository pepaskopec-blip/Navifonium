package com.navifonium.shared

import androidx.compose.ui.window.ComposeUIViewController
import com.navifonium.shared.domain.model.AudioOutputType
import com.navifonium.shared.domain.model.DspSettings
import com.navifonium.shared.domain.model.Track
import com.navifonium.shared.platform.*
import com.navifonium.shared.state.NavifoniumController
import com.navifonium.shared.ui.NavifoniumRoot
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import platform.AVFAudio.*
import platform.AVFoundation.*
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.*
import platform.UIKit.UIViewController
import platform.darwin.NSObjectProtocol

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosPlatformBridge : PlatformBridge {
    private val _playbackState = MutableStateFlow(
        EnginePlaybackState(audioOutputType = AudioOutputType.SPEAKER, audioOutputName = "iOS Audio")
    )
    override val playbackState: StateFlow<EnginePlaybackState> = _playbackState.asStateFlow()

    private val _networkState = MutableStateFlow(NetworkState(isOnline = true, isWifi = true))
    override val networkState: StateFlow<NetworkState> = _networkState.asStateFlow()

    private val _castDevices = MutableStateFlow<List<CastDevice>>(emptyList())
    override val castDevices: StateFlow<List<CastDevice>> = _castDevices.asStateFlow()

    private val _activeCastDevice = MutableStateFlow<CastDevice?>(null)
    override val activeCastDevice: StateFlow<CastDevice?> = _activeCastDevice.asStateFlow()

    private var avPlayer: AVPlayer? = null
    private var timeObserverToken: Any? = null
    private var endObserverToken: NSObjectProtocol? = null
    private var playbackSpeed: Float = 1.0f
    private var onEnded: (() -> Unit)? = null

    init {
        runCatching {
            val session = AVAudioSession.sharedInstance()
            session.setCategory(AVAudioSessionCategoryPlayback, error = null)
            session.setActive(true, error = null)
        }
    }

    private fun docsDir(): String {
        val urls = NSFileManager.defaultManager.URLsForDirectory(NSDocumentDirectory, NSUserDomainMask)
        return (urls.firstOrNull() as? NSURL)?.path ?: NSTemporaryDirectory()
    }

    override fun readTextFile(relativePath: String): String? {
        val path = "${docsDir()}/$relativePath"
        return NSString.stringWithContentsOfFile(path, encoding = NSUTF8StringEncoding, error = null)
    }

    override fun writeTextFile(relativePath: String, content: String) {
        val path = "${docsDir()}/$relativePath"
        NSString.create(string = content).writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)
    }

    override fun offlineCacheFilePath(trackId: String, extension: String): String {
        val cacheDir = "${docsDir()}/offline_cache"
        NSFileManager.defaultManager.createDirectoryAtPath(cacheDir, withIntermediateDirectories = true, attributes = null, error = null)
        return "$cacheDir/$trackId.$extension"
    }

    override fun fileExists(absolutePath: String): Boolean =
        NSFileManager.defaultManager.fileExistsAtPath(absolutePath)

    override fun fileSizeBytes(absolutePath: String): Long {
        val attrs = NSFileManager.defaultManager.attributesOfItemAtPath(absolutePath, error = null)
        return (attrs?.get(NSFileSize) as? NSNumber)?.longValue ?: 0L
    }

    override fun writeBinaryFile(absolutePath: String, bytes: ByteArray) {
        val parentDir = NSString.create(string = absolutePath).stringByDeletingLastPathComponent
        if (parentDir.isNotEmpty()) {
            NSFileManager.defaultManager.createDirectoryAtPath(parentDir, withIntermediateDirectories = true, attributes = null, error = null)
        }
        val data = if (bytes.isEmpty()) {
            NSData.data()
        } else {
            bytes.usePinned { pinned ->
                NSData.dataWithBytes(pinned.addressOf(0), bytes.size.toULong())
            }
        }
        data.writeToFile(absolutePath, atomically = true)
    }

    override fun deleteFile(absolutePath: String): Boolean =
        NSFileManager.defaultManager.removeItemAtPath(absolutePath, error = null)

    override fun totalCacheSizeBytes(): Long {
        val cacheDir = "${docsDir()}/offline_cache"
        val items = NSFileManager.defaultManager.contentsOfDirectoryAtPath(cacheDir, error = null) ?: return 0L
        var total = 0L
        for (item in items) {
            val name = item as? String ?: continue
            total += fileSizeBytes("$cacheDir/$name")
        }
        return total
    }

    override fun clearOfflineCacheFiles() {
        NSFileManager.defaultManager.removeItemAtPath("${docsDir()}/offline_cache", error = null)
    }

    private fun cleanupObservers() {
        timeObserverToken?.let { token ->
            avPlayer?.removeTimeObserver(token)
        }
        timeObserverToken = null
        endObserverToken?.let { token ->
            NSNotificationCenter.defaultCenter.removeObserver(token)
        }
        endObserverToken = null
    }

    override fun playTrack(track: Track, resolvedUri: String, startPositionMs: Long) {
        val nsUrl = if (resolvedUri.startsWith("http", true)) NSURL.URLWithString(resolvedUri) else NSURL.fileURLWithPath(resolvedUri)
        if (nsUrl == null) return
        cleanupObservers()
        avPlayer?.pause()

        val item = AVPlayerItem.playerItemWithURL(nsUrl)
        val player = AVPlayer.playerWithPlayerItem(item)
        avPlayer = player

        endObserverToken = NSNotificationCenter.defaultCenter.addObserverForName(
            name = AVPlayerItemDidPlayToEndTimeNotification,
            `object` = item,
            queue = NSOperationQueue.mainQueue
        ) { _ ->
            _playbackState.update { it.copy(isPlaying = false) }
            onEnded?.invoke()
        }

        val interval = CMTimeMakeWithSeconds(0.4, 1000)
        timeObserverToken = player.addPeriodicTimeObserverForInterval(interval, queue = null) { cmTime ->
            val sec = CMTimeGetSeconds(cmTime)
            if (!sec.isNaN() && !sec.isInfinite() && sec >= 0.0) {
                val posMs = (sec * 1000.0).toLong()
                val durSec = player.currentItem?.duration?.let { CMTimeGetSeconds(it) } ?: Double.NaN
                val durMs = if (!durSec.isNaN() && !durSec.isInfinite() && durSec > 0.0) (durSec * 1000.0).toLong() else track.durationMs
                _playbackState.update { it.copy(positionMs = posMs, durationMs = durMs.coerceAtLeast(posMs)) }
            }
        }

        if (startPositionMs > 0L) {
            player.seekToTime(CMTimeMakeWithSeconds(startPositionMs / 1000.0, 1000))
        }
        player.play()
        if (playbackSpeed != 1.0f) {
            player.rate = playbackSpeed
        }
        _playbackState.update {
            it.copy(currentTrackId = track.id, isPlaying = true, positionMs = startPositionMs, durationMs = track.durationMs, errorMessage = null)
        }
    }

    override fun pause() {
        avPlayer?.pause()
        _playbackState.update { it.copy(isPlaying = false) }
    }

    override fun resume() {
        avPlayer?.play()
        if (playbackSpeed != 1.0f) {
            avPlayer?.rate = playbackSpeed
        }
        _playbackState.update { it.copy(isPlaying = true) }
    }

    override fun stop() {
        cleanupObservers()
        avPlayer?.pause()
        avPlayer = null
        _playbackState.update { it.copy(isPlaying = false, positionMs = 0L) }
    }

    override fun seekTo(positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        avPlayer?.seekToTime(CMTimeMakeWithSeconds(safePos / 1000.0, 1000))
        _playbackState.update { it.copy(positionMs = safePos) }
    }

    override fun setVolume(volume: Float) {
        avPlayer?.volume = volume.coerceIn(0f, 1f)
    }

    override fun updateDspSettings(settings: DspSettings, track: Track?) {
        playbackSpeed = settings.playbackSpeed.coerceIn(0.5f, 2.5f)
        if (_playbackState.value.isPlaying) {
            avPlayer?.rate = playbackSpeed
        }
    }

    override fun setOnTrackEndedListener(listener: () -> Unit) {
        onEnded = listener
    }

    override suspend fun scanLocalAudio(customFolderPath: String?): List<Track> = emptyList()
    override suspend fun scanCastDevices() {}
    override suspend fun connectCastDevice(device: CastDevice) { _activeCastDevice.value = device }
    override suspend fun disconnectCast() { _activeCastDevice.value = null }
    override suspend fun scheduleBackgroundDownload(
        track: Track,
        downloadUrl: String,
        destinationPath: String,
        wifiOnly: Boolean
    ): Boolean = false
}

fun MainViewController(): UIViewController {
    val controller = NavifoniumController(IosPlatformBridge())
    return ComposeUIViewController {
        NavifoniumRoot(controller = controller)
    }
}
