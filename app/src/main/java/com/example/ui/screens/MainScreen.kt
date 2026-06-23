package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import coil.imageLoader
import com.example.data.Song
import com.example.data.MusicPlayerManager
import com.example.ui.components.*
import com.example.ui.viewmodel.MusicPlayerViewModel
import com.example.ui.theme.PlayerTheme
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Brush
import androidx.core.view.WindowCompat
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun MainScreen(
    viewModel: MusicPlayerViewModel = viewModel()
) {
    val context = LocalContext.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    // Collect ViewModel states
    val screen by viewModel.screen.collectAsState()
    val activeIndex by viewModel.activeIndex.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val currentTime by viewModel.currentTime.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val songsList by viewModel.songs.collectAsState()
    val permissionGranted by viewModel.permissionGranted.collectAsState()
    val moodGreeting by viewModel.moodGreeting.collectAsState()
    val moodRecommendations by viewModel.moodRecommendations.collectAsState()
    val isMoodLoading by viewModel.isMoodLoading.collectAsState()
    val selectedMood by viewModel.selectedMoodFilter.collectAsState()
    val totalDuration by viewModel.totalDuration.collectAsState()
    val isPlayerActive by viewModel.isPlayerActive.collectAsState()
    val inAppPillVisible by viewModel.inAppPillVisible.collectAsState()
    val currentPillSong by viewModel.currentPillSong.collectAsState()
    val isSingleLoop by viewModel.isSingleLoop.collectAsState()
    val isShuffle by viewModel.isShuffle.collectAsState()
    val volume by viewModel.volume.collectAsState()
    val downloadStates by viewModel.downloadStates.collectAsState()

    var selectedTab by remember { mutableStateOf("explore") }
    var showGreatSage by remember { mutableStateOf(false) }
    var showFirebaseConfig by remember { mutableStateOf(false) }
    var isThreeDotExpanded by remember { mutableStateOf(false) }
    var showSleepTimerConfig by remember { mutableStateOf(false) }
    var showEqualizerConfig by remember { mutableStateOf(false) }
    var showThemeSelectionConfig by remember { mutableStateOf(false) }
    val currentPlayerTheme by viewModel.currentPlayerTheme.collectAsState()

    // Voice Search states
    var showVoiceAssistantSheet by remember { mutableStateOf(false) }
    var voiceStatus by remember { mutableStateOf("Idle") }
    var voiceResultMsg by remember { mutableStateOf("") }
    var voiceProcessedText by remember { mutableStateOf("") }
    var voiceSuccess by remember { mutableStateOf(false) }

    // Focus requester for global keyboard shortcuts
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(screen, selectedTab) {
        if (screen == "nowplaying" || screen == "miniplayer") {
            try {
                focusManager.clearFocus()
                keyboardController?.hide()
            } catch (e: Exception) {
                // safe fallback
            }
        }
        try {
            focusRequester.requestFocus()
        } catch (e: Exception) {
            // safe fallback
        }
    }

    // Interactive Sleep Timer states
    var sleepTimerRemainingSecs by remember { mutableStateOf(-1) }
    var sleepTimerInitialMins by remember { mutableStateOf(0) }

    // Interactive Equalizer states bound to ViewModel
    val bassBoostValue by viewModel.bassBoostPower.collectAsState()
    val trebleValue by viewModel.trebleClarityPower.collectAsState()
    val vocalClarityValue by viewModel.vocalPresencePower.collectAsState()
    val surroundSoundValue by viewModel.spatialReverbPower.collectAsState()
    val isEffectsEnabled by viewModel.isEffectsEnabled.collectAsState()

    // Live countdown timer check with robust non-resetting coroutine loop
    val hasActiveTimer = sleepTimerRemainingSecs > 0
    LaunchedEffect(isPlaying, hasActiveTimer) {
        if (isPlaying && hasActiveTimer) {
            while (sleepTimerRemainingSecs > 0) {
                delay(1000)
                sleepTimerRemainingSecs -= 1
            }
            if (sleepTimerRemainingSecs == 0) {
                viewModel.setPlaying(false)
                sleepTimerRemainingSecs = -1
            }
        }
    }

    val activeSong = if (songsList.isNotEmpty() && activeIndex in songsList.indices) songsList[activeIndex] else null

    // Support Android system "swipe back" / back button seamlessly to go back to explore!
    if (screen == "nowplaying") {
        BackHandler {
            viewModel.setScreen("miniplayer")
        }
    } else if (screen == "miniplayer") {
        BackHandler {
            viewModel.setScreen("explore")
        }
    }

    // Permission request launcher
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions[Manifest.permission.READ_MEDIA_AUDIO] == true
        } else {
            permissions[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        }
        viewModel.setPermissionGranted(audioGranted)
        if (audioGranted) {
            viewModel.loadSongsFromDevice(context)
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
            val spokenText = matches?.getOrNull(0) ?: ""
            if (spokenText.isNotEmpty()) {
                voiceProcessedText = spokenText
                voiceStatus = "Analyzing speech..."
                val outcome = com.example.data.VoiceCommandManager.processCommand(spokenText, viewModel, context)
                when (outcome) {
                    is com.example.data.VoiceCommandResult.Success -> {
                        voiceResultMsg = outcome.message
                        voiceSuccess = true
                        voiceStatus = "Success"
                    }
                    is com.example.data.VoiceCommandResult.SearchOnly -> {
                        voiceResultMsg = outcome.message
                        voiceSuccess = true
                        voiceStatus = "Searching"
                    }
                    is com.example.data.VoiceCommandResult.Error -> {
                        voiceResultMsg = outcome.message
                        voiceSuccess = false
                        voiceStatus = "Match Error"
                    }
                }
            } else {
                voiceStatus = "No input"
                voiceResultMsg = "Could not record any audio stream speech match."
            }
        } else {
            voiceStatus = "Cancelled"
            voiceResultMsg = "Voice recognition was closed or cancelled."
        }
    }

    var dynamicPaletteColor by remember { mutableStateOf(Color(0xFF5A95FF)) }

    LaunchedEffect(activeSong) {
        if (activeSong != null) {
            val imgUrl = activeSong.imageUrl
            if (!imgUrl.isNullOrEmpty()) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val request = coil.request.ImageRequest.Builder(context)
                        .data(imgUrl)
                        .allowHardware(false) // needed for Palette
                        .build()
                    val result = coil.Coil.imageLoader(context).execute(request)
                    if (result is coil.request.SuccessResult) {
                        val bitmap = (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                        if (bitmap != null) {
                            androidx.palette.graphics.Palette.from(bitmap).generate { palette ->
                                val rgb = palette?.dominantSwatch?.rgb ?: palette?.vibrantSwatch?.rgb ?: palette?.mutedSwatch?.rgb
                                if (rgb != null) {
                                    dynamicPaletteColor = Color(rgb)
                                }
                            }
                        }
                    }
                }
            } else {
                try {
                    dynamicPaletteColor = Color(android.graphics.Color.parseColor(activeSong.colorHex))
                } catch (e: Exception) {}
            }
        }
    }

    val playerTheme = when (currentPlayerTheme) {
        com.example.ui.theme.PlayerTheme.LIGHT -> com.example.ui.theme.LightThemeColors
        com.example.ui.theme.PlayerTheme.DARK -> com.example.ui.theme.DarkThemeColors
        com.example.ui.theme.PlayerTheme.MIDNIGHT -> com.example.ui.theme.MidnightThemeColors
        com.example.ui.theme.PlayerTheme.DYNAMIC -> com.example.ui.theme.getDynamicTheme(dynamicPaletteColor, isDark = true)
    }

    androidx.compose.runtime.CompositionLocalProvider(com.example.ui.theme.LocalPlayerTheme provides playerTheme) {
        val theme = com.example.ui.theme.LocalPlayerTheme.current
        val isPanelOpen = showFirebaseConfig || showSleepTimerConfig || showEqualizerConfig || showThemeSelectionConfig || showVoiceAssistantSheet

        val backgroundBrush = when (currentPlayerTheme) {
            com.example.ui.theme.PlayerTheme.LIGHT -> {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFE2E9F3),
                        Color(0xFFF8F9FA),
                        Color(0xFFFBFBFB)
                    )
                )
            }
            com.example.ui.theme.PlayerTheme.DARK -> {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A1F36),
                        Color(0xFF141416),
                        Color(0xFF0C0C0E)
                    )
                )
            }
            com.example.ui.theme.PlayerTheme.MIDNIGHT -> {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0F001A),
                        Color(0xFF000814),
                        Color(0xFF000000)
                    )
                )
            }
            com.example.ui.theme.PlayerTheme.DYNAMIC -> {
                Brush.verticalGradient(
                    colors = listOf(
                        dynamicPaletteColor.copy(alpha = 0.25f),
                        dynamicPaletteColor.copy(alpha = 0.10f),
                        Color(0xFF121212)
                    )
                )
            }
        }

        // Apply edge-to-edge transparent system bars with matching light/dark icon tint
        val view = LocalView.current
        val context = LocalContext.current
        SideEffect {
            val activity = context.findActivity()
            activity?.window?.let { window ->
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (!view.isInEditMode) {
                    val insetsController = WindowCompat.getInsetsController(window, view)
                    insetsController.isAppearanceLightStatusBars = !theme.isDark
                    insetsController.isAppearanceLightNavigationBars = !theme.isDark
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
                .focusRequester(focusRequester)
                .focusable()
                .onKeyEvent { keyEvent ->
                    var handled = false
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        when (keyEvent.key) {
                            Key.Spacebar -> {
                                viewModel.togglePlay()
                                handled = true
                            }
                            Key.DirectionRight -> {
                                viewModel.playNextSong()
                                handled = true
                            }
                            Key.DirectionLeft -> {
                                viewModel.playPrevSong()
                                handled = true
                            }
                        }
                    }
                    handled
                },
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .background(backgroundBrush)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(if (isPanelOpen) 16.dp else 0.dp)
                ) {
                // Main tab structure (Explore screen, Home screen, Bookmark screen)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 80.dp) // space for bottom nav
            ) {
                val searchVal by viewModel.searchQuery.collectAsState()

                // Foreground content layout containing header and lists
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) {
                            focusManager.clearFocus()
                        }
                ) {
                    // Header Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val headerTitle = when (selectedTab) {
                            "home" -> "Daily Mix"
                            "explore" -> "Explore"
                            "bookmark" -> "Favorites"
                            else -> "Explore"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RoseTrailLogoVisualizer(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clickable { showGreatSage = true },
                                logoResId = com.example.R.drawable.rimuru_logo,
                                logoSizePercent = 0.44f,
                                isPlaying = isPlaying
                            )
                            Text(
                                text = headerTitle,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = theme.textPrimary,
                                fontFamily = FontFamily.SansSerif
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Compact Theme Toggle Button
                            val isAppDark = currentPlayerTheme == PlayerTheme.DARK || currentPlayerTheme == PlayerTheme.MIDNIGHT
                            ThemeToggleButton2(
                                isDark = isAppDark,
                                onClick = {
                                    val nextTheme = if (isAppDark) PlayerTheme.LIGHT else PlayerTheme.DARK
                                    viewModel.setPlayerTheme(nextTheme)
                                },
                                size = 36.dp
                            )

                            // Vertical three-dot menu icon "···"
                            Box(
                                modifier = Modifier.wrapContentSize(Alignment.TopEnd)
                            ) {
                                Text(
                                    text = "···",
                                    fontSize = 24.sp,
                                    color = theme.textSecondary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { isThreeDotExpanded = !isThreeDotExpanded }
                                        .padding(8.dp)
                                )
                                DropdownMenu(
                                    expanded = isThreeDotExpanded,
                                    onDismissRequest = { isThreeDotExpanded = false },
                                    modifier = Modifier.background(theme.panelBg)
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("☁️ ", fontSize = 16.sp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Cloud Sync & Login", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = theme.textPrimary)
                                            }
                                        },
                                        onClick = {
                                            isThreeDotExpanded = false
                                            showFirebaseConfig = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("⏱️ ", fontSize = 16.sp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Sleep Timer", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = theme.textPrimary)
                                            }
                                        },
                                        onClick = {
                                            isThreeDotExpanded = false
                                            showSleepTimerConfig = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("🎚️ ", fontSize = 16.sp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Equalizer & Bass", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = theme.textPrimary)
                                            }
                                        },
                                        onClick = {
                                            isThreeDotExpanded = false
                                            showEqualizerConfig = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("🎨 ", fontSize = 16.sp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Player Theme", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = theme.textPrimary)
                                            }
                                        },
                                        onClick = {
                                            isThreeDotExpanded = false
                                            showThemeSelectionConfig = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("🔀 ", fontSize = 16.sp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Intelligent Shuffle", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = theme.textPrimary)
                                            }
                                        },
                                        onClick = {
                                            isThreeDotExpanded = false
                                            viewModel.triggerIntelligentShuffle()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Header Space depending on Tab Mode
                    if (selectedTab == "explore") {
                        // Display Google Play Permissions Option as a small, elegant card, instead of a blocking list!
                        if (permissionGranted != true) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 6.dp)
                                    .shadow(1.dp, RoundedCornerShape(12.dp))
                                    .background(if (theme.isDark) theme.primary.copy(alpha = 0.15f) else Color(0xFFE8F0FE), RoundedCornerShape(12.dp))
                                    .clickable {
                                        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
                                        } else {
                                            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                                        }
                                        launcher.launch(permissions)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("📻", fontSize = 18.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Scan Device Music Library", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = theme.primary)
                                    Text("Tap to grant storage permission", fontSize = 10.sp, color = theme.textSecondary)
                                }
                                Text("Grant ›", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.primary)
                            }
                        }

                        var isSearchFocused by remember { mutableStateOf(false) }
                        val searchFocusRequester = remember { FocusRequester() }

                        // SEARCH BOX WIDGET: professional, elegant pill shape, consistent icons, interactive focus state
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 8.dp)
                                .fillMaxWidth()
                                .height(50.dp)
                                .shadow(2.dp, RoundedCornerShape(50.dp))
                                .background(
                                    color = if (isSearchFocused || searchVal.isNotEmpty()) Color(0xFFFFFFFF) else Color(0xFFF2F2F2),
                                    shape = RoundedCornerShape(50.dp)
                                )
                                .then(
                                    if (isSearchFocused || searchVal.isNotEmpty()) {
                                        Modifier.border(1.dp, Color(0xFFCCCCCC), RoundedCornerShape(50.dp))
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null
                                ) { 
                                    searchFocusRequester.requestFocus() 
                                }
                                .padding(start = 16.dp, end = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = "Search Icon",
                                    tint = Color(0xFF888888),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                androidx.compose.foundation.text.BasicTextField(
                                    value = searchVal,
                                    onValueChange = { viewModel.setSearchQuery(it) },
                                    singleLine = true,
                                    textStyle = androidx.compose.ui.text.TextStyle(
                                        color = Color.Black,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    decorationBox = { innerTextField ->
                                        if (searchVal.isEmpty()) {
                                            Text(
                                                text = "Search song by title or artist...",
                                                color = Color(0xFFAAAAAA),
                                                fontSize = 14.sp
                                            )
                                        }
                                        innerTextField()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(searchFocusRequester)
                                        .onFocusChanged { isSearchFocused = it.isFocused }
                                        .padding(vertical = 12.dp)
                                )
                                if (searchVal.isEmpty()) {
                                    androidx.compose.material3.Icon(
                                        imageVector = Icons.Filled.Mic,
                                        contentDescription = "Voice Search Icon",
                                        tint = Color(0xFF888888),
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clickable {
                                                focusManager.clearFocus()
                                                // Start voice recognition dialog
                                                showVoiceAssistantSheet = true
                                                voiceStatus = "Listening"
                                                voiceResultMsg = "Listening for voice command... Tap the mic button to start speak command."
                                                voiceProcessedText = ""
                                                voiceSuccess = false
                                                
                                                // Trigger Android system voice recognition intent natively
                                                val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                                    putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                                    putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault())
                                                    putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Speak now to search or control music...")
                                                }
                                                try {
                                                    voiceLauncher.launch(intent)
                                                } catch (e: Exception) {
                                                    voiceStatus = "Error"
                                                    voiceResultMsg = "Speech recognition services not active on this device."
                                                }
                                            }
                                    )
                                } else {
                                    androidx.compose.material3.Icon(
                                        imageVector = Icons.Filled.Clear,
                                        contentDescription = "Clear Search",
                                        tint = Color(0xFF888888),
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clickable { 
                                                viewModel.setSearchQuery("")
                                                focusManager.clearFocus()
                                            }
                                    )
                                }
                            }
                        }

                        if (sleepTimerRemainingSecs > 0) {
                            val mins = sleepTimerRemainingSecs / 60
                            val secs = sleepTimerRemainingSecs % 60
                            val formattedTime = String.format("%02d:%02d", mins, secs)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 6.dp)
                                    .shadow(1.dp, RoundedCornerShape(12.dp))
                                    .background(if (theme.isDark) Color(0xFF2E7D32).copy(alpha = 0.15f) else Color(0xFFE8F5E9), RoundedCornerShape(12.dp))
                                    .clickable { showSleepTimerConfig = true }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("⏱️", fontSize = 18.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Active Sleep Timer", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (theme.isDark) Color(0xFF81C784) else Color(0xFF2E7D32))
                                    Text("Music will auto-pause in $formattedTime", fontSize = 11.sp, color = if (theme.isDark) Color(0xFFA5D6A7) else Color(0xFF388E3C))
                                }
                                Text("Modify ›", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (theme.isDark) Color(0xFF81C784) else Color(0xFF2E7D32))
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        val filteredSongs = remember(songsList, searchVal, selectedMood) {
                            val temp = if (searchVal.isBlank()) {
                                songsList
                            } else {
                                songsList.filter {
                                    it.title.contains(searchVal, ignoreCase = true) ||
                                    it.artist.contains(searchVal, ignoreCase = true)
                                }
                            }
                            if (selectedMood != null) {
                                val moodIds = selectedMood!!.matchingSongIds
                                temp.filter { moodIds.contains(it.id) }
                            } else {
                                temp
                            }
                        }

                        val onlineMatches by viewModel.onlineSearchResults.collectAsState()
                        val isOnlineSearching by viewModel.isOnlineSearching.collectAsState()

                        // 🌟 GREAT SAGE SMART MOOD FILTER DESIGN WIDGET
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp)
                                .background(theme.panelBg.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                .border(1.dp, theme.primary.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("🔮", fontSize = 16.sp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "GREAT SAGE MOOD FILTER",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = theme.primary,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                
                                // Refresh Button
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(theme.primary.copy(alpha = 0.1f))
                                        .clickable { viewModel.fetchGeminiMoodSuggestions() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isMoodLoading) {
                                        CircularProgressIndicator(
                                            color = theme.primary,
                                            strokeWidth = 1.5.dp,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Refresh Mood Recommendations",
                                            tint = theme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Mood Capsules Scroll Row
                            androidx.compose.foundation.lazy.LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                item {
                                    // "All Music" unfiltered option
                                    val isSelected = selectedMood == null
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(
                                                if (isSelected) theme.primary else theme.surface
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) Color.Transparent else theme.textSecondary.copy(alpha = 0.2f),
                                                RoundedCornerShape(20.dp)
                                            )
                                            .clickable { viewModel.selectMoodFilter(null) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "All Music 🎶",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else theme.textPrimary
                                        )
                                    }
                                }
                                
                                items(moodRecommendations) { rec ->
                                    val isSelected = selectedMood?.name == rec.name
                                    val color = try { Color(android.graphics.Color.parseColor(rec.colorHex)) } catch (e: Exception) { theme.primary }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(
                                                if (isSelected) color else theme.surface
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) Color.Transparent else theme.textSecondary.copy(alpha = 0.2f),
                                                RoundedCornerShape(20.dp)
                                            )
                                            .clickable { viewModel.selectMoodFilter(rec) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(text = rec.emoji, fontSize = 11.sp)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = rec.name,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) Color.White else theme.textPrimary
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Mood Description & Wisdom Area
                            if (selectedMood != null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(theme.surface, RoundedCornerShape(12.dp))
                                        .padding(10.dp)
                                ) {
                                    val moodText = try {
                                        selectedMood!!.description
                                    } catch(e: Exception) { "" }
                                    
                                    val color = try { Color(android.graphics.Color.parseColor(selectedMood!!.colorHex)) } catch (e: Exception) { theme.primary }
                                    
                                    Text(
                                        text = "> ${selectedMood!!.name}: $moodText",
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Medium,
                                        color = theme.textPrimary
                                    )
                                    
                                    Spacer(modifier = Modifier.height(8.dp))
                                    
                                    // Play Playlist Button
                                    Button(
                                        onClick = {
                                            if (filteredSongs.isNotEmpty()) {
                                                val playSong = filteredSongs.first()
                                                val originalIndex = songsList.indexOfFirst { it.id == playSong.id }
                                                if (originalIndex != -1) {
                                                    viewModel.setActiveIndex(originalIndex)
                                                    if (!(isPlayerActive && activeSong != null)) {
                                                        viewModel.setScreen("nowplaying")
                                                    }
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = color),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(26.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Play Playlist",
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text("Play Playlist", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                }
                            } else {
                                // Default Wisdom (Greeting message from Gemini)
                                if (!moodGreeting.isNullOrEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(theme.surface, RoundedCornerShape(12.dp))
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = "> Analysis complete. ${moodGreeting!!}",
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = theme.textSecondary,
                                            lineHeight = 13.sp
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        if (searchVal.isEmpty()) {
                            val listState = rememberLazyListState()
                            LaunchedEffect(listState.isScrollInProgress) {
                                if (listState.isScrollInProgress) {
                                    focusManager.clearFocus()
                                }
                            }
                            
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(top = 16.dp, bottom = 140.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                itemsIndexed(filteredSongs, key = { _, song -> song.id }) { index, song ->
                                    val activeSong = MusicPlayerManager.getActiveSong()
                                    val isActive = (song.id == activeSong?.id && isPlayerActive)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .graphicsLayer {
                                                val viewportHeight = listState.layoutInfo.viewportSize.height.toFloat()
                                                if (viewportHeight > 0f) {
                                                    val itemInfo = listState.layoutInfo.visibleItemsInfo.find { it.index == index }
                                                    if (itemInfo != null) {
                                                        val itemCenterY = itemInfo.offset + itemInfo.size / 2f
                                                        val viewportCenterY = viewportHeight / 2f
                                                        val normalizedY = ((itemCenterY - viewportCenterY) / (viewportHeight / 2f)).coerceIn(-1.5f, 1.5f)
                                                        
                                                        val normAbs = Math.abs(normalizedY)
                                                        val factor = normAbs * normAbs
                                                        
                                                        // Vertical curve formula: top & bottom items are pushed to the right,
                                                        // center item is pulled to the left
                                                        translationX = 0.dp.toPx() + 100.dp.toPx() * factor
                                                        scaleX = (1.0f - (normAbs * 0.22f)).coerceIn(0.7f, 1.0f)
                                                        scaleY = scaleX
                                                        alpha = (1.0f - (normAbs * 0.6f)).coerceIn(0.25f, 1.0f)
                                                    } else {
                                                        translationX = 100.dp.toPx()
                                                        scaleX = 0.7f
                                                        scaleY = 0.7f
                                                        alpha = 0.25f
                                                    }
                                                } else {
                                                    // Ideal initial fallback estimate before first measure
                                                    val activeSong = MusicPlayerManager.getActiveSong()
                                                    val activeSongIndex = filteredSongs.indexOfFirst { it.id == activeSong?.id }
                                                    val offsetFromActive = if (activeSongIndex != -1) {
                                                        Math.abs(index - activeSongIndex).toFloat()
                                                    } else {
                                                        index.toFloat()
                                                    }
                                                    val factor = (offsetFromActive * 0.25f).coerceIn(0f, 1f)
                                                    translationX = 0.dp.toPx() + 100.dp.toPx() * factor * factor
                                                    scaleX = 1f - (factor * 0.22f)
                                                    scaleY = scaleX
                                                    alpha = 1f - (factor * 0.6f)
                                                }
                                            }
                                            .clickable {
                                                focusManager.clearFocus()
                                                viewModel.playSong(song)
                                                if (!(isPlayerActive && activeSong != null)) {
                                                    viewModel.setScreen("nowplaying")
                                                }
                                            }
                                            .padding(horizontal = 24.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Real album art thumbnail on the left - rounded square shape (NOT circular)
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .graphicsLayer {
                                                    clip = true
                                                    shape = RoundedCornerShape(12.dp)
                                                }
                                                .background(
                                                    brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                                        colors = listOf(
                                                            song.color,
                                                            song.color.copy(alpha = 0.7f)
                                                        )
                                                    )
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = song.initials,
                                                color = Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.SansSerif
                                            )
                                            if (!song.imageUrl.isNullOrEmpty()) {
                                                coil.compose.AsyncImage(
                                                    model = song.imageUrl,
                                                    contentDescription = "Cover Album Art",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(16.dp))

                                        // Song details
                                        Column(
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = song.formattedTitle,
                                                color = theme.textPrimary,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.SansSerif,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = song.artist,
                                                color = theme.textSecondary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Normal,
                                                fontFamily = FontFamily.SansSerif,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        // Play Button container - always 80dp wide, and at least 48dp high for accessibility target
                                        Box(
                                            modifier = Modifier
                                                .width(80.dp)
                                                .heightIn(min = 48.dp),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            if (isActive) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(36.dp)
                                                        .graphicsLayer {
                                                            shadowElevation = 2.dp.toPx()
                                                            shape = RoundedCornerShape(18.dp)
                                                            clip = true
                                                        }
                                                        .background(theme.primary)
                                                        .clickable {
                                                            focusManager.clearFocus()
                                                            viewModel.setPlaying(true)
                                                            if (!(isPlayerActive && activeSong != null)) {
                                                                viewModel.setScreen("nowplaying")
                                                            }
                                                        },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "Play",
                                                    color = if (theme.isDark) Color.Black else Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = FontFamily.SansSerif
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                        // Search results mode takes entire vertical weight
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1.5f),
                            contentPadding = PaddingValues(bottom = 140.dp)
                        ) {
                            // Filtered device songs
                            if (filteredSongs.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Device Storage Matches (${filteredSongs.size})",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = theme.textPrimary,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                                    )
                                }
                                items(filteredSongs) { selectedSong ->
                                    val isActive = (selectedSong.id == activeSong?.id && isPlayerActive)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                                viewModel.playSong(selectedSong)
                                                if (!(isPlayerActive && activeSong != null)) {
                                                    viewModel.setScreen("nowplaying")
                                                }
                                            }
                                            .padding(horizontal = 20.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(selectedSong.color),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(selectedSong.initials, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            if (!selectedSong.imageUrl.isNullOrEmpty()) {
                                                coil.compose.AsyncImage(
                                                    model = selectedSong.imageUrl,
                                                    contentDescription = "Cover Album Art",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(selectedSong.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(selectedSong.artist, fontSize = 11.sp, color = theme.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .background(if (isActive) theme.primary else theme.primary.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(if (isActive) "Playing" else "Device", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isActive) Color.White else theme.primary)
                                        }
                                    }
                                }
                            }

                            // Online / fallback cloud suggestions
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Online Stream Library Matches",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = theme.textPrimary,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                                )
                            }

                            if (isOnlineSearching) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            color = theme.primary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                            } else if (onlineMatches.isNotEmpty()) {
                                items(onlineMatches) { song ->
                                    val isActive = (song.id == activeSong?.id && isPlayerActive)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { 
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                                viewModel.playSong(song)
                                                if (!(isPlayerActive && activeSong != null)) {
                                                    viewModel.setScreen("nowplaying")
                                                }
                                            }
                                            .padding(horizontal = 20.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(song.color),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(song.initials, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            if (!song.imageUrl.isNullOrEmpty()) {
                                                coil.compose.AsyncImage(
                                                    model = song.imageUrl,
                                                    contentDescription = "Online Album Art",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(song.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(song.artist, fontSize = 11.sp, color = theme.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .background(if (isActive) theme.primary else theme.primary.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(if (isActive) "Playing" else "Stream Online", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isActive) Color.White else theme.primary)
                                        }
                                    }
                                }
                            } else {
                                if (searchVal.isNotBlank()) {
                                    item {
                                        val dynamicSong = remember(searchVal) {
                                            val beautifulColors = listOf("#6C5B7B", "#5B7B6C", "#7B6C5B", "#8B4040", "#4A6E8A", "#2A2A2A")
                                            val colorHex = beautifulColors[(searchVal.hashCode() and 0x7FFFFFFF) % beautifulColors.size]
                                            val listImages = listOf(
                                                "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=300&q=80",
                                                "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=300&q=80",
                                                "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=300&q=80",
                                                "https://images.unsplash.com/photo-1498038432885-c6f3f1b912ee?w=300&q=80",
                                                "https://images.unsplash.com/photo-1507838153414-b4b713384a76?w=300&q=80",
                                                "https://images.unsplash.com/photo-1511379938547-c1f69419868d?w=300&q=80",
                                                "https://images.unsplash.com/photo-1459749411175-04bf5292ceea?w=300&q=80",
                                                "https://images.unsplash.com/photo-1516450360452-9312f5e86fc7?w=300&q=80",
                                                "https://images.unsplash.com/photo-1446776811953-b23d57bd21aa?w=300&q=80",
                                                "https://images.unsplash.com/photo-1508700115892-45ecd05ae2ad?w=300&q=80",
                                                "https://images.unsplash.com/photo-1451187580459-43490279c0fa?w=300&q=80",
                                                "https://images.unsplash.com/photo-1515621061946-eff1c2a352bd?w=300&q=80"
                                            )
                                            val imgUrl = listImages[(searchVal.hashCode() and 0x7FFFFFFF) % listImages.size]
                                            Song(
                                                id = 9999,
                                                title = searchVal,
                                                artist = "Online Audio Network",
                                                colorHex = colorHex,
                                                contentUri = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-4.mp3",
                                                duration = 302,
                                                imageUrl = imgUrl
                                            )
                                        }
                                        
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { 
                                                    focusManager.clearFocus()
                                                    keyboardController?.hide()
                                                    viewModel.playSong(dynamicSong)
                                                    if (!(isPlayerActive && activeSong != null)) {
                                                        viewModel.setScreen("nowplaying")
                                                    }
                                                }
                                                .padding(horizontal = 20.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(dynamicSong.color),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(dynamicSong.initials, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                if (!dynamicSong.imageUrl.isNullOrEmpty()) {
                                                    coil.compose.AsyncImage(
                                                        model = dynamicSong.imageUrl,
                                                        contentDescription = "Dynamic Cover Art",
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Play \"$searchVal\"", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary)
                                                Text("Instant Cloud Server streaming", fontSize = 11.sp, color = theme.textSecondary)
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .background(Color(0xFF4CAF50).copy(alpha = 0.15f), RoundedCornerShape(10.dp))
                                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                            ) {
                                                Text("Live Cloud", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (theme.isDark) Color(0xFF81C784) else Color(0xFF2E7D32))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (selectedTab == "bookmark") {
                    // Favorites view only
                    if (favorites.isEmpty() || songsList.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "No bookmarked tracks yet.\nHeart a track in Now Playing!",
                                fontSize = 14.sp,
                                color = theme.textSecondary,
                                fontWeight = FontWeight.Medium,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                fontFamily = FontFamily.SansSerif
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            songsList.forEach { song ->
                                if (favorites.contains(song.id)) {
                                    val isActive = (song.id == activeSong?.id && isPlayerActive)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(72.dp)
                                            .clickable { 
                                                focusManager.clearFocus()
                                                viewModel.playSong(song)
                                                if (!(isPlayerActive && activeSong != null)) {
                                                    viewModel.setScreen("nowplaying")
                                                }
                                            }
                                            .padding(horizontal = 20.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(song.color),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                song.initials,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (!song.imageUrl.isNullOrEmpty()) {
                                                coil.compose.AsyncImage(
                                                    model = song.imageUrl,
                                                    contentDescription = "Bookmark Album Art",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(16.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = song.formattedTitle,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = theme.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = song.artist,
                                                fontSize = 13.sp,
                                                color = theme.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        // Play Button container - always 80dp wide, and at least 48dp high for accessibility target
                                        Box(
                                            modifier = Modifier
                                                .width(80.dp)
                                                .heightIn(min = 48.dp),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            if (isActive) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(36.dp)
                                                        .graphicsLayer {
                                                            shadowElevation = 2.dp.toPx()
                                                            shape = RoundedCornerShape(18.dp)
                                                            clip = true
                                                        }
                                                        .background(Color.White)
                                                        .clickable {
                                                            viewModel.setPlaying(true)
                                                            if (!(isPlayerActive && activeSong != null)) {
                                                                viewModel.setScreen("nowplaying")
                                                            }
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "Play",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = theme.textPrimary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (selectedTab == "home") {
                    val recentlyPlayed by viewModel.recentlyPlayed.collectAsState()
                    // Home daily mix view
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .shadow(8.dp, RoundedCornerShape(20.dp))
                                .background(Color.White, RoundedCornerShape(20.dp))
                                .padding(20.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Column {
                                Text("Acoustic Daily Logs", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Your actual listening activities. Play tracks from local files or online cloud.", fontSize = 13.sp, color = theme.textSecondary)
                            }
                        }

                        if (recentlyPlayed.isNotEmpty()) {
                            Text("Song Historical Logs", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary)

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                recentlyPlayed.take(4).forEachIndexed { idx, song ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { 
                                                focusManager.clearFocus()
                                                viewModel.playOnlineSong(song)
                                                if (!(isPlayerActive && activeSong != null)) {
                                                    viewModel.setScreen("nowplaying")
                                                }
                                            }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(song.color),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(song.initials, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            if (!song.imageUrl.isNullOrEmpty()) {
                                                coil.compose.AsyncImage(
                                                    model = song.imageUrl,
                                                    contentDescription = "Historical Album Art",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(song.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary)
                                            Text(song.artist, fontSize = 12.sp, color = theme.textSecondary)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .background(theme.surface, RoundedCornerShape(8.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            val minutes = song.duration / 60
                                            val seconds = song.duration % 60
                                            Text(
                                                text = "$minutes:${seconds.toString().padStart(2, '0')}", 
                                                fontSize = 11.sp, 
                                                fontFamily = FontFamily.Monospace,
                                                color = theme.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                "No tracks played yet. Search and stream songs on the Explore tab!",
                                fontSize = 14.sp,
                                color = theme.textSecondary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 20.dp)
                            )
                        }
                    }
                }
            }
        }

            // MINI PLAYER - Fades in above bottom nav if minimized or browsing (explore) and activeSong exists
            AnimatedVisibility(
                visible = (screen == "miniplayer" || screen == "explore") && activeSong != null && isPlayerActive,
                enter = fadeIn(animationSpec = tween(300)),
                exit = fadeOut(animationSpec = tween(300)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 80.dp) // docks exactly above navigation bar
            ) {
                activeSong?.let { song ->
                    MiniPlayer(
                        activeSong = song,
                        isPlaying = isPlaying,
                        onMiniPlayerClick = {
                            focusManager.clearFocus()
                            viewModel.setScreen("nowplaying")
                        },
                        onPlayPauseClick = { viewModel.togglePlay() },
                        onNextClick = { viewModel.playNextSong() },
                        onCloseClick = { viewModel.closePlayer() }
                    )
                }
            }

            // FIXED BOTTOM NAVIGATION BAR
            BottomNav(
                selectedTab = selectedTab,
                onTabSelect = { 
                    selectedTab = it 
                    focusManager.clearFocus()
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            // NOW PLAYING OVERLAY (Slides up from the bottom)
            AnimatedVisibility(
                visible = screen == "nowplaying" && activeSong != null,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(400)
                ),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(350)
                )
            ) {
                activeSong?.let { song ->
                    val isFav = favorites.contains(song.id)
                    NowPlaying(
                        activeSong = song,
                        isPlaying = isPlaying,
                        currentTime = currentTime,
                        totalDuration = totalDuration,
                        isFavorite = isFav,
                        isSingleLoop = isSingleLoop,
                        isShuffle = isShuffle,
                        volume = volume,
                        onVolumeChange = { value -> viewModel.setVolume(value) },
                        onBackClick = { viewModel.setScreen("explore") },
                        onMenuClick = { showFirebaseConfig = true },
                        onPlayPauseClick = { viewModel.togglePlay() },
                        onPrevClick = { viewModel.playPrevSong() },
                        onNextClick = { viewModel.playNextSong() },
                        onFavoriteToggle = { viewModel.toggleFavorite(song.id) },
                        onSingleLoopToggle = { viewModel.toggleSingleLoop() },
                        onShuffleToggle = { viewModel.toggleShuffle() },
                        onMinimize = { viewModel.setScreen("miniplayer") },
                        onSeek = { targetSecs -> viewModel.setCurrentTime(targetSecs) },
                        downloadStates = downloadStates,
                        onDownloadClick = { viewModel.downloadSong(context, song) }
                    )
                }
            }
            }

            // GREAT SAGE AUDIO COGNITION DIALOG
                            GreatSageAnalyzerDialog(
                                isOpen = showGreatSage,
                                onDismissRequest = { showGreatSage = false },
                                isPlaying = isPlaying,
                                songsList = songsList,
                                bassBoost = bassBoostValue,
                                treble = trebleValue,
                                vocalClarity = vocalClarityValue,
                                surroundSound = surroundSoundValue,
                                onSetBass = { viewModel.setBassBoostPower(it) },
                                onSetTreble = { viewModel.setTrebleClarityPower(it) },
                                onSetVocal = { viewModel.setVocalPresencePower(it) },
                                onSetSurround = { viewModel.setSpatialReverbPower(it) },
                                isEffectsEnabled = isEffectsEnabled,
                                onToggleEffects = { viewModel.setEffectsEnabled(it) },
                                onPlaySong = { viewModel.setActiveIndex(it) }
                            )

            // FIREBASE CONFIG PANEL (Slides up from base)
            AnimatedVisibility(
                visible = showFirebaseConfig,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(300)
                ),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(300)
                ),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                FirebaseSyncPanel(
                    viewModel = viewModel,
                    onClose = { showFirebaseConfig = false }
                )
            }

            // SLEEP TIMER PANEL (Slides up from base)
            AnimatedVisibility(
                visible = showSleepTimerConfig,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(300)
                ),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(300)
                ),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                SleepTimerPanel(
                    remainingSeconds = sleepTimerRemainingSecs,
                    onStartTimer = { mins -> 
                        sleepTimerRemainingSecs = mins * 60
                        sleepTimerInitialMins = mins
                    },
                    onCancelTimer = { 
                        sleepTimerRemainingSecs = -1 
                    },
                    onClose = { showSleepTimerConfig = false }
                )
            }

            // EQUALIZER PANEL (Slides up from base)
            AnimatedVisibility(
                visible = showEqualizerConfig,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(300)
                ),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(300)
                ),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                EqualizerPanel(
                    bassBoost = bassBoostValue,
                    onBassBoostChange = { viewModel.setBassBoostPower(it) },
                    treble = trebleValue,
                    onTrebleChange = { viewModel.setTrebleClarityPower(it) },
                    vocalClarity = vocalClarityValue,
                    onVocalClarityChange = { viewModel.setVocalPresencePower(it) },
                    surroundSound = surroundSoundValue,
                    onSurroundSoundChange = { viewModel.setSpatialReverbPower(it) },
                    isEffectsEnabled = isEffectsEnabled,
                    onToggleEffects = { viewModel.setEffectsEnabled(it) },
                    onClose = { showEqualizerConfig = false }
                )
            }

            // THEME SELECTION PANEL (Slides up from base)
            AnimatedVisibility(
                visible = showThemeSelectionConfig,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(300)
                ),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(300)
                ),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                com.example.ui.components.ThemeSelectionPanel(
                    currentTheme = currentPlayerTheme,
                    onThemeSelect = { theme ->
                        viewModel.setPlayerTheme(theme)
                    },
                    onClose = { showThemeSelectionConfig = false }
                )
            }

            // VOICE ASSISTANT CONTROL PANEL (Slides up from base)
            AnimatedVisibility(
                visible = showVoiceAssistantSheet,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(300)
                ),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(300)
                ),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                VoiceAssistantPanel(
                    status = voiceStatus,
                    processedText = voiceProcessedText,
                    resultMsg = voiceResultMsg,
                    isSuccess = voiceSuccess,
                    onTriggerListen = {
                        voiceStatus = "Listening"
                        voiceResultMsg = "Re-initializing hardware listen stream..."
                        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault())
                            putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Speak now to search or control music...")
                        }
                        try {
                            voiceLauncher.launch(intent)
                        } catch (e: Exception) {
                            voiceStatus = "Error"
                            voiceResultMsg = "Speech recognition services not active on this device."
                        }
                    },
                    onExecuteCommandText = { rawCommandText ->
                        voiceProcessedText = rawCommandText
                        voiceStatus = "Analyzing..."
                        val outcome = com.example.data.VoiceCommandManager.processCommand(rawCommandText, viewModel, context)
                        when (outcome) {
                            is com.example.data.VoiceCommandResult.Success -> {
                                voiceResultMsg = outcome.message
                                voiceSuccess = true
                                voiceStatus = "Success"
                            }
                            is com.example.data.VoiceCommandResult.SearchOnly -> {
                                voiceResultMsg = outcome.message
                                voiceSuccess = true
                                voiceStatus = "Searching"
                            }
                            is com.example.data.VoiceCommandResult.Error -> {
                                voiceResultMsg = outcome.message
                                voiceSuccess = false
                                voiceStatus = "Match Error"
                            }
                        }
                    },
                    onClose = { showVoiceAssistantSheet = false }
                )
            }

            // In-App Modern "Dynamic Island" Notch Notification overlay
            DynamicNotchPill(
                activeSong = currentPillSong,
                isPlaying = isPlaying,
                isVisible = inAppPillVisible,
                onTap = { viewModel.setScreen("nowplaying") },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
            )
        }
    }
}
}
