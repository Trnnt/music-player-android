package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalPlayerTheme
import com.example.ui.theme.PlayerTheme
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom Skiper open-source visual theme toggles implemented in Jetpack Compose.
 * Featuring customized physics, Canvas vector graphics, and animations.
 */

@Composable
fun ThemeToggleButton1(
    isDark: Boolean,
    onClick: () -> Unit,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val rotation by animateFloatAsState(
        targetValue = if (isDark) -180f else 0f,
        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
        label = "yin_rotation"
    )

    val innerColor = if (isDark) Color.White else Color.Black
    val outerColor = if (isDark) Color.White else Color(0xFF1E1E1E)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isDark) Color(0xFF151515) else Color(0xFFF3F3F3))
            .clickable { onClick() }
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.toPx() / 2f
            val centerOffset = center

            withTransform({
                rotate(rotation, centerOffset)
                scale(scaleX = 0.9f, scaleY = 0.9f, pivot = centerOffset)
            }) {
                // Outer Ring
                drawCircle(
                    color = outerColor,
                    radius = radius * 0.85f,
                    style = Stroke(width = radius * 0.15f)
                )

                // Left Half path (White in Dark, Dark in Light)
                val leftHalfPath = Path().apply {
                    addArc(
                        oval = androidx.compose.ui.geometry.Rect(
                            centerOffset.x - radius * 0.7f,
                            centerOffset.y - radius * 0.7f,
                            centerOffset.x + radius * 0.7f,
                            centerOffset.y + radius * 0.7f
                        ),
                        startAngleDegrees = 90f,
                        sweepAngleDegrees = 180f
                    )
                }
                drawPath(path = leftHalfPath, color = innerColor)

                // Right half outer border already drawn by Ring.
                // Inner center division for a yin-yang feel
                drawCircle(
                    color = if (isDark) Color.Black else Color.White,
                    radius = radius * 0.35f,
                    center = Offset(centerOffset.x, centerOffset.y - radius * 0.35f)
                )
                drawCircle(
                    color = innerColor,
                    radius = radius * 0.35f,
                    center = Offset(centerOffset.x, centerOffset.y + radius * 0.35f)
                )

                // Small dots
                drawCircle(
                    color = innerColor,
                    radius = radius * 0.1f,
                    center = Offset(centerOffset.x, centerOffset.y - radius * 0.35f)
                )
                drawCircle(
                    color = if (isDark) Color.Black else Color.White,
                    radius = radius * 0.1f,
                    center = Offset(centerOffset.x, centerOffset.y + radius * 0.35f)
                )
            }
        }
    }
}

