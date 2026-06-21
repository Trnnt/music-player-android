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

@Composable
fun VinylRecord(
    initials: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    isOnline: Boolean = false
) {
    // Rotation animation with continuous frame ticker for instant pause
    var rotationAngle by remember { mutableStateOf(0f) }

    LaunchedEffect(isPlaying, isOnline) {
        if (isPlaying && isOnline) {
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

    // Smooth physics transition for the tonearm pivot (0.6s ease)
    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying && isOnline) -5f else -30f,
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
        // DISK (Outer wrapper: static, clipped to perfect circle to avoid aliasing / octagonal artifacts)
        Box(
            modifier = Modifier
                .size(230.dp)
                .clip(CircleShape)
                .background(Color(0xFFEFEFEF)),
            contentAlignment = Alignment.Center
        ) {
            // Rotates only the internal graphics inside the static perfect circular clipping mask
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = if (isOnline) rotationAngle else 0f
                    },
                contentAlignment = Alignment.Center
            ) {
                if (!imageUrl.isNullOrEmpty()) {
                    // Display the full cover image filling the circle
                    coil.compose.AsyncImage(
                        model = imageUrl,
                        contentDescription = "Cover Art",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                    
                    // Overlay subtle vinyl grooves and sheen if online
                    if (isOnline) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val circleColor = Color.Black.copy(alpha = 0.08f)
                            val totalGrooves = 12
                            val step = size.width * 0.5f / totalGrooves
                            for (i in 1..totalGrooves) {
                                drawCircle(
                                    color = circleColor,
                                    radius = i * step,
                                    style = Stroke(width = 0.5.dp.toPx())
                                )
                            }

                            val sweepBrush = Brush.sweepGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.0f),
                                    Color.White.copy(alpha = 0.12f),
                                    Color.White.copy(alpha = 0.0f),
                                    Color.White.copy(alpha = 0.12f),
                                    Color.White.copy(alpha = 0.0f)
                                )
                            )
                            drawCircle(brush = sweepBrush)
                        }
                    }
                } else {
                    // Fallback to vinyl disc layout if no cover art is found
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF161616)),
                        contentAlignment = Alignment.Center
                    ) {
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

                        // Center label
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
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
