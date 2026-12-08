package com.navifonium.shared.domain.smart

import com.navifonium.shared.domain.model.*
import com.navifonium.shared.platform.currentTimeMillis
import kotlin.math.abs
import kotlin.random.Random

object SmartPlaylistEngine {

    fun evaluate(
        playlist: SmartPlaylist,
        allTracks: List<Track>,
        nowEpochMs: Long = currentTimeMillis()
    ): List<Track> {
        val filtered = if (playlist.rules.isEmpty()) {
            allTracks
        } else {
            allTracks.filter { track ->
                when (playlist.matchMode) {
                    SmartMatchMode.ALL -> playlist.rules.all { matchesRule(track, it, nowEpochMs) }
                    SmartMatchMode.ANY -> playlist.rules.any { matchesRule(track, it, nowEpochMs) }
                }
            }
        }

        val sorted = when (playlist.sortBy) {
            SmartSortBy.RANDOM -> filtered.shuffled()
            SmartSortBy.RECENTLY_ADDED -> filtered.sortedByDescending { it.createdEpochMs }
            SmartSortBy.MOST_PLAYED -> filtered.sortedByDescending { it.playCount }
            SmartSortBy.LEAST_PLAYED -> filtered.sortedBy { it.playCount }
            SmartSortBy.HIGHEST_RATED -> filtered.sortedWith(
                compareByDescending<Track> { it.rating }.thenByDescending { it.starred }
            )
            SmartSortBy.YEAR_DESC -> filtered.sortedByDescending { it.year }
            SmartSortBy.YEAR_ASC -> filtered.sortedBy { it.year }
            SmartSortBy.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            SmartSortBy.ARTIST_ASC -> filtered.sortedBy { it.artist.lowercase() }
            SmartSortBy.BPM_DESC -> filtered.sortedByDescending { it.bpm }
        }

        return if (playlist.limit > 0) sorted.take(playlist.limit) else sorted
    }

    fun matchesRule(track: Track, rule: SmartRule, nowEpochMs: Long): Boolean {
        val target = rule.value.trim()
        return when (rule.field) {
            SmartRuleField.TITLE -> matchString(track.title, rule.operator, target)
            SmartRuleField.ARTIST -> matchString(track.artist, rule.operator, target)
            SmartRuleField.ALBUM -> matchString(track.album, rule.operator, target)
            SmartRuleField.GENRE -> matchString(track.genre, rule.operator, target)
            SmartRuleField.MOOD -> matchString(track.mood, rule.operator, target)
            SmartRuleField.COMPOSER -> matchString(track.composer, rule.operator, target)
            SmartRuleField.FORMAT -> matchString(track.format, rule.operator, target)
            SmartRuleField.SOURCE_TYPE -> matchString(track.sourceType.name, rule.operator, target)
            SmartRuleField.YEAR -> matchNumber(track.year.toDouble(), rule.operator, target.toDoubleOrNull())
            SmartRuleField.RATING -> matchNumber(track.rating.toDouble(), rule.operator, target.toDoubleOrNull())
            SmartRuleField.PLAY_COUNT -> matchNumber(track.playCount.toDouble(), rule.operator, target.toDoubleOrNull())
            SmartRuleField.BPM -> matchNumber(track.bpm.toDouble(), rule.operator, target.toDoubleOrNull())
            SmartRuleField.BITRATE -> matchNumber(track.bitrateKbps.toDouble(), rule.operator, target.toDoubleOrNull())
            SmartRuleField.DURATION_SEC -> matchNumber(track.durationMs / 1000.0, rule.operator, target.toDoubleOrNull())
            SmartRuleField.LAST_PLAYED_DAYS -> {
                val days = if (track.lastPlayedEpochMs <= 0L) 9999.0
                else ((nowEpochMs - track.lastPlayedEpochMs).coerceAtLeast(0L) / 86_400_000.0)
                matchNumber(days, rule.operator, target.toDoubleOrNull())
            }
            SmartRuleField.STARRED -> matchBoolean(track.starred, rule.operator, target)
            SmartRuleField.OFFLINE_ONLY -> matchBoolean(track.isOfflineAvailable, rule.operator, target)
        }
    }

    private fun matchString(actual: String, op: SmartRuleOperator, expected: String): Boolean = when (op) {
        SmartRuleOperator.EQUALS -> actual.equals(expected, ignoreCase = true)
        SmartRuleOperator.NOT_EQUALS -> !actual.equals(expected, ignoreCase = true)
        SmartRuleOperator.CONTAINS -> actual.contains(expected, ignoreCase = true)
        SmartRuleOperator.NOT_CONTAINS -> !actual.contains(expected, ignoreCase = true)
        else -> actual.contains(expected, ignoreCase = true)
    }

    private fun matchNumber(actual: Double, op: SmartRuleOperator, expected: Double?): Boolean {
        if (expected == null) return false
        return when (op) {
            SmartRuleOperator.EQUALS -> actual == expected
            SmartRuleOperator.NOT_EQUALS -> actual != expected
            SmartRuleOperator.GREATER_THAN -> actual > expected
            SmartRuleOperator.LESS_THAN -> actual < expected
            else -> actual == expected
        }
    }

