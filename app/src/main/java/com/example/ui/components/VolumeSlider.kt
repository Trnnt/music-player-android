package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeMute
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalPlayerTheme
import kotlin.math.roundToInt

@Composable
fun VolumeSlider(
    volume: Float,
    onVolumeChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val themeColors = LocalPlayerTheme.current
    var isDragging by remember { mutableStateOf(false) }

    // Smooth physics transition for progress bar expansion
    val animatedVolume by animateFloatAsState(
        targetValue = volume,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "animatedVolume"
    )

    // Tracks expand in thickness on active drag
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 12.dp else 6.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "trackHeight"
    )

    // Dynamic balloon/bubble size & alpha transitions
    val bubbleAlpha by animateFloatAsState(
        targetValue = if (isDragging) 1.0f else 0.0f,
        animationSpec = tween(durationMillis = 200),
        label = "bubbleAlpha"
    )

    val bubbleScale by animateFloatAsState(
        targetValue = if (isDragging) 1.0f else 0.5f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "bubbleScale"
    )

    // Scale up thumb on dragging
    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.3f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy),
        label = "thumbScale"
    )

    val iconScale by animateFloatAsState(
        targetValue = if (isDragging) 1.2f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioHighBouncy),
        label = "iconScale"
    )

    val volumeIcon = when {
        volume <= 0.01f -> Icons.Rounded.VolumeMute
        volume < 0.5f -> Icons.Rounded.VolumeDown
        else -> Icons.Rounded.VolumeUp
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        // SPEAKER BUTTON (MUTING CAPABILITY)
        var preMuteVolume by remember { mutableStateOf(0.8f) }
        Box(
            modifier = Modifier
                .size(36.dp)
                .scale(iconScale)
                .clickable {
                    if (volume > 0.01f) {
                        preMuteVolume = volume
                        onVolumeChange(0f)
                    } else {
                        onVolumeChange(preMuteVolume)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = volumeIcon,
                contentDescription = "Mute or adjust",
                tint = if (volume > 0.01f) themeColors.primary else themeColors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // GRADIENT DRAGGABLE PROGRESS SLOT
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(64.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            val widthPx = constraints.maxWidth.toFloat()
            
            // Core mechanics mapping physical offsets to fractional updates
            val updateVolumeByX = { localX: Float ->
                if (widthPx > 0) {
                    val fraction = (localX / widthPx).coerceIn(0f, 1f)
                    onVolumeChange(fraction)
                }
            }

            // Slider strip parent layer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .pointerInput(widthPx) {
                        detectTapGestures(
                            onPress = { offset ->
                                isDragging = true
                                updateVolumeByX(offset.x)
                                tryAwaitRelease()
                                isDragging = false
                            }
                        )
                    }
                    .pointerInput(widthPx) {
                        detectHorizontalDragGestures(
                            onDragStart = { isDragging = true },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val localOffset = (volume * widthPx) + dragAmount
                                updateVolumeByX(localOffset)
                            }
                        )
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                // Background groove track
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(trackHeight)
                        .clip(RoundedCornerShape(6.dp))
                        .background(themeColors.textSecondary.copy(alpha = 0.2f))
                )

                // High fidelity illuminated volume gradient fill
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedVolume)
                        .height(trackHeight)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    themeColors.primary.copy(alpha = 0.7f),
                                    themeColors.primary
                                )
                            )
                        )
                )
            }

            // High Precision animated offset position for the bubble and thumb
            val thumbOffset = maxWidth * animatedVolume

            // FLOATING FLOATER BUBBLE (Fades in during dragging)
            if (bubbleAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .offset(
                            x = thumbOffset - 18.dp,
                            y = (-24).dp
                        )
                        .scale(bubbleScale)
                        .alpha(bubbleAlpha)
                        .shadow(4.dp, RoundedCornerShape(8.dp))
                        .background(themeColors.primary, RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${(volume * 100).roundToInt()}%",
                        color = if (themeColors.isDark) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif
                    )
                }
            }

            // MECHANICAL THUMB KNOB WITH ACCENT GLOW
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset - 10.dp)
                    .size(20.dp)
                    .scale(thumbScale)
                    .shadow(
                        elevation = if (isDragging) 8.dp else 3.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = themeColors.primary.copy(alpha = 0.5f),
                        spotColor = themeColors.primary.copy(alpha = 0.5f)
                    )
                    .background(Color.White, CircleShape)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // MAX VOLUME ICON BUTTON
        Box(
            modifier = Modifier
                .size(36.dp)
                .scale(iconScale)
                .clickable { onVolumeChange(1.0f) },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.VolumeUp,
                contentDescription = "Max volume shortcut",
                tint = if (volume >= 0.95f) themeColors.primary else themeColors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
