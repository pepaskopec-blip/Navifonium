package com.navifonium.shared.network

import com.navifonium.shared.domain.lyrics.LyricsParser
import com.navifonium.shared.domain.model.*
import com.navifonium.shared.platform.PureMd5
import com.navifonium.shared.platform.currentTimeMillis
import io.ktor.client.*
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
    val created: String? = null,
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
    val created: String? = null,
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
data class GenreItemDto(val name: String = "")

@Serializable
data class ContributorDto(
    val role: String = "",
    val artist: ArtistRefDto? = null
)

@Serializable
data class ArtistRefDto(val id: String = "", val name: String = "")

@Serializable
data class SongDto(
    val id: String = "",
    val title: String = "",
    val album: String = "",
    val albumId: String = "",
    val artist: String = "",
    val displayArtist: String = "",
    val albumArtist: String = "",
    val displayAlbumArtist: String = "",
    val artistId: String = "",
    val track: Int = 0,
    val discNumber: Int = 1,
    val year: Int = 0,
    val genre: String = "",
    val genres: List<GenreItemDto> = emptyList(),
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
    val created: String? = null,
    val played: String? = null,
    val starred: String? = null,
    val userRating: Int = 0,
    val replayGain: ReplayGainDto? = null,
    val moods: List<String> = emptyList(),
    val contributors: List<ContributorDto> = emptyList()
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
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000L
            socketTimeoutMillis = 30_000L
            requestTimeoutMillis = 60_000L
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
            "v" to "1.16.1",
            "c" to "Navifonium",
            "f" to "json"
        )
        if (server.apiKey.isNotBlank()) {
            // Per OpenSubsonic apiKeyAuthentication spec, omit 'u' when authenticating via apiKey
            base["apiKey"] = server.apiKey.trim()
        } else {
            val salt = generateSalt()
            val token = PureMd5.hex(server.password + salt)
            base["u"] = server.username.trim()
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

    fun normalizeBaseUrl(url: String): String {
        var cleaned = url.trim().trimEnd('/')
        if (cleaned.isBlank()) return ""
        if (!cleaned.startsWith("http://", ignoreCase = true) && !cleaned.startsWith("https://", ignoreCase = true)) {
            val hostPart = cleaned.substringBefore('/')
            val looksLocal = hostPart.startsWith("localhost", ignoreCase = true) ||
                hostPart.startsWith("127.") ||
                hostPart.startsWith("10.") ||
                hostPart.startsWith("192.168.") ||
                hostPart.matches(Regex("""^172\.(1[6-9]|2\d|3[01])\..*""")) ||
                hostPart.contains(":")
            cleaned = (if (looksLocal) "http://" else "https://") + cleaned
        }
        if (cleaned.endsWith("/rest", ignoreCase = true)) {
            cleaned = cleaned.dropLast(5).trimEnd('/')
        }
        return cleaned
    }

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
        val httpResp = httpClient.get(url)
        if (!httpResp.status.isSuccess()) {
            error("HTTP ${httpResp.status.value} ${httpResp.status.description} on $endpoint")
        }
        val body = httpResp.bodyAsText()
        val envelope = runCatching { json.decodeFromString<SubsonicEnvelope>(body) }.getOrElse {
            error("Invalid JSON from server on $endpoint (check server URL)")
        }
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
            .distinctBy { it.id }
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
        val seenAlbumIds = HashSet<String>()
        var offset = 0
        val pageSize = 500
        while (offset < 100_000) {
            val page = getSubsonic(
                server,
                "getAlbumList2",
                mapOf("type" to "alphabeticalByName", "size" to pageSize.toString(), "offset" to offset.toString())
            ).albumList2?.album.orEmpty()
            var addedNew = 0
            for (a in page) {
                if (seenAlbumIds.add(a.id)) {
                    albumDtos += a
                    addedNew++
                }
            }
            if (page.size < pageSize || addedNew == 0) break
            offset += pageSize
        }

        val albums = albumDtos.map { aDto ->
            val albumId = "${server.id}:album:${aDto.id}"
            Album(
                id = albumId,
                serverId = server.id,
                remoteId = aDto.id,
                sourceType = server.sourceType,
                name = aDto.name,
                artist = aDto.artist,
                artistId = if (aDto.artistId.isNotBlank()) "${server.id}:artist:${aDto.artistId}" else "${server.id}:artist:name:${aDto.artist.lowercase()}",
                year = aDto.year,
                genre = aDto.genre,
                trackCount = aDto.songCount,
                durationMs = aDto.duration * 1000L,
                coverArtId = aDto.coverArt,
                coverArtUrl = buildCoverArtUrl(server, aDto.coverArt),
                starred = aDto.starred != null,
                rating = aDto.userRating,
                playCount = aDto.playCount,
                createdEpochMs = parseIso8601ToEpochMs(aDto.created) ?: 0L
            )
        }

        // Fetch album track lists concurrently with bounded parallelism (6x faster on large libraries)
        val semaphore = Semaphore(6)
        val tracks = coroutineScope {
            albumDtos.map { aDto ->
                async {
                    semaphore.withPermit {
                        val detail = runCatching { getSubsonic(server, "getAlbum", mapOf("id" to aDto.id)).album }.getOrNull()
                        detail?.song.orEmpty().map { sDto -> mapSongDto(server, sDto) }
                    }
                }
            }.awaitAll().flatten().distinctBy { it.id }
        }

        val playlistsResp = runCatching { getSubsonic(server, "getPlaylists") }.getOrNull()
        val playlists = coroutineScope {
            playlistsResp?.playlists?.playlist.orEmpty().distinctBy { it.id }.map { pDto ->
                async {
                    semaphore.withPermit {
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
                }
            }.awaitAll()
        }

        val radiosResp = runCatching { getSubsonic(server, "getInternetRadioStations") }.getOrNull()
        val radios = radiosResp?.internetRadioStations?.internetRadioStation.orEmpty().distinctBy { it.id }.map { r ->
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

    private fun mapSongDto(server: ServerConfig, s: SongDto): Track {
        val resolvedArtist = s.displayArtist.ifBlank { s.artist }
        val resolvedAlbumArtist = s.displayAlbumArtist.ifBlank { s.albumArtist }.ifBlank { resolvedArtist }
        val resolvedGenre = s.genre.ifBlank { s.genres.firstOrNull()?.name.orEmpty() }
        val composer = s.contributors
            .firstOrNull { it.role.equals("composer", ignoreCase = true) }
            ?.artist?.name.orEmpty()

        return Track(
            id = "${server.id}:track:${s.id}",
            serverId = server.id,
            remoteId = s.id,
            sourceType = server.sourceType,
            title = s.title,
            artist = resolvedArtist,
            albumArtist = resolvedAlbumArtist,
            album = s.album,
            albumId = "${server.id}:album:${s.albumId}",
            artistId = if (s.artistId.isNotBlank()) "${server.id}:artist:${s.artistId}" else "${server.id}:artist:name:${resolvedArtist.lowercase()}",
            trackNumber = s.track,
            discNumber = s.discNumber.coerceAtLeast(1),
            year = s.year,
            genre = resolvedGenre,
            mood = s.moods.firstOrNull().orEmpty(),
            composer = composer,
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
            lastPlayedEpochMs = parseIso8601ToEpochMs(s.played) ?: 0L,
            createdEpochMs = parseIso8601ToEpochMs(s.created) ?: 0L,
            replayGainTrackDb = s.replayGain?.trackGain,
            replayGainAlbumDb = s.replayGain?.albumGain,
            replayGainTrackPeak = s.replayGain?.trackPeak,
            replayGainAlbumPeak = s.replayGain?.albumPeak
        )
    }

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
        // OpenSubsonic structured lyrics first — prefer synced lyrics over unsynced
        val list = runCatching {
            getSubsonic(server, "getLyricsBySongId", mapOf("id" to track.remoteId))
                .lyricsList?.structuredLyrics.orEmpty()
        }.getOrDefault(emptyList())

        val structured = list.firstOrNull { it.synced && it.line.isNotEmpty() }
            ?: list.firstOrNull { it.line.isNotEmpty() }

        if (structured != null) {
            val lines = structured.line.mapNotNull { l ->
                l.start?.let { LyricsLine(it, l.value) }
            }.sortedBy { it.timeMs }
            val plainJoined = structured.line.joinToString("\n") { it.value }
            if (structured.synced && lines.isNotEmpty()) {
                return LyricsData(
                    trackId = track.id,
                    syncedLines = lines,
                    plainText = plainJoined,
                    source = "OpenSubsonic"
                )
            }
            // Fall back to LRC parser in case timestamps are embedded in unsynced text
            return LyricsParser.parse(track.id, plainJoined, source = "OpenSubsonic")
        }

        // Classic Subsonic lyrics fallback (also parse LRC if timestamps present)
        val plain = runCatching {
            getSubsonic(server, "getLyrics", mapOf("artist" to track.artist, "title" to track.title)).lyrics?.value
        }.getOrNull()

        return if (!plain.isNullOrBlank()) {
            LyricsParser.parse(track.id, plain, source = "Subsonic")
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

    suspend fun downloadBytes(url: String): ByteArray {
        val resp = httpClient.get(url)
        if (!resp.status.isSuccess()) {
            error("Download failed with HTTP ${resp.status.value}")
        }
        val contentType = resp.contentType()?.contentType?.lowercase().orEmpty()
        val contentSubtype = resp.contentType()?.contentSubtype?.lowercase().orEmpty()
        if (contentType == "text" || contentSubtype == "json" || contentSubtype == "xml") {
            error("Server returned $contentType/$contentSubtype instead of audio")
        }
        val bytes = resp.readRawBytes()
        if (bytes.isEmpty()) error("Server returned empty audio file")
        return bytes
    }

    companion object {
        private val isoRegex = Regex(
            """^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2})(?::(\d{2}))?(?:\.(\d+))?(Z|[+-]\d{2}:?\d{2})?)?$"""
        )

        /**
         * Pure-Kotlin ISO-8601 timestamp parser returning epoch milliseconds (e.g. "2025-11-10T14:22:05Z").
         */
        fun parseIso8601ToEpochMs(iso: String?): Long? {
            if (iso.isNullOrBlank()) return null
            val m = isoRegex.matchEntire(iso.trim()) ?: return null
            val year = m.groupValues[1].toIntOrNull() ?: return null
            val month = m.groupValues[2].toIntOrNull() ?: return null
            val day = m.groupValues[3].toIntOrNull() ?: return null
            if (month !in 1..12 || day !in 1..31) return null
            val hour = m.groupValues[4].toIntOrNull() ?: 0
            val minute = m.groupValues[5].toIntOrNull() ?: 0
            val second = m.groupValues[6].toIntOrNull() ?: 0
            val frac = m.groupValues[7]
            val millis = when {
                frac.isEmpty() -> 0L
                frac.length == 1 -> (frac.toLongOrNull() ?: 0L) * 100L
                frac.length == 2 -> (frac.toLongOrNull() ?: 0L) * 10L
                else -> frac.take(3).toLongOrNull() ?: 0L
            }
            val tz = m.groupValues[8]
            var offsetSec = 0L
            if (tz.isNotEmpty() && !tz.equals("Z", ignoreCase = true)) {
                val sign = if (tz[0] == '-') -1L else 1L
                val clean = tz.substring(1).replace(":", "")
                val tzH = clean.take(2).toLongOrNull() ?: 0L
                val tzM = clean.drop(2).take(2).toLongOrNull() ?: 0L
                offsetSec = sign * (tzH * 3600L + tzM * 60L)
            }

            // Howard Hinnant's civil-to-days algorithm (exact from 1970 onwards)
            val y = if (month <= 2) year - 1 else year
            val era = (if (y >= 0) y else y - 399) / 400
            val yoe = y - era * 400
            val doy = (153 * (month + (if (month > 2) -3 else 9)) + 2) / 5 + day - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            val days = era * 146097L + doe - 719468L
            val totalSec = days * 86_400L + hour * 3600L + minute * 60L + second - offsetSec
            return totalSec * 1000L + millis
        }
    }
}
