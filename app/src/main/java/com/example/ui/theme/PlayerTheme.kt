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

// Modern design tokens (MuZik branding; green accent, near-black surfaces).
val PlayerGreen = Color(0xFF1ED760)
val PlayerGreenDark = Color(0xFF1DB954)

val LightThemeColors = PlayerThemeColors(
    // Warm ivory ground, white cards, deep-green accent: cards and the
    // mini-player read as raised surfaces instead of flat white-on-white.
    background = Color(0xFFF4F4F0),
    surface = Color(0xFFE7E7E0),
    textPrimary = Color(0xFF14181A),
    textSecondary = Color(0xFF5B625F),
    primary = Color(0xFF12733A),
    cardBg = Color(0xFFFFFFFF),
    bottomNavBg = Color(0xFFFFFFFF),
    panelBg = Color(0xFFFFFFFF),
    isDark = false
)

val DarkThemeColors = PlayerThemeColors(
    background = Color(0xFF121212),
    surface = Color(0xFF2A2A2A),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB3B3B3),
    primary = PlayerGreen,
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
    primary = PlayerGreen,
    cardBg = Color(0xFF121212),
    bottomNavBg = Color(0xFF000000),
    panelBg = Color(0xFF1A1A1A),
    isDark = true
)

val LocalPlayerTheme = compositionLocalOf { DarkThemeColors }
