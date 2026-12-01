package com.navifonium.shared

import androidx.compose.ui.window.ComposeUIViewController
import com.navifonium.shared.domain.model.AudioOutputType
import com.navifonium.shared.domain.model.DspSettings
import com.navifonium.shared.domain.model.Track
import com.navifonium.shared.platform.*
import com.navifonium.shared.state.NavifoniumController
import com.navifonium.shared.ui.NavifoniumRoot
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFoundation.*
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.*
import platform.UIKit.UIViewController

@OptIn(ExperimentalForeignApi::class)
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
        (content as NSString).writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)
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
        val data = bytes.usePinned { pinned ->
            NSData.dataWithBytes(pinned.addressOf(0), bytes.size.toULong())
        }
        data.writeToFile(absolutePath, atomically = true)
    }

    override fun deleteFile(absolutePath: String): Boolean =
        NSFileManager.defaultManager.removeItemAtPath(absolutePath, error = null)

    override fun totalCacheSizeBytes(): Long = 0L

    override fun clearOfflineCacheFiles() {
        NSFileManager.defaultManager.removeItemAtPath("${docsDir()}/offline_cache", error = null)
    }

    override fun playTrack(track: Track, resolvedUri: String, startPositionMs: Long) {
        val nsUrl = if (resolvedUri.startsWith("http", true)) NSURL.URLWithString(resolvedUri) else NSURL.fileURLWithPath(resolvedUri)
        if (nsUrl == null) return
        avPlayer?.pause()
        avPlayer = AVPlayer.playerWithURL(nsUrl).apply {
            if (startPositionMs > 0L) {
                seekToTime(CMTimeMakeWithSeconds(startPositionMs / 1000.0, 1000))
            }
            play()
        }
        _playbackState.update {
            it.copy(currentTrackId = track.id, isPlaying = true, positionMs = startPositionMs, durationMs = track.durationMs)
        }
    }

    override fun pause() {
        avPlayer?.pause()
        _playbackState.update { it.copy(isPlaying = false) }
    }

    override fun resume() {
        avPlayer?.play()
        _playbackState.update { it.copy(isPlaying = true) }
    }

    override fun stop() {
        avPlayer?.pause()
        avPlayer = null
        _playbackState.update { it.copy(isPlaying = false, positionMs = 0L) }
    }

    override fun seekTo(positionMs: Long) {
        avPlayer?.seekToTime(CMTimeMakeWithSeconds(positionMs / 1000.0, 1000))
        _playbackState.update { it.copy(positionMs = positionMs) }
    }

    override fun setVolume(volume: Float) {
        avPlayer?.volume = volume.coerceIn(0f, 1f)
    }

    override fun updateDspSettings(settings: DspSettings, track: Track?) {
        avPlayer?.rate = if (_playbackState.value.isPlaying) settings.playbackSpeed else 0f
    }

    override fun setOnTrackEndedListener(listener: () -> Unit) {
        onEnded = listener
    }

    override suspend fun scanLocalAudio(customFolderPath: String?): List<Track> = emptyList()
    override suspend fun scanCastDevices() {}
    override suspend fun connectCastDevice(device: CastDevice) { _activeCastDevice.value = device }
    override suspend fun disconnectCast() { _activeCastDevice.value = null }
    override suspend fun scheduleBackgroundDownload(track: Track, downloadUrl: String, destinationPath: String): Boolean = false
}

fun MainViewController(): UIViewController {
    val controller = NavifoniumController(IosPlatformBridge())
    return ComposeUIViewController {
        NavifoniumRoot(controller = controller)
    }
}
