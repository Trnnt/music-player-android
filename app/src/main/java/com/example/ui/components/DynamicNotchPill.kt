package com.example.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import coil.compose.AsyncImage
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
    onTap: () -> Unit = {}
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
        modifier = modifier
    ) {
        if (activeSong != null) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 6.dp)
                    .widthIn(max = 280.dp)
                    .wrapContentWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF000000))
                    .clickable { onTap() }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.wrapContentWidth()
                ) {
                    // Album Art Thumbnail (26x26dp for perfect proportions)
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                try {
                                    Color(android.graphics.Color.parseColor(activeSong.colorHex))
                                } catch (e: Exception) {
                                    Color.DarkGray
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!activeSong.imageUrl.isNullOrEmpty()) {
                            AsyncImage(
                                model = activeSong.imageUrl,
                                contentDescription = "Pill Cover Art",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            val words = activeSong.title.trim().split("\\s+".toRegex())
                            val initials = when {
                                words.isEmpty() -> ""
                                words.size == 1 -> words[0].take(1).uppercase()
                                else -> (words[0].take(1) + words[1].take(1)).uppercase()
                            }
                            Text(
                                text = initials,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.SansSerif
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    // Column: Title (white, bold) + Artist (grey) - takes up exactly the rest of the layout elegantly
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(end = 6.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = activeSong.title,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = activeSong.artist,
                            color = Color(0xFFC0C0C5), // Slightly brighter grey for readability
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.SansSerif,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    // Animated Music Wave Loader inside the row
                    MiniMusicWaveLoader(
                        isPlaying = isPlaying,
                        tint = Color(0xFF00FF66)
                    )
                }
            }
        }
    }
}
