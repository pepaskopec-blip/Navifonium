package com.navifonium.shared.network

import com.navifonium.shared.domain.model.*
import com.navifonium.shared.platform.PureMd5
import com.navifonium.shared.platform.currentTimeMillis
import io.ktor.client.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.random.Random

@Serializable
data class SubsonicEnvelope(
    @SerialName("subsonic-response") val response: SubsonicResponse? = null
)

@Serializable
data class SubsonicResponse(
    val status: String = "",
    val version: String = "",
    val type: String = "",
    val serverVersion: String = "",
    val openSubsonic: Boolean = false,
    val error: SubsonicError? = null,
    val albumList2: AlbumList2Dto? = null,
    val album: AlbumDetailDto? = null,
    val artists: ArtistsDto? = null,
    val playlists: PlaylistsDto? = null,
    val playlist: PlaylistDetailDto? = null,
    val internetRadioStations: RadioStationsDto? = null,
    val lyricsList: LyricsListDto? = null,
    val lyrics: PlainLyricsDto? = null,
    val playQueue: PlayQueueDto? = null,
    val bookmarks: BookmarksDto? = null
)

@Serializable
data class SubsonicError(val code: Int = 0, val message: String = "")

@Serializable
data class AlbumList2Dto(val album: List<AlbumDto> = emptyList())

@Serializable
data class AlbumDto(
    val id: String = "",
    val name: String = "",
    val artist: String = "",
    val artistId: String = "",
    val coverArt: String? = null,
    val songCount: Int = 0,
    val duration: Int = 0,
    val playCount: Int = 0,
    val year: Int = 0,
    val genre: String = "",
    val starred: String? = null,
    val userRating: Int = 0
)

@Serializable
data class AlbumDetailDto(
    val id: String = "",
    val name: String = "",
    val artist: String = "",
    val artistId: String = "",
    val coverArt: String? = null,
    val songCount: Int = 0,
    val duration: Int = 0,
    val year: Int = 0,
    val genre: String = "",
    val song: List<SongDto> = emptyList()
)

@Serializable
data class ReplayGainDto(
    val trackGain: Float? = null,
    val albumGain: Float? = null,
    val trackPeak: Float? = null,
    val albumPeak: Float? = null
)

@Serializable
data class SongDto(
    val id: String = "",
    val title: String = "",
    val album: String = "",
    val albumId: String = "",
    val artist: String = "",
    val artistId: String = "",
    val track: Int = 0,
    val discNumber: Int = 1,
    val year: Int = 0,
    val genre: String = "",
    val coverArt: String? = null,
    val size: Long = 0L,
    val suffix: String = "flac",
    val duration: Int = 0,
    val bitRate: Int = 0,
    val samplingRate: Int = 44100,
    val bitDepth: Int = 16,
    val bpm: Int = 0,
    val path: String = "",
    val playCount: Int = 0,
    val starred: String? = null,
    val userRating: Int = 0,
    val replayGain: ReplayGainDto? = null,
    val moods: List<String> = emptyList()
)

@Serializable
data class ArtistsDto(val index: List<ArtistIndexDto> = emptyList())

@Serializable
data class ArtistIndexDto(val name: String = "", val artist: List<ArtistDto> = emptyList())

@Serializable
data class ArtistDto(
    val id: String = "",
    val name: String = "",
    val coverArt: String? = null,
    val albumCount: Int = 0,
    val starred: String? = null,
    val userRating: Int = 0
)

@Serializable
data class PlaylistsDto(val playlist: List<PlaylistDto> = emptyList())

@Serializable
data class PlaylistDto(
    val id: String = "",
    val name: String = "",
    val comment: String = "",
    val owner: String = "",
    val public: Boolean = false,
    val songCount: Int = 0,
    val duration: Int = 0,
    val coverArt: String? = null
)

@Serializable
data class PlaylistDetailDto(
    val id: String = "",
    val name: String = "",
    val comment: String = "",
    val owner: String = "",
    val public: Boolean = false,
    val songCount: Int = 0,
    val duration: Int = 0,
    val coverArt: String? = null,
    val entry: List<SongDto> = emptyList()
)

@Serializable
data class RadioStationsDto(val internetRadioStation: List<RadioStationDto> = emptyList())

