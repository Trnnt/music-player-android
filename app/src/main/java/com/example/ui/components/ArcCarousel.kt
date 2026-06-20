package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Song
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AnimatedEqualizer(
    color: Color = Color.White,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "equalizer")
    
    val height1 by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 400, delayMillis = 50),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar1"
    )
    val height2 by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 300, delayMillis = 0),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar2"
    )
    val height3 by infiniteTransition.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 500, delayMillis = 100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar3"
    )
    val height4 by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 350, delayMillis = 20),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar4"
    )

    Row(
        modifier = modifier.height(14.dp).width(20.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        val barWidth = 3.dp
        Box(modifier = Modifier.fillMaxHeight(height1).width(barWidth).background(color, RoundedCornerShape(1.dp)))
        Box(modifier = Modifier.fillMaxHeight(height2).width(barWidth).background(color, RoundedCornerShape(1.dp)))
        Box(modifier = Modifier.fillMaxHeight(height3).width(barWidth).background(color, RoundedCornerShape(1.dp)))
        Box(modifier = Modifier.fillMaxHeight(height4).width(barWidth).background(color, RoundedCornerShape(1.dp)))
    }
}

@Composable
fun ArcCarousel(
    songs: List<Song>,
    activeIndex: Int,
    onActiveIndexChange: (Int) -> Unit,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    var accumulatedDragX by remember { mutableStateOf(0f) }
    var accumulatedDragY by remember { mutableStateOf(0f) }

    if (songs.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No tracks available to show in carousel.",
                color = Color(0xFF9A9A9A),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    // Smoothly animate the current active index transitions
    val animatedActiveIndex by animateFloatAsState(
        targetValue = activeIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "activeIndex"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFF9F9FB),
                        Color(0xFFF2F2F7),
                        Color(0xFFE5E5EA)
                    )
                )
            )
            .pointerInput(activeIndex) {
                detectDragGestures(
                    onDragStart = { 
                        accumulatedDragX = 0f
                        accumulatedDragY = 0f
                    },
                    onDragEnd = {
                        val threshold = 60f
                        // Swipe vertically or horizontally to change active song along the arc
                        if (accumulatedDragY < -threshold || accumulatedDragX < -threshold) { // swipe up or left -> next song
                            if (activeIndex < songs.lastIndex) {
                                onActiveIndexChange(activeIndex + 1)
                            }
                        } else if (accumulatedDragY > threshold || accumulatedDragX > threshold) { // swipe down or right -> prev song
                            if (activeIndex > 0) {
                                onActiveIndexChange(activeIndex - 1)
                            }
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumulatedDragX += dragAmount.x
                        accumulatedDragY += dragAmount.y
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val width = maxWidth
        val height = maxHeight

        // Center the vertical semi-circle along the right edge of the screen
        val centerX = width - 16.dp
        val centerY = height * 0.40f

        // Horizontal and vertical radii of the semi-circle
        val radiusX = width * 0.46f
        val radiusY = height * 0.28f

        songs.forEachIndexed { index, song ->
            val offset = index - animatedActiveIndex
            if (abs(offset) > 3.2f) return@forEachIndexed

            // Map progress to angular position (offset of 0 sits at leftmost peak)
            val angleStep = 32f // degrees per track to spread out beautifully
            val angle = offset * angleStep
            val angleRad = Math.toRadians(angle.toDouble()).toFloat()

            // x bulges to the left (subtracting cos), y spreads vertically (adding sin)
            val xOffset = cos(angleRad) * radiusX.value
            val yOffset = sin(angleRad) * radiusY.value

            val xIndex = centerX.value - xOffset
            val yIndex = centerY.value + yOffset

            // Scale and opacity depending on distance from center
            val scale = (1f - abs(offset) * 0.16f).coerceIn(0.6f, 1.2f)
            val opacity = (1f - abs(offset) * 0.22f).coerceIn(0f, 1f)
            val tilt = offset * -12f

            // Dynamic sizes based on proximity to active index
            val isActive = abs(offset) < 0.5f
            val baseSize = 64.dp
            val addSize = 44.dp
            val bubbleSize = if (isActive) {
                baseSize + addSize * (1f - abs(offset) * 2f).coerceAtLeast(0f)
            } else {
                baseSize
            }

            // Satellite play/pause action button located to the left of the active bubble
            if (index == activeIndex) {
                val playPauseSize = 48.dp
                // Position it exactly next to/beside the active song bubble at its left
                val playPauseX = xIndex - bubbleSize.value / 2f - playPauseSize.value - 14f
                val playPauseY = yIndex - playPauseSize.value / 2f

                Box(
                    modifier = Modifier
                        .offset(x = playPauseX.dp, y = playPauseY.dp)
                        .size(playPauseSize)
                        .shadow(8.dp, CircleShape)
                        .background(Color.White, CircleShape)
                        .clickable { onTogglePlay() }
                        .testTag("bubble_play_pause_satellite"),
                    contentAlignment = Alignment.Center
                ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color(0xFF1A1A1A),
                    modifier = Modifier.size(24.dp)
                )
                }
            }

            // Beautiful container of each bubble
            Box(
                modifier = Modifier
                    .offset(
                        x = (xIndex - bubbleSize.value / 2).dp,
                        y = (yIndex - bubbleSize.value / 2).dp
                    )
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        rotationZ = tilt
                        alpha = opacity
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (index == activeIndex) {
                            onTogglePlay()
                        } else {
                            onActiveIndexChange(index)
                        }
                    }
                    .testTag("song_bubble_${song.id}"),
                contentAlignment = Alignment.Center
            ) {
                // Outer glow pulse for the active playing item
                if (index == activeIndex && isPlaying) {
                    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                    val pulseScale by infiniteTransition.animateFloat(
                        initialValue = 1.0f,
                        targetValue = 1.25f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1500, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "pulse_scale"
                    )
                    val pulseAlpha by infiniteTransition.animateFloat(
                        initialValue = 0.4f,
                        targetValue = 0.0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1500, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "pulse_alpha"
                    )
                    Box(
                        modifier = Modifier
                            .size(bubbleSize)
                            .graphicsLayer {
                                scaleX = pulseScale
                                scaleY = pulseScale
                                alpha = pulseAlpha
                            }
                            .background(song.color, CircleShape)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(bubbleSize)
                        .shadow(
                            elevation = if (isActive) 12.dp else 4.dp,
                            shape = CircleShape,
                            ambientColor = Color(0xFFAEAEC0),
                            spotColor = Color(0xFFAEAEC0)
                        )
                        .clip(CircleShape)
                        .background(song.color),
                    contentAlignment = Alignment.Center
                ) {
                    // Song Initials
                    Text(
                        text = song.initials,
                        color = Color.White,
                        fontSize = if (isActive) 22.sp else 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.SansSerif
                    )

                    // Overlaid "▶ Play" indicator or equalizer on the active playing bubble
                    if (index == activeIndex) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .offset(y = 2.dp)
                                .fillMaxWidth()
                                .height(32.dp)
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPlaying) {
                                AnimatedEqualizer(color = Color.White)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Labels on non-active bubbles: placed align right, to the left of the bubbles so they are fully readable
            if (abs(offset) in 0.5f..1.5f) {
                val labelAlpha = (1.5f - abs(offset)).coerceIn(0f, 1f) * 0.65f
                Box(
                    modifier = Modifier
                        .offset(
                            x = (xIndex - bubbleSize.value / 2f - 110f).dp,
                            y = (yIndex - 12.dp.value).dp
                        )
                        .width(100.dp)
                        .graphicsLayer { alpha = labelAlpha },
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text(
                        text = song.formattedTitle,
                        color = Color(0xFF555555),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 4. Song Title Below Active Bubble:
        // Centered text for the currently active/largest bubble
        val activeSong = if (activeIndex in songs.indices) songs[activeIndex] else null
        val textAlpha by animateFloatAsState(
            targetValue = if (activeSong != null && abs(activeIndex - animatedActiveIndex) < 0.5f) 1f else 0f,
            animationSpec = tween(150),
            label = "textAlpha"
        )

        if (activeSong != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 120.dp) // docks above bottom tab space beautifully
                    .fillMaxWidth()
                    .graphicsLayer { alpha = textAlpha },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = activeSong.formattedTitle,
                    color = Color(0xFF1A1A1A),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.SansSerif,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 32.dp)
                        .testTag("active_song_title")
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = activeSong.artist,
                    color = Color(0xFF7A7A7F),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.SansSerif,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )

                Spacer(modifier = Modifier.height(18.dp))

                // 3. Now Playing Pill Badge below the title as well, for ultimate clarity
                Box(
                modifier = Modifier
                    .shadow(elevation = 6.dp, shape = RoundedCornerShape(20.dp))
                    .background(Color.White, RoundedCornerShape(20.dp))
                    .clickable { onTogglePlay() }
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .testTag("active_song_play_pill"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isPlaying) {
                        AnimatedEqualizer(color = Color(0xFF1A1A1A))
                        Text(
                            text = "Playing",
                            color = Color(0xFF1A1A1A),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play",
                            tint = Color(0xFF1A1A1A),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Play",
                            color = Color(0xFF1A1A1A),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif
                        )
                    }
                }
            }
        }
    }
}
}
