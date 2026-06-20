package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalPlayerTheme

@Composable
fun GlassmorphicSurface(
    shape: Shape,
    elevation: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalPlayerTheme.current

    // Glass frosted background color depending on current active UI theme (Light, Dark, Midnight)
    val glassBgColor = if (theme.isDark) {
        if (theme.background == Color.Black) {
            // Midnight Theme: deep high-end AMOLED translucent glass
            Color(0xFF030305).copy(alpha = 0.55f)
        } else {
            // Dark Theme: modern charcoal translucent glass
            Color(0xFF1E1E24).copy(alpha = 0.70f)
        }
    } else {
        // Light Theme: elegant bright frosted translucent glass
        Color(0xFFFDFDFD).copy(alpha = 0.72f)
    }

    // Specular highlight outline (simulating glass edge reflection)
    // Stronger highlight on top, fading to transparent on bottom
    val glassBorderColorTop = if (theme.isDark) {
        if (theme.background == Color.Black) {
            Color(0xFF00E5FF).copy(alpha = 0.35f) // Vibrant cyan specular highlight for Midnight theme
        } else {
            Color.White.copy(alpha = 0.18f) // Refined white specular highlight for Dark theme
        }
    } else {
        Color.White.copy(alpha = 0.65f) // Shiny white highlight for Light theme
    }

    val glassBorderColorBottom = if (theme.isDark) {
        Color.White.copy(alpha = 0.04f)
    } else {
        Color.Black.copy(alpha = 0.06f)
    }

    val borderBrush = Brush.verticalGradient(
        colors = listOf(glassBorderColorTop, glassBorderColorBottom)
    )

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = if (theme.isDark) Color.Black else Color(0xFFAEAEC0).copy(alpha = 0.45f),
                spotColor = if (theme.isDark) Color.Black else Color(0xFFAEAEC0).copy(alpha = 0.45f)
            )
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        glassBgColor,
                        glassBgColor.copy(alpha = glassBgColor.alpha * 0.92f)
                    )
                ),
                shape = shape
            )
            .border(
                border = BorderStroke(1.dp, borderBrush),
                shape = shape
            )
            .clip(shape)
    ) {
        content()
    }
}
