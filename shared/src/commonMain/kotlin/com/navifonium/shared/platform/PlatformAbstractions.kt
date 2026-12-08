package com.navifonium.shared.platform

import com.navifonium.shared.domain.model.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.Serializable

expect fun currentTimeMillis(): Long
expect fun platformName(): String
expect fun isAndroidPlatform(): Boolean

@Serializable
enum class CastProtocol {
    LOCAL_DEVICE,
    CHROMECAST,
    UPNP_DLNA
}

@Serializable
data class CastDevice(
    val id: String,
    val name: String,
    val protocol: CastProtocol,
    val manufacturer: String = "",
    val controlUrl: String = "",
    val isConnected: Boolean = false
)

@Serializable
data class NetworkState(
    val isOnline: Boolean = true,
    val isWifi: Boolean = true,
    val wifiSsid: String? = null
)

data class EnginePlaybackState(
    val currentTrackId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val audioOutputType: AudioOutputType = AudioOutputType.SPEAKER,
    val audioOutputName: String = "System Output",
    val isBitPerfectActive: Boolean = false,
    val errorMessage: String? = null
)

data class DownloadResultEvent(
    val trackId: String,
    val destinationPath: String,
    val success: Boolean,
    val errorMessage: String? = null
)

interface PlatformBridge {
    val playbackState: StateFlow<EnginePlaybackState>
    val networkState: StateFlow<NetworkState>
    val castDevices: StateFlow<List<CastDevice>>
    val activeCastDevice: StateFlow<CastDevice?>
    val downloadResults: SharedFlow<DownloadResultEvent>
        get() = EmptyDownloadResultsFlow

    fun readTextFile(relativePath: String): String?
    fun writeTextFile(relativePath: String, content: String)
    fun offlineCacheFilePath(trackId: String, extension: String): String
    fun fileExists(absolutePath: String): Boolean
    fun fileSizeBytes(absolutePath: String): Long
    fun writeBinaryFile(absolutePath: String, bytes: ByteArray)
    fun deleteFile(absolutePath: String): Boolean
    fun totalCacheSizeBytes(): Long
    fun clearOfflineCacheFiles()

    fun playTrack(track: Track, resolvedUri: String, startPositionMs: Long = 0L)
    fun pause()
    fun resume()
    fun stop()
    fun seekTo(positionMs: Long)
    fun setVolume(volume: Float)
    fun updateDspSettings(settings: DspSettings, track: Track? = null)
    fun setOnTrackEndedListener(listener: () -> Unit)

    suspend fun scanLocalAudio(customFolderPath: String? = null): List<Track>
    suspend fun scanCastDevices()
    suspend fun connectCastDevice(device: CastDevice)
    suspend fun disconnectCast()
    suspend fun scheduleBackgroundDownload(
        track: Track,
        downloadUrl: String,
        destinationPath: String,
        wifiOnly: Boolean = true
    ): Boolean
    fun applySystemLanguage(languageCode: String) {}
}

private val EmptyDownloadResultsFlow: SharedFlow<DownloadResultEvent> =
    MutableSharedFlow<DownloadResultEvent>().asSharedFlow()

/**
 * Pure Kotlin RFC 1321 MD5 implementation (works across Android, Desktop JVM, and iOS).
 */
object PureMd5 {
    private val shiftAmounts = intArrayOf(
        7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
        5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
        4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
        6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21
    )

    private val tableT = IntArray(64) { i ->
        ((1L shl 32) * kotlin.math.abs(kotlin.math.sin((i + 1).toDouble()))).toLong().toInt()
    }

    fun hex(input: String): String {
        val message = input.encodeToByteArray()
        val msgLen = message.size
        val numBlocks = ((msgLen + 8) ushr 6) + 1
        val totalLen = numBlocks shl 6
        val padded = ByteArray(totalLen)
        message.copyInto(padded)
        padded[msgLen] = 0x80.toByte()

        val bitLen = msgLen.toLong() shl 3
        for (i in 0 until 8) {
            padded[totalLen - 8 + i] = ((bitLen ushr (8 * i)) and 0xFF).toByte()
        }

        var a = 0x67452301
        var b = 0xefcdab89L.toInt()
        var c = 0x98badcfeL.toInt()
        var d = 0x10325476

        val buffer = IntArray(16)
        for (block in 0 until numBlocks) {
            val offset = block shl 6
            for (j in 0 until 16) {
                val idx = offset + (j shl 2)
                buffer[j] = (padded[idx].toInt() and 0xFF) or
                    ((padded[idx + 1].toInt() and 0xFF) shl 8) or
                    ((padded[idx + 2].toInt() and 0xFF) shl 16) or
                    ((padded[idx + 3].toInt() and 0xFF) shl 24)
            }
            var aa = a
            var bb = b
            var cc = c
            var dd = d
            for (j in 0 until 64) {
                val f: Int
                val g: Int
                when (j ushr 4) {
                    0 -> { f = (bb and cc) or (bb.inv() and dd); g = j }
                    1 -> { f = (dd and bb) or (dd.inv() and cc); g = (5 * j + 1) and 15 }
                    2 -> { f = bb xor cc xor dd; g = (3 * j + 5) and 15 }
                    else -> { f = cc xor (bb or dd.inv()); g = (7 * j) and 15 }
                }
                val temp = dd
                dd = cc
                cc = bb
                val sum = aa + f + tableT[j] + buffer[g]
                val s = shiftAmounts[j]
                bb += (sum shl s) or (sum ushr (32 - s))
                aa = temp
            }
            a += aa
            b += bb
            c += cc
            d += dd
        }

        val digest = ByteArray(16)
        val state = intArrayOf(a, b, c, d)
        for (i in 0 until 4) {
            val n = state[i]
            digest[i * 4] = (n and 0xFF).toByte()
            digest[i * 4 + 1] = ((n ushr 8) and 0xFF).toByte()
            digest[i * 4 + 2] = ((n ushr 16) and 0xFF).toByte()
            digest[i * 4 + 3] = ((n ushr 24) and 0xFF).toByte()
        }
        val hexChars = "0123456789abcdef"
        return buildString(32) {
            for (byte in digest) {
                val v = byte.toInt() and 0xFF
                append(hexChars[v ushr 4])
                append(hexChars[v and 0x0F])
            }
        }
    }
}
