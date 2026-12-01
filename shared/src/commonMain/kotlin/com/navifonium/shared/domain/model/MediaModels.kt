package com.navifonium.shared.domain.model

import com.navifonium.shared.platform.currentTimeMillis
import kotlinx.serialization.Serializable

@Serializable
enum class SourceType {
    NAVIDROME,
    OPENSUBSONIC,
    LOCAL,
    RADIO,
    DEMO
}

@Serializable
enum class OfflineStatus {
    NONE,
    QUEUED,
    DOWNLOADING,
    CACHED,
    FAILED
}

@Serializable
data class ServerConfig(
    val id: String,
    val name: String,
    val baseUrl: String,
    val username: String,
    val password: String = "",
    val apiKey: String = "",
    val sourceType: SourceType = SourceType.NAVIDROME,
    val isEnabled: Boolean = true,
    val isPrimary: Boolean = false,
    val useNavidromeNativeApi: Boolean = true,
    val selectedLibraryIds: List<String> = emptyList(),
    val lastSyncEpochMs: Long = 0L,
    val serverVersion: String = ""
)

@Serializable
data class Track(
    val id: String,
    val serverId: String,
    val remoteId: String,
    val sourceType: SourceType,
    val title: String,
    val artist: String,
    val albumArtist: String = artist,
    val album: String,
    val albumId: String,
    val artistId: String,
    val trackNumber: Int = 0,
    val discNumber: Int = 1,
    val year: Int = 0,
    val genre: String = "",
    val mood: String = "",
    val composer: String = "",
    val bpm: Int = 0,
    val durationMs: Long = 0L,
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 44100,
    val bitDepth: Int = 16,
    val format: String = "FLAC",
    val fileSizeBytes: Long = 0L,
    val path: String = "",
    val coverArtId: String? = null,
    val coverArtUrl: String? = null,
    val streamUrl: String = "",
    val starred: Boolean = false,
    val rating: Int = 0,
    val playCount: Int = 0,
    val lastPlayedEpochMs: Long = 0L,
    val createdEpochMs: Long = 0L,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val replayGainTrackPeak: Float? = null,
    val replayGainAlbumPeak: Float? = null,
    val offlinePath: String? = null,
    val offlineStatus: OfflineStatus = OfflineStatus.NONE,
    val lyricsText: String? = null
) {
    val isOfflineAvailable: Boolean
        get() = (offlineStatus == OfflineStatus.CACHED && !offlinePath.isNullOrBlank()) ||
            sourceType == SourceType.LOCAL ||
            sourceType == SourceType.DEMO

    val techBadge: String
        get() = buildString {
            append(format.uppercase().ifBlank { "AUDIO" })
            if (bitDepth > 16 || sampleRateHz > 48000) {
                val khzWhole = sampleRateHz / 1000
                val khzDec = (sampleRateHz % 1000) / 100
                append(" ${bitDepth}-bit / ${khzWhole}.${khzDec} kHz")
            } else if (bitrateKbps > 0) {
                append(" ${bitrateKbps} kbps")
            }
        }
}

@Serializable
data class Album(
    val id: String,
    val serverId: String,
    val remoteId: String,
    val sourceType: SourceType,
    val name: String,
    val artist: String,
    val artistId: String,
    val year: Int = 0,
    val genre: String = "",
    val trackCount: Int = 0,
    val durationMs: Long = 0L,
    val coverArtId: String? = null,
    val coverArtUrl: String? = null,
    val accentHex: Long = 0xFF38BDF8L,
    val starred: Boolean = false,
    val rating: Int = 0,
    val playCount: Int = 0,
    val createdEpochMs: Long = 0L
)

@Serializable
data class Artist(
    val id: String,
    val serverId: String,
    val remoteId: String,
    val sourceType: SourceType,
    val name: String,
    val albumCount: Int = 0,
    val coverArtId: String? = null,
    val coverArtUrl: String? = null,
    val starred: Boolean = false,
    val rating: Int = 0,
    val biography: String = ""
)

@Serializable
data class Playlist(
    val id: String,
    val serverId: String,
    val remoteId: String,
    val sourceType: SourceType,
    val name: String,
    val comment: String = "",
    val owner: String = "",
    val isPublic: Boolean = false,
    val songCount: Int = 0,
    val durationMs: Long = 0L,
    val coverArtId: String? = null,
    val coverArtUrl: String? = null,
    val trackIds: List<String> = emptyList(),
    val createdEpochMs: Long = 0L,
    val changedEpochMs: Long = 0L
)

@Serializable
data class RadioStation(
    val id: String,
    val serverId: String = "local",
    val name: String,
    val streamUrl: String,
    val homepageUrl: String = "",
    val genre: String = "",
    val bitrateKbps: Int = 128,
    val coverArtUrl: String? = null,
    val isFavorite: Boolean = false
)

@Serializable
data class Bookmark(
    val id: String,
    val trackId: String,
    val trackTitle: String,
    val positionMs: Long,
    val comment: String = "",
    val createdEpochMs: Long = currentTimeMillis()
)

@Serializable
data class LyricsLine(
    val timeMs: Long,
    val text: String
)

@Serializable
data class LyricsData(
    val trackId: String,
    val syncedLines: List<LyricsLine> = emptyList(),
    val plainText: String = "",
    val source: String = "OpenSubsonic"
) {
    val isSynced: Boolean get() = syncedLines.isNotEmpty()
    val hasContent: Boolean get() = syncedLines.isNotEmpty() || plainText.isNotBlank()
}

@Serializable
data class QueueSnapshot(
    val id: String,
    val name: String,
    val trackIds: List<String>,
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val createdEpochMs: Long = currentTimeMillis()
)
