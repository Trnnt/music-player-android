package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalPlayerTheme

@Composable
fun PlayerControls(
    isPlaying: Boolean,
    onPrevClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onRewind: () -> Unit = {},
    onFastForward: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val themeColors = LocalPlayerTheme.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // PREVIOUS BUTTON
        val prevInteractionSource = remember { MutableInteractionSource() }
        val isPrevPressed by prevInteractionSource.collectIsPressedAsState()
        
        androidx.compose.runtime.LaunchedEffect(isPrevPressed) {
            if (isPrevPressed) {
                kotlinx.coroutines.delay(500) // wait for long press
                while (isPrevPressed) {
                    onRewind()
                    kotlinx.coroutines.delay(100)
                }
            }
        }
        
        Box(
            modifier = Modifier
                .size(height = 54.dp, width = 84.dp)
                .shadow(
                    elevation = if (isPrevPressed) 1.dp else 4.dp,
                    shape = RoundedCornerShape(18.dp),
                    ambientColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0),
                    spotColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0)
                )
                .background(themeColors.cardBg, RoundedCornerShape(18.dp))
                .clickable(
                    interactionSource = prevInteractionSource,
                    indication = null
                ) { onPrevClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous Track",
                tint = themeColors.textPrimary,
                modifier = Modifier.size(28.dp)
            )
        }

        Spacer(modifier = Modifier.width(22.dp))

        // PLAY / PAUSE BUTTON
        val playInteractionSource = remember { MutableInteractionSource() }
        val isPlayPressed by playInteractionSource.collectIsPressedAsState()
        Box(
            modifier = Modifier
                .size(72.dp)
                .shadow(
                    elevation = if (isPlayPressed) 1.dp else 6.dp,
                    shape = CircleShape,
                    ambientColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0),
                    spotColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0)
                )
                .background(themeColors.primary, CircleShape)
                .clickable(
                    interactionSource = playInteractionSource,
                    indication = null
                ) { onPlayPauseClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = if (themeColors.isDark) Color.Black else Color.White,
                modifier = Modifier.size(36.dp)
            )
        }

        Spacer(modifier = Modifier.width(22.dp))

        // NEXT BUTTON
        val nextInteractionSource = remember { MutableInteractionSource() }
        val isNextPressed by nextInteractionSource.collectIsPressedAsState()

        androidx.compose.runtime.LaunchedEffect(isNextPressed) {
            if (isNextPressed) {
                kotlinx.coroutines.delay(500) // wait for long press
                while (isNextPressed) {
                    onFastForward()
                    kotlinx.coroutines.delay(100)
                }
            }
        }

        Box(
            modifier = Modifier
                .size(height = 54.dp, width = 84.dp)
                .shadow(
                    elevation = if (isNextPressed) 1.dp else 4.dp,
                    shape = RoundedCornerShape(18.dp),
                    ambientColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0),
                    spotColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0)
                )
                .background(themeColors.cardBg, RoundedCornerShape(18.dp))
                .clickable(
                    interactionSource = nextInteractionSource,
                    indication = null
                ) { onNextClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next Track",
                tint = themeColors.textPrimary,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
