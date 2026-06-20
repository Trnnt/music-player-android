package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Song
import com.example.ui.theme.LocalPlayerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun MiniPlayer(
    activeSong: Song,
    isPlaying: Boolean,
    onMiniPlayerClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val themeColors = LocalPlayerTheme.current

    // Rotation state matching big vinyl
    var rotationAngle by remember { mutableStateOf(0f) }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            val fps = 60
            val delayMillis = 1000L / fps
            val degreesPerFrame = 360f / (1.8f * fps)
            while (isActive) {
                delay(delayMillis)
                rotationAngle = (rotationAngle + degreesPerFrame) % 360f
            }
        }
    }

    GlassmorphicSurface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
        elevation = 12.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clickable { onMiniPlayerClick() }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        // MINI VINYL (Left)
        Box(
            modifier = Modifier
                .size(42.dp)
                .graphicsLayer {
                    rotationZ = rotationAngle
                }
                .clip(CircleShape)
                .background(Color(0xFF1A1A1A)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val circleColor = Color(0xFF2C2C2C)
                val totalGrooves = 5
                val step = size.width * 0.5f / totalGrooves
                for (i in 1..totalGrooves) {
                    drawCircle(
                        color = circleColor,
                        radius = i * step,
                        style = Stroke(width = 0.3.dp.toPx())
                    )
                }
            }

            // Central Label (spins with vinyl, contains miniature cover art if available)
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                if (!activeSong.imageUrl.isNullOrEmpty()) {
                    coil.compose.AsyncImage(
                        model = activeSong.imageUrl,
                        contentDescription = "Mini Cover Art",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // SONG INFO (Center)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = activeSong.formattedTitle,
                color = themeColors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = activeSong.artist,
                color = themeColors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
                fontFamily = FontFamily.SansSerif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // CONTROLS (Right)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val playInteractionSource = remember { MutableInteractionSource() }
            val isPlayPressed by playInteractionSource.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .shadow(
                        elevation = if (isPlayPressed) 1.dp else 3.dp,
                        shape = CircleShape,
                        ambientColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0),
                        spotColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0)
                    )
                    .background(themeColors.cardBg, CircleShape)
                    .clickable(
                        interactionSource = playInteractionSource,
                        indication = null,
                        onClick = onPlayPauseClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = themeColors.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            val nextInteractionSource = remember { MutableInteractionSource() }
            val isNextPressed by nextInteractionSource.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .shadow(
                        elevation = if (isNextPressed) 1.dp else 3.dp,
                        shape = CircleShape,
                        ambientColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0),
                        spotColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0)
                    )
                    .background(themeColors.cardBg, CircleShape)
                    .clickable(
                        interactionSource = nextInteractionSource,
                        indication = null,
                        onClick = onNextClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next Track",
                    tint = themeColors.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            val closeInteractionSource = remember { MutableInteractionSource() }
            val isClosePressed by closeInteractionSource.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .shadow(
                        elevation = if (isClosePressed) 1.dp else 3.dp,
                        shape = CircleShape,
                        ambientColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0),
                        spotColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0)
                    )
                    .background(if (themeColors.isDark) Color(0xFF3A1C1C) else Color(0xFFFFF0F0), CircleShape)
                    .clickable(
                        interactionSource = closeInteractionSource,
                        indication = null,
                        onClick = onCloseClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = if (themeColors.isDark) Color(0xFFFF8A8A) else Color(0xFFC04040),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
}
