package com.example.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

enum class PlayerTheme {
    LIGHT,
    DARK,
    MIDNIGHT
}

data class PlayerThemeColors(
    val background: Color,
    val surface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val primary: Color,
    val cardBg: Color,
    val bottomNavBg: Color,
    val panelBg: Color,
    val isDark: Boolean
)

// Spotify-style design tokens (MuZik branding; green accent, near-black surfaces).
val SpotifyGreen = Color(0xFF1ED760)
val SpotifyGreenDark = Color(0xFF1DB954)

val LightThemeColors = PlayerThemeColors(
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFF0F0F0),
    textPrimary = Color(0xFF121212),
    textSecondary = Color(0xFF5A5A5A),
    primary = Color(0xFF148A3C),
    cardBg = Color(0xFFF6F6F6),
    bottomNavBg = Color.White,
    panelBg = Color.White,
    isDark = false
)

val DarkThemeColors = PlayerThemeColors(
    background = Color(0xFF121212),
    surface = Color(0xFF2A2A2A),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB3B3B3),
    primary = SpotifyGreen,
    cardBg = Color(0xFF1F1F1F),
    bottomNavBg = Color(0xFF000000),
    panelBg = Color(0xFF282828),
    isDark = true
)

val MidnightThemeColors = PlayerThemeColors(
    background = Color(0xFF000000),
    surface = Color(0xFF1A1A1A),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB3B3B3),
    primary = SpotifyGreen,
    cardBg = Color(0xFF121212),
    bottomNavBg = Color(0xFF000000),
    panelBg = Color(0xFF1A1A1A),
    isDark = true
)

val LocalPlayerTheme = compositionLocalOf { DarkThemeColors }
