package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioVisualizerHelper
import com.example.ui.theme.LocalPlayerTheme

@Composable
fun WaveformBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val themeColors = LocalPlayerTheme.current
    
    // Collect the frequency and waveform states in real-time
    val rawWaveform by AudioVisualizerHelper.waveform.collectAsState()
    val frequencies by AudioVisualizerHelper.frequencies.collectAsState()
    
    // Toggle between distinct visualization modes when tapped!
    var visualizerMode by remember { mutableStateOf(0) } // 0: Laser Waveform HUD, 1: Digital Spectrum Analyzer, 2: Smooth Oscilloscope

    val modeText = when (visualizerMode) {
        0 -> "Laser Waveform HUD"
        1 -> "Digital Spectrum Analyzer"
        else -> "Smooth Oscilloscope"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Visualizer Screen (Beautiful Glass-like terminal)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable { visualizerMode = (visualizerMode + 1) % 3 }
        ) {
            Canvas(
                modifier = Modifier.fillMaxSize()
            ) {
                val width = size.width
                val height = size.height
                val midY = height / 2f
                
                // 1. Draw glowing grid background for high-tech HUD look
                val gridColor = if (themeColors.isDark) Color(0xFF1E3A8A).copy(alpha = 0.15f) else Color(0xFF3B82F6).copy(alpha = 0.08f)
                val gridSpacing = 16.dp.toPx()
                
                // Vertical lines
                var x = 0f
                while (x < width) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, height), strokeWidth = 1.dp.toPx())
                    x += gridSpacing
                }
                // Horizontal lines
                var y = 0f
                while (y < height) {
                    drawLine(gridColor, Offset(0f, y), Offset(width, y), strokeWidth = 1.dp.toPx())
                    y += gridSpacing
                }
                
                // Add center horizontal dashed line in golden/neon yellow
                val centerDashedColor = if (themeColors.isDark) Color(0xFFFBBF24).copy(alpha = 0.35f) else Color(0xFFD97706).copy(alpha = 0.2f)
                val dashLength = 8.dp.toPx()
                val gapLength = 5.dp.toPx()
                var currentX = 0f
                while (currentX < width) {
                    drawLine(
                        color = centerDashedColor,
                        start = Offset(currentX, midY),
                        end = Offset((currentX + dashLength).coerceAtMost(width), midY),
                        strokeWidth = 1.dp.toPx()
                    )
                    currentX += dashLength + gapLength
                }

                // 2. Render selected visualization mode
                when (visualizerMode) {
                    0 -> {
                        // HYBRID NEON WAVEFORM AND FREQUENCIES (HUD Style)
                        // Underlay: Soft glowing frequencies
                        if (frequencies.isNotEmpty()) {
                            val barCount = frequencies.size
                            val barSpacing = 3.dp.toPx()
                            val totalSpacing = (barCount - 1) * barSpacing
                            val barWidth = (width - totalSpacing) / barCount
                            val barBrush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF3B82F6).copy(alpha = 0.45f),
                                    Color(0xFF60A5FA).copy(alpha = 0.01f)
                                )
                            )
                            
                            for (i in frequencies.indices) {
                                val amplitude = frequencies[i]
                                val barHeight = (height * 0.7f) * amplitude
                                val left = i * (barWidth + barSpacing)
                                val top = height - barHeight
                                
                                drawRect(
                                    brush = barBrush,
                                    topLeft = Offset(left, top),
                                    size = Size(barWidth, barHeight)
                                )
                            }
                        }

                        // Overlay: Sharp Neon Cyan Laser Wave
                        if (rawWaveform.isNotEmpty()) {
                            val path = Path()
                            val step = width / (rawWaveform.size - 1)
                            
                            for (i in rawWaveform.indices) {
                                val xPos = i * step
                                val offsetAmplitude = rawWaveform[i]
                                val yPos = midY + (midY * 0.75f * offsetAmplitude)
                                if (i == 0) {
                                    path.moveTo(xPos, yPos)
                                } else {
                                    path.lineTo(xPos, yPos)
                                }
                            }
                            
                            // Draw thick neon glow path
                            drawPath(
                                path = path,
                                color = Color(0xFF10B981).copy(alpha = 0.25f),
                                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                            )
                            // Draw core laser line
                            drawPath(
                                path = path,
                                color = Color(0xFF34D399),
                                style = Stroke(width = 1.5f.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                    1 -> {
                        // DIGITAL SPECTRUM ANALYZER
                        if (frequencies.isNotEmpty()) {
                            val barCount = frequencies.size
                            val barSpacing = 4.dp.toPx()
                            val totalSpacing = (barCount - 1) * barSpacing
                            val barWidth = (width - totalSpacing) / barCount
                            
                            val bassColor = Color(0xFFEF4444)
                            val midColor = Color(0xFF8B5CF6)
                            val trebleColor = Color(0xFF3B82F6)
                            
                            val bassBrush = Brush.verticalGradient(listOf(bassColor, bassColor.copy(alpha = 0.2f)))
                            val midBrush = Brush.verticalGradient(listOf(midColor, midColor.copy(alpha = 0.2f)))
                            val trebleBrush = Brush.verticalGradient(listOf(trebleColor, trebleColor.copy(alpha = 0.2f)))
                            
                            for (i in frequencies.indices) {
                                val amplitude = frequencies[i]
                                val barHeight = (height * 0.85f) * amplitude
                                val left = i * (barWidth + barSpacing)
                                val top = (height - barHeight) / 2f // Centered vertically
                                
                                val activeBrush = when {
                                    i < barCount * 0.3f -> bassBrush
                                    i < barCount * 0.7f -> midBrush
                                    else -> trebleBrush
                                }
                                
                                drawRoundRect(
                                    brush = activeBrush,
                                    topLeft = Offset(left, top),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                )
                            }
                        }
                    }
                    else -> {
                        // SMOOTH GLOW OSCILLOSCOPE (Linear laser trace)
                        if (rawWaveform.isNotEmpty()) {
                            val path = Path()
                            val step = width / (rawWaveform.size - 1)
                            
                            for (i in rawWaveform.indices) {
                                val xPos = i * step
                                val offsetAmplitude = rawWaveform[i]
                                val yPos = midY + (midY * 0.7f * offsetAmplitude)
                                if (i == 0) {
                                    path.moveTo(xPos, yPos)
                                } else {
                                    val prevX = (i - 1) * step
                                    val prevAmplitude = rawWaveform[i - 1]
                                    val prevY = midY + (midY * 0.7f * prevAmplitude)
                                    
                                    val controlX1 = prevX + step / 2f
                                    val controlY1 = prevY
                                    val controlX2 = prevX + step / 2f
                                    val controlY2 = yPos
                                    
                                    path.cubicTo(controlX1, controlY1, controlX2, controlY2, xPos, yPos)
                                }
                            }
                            
                            // Draw thick neon pink glow
                            drawPath(
                                path = path,
                                color = Color(0xFFF43F5E).copy(alpha = 0.35f),
                                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                            )
                            // Draw core line
                            drawPath(
                                path = path,
                                color = Color(0xFFFFF1F2),
                                style = Stroke(width = 1.5f.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }
            }
        }
        
        Spacer(modifier = Modifier.height(12.dp))
        
        // Interactive Badge
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { visualizerMode = (visualizerMode + 1) % 3 }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Switch Visualizer Style",
                tint = themeColors.primary,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = modeText.uppercase(),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = themeColors.textPrimary,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
        }
    }
}
