package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.bridge.BridgeManager
import com.example.data.MusicPlayerManager
import com.example.ui.bridge.BridgeScreen
import com.example.service.OnlineMusicService
import com.example.data.PlaylistStore
import com.example.data.Song
import com.example.data.UserHabitTracker
import com.example.data.UserPlaylist
import com.example.data.VoiceCommandManager
import com.example.data.VoiceCommandResult
import com.example.ui.components.DynamicNotchPill
import com.example.ui.components.EqualizerPanel
import com.example.ui.components.FirebaseSyncPanel
import com.example.ui.components.GreatSageAnalyzerDialog
import com.example.ui.components.SleepTimerPanel
import com.example.ui.components.ThemeSelectionPanel
import com.example.ui.components.VoiceAssistantPanel
import com.example.ui.player.Artwork
import com.example.ui.player.BottomSheetOverlay
import com.example.ui.player.LikedSongsArtwork
import com.example.ui.player.MenuItemRow
import com.example.ui.player.PlaylistArtwork
import com.example.ui.player.SongActions
import com.example.ui.player.PlayerAlbumScreen
import com.example.ui.player.PlayerArtistScreen
import com.example.ui.player.PlayerBottomNav
import com.example.ui.player.PlayerHomeScreen
import com.example.ui.player.PlayerLibraryScreen
import com.example.ui.player.PlayerMiniPlayer
import com.example.ui.player.OnboardingOverlay
import com.example.ui.player.PlayerNowPlaying
import com.example.ui.player.PlayerPlaylistScreen
import com.example.ui.player.PlayerProfileScreen
import com.example.ui.player.PlayerSearchScreen
import com.example.ui.player.PlayerTab
import com.example.ui.theme.DarkThemeColors
import com.example.ui.theme.LightThemeColors
import com.example.ui.theme.LocalPlayerTheme
import com.example.ui.theme.MidnightThemeColors
import com.example.ui.theme.PlayerTheme
import com.example.ui.viewmodel.MusicPlayerViewModel
import kotlinx.coroutines.delay

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private sealed interface Destination {
    data object Liked : Destination
    data object Profile : Destination
    data object Bridge : Destination
    data class Playlist(val id: String) : Destination
    data class Artist(val name: String) : Destination
    data class Collection(
        val name: String, val imageUrl: String?, val kind: String
    ) : Destination
    data class Album(val name: String) : Destination
}

/**
 * Modern shell for MuZik. All original features are preserved and
 * reorganized: Great Sage mood mixes on Home, voice search in Search/profile,
 * equalizer + sleep timer in Now Playing/profile, Firebase in profile,
 * themes in profile, dynamic notch pill on top, vinyl/arc visuals in
 * Now Playing.
 */
