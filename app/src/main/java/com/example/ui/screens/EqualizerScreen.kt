package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalPlayerTheme
import com.example.ui.viewmodel.MusicPlayerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    viewModel: MusicPlayerViewModel,
    onBack: () -> Unit
) {
    val theme = LocalPlayerTheme.current

    val bassBoost by viewModel.bassBoostPower.collectAsState()
    val treble by viewModel.trebleClarityPower.collectAsState()
    val vocal by viewModel.vocalPresencePower.collectAsState()
    val reverb by viewModel.spatialReverbPower.collectAsState()
    val isEnabled by viewModel.isEffectsEnabled.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 48.dp, start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = theme.textPrimary
                )
            }
            Text(
                text = "AudioFX",
                color = theme.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Switch(
                checked = isEnabled,
                onCheckedChange = { viewModel.setEffectsEnabled(it) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = theme.background,
                    checkedTrackColor = theme.primary
                )
            )
        }

        // Equalizer Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(32.dp)
        ) {
            EQSlider(
                name = "Bass Boost",
                value = bassBoost,
                onValueChange = { viewModel.setBassBoostPower(it) },
                enabled = isEnabled,
                theme = theme
            )
            EQSlider(
                name = "Treble Clarity",
                value = treble,
                onValueChange = { viewModel.setTrebleClarityPower(it) },
                enabled = isEnabled,
                theme = theme
            )
            EQSlider(
                name = "Vocal Presence",
                value = vocal,
                onValueChange = { viewModel.setVocalPresencePower(it) },
                enabled = isEnabled,
                theme = theme
            )
            EQSlider(
                name = "Spatial Reverb",
                value = reverb,
                onValueChange = { viewModel.setSpatialReverbPower(it) },
                enabled = isEnabled,
                theme = theme
            )
        }
    }
}

@Composable
fun EQSlider(
    name: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    enabled: Boolean,
    theme: com.example.ui.theme.PlayerThemeColors
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = name,
                color = if (enabled) theme.textPrimary else theme.textSecondary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
            Text(
                text = "${value.toInt()}%",
                color = if (enabled) theme.primary else theme.textSecondary,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..100f,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = theme.primary,
                activeTrackColor = theme.primary,
                inactiveTrackColor = theme.surface
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
