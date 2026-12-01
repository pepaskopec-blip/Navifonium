package com.navifonium.shared.domain.model

import com.navifonium.shared.platform.currentTimeMillis
import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED
}

@Serializable
enum class AccentSource {
    DYNAMIC_WALLPAPER,
    ALBUM_ART,
    CUSTOM
}

@Serializable
enum class HomeSectionType {
    CONTINUE_LISTENING,
    QUICK_MIXES,
    RECENTLY_ADDED,
    FAVORITE_ALBUMS,
    SMART_PLAYLISTS,
    GENRES,
    RADIO,
    STATS
}

@Serializable
data class HomeSectionConfig(
    val type: HomeSectionType,
    val enabled: Boolean = true,
    val order: Int = 0
)

@Serializable
enum class NowPlayingStyle {
    MODERN_GRADIENT,
    COMPACT_MINIMAL,
    AUDIOPHILE_TECH
}

@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentSource: AccentSource = AccentSource.ALBUM_ART,
    val customAccentArgb: Long = 0xFF38BDF8L,
    val nowPlayingStyle: NowPlayingStyle = NowPlayingStyle.AUDIOPHILE_TECH,
    val showTechBadge: Boolean = true,
    val languageCode: String = "cs", // "cs", "en"
    val homeSections: List<HomeSectionConfig> = defaultHomeSections(),
    val demoModeEnabled: Boolean = true,
    val activeServerId: String? = null,
    val unifiedLibraryMode: Boolean = true,
    val offlineOnlyFilter: Boolean = false
) {
    companion object {
        fun defaultHomeSections(): List<HomeSectionConfig> = HomeSectionType.entries.mapIndexed { i, type ->
            HomeSectionConfig(type = type, enabled = true, order = i)
        }
    }
}

@Serializable
data class FullSettingsBackup(
    val version: Int = 1,
    val exportedAtEpochMs: Long = currentTimeMillis(),
    val appSettings: AppSettings,
    val dspSettings: DspSettings,
    val offlineSettings: OfflineSettings,
    val smartPlaylists: List<SmartPlaylist>,
    val autoCacheRules: List<AutoCacheRule>,
    val customEqProfiles: List<EqProfile>,
    val radioStations: List<RadioStation>,
    val servers: List<ServerConfig> = emptyList()
)
