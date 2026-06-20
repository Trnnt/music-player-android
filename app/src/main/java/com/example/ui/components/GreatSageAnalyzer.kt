package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MusicPlayerManager
import com.example.data.Song
import com.example.ui.theme.LocalPlayerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GreatSageAnalyzerDialog(
    isOpen: Boolean,
    onDismissRequest: () -> Unit,
    isPlaying: Boolean,
    songsList: List<Song>,
    bassBoost: Float,
    treble: Float,
    vocalClarity: Float,
    surroundSound: Float,
    onSetBass: (Float) -> Unit,
    onSetTreble: (Float) -> Unit,
    onSetVocal: (Float) -> Unit,
    onSetSurround: (Float) -> Unit,
    isEffectsEnabled: Boolean,
    onToggleEffects: (Boolean) -> Unit,
    onPlaySong: (Int) -> Unit
) {
    if (!isOpen) return

    val themeColors = LocalPlayerTheme.current
    val context = LocalContext.current

    // Holographic core rotation animations
    val infiniteTransition = rememberInfiniteTransition(label = "HolographicRotation")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val breathingScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathing"
    )

    // Analyze status string with automated typewriter effect!
    val currentSongName = MusicPlayerManager.getActiveSong()?.title ?: "Ambient Static"
    val coroutineScope = rememberCoroutineScope()
    var isOracleProcessing by remember { mutableStateOf(false) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var analyticLog by remember { mutableStateOf("Initializing Cognition Core...") }

    LaunchedEffect(currentSongName, isPlaying) {
        if (!isOracleProcessing) {
            isAnalyzing = true
            analyticLog = "Sensing acoustics..."
            delay(600)
            analyticLog = if (isPlaying) {
                "Absorbing sonic frequencies of '$currentSongName'..."
            } else {
                "Standby loop active. Ready to ingest acoustic data."
            }
            isAnalyzing = false
        }
    }

    // Acoustic calculations derived from active parameters
    val magiculeLevel = ((bassBoost + treble + vocalClarity + surroundSound) / 4f * 8.5f + 150f).toInt()
    
    val bassAnalysis = when {
        bassBoost == 50f -> "NORMAL BASELINE"
        bassBoost > 75f -> "VOLCANIC RESONANCE"
        bassBoost > 40f -> "BALANCED SUB"
        else -> "DAMPED RESONANCE"
    }
    
    val vocalAnalysis = when {
        vocalClarity == 60f -> "STANDARD INTEGRITY"
        vocalClarity > 75f -> "DIVINE REVELATION"
        vocalClarity > 40f -> "CLEAR SPEECH"
        else -> "MUFFLED CORE"
    }

    val surroundAnalysis = when {
        surroundSound == 30f -> "FLAT STEREO PASS"
        surroundSound > 75f -> "HYPER-SPACE FIELD"
        surroundSound > 40f -> "ATMOSPHERIC EXPANSE"
        else -> "CONFINED DIMENSION"
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(2.dp, themeColors.primary.copy(alpha = 0.6f), RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            color = themeColors.background,
            tonalElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header Panel Tag
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = "Great Sage",
                            tint = themeColors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "GREAT SAGE AUDIO COGNITION",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = themeColors.primary,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    IconButton(
                        onClick = onDismissRequest,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = themeColors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // 1b. Dynamic bypass switch for normal version bypass
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(themeColors.surface.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isEffectsEnabled) "COGNITION CORE: ACTIVE" else "COGNITION CORE: STANDBY",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isEffectsEnabled) themeColors.primary else themeColors.textSecondary,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = if (isEffectsEnabled) "Voice of the World filters applied" else "Standard mode (Normal Version playing)",
                            fontSize = 10.sp,
                            color = themeColors.textSecondary
                        )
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

                // 2. Cosmic 3D core visualizer with Animated Rose Trail Logo
                RoseTrailLogoVisualizer(
                    modifier = Modifier
                        .size(160.dp)
                        .scale(if (isPlaying) breathingScale else 1.0f),
                    logoResId = com.example.R.drawable.rimuru_logo,
                    logoSizePercent = 0.38f,
                    isPlaying = isPlaying || isAnalyzing || isOracleProcessing
                )

                // 3. Cybernetic Output / Terminal Logs
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (themeColors.isDark) Color(0xFF0F0F15) else Color(0xFFF0F4FC),
                            RoundedCornerShape(12.dp)
                        )
                        .border(
                            1.dp,
                            themeColors.primary.copy(alpha = 0.25f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "SYSTEM READY",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = themeColors.primary
                            )
                            Text(
                                text = if (isEffectsEnabled) "COGNITIVE STRENGTH: ${magiculeLevel} MAG" else "COGNITIVE STRENGTH: BYPASSED",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = if (!isEffectsEnabled) themeColors.textSecondary else if (magiculeLevel > 700) Color(0xFFFF5E5E) else themeColors.textPrimary
                            )
                        }

                        Divider(color = themeColors.primary.copy(alpha = 0.15f), thickness = 1.dp)

                        Text(
                            text = "> $analyticLog",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = themeColors.textPrimary,
                            modifier = Modifier.alpha(if (isAnalyzing) 0.5f else 1.0f)
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "BASS RESOLUTION:\nVOCAL PURITY:\nSPATIAL RANGE:",
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                color = themeColors.textSecondary,
                                lineHeight = 14.sp
                            )
                            Text(
                                text = "$bassAnalysis\n$vocalAnalysis\n$surroundAnalysis",
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                color = themeColors.primary,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }

                // 4. Slime Skill Harmonizers (Presets)
                Text(
                    text = "INVOKE ALCHEMY PRESETS:",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = themeColors.textSecondary,
                    modifier = Modifier.align(Alignment.Start)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Skill Predator Mode (Bass Boost Focus)
                    Button(
                        onClick = {
                            onToggleEffects(true)
                            onSetBass(95f)
                            onSetTreble(30f)
                            onSetVocal(45f)
                            onSetSurround(85f)
                            Toast.makeText(context, "Great Sage: 'Predator' mode simulated. Deep resonance boosted.", Toast.LENGTH_SHORT).show()
                            analyticLog = "Core Synchronized: PREDATOR BASS RECONFIG"
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = themeColors.primary.copy(alpha = 0.15f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(imageVector = Icons.Rounded.Whatshot, contentDescription = "Predator", tint = themeColors.primary, modifier = Modifier.size(16.dp))
                            Text("Predator", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = themeColors.textPrimary)
                        }
                    }

                    // Skill Raphael Mode (Vocal Detail focus)
                    Button(
                        onClick = {
                            onToggleEffects(true)
                            onSetBass(35f)
                            onSetTreble(85f)
                            onSetVocal(95f)
                            onSetSurround(50f)
                            Toast.makeText(context, "Great Sage: 'Raphael wisdom' invoked. Supreme clarity balanced.", Toast.LENGTH_SHORT).show()
                            analyticLog = "Core Synchronized: RAPHAEL CLARITY FIELD"
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = themeColors.primary.copy(alpha = 0.15f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(imageVector = Icons.Rounded.VerifiedUser, contentDescription = "Raphael", tint = themeColors.primary, modifier = Modifier.size(16.dp))
                            Text("Raphael", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = themeColors.textPrimary)
                        }
                    }

                    // Skill Gluttony (Spatial immersion focus)
                    Button(
                        onClick = {
                            onToggleEffects(true)
                            onSetBass(75f)
                            onSetTreble(55f)
                            onSetVocal(65f)
                            onSetSurround(95f)
                            Toast.makeText(context, "Great Sage: 'Gluttony' matrix active. Audio expansion expanded.", Toast.LENGTH_SHORT).show()
                            analyticLog = "Core Synchronized: GLUTTONY FIELD ACCELERATED"
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = themeColors.primary.copy(alpha = 0.15f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(imageVector = Icons.Rounded.Cyclone, contentDescription = "Gluttony", tint = themeColors.primary, modifier = Modifier.size(16.dp))
                            Text("Gluttony", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = themeColors.textPrimary)
                        }
                    }

                    // Skill Standby / Normal Mode (Standard un-equalized state)
                    Button(
                        onClick = {
                            onSetBass(50f)
                            onSetTreble(40f)
                            onSetVocal(60f)
                            onSetSurround(30f)
                            onToggleEffects(false)
                            Toast.makeText(context, "Great Sage Standby: Audio returned to normal levels.", Toast.LENGTH_SHORT).show()
                            analyticLog = "Core Standby: NORMAL FIELD RESTORED"
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = themeColors.primary.copy(alpha = 0.15f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(imageVector = Icons.Rounded.Refresh, contentDescription = "Normal", tint = themeColors.primary, modifier = Modifier.size(16.dp))
                            Text("Normal", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = themeColors.textPrimary)
                        }
                    }
                }

                // 5. Oracle Random Song Match Predictor
                Button(
                    onClick = {
                        if (songsList.isNotEmpty() && !isOracleProcessing) {
                            coroutineScope.launch {
                                isOracleProcessing = true
                                isAnalyzing = true
                                
                                val activeSong = MusicPlayerManager.getActiveSong()
                                
                                analyticLog = "Notice. Voice of the World activated. Sensing magicule resonance..."
                                delay(700)
                                
                                val maxParam = listOf(bassBoost, treble, vocalClarity, surroundSound).maxOrNull() ?: 0f
                                val primarySkill = when (maxParam) {
                                    bassBoost -> "Ultimate Skill [Lord of Resonance: Beelzebuth]"
                                    treble -> "Unique Skill [Acoustic Predator]"
                                    vocalClarity -> "Ultimate Skill [Lord of Wisdom: Raphael]"
                                    else -> "Ultimate Skill [Lord of Space-Time: Yog-Sothoth]"
                                }
                                
                                analyticLog = "Notice. Individual: Rimuru Tempest. Activating $primarySkill..."
                                delay(800)
                                
                                analyticLog = "Notice. Subject analysis: Vocal ${vocalClarity.toInt()}%, Bass ${bassBoost.toInt()}%, Echo ${surroundSound.toInt()}%."
                                delay(800)
                                
                                // Perform rapid calculation simulation to select the best song
                                val bestIndex = songsList.indices.maxByOrNull { i ->
                                    val s = songsList[i]
                                    var sScore = 10f
                                    val t = s.title.lowercase()
                                    val a = s.artist.lowercase()
                                    val col = s.colorHex.lowercase()
                                    
                                    // Bass alignment
                                    if (bassBoost > 50f) {
                                        if (col == "#8b4040" || col == "#1a1a1a" || col == "#2a2a2a") sScore += bassBoost * 0.4f
                                        if (t.contains("dark") || t.contains("crimson") || t.contains("black") || a.contains("henry")) sScore += 25f
                                    }
                                    // Vocal/Treble alignment
                                    if (vocalClarity > 50f || treble > 50f) {
                                        if (col == "#c8c8d0" || col == "#d4c5a0" || col == "#a0a8b8") sScore += (vocalClarity + treble) * 0.2f
                                        if (t.contains("dream") || t.contains("horizon") || t.contains("light") || a.contains("joki") || a.contains("esther")) sScore += 25f
                                    }
                                    // Spatial alignment
                                    if (surroundSound > 50f) {
                                        if (col == "#6c5b7b" || col == "#606070" || col == "#4a6e8a" || col == "#888888") sScore += surroundSound * 0.4f
                                        if (t.contains("phantom") || t.contains("cassette") || t.contains("forgotten") || t.contains("synthwave") || t.contains("cyberpunk") || a.contains("sullivan")) sScore += 25f
                                    }
                                    // Small random jitter so different songs can eventually play
                                    sScore += Random.nextInt(10)
                                    sScore
                                } ?: 0
                                
                                val chosenSong = songsList[bestIndex]
                                
                                analyticLog = "Notice. Requisite conditions met. Harmonizer found! Species Sync match found: '${chosenSong.title}'."
                                delay(800)
                                
                                analyticLog = "Notice. Evolution successful. Playing synchronized sonic frequency..."
                                delay(500)
                                
                                onPlaySong(bestIndex)
                                Toast.makeText(
                                    context,
                                    "VOTW: Species Sync complete! Selected '${chosenSong.title}' with $primarySkill.",
                                    Toast.LENGTH_LONG
                                ).show()
                                
                                isAnalyzing = false
                                isOracleProcessing = false
                            }
                        } else if (songsList.isEmpty()) {
                            Toast.makeText(context, "Oracle standby: Scanning library...", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !isOracleProcessing,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = themeColors.primary,
                        disabledContainerColor = themeColors.primary.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isOracleProcessing) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(imageVector = Icons.Rounded.BlurOn, contentDescription = "Prediction", tint = Color.White)
                        }
                        Text(
                            text = if (isOracleProcessing) "SYNTHESIZING ACQUISITION..." else "VOICE OF THE WORLD ORACLE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