@Composable
fun ThemeToggleButton2(
    isDark: Boolean,
    onClick: () -> Unit,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val playerTheme = com.example.ui.theme.LocalPlayerTheme.current
    val transition = updateTransition(targetState = isDark, label = "button2_transition")

    val scaleYOffset by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 350) },
        label = "y_offset"
    ) { mode -> if (mode) 10f else 0f }

    val scaleXOffset by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 350) },
        label = "x_offset"
    ) { mode -> if (mode) -12f else 0f }

    val circleRadius by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 350) },
        label = "radius"
    ) { mode -> if (mode) 10f else 8f }

    val rayRotation by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 350) },
        label = "ray_rotate"
    ) { mode -> if (mode) -100f else 0f }

    val rayScale by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 350) },
        label = "ray_scale"
    ) { mode -> if (mode) 0.5f else 1.0f }

    val rayOpacity by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 350) },
        label = "ray_opacity"
    ) { mode -> if (mode) 0.0f else 1.0f }

    val contentColor = if (isDark) Color.White else Color(0xFF1A1A1A)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isDark) Color(0xFF151515) else Color(0xFFF3F3F3))
            .clickable { onClick() }
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.toPx()
            val scaleFactor = width / 32f

            // Clip masking the Moon bite out of the Sun circle
            val baseClipPath = Path().apply {
                addRect(androidx.compose.ui.geometry.Rect(0f, 0f, width, width))
            }

            // Subtract circular crescent mask on dark mode
            val bitePath = Path().apply {
                val cx = (16f + scaleXOffset) * scaleFactor
                val cy = (16f - scaleYOffset) * scaleFactor
                val r = 11f * scaleFactor
                addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r))
            }

            // Perform clip path subtraction natively with withTransform
            val pathClip = Path().apply {
                op(baseClipPath, bitePath, androidx.compose.ui.graphics.PathOperation.Difference)
            }

            clipPath(pathClip) {
                // Central Celestial Body
                drawCircle(
                    color = contentColor,
                    radius = circleRadius * scaleFactor,
                    center = Offset(16f * scaleFactor, 16f * scaleFactor)
                )
            }

            // Render Sun Rays around the sphere
            if (rayOpacity > 0.01f) {
                withTransform({
                    rotate(rayRotation, Offset(16f * scaleFactor, 16f * scaleFactor))
                    scale(rayScale, rayScale, Offset(16f * scaleFactor, 16f * scaleFactor))
                }) {
                    val strokeW = 1.6f * scaleFactor
                    val opacityColor = contentColor.copy(alpha = rayOpacity)

                    // Draw 8 rays symmetrically radiating outwards
                    val rayLength = 3.5f * scaleFactor
                    val coreR = 11f * scaleFactor

                    for (i in 0 until 8) {
                        val angle = i * 45.0
                        val angleRad = Math.toRadians(angle)
                        val cosVal = cos(angleRad).toFloat()
                        val sinVal = sin(angleRad).toFloat()

                        val start = Offset(
                            16f * scaleFactor + coreR * cosVal,
                            16f * scaleFactor + coreR * sinVal
                        )
                        val end = Offset(
                            16f * scaleFactor + (coreR + rayLength) * cosVal,
                            16f * scaleFactor + (coreR + rayLength) * sinVal
                        )

                        drawLine(
                            color = opacityColor,
                            start = start,
                            end = end,
                            strokeWidth = strokeW
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ThemeToggleButton3(
    isDark: Boolean,
    onClick: () -> Unit,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val transition = updateTransition(targetState = isDark, label = "button3_transition")

    val scaleYOffset by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 350) },
        label = "y_offset"
    ) { mode -> if (mode) 14f else 0f }

    val scaleXOffset by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 350) },
        label = "x_offset"
    ) { mode -> if (mode) -11f else 0f }

    val circleRadius by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 350) },
        label = "radius"
    ) { mode -> if (mode) 10f else 8f }

    val rayScale by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 350) },
        label = "ray_scale"
    ) { mode -> if (mode) 0.4f else 1.0f }

    val rayOpacity by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 350) },
        label = "ray_opacity"
    ) { mode -> if (mode) 0.0f else 1.0f }

    val contentColor = if (isDark) Color.White else Color(0xFF1A1A1A)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isDark) Color(0xFF151515) else Color(0xFFF3F3F3))
            .clickable { onClick() }
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.toPx()
            val scaleFactor = width / 32f

            // Subtractive Moon mask
            val baseClipPath = Path().apply {
                addRect(androidx.compose.ui.geometry.Rect(0f, 0f, width, width))
            }
            val bitePath = Path().apply {
                val cx = (16f + scaleXOffset) * scaleFactor
                val cy = (16f - scaleYOffset) * scaleFactor
                val r = 11f * scaleFactor
                addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r))
            }
            val pathClip = Path().apply {
                op(baseClipPath, bitePath, androidx.compose.ui.graphics.PathOperation.Difference)
            }

            clipPath(pathClip) {
                drawCircle(
                    color = contentColor,
                    radius = circleRadius * scaleFactor,
                    center = Offset(16f * scaleFactor, 16f * scaleFactor)
                )
            }

            // Outer floating orbit stars/dots
            if (rayOpacity > 0.01f) {
                withTransform({
                    scale(rayScale, rayScale, Offset(16f * scaleFactor, 16f * scaleFactor))
                }) {
                    val opacityColor = contentColor.copy(alpha = rayOpacity)
                    val starDistance = 12f * scaleFactor
                    val starRadius = 1.3f * scaleFactor

                    // 8 floating ambient stars
                    for (i in 0 until 8) {
                        val angle = i * 45.0
                        val angleRad = Math.toRadians(angle)
                        val cx = 16f * scaleFactor + starDistance * cos(angleRad).toFloat()
                        val cy = 16f * scaleFactor + starDistance * sin(angleRad).toFloat()

                        drawCircle(
                            color = opacityColor,
                            radius = starRadius,
                            center = Offset(cx, cy)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ThemeToggleButton4(
    isDark: Boolean,
    onClick: () -> Unit,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val filamentOpacity by animateFloatAsState(
        targetValue = if (isDark) 0.0f else 1.0f,
        animationSpec = tween(durationMillis = 350),
        label = "filament_opacity"
    )

    val contentColor = if (isDark) Color.White else Color(0xFF1A1A1A)
    val bulbColor = if (isDark) Color(0xFF555555) else Color(0xFFFFCC00)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isDark) Color(0xFF151515) else Color(0xFFF3F3F3))
            .clickable { onClick() }
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.toPx()
            val scaleFactor = width / 32f

            // Draw a detailed filament bulb
            val centerPoint = Offset(16f * scaleFactor, 14f * scaleFactor)

            // Draw Glass Dome
            drawCircle(
                color = bulbColor.copy(alpha = if (isDark) 0.15f else 0.45f),
                radius = 8f * scaleFactor,
                center = centerPoint
            )
            drawCircle(
                color = contentColor,
                radius = 8f * scaleFactor,
                center = centerPoint,
                style = Stroke(width = 1.5f * scaleFactor)
            )

            // Bulb thread base
            val baseLeft = 13f * scaleFactor
            val baseRight = 19f * scaleFactor
            val baseTop = 21.5f * scaleFactor

            drawLine(
                color = contentColor,
                start = Offset(baseLeft, baseTop),
                end = Offset(baseRight, baseTop),
                strokeWidth = 1.8f * scaleFactor
            )
            drawLine(
                color = contentColor,
                start = Offset(baseLeft, baseTop + 2.5f * scaleFactor),
                end = Offset(baseRight, baseTop + 2.5f * scaleFactor),
                strokeWidth = 1.8f * scaleFactor
            )

            // Inner Filaments (Glowing)
            if (filamentOpacity > 0.01f) {
                val wireColor = Color(0xFFFF9900).copy(alpha = filamentOpacity)
                val filPath = Path().apply {
                    moveTo(14.5f * scaleFactor, 19f * scaleFactor)
                    lineTo(14.5f * scaleFactor, 13f * scaleFactor)
                    lineTo(16f * scaleFactor, 11f * scaleFactor)
                    lineTo(17.5f * scaleFactor, 13f * scaleFactor)
                    lineTo(17.5f * scaleFactor, 19f * scaleFactor)
                }
                drawPath(
                    path = filPath,
                    color = wireColor,
                    style = Stroke(width = 1.5f * scaleFactor)
                )

                // Rays when light is ON
                for (i in 0 until 5) {
                    val angle = -150f + i * 30f
                    val angleRad = Math.toRadians(angle.toDouble())
                    val rx = cos(angleRad).toFloat()
                    val ry = sin(angleRad).toFloat()

                    drawLine(
                        color = Color(0xFFFFB300).copy(alpha = filamentOpacity),
                        start = Offset(centerPoint.x + 10f * scaleFactor * rx, centerPoint.y + 10f * scaleFactor * ry),
                        end = Offset(centerPoint.x + 14f * scaleFactor * rx, centerPoint.y + 14f * scaleFactor * ry),
                        strokeWidth = 1.2f * scaleFactor
                    )
                }
            }
        }
    }
}

