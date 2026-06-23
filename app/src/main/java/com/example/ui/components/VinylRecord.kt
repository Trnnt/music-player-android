package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.ui.input.pointer.pointerInput

@Composable
fun VinylRecord(
    initials: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    onDoubleTapHeart: () -> Unit = {},
    onScratch: (delta: Float) -> Unit = {}
) {
    // Rotation animation with continuous frame ticker for instant pause
    var rotationAngle by remember { mutableStateOf(0f) }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            var lastTime = withFrameMillis { it }
            while (isActive) {
                withFrameMillis { time ->
                    val deltaMs = time - lastTime
                    rotationAngle = (rotationAngle + deltaMs * 0.11f) % 360f
                    lastTime = time
                }
            }
        }
    }

    // Heart Animation State
    var showHeart by remember { mutableStateOf(false) }
    val heartScale by animateFloatAsState(
        targetValue = if (showHeart) 1.5f else 0.5f,
        animationSpec = tween(400, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        finishedListener = { if (it == 1.5f) showHeart = false },
        label = "heartScale"
    )
    val heartAlpha by animateFloatAsState(
        targetValue = if (showHeart) 0.8f else 0f,
        animationSpec = tween(400),
        label = "heartAlpha"
    )

    // Smooth physics transition for the tonearm pivot (0.6s ease)
    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) -5f else -30f,
        animationSpec = tween(600),
        label = "tonearm"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(300.dp)
            .background(Color.Transparent)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        // Stacked Vinyl Records for 3D depth effect
        // Disk 1 (Bottom/Leftmost)
        Box(
            modifier = Modifier
                .size(230.dp)
                .offset(x = (-30).dp)
                .clip(CircleShape)
                .background(Color(0xFF0A0A0A))
        )
        
        // Disk 2 (Middle)
        Box(
            modifier = Modifier
                .size(230.dp)
                .offset(x = (-15).dp)
                .clip(CircleShape)
                .background(Color(0xFF121212))
        )

        // Main DISK (Top)
        Box(
            modifier = Modifier
                .size(230.dp)
                .clip(CircleShape)
                .background(Color(0xFF161616))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            showHeart = true
                            onDoubleTapHeart()
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        rotationAngle = (rotationAngle + dragAmount * 0.5f) % 360f
                        onScratch(dragAmount)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            // Rotates only the internal graphics inside the static perfect circular clipping mask
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = rotationAngle
                    },
                contentAlignment = Alignment.Center
            ) {
                // Drawing Concentric Vinyl Grooves
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val circleColor = Color(0xFF2C2C2C)
                    val totalGrooves = 18
                    val step = size.width * 0.5f / totalGrooves
                    for (i in 1..totalGrooves) {
                        drawCircle(
                            color = circleColor,
                            radius = i * step,
                            style = Stroke(width = 0.5.dp.toPx())
                        )
                    }

                    // Gradient Sheen Highlights
                    val sweepBrush = Brush.sweepGradient(
                        listOf(
                            Color.White.copy(alpha = 0.0f),
                            Color.White.copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.0f),
                            Color.White.copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.0f)
                        )
                    )
                    drawCircle(brush = sweepBrush)
                }

                // CENTER ALBUM COVER LABEL (center of vinyl)
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    if (!imageUrl.isNullOrEmpty()) {
                        coil.compose.AsyncImage(
                            model = imageUrl,
                            contentDescription = "Cover Art",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                    } else {
                        Text(
                            text = initials,
                            color = Color(0xFF1A1A1A),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif
                        )
                    }
                }
            }

            // Glowing Heart Overlay
            if (showHeart || heartAlpha > 0f) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = heartAlpha),
                    modifier = Modifier
                        .size(100.dp)
                        .graphicsLayer {
                            scaleX = heartScale
                            scaleY = heartScale
                        }
                )
            }
        }

        // TONEARM (Swings on when playing online, rests when local/idle)
        Box(
            modifier = Modifier
                .size(width = 80.dp, height = 150.dp)
                .align(Alignment.TopEnd)
                .offset(x = (-16).dp, y = (-2).dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(110.dp)
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        rotationZ = tonearmAngle
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFFC8C8C0), Color(0xFFA0A098))
                        )
                    )
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp, 12.dp)
                        .align(Alignment.BottomCenter)
                        .background(Color(0xFF888880))
                )
            }

            Box(
                modifier = Modifier
                    .size(14.dp)
                    .align(Alignment.TopCenter)
                    .offset(y = (-5).dp)
                    .clip(CircleShape)
                    .background(Color(0xFFB8B8B0))
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun VinylRecordPreview() {
    Box(modifier = Modifier.padding(16.dp)) {
        VinylRecord(
            initials = "AB",
            isPlaying = true
        )
    }
}
