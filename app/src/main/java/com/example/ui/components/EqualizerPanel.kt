package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EqualizerPanel(
    bassBoost: Float,
    onBassBoostChange: (Float) -> Unit,
    treble: Float,
    onTrebleChange: (Float) -> Unit,
    vocalClarity: Float,
    onVocalClarityChange: (Float) -> Unit,
    surroundSound: Float,
    onSurroundSoundChange: (Float) -> Unit,
    isEffectsEnabled: Boolean,
    onToggleEffects: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val themeColors = com.example.ui.theme.LocalPlayerTheme.current
    GlassmorphicSurface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
        elevation = 16.dp,
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Pill Pull Handle
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .background(themeColors.textSecondary.copy(alpha = 0.3f), RoundedCornerShape(2.dp))
                )

                // Header Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Acoustics & Equalizer",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = themeColors.textPrimary,
                        fontFamily = FontFamily.SansSerif
                    )
                    Text(
                        text = "Dismiss",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = themeColors.textSecondary,
                        fontFamily = FontFamily.SansSerif,
                        modifier = Modifier.clickable { onClose() }
                    )
                }

                // Dynamic bypass switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(themeColors.surface.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = if (isEffectsEnabled) Icons.Rounded.MusicNote else Icons.Rounded.MusicOff,
                            contentDescription = "Effects State",
                            tint = if (isEffectsEnabled) themeColors.primary else themeColors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = if (isEffectsEnabled) "Equalizer Enabled" else "Normal Version Playing",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isEffectsEnabled) themeColors.primary else themeColors.textSecondary
                            )
                            Text(
                                text = if (isEffectsEnabled) "High Fidelity effects active" else "Playing pure unmodulated audio",
                                fontSize = 10.sp,
                                color = themeColors.textSecondary
                            )
                        }
                    }
                    Switch(
                        checked = isEffectsEnabled,
                        onCheckedChange = onToggleEffects,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = themeColors.primary,
                            checkedTrackColor = themeColors.primary.copy(alpha = 0.3f),
                            uncheckedThumbColor = themeColors.textSecondary.copy(alpha = 0.6f),
                            uncheckedTrackColor = themeColors.surface
                        )
                    )
                }

                // Quick Presets Label
                Text(
                    text = "Sound Profile Presets",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isEffectsEnabled) themeColors.textSecondary else themeColors.textSecondary.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.Start)
                )
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val presets = listOf(
                        "Pure Bass" to (90f to 30f),
                        "Vocal Classic" to (20f to 80f),
                        "Stadium 3D" to (50f to 90f),
                        "Balanced" to (50f to 50f)
                    )

                    presets.forEach { (name, values) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .background(
                                    if (isEffectsEnabled) themeColors.surface else themeColors.surface.copy(alpha = 0.4f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(enabled = isEffectsEnabled) {
                                    onBassBoostChange(values.first)
                                    onTrebleChange(100f - values.first)
                                    onVocalClarityChange(values.second)
                                    onSurroundSoundChange((values.first + values.second) / 2)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = name,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isEffectsEnabled) themeColors.primary else themeColors.primary.copy(alpha = 0.4f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Sliders Container
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Bass Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "🔊 Bass Boost",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isEffectsEnabled) themeColors.textPrimary else themeColors.textPrimary.copy(alpha = 0.5f)
                            )
                            Text(
                                text = "${bassBoost.toInt()}%",
                                fontSize = 12.sp,
                                color = if (isEffectsEnabled) themeColors.primary else themeColors.primary.copy(alpha = 0.5f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = bassBoost,
                            onValueChange = onBassBoostChange,
                            valueRange = 0f..100f,
                            enabled = isEffectsEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = themeColors.primary,
                                activeTrackColor = themeColors.primary,
                                inactiveTrackColor = themeColors.textSecondary.copy(alpha = 0.2f),
                                disabledThumbColor = themeColors.textSecondary.copy(alpha = 0.3f),
                                disabledActiveTrackColor = themeColors.textSecondary.copy(alpha = 0.2f),
                                disabledInactiveTrackColor = themeColors.textSecondary.copy(alpha = 0.1f)
                            )
                        )
                    }

                    // Treble Booster Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "🎵 Treble Clarity",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isEffectsEnabled) themeColors.textPrimary else themeColors.textPrimary.copy(alpha = 0.5f)
                            )
                            Text(
                                text = "${treble.toInt()}%",
                                fontSize = 12.sp,
                                color = if (isEffectsEnabled) themeColors.primary else themeColors.primary.copy(alpha = 0.5f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = treble,
                            onValueChange = onTrebleChange,
                            valueRange = 0f..100f,
                            enabled = isEffectsEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = themeColors.primary,
                                activeTrackColor = themeColors.primary,
                                inactiveTrackColor = themeColors.textSecondary.copy(alpha = 0.2f),
                                disabledThumbColor = themeColors.textSecondary.copy(alpha = 0.3f),
                                disabledActiveTrackColor = themeColors.textSecondary.copy(alpha = 0.2f),
                                disabledInactiveTrackColor = themeColors.textSecondary.copy(alpha = 0.1f)
                            )
                        )
                    }

                    // Vocal Clarity Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "🎤 Vocal Presence",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isEffectsEnabled) themeColors.textPrimary else themeColors.textPrimary.copy(alpha = 0.5f)
                            )
                            Text(
                                text = "${vocalClarity.toInt()}%",
                                fontSize = 12.sp,
                                color = if (isEffectsEnabled) themeColors.primary else themeColors.primary.copy(alpha = 0.5f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = vocalClarity,
                            onValueChange = onVocalClarityChange,
                            valueRange = 0f..100f,
                            enabled = isEffectsEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = themeColors.primary,
                                activeTrackColor = themeColors.primary,
                                inactiveTrackColor = themeColors.textSecondary.copy(alpha = 0.2f),
                                disabledThumbColor = themeColors.textSecondary.copy(alpha = 0.3f),
                                disabledActiveTrackColor = themeColors.textSecondary.copy(alpha = 0.2f),
                                disabledInactiveTrackColor = themeColors.textSecondary.copy(alpha = 0.1f)
                            )
                        )
                    }

                    // Spatial 3D / Surround Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "🌌 Spatial 3D Reverb",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isEffectsEnabled) themeColors.textPrimary else themeColors.textPrimary.copy(alpha = 0.5f)
                            )
                            Text(
                                text = "${surroundSound.toInt()}%",
                                fontSize = 12.sp,
                                color = if (isEffectsEnabled) themeColors.primary else themeColors.primary.copy(alpha = 0.5f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = surroundSound,
                            onValueChange = onSurroundSoundChange,
                            valueRange = 0f..100f,
                            enabled = isEffectsEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = themeColors.primary,
                                activeTrackColor = themeColors.primary,
                                inactiveTrackColor = themeColors.textSecondary.copy(alpha = 0.2f),
                                disabledThumbColor = themeColors.textSecondary.copy(alpha = 0.3f),
                                disabledActiveTrackColor = themeColors.textSecondary.copy(alpha = 0.2f),
                                disabledInactiveTrackColor = themeColors.textSecondary.copy(alpha = 0.1f)
                            )
                        )
                    }
                }
            }
        }
    }
}
