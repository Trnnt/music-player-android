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

val LightThemeColors = PlayerThemeColors(
    background = Color(0xFFFBFBFB),
    surface = Color(0xFFEEEEEE),
    textPrimary = Color(0xFF1A1A1A),
    textSecondary = Color(0xFF9A9A9A),
    primary = Color(0xFF0D3E8C),
    cardBg = Color(0xFFF5F5FA),
    bottomNavBg = Color.White,
    panelBg = Color.White,
    isDark = false
)

val DarkThemeColors = PlayerThemeColors(
    background = Color(0xFF121212),
    surface = Color(0xFF1E1E1E),
    textPrimary = Color(0xFFF5F5F5),
    textSecondary = Color(0xFF8A8A8A),
    primary = Color(0xFF5A95FF),
    cardBg = Color(0xFF242424),
    bottomNavBg = Color(0xFF1A1A1A),
    panelBg = Color(0xFF1E1E1E),
    isDark = true
)

val MidnightThemeColors = PlayerThemeColors(
    background = Color(0xFF000000),
    surface = Color(0xFF0D0D11),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFE0E0E0),
    primary = Color(0xFF00E5FF),
    cardBg = Color(0xFF121216),
    bottomNavBg = Color(0xFF0D0D11),
    panelBg = Color(0xFF0D0D11),
    isDark = true
)

val LocalPlayerTheme = compositionLocalOf { LightThemeColors }
