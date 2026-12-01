package com.navifonium.shared.domain.model

import com.navifonium.shared.platform.currentTimeMillis
import kotlinx.serialization.Serializable

@Serializable
enum class SmartRuleField {
    TITLE,
    ARTIST,
    ALBUM,
    GENRE,
    MOOD,
    COMPOSER,
    YEAR,
    RATING,
    STARRED,
    PLAY_COUNT,
    LAST_PLAYED_DAYS,
    BPM,
    BITRATE,
    FORMAT,
    DURATION_SEC,
    OFFLINE_ONLY,
    SOURCE_TYPE
}

@Serializable
enum class SmartRuleOperator {
    EQUALS,
    NOT_EQUALS,
    CONTAINS,
    NOT_CONTAINS,
    GREATER_THAN,
    LESS_THAN,
    IS_TRUE,
    IS_FALSE
}

@Serializable
enum class SmartMatchMode {
    ALL,
    ANY
}

@Serializable
enum class SmartSortBy {
    RANDOM,
    RECENTLY_ADDED,
    MOST_PLAYED,
    LEAST_PLAYED,
    HIGHEST_RATED,
    YEAR_DESC,
    YEAR_ASC,
    TITLE_ASC,
    ARTIST_ASC,
    BPM_DESC
}

@Serializable
data class SmartRule(
    val field: SmartRuleField,
    val operator: SmartRuleOperator,
    val value: String
)

@Serializable
data class SmartPlaylist(
    val id: String,
    val name: String,
    val description: String = "",
    val matchMode: SmartMatchMode = SmartMatchMode.ALL,
    val rules: List<SmartRule> = emptyList(),
    val sortBy: SmartSortBy = SmartSortBy.RANDOM,
    val limit: Int = 50,
    val createdEpochMs: Long = currentTimeMillis()
)

@Serializable
enum class PersonalMixType {
    INSTANT_MIX,
    FORGOTTEN_GEMS,
    TIME_CAPSULE,
    MOST_LOVED,
    HIGH_ENERGY,
    CHILL_MOOD,
    RECENT_DISCOVERIES
}

@Serializable
enum class TranscodeFormat(val subsonicValue: String, val extension: String) {
    ORIGINAL("raw", "flac"),
    OPUS("opus", "opus"),
    AAC("aac", "m4a"),
    MP3("mp3", "mp3")
}

@Serializable
data class TranscodeProfile(
    val format: TranscodeFormat = TranscodeFormat.ORIGINAL,
    val maxBitrateKbps: Int = 0
)

@Serializable
enum class AutoCacheRuleType {
    FAVORITES,
    RECENT_ALBUMS,
    TOP_RATED,
    SMART_PLAYLIST,
    PLAYLIST
}

@Serializable
data class AutoCacheRule(
    val id: String,
    val name: String,
    val type: AutoCacheRuleType,
    val targetId: String? = null,
    val limitCount: Int = 50,
    val enabled: Boolean = true
)

@Serializable
data class OfflineSettings(
    val forceOfflineMode: Boolean = false,
    val autoOfflineOutsideHomeWifi: Boolean = false,
    val homeWifiSsids: List<String> = emptyList(),
    val maxCacheSizeMb: Int = 4096,
    val wifiOnlyDownload: Boolean = true,
    val wifiTranscode: TranscodeProfile = TranscodeProfile(TranscodeFormat.ORIGINAL, 0),
    val cellularTranscode: TranscodeProfile = TranscodeProfile(TranscodeFormat.OPUS, 160),
    val cacheTranscode: TranscodeProfile = TranscodeProfile(TranscodeFormat.OPUS, 192),
    val castTranscode: TranscodeProfile = TranscodeProfile(TranscodeFormat.ORIGINAL, 0)
)
