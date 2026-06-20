package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.sin

@Composable
fun VoiceAssistantPanel(
    status: String, // Idle, Listening, Analyzing speech..., Success, Match Error, Cancelled
    processedText: String,
    resultMsg: String,
    isSuccess: Boolean,
    onTriggerListen: () -> Unit,
    onExecuteCommandText: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val themeColors = com.example.ui.theme.LocalPlayerTheme.current
    
    // Dynamic mic wave pulse scaling using a continuous infinite linear animation
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseRatio by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (status.startsWith("Listening") || status.startsWith("Analyzing")) 1.45f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseRatio"
    )

    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    GlassmorphicSurface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
        elevation = 16.dp,
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Drag handle line
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 4.dp)
                    .background(themeColors.textSecondary.copy(alpha = 0.3f), RoundedCornerShape(2.dp))
            )

            // Dynamic Panel Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                color = when (status) {
                                    "Success" -> Color(0xFF10B981)
                                    "Match Error" -> Color(0xFFF59E0B)
                                    "Listening" -> Color(0xFF3B82F6)
                                    else -> themeColors.textSecondary.copy(alpha = 0.5f)
                                },
                                shape = CircleShape
                            )
                    )
                    Text(
                        text = "VOICE ASSISTANT HUD",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = themeColors.textSecondary,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.5.sp
                    )
                }
                Text(
                    text = "CLOSE",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = themeColors.primary,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clickable { onClose() }
                        .padding(4.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Central Animated Pulse Microphone Node
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(110.dp)
                    .clickable { onTriggerListen() }
            ) {
                // Wave Animation Canvas (Rings expanding outwards when recording)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radiusBase = 32.dp.toPx()
                    val pulseRadius = radiusBase * pulseRatio
                    
                    // Draw outer subtle radar wave fields
                    if (status.startsWith("Listening") || status.startsWith("Analyzing")) {
                        for (i in 1..2) {
                            drawCircle(
                                color = themeColors.primary.copy(alpha = 0.12f / i),
                                radius = pulseRadius + (i * 12.dp.toPx()),
                                center = center
                            )
                        }
                    }

                    // Draw glow base
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                themeColors.primary.copy(alpha = 0.25f),
                                Color.Transparent
                            )
                        ),
                        radius = pulseRadius,
                        center = center
                    )
                }

                // Solid Core Mic Button
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    themeColors.primary,
                                    themeColors.primary.copy(alpha = 0.85f)
                                )
                            ),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Voice Stream Recorder Micro",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // Command transcription details readouts
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = when (status) {
                        "Listening" -> "ALIVE & LISTENING"
                        "Success" -> "COMMAND FULLY EXECUTED"
                        "Match Error" -> "CANNOT RESOLVE PHRASE"
                        "Analyzing speech..." -> "PROCESSING SIGNALS..."
                        else -> status.uppercase()
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (status) {
                        "Success" -> Color(0xFF10B981)
                        "Match Error" -> Color(0xFFF59E0B)
                        "Listening" -> themeColors.primary
                        else -> themeColors.textPrimary
                    },
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )

                if (processedText.isNotEmpty()) {
                    Text(
                        text = "\"$processedText\"",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = themeColors.textPrimary,
                        fontFamily = FontFamily.SansSerif,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                Text(
                    text = resultMsg,
                    fontSize = 12.sp,
                    color = themeColors.textSecondary,
                    textAlign = TextAlign.Center,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // VOCAL SHORTCUT DIRECTIVES (Interactive Shortcut Pills)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "VOCAL SHORTCUTS (TAP TO TEST DIRECTLY)",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = themeColors.textSecondary.copy(alpha = 0.8f),
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(bottom = 2.dp)
                )

                val suggestions = listOf(
                    "Play Ethereal Journey" to "🎵 Play Ethereal Journey",
                    "Play Synthwave Sunset" to "🌅 Play Synthwave Sunset",
                    "Skip Track" to "⏭️ Skip Track / Next Song",
                    "Intelligent Shuffle" to "🔀 Intelligent Shuffle Mode"
                )

                suggestions.forEach { (cmdVal, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .background(themeColors.surface.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onExecuteCommandText(cmdVal) }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = themeColors.textPrimary
                        )
                        Text(
                            text = "COMMAND",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = themeColors.primary,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
