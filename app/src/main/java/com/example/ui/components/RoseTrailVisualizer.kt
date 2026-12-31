package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalPlayerTheme
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * A highly immersive, high-performance visual constructor drawing the 'Original Thinking'
 * custom mathematical Rose Trail animation. Animates custom particles and mathematical paths
 * derived from orbital functions, with the logo or avatar embedded directly inside the trails.
 */
@Composable
fun RoseTrailLogoVisualizer(
    modifier: Modifier = Modifier,
    logoResId: Int = com.nishantkumar.muzik.R.drawable.rimuru_logo,
    logoSizePercent: Float = 0.42f,
    isPlaying: Boolean = true
) {
    val themeColors = LocalPlayerTheme.current
    val primaryColor = themeColors.primary

    // Custom continuous timer in ms to keep the clock ticking smoothly and continuously
    val infiniteTransition = rememberInfiniteTransition(label = "RoseClock")
    val timeMs by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 28000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 28000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "timeMs"
    )

    // Dynamic scale parameters derived from the mathematical clock
    val detailScale = remember(timeMs) {
        val pulseDurationMs = 4200f
        val pulseProgress = (timeMs % pulseDurationMs) / pulseDurationMs
        val pulseAngle = pulseProgress * Math.PI.toFloat() * 2f
        0.52f + ((sin(pulseAngle + 0.55f) + 1f) / 2f) * 0.48f
    }

    val rotationAngle = remember(timeMs) {
        val rotationDurationMs = 28000f
        -((timeMs % rotationDurationMs) / rotationDurationMs) * 360f
    }

    val currentProgress = remember(timeMs) {
        val durationMs = 4600f
        (timeMs % durationMs) / durationMs
    }

    // Mathematical coordinates generator (100x100 space)
    fun getPoint(progress: Float, currentDetailScale: Float): Offset {
        val t = progress * Math.PI.toFloat() * 2f
        val petals = 7f
        val baseRadius = 7f
        val detailAmplitude = 3f
        val curveScale = 3.9f

        val x = baseRadius * cos(t) - detailAmplitude * currentDetailScale * cos(petals * t)
        val y = baseRadius * sin(t) - detailAmplitude * currentDetailScale * sin(petals * t)

        return Offset(
            x = 50f + x * curveScale,
            y = 50f + y * curveScale
        )
    }

    fun normalizeProgress(p: Float): Float {
        val mod = p % 1.0f
        return if (mod < 0f) mod + 1.0f else mod
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // Glowing background aura
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.28f),
                        primaryColor.copy(alpha = 0.08f),
                        Color.Transparent
                    )
                ),
                radius = size.minDimension / 2f
            )
        }

        // Mathematical visualizer (Path and floating gradient trails)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasWidth = size.width
            val canvasHeight = size.height
            val minDim = minOf(canvasWidth, canvasHeight)
            val scaleFactor = minDim / 100f
            val xOffset = (canvasWidth - minDim) / 2f
            val yOffset = (canvasHeight - minDim) / 2f

            rotate(degrees = rotationAngle, pivot = Offset(canvasWidth / 2f, canvasHeight / 2f)) {
                // 1. Draw continuous background math trace line with subtle opacity
                val path = Path()
                val steps = 180
                for (i in 0..steps) {
                    val p = i.toFloat() / steps
                    val pt = getPoint(p, detailScale)
                    val cx = xOffset + pt.x * scaleFactor
                    val cy = yOffset + pt.y * scaleFactor
                    if (i == 0) {
                        path.moveTo(cx, cy)
                    } else {
                        path.lineTo(cx, cy)
                    }
                }
                path.close()
                drawPath(
                    path = path,
                    color = primaryColor.copy(alpha = 0.12f),
                    style = Stroke(width = 1.5.dp.toPx())
                )

                // 2. Draw 65 sequential glowing trail particles animating over the mathematical rose
                val particleCount = 65
                val trailSpan = 0.25f

                for (index in 0 until particleCount) {
                    val tailOffset = index.toFloat() / (particleCount - 1)
                    val normProg = normalizeProgress(currentProgress - tailOffset * trailSpan)
                    val pt = getPoint(normProg, detailScale)
                    val cx = xOffset + pt.x * scaleFactor
                    val cy = yOffset + pt.y * scaleFactor

                    val fade = (1.0f - tailOffset).pow(0.56f)
                    val radius = (1.0f + fade * 2.8f) * scaleFactor * 0.16f
                    val opacity = (0.04f + fade * 0.96f) * 0.88f

                    drawCircle(
                        color = primaryColor.copy(alpha = opacity),
                        radius = radius,
                        center = Offset(cx, cy)
                    )
                }
            }
        }

        // Inner Logo Container, nested beautifully centered
        Box(
            modifier = Modifier
                .fillMaxSize(logoSizePercent)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = logoResId),
                contentDescription = "Animated Logo Hub",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
    }
}
