package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SleepTimerPanel(
    remainingSeconds: Int,
    onStartTimer: (minutes: Int) -> Unit,
    onCancelTimer: () -> Unit,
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
                    text = "Sleep Timer",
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

            if (remainingSeconds > 0) {
                // Active Timer Display
                val minutes = remainingSeconds / 60
                val seconds = remainingSeconds % 60
                val formattedTime = String.format("%02d:%02d", minutes, seconds)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 12.dp)
                ) {
                    Text(
                        text = "Music will auto-pause in",
                        fontSize = 14.sp,
                        color = themeColors.textSecondary,
                        fontFamily = FontFamily.SansSerif
                    )
                    Text(
                        text = formattedTime,
                        fontSize = 42.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = themeColors.primary,
                        fontFamily = FontFamily.SansSerif
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Button(
                        onClick = onCancelTimer,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Stop Sleep Timer", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                // Select Sleep Duration Options
                Text(
                    text = "Choose a duration to automatically pause playback:",
                    fontSize = 13.sp,
                    color = themeColors.textSecondary,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.fillMaxWidth()
                )

                val timeOptions = listOf(
                    5 to "5 Minutes",
                    15 to "15 Minutes",
                    30 to "30 Minutes",
                    45 to "45 Minutes",
                    60 to "1 Hour"
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    timeOptions.forEach { (mins, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .background(themeColors.surface, RoundedCornerShape(12.dp))
                                .clickable { onStartTimer(mins) }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = themeColors.textPrimary
                            )
                            Text(
                                text = "Start ›",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = themeColors.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
}