@Composable
fun ThemeToggleButton5(
    isDark: Boolean,
    onClick: () -> Unit,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val slideOffset by animateFloatAsState(
        targetValue = if (isDark) -20f else 0f,
        animationSpec = tween(durationMillis = 350, easing = EaseInOutSine),
        label = "slide_offset"
    )

    val contentColor = if (isDark) Color.White else Color(0xFF1A1A1A)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isDark) Color(0xFF151515) else Color(0xFFF3F3F3))
            .clickable { onClick() }
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.toPx()
            val scaleFactor = width / 32f

            // Eclipse phase slide
            val baseClipPath = Path().apply {
                addRect(androidx.compose.ui.geometry.Rect(0f, 0f, width, width))
            }
            val maskPath = Path().apply {
                val cx = (32f + slideOffset) * scaleFactor
                val cy = 12f * scaleFactor
                val r = 15f * scaleFactor
                addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r))
            }
            val subClip = Path().apply {
                op(baseClipPath, maskPath, androidx.compose.ui.graphics.PathOperation.Difference)
            }

            clipPath(subClip) {
                drawCircle(
                    color = contentColor,
                    radius = 9f * scaleFactor,
                    center = Offset(16f * scaleFactor, 16f * scaleFactor)
                )
            }
        }
    }
}


/**
 * The Interactive Skipper Theme toggles panel workspace.
 * Presenting the theme buttons together with customizing variables (scale, gap, flex column/row).
 */
