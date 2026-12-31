package com.example.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Song

@Composable
fun MiniMusicWaveLoader(isPlaying: Boolean, tint: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.height(10.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "music_wave")
        val animationScale1 = infiniteTransition.animateFloat(
            initialValue = 0.3f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(450, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar1"
        )
        val animationScale2 = infiniteTransition.animateFloat(
            initialValue = 0.2f,
            targetValue = 0.9f,
            animationSpec = infiniteRepeatable(
                animation = tween(350, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar2"
        )
        val animationScale3 = infiniteTransition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(550, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar3"
        )

        val heightFactor1 = if (isPlaying) animationScale1.value else 0.3f
        val heightFactor2 = if (isPlaying) animationScale2.value else 0.2f
        val heightFactor3 = if (isPlaying) animationScale3.value else 0.4f

        Box(modifier = Modifier.width(2.dp).height(8.dp * heightFactor1).clip(RoundedCornerShape(1.dp)).background(tint))
        Box(modifier = Modifier.width(2.dp).height(8.dp * heightFactor2).clip(RoundedCornerShape(1.dp)).background(tint))
        Box(modifier = Modifier.width(2.dp).height(8.dp * heightFactor3).clip(RoundedCornerShape(1.dp)).background(tint))
    }
}

@Composable
fun DynamicNotchPill(
    activeSong: Song?,
    isPlaying: Boolean,
    isVisible: Boolean,
    modifier: Modifier = Modifier,
    currentTimeSec: Int = 0,
    totalDurationSec: Int = 0,
    onTap: () -> Unit = {},
    onTogglePlay: () -> Unit = {},
    onNext: () -> Unit = {},
    onDismiss: () -> Unit = {}
) {
    AnimatedVisibility(
        visible = isVisible && activeSong != null,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = tween(durationMillis = 300, easing = LinearOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(durationMillis = 300)),
        exit = slideOutVertically(
            targetOffsetY = { -it },
            animationSpec = tween(durationMillis = 300, easing = FastOutLinearInEasing)
        ) + fadeOut(animationSpec = tween(durationMillis = 300)),
        modifier = modifier.statusBarsPadding()
    ) {
        if (activeSong != null) {
            var dragX by remember(activeSong.id) { mutableFloatStateOf(0f) }
            val progress = if (totalDurationSec > 0) {
                (currentTimeSec.toFloat() / totalDurationSec.toFloat()).coerceIn(0f, 1f)
            } else 0f
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .offset { IntOffset(dragX.roundToInt(), 0) }
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xF216181A))
                    .pointerInput(activeSong.id) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (kotlin.math.abs(dragX) > 90f) onDismiss()
                                dragX = 0f
                            },
                            onHorizontalDrag = { change, amount ->
                                change.consume(); dragX += amount
                            }
                        )
                    }
                    .clickable { onTap() }
                    .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                try {
                                    Color(android.graphics.Color.parseColor(activeSong.colorHex))
                                } catch (e: Exception) { Color.DarkGray }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!activeSong.imageUrl.isNullOrEmpty()) {
                            ArtworkImage(
                                url = activeSong.imageUrl,
                                contentDescription = "Pill cover art",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Text(
                                text = com.example.data.ArtworkPolicy.initialsFor(activeSong.title),
                                color = Color.White, fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            activeSong.title, color = Color.White, fontSize = 14.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            activeSong.artist, color = Color(0xFFC7CBC8),
                            fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    MiniMusicWaveLoader(isPlaying = isPlaying, tint = Color(0xFF1ED760))
                    IconButton(onClick = onTogglePlay, modifier = Modifier.size(44.dp)) {
                        Icon(
                            if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(44.dp)) {
                        Icon(
                            Icons.Filled.SkipNext, contentDescription = "Next song",
                            tint = Color.White
                        )
                    }
                }
                if (totalDurationSec > 0) {
                    Spacer(Modifier.height(7.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth().height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(progress).fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0xFF1ED760))
                        )
                    }
                }
            }
        }
    }
}
