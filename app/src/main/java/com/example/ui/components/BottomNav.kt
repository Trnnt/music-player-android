package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalPlayerTheme

@Composable
fun BottomNav(
    selectedTab: String,
    onTabSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val themeColors = LocalPlayerTheme.current
    GlassmorphicSurface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        elevation = 16.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(80.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 12.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
        // Home Navigation Icon
        NavItem(
            isSelected = selectedTab == "home",
            onClick = { onTabSelect("home") }
        ) { color, isSelected ->
            Canvas(modifier = Modifier.size(24.dp)) {
                val path = Path().apply {
                    moveTo(size.width * 0.5f, size.height * 0.15f)
                    lineTo(size.width * 0.18f, size.height * 0.45f)
                    lineTo(size.width * 0.28f, size.height * 0.45f)
                    lineTo(size.width * 0.28f, size.height * 0.85f)
                    lineTo(size.width * 0.72f, size.height * 0.85f)
                    lineTo(size.width * 0.72f, size.height * 0.45f)
                    lineTo(size.width * 0.82f, size.height * 0.45f)
                    close()
                }
                drawPath(
                    path = path,
                    color = color,
                    style = if (isSelected) androidx.compose.ui.graphics.drawscope.Fill else Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round)
                )
            }
        }

        // Planet/Explore Navigation Icon (Saturn style)
        NavItem(
            isSelected = selectedTab == "explore",
            onClick = { onTabSelect("explore") }
        ) { color, isSelected ->
            Canvas(modifier = Modifier.size(28.dp)) {
                // Centered planet body
                drawCircle(
                    color = color,
                    radius = 7.dp.toPx(),
                    style = if (isSelected) androidx.compose.ui.graphics.drawscope.Fill else Stroke(width = 2.dp.toPx())
                )
                // Diagonal Ring
                withTransform({
                    rotate(degrees = -28f, pivot = center)
                }) {
                    drawOval(
                        color = color,
                        topLeft = Offset(center.x - 14.dp.toPx(), center.y - 4.dp.toPx()),
                        size = Size(28.dp.toPx(), 8.dp.toPx()),
                        style = Stroke(width = if (isSelected) 3.5.dp.toPx() else 2.dp.toPx())
                    )
                }
            }
        }

        // Bookmark Navigation Icon
        NavItem(
            isSelected = selectedTab == "bookmark",
            onClick = { onTabSelect("bookmark") }
        ) { color, isSelected ->
            Canvas(modifier = Modifier.size(24.dp)) {
                val path = Path().apply {
                    moveTo(size.width * 0.28f, size.height * 0.15f)
                    lineTo(size.width * 0.72f, size.height * 0.15f)
                    lineTo(size.width * 0.72f, size.height * 0.85f)
                    lineTo(size.width * 0.50f, size.height * 0.65f)
                    lineTo(size.width * 0.28f, size.height * 0.85f)
                    close()
                }
                drawPath(
                    path = path,
                    color = color,
                    style = if (isSelected) androidx.compose.ui.graphics.drawscope.Fill else Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round)
                )
            }
        }
    }
}
}

@Composable
private fun RowScope.NavItem(
    isSelected: Boolean,
    onClick: () -> Unit,
    content: @Composable (Color, Boolean) -> Unit
) {
    val themeColors = LocalPlayerTheme.current
    val color = if (isSelected) {
        themeColors.primary
    } else {
        if (themeColors.isDark) Color(0xFF6E6E73) else Color(0xFFBBBBBB)
    }
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content(color, isSelected)
    }
}