@Composable
fun SkiperThemePlayground(
    currentTheme: PlayerTheme,
    onThemeSelect: (PlayerTheme) -> Unit,
    modifier: Modifier = Modifier
) {
    var scaleVal by remember { mutableStateOf(44f) } // 30 to 80 dp
    var gapVal by remember { mutableStateOf(10f) }   // 0 to 32 dp
    var isColumnDirection by remember { mutableStateOf(false) }

    val themeColors = LocalPlayerTheme.current
    val isAppDark = currentTheme == PlayerTheme.DARK || currentTheme == PlayerTheme.MIDNIGHT

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
            .shadow(12.dp, RoundedCornerShape(20.dp), clip = false)
            .background(themeColors.panelBg.copy(alpha = 0.95f), RoundedCornerShape(20.dp))
            .border(1.dp, themeColors.primary.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Headers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🌸 ", fontSize = 16.sp)
                Text(
                    text = "SKIPER UI THEME SWITCHER",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = themeColors.primary,
                    fontFamily = FontFamily.Monospace
                )
            }

            // Refresh Reset Button
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(themeColors.primary.copy(alpha = 0.1f))
                    .clickable {
                        scaleVal = 44f
                        gapVal = 10f
                        isColumnDirection = false
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Reset Options ⚙️",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = themeColors.primary,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Dynamic flexible layout rendering the 5 interactive toggle triggers
        val buttonDpSize = scaleVal.dp
        val spacerGap = gapVal.dp

        val toggleAction = {
            val nextTheme = when (currentTheme) {
                PlayerTheme.LIGHT -> PlayerTheme.DARK
                PlayerTheme.DARK -> PlayerTheme.MIDNIGHT
                PlayerTheme.MIDNIGHT -> PlayerTheme.DYNAMIC
                PlayerTheme.DYNAMIC -> PlayerTheme.LIGHT
            }
            onThemeSelect(nextTheme)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isColumnDirection) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(spacerGap),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ThemeToggleButton1(isDark = isAppDark, onClick = toggleAction, size = buttonDpSize)
                    ThemeToggleButton2(isDark = isAppDark, onClick = toggleAction, size = buttonDpSize)
                    ThemeToggleButton3(isDark = isAppDark, onClick = toggleAction, size = buttonDpSize)
                    ThemeToggleButton4(isDark = isAppDark, onClick = toggleAction, size = buttonDpSize)
                    ThemeToggleButton5(isDark = isAppDark, onClick = toggleAction, size = buttonDpSize)
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacerGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ThemeToggleButton1(isDark = isAppDark, onClick = toggleAction, size = buttonDpSize)
                    ThemeToggleButton2(isDark = isAppDark, onClick = toggleAction, size = buttonDpSize)
                    ThemeToggleButton3(isDark = isAppDark, onClick = toggleAction, size = buttonDpSize)
                    ThemeToggleButton4(isDark = isAppDark, onClick = toggleAction, size = buttonDpSize)
                    ThemeToggleButton5(isDark = isAppDark, onClick = toggleAction, size = buttonDpSize)
                }
            }
        }

        // Adjustable Options Controllers
        Spacer(modifier = Modifier.height(8.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Slider to scale sizes
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Scale Size",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = themeColors.textPrimary,
                    modifier = Modifier.width(75.dp)
                )
                androidx.compose.material3.Slider(
                    value = scaleVal,
                    onValueChange = { scaleVal = it },
                    valueRange = 30f..80f,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${scaleVal.toInt()}dp",
                    fontSize = 10.sp,
                    color = themeColors.textSecondary,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.width(36.dp)
                )
            }

            // Slider to adjust Gaps
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Gap Spacing",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = themeColors.textPrimary,
                    modifier = Modifier.width(75.dp)
                )
                androidx.compose.material3.Slider(
                    value = gapVal,
                    onValueChange = { gapVal = it },
                    valueRange = 0f..32f,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${gapVal.toInt()}dp",
                    fontSize = 10.sp,
                    color = themeColors.textSecondary,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.width(36.dp)
                )
            }

            // Row / Column Trigger Direction
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Layout Direction",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = themeColors.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (!isColumnDirection) themeColors.primary else themeColors.surface)
                            .clickable { isColumnDirection = false }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "Row",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!isColumnDirection) (if (themeColors.isDark) Color.Black else Color.White) else themeColors.textPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isColumnDirection) themeColors.primary else themeColors.surface)
                            .clickable { isColumnDirection = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "Column",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isColumnDirection) (if (themeColors.isDark) Color.Black else Color.White) else themeColors.textPrimary
                        )
                    }
                }
            }
        }
    }
}