@Serializable
data class RadioStationDto(
    val id: String = "",
    val name: String = "",
    val streamUrl: String = "",
    val homePageUrl: String = ""
)

@Serializable
data class LyricsListDto(val structuredLyrics: List<StructuredLyricsDto> = emptyList())

@Serializable
data class StructuredLyricsDto(
    val synced: Boolean = false,
    val lang: String = "",
    val line: List<StructuredLyricsLineDto> = emptyList()
)

@Serializable
data class StructuredLyricsLineDto(val start: Long? = null, val value: String = "")

@Serializable
data class PlainLyricsDto(val artist: String = "", val title: String = "", val value: String = "")

@Serializable
data class PlayQueueDto(
    val current: String? = null,
    val position: Long = 0L,
    val entry: List<SongDto> = emptyList()
)

@Serializable
data class BookmarksDto(val bookmark: List<BookmarkDto> = emptyList())

@Serializable
data class BookmarkDto(
    val position: Long = 0L,
    val comment: String = "",
    val entry: SongDto? = null
)

data class ServerSyncBundle(
    val serverVersion: String,
    val artists: List<Artist>,
    val albums: List<Album>,
    val tracks: List<Track>,
    val playlists: List<Playlist>,
    val radioStations: List<RadioStation>
)

/**
 * Full KMP OpenSubsonic v1.16.1+ & Navidrome API client using Ktor.
 */