    private fun matchBoolean(actual: Boolean, op: SmartRuleOperator, expected: String): Boolean = when (op) {
        SmartRuleOperator.IS_TRUE -> actual
        SmartRuleOperator.IS_FALSE -> !actual
        SmartRuleOperator.EQUALS -> actual == expected.equals("true", ignoreCase = true)
        else -> actual
    }

    fun generatePersonalMix(
        type: PersonalMixType,
        allTracks: List<Track>,
        seedTrack: Track? = null,
        limit: Int = 30
    ): List<Track> {
        if (allTracks.isEmpty()) return emptyList()
        return when (type) {
            PersonalMixType.INSTANT_MIX -> {
                if (seedTrack == null) allTracks.shuffled().take(limit)
                else {
                    val scored = allTracks
                        .filter { it.id != seedTrack.id }
                        .map { candidate ->
                            var score = Random.nextDouble(0.0, 2.5)
                            if (candidate.genre.equals(seedTrack.genre, true) && candidate.genre.isNotBlank()) score += 4.0
                            if (candidate.mood.equals(seedTrack.mood, true) && candidate.mood.isNotBlank()) score += 3.0
                            if (candidate.artist.equals(seedTrack.artist, true)) score += 2.0
                            if (candidate.bpm > 0 && seedTrack.bpm > 0 && abs(candidate.bpm - seedTrack.bpm) <= 15) score += 2.0
                            if (candidate.starred) score += 1.0
                            candidate to score
                        }
                        .sortedByDescending { it.second }
                        .map { it.first }
                    listOf(seedTrack) + scored.take((limit - 1).coerceAtLeast(0))
                }
            }
            PersonalMixType.FORGOTTEN_GEMS -> allTracks
                .sortedWith(compareByDescending<Track> { it.rating }.thenBy { it.lastPlayedEpochMs })
                .take(limit)
            PersonalMixType.TIME_CAPSULE -> allTracks
                .filter { it.year in 1960..2018 }
                .ifEmpty { allTracks }
                .shuffled()
                .take(limit)
            PersonalMixType.MOST_LOVED -> allTracks
                .filter { it.starred || it.rating >= 4 }
                .ifEmpty { allTracks.sortedByDescending { it.playCount } }
                .shuffled()
                .take(limit)
            PersonalMixType.HIGH_ENERGY -> allTracks
                .filter { it.bpm >= 115 || it.mood.contains("Energetic", true) || it.genre.contains("Electronic", true) || it.genre.contains("Rock", true) }
                .ifEmpty { allTracks }
                .sortedByDescending { it.bpm }
                .take(limit)
            PersonalMixType.CHILL_MOOD -> allTracks
                .filter { it.mood.contains("Chill", true) || it.mood.contains("Ambient", true) || it.genre.contains("Jazz", true) || it.genre.contains("Ambient", true) || (it.bpm in 1..100) }
                .ifEmpty { allTracks }
                .shuffled()
                .take(limit)
            PersonalMixType.RECENT_DISCOVERIES -> allTracks
                .sortedByDescending { it.createdEpochMs }
                .take(limit)
        }
    }

    fun defaultSmartPlaylists(): List<SmartPlaylist> = listOf(
        SmartPlaylist(
            id = "sp_hi_res_favorites",
            name = "Hi-Res & Lossless Favorites",
            description = "FLAC/Hi-Res tracks starred by you",
            matchMode = SmartMatchMode.ALL,
            rules = listOf(
                SmartRule(SmartRuleField.FORMAT, SmartRuleOperator.CONTAINS, "FLAC"),
                SmartRule(SmartRuleField.STARRED, SmartRuleOperator.IS_TRUE, "true")
            ),
            sortBy = SmartSortBy.HIGHEST_RATED,
            limit = 50
        ),
        SmartPlaylist(
            id = "sp_high_bpm_workout",
            name = "High Energy (>115 BPM)",
            description = "Fast tempo tracks for focus or workouts",
            matchMode = SmartMatchMode.ALL,
            rules = listOf(
                SmartRule(SmartRuleField.BPM, SmartRuleOperator.GREATER_THAN, "115")
            ),
            sortBy = SmartSortBy.BPM_DESC,
            limit = 40
        ),
        SmartPlaylist(
            id = "sp_unplayed_gems",
            name = "Unplayed & Rarely Played",
            description = "Rediscover tracks played fewer than 3 times",
            matchMode = SmartMatchMode.ALL,
            rules = listOf(
                SmartRule(SmartRuleField.PLAY_COUNT, SmartRuleOperator.LESS_THAN, "3")
            ),
            sortBy = SmartSortBy.RANDOM,
            limit = 50
        ),
        SmartPlaylist(
            id = "sp_offline_ready",
            name = "Offline Ready Mix",
            description = "All tracks cached locally on this device",
            matchMode = SmartMatchMode.ALL,
            rules = listOf(
                SmartRule(SmartRuleField.OFFLINE_ONLY, SmartRuleOperator.IS_TRUE, "true")
            ),
            sortBy = SmartSortBy.RANDOM,
            limit = 100
        )
    )
}
