package com.navifonium.shared.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.navifonium.shared.domain.model.AccentSource
import com.navifonium.shared.domain.model.AppSettings
import com.navifonium.shared.domain.model.ThemeMode

val AccentPaletteSwatches = listOf(
    0xFF38BDF8L, // Sky Cyan
    0xFF34D399L, // Emerald
    0xFFA78BFAL, // Violet
    0xFFF59E0BL, // Amber Gold
    0xFFF472B6L, // Rose Pink
    0xFFFB7185L  // Coral Red
)

@Composable
fun NavifoniumTheme(
    appSettings: AppSettings,
    albumAccentArgb: Long? = null,
    dynamicDarkScheme: ColorScheme? = null,
    dynamicLightScheme: ColorScheme? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (appSettings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val isAmoled = appSettings.themeMode == ThemeMode.AMOLED

    val accentColor = when (appSettings.accentSource) {
        AccentSource.ALBUM_ART -> Color(albumAccentArgb ?: appSettings.customAccentArgb)
        AccentSource.CUSTOM -> Color(appSettings.customAccentArgb)
        AccentSource.DYNAMIC_WALLPAPER -> Color(appSettings.customAccentArgb)
    }

    val colorScheme = if (appSettings.accentSource == AccentSource.DYNAMIC_WALLPAPER && dynamicDarkScheme != null && dynamicLightScheme != null) {
        val base = if (useDark) dynamicDarkScheme else dynamicLightScheme
        if (isAmoled) base.copy(background = Color.Black, surface = Color(0xFF060608), surfaceContainer = Color(0xFF0E1014)) else base
    } else if (useDark) {
        darkColorScheme(
            primary = accentColor,
            onPrimary = Color(0xFF04131E),
            primaryContainer = accentColor.copy(alpha = 0.22f),
            onPrimaryContainer = Color(0xFFF1F5F9),
            secondary = accentColor.copy(alpha = 0.8f),
            background = if (isAmoled) Color.Black else Color(0xFF0B1120),
            surface = if (isAmoled) Color(0xFF050507) else Color(0xFF111827),
            surfaceVariant = if (isAmoled) Color(0xFF12141A) else Color(0xFF1E293B),
            surfaceContainer = if (isAmoled) Color(0xFF0C0E12) else Color(0xFF162033),
            onBackground = Color(0xFFF8FAFC),
            onSurface = Color(0xFFF1F5F9),
            onSurfaceVariant = Color(0xFF94A3B8)
        )
    } else {
        lightColorScheme(
            primary = accentColor,
            onPrimary = Color.White,
            primaryContainer = accentColor.copy(alpha = 0.16f),
            onPrimaryContainer = Color(0xFF0F172A),
            secondary = accentColor.copy(alpha = 0.85f),
            background = Color(0xFFF8FAFC),
            surface = Color.White,
            surfaceVariant = Color(0xFFE2E8F0),
            surfaceContainer = Color(0xFFF1F5F9),
            onBackground = Color(0xFF0F172A),
            onSurface = Color(0xFF0F172A),
            onSurfaceVariant = Color(0xFF475569)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}
