package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PlayerTheme

@Composable
fun ThemeSelectionPanel(
    currentTheme: PlayerTheme,
    onThemeSelect: (PlayerTheme) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val themeColors = com.example.ui.theme.LocalPlayerTheme.current
    GlassmorphicSurface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
        elevation = 16.dp,
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Pill Pull Handle
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 4.dp)
                    .background(themeColors.textSecondary.copy(alpha = 0.3f), RoundedCornerShape(2.dp))
            )

            // Header Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Player Visual Theme",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = themeColors.textPrimary,
                    fontFamily = FontFamily.SansSerif
                )
                Text(
                    text = "Dismiss",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = themeColors.textSecondary,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.clickable { onClose() }
                )
            }

            Text(
                text = "Choose your preferred layout color scheme:",
                fontSize = 13.sp,
                color = themeColors.textSecondary,
                fontFamily = FontFamily.SansSerif,
                modifier = Modifier.fillMaxWidth()
            )

            val options = listOf(
                Triple(PlayerTheme.LIGHT, "☀️ Light Theme", "Clean white background with deep navy accents"),
                Triple(PlayerTheme.DARK, "🌙 Dark Theme", "Cozy slate-dark background with premium blue highlights"),
                Triple(PlayerTheme.MIDNIGHT, "🌌 Midnight Theme", "True high-contrast black backdrop with electric cyan accents")
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                options.forEach { (theme, label, desc) ->
                    val isSelected = currentTheme == theme
                    val cardBg = if (isSelected) themeColors.primary.copy(alpha = 0.15f) else themeColors.surface

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(cardBg, RoundedCornerShape(16.dp))
                            .clickable { onThemeSelect(theme) }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = themeColors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = desc,
                                fontSize = 11.sp,
                                color = themeColors.textSecondary
                            )
                        }

                        // Theme active indicator
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(themeColors.primary, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "✓",
                                    color = if (themeColors.isDark) Color.Black else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(themeColors.textSecondary.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}
}
