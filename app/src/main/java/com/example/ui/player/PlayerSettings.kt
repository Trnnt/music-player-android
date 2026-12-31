package com.example.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MotionPhotosOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppSettings
import com.example.ui.components.ArtworkLoader
import com.example.ui.theme.LocalPlayerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Profile + Settings (v1.9.0 production redesign): grouped sections,
 * profile header card, icon tiles, title+subtitle rows, switches and
 * chevrons — structure inspired by the user's reference, MuZik dark +
 * green identity kept. Every row is wired to real behaviour.
 */
@Composable
fun PlayerProfileScreen(
    userEmail: String?,
    firebaseStatus: String,
    themeName: String,
    sleepTimerRemainingSeconds: Int,
    likedCount: Int,
    playlistCount: Int,
    recentlyPlayedCount: Int,
    listeningSummary: String,
    onBack: () -> Unit,
    onOpenFirebase: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenGreatSage: () -> Unit,
    streamQualityKbps: Int = 320,
    onSetStreamQuality: (Int) -> Unit = {},
    bridgeStatus: String = "Off",
    onOpenBridge: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    val context = LocalContext.current

    var canvasMode by remember {
        mutableStateOf(com.example.data.PlaybackStore.loadBackgroundMode(context))
    }
    var popupEnabled by remember {
        mutableStateOf(com.example.service.FloatingSongPopup.isEnabled(context))
    }
    var popupPermitted by remember {
        mutableStateOf(com.example.service.FloatingSongPopup.hasOverlayPermission(context))
    }
    var explicitFilter by remember { mutableStateOf(AppSettings.explicitFilter(context)) }
    var dataSaver by remember { mutableStateOf(AppSettings.dataSaver(context)) }
    var reduceMotion by remember { mutableStateOf(AppSettings.reduceMotion(context)) }
    var haptics by remember { mutableStateOf(AppSettings.haptics(context)) }
    var wifiOnly by remember { mutableStateOf(AppSettings.wifiOnlyDownloads(context)) }
    val hasCrashLog = remember { com.example.data.CrashLog.hasEntries(context) }
    var cacheBytes by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(Unit) {
        cacheBytes = withContext(Dispatchers.IO) {
            ArtworkLoader.cacheSizeBytes(context) +
                com.example.service.OnlineMusicService.cacheSizeBytes()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = theme.textPrimary)
                    }
                    Text("Settings", color = theme.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                // Profile header card
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp)).background(theme.cardBg)
                        .clickable { onOpenFirebase() }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(60.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(theme.primary, theme.primary.copy(alpha = 0.55f)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            userEmail?.firstOrNull()?.uppercase() ?: "N",
                            color = Color.Black, fontSize = 26.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            userEmail ?: "MuZik listener",
                            color = theme.textPrimary, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text("Great Sage Audio · Free plan", color = theme.textSecondary, fontSize = 13.sp)
                        Text(firebaseStatus, color = theme.primary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Open account", tint = theme.textSecondary)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp)).background(theme.cardBg)
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ProfileStat(likedCount.toString(), "Liked songs")
                    ProfileStat(playlistCount.toString(), "Playlists")
                    ProfileStat(recentlyPlayedCount.toString(), "Recently played")
                }
                Spacer(Modifier.height(10.dp))
                Text(listeningSummary, color = theme.textSecondary, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }

        item {
            SettingsSection("Account & Sync") {
                SettingsRow(Icons.Rounded.CloudSync, "Account & cloud sync",
                    firebaseStatus, onClick = onOpenFirebase)
                SettingsDivider()
                SettingsRow(Icons.Rounded.Cast, "Bridge Anywhere & LAN",
                    "Play on your laptop, any network · $bridgeStatus", onClick = onOpenBridge)
            }
        }

        item {
            SettingsSection("Playback") {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingsIcon(Icons.Rounded.Speed)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Streaming quality", color = theme.textPrimary,
                                fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("Applies from the next online track. Higher uses more data.",
                                color = theme.textSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(96 to "Data saver", 160 to "Normal", 320 to "High")
                            .forEach { (kbps, label) ->
                                val selected = streamQualityKbps == kbps
                                Column(
                                    modifier = Modifier.weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) theme.primary else theme.surface)
                                        .clickable { onSetStreamQuality(kbps) }
                                        .semantics { contentDescription = "Streaming quality $label $kbps kbps" }
                                        .padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("$kbps kbps",
                                        color = if (selected) Color.Black else theme.textPrimary,
                                        fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                        maxLines = 1, softWrap = false)
                                    Text(label,
                                        color = if (selected) Color.Black else theme.textSecondary,
                                        fontSize = 11.sp, maxLines = 1, softWrap = false)
                                }
                            }
                    }
                }
                SettingsDivider()
                SettingsRow(Icons.Rounded.Bedtime, "Sleep timer",
                    if (sleepTimerRemainingSeconds > 0)
                        "${formatDuration(sleepTimerRemainingSeconds)} left"
                    else "Stop playback after a set time",
                    onClick = onOpenSleepTimer)
                SettingsDivider()
                SettingsRow(Icons.Rounded.Mic, "Voice assistant",
                    "Play, search and control by voice", onClick = onOpenVoice)
                SettingsDivider()
                SettingsSwitchRow(Icons.Rounded.PictureInPictureAlt, "Floating song popup",
                    if (popupEnabled && !popupPermitted)
                        "Permission needed: allow display over other apps"
                    else "Small popup when the song changes in other apps",
                    checked = popupEnabled,
                    onCheckedChange = { enabled ->
                        popupEnabled = enabled
                        com.example.service.FloatingSongPopup.setEnabled(context, enabled)
                        popupPermitted =
                            com.example.service.FloatingSongPopup.hasOverlayPermission(context)
                        if (enabled && !popupPermitted) {
                            com.example.service.FloatingSongPopup
                                .openOverlayPermissionSettings(context)
                        }
                    })
                SettingsDivider()
                SettingsSwitchRow(Icons.Rounded.Info, "Hide explicit songs",
                    "Filter explicit tracks from search, trending and artists",
                    checked = explicitFilter,
                    onCheckedChange = {
                        explicitFilter = it; AppSettings.setExplicitFilter(context, it)
                    })
            }
        }

        item {
            SettingsSection("Audio") {
                SettingsRow(Icons.Rounded.GraphicEq, "Equalizer & audio effects",
                    "Bass, treble, vocals and spatial reverb", onClick = onOpenEqualizer)
                SettingsDivider()
                SettingsRow(Icons.Rounded.AutoAwesome, "Great Sage analyzer",
                    "Mood mixes and listening insights", onClick = onOpenGreatSage)
            }
        }

        item {
            SettingsSection("Appearance") {
                SettingsRow(Icons.Rounded.Palette, "Theme", themeName, onClick = onOpenTheme)
                SettingsDivider()
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingsIcon(Icons.Rounded.MotionPhotosOff)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Living Canvas", color = theme.textPrimary,
                                fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("Moving artwork behind Now Playing",
                                color = theme.textSecondary, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("LIVING" to "Living", "STILL" to "Still", "OFF" to "Off")
                            .forEach { (mode, label) ->
                                val selected = canvasMode == mode
                                Box(
                                    modifier = Modifier.weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) theme.primary else theme.surface)
                                        .clickable {
                                            canvasMode = mode
                                            com.example.data.PlaybackStore
                                                .saveBackgroundMode(context, mode)
                                        }
                                        .semantics { contentDescription = "Living Canvas $label" }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(label,
                                        color = if (selected) Color.Black else theme.textPrimary,
                                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                        maxLines = 1, softWrap = false)
                                }
                            }
                    }
                }
                SettingsDivider()
                SettingsSwitchRow(Icons.Rounded.MotionPhotosOff, "Reduce motion",
                    "Keep artwork still — no Living Canvas animation",
                    checked = reduceMotion,
                    onCheckedChange = {
                        reduceMotion = it; AppSettings.setReduceMotion(context, it)
                    })
            }
        }

        item {
            SettingsSection("Library & Storage") {
                SettingsSwitchRow(Icons.Rounded.Speed, "Data saver",
                    "96 kbps streaming and smaller artwork on slow networks",
                    checked = dataSaver,
                    onCheckedChange = { enabled ->
                        dataSaver = enabled
                        AppSettings.setDataSaver(context, enabled)
                        if (enabled) onSetStreamQuality(96)
                    })
                SettingsDivider()
                SettingsSwitchRow(Icons.Rounded.Wifi, "Wi-Fi only downloads",
                    "Never download songs over mobile data",
                    checked = wifiOnly,
                    onCheckedChange = {
                        wifiOnly = it; AppSettings.setWifiOnlyDownloads(context, it)
                    })
                SettingsDivider()
                SettingsRow(Icons.Rounded.DeleteSweep, "Clear cache",
                    when {
                        cacheBytes < 0 -> "Artwork and search cache"
                        cacheBytes == 0L -> "Cache is empty"
                        else -> "Artwork and search cache · ${formatBytes(cacheBytes)}"
                    },
                    onClick = {
                        ArtworkLoader.clearCache(context)
                        com.example.service.OnlineMusicService.clearCaches()
                        cacheBytes = 0L
                        try {
                            android.widget.Toast.makeText(
                                context, "Cache cleared", android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } catch (_: Throwable) {}
                    })
            }
        }

        item {
            SettingsSection("Notifications & Privacy") {
                SettingsSwitchRow(Icons.Rounded.Vibration, "Haptic feedback",
                    "Light vibration when you tap songs and controls",
                    checked = haptics,
                    onCheckedChange = {
                        haptics = it; AppSettings.setHaptics(context, it)
                    })
                SettingsDivider()
                SettingsRow(Icons.Rounded.Share,
                    if (hasCrashLog) "Share crash log" else "Crash log",
                    if (hasCrashLog) "Stored only on this device until you share it"
                    else "No crashes logged",
                    onClick = {
                        if (hasCrashLog) {
                            context.startActivity(
                                android.content.Intent.createChooser(
                                    com.example.data.CrashLog.shareIntent(context),
                                    "Share MuZik crash log"
                                )
                            )
                        }
                    })
            }
        }

        item {
            SettingsSection("About & Support") {
                SettingsRow(Icons.Rounded.Favorite, "MuZik · Great Sage Audio",
                    "Developed by Nishant Kumar · v" +
                        com.nishantkumar.muzik.BuildConfig.VERSION_NAME,
                    onClick = {})
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
}

@Composable
private fun ProfileStat(value: String, label: String) {
    val theme = LocalPlayerTheme.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = theme.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(label, color = theme.textSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    val theme = LocalPlayerTheme.current
    Column {
        Text(
            title.uppercase(), color = theme.textSecondary, fontSize = 12.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Column(
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(20.dp)).background(theme.cardBg)
        ) { content() }
    }
}

@Composable
private fun SettingsIcon(icon: ImageVector) {
    val theme = LocalPlayerTheme.current
    Box(
        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
            .background(theme.primary.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = theme.primary, modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun SettingsDivider() {
    val theme = LocalPlayerTheme.current
    Box(
        modifier = Modifier.fillMaxWidth().padding(start = 70.dp, end = 16.dp)
            .height(1.dp).background(theme.surface)
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit
) {
    val theme = LocalPlayerTheme.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIcon(icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = theme.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = theme.textSecondary, fontSize = 12.sp,
                lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = theme.textSecondary)
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector, title: String, subtitle: String,
    checked: Boolean, onCheckedChange: (Boolean) -> Unit
) {
    val theme = LocalPlayerTheme.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIcon(icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = theme.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = theme.textSecondary, fontSize = 12.sp,
                lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = theme.primary,
                checkedThumbColor = Color.Black
            )
        )
    }
}
