package com.navifonium.shared.demo

import com.navifonium.shared.domain.model.*
import com.navifonium.shared.platform.currentTimeMillis
import kotlin.math.*

data class DemoCatalogBundle(
    val artists: List<Artist>,
    val albums: List<Album>,
    val tracks: List<Track>,
    val playlists: List<Playlist>,
    val radioStations: List<RadioStation>
)

/**
 * Rich built-in Demo Mode with audiophile metadata, synced LRC lyrics,
 * and a pure-Kotlin polyphonic WAV synthesizer so users can test playback,
 * 64-bit EQ/DSP, lyrics karaoke, queue snapshots, and smart playlists immediately without a server.
 */
object DemoMediaProvider {

    fun createCatalog(): DemoCatalogBundle {
        val now = currentTimeMillis()
        val day = 86_400_000L

        val artists = listOf(
            Artist("demo:artist:1", "demo", "1", SourceType.DEMO, "Aurora Synth Collective", 2, starred = true, rating = 5, biography = "Prague-born analog synth & audiophile electronic collective."),
            Artist("demo:artist:2", "demo", "2", SourceType.DEMO, "Nordic Chamber Quartet", 1, starred = true, rating = 5, biography = "24-bit/96kHz acoustic chamber & ambient jazz ensemble."),
            Artist("demo:artist:3", "demo", "3", SourceType.DEMO, "Velvet Horizon", 2, starred = false, rating = 4, biography = "Progressive rock and cinematic shoegaze."),
            Artist("demo:artist:4", "demo", "4", SourceType.DEMO, "Midnight Lo-Fi Lab", 1, starred = true, rating = 4, biography = "Warm tape-saturated chill beats for late-night coding.")
        )

        val albums = listOf(
            Album("demo:album:1", "demo", "1", SourceType.DEMO, "Neon Overdrive (24-bit Master)", "Aurora Synth Collective", "demo:artist:1", 2025, "Synthwave", 3, 72_000, accentHex = 0xFF38BDF8L, starred = true, rating = 5, playCount = 42, createdEpochMs = now - 2 * day),
            Album("demo:album:2", "demo", "2", SourceType.DEMO, "Fjord Reflections (Hi-Res)", "Nordic Chamber Quartet", "demo:artist:2", 2024, "Ambient Jazz", 3, 78_000, accentHex = 0xFF34D399L, starred = true, rating = 5, playCount = 29, createdEpochMs = now - 5 * day),
            Album("demo:album:3", "demo", "3", SourceType.DEMO, "Solaris Echoes", "Velvet Horizon", "demo:artist:3", 2021, "Progressive Rock", 2, 52_000, accentHex = 0xFFF59E0BL, starred = false, rating = 4, playCount = 15, createdEpochMs = now - 14 * day),
            Album("demo:album:4", "demo", "4", SourceType.DEMO, "Analog Rain & Coffee", "Midnight Lo-Fi Lab", "demo:artist:4", 2026, "Lo-Fi Chill", 2, 48_000, accentHex = 0xFFA78BFAL, starred = true, rating = 5, playCount = 61, createdEpochMs = now - 1 * day),
            Album("demo:album:5", "demo", "5", SourceType.DEMO, "Prague Nocturnes", "Aurora Synth Collective", "demo:artist:1", 2019, "Electronic", 2, 50_000, accentHex = 0xFFF472B6L, starred = false, rating = 4, playCount = 7, createdEpochMs = now - 40 * day)
        )

        val tracks = listOf(
            Track(
                id = "demo:track:1", serverId = "demo", remoteId = "1", sourceType = SourceType.DEMO,
                title = "Midnight Telemetry", artist = "Aurora Synth Collective", album = "Neon Overdrive (24-bit Master)",
                albumId = "demo:album:1", artistId = "demo:artist:1", trackNumber = 1, year = 2025,
                genre = "Synthwave", mood = "Energetic", composer = "K. Novak", bpm = 124,
                durationMs = 24_000L, bitrateKbps = 2950, sampleRateHz = 96000, bitDepth = 24, format = "FLAC",
                fileSizeBytes = 14_500_000L, path = "/music/Aurora/NeonOverdrive/01_Midnight_Telemetry.flac",
                starred = true, rating = 5, playCount = 18, lastPlayedEpochMs = now - day, createdEpochMs = now - 2 * day,
                replayGainTrackDb = -5.2f, replayGainAlbumDb = -4.8f, replayGainTrackPeak = 0.96f,
                offlineStatus = OfflineStatus.CACHED,
                lyricsText = """
                    [00:00.50]City lights pulse through the midnight rain
                    [00:04.20]Analog waves running through every vein
                    [00:08.00]Sixty-four bits of pure crystal sound
                    [00:12.00]Feel the low sub-bass shaking the ground
                    [00:16.20]Navifonium guides us across the night
                    [00:20.00]Lossless horizons in neon light
                """.trimIndent()
            ),
            Track(
                id = "demo:track:2", serverId = "demo", remoteId = "2", sourceType = SourceType.DEMO,
                title = "Crystal Arpeggio", artist = "Aurora Synth Collective", album = "Neon Overdrive (24-bit Master)",
                albumId = "demo:album:1", artistId = "demo:artist:1", trackNumber = 2, year = 2025,
                genre = "Synthwave", mood = "Focused", composer = "K. Novak", bpm = 128,
                durationMs = 24_000L, bitrateKbps = 2890, sampleRateHz = 96000, bitDepth = 24, format = "FLAC",
                fileSizeBytes = 13_800_000L, path = "/music/Aurora/NeonOverdrive/02_Crystal_Arpeggio.flac",
                starred = true, rating = 5, playCount = 14, lastPlayedEpochMs = now - 3 * day, createdEpochMs = now - 2 * day,
                replayGainTrackDb = -4.9f, replayGainAlbumDb = -4.8f, replayGainTrackPeak = 0.94f,
                offlineStatus = OfflineStatus.CACHED,
                lyricsText = """
                    [00:00.80]Starlight reflections on chrome and glass
                    [00:05.00]Watching the synthwave frequencies pass
                    [00:10.00]Parametric curves shaping the air
                    [00:15.00]Every harmonic crisp and clear
                    [00:19.50]Fade into the midnight atmosphere
                """.trimIndent()
            ),
            Track(
                id = "demo:track:3", serverId = "demo", remoteId = "3", sourceType = SourceType.DEMO,
                title = "Hyperdrive Coda", artist = "Aurora Synth Collective", album = "Neon Overdrive (24-bit Master)",
                albumId = "demo:album:1", artistId = "demo:artist:1", trackNumber = 3, year = 2025,
                genre = "Synthwave", mood = "Energetic", composer = "K. Novak", bpm = 132,
                durationMs = 24_000L, bitrateKbps = 2910, sampleRateHz = 96000, bitDepth = 24, format = "FLAC",
                fileSizeBytes = 14_100_000L, path = "/music/Aurora/NeonOverdrive/03_Hyperdrive_Coda.flac",
                starred = false, rating = 4, playCount = 10, lastPlayedEpochMs = now - 4 * day, createdEpochMs = now - 2 * day,
                replayGainTrackDb = -5.5f, replayGainAlbumDb = -4.8f,
                offlineStatus = OfflineStatus.CACHED
            ),
            Track(
                id = "demo:track:4", serverId = "demo", remoteId = "4", sourceType = SourceType.DEMO,
                title = "Winter Harbor", artist = "Nordic Chamber Quartet", album = "Fjord Reflections (Hi-Res)",
                albumId = "demo:album:2", artistId = "demo:artist:2", trackNumber = 1, year = 2024,
                genre = "Ambient Jazz", mood = "Chill", composer = "E. Lindqvist", bpm = 78,
                durationMs = 26_000L, bitrateKbps = 4608, sampleRateHz = 192000, bitDepth = 24, format = "FLAC",
                fileSizeBytes = 22_400_000L, path = "/music/Nordic/Fjord/01_Winter_Harbor.flac",
                starred = true, rating = 5, playCount = 12, lastPlayedEpochMs = now - 2 * day, createdEpochMs = now - 5 * day,
                replayGainTrackDb = -1.2f, replayGainAlbumDb = -1.5f, replayGainTrackPeak = 0.81f,
                offlineStatus = OfflineStatus.CACHED,
                lyricsText = """
                    [00:01.00]Silent water under northern skies
                    [00:06.50]Warm acoustic chords begin to rise
                    [00:12.00]Wide soundstage breathing soft and slow
                    [00:18.00]Reflections dancing on the snow
                """.trimIndent()
            ),
            Track(
                id = "demo:track:5", serverId = "demo", remoteId = "5", sourceType = SourceType.DEMO,
                title = "Aurora Over Bergen", artist = "Nordic Chamber Quartet", album = "Fjord Reflections (Hi-Res)",
                albumId = "demo:album:2", artistId = "demo:artist:2", trackNumber = 2, year = 2024,
                genre = "Ambient Jazz", mood = "Chill", composer = "E. Lindqvist", bpm = 84,
                durationMs = 26_000L, bitrateKbps = 4420, sampleRateHz = 192000, bitDepth = 24, format = "FLAC",
                fileSizeBytes = 21_900_000L, path = "/music/Nordic/Fjord/02_Aurora_Over_Bergen.flac",
                starred = true, rating = 5, playCount = 9, lastPlayedEpochMs = now - 6 * day, createdEpochMs = now - 5 * day,
                replayGainTrackDb = -1.8f, replayGainAlbumDb = -1.5f,
                offlineStatus = OfflineStatus.CACHED
            ),
            Track(
                id = "demo:track:6", serverId = "demo", remoteId = "6", sourceType = SourceType.DEMO,
                title = "Glass Piano Prelude", artist = "Nordic Chamber Quartet", album = "Fjord Reflections (Hi-Res)",
                albumId = "demo:album:2", artistId = "demo:artist:2", trackNumber = 3, year = 2024,
                genre = "Classical", mood = "Chill", composer = "E. Lindqvist", bpm = 72,
                durationMs = 26_000L, bitrateKbps = 4100, sampleRateHz = 96000, bitDepth = 24, format = "FLAC",
                fileSizeBytes = 19_200_000L, path = "/music/Nordic/Fjord/03_Glass_Piano_Prelude.flac",
                starred = false, rating = 4, playCount = 2, lastPlayedEpochMs = now - 20 * day, createdEpochMs = now - 5 * day,
                replayGainTrackDb = -0.9f, replayGainAlbumDb = -1.5f,
                offlineStatus = OfflineStatus.CACHED
            ),
            Track(
                id = "demo:track:7", serverId = "demo", remoteId = "7", sourceType = SourceType.DEMO,
                title = "Orbital Drift", artist = "Velvet Horizon", album = "Solaris Echoes",
                albumId = "demo:album:3", artistId = "demo:artist:3", trackNumber = 1, year = 2021,
                genre = "Progressive Rock", mood = "Epic", composer = "M. Dvorak", bpm = 118,
                durationMs = 26_000L, bitrateKbps = 1040, sampleRateHz = 44100, bitDepth = 16, format = "FLAC",
                fileSizeBytes = 10_200_000L, path = "/music/VelvetHorizon/Solaris/01_Orbital_Drift.flac",
                starred = false, rating = 4, playCount = 1, lastPlayedEpochMs = now - 35 * day, createdEpochMs = now - 14 * day,
                replayGainTrackDb = -6.8f, replayGainAlbumDb = -6.5f,
                offlineStatus = OfflineStatus.CACHED
            ),
            Track(
                id = "demo:track:8", serverId = "demo", remoteId = "8", sourceType = SourceType.DEMO,
                title = "Event Horizon Pt. II", artist = "Velvet Horizon", album = "Solaris Echoes",
                albumId = "demo:album:3", artistId = "demo:artist:3", trackNumber = 2, year = 2021,
                genre = "Progressive Rock", mood = "Energetic", composer = "M. Dvorak", bpm = 136,
                durationMs = 26_000L, bitrateKbps = 1120, sampleRateHz = 44100, bitDepth = 16, format = "FLAC",
                fileSizeBytes = 11_100_000L, path = "/music/VelvetHorizon/Solaris/02_Event_Horizon.flac",
                starred = true, rating = 5, playCount = 14, lastPlayedEpochMs = now - 12 * day, createdEpochMs = now - 14 * day,
                replayGainTrackDb = -7.1f, replayGainAlbumDb = -6.5f,
                offlineStatus = OfflineStatus.CACHED
            ),
            Track(
                id = "demo:track:9", serverId = "demo", remoteId = "9", sourceType = SourceType.DEMO,
                title = "Espresso & Vinyl Crackle", artist = "Midnight Lo-Fi Lab", album = "Analog Rain & Coffee",
                albumId = "demo:album:4", artistId = "demo:artist:4", trackNumber = 1, year = 2026,
                genre = "Lo-Fi Chill", mood = "Chill", composer = "T. Svoboda", bpm = 86,
                durationMs = 24_000L, bitrateKbps = 256, sampleRateHz = 48000, bitDepth = 16, format = "OPUS",
                fileSizeBytes = 4_200_000L, path = "/music/LoFiLab/AnalogRain/01_Espresso.opus",
                starred = true, rating = 5, playCount = 34, lastPlayedEpochMs = now - day, createdEpochMs = now - day,
                replayGainTrackDb = -3.4f, replayGainAlbumDb = -3.2f,
                offlineStatus = OfflineStatus.CACHED,
                lyricsText = """
                    [00:00.50]Soft rain tapping on the studio pane
                    [00:05.50]Warm rhodes chords easing out the strain
                    [00:11.00]Late-night focus in a steady groove
                    [00:17.00]Everything flows, nothing left to prove
                """.trimIndent()
            ),
            Track(
                id = "demo:track:10", serverId = "demo", remoteId = "10", sourceType = SourceType.DEMO,
                title = "Vltava Dusk", artist = "Midnight Lo-Fi Lab", album = "Analog Rain & Coffee",
                albumId = "demo:album:4", artistId = "demo:artist:4", trackNumber = 2, year = 2026,
                genre = "Lo-Fi Chill", mood = "Chill", composer = "T. Svoboda", bpm = 90,
                durationMs = 24_000L, bitrateKbps = 256, sampleRateHz = 48000, bitDepth = 16, format = "OPUS",
                fileSizeBytes = 4_100_000L, path = "/music/LoFiLab/AnalogRain/02_Vltava_Dusk.opus",
                starred = true, rating = 4, playCount = 27, lastPlayedEpochMs = now - 2 * day, createdEpochMs = now - day,
                replayGainTrackDb = -3.1f, replayGainAlbumDb = -3.2f,
                offlineStatus = OfflineStatus.CACHED
            ),
            Track(
                id = "demo:track:11", serverId = "demo", remoteId = "11", sourceType = SourceType.DEMO,
                title = "Tram 22 at Midnight", artist = "Aurora Synth Collective", album = "Prague Nocturnes",
                albumId = "demo:album:5", artistId = "demo:artist:1", trackNumber = 1, year = 2019,
                genre = "Electronic", mood = "Focused", composer = "K. Novak", bpm = 120,
                durationMs = 25_000L, bitrateKbps = 320, sampleRateHz = 44100, bitDepth = 16, format = "MP3",
                fileSizeBytes = 5_800_000L, path = "/music/Aurora/PragueNocturnes/01_Tram_22.mp3",
                starred = false, rating = 4, playCount = 1, lastPlayedEpochMs = now - 60 * day, createdEpochMs = now - 40 * day,
                replayGainTrackDb = -4.2f, replayGainAlbumDb = -4.0f,
                offlineStatus = OfflineStatus.CACHED
            ),
            Track(
                id = "demo:track:12", serverId = "demo", remoteId = "12", sourceType = SourceType.DEMO,
                title = "Charles Bridge Echo", artist = "Aurora Synth Collective", album = "Prague Nocturnes",
                albumId = "demo:album:5", artistId = "demo:artist:1", trackNumber = 2, year = 2019,
                genre = "Electronic", mood = "Chill", composer = "K. Novak", bpm = 104,
                durationMs = 25_000L, bitrateKbps = 980, sampleRateHz = 44100, bitDepth = 16, format = "FLAC",
                fileSizeBytes = 9_600_000L, path = "/music/Aurora/PragueNocturnes/02_Charles_Bridge.flac",
                starred = true, rating = 5, playCount = 6, lastPlayedEpochMs = now - 10 * day, createdEpochMs = now - 40 * day,
                replayGainTrackDb = -3.8f, replayGainAlbumDb = -4.0f,
                offlineStatus = OfflineStatus.CACHED
            )
        )

        val playlists = listOf(
            Playlist(
                id = "demo:pl:1", serverId = "demo", remoteId = "1", sourceType = SourceType.DEMO,
                name = "Audiophile Reference Test", comment = "Curated Hi-Res tracks for EQ & DAC evaluation",
                owner = "Navifonium", isPublic = true, songCount = 5, durationMs = 126_000L,
                trackIds = listOf("demo:track:1", "demo:track:4", "demo:track:8", "demo:track:9", "demo:track:12")
            ),
            Playlist(
                id = "demo:pl:2", serverId = "demo", remoteId = "2", sourceType = SourceType.DEMO,
                name = "Late Night Coding", comment = "Synthwave & Lo-Fi focus mix",
                owner = "Navifonium", isPublic = true, songCount = 4, durationMs = 96_000L,
                trackIds = listOf("demo:track:2", "demo:track:9", "demo:track:10", "demo:track:11")
            )
        )

        val radioStations = listOf(
            RadioStation("radio:somafm_groovesalad", "local", "SomaFM — Groove Salad", "https://ice1.somafm.com/groovesalad-128-mp3", "https://somafm.com/groovesalad/", "Ambient / Downtempo", 128, isFavorite = true),
            RadioStation("radio:somafm_defcon", "local", "SomaFM — DEF CON Radio", "https://ice1.somafm.com/defcon-128-mp3", "https://somafm.com/defcon/", "Electronic / Hacker", 128, isFavorite = true),
            RadioStation("radio:somafm_dronezone", "local", "SomaFM — Drone Zone", "https://ice1.somafm.com/dronezone-128-mp3", "https://somafm.com/dronezone/", "Ambient / Space", 128, isFavorite = false),
            RadioStation("radio:radio_paradise", "local", "Radio Paradise — Main Mix (FLAC/AAC)", "https://stream.radioparadise.com/aac-320", "https://radioparadise.com/", "Eclectic Rock", 320, isFavorite = true)
        )

        return DemoCatalogBundle(artists, albums, tracks, playlists, radioStations)
    }