@Composable
fun MainScreen(
    viewModel: MusicPlayerViewModel = viewModel()
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // Player / library state
    val screen by viewModel.screen.collectAsState()
    val songsList by viewModel.songs.collectAsState()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsState()
    val activeIndex by viewModel.activeIndex.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val currentTime by viewModel.currentTime.collectAsState()
    val totalDuration by viewModel.totalDuration.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val permissionGranted by viewModel.permissionGranted.collectAsState()
    val isPlayerActive by viewModel.isPlayerActive.collectAsState()
    val isShuffle by viewModel.isShuffle.collectAsState()
    val volume by viewModel.volume.collectAsState()
    val queue by viewModel.queue.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val playbackSpeed by viewModel.playbackSpeed.collectAsState()
    val downloadStates by viewModel.downloadStates.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val onlineResults by viewModel.onlineSearchResults.collectAsState()
    val artistResults by viewModel.artistResults.collectAsState()
    val collectionResults by viewModel.collectionResults.collectAsState()
    val isOnlineSearching by viewModel.isOnlineSearching.collectAsState()
    val moodGreeting by viewModel.moodGreeting.collectAsState()
    val moodRecommendations by viewModel.moodRecommendations.collectAsState()
    val isMoodLoading by viewModel.isMoodLoading.collectAsState()
    val inAppPillVisible by viewModel.inAppPillVisible.collectAsState()
    val currentPillSong by viewModel.currentPillSong.collectAsState()
    val currentPlayerTheme by viewModel.currentPlayerTheme.collectAsState()
    val userEmail by viewModel.userEmail.collectAsState()
    val firebaseStatus by viewModel.firebaseStatus.collectAsState()
    val bassBoostValue by viewModel.bassBoostPower.collectAsState()
    val trebleValue by viewModel.trebleClarityPower.collectAsState()
    val vocalClarityValue by viewModel.vocalPresencePower.collectAsState()
    val surroundSoundValue by viewModel.spatialReverbPower.collectAsState()
    val isEffectsEnabled by viewModel.isEffectsEnabled.collectAsState()
    val playbackStatus by viewModel.playbackStatus.collectAsState()
    val playbackError by viewModel.playbackError.collectAsState()
    val contextLabel by viewModel.contextLabel.collectAsState()
    val continueListening by viewModel.continueListening.collectAsState()
    val abLoopStart by viewModel.abLoopStart.collectAsState()
    val abLoopEnd by viewModel.abLoopEnd.collectAsState()
    val streamQualityKbps by viewModel.streamQualityKbps.collectAsState()
    val trendingSongs by viewModel.trendingSongs.collectAsState()
    val isTrendingLoading by viewModel.isTrendingLoading.collectAsState()
    val bridgeRunning by BridgeManager.isRunning.collectAsState()
    val bridgeDevices by BridgeManager.devices.collectAsState()
    val pendingPairing by BridgeManager.pendingPairing.collectAsState()
    val remoteOwnerName by MusicPlayerManager.remoteOwnerName.collectAsState()
    val bridgeStatus = when {
        remoteOwnerName != null -> "Playing on $remoteOwnerName"
        bridgeRunning && bridgeDevices.isNotEmpty() ->
            "On · ${bridgeDevices.size} device${if (bridgeDevices.size == 1) "" else "s"}"
        bridgeRunning -> "On · waiting to pair"
        else -> "Off"
    }

    // Navigation
    var tab by remember { mutableStateOf(PlayerTab.Home) }
    var destination by remember { mutableStateOf<Destination?>(null) }
    var showNowPlaying by remember { mutableStateOf(false) }
    // First-run onboarding (Phase 3): shown once, skippable.
    var showOnboarding by remember {
        mutableStateOf(com.example.data.OnboardingStore.shouldShow(context))
    }

    // Persisted library data
    var playlists by remember { mutableStateOf(PlaylistStore.loadPlaylists(context)) }
    var recentSearches by remember { mutableStateOf(PlaylistStore.loadRecentSearches(context)) }
    var followedArtists by remember { mutableStateOf(PlaylistStore.loadFollowedArtists(context)) }
    var likedSnapshots by remember { mutableStateOf(PlaylistStore.loadLikedSongs(context)) }

    // Sheets / dialogs / panels
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var menuPlaylistId by remember { mutableStateOf<String?>(null) }
    var addToPlaylistSong by remember { mutableStateOf<Song?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var pendingPlaylistSong by remember { mutableStateOf<Song?>(null) }
    var renamePlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var optionsPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var showGreatSage by remember { mutableStateOf(false) }
    var showFirebaseConfig by remember { mutableStateOf(false) }
    var showSleepTimerConfig by remember { mutableStateOf(false) }
    var showEqualizerConfig by remember { mutableStateOf(false) }
    var showThemeSelectionConfig by remember { mutableStateOf(false) }
    var showVoiceAssistantSheet by remember { mutableStateOf(false) }

    // Voice assistant state (original feature)
    var voiceStatus by remember { mutableStateOf("Idle") }
    var voiceResultMsg by remember { mutableStateOf("") }
    var voiceProcessedText by remember { mutableStateOf("") }
    var voiceSuccess by remember { mutableStateOf(false) }

    // Sleep timer (original feature)
    var sleepTimerRemainingSecs by remember { mutableStateOf(-1) }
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

    val activeSong = if (songsList.isNotEmpty() && activeIndex in songsList.indices) {
        songsList[activeIndex]
    } else {
        null
    }

    fun toast(message: String) {
        try {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            // ignore
        }
    }

    fun sameSong(a: Song, b: Song): Boolean =
        a.id == b.id ||
            (a.title.equals(b.title, ignoreCase = true) &&
                a.artist.equals(b.artist, ignoreCase = true))

    fun isLiked(song: Song): Boolean =
        favorites.contains(song.id) || likedSnapshots.any { sameSong(it, song) }

    fun toggleLike(song: Song) {
        val liked = isLiked(song)
        if (!favorites.contains(song.id) && !liked) {
            viewModel.toggleFavorite(song.id)
        } else if (favorites.contains(song.id) && liked) {
            viewModel.toggleFavorite(song.id)
        }
        likedSnapshots = if (liked) {
            likedSnapshots.filterNot { sameSong(it, song) }
        } else {
            listOf(song) + likedSnapshots.filterNot { sameSong(it, song) }
        }
        PlaylistStore.saveLikedSongs(context, likedSnapshots)
        toast(if (liked) "Removed from Liked Songs" else "Added to Liked Songs")
    }

    val likedSongs = remember(likedSnapshots, songsList, favorites) {
        val fromSnapshots = likedSnapshots
        val fromLibrary = songsList.filter { song ->
            favorites.contains(song.id) && fromSnapshots.none { sameSong(it, song) }
        }
        fromSnapshots + fromLibrary
    }

    // Bridge web-player likes go through the same path as phone likes so
    // Liked Songs snapshots stay consistent.
    SideEffect {
        BridgeManager.likeHandler = { song -> toggleLike(song) }
        BridgeManager.isLikedProvider = { song -> isLiked(song) }
    }

    fun savePlaylists(updated: List<UserPlaylist>) {
        playlists = updated
        PlaylistStore.savePlaylists(context, updated)
    }

    fun shareText(text: String) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(intent, "Share via"))
        } catch (e: Exception) {
            toast("Sharing is not available on this device")
        }
    }

    fun openNowPlaying() {
        focusManager.clearFocus()
        keyboardController?.hide()
        showNowPlaying = true
        viewModel.setScreen("nowplaying")
    }

    fun minimizeNowPlaying() {
        showNowPlaying = false
        viewModel.setScreen("miniplayer")
    }

    // Notification / deep-link entry point preserved from the original app.
    LaunchedEffect(screen) {
        if (screen == "nowplaying" && activeSong != null) {
            showNowPlaying = true
        }
    }

    BackHandler(enabled = showNowPlaying) { minimizeNowPlaying() }
    BackHandler(enabled = !showNowPlaying && destination != null) { destination = null }
    BackHandler(enabled = !showNowPlaying && destination == null && tab != PlayerTab.Home) {
        tab = PlayerTab.Home
    }

    // Permission launcher (original feature)
    val permissionLauncher = rememberLauncherForActivityResult(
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

    fun requestLibraryPermission() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(permissions)
    }

    // Voice recognition launcher (original feature)
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data
                ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
            val spokenText = matches?.getOrNull(0) ?: ""
            if (spokenText.isNotEmpty()) {
                voiceProcessedText = spokenText
                voiceStatus = "Analyzing speech..."
                when (val outcome = VoiceCommandManager.processCommand(spokenText, viewModel, context)) {
                    is VoiceCommandResult.Success -> {
                        voiceResultMsg = outcome.message
                        voiceSuccess = true
                        voiceStatus = "Success"
                    }
                    is VoiceCommandResult.SearchOnly -> {
                        voiceResultMsg = outcome.message
                        voiceSuccess = true
                        voiceStatus = "Searching"
                        tab = PlayerTab.Search
                        destination = null
                    }
                    is VoiceCommandResult.Error -> {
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

    fun launchVoiceRecognition() {
        voiceStatus = "Listening"
        voiceResultMsg = "Re-initializing hardware listen stream..."
        val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(
                android.speech.RecognizerIntent.EXTRA_LANGUAGE,
                java.util.Locale.getDefault()
            )
            putExtra(
                android.speech.RecognizerIntent.EXTRA_PROMPT,
                "Speak now to search or control music..."
            )
        }
        try {
            voiceLauncher.launch(intent)
        } catch (e: Exception) {
            voiceStatus = "Error"
            voiceResultMsg = "Speech recognition services not active on this device."
        }
    }

    val actions = SongActions(
        onPlay = { song -> viewModel.playSong(song) },
        onPlayContext = { contextSongs, start, shuffle, label ->
            viewModel.playContext(contextSongs, start, shuffle, label)
        },
        onMenu = { song ->
            menuSong = song
            menuPlaylistId = null
        },
        onToggleLike = { song -> toggleLike(song) },
        isLiked = { song -> isLiked(song) },
        isActive = { song -> activeSong != null && sameSong(activeSong, song) },
        isPlaying = isPlaying,
        downloadState = { song -> downloadStates[song.id] },
        onTogglePlay = { viewModel.togglePlay() }
    )

    val playerTheme = when (currentPlayerTheme) {
        PlayerTheme.LIGHT -> LightThemeColors
        PlayerTheme.DARK -> DarkThemeColors
        PlayerTheme.MIDNIGHT -> MidnightThemeColors
    }

    CompositionLocalProvider(LocalPlayerTheme provides playerTheme) {
        val theme = LocalPlayerTheme.current
        val view = LocalView.current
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

        val materialColors = if (theme.isDark) {
            darkColorScheme(
                primary = theme.primary,
                onPrimary = Color.Black,
                background = theme.background,
                onBackground = theme.textPrimary,
                surface = theme.cardBg,
                onSurface = theme.textPrimary,
                surfaceVariant = theme.surface,
                onSurfaceVariant = theme.textSecondary
            )
        } else {
            lightColorScheme(
                primary = theme.primary,
                onPrimary = Color.White,
                background = theme.background,
                onBackground = theme.textPrimary,
                surface = theme.cardBg,
                onSurface = theme.textPrimary,
                surfaceVariant = theme.surface,
                onSurfaceVariant = theme.textSecondary
            )
        }

        MaterialTheme(colorScheme = materialColors) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .focusable()
                    .onKeyEvent { keyEvent ->
                        // Hardware-keyboard shortcuts (original feature), but never
                        // steal keys while the user is typing in Search.
                        var handled = false
                        if (keyEvent.type == KeyEventType.KeyDown && tab != PlayerTab.Search) {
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
                                else -> Unit
                            }
                        }
                        handled
                    }
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f)) {
                        val dest = destination
                        when {
                            dest is Destination.Profile -> PlayerProfileScreen(
                                userEmail = userEmail,
                                firebaseStatus = firebaseStatus,
                                themeName = currentPlayerTheme.name.lowercase()
                                    .replaceFirstChar { it.uppercase() },
                                sleepTimerRemainingSeconds = sleepTimerRemainingSecs,
                                likedCount = likedSongs.size,
                                playlistCount = playlists.size,
                                recentlyPlayedCount = recentlyPlayed.size,
                                listeningSummary = remember(recentlyPlayed.size) {
                                    val summary =
                                        UserHabitTracker.getListeningProfileSummary(context)
                                    if (recentlyPlayed.isNotEmpty() &&
                                        summary.startsWith("No previous")
                                    ) {
                                        "You've played ${recentlyPlayed.size} " +
                                            "song${if (recentlyPlayed.size == 1) "" else "s"} " +
                                            "recently. Great Sage is learning your taste."
                                    } else summary
                                },
                                onBack = { destination = null },
                                onOpenFirebase = { showFirebaseConfig = true },
                                onOpenTheme = { showThemeSelectionConfig = true },
                                onOpenEqualizer = { showEqualizerConfig = true },
                                onOpenSleepTimer = { showSleepTimerConfig = true },
                                onOpenVoice = { showVoiceAssistantSheet = true },
                                onOpenGreatSage = { showGreatSage = true },
                                streamQualityKbps = streamQualityKbps,
                                onSetStreamQuality = { viewModel.setStreamQuality(it) },
                                bridgeStatus = bridgeStatus,
                                onOpenBridge = { destination = Destination.Bridge }
                            )
                            dest is Destination.Bridge -> BridgeScreen(
                                onBack = { destination = null }
                            )
                            dest is Destination.Liked -> PlayerPlaylistScreen(
                                title = "Liked Songs",
                                subtitle = "${likedSongs.size} songs",
                                songs = likedSongs,
                                isLikedPlaylist = true,
                                actions = actions,
                                onBack = { destination = null },
                                onSongMenu = { song ->
                                    menuSong = song
                                    menuPlaylistId = null
                                },
                                onDownloadAll = {
                                    likedSongs.forEach { viewModel.downloadSong(context, it) }
                                    if (likedSongs.isEmpty()) toast("No liked songs to download")
                                },
                                onShare = {
                                    shareText(
                                        "My Liked Songs on MuZik:\n" +
                                            likedSongs.take(20).joinToString("\n") {
                                                "• ${it.title} — ${it.artist}"
                                            }
                                    )
                                },
                                onMoreOptions = null,
                                onAddSongs = {
                                    destination = null
                                    tab = PlayerTab.Search
                                }
                            )
                            dest is Destination.Playlist -> {
                                val playlist = playlists.firstOrNull { it.id == dest.id }
                                if (playlist == null) {
                                    LaunchedEffect(dest.id) { destination = null }
                                } else {
                                    PlayerPlaylistScreen(
                                        title = playlist.name,
                                        subtitle = "Playlist · ${playlist.songs.size} songs",
                                        songs = playlist.songs,
                                        isLikedPlaylist = false,
                                        actions = actions,
                                        onBack = { destination = null },
                                        onSongMenu = { song ->
                                            menuSong = song
                                            menuPlaylistId = playlist.id
                                        },
                                        onDownloadAll = {
                                            playlist.songs.forEach {
                                                viewModel.downloadSong(context, it)
                                            }
                                            if (playlist.songs.isEmpty()) {
                                                toast("No songs to download")
                                            }
                                        },
                                        onShare = {
                                            shareText(
                                                "${playlist.name} on MuZik:\n" +
                                                    playlist.songs.take(20).joinToString("\n") {
                                                        "• ${it.title} — ${it.artist}"
                                                    }
                                            )
                                        },
                                        onMoreOptions = { optionsPlaylist = playlist },
                                        onAddSongs = {
                                            destination = null
                                            tab = PlayerTab.Search
                                        }
                                    )
                                }
                            }
                            dest is Destination.Artist -> {
                                val artistSongs = remember(
                                    dest.name, songsList, onlineResults, recentlyPlayed,
                                    likedSnapshots, playlists
                                ) {
                                    (songsList + onlineResults + recentlyPlayed +
                                        likedSnapshots + playlists.flatMap { it.songs } +
                                        OnlineMusicService.allCachedArtistSongs())
                                        .filter {
                                            OnlineMusicService.artistMatchRank(
                                                it.artist, dest.name
                                            ) >= 0
                                        }
                                        .distinctBy {
                                            it.title.lowercase() + "|" + it.artist.lowercase()
                                        }
                                }
                                PlayerArtistScreen(
                                    artist = dest.name,
                                    songs = artistSongs,
                                    isFollowing = followedArtists.contains(dest.name),
                                    heroImageUrl = artistResults.firstOrNull {
                                        it.name.equals(dest.name, true)
                                    }?.imageUrl,
                                    actions = actions,
                                    onBack = { destination = null },
                                    onToggleFollow = {
                                        followedArtists = if (followedArtists.contains(dest.name)) {
                                            followedArtists - dest.name
                                        } else {
                                            followedArtists + dest.name
                                        }
                                        PlaylistStore.saveFollowedArtists(context, followedArtists)
                                    },
                                    onOpenAlbum = { album ->
                                        destination = Destination.Album(album)
                                    }
                                )
                            }
                            dest is Destination.Collection -> {
                                PlayerArtistScreen(
                                    artist = dest.name,
                                    songs = emptyList(),
                                    isFollowing = false,
                                    kindLabel = dest.kind,
                                    heroImageUrl = dest.imageUrl,
                                    actions = actions,
                                    onBack = { destination = null },
                                    onToggleFollow = {},
                                    onOpenAlbum = { album ->
                                        destination = Destination.Album(album)
                                    }
                                )
                            }
                            dest is Destination.Album -> {
                                val albumSongs = remember(
                                    dest.name, songsList, onlineResults, recentlyPlayed,
                                    likedSnapshots, playlists
                                ) {
                                    (songsList + onlineResults + recentlyPlayed +
                                        likedSnapshots + playlists.flatMap { it.songs } +
                                        OnlineMusicService.allCachedArtistSongs())
                                        .filter { it.album.equals(dest.name, ignoreCase = true) }
                                        .distinctBy {
                                            it.title.lowercase() + "|" + it.artist.lowercase()
                                        }
                                }
                                PlayerAlbumScreen(
                                    album = dest.name,
                                    songs = albumSongs,
                                    actions = actions,
                                    onBack = { destination = null },
                                    onOpenArtist = { artist ->
                                        destination = Destination.Artist(artist)
                                    }
                                )
                            }
                            else -> when (tab) {
                                PlayerTab.Home -> PlayerHomeScreen(
                                    songs = songsList,
                                    recentlyPlayed = recentlyPlayed,
                                    continueListening = continueListening,
                                    onResume = { entry ->
                                        viewModel.resumeSong(entry.song, entry.positionSec)
                                    },
                                    trendingSongs = trendingSongs,
                                    isTrendingLoading = isTrendingLoading,
                                    onRefreshTrending = { viewModel.fetchTrending(force = true) },
                                    isLoggedIn = userEmail != null,
                                    onOpenLogin = { showFirebaseConfig = true },
                                    likedSongs = likedSongs,
                                    playlists = playlists,
                                    moodGreeting = moodGreeting,
                                    moodRecommendations = moodRecommendations,
                                    isMoodLoading = isMoodLoading,
                                    permissionGranted = permissionGranted,
                                    userInitial = userEmail?.firstOrNull()?.uppercase() ?: "N",
                                    actions = actions,
                                    onOpenProfile = { destination = Destination.Profile },
                                    onOpenGreatSage = { showGreatSage = true },
                                    onVoice = { showVoiceAssistantSheet = true },
                                    onRefreshMood = { viewModel.fetchGeminiMoodSuggestions() },
                                    onMoodPlay = { rec ->
                                        val catalog = songsList
                                        val matches = catalog.filter {
                                            rec.matchingSongIds.contains(it.id)
                                        }.distinctBy { it.id }
                                        if (matches.isNotEmpty()) {
                                            viewModel.playContext(matches, 0, false, rec.name)
                                            viewModel.selectMoodFilter(rec)
                                        } else {
                                            viewModel.setSearchQuery(rec.name)
                                            tab = PlayerTab.Search
                                        }
                                    },
                                    onOpenLiked = { destination = Destination.Liked },
                                    onOpenPlaylist = { playlist ->
                                        destination = Destination.Playlist(playlist.id)
                                    },
                                    onGrantPermission = { requestLibraryPermission() },
                                    bridgeStatus = bridgeStatus,
                                    onOpenBridge = { destination = Destination.Bridge }
                                )
                                PlayerTab.Search -> PlayerSearchScreen(
                                    query = searchQuery,
                                    onQueryChange = { viewModel.setSearchQuery(it) },
                                    onSubmitSearch = { submitted ->
                                        val trimmed = submitted.trim()
                                        if (trimmed.isNotEmpty()) {
                                            recentSearches = listOf(trimmed) +
                                                recentSearches.filterNot {
                                                    it.equals(trimmed, ignoreCase = true)
                                                }
                                            PlaylistStore.saveRecentSearches(
                                                context, recentSearches
                                            )
                                            viewModel.setSearchQuery(trimmed)
                                        }
                                    },
                                    localSongs = songsList,
                                    onlineResults = onlineResults,
                                    artistResults = artistResults,
                                    collectionResults = collectionResults,
                                    onOpenCollection = { collection ->
                                        destination = Destination.Collection(
                                            collection.name, collection.imageUrl, collection.kind
                                        )
                                    },
                                    isSearching = isOnlineSearching,
                                    recentSearches = recentSearches,
                                    onClearRecentSearches = {
                                        recentSearches = emptyList()
                                        PlaylistStore.saveRecentSearches(context, emptyList())
                                    },
                                    onVoice = { showVoiceAssistantSheet = true },
                                    actions = actions,
                                    onOpenArtist = { artist ->
                                        destination = Destination.Artist(artist)
                                    },
                                    onOpenAlbum = { album ->
                                        destination = Destination.Album(album)
                                    }
                                )
                                PlayerTab.Library -> PlayerLibraryScreen(
                                    playlists = playlists,
                                    likedSongs = likedSongs,
                                    songs = songsList,
                                    downloadStates = downloadStates,
                                    followedArtists = followedArtists,
                                    userInitial = userEmail?.firstOrNull()?.uppercase() ?: "N",
                                    actions = actions,
                                    onOpenProfile = { destination = Destination.Profile },
                                    onCreatePlaylist = {
                                        pendingPlaylistSong = null
                                        showCreatePlaylist = true
                                    },
                                    onOpenLiked = { destination = Destination.Liked },
                                    onOpenPlaylist = { playlist ->
                                        destination = Destination.Playlist(playlist.id)
                                    },
                                    onOpenArtist = { artist ->
                                        destination = Destination.Artist(artist)
                                    },
                                    onOpenAlbum = { album ->
                                        destination = Destination.Album(album)
                                    }
                                )
                            }
                        }
                    }

                    if (!showNowPlaying && remoteOwnerName != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .background(
                                    theme.primary.copy(alpha = 0.16f),
                                    androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Playing on $remoteOwnerName",
                                color = theme.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "Bring back",
                                color = theme.primary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { BridgeManager.bringBackFromPhone() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Mini-player docked above the bottom nav (no overlap: it is
                    // part of the column layout, content shrinks to fit).
                    AnimatedVisibility(
                        visible = !showNowPlaying && activeSong != null && isPlayerActive,
                        enter = fadeIn(animationSpec = tween(250)),
                        exit = fadeOut(animationSpec = tween(250))
                    ) {
                        activeSong?.let { song ->
                            PlayerMiniPlayer(
                                song = song,
                                isPlaying = isPlaying,
                                playbackStatus = playbackStatus,
                                playbackError = playbackError,
                                currentTime = currentTime,
                                totalDuration = totalDuration,
                                isLiked = isLiked(song),
                                onClick = { openNowPlaying() },
                                onTogglePlay = { viewModel.togglePlay() },
                                onNext = { viewModel.playNextSong() },
                                onPrev = { viewModel.playPrevSong() },
                                onToggleLike = { toggleLike(song) },
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                    }

                    if (!showNowPlaying) {
                        PlayerBottomNav(
                            selected = tab,
                            onSelect = { selected ->
                                tab = selected
                                destination = null
                                focusManager.clearFocus()
                            },
                            onCreate = {
                                pendingPlaylistSong = null
                                showCreatePlaylist = true
                            }
                        )
                    }
                }

                // Now Playing (full screen, slides up)
                AnimatedVisibility(
                    visible = showNowPlaying && activeSong != null,
                    enter = slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = tween(350)
                    ),
                    exit = slideOutVertically(
                        targetOffsetY = { it },
                        animationSpec = tween(300)
                    )
                ) {
                    activeSong?.let { song ->
                        PlayerNowPlaying(
                            song = song,
                            isPlaying = isPlaying,
                            currentTime = currentTime,
                            totalDuration = totalDuration,
                            isLiked = isLiked(song),
                            isShuffle = isShuffle,
                            repeatMode = repeatMode,
                            volume = volume,
                            playbackSpeed = playbackSpeed,
                            queue = queue,
                            playbackStatus = playbackStatus,
                            playbackError = playbackError,
                            contextLabel = contextLabel,
                            abLoopStart = abLoopStart,
                            abLoopEnd = abLoopEnd,
                            downloadState = downloadStates[song.id],
                            isFollowingArtist = followedArtists.contains(song.artist),
                            onMinimize = { minimizeNowPlaying() },
                            onMenu = {
                                menuSong = song
                                menuPlaylistId = null
                            },
                            onTogglePlay = { viewModel.togglePlay() },
                            onNext = { viewModel.playNextSong() },
                            onPrev = { viewModel.playPrevSong() },
                            onSeek = { viewModel.setCurrentTime(it) },
                            onToggleLike = { toggleLike(song) },
                            onToggleShuffle = { viewModel.toggleShuffle() },
                            onToggleRepeat = { viewModel.toggleRepeatMode() },
                            onShare = {
                                shareText("Listening to ${song.title} by ${song.artist} on MuZik")
                            },
                            onOpenEqualizer = { showEqualizerConfig = true },
                            onOpenSleepTimer = { showSleepTimerConfig = true },
                            onSetSpeed = { viewModel.setPlaybackSpeed(it) },
                            onVolumeChange = { viewModel.setVolume(it) },
                            onSeekBy = { viewModel.seekBy(it) },
                            onCycleAbLoop = { viewModel.cycleAbLoop() },
                            onRetry = { viewModel.retryPlayback() },
                            onPlayQueueItem = { viewModel.playQueueItem(it) },
                            onRemoveQueueItem = { viewModel.removeFromQueue(it) },
                            onMoveQueueItem = { from, to -> viewModel.moveQueueItem(from, to) },
                            onClearQueue = { viewModel.clearQueue() },
                            onOpenArtist = { artist ->
                                minimizeNowPlaying()
                                destination = Destination.Artist(artist)
                            },
                            onToggleFollowArtist = {
                                followedArtists = if (followedArtists.contains(song.artist)) {
                                    followedArtists - song.artist
                                } else {
                                    followedArtists + song.artist
                                }
                                PlaylistStore.saveFollowedArtists(context, followedArtists)
                            },
                            recentlyPlayed = recentlyPlayed,
                            allSongs = songsList,
                            activeIndex = activeIndex,
                            onArcSelect = { index -> viewModel.setActiveIndex(index) },
                            bridgeOwnerName = remoteOwnerName,
                            bridgeStatus = bridgeStatus,
                            onBringBack = { BridgeManager.bringBackFromPhone() },
                            onOpenBridge = {
                                minimizeNowPlaying()
                                destination = Destination.Bridge
                            }
                        )
                    }
                }

                // Bridge pairing approval: pairing never completes without
                // the user confirming the verification code on this phone.
                pendingPairing?.let { pending ->
                    AlertDialog(
                        onDismissRequest = { BridgeManager.denyPairing() },
                        title = { Text("Pair this device?") },
                        text = {
                            Column {
                                Text(
                                    "${pending.deviceName} (${pending.ip}) wants to " +
                                        "control and cross-play your music."
                                )
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    "Verification code",
                                    fontSize = 13.sp,
                                    color = theme.textSecondary
                                )
                                Text(
                                    pending.verificationCode,
                                    fontSize = 34.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = theme.primary
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Approve only if the same code shows on that " +
                                        "device. If it differs, someone may be " +
                                        "intercepting — deny it.",
                                    fontSize = 13.sp,
                                    color = theme.textSecondary
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { BridgeManager.approvePairing() }) {
                                Text("Approve", color = theme.primary, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { BridgeManager.denyPairing() }) {
                                Text("Deny")
                            }
                        }
                    )
                }

                // Dynamic notch pill (original feature)
                DynamicNotchPill(
                    activeSong = currentPillSong,
                    isPlaying = isPlaying,
                    isVisible = inAppPillVisible && !showNowPlaying,
                    currentTimeSec = currentTime,
                    totalDurationSec = totalDuration,
                    onTap = { openNowPlaying() },
                    onTogglePlay = { viewModel.togglePlay() },
                    onNext = { viewModel.playNextSong() },
                    onDismiss = { com.example.data.MusicPlayerManager.dismissPill() },
                    modifier = Modifier.align(Alignment.TopCenter)
                )

                if (showOnboarding) {
                    OnboardingOverlay(
                        onFinish = {
                            com.example.data.OnboardingStore.markSeen(context)
                            showOnboarding = false
                        }
                    )
                }

                // ---- Song context menu ----
                menuSong?.let { song ->
                    BottomSheetOverlay(onDismiss = { menuSong = null }) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Artwork(song = song, size = 52.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        song.title,
                                        color = theme.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        song.artist,
                                        color = theme.textSecondary,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            LazyColumn {
                                item {
                                    MenuItemRow(Icons.Rounded.PlayArrow, "Play") {
                                        viewModel.playSong(song)
                                        menuSong = null
                                    }
                                }
                                item {
                                    MenuItemRow(Icons.Rounded.PlayArrow, "Play next") {
                                        viewModel.playNextInQueue(song)
                                        toast("Playing next")
                                        menuSong = null
                                    }
                                }
                                item {
                                    MenuItemRow(Icons.Rounded.QueueMusic, "Add to queue") {
                                        viewModel.addToQueue(song)
                                        toast("Added to queue")
                                        menuSong = null
                                    }
                                }
                                item {
                                    MenuItemRow(Icons.Rounded.PlaylistAdd, "Add to playlist") {
                                        addToPlaylistSong = song
                                        menuSong = null
                                    }
                                }
                                item {
                                    if (isLiked(song)) {
                                        MenuItemRow(
                                            Icons.Rounded.Favorite,
                                            "Remove from Liked Songs",
                                            tint = theme.primary
                                        ) {
                                            toggleLike(song)
                                            menuSong = null
                                        }
                                    } else {
                                        MenuItemRow(
                                            Icons.Rounded.FavoriteBorder,
                                            "Add to Liked Songs"
                                        ) {
                                            toggleLike(song)
                                            menuSong = null
                                        }
                                    }
                                }
                                item {
                                    when (downloadStates[song.id]) {
                                        "Downloaded" -> MenuItemRow(
                                            Icons.Rounded.Delete,
                                            "Remove download"
                                        ) {
                                            viewModel.deleteSong(context, song)
                                            menuSong = null
                                        }
                                        "Downloading" -> MenuItemRow(
                                            Icons.Rounded.Download,
                                            "Downloading…"
                                        ) { menuSong = null }
                                        else -> MenuItemRow(
                                            Icons.Rounded.Download,
                                            "Download"
                                        ) {
                                            viewModel.downloadSong(context, song)
                                            menuSong = null
                                        }
                                    }
                                }
                                item {
                                    MenuItemRow(Icons.Rounded.Share, "Share") {
                                        shareText(
                                            "Listening to ${song.title} by ${song.artist} on MuZik"
                                        )
                                        menuSong = null
                                    }
                                }
                                item {
                                    MenuItemRow(Icons.Rounded.Person, "Go to artist") {
                                        menuSong = null
                                        minimizeNowPlaying()
                                        destination = Destination.Artist(song.artist)
                                    }
                                }
                                if (song.album.isNotBlank()) {
                                    item {
                                        MenuItemRow(Icons.Rounded.Album, "Go to album") {
                                            menuSong = null
                                            minimizeNowPlaying()
                                            destination = Destination.Album(song.album)
                                        }
                                    }
                                }
                                val fromPlaylistId = menuPlaylistId
                                if (fromPlaylistId != null) {
                                    item {
                                        MenuItemRow(
                                            Icons.Rounded.Delete,
                                            "Remove from this playlist",
                                            tint = Color(0xFFE22134)
                                        ) {
                                            savePlaylists(
                                                playlists.map { playlist ->
                                                    if (playlist.id == fromPlaylistId) {
                                                        playlist.copy(
                                                            songs = playlist.songs.filterNot {
                                                                sameSong(it, song)
                                                            }
                                                        )
                                                    } else {
                                                        playlist
                                                    }
                                                }
                                            )
                                            toast("Removed from playlist")
                                            menuSong = null
                                            menuPlaylistId = null
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ---- Add to playlist sheet ----
                addToPlaylistSong?.let { song ->
                    BottomSheetOverlay(onDismiss = { addToPlaylistSong = null }) {
                        Column {
                            Text(
                                "Add to playlist",
                                color = theme.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                            )
                            MenuItemRow(Icons.Filled.Add, "New playlist") {
                                pendingPlaylistSong = song
                                addToPlaylistSong = null
                                showCreatePlaylist = true
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (!isLiked(song)) toggleLike(song)
                                        addToPlaylistSong = null
                                    }
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LikedSongsArtwork(52.dp)
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    "Liked Songs",
                                    color = theme.textPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isLiked(song)) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Already in Liked Songs",
                                        tint = theme.primary
                                    )
                                }
                            }
                            LazyColumn {
                                items(playlists) { playlist ->
                                    val alreadyIn = playlist.songs.any { sameSong(it, song) }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (!alreadyIn) {
                                                    savePlaylists(
                                                        playlists.map {
                                                            if (it.id == playlist.id) {
                                                                it.copy(songs = it.songs + song)
                                                            } else {
                                                                it
                                                            }
                                                        }
                                                    )
                                                    toast("Added to ${playlist.name}")
                                                }
                                                addToPlaylistSong = null
                                            }
                                            .padding(horizontal = 20.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        PlaylistArtwork(playlist, 52.dp)
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                playlist.name,
                                                color = theme.textPrimary,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "${playlist.songs.size} songs",
                                                color = theme.textSecondary,
                                                fontSize = 13.sp
                                            )
                                        }
                                        if (alreadyIn) {
                                            Icon(
                                                Icons.Rounded.CheckCircle,
                                                contentDescription = "Already in this playlist",
                                                tint = theme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ---- Playlist options sheet ----
                optionsPlaylist?.let { playlist ->
                    BottomSheetOverlay(onDismiss = { optionsPlaylist = null }) {
                        Column {
                            Text(
                                playlist.name,
                                color = theme.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                            )
                            MenuItemRow(Icons.Rounded.Edit, "Rename playlist") {
                                renamePlaylist = playlist
                                optionsPlaylist = null
                            }
                            MenuItemRow(Icons.Rounded.Download, "Download playlist") {
                                playlist.songs.forEach { viewModel.downloadSong(context, it) }
                                optionsPlaylist = null
                            }
                            MenuItemRow(Icons.Rounded.Share, "Share playlist") {
                                shareText(
                                    "${playlist.name} on MuZik:\n" +
                                        playlist.songs.take(20).joinToString("\n") {
                                            "• ${it.title} — ${it.artist}"
                                        }
                                )
                                optionsPlaylist = null
                            }
                            MenuItemRow(
                                Icons.Rounded.Delete,
                                "Delete playlist",
                                tint = Color(0xFFE22134)
                            ) {
                                savePlaylists(playlists.filterNot { it.id == playlist.id })
                                toast("Playlist deleted")
                                optionsPlaylist = null
                                destination = null
                            }
                        }
                    }
                }

                // ---- Original feature panels ----
                val anyPanelOpen = showFirebaseConfig || showSleepTimerConfig ||
                    showEqualizerConfig || showThemeSelectionConfig || showVoiceAssistantSheet
                if (anyPanelOpen) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.5f))
                            .clickable {
                                showFirebaseConfig = false
                                showSleepTimerConfig = false
                                showEqualizerConfig = false
                                showThemeSelectionConfig = false
                                showVoiceAssistantSheet = false
                            }
                    )
                }

                AnimatedVisibility(
                    visible = showFirebaseConfig,
                    enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(300)),
                    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    FirebaseSyncPanel(
                        viewModel = viewModel,
                        onClose = { showFirebaseConfig = false }
                    )
                }
                AnimatedVisibility(
                    visible = showSleepTimerConfig,
                    enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(300)),
                    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    SleepTimerPanel(
                        remainingSeconds = sleepTimerRemainingSecs,
                        onStartTimer = { mins -> sleepTimerRemainingSecs = mins * 60 },
                        onCancelTimer = { sleepTimerRemainingSecs = -1 },
                        onClose = { showSleepTimerConfig = false }
                    )
                }
                AnimatedVisibility(
                    visible = showEqualizerConfig,
                    enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(300)),
                    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300)),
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
                AnimatedVisibility(
                    visible = showThemeSelectionConfig,
                    enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(300)),
                    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    ThemeSelectionPanel(
                        currentTheme = currentPlayerTheme,
                        onThemeSelect = { selected -> viewModel.setPlayerTheme(selected) },
                        onClose = { showThemeSelectionConfig = false }
                    )
                }
                AnimatedVisibility(
                    visible = showVoiceAssistantSheet,
                    enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(300)),
                    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    VoiceAssistantPanel(
                        status = voiceStatus,
                        processedText = voiceProcessedText,
                        resultMsg = voiceResultMsg,
                        isSuccess = voiceSuccess,
                        onTriggerListen = { launchVoiceRecognition() },
                        onExecuteCommandText = { rawCommandText ->
                            voiceProcessedText = rawCommandText
                            voiceStatus = "Analyzing..."
                            when (
                                val outcome = VoiceCommandManager.processCommand(
                                    rawCommandText, viewModel, context
                                )
                            ) {
                                is VoiceCommandResult.Success -> {
                                    voiceResultMsg = outcome.message
                                    voiceSuccess = true
                                    voiceStatus = "Success"
                                }
                                is VoiceCommandResult.SearchOnly -> {
                                    voiceResultMsg = outcome.message
                                    voiceSuccess = true
                                    voiceStatus = "Searching"
                                    tab = PlayerTab.Search
                                    destination = null
                                }
                                is VoiceCommandResult.Error -> {
                                    voiceResultMsg = outcome.message
                                    voiceSuccess = false
                                    voiceStatus = "Match Error"
                                }
                            }
                        },
                        onClose = { showVoiceAssistantSheet = false }
                    )
                }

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
                    onPlaySong = { index -> viewModel.setActiveIndex(index) }
                )

                // ---- Create playlist dialog ----
                if (showCreatePlaylist) {
                    var playlistName by remember {
                        mutableStateOf("My Playlist #${playlists.size + 1}")
                    }
                    AlertDialog(
                        onDismissRequest = {
                            showCreatePlaylist = false
                            pendingPlaylistSong = null
                        },
                        title = { Text("Name your playlist") },
                        text = {
                            OutlinedTextField(
                                value = playlistName,
                                onValueChange = { playlistName = it },
                                singleLine = true,
                                label = { Text("Playlist name") }
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val name = playlistName.trim()
                                        .ifEmpty { "My Playlist #${playlists.size + 1}" }
                                    val created = UserPlaylist(
                                        id = "pl_${System.currentTimeMillis()}",
                                        name = name,
                                        songs = pendingPlaylistSong?.let { listOf(it) }
                                            ?: emptyList()
                                    )
                                    savePlaylists(listOf(created) + playlists)
                                    toast("Playlist \"$name\" created")
                                    showCreatePlaylist = false
                                    pendingPlaylistSong = null
                                    destination = Destination.Playlist(created.id)
                                }
                            ) {
                                Text("Create", fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    showCreatePlaylist = false
                                    pendingPlaylistSong = null
                                }
                            ) {
                                Text("Cancel")
                            }
                        }
                    )
                }

                // ---- Rename playlist dialog ----
                renamePlaylist?.let { playlist ->
                    var newName by remember(playlist.id) { mutableStateOf(playlist.name) }
                    AlertDialog(
                        onDismissRequest = { renamePlaylist = null },
                        title = { Text("Rename playlist") },
                        text = {
                            OutlinedTextField(
                                value = newName,
                                onValueChange = { newName = it },
                                singleLine = true,
                                label = { Text("Playlist name") }
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val name = newName.trim().ifEmpty { playlist.name }
                                    savePlaylists(
                                        playlists.map {
                                            if (it.id == playlist.id) it.copy(name = name) else it
                                        }
                                    )
                                    renamePlaylist = null
                                }
                            ) {
                                Text("Save", fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { renamePlaylist = null }) {
                                Text("Cancel")
                            }
                        }
                    )
                }
            }
        }
    }
}