class OpenSubsonicClient(
    private val httpClient: HttpClient = HttpClient {
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                isLenient = true
                coerceInputValues = true
            })
        }
    }
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun buildAuthParams(server: ServerConfig): Map<String, String> {
        val base = mutableMapOf(
            "u" to server.username,
            "v" to "1.16.1",
            "c" to "Navifonium",
            "f" to "json"
        )
        if (server.apiKey.isNotBlank()) {
            base["apiKey"] = server.apiKey
        } else {
            val salt = generateSalt()
            val token = PureMd5.hex(server.password + salt)
            base["s"] = salt
            base["t"] = token
        }
        return base
    }

    private fun generateSalt(): String {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        return buildString(10) {
            repeat(10) { append(chars[Random.nextInt(chars.length)]) }
        }
    }

    fun normalizeBaseUrl(url: String): String = url.trim().trimEnd('/')

    fun buildUrl(server: ServerConfig, endpoint: String, extraParams: Map<String, String> = emptyMap()): String {
        val base = normalizeBaseUrl(server.baseUrl)
        val params = buildAuthParams(server) + extraParams
        val query = params.entries.joinToString("&") { (k, v) ->
            "${k.encodeURLParameter()}=${v.encodeURLParameter()}"
        }
        return "$base/rest/$endpoint.view?$query"
    }

    fun buildCoverArtUrl(server: ServerConfig, coverArtId: String?, size: Int = 512): String? {
        if (coverArtId.isNullOrBlank()) return null
        return buildUrl(server, "getCoverArt", mapOf("id" to coverArtId, "size" to size.toString()))
    }

    fun buildStreamUrl(
        server: ServerConfig,
        remoteTrackId: String,
        transcode: TranscodeProfile = TranscodeProfile()
    ): String {
        val params = mutableMapOf("id" to remoteTrackId)
        if (transcode.format != TranscodeFormat.ORIGINAL) {
            params["format"] = transcode.format.subsonicValue
            if (transcode.maxBitrateKbps > 0) {
                params["maxBitRate"] = transcode.maxBitrateKbps.toString()
            }
        }
        return buildUrl(server, "stream", params)
    }

    private suspend fun getSubsonic(server: ServerConfig, endpoint: String, params: Map<String, String> = emptyMap()): SubsonicResponse {
        val url = buildUrl(server, endpoint, params)
        val body = httpClient.get(url).bodyAsText()
        val envelope = json.decodeFromString<SubsonicEnvelope>(body)
        val resp = envelope.response ?: error("Invalid Subsonic response from $endpoint")
        if (resp.status != "ok") {
            error(resp.error?.message ?: "Subsonic error ${resp.error?.code} on $endpoint")
        }
        return resp
    }

    suspend fun ping(server: ServerConfig): Result<String> = runCatching {
        val resp = getSubsonic(server, "ping")
        buildString {
            append(resp.type.ifBlank { "OpenSubsonic" })
            if (resp.serverVersion.isNotBlank()) append(" ${resp.serverVersion}")
            else if (resp.version.isNotBlank()) append(" v${resp.version}")
        }
    }

    suspend fun syncFullLibrary(server: ServerConfig): Result<ServerSyncBundle> = runCatching {
        val pingResp = getSubsonic(server, "ping")
        val version = pingResp.serverVersion.ifBlank { pingResp.version }

        val artistsResp = runCatching { getSubsonic(server, "getArtists") }.getOrNull()
        val artists = artistsResp?.artists?.index.orEmpty()
            .flatMap { it.artist }
            .map { dto ->
                Artist(
                    id = "${server.id}:artist:${dto.id}",
                    serverId = server.id,
                    remoteId = dto.id,
                    sourceType = server.sourceType,
                    name = dto.name,
                    albumCount = dto.albumCount,
                    coverArtId = dto.coverArt,
                    coverArtUrl = buildCoverArtUrl(server, dto.coverArt),
                    starred = dto.starred != null,
                    rating = dto.userRating
                )
            }

        val albumDtos = mutableListOf<AlbumDto>()
        var offset = 0
        val pageSize = 200
        while (offset < 2000) {
            val page = getSubsonic(
                server,
                "getAlbumList2",
                mapOf("type" to "alphabeticalByName", "size" to pageSize.toString(), "offset" to offset.toString())
            ).albumList2?.album.orEmpty()
            albumDtos += page
            if (page.size < pageSize) break
            offset += pageSize
        }

        val albums = mutableListOf<Album>()
        val tracks = mutableListOf<Track>()

        for (aDto in albumDtos) {
            val albumId = "${server.id}:album:${aDto.id}"
            albums += Album(
                id = albumId,
                serverId = server.id,
                remoteId = aDto.id,
                sourceType = server.sourceType,
                name = aDto.name,
                artist = aDto.artist,
                artistId = "${server.id}:artist:${aDto.artistId}",
                year = aDto.year,
                genre = aDto.genre,
                trackCount = aDto.songCount,
                durationMs = aDto.duration * 1000L,
                coverArtId = aDto.coverArt,
                coverArtUrl = buildCoverArtUrl(server, aDto.coverArt),
                starred = aDto.starred != null,
                rating = aDto.userRating,
                playCount = aDto.playCount,
                createdEpochMs = currentTimeMillis()
            )
            val detail = runCatching { getSubsonic(server, "getAlbum", mapOf("id" to aDto.id)).album }.getOrNull()
            detail?.song.orEmpty().forEach { sDto ->
                tracks += mapSongDto(server, sDto)
            }
        }

        val playlistsResp = runCatching { getSubsonic(server, "getPlaylists") }.getOrNull()
        val playlists = playlistsResp?.playlists?.playlist.orEmpty().map { pDto ->
            val pDetail = runCatching { getSubsonic(server, "getPlaylist", mapOf("id" to pDto.id)).playlist }.getOrNull()
            Playlist(
                id = "${server.id}:playlist:${pDto.id}",
                serverId = server.id,
                remoteId = pDto.id,
                sourceType = server.sourceType,
                name = pDto.name,
                comment = pDto.comment,
                owner = pDto.owner,
                isPublic = pDto.public,
                songCount = pDto.songCount,
                durationMs = pDto.duration * 1000L,
                coverArtId = pDto.coverArt,
                coverArtUrl = buildCoverArtUrl(server, pDto.coverArt),
                trackIds = pDetail?.entry.orEmpty().map { "${server.id}:track:${it.id}" }
            )
        }

        val radiosResp = runCatching { getSubsonic(server, "getInternetRadioStations") }.getOrNull()
        val radios = radiosResp?.internetRadioStations?.internetRadioStation.orEmpty().map { r ->
            RadioStation(
                id = "${server.id}:radio:${r.id}",
                serverId = server.id,
                name = r.name,
                streamUrl = r.streamUrl,
                homepageUrl = r.homePageUrl
            )
        }

        ServerSyncBundle(version, artists, albums, tracks, playlists, radios)
    }

    private fun mapSongDto(server: ServerConfig, s: SongDto): Track = Track(
        id = "${server.id}:track:${s.id}",
        serverId = server.id,
        remoteId = s.id,
        sourceType = server.sourceType,
        title = s.title,
        artist = s.artist,
        albumArtist = s.artist,
        album = s.album,
        albumId = "${server.id}:album:${s.albumId}",
        artistId = "${server.id}:artist:${s.artistId}",
        trackNumber = s.track,
        discNumber = s.discNumber.coerceAtLeast(1),
        year = s.year,
        genre = s.genre,
        mood = s.moods.firstOrNull().orEmpty(),
        bpm = s.bpm,
        durationMs = s.duration * 1000L,
        bitrateKbps = s.bitRate,
        sampleRateHz = if (s.samplingRate > 0) s.samplingRate else 44100,
        bitDepth = if (s.bitDepth > 0) s.bitDepth else 16,
        format = s.suffix.uppercase().ifBlank { "AUDIO" },
        fileSizeBytes = s.size,
        path = s.path,
        coverArtId = s.coverArt,
        coverArtUrl = buildCoverArtUrl(server, s.coverArt),
        streamUrl = buildStreamUrl(server, s.id),
        starred = s.starred != null,
        rating = s.userRating,
        playCount = s.playCount,
        replayGainTrackDb = s.replayGain?.trackGain,
        replayGainAlbumDb = s.replayGain?.albumGain,
        replayGainTrackPeak = s.replayGain?.trackPeak,
        replayGainAlbumPeak = s.replayGain?.albumPeak
    )

    suspend fun setStarred(server: ServerConfig, remoteTrackId: String, starred: Boolean) {
        runCatching {
            getSubsonic(server, if (starred) "star" else "unstar", mapOf("id" to remoteTrackId))
        }
    }

    suspend fun setRating(server: ServerConfig, remoteTrackId: String, rating: Int) {
        runCatching {
            getSubsonic(server, "setRating", mapOf("id" to remoteTrackId, "rating" to rating.coerceIn(0, 5).toString()))
        }
    }

    suspend fun scrobble(server: ServerConfig, remoteTrackId: String, submission: Boolean = true) {
        runCatching {
            getSubsonic(
                server,
                "scrobble",
                mapOf(
                    "id" to remoteTrackId,
                    "submission" to submission.toString(),
                    "time" to currentTimeMillis().toString()
                )
            )
        }
    }

    suspend fun fetchLyrics(server: ServerConfig, track: Track): LyricsData? {
        // OpenSubsonic structured lyrics first
        val structured = runCatching {
            getSubsonic(server, "getLyricsBySongId", mapOf("id" to track.remoteId))
                .lyricsList?.structuredLyrics?.firstOrNull()
        }.getOrNull()

        if (structured != null && structured.line.isNotEmpty()) {
            val lines = structured.line.mapNotNull { l ->
                l.start?.let { LyricsLine(it, l.value) }
            }
            return LyricsData(
                trackId = track.id,
                syncedLines = if (structured.synced) lines else emptyList(),
                plainText = structured.line.joinToString("\n") { it.value },
                source = "OpenSubsonic"
            )
        }

        // Classic Subsonic lyrics fallback
        val plain = runCatching {
            getSubsonic(server, "getLyrics", mapOf("artist" to track.artist, "title" to track.title)).lyrics?.value
        }.getOrNull()

        return if (!plain.isNullOrBlank()) {
            LyricsData(trackId = track.id, plainText = plain, source = "Subsonic")
        } else null
    }

    suspend fun savePlayQueue(server: ServerConfig, remoteTrackIds: List<String>, currentRemoteId: String?, positionMs: Long) {
        if (remoteTrackIds.isEmpty()) return
        runCatching {
            val base = normalizeBaseUrl(server.baseUrl)
            val params = buildAuthParams(server).toMutableMap()
            currentRemoteId?.let { params["current"] = it }
            params["position"] = positionMs.toString()
            val query = params.entries.joinToString("&") { (k, v) -> "${k.encodeURLParameter()}=${v.encodeURLParameter()}" } +
                "&" + remoteTrackIds.joinToString("&") { "id=${it.encodeURLParameter()}" }
            httpClient.get("$base/rest/savePlayQueue.view?$query")
        }
    }

    suspend fun downloadBytes(url: String): ByteArray = httpClient.get(url).readRawBytes()
}