    /**
     * Synthesizes a genuine musical stereo 16-bit 44.1kHz WAV track unique to each demo track ID
     * (warm electric-piano / synth chord progression + soft bass + melodic arpeggio).
     */
    fun synthesizeDemoWavBytes(track: Track): ByteArray {
        val sampleRate = 44100
        val channels = 2
        val durationSec = (track.durationMs / 1000L).coerceIn(12L, 30L).toInt()
        val totalSamples = sampleRate * durationSec
        val dataSize = totalSamples * channels * 2
        val out = ByteArray(44 + dataSize)

        // WAV RIFF header
        fun writeAscii(offset: Int, s: String) { for (i in s.indices) out[offset + i] = s[i].code.toByte() }
        fun writeIntLe(offset: Int, v: Int) {
            out[offset] = (v and 0xFF).toByte()
            out[offset + 1] = ((v ushr 8) and 0xFF).toByte()
            out[offset + 2] = ((v ushr 16) and 0xFF).toByte()
            out[offset + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        fun writeShortLe(offset: Int, v: Int) {
            out[offset] = (v and 0xFF).toByte()
            out[offset + 1] = ((v ushr 8) and 0xFF).toByte()
        }

        writeAscii(0, "RIFF")
        writeIntLe(4, 36 + dataSize)
        writeAscii(8, "WAVE")
        writeAscii(12, "fmt ")
        writeIntLe(16, 16)
        writeShortLe(20, 1) // PCM
        writeShortLe(22, channels)
        writeIntLe(24, sampleRate)
        writeIntLe(28, sampleRate * channels * 2)
        writeShortLe(32, channels * 2)
        writeShortLe(34, 16)
        writeAscii(36, "data")
        writeIntLe(40, dataSize)

        val seed = (track.remoteId.toIntOrNull() ?: track.id.hashCode()).let { abs(it) }
        val chordSets = listOf(
            listOf(doubleArrayOf(220.0, 261.63, 329.63, 392.0), doubleArrayOf(174.61, 220.0, 261.63, 329.63), doubleArrayOf(130.81, 196.0, 261.63, 329.63), doubleArrayOf(196.0, 246.94, 293.66, 392.0)),
            listOf(doubleArrayOf(146.83, 220.0, 261.63, 329.63), doubleArrayOf(196.0, 246.94, 329.63, 392.0), doubleArrayOf(164.81, 246.94, 293.66, 392.0), doubleArrayOf(220.0, 261.63, 329.63, 440.0)),
            listOf(doubleArrayOf(164.81, 196.0, 246.94, 329.63), doubleArrayOf(130.81, 196.0, 246.94, 329.63), doubleArrayOf(146.83, 220.0, 293.66, 369.99), doubleArrayOf(196.0, 246.94, 293.66, 392.0))
        )
        val chords = chordSets[seed % chordSets.size]
        val bpm = (if (track.bpm > 0) track.bpm else 108).toDouble()
        val beatSec = 60.0 / bpm
        val barSec = beatSec * 4.0

        var idx = 44
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val barIdx = ((t / barSec).toInt()) % chords.size
            val barPos = t % barSec
            val chord = chords[barIdx]

            // Soft pad envelope per bar
            val padEnv = sin(PI * (barPos / barSec).coerceIn(0.0, 1.0)).pow(0.45)
            // Global fade in / fade out
            val fadeIn = (t / 0.6).coerceIn(0.0, 1.0)
            val fadeOut = ((durationSec - t) / 1.0).coerceIn(0.0, 1.0)
            val masterEnv = fadeIn * fadeOut

            // Warm stereo chord pad + harmonic overtones
            var padL = 0.0
            var padR = 0.0
            for (n in chord.indices) {
                val f = chord[n]
                val detune = 1.0 + (n - 1.5) * 0.0018
                padL += sin(2.0 * PI * f * t) * 0.14 + sin(2.0 * PI * f * 2.0 * t) * 0.035
                padR += sin(2.0 * PI * f * detune * t + 0.4) * 0.14 + sin(2.0 * PI * f * 2.0 * detune * t) * 0.035
            }

            // Deep sub-bass on root note
            val bassFreq = chord[0] * 0.5
            val beatPos = t % beatSec
            val bassEnv = exp(-beatPos * 3.5)
            val bass = sin(2.0 * PI * bassFreq * t) * 0.24 * bassEnv

            // Melodic arpeggio
            val eighthSec = beatSec * 0.5
            val stepIdx = ((t / eighthSec).toInt() + seed) % chord.size
            val stepPos = t % eighthSec
            val arpEnv = exp(-stepPos * 9.0)
            val arpFreq = chord[stepIdx] * 2.0
            val arp = (sin(2.0 * PI * arpFreq * t) + 0.25 * sin(2.0 * PI * arpFreq * 3.0 * t)) * 0.14 * arpEnv
            val pan = 0.5 + 0.35 * sin(2.0 * PI * 0.25 * t)

            val left = ((padL * padEnv + bass + arp * (1.0 - pan)) * masterEnv).coerceIn(-0.95, 0.95)
            val right = ((padR * padEnv + bass + arp * pan) * masterEnv).coerceIn(-0.95, 0.95)

            val l16 = (left * 32767.0).roundToInt().coerceIn(-32768, 32767)
            val r16 = (right * 32767.0).roundToInt().coerceIn(-32768, 32767)
            out[idx++] = (l16 and 0xFF).toByte()
            out[idx++] = ((l16 ushr 8) and 0xFF).toByte()
            out[idx++] = (r16 and 0xFF).toByte()
            out[idx++] = ((r16 ushr 8) and 0xFF).toByte()
        }
        return out
    }
}
