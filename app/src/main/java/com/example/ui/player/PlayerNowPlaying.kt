package com.example.ui.player

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import com.example.ui.components.ArtworkImage
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioVisualizerHelper
import com.example.data.PlaybackStatus
import com.example.data.PlaybackStore
import com.example.data.SageInsightEngine
import com.example.data.Song
import com.example.ui.components.ArcCarousel
import com.example.ui.components.VinylRecord
import com.example.ui.theme.LocalPlayerTheme

enum class PlayerTab { Home, Search, Library }

@Composable
fun PlayerBottomNav(
    selected: PlayerTab,
    onSelect: (PlayerTab) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(theme.bottomNavBg)
            .navigationBarsPadding()
            .height(64.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavItem(
            icon = Icons.Filled.Home,
            label = "Home",
            selected = selected == PlayerTab.Home,
            onClick = { onSelect(PlayerTab.Home) },
            modifier = Modifier.weight(1f)
        )
        NavItem(
            icon = Icons.Filled.Search,
            label = "Search",
            selected = selected == PlayerTab.Search,
            onClick = { onSelect(PlayerTab.Search) },
            modifier = Modifier.weight(1f)
        )
        NavItem(
            icon = Icons.Rounded.LibraryMusic,
            label = "Your Library",
            selected = selected == PlayerTab.Library,
            onClick = { onSelect(PlayerTab.Library) },
            modifier = Modifier.weight(1f)
        )
        NavItem(
            icon = Icons.Filled.Add,
            label = "Create",
            selected = false,
            onClick = onCreate,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun NavItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    Column(
        modifier = modifier
            .clickable { onClick() }
            .semantics { contentDescription = label }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) theme.textPrimary else theme.textSecondary,
            modifier = Modifier.size(26.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            color = if (selected) theme.textPrimary else theme.textSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
fun PlayerMiniPlayer(
    song: Song,
    isPlaying: Boolean,
    playbackStatus: PlaybackStatus = PlaybackStatus.IDLE,
    playbackError: String? = null,
    currentTime: Int,
    totalDuration: Int,
    isLiked: Boolean,
    onClick: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onToggleLike: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    var dragX by remember { mutableFloatStateOf(0f) }
    val progress = if (totalDuration > 0) {
        (currentTime.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(theme.cardBg)
            .border(1.dp, theme.surface, RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(song.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragX = 0f },
                            onDragEnd = {
                                when {
                                    dragX < -120f -> onNext()
                                    dragX > 120f -> onPrev()
                                }
                            },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                dragX += amount
                            }
                        )
                    }
                    .clickable { onClick() }
                    .semantics { contentDescription = "Open Now Playing: ${song.title}" },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(song = song, size = 44.dp, corner = 4.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = theme.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        when {
                            playbackStatus == PlaybackStatus.BUFFERING -> "Buffering…"
                            playbackStatus == PlaybackStatus.ERROR ->
                                playbackError ?: "Playback failed — tap to retry"
                            else -> song.artist
                        },
                        color = if (playbackStatus == PlaybackStatus.ERROR) {
                            Color(0xFFE22134)
                        } else {
                            theme.textSecondary
                        },
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onToggleLike, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (isLiked) Icons.Rounded.CheckCircle else Icons.Filled.Add,
                    contentDescription = if (isLiked) "Remove from Liked Songs" else "Add to Liked Songs",
                    tint = if (isLiked) theme.primary else theme.textSecondary
                )
            }
            IconButton(onClick = onTogglePlay, modifier = Modifier.size(48.dp)) {
                if (playbackStatus == PlaybackStatus.BUFFERING) {
                    CircularProgressIndicator(
                        color = theme.textPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp)
                    )
                } else if (isPlaying) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(width = 4.dp, height = 18.dp).background(theme.textPrimary))
                        Box(Modifier.size(width = 4.dp, height = 18.dp).background(theme.textPrimary))
                    }
                } else {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        tint = theme.textPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = theme.textPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            color = theme.primary,
            trackColor = theme.surface
        )
    }
}

@Composable
fun PlayerNowPlaying(
    song: Song,
    isPlaying: Boolean,
    currentTime: Int,
    totalDuration: Int,
    isLiked: Boolean,
    isShuffle: Boolean,
    repeatMode: Int,
    volume: Float,
    playbackSpeed: Float,
    queue: List<Song>,
    playbackStatus: PlaybackStatus = PlaybackStatus.IDLE,
    playbackError: String? = null,
    contextLabel: String = "MuZik",
    abLoopStart: Int? = null,
    abLoopEnd: Int? = null,
    downloadState: String?,
    isFollowingArtist: Boolean,
    onMinimize: () -> Unit,
    onMenu: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Int) -> Unit,
    onToggleLike: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onShare: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSeekBy: (Int) -> Unit = {},
    onCycleAbLoop: () -> Unit = {},
    onRetry: () -> Unit = {},
    onPlayQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onClearQueue: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onToggleFollowArtist: () -> Unit,
    recentlyPlayed: List<Song> = emptyList(),
    allSongs: List<Song> = emptyList(),
    activeIndex: Int = -1,
    onArcSelect: (Int) -> Unit = {},
    bridgeOwnerName: String? = null,
    bridgeStatus: String = "Off",
    onBringBack: () -> Unit = {},
    onOpenBridge: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    var showQueue by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var backgroundMode by remember {
        mutableStateOf(PlaybackStore.loadBackgroundMode(context))
    }
    var visualMode by remember { mutableStateOf(0) } // 0 artwork, 1 vinyl, 2 arc carousel
    var seekValue by remember(song.id) { mutableFloatStateOf(currentTime.toFloat()) }
    var isSeeking by remember { mutableStateOf(false) }
    if (!isSeeking) seekValue = currentTime.toFloat()

    // Artwork swipe offset. MUST return to 0 after every drag (end, cancel
    // or track change): the old code left it displaced after a successful
    // swipe, so the next song's cover sat half off-screen with a black bar.
    val artworkOffset = remember { Animatable(0f) }
    var artworkDragY by remember { mutableFloatStateOf(0f) }
    var seekIndicator by remember { mutableStateOf<String?>(null) }
    val gestureScope = rememberCoroutineScope()
    LaunchedEffect(song.id) {
        // Reset ALL transient gesture/seek state on track change so no
        // half-finished drag or seek leaks into the next song.
        artworkOffset.snapTo(0f)
        artworkDragY = 0f
        isSeeking = false
        seekIndicator = null
    }
    LaunchedEffect(seekIndicator) {
        if (seekIndicator != null) {
            delay(750)
            seekIndicator = null
        }
    }
    val isBuffering = playbackStatus == PlaybackStatus.BUFFERING

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(theme.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* consume touches: Now Playing is a full-screen surface */ }
    ) {
        // Living Canvas background, composited over the solid background
        // above so the screen behind can never bleed through (the v1.0 bug).
        // A real per-track canvas video plays here when the song has one;
        // otherwise the artwork itself moves (blurred Ken Burns + glow).
        LivingCanvasBackground(
            song = song,
            isPlaying = isPlaying,
            // Reduce-motion setting (v1.9.0) forces still artwork.
            mode = if (com.example.data.AppSettings.reduceMotion(context) &&
                backgroundMode == "LIVING"
            ) "STILL" else backgroundMode
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onMinimize, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimize player",
                        tint = theme.textPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "PLAYING FROM",
                        color = theme.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        contextLabel,
                        color = theme.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onMenu, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "More options for ${song.title}",
                        tint = theme.textPrimary
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Artwork — swipe gestures are scoped HERE only, so seek/volume/
            // buttons below are never consumed by the swipe detector.
            val screenHeightDp = LocalConfiguration.current.screenHeightDp
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                // Square artwork: full content width on phones, capped so it
                // never pushes controls off short screens or stretches on
                // tablets. 360dp screen -> 312dp art; 412dp -> 364dp art.
                val artSize = minOf(maxWidth, 400.dp, (screenHeightDp * 0.42f).dp)
            Box(
                modifier = Modifier
                    .size(artSize)
                    .align(Alignment.Center)
                    .pointerInput(song.id) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                gestureScope.launch { artworkOffset.snapTo(0f) }
                            },
                            onDragEnd = {
                                val offset = artworkOffset.value
                                when {
                                    offset < -70f -> onNext()
                                    offset > 70f -> onPrev()
                                }
                                gestureScope.launch {
                                    artworkOffset.animateTo(0f, spring())
                                }
                            },
                            onDragCancel = {
                                gestureScope.launch {
                                    artworkOffset.animateTo(0f, spring())
                                }
                            },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                gestureScope.launch {
                                    artworkOffset.snapTo(
                                        (artworkOffset.value + amount * 0.35f)
                                            .coerceIn(-160f, 160f)
                                    )
                                }
                            }
                        )
                    }
                    .pointerInput(song.id) {
                        detectVerticalDragGestures(
                            onDragStart = { artworkDragY = 0f },
                            onDragEnd = {
                                if (artworkDragY > 160f) onMinimize()
                                artworkDragY = 0f
                            },
                            onDragCancel = { artworkDragY = 0f },
                            onVerticalDrag = { change, amount ->
                                change.consume()
                                artworkDragY += amount
                            }
                        )
                    }
                    .pointerInput(song.id) {
                        // Double-tap left/right half: seek -10s / +10s.
                        detectTapGestures(
                            onDoubleTap = { offset ->
                                if (offset.x < size.width / 2f) {
                                    onSeekBy(-10)
                                    seekIndicator = "-10s"
                                } else {
                                    onSeekBy(10)
                                    seekIndicator = "+10s"
                                }
                            }
                        )
                    }
                    .graphicsLayer {
                        translationX = artworkOffset.value
                    },
                contentAlignment = Alignment.Center
            ) {
                if (visualMode == 2 && allSongs.isNotEmpty()) {
                    // Original MuZik arc carousel identity, kept as an alternate visual.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        ArcCarousel(
                            songs = allSongs,
                            activeIndex = activeIndex.coerceIn(0, allSongs.lastIndex),
                            onActiveIndexChange = onArcSelect,
                            isPlaying = isPlaying,
                            onTogglePlay = onTogglePlay
                        )
                    }
                } else if (visualMode == 1) {
                    // Original MuZik identity kept as an alternate visual.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(theme.cardBg)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        VinylRecord(
                            initials = song.initials,
                            isPlaying = isPlaying,
                            imageUrl = song.imageUrl
                        )
                    }
                } else {
                    Artwork(song = song, size = artSize, corner = 12.dp, fillWidth = true)
                }

                if (isBuffering) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Buffering…",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                seekIndicator?.let { label ->
                    Box(
                        modifier = Modifier
                            .align(
                                if (label.startsWith("-")) {
                                    Alignment.CenterStart
                                } else {
                                    Alignment.CenterEnd
                                }
                            )
                            .padding(horizontal = 20.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        Text(
                            label,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Visual mode toggle (artwork / vinyl / arc) as an artwork chip.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .clickable { visualMode = (visualMode + 1) % 3 }
                        .semantics {
                            contentDescription =
                                "Switch player visual: artwork, vinyl or arc carousel"
                        }
                        .padding(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.Album,
                        contentDescription = null,
                        tint = if (visualMode != 0) theme.primary else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            }

            Spacer(Modifier.height(24.dp))

            // Title / artist / like
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = theme.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        song.artist,
                        color = theme.textSecondary,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { onOpenArtist(song.artist) }
                    )
                }
                IconButton(onClick = onToggleLike, modifier = Modifier.size(48.dp)) {
                    Icon(
                        if (isLiked) Icons.Rounded.CheckCircle else Icons.Filled.Add,
                        contentDescription = if (isLiked) "Remove from Liked Songs" else "Add to Liked Songs",
                        tint = if (isLiked) theme.primary else theme.textPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            if (playbackStatus == PlaybackStatus.ERROR) {
                Spacer(Modifier.height(16.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(theme.cardBg)
                        .border(1.dp, Color(0xFFE22134), RoundedCornerShape(12.dp))
                        .padding(16.dp)
                ) {
                    Text(
                        playbackError ?: "Playback failed.",
                        color = theme.textPrimary,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(theme.primary)
                                .clickable { onRetry() }
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            Text(
                                "Retry",
                                color = Color.Black,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .border(1.dp, theme.textSecondary, RoundedCornerShape(20.dp))
                                .clickable { onNext() }
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            Text(
                                "Skip track",
                                color = theme.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Seek bar — slim professional slider (no tall Material thumb).
            SlimSlider(
                value = seekValue.coerceIn(0f, totalDuration.coerceAtLeast(1).toFloat()),
                valueRange = 0f..totalDuration.coerceAtLeast(1).toFloat(),
                onValueChange = {
                    isSeeking = true
                    seekValue = it
                },
                onValueChangeFinished = {
                    onSeek(seekValue.toInt())
                    isSeeking = false
                },
                activeColor = theme.primary,
                inactiveColor = theme.surface,
                thumbColor = theme.textPrimary,
                contentDescription = "Seek"
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    formatDuration(if (isSeeking) seekValue.toInt() else currentTime),
                    color = theme.textSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "-" + formatDuration(
                        (totalDuration -
                            (if (isSeeking) seekValue.toInt() else currentTime))
                            .coerceAtLeast(0)
                    ),
                    color = theme.textSecondary,
                    fontSize = 12.sp
                )
            }

            Spacer(Modifier.height(12.dp))

            // Transport controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = if (isShuffle) "Shuffle on" else "Shuffle off",
                            tint = if (isShuffle) theme.primary else theme.textSecondary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Box(
                        Modifier.size(4.dp).clip(CircleShape)
                            .background(if (isShuffle) theme.primary else Color.Transparent)
                    )
                }
                IconButton(onClick = onPrev, modifier = Modifier.size(56.dp)) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous track",
                        tint = theme.textPrimary,
                        modifier = Modifier.size(40.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable { onTogglePlay() }
                        .semantics { contentDescription = if (isPlaying) "Pause" else "Play" },
                    contentAlignment = Alignment.Center
                ) {
                    if (isBuffering) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp)
                        )
                    } else if (isPlaying) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(width = 6.dp, height = 26.dp).background(Color.Black))
                            Box(Modifier.size(width = 6.dp, height = 26.dp).background(Color.Black))
                        }
                    } else {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        tint = theme.textPrimary,
                        modifier = Modifier.size(40.dp)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = onToggleRepeat, modifier = Modifier.size(48.dp)) {
                        Icon(
                            if (repeatMode == 2) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = when (repeatMode) {
                                2 -> "Repeat one"
                                1 -> "Repeat all"
                                else -> "Repeat off"
                            },
                            tint = if (repeatMode == 0) theme.textSecondary else theme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Box(
                        Modifier.size(4.dp).clip(CircleShape)
                            .background(if (repeatMode != 0) theme.primary else Color.Transparent)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // Sage Tools: every secondary control (share, sleep timer,
            // equalizer, speed, A-B loop, queue, volume, background) lives
            // behind this one button, so the player itself stays clean.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(theme.cardBg.copy(alpha = 0.92f))
                        .border(1.dp, theme.surface, RoundedCornerShape(24.dp))
                        .clickable { showTools = true }
                        .semantics {
                            contentDescription =
                                "Open Sage Tools: share, sleep timer, equalizer, " +
                                    "speed, A-B loop, queue, volume and background"
                        }
                        .padding(horizontal = 22.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = theme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        "Sage Tools",
                        color = theme.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (queue.isNotEmpty()) {
                        Spacer(Modifier.width(9.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(theme.primary)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "${queue.size} queued",
                                color = Color.Black,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (bridgeOwnerName != null) {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(theme.primary.copy(alpha = 0.16f))
                        .border(1.dp, theme.primary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Cast,
                        contentDescription = null,
                        tint = theme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Playing on $bridgeOwnerName",
                        color = theme.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "Bring back",
                        color = theme.primary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onBringBack() }
                            .semantics {
                                contentDescription = "Bring playback back to this phone"
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            // About the artist card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(theme.cardBg)
                    .padding(16.dp)
            ) {
                Text(
                    "About the artist",
                    color = theme.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Artwork(song = song, size = 56.dp, corner = 28.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            song.artist,
                            color = theme.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { onOpenArtist(song.artist) }
                        )
                        Text(
                            if (song.album.isNotBlank()) song.album else "Artist on MuZik",
                            color = theme.textSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .border(
                                width = 1.dp,
                                color = if (isFollowingArtist) theme.primary else theme.textSecondary,
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable { onToggleFollowArtist() }
                            .padding(horizontal = 16.dp, vertical = 13.dp)
                    ) {
                        Text(
                            if (isFollowingArtist) "Following" else "Follow",
                            color = if (isFollowingArtist) theme.primary else theme.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Credits card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(theme.cardBg)
                    .padding(16.dp)
            ) {
                Text("Credits", color = theme.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text(song.title, color = theme.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Main artist · ${song.artist}", color = theme.textSecondary, fontSize = 13.sp)
                if (song.album.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(song.album, color = theme.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Album", color = theme.textSecondary, fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(32.dp))
        }

        if (showTools) {
            BottomSheetOverlay(onDismiss = { showTools = false }) {
                SageToolsSheet(
                    song = song,
                    queueSize = queue.size,
                    volume = volume,
                    playbackSpeed = playbackSpeed,
                    abLoopStart = abLoopStart,
                    abLoopEnd = abLoopEnd,
                    downloadState = downloadState,
                    backgroundMode = backgroundMode,
                    recentlyPlayed = recentlyPlayed,
                    queue = queue,
                    onShare = { showTools = false; onShare() },
                    onOpenSleepTimer = { showTools = false; onOpenSleepTimer() },
                    onOpenEqualizer = { showTools = false; onOpenEqualizer() },
                    onOpenQueue = { showTools = false; showQueue = true },
                    onSetSpeed = onSetSpeed,
                    onCycleAbLoop = onCycleAbLoop,
                    onVolumeChange = onVolumeChange,
                    onBackgroundModeChange = { mode ->
                        backgroundMode = mode
                        PlaybackStore.saveBackgroundMode(context, mode)
                    },
                    bridgeStatus = bridgeStatus,
                    onOpenBridge = { showTools = false; onOpenBridge() },
                    onWatchOfficialVideo = {
                        // Official video opens in YouTube/browser, visible and
                        // user-started. MuZik never hides or backgrounds
                        // third-party video (that would break its rules).
                        showTools = false
                        if (isPlaying) onTogglePlay()
                        val q = android.net.Uri.encode("${song.title} ${song.artist} official video")
                        val intent = android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://www.youtube.com/results?search_query=$q")
                        )
                        runCatching { context.startActivity(intent) }
                    }
                )
            }
        }

        if (showQueue) {
            BottomSheetOverlay(onDismiss = { showQueue = false }) {
                QueueSheetContent(
                    currentSong = song,
                    queue = queue,
                    onPlayQueueItem = {
                        onPlayQueueItem(it)
                        showQueue = false
                    },
                    onRemoveQueueItem = onRemoveQueueItem,
                    onMoveQueueItem = onMoveQueueItem,
                    onClearQueue = onClearQueue
                )
            }
        }
    }
}

@Composable
private fun QueueSheetContent(
    currentSong: Song,
    queue: List<Song>,
    onPlayQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onClearQueue: () -> Unit
) {
    val theme = LocalPlayerTheme.current
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Queue",
                color = theme.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (queue.isNotEmpty()) {
                Text(
                    "Clear",
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onClearQueue() }
                        .padding(8.dp)
                )
            }
        }
        Text(
            "Now playing",
            color = theme.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(song = currentSong, size = 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    currentSong.title,
                    color = theme.primary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    currentSong.artist,
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            "Next up",
            color = theme.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        if (queue.isEmpty()) {
            Text(
                "Your queue is empty. Add songs with “Add to queue” from any song menu.",
                color = theme.textSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
        } else {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                itemsIndexed(queue) { index, queued ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayQueueItem(index) }
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Artwork(song = queued, size = 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                queued.title,
                                color = theme.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                queued.artist,
                                color = theme.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { if (index > 0) onMoveQueueItem(index, index - 1) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Move ${queued.title} up in queue",
                                tint = theme.textSecondary
                            )
                        }
                        IconButton(
                            onClick = { if (index < queue.lastIndex) onMoveQueueItem(index, index + 1) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Move ${queued.title} down in queue",
                                tint = theme.textSecondary
                            )
                        }
                        IconButton(
                            onClick = { onRemoveQueueItem(index) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Remove ${queued.title} from queue",
                                tint = theme.textSecondary
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

// ---------------------------------------------------------------------------
// Sage Tools sheet: every secondary control behind one button (v1.2).
// ---------------------------------------------------------------------------

@Composable
private fun SageToolsSheet(
    song: Song,
    queueSize: Int,
    volume: Float,
    playbackSpeed: Float,
    abLoopStart: Int?,
    abLoopEnd: Int?,
    downloadState: String?,
    backgroundMode: String,
    recentlyPlayed: List<Song>,
    queue: List<Song>,
    onShare: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenQueue: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onCycleAbLoop: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onBackgroundModeChange: (String) -> Unit,
    bridgeStatus: String = "Off",
    onOpenBridge: () -> Unit = {},
    onWatchOfficialVideo: () -> Unit = {}
) {
    val theme = LocalPlayerTheme.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Sage Tools",
                    color = theme.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "${song.title} · ${song.artist}",
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        // Labelled tiles — no mystery icons.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolTile(
                icon = Icons.Rounded.Share,
                label = "Share",
                value = "Send song",
                modifier = Modifier.weight(1f),
                onClick = onShare
            )
            ToolTile(
                icon = Icons.Rounded.Bedtime,
                label = "Sleep timer",
                value = "Fade out",
                modifier = Modifier.weight(1f),
                onClick = onOpenSleepTimer
            )
            ToolTile(
                icon = Icons.Rounded.GraphicEq,
                label = "Equalizer",
                value = "DSP tuning",
                modifier = Modifier.weight(1f),
                onClick = onOpenEqualizer
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolTile(
                icon = null,
                iconText = when {
                    abLoopEnd != null -> "A-B"
                    abLoopStart != null -> "A-"
                    else -> "A-B"
                },
                label = "A-B loop",
                value = when {
                    abLoopEnd != null ->
                        "${formatDuration(abLoopStart ?: 0)}–${formatDuration(abLoopEnd)} · tap to clear"
                    abLoopStart != null ->
                        "Start ${formatDuration(abLoopStart)} · tap to set end"
                    else -> "Tap to set start"
                },
                active = abLoopStart != null,
                modifier = Modifier.weight(1f),
                onClick = onCycleAbLoop
            )
            ToolTile(
                icon = Icons.Rounded.QueueMusic,
                label = "Queue",
                value = if (queueSize == 0) "Empty" else "$queueSize up next",
                active = queueSize > 0,
                modifier = Modifier.weight(1f),
                onClick = onOpenQueue
            )
            // Download is a status, not a button: shown honestly.
            ToolTile(
                icon = null,
                iconText = null,
                label = "Download",
                value = downloadState ?: "Not downloaded",
                active = downloadState == "Downloaded",
                modifier = Modifier.weight(1f),
                onClick = null,
                downloadState = downloadState
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolTile(
                icon = Icons.Rounded.Cast,
                label = "Bridge Anywhere",
                value = bridgeStatus,
                active = bridgeStatus != "Off",
                modifier = Modifier.fillMaxWidth(),
                onClick = onOpenBridge
            )
        }

        Spacer(Modifier.height(22.dp))
        Text(
            "Playback speed",
            color = theme.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                val selected = playbackSpeed == speed
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) theme.primary else theme.surface)
                        .clickable { onSetSpeed(speed) }
                        .semantics { contentDescription = "Playback speed ${speed}x" }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${speed}x",
                        color = if (selected) Color.Black else theme.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        Text(
            "Volume",
            color = theme.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.VolumeUp,
                contentDescription = null,
                tint = theme.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            SlimSlider(
                value = volume,
                valueRange = 0f..1f,
                onValueChange = onVolumeChange,
                activeColor = theme.primary,
                inactiveColor = theme.surface,
                thumbColor = theme.textPrimary,
                contentDescription = "Volume",
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "${(volume * 100).toInt()}%",
                color = theme.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Wallpaper,
                contentDescription = null,
                tint = theme.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Living Canvas background",
                    color = theme.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (!song.canvasVideoUrl.isNullOrBlank()) {
                        "This track has a canvas video — it loops behind the player."
                    } else {
                        "No canvas video for this track yet — the artwork itself moves."
                    },
                    color = theme.textSecondary,
                    fontSize = 12.sp
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(theme.surface)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("LIVING" to "Living", "STILL" to "Still", "OFF" to "Off").forEach { (mode, label) ->
                val selected = backgroundMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (selected) theme.primary else Color.Transparent)
                        .clickable { onBackgroundModeChange(mode) }
                        .semantics { contentDescription = "Background $label" }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (selected) Color.Black else theme.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        ToolTile(
            icon = Icons.Rounded.PlayCircle,
            label = "Watch official video",
            value = "Opens YouTube · pauses MuZik",
            modifier = Modifier.fillMaxWidth(),
            onClick = onWatchOfficialVideo
        )

        Spacer(Modifier.height(22.dp))
        SageInsightCard(
            song = song,
            recentlyPlayed = recentlyPlayed,
            queue = queue,
            containerColor = theme.surface
        )
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun ToolTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    iconText: String? = null,
    active: Boolean = false,
    downloadState: String? = null,
    onClick: (() -> Unit)? = null
) {
    val theme = LocalPlayerTheme.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(theme.surface)
            .then(
                if (onClick != null) {
                    Modifier
                        .clickable { onClick() }
                        .semantics { contentDescription = "$label. $value" }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(
                    if (active) theme.primary.copy(alpha = 0.18f)
                    else theme.cardBg
                ),
            contentAlignment = Alignment.Center
        ) {
            when {
                icon != null -> Icon(
                    icon,
                    contentDescription = null,
                    tint = if (active) theme.primary else theme.textPrimary,
                    modifier = Modifier.size(23.dp)
                )
                iconText != null -> Text(
                    iconText,
                    color = if (active) theme.primary else theme.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                else -> DownloadBadge(downloadState)
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            label,
            color = theme.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            color = if (active) theme.primary else theme.textSecondary,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ---------------------------------------------------------------------------
// Sage Insight card (signature feature, real listening data only).
// ---------------------------------------------------------------------------

@Composable
private fun SageInsightCard(
    song: Song,
    recentlyPlayed: List<Song>,
    queue: List<Song>,
    containerColor: Color? = null
) {
    val theme = LocalPlayerTheme.current
    val context = LocalContext.current
    val insight = remember(song.id, queue.firstOrNull()?.id, recentlyPlayed.size) {
        SageInsightEngine.build(context, song, recentlyPlayed, queue)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor ?: theme.cardBg.copy(alpha = 0.94f))
            .border(1.dp, theme.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "SAGE INSIGHT",
                color = theme.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            insight.headline,
            color = theme.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        insight.lines.forEach { line ->
            Spacer(Modifier.height(7.dp))
            Row {
                Text("•  ", color = theme.primary, fontSize = 13.sp)
                Text(
                    line,
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Living Canvas background: real canvas video when a track has one,
// otherwise the artwork itself moves (Ken Burns + audio glow).
// ---------------------------------------------------------------------------

@Composable
private fun LivingCanvasBackground(
    song: Song,
    isPlaying: Boolean,
    mode: String
) {
    val theme = LocalPlayerTheme.current

    if (mode == "OFF") {
        // Calm static tint, exactly the v1.1 look.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            song.color.copy(alpha = if (theme.isDark) 0.55f else 0.25f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = 900f
                    )
                )
        )
        return
    }

    var videoFailed by remember(song.id) { mutableStateOf(false) }
    val canvasUrl = song.canvasVideoUrl?.takeIf { it.isNotBlank() }

    Box(modifier = Modifier.fillMaxSize()) {
        if (canvasUrl != null && !videoFailed) {
            CanvasVideoBackground(
                url = canvasUrl,
                isPlaying = isPlaying,
                onError = { videoFailed = true }
            )
        } else {
            LivingArtworkBackground(
                song = song,
                isPlaying = isPlaying,
                animate = mode == "LIVING"
            )
        }

        // Audio glow: subtle color pulse from the live waveform while playing.
        val waveform by AudioVisualizerHelper.waveform.collectAsState()
        val level = if (isPlaying && mode == "LIVING") {
            val rms = kotlin.math.sqrt(
                waveform.fold(0f) { acc, v -> acc + v * v } /
                    waveform.size.coerceAtLeast(1)
            )
            (rms * 2.2f).coerceIn(0f, 1f)
        } else {
            0f
        }
        val glow by animateFloatAsState(
            targetValue = level,
            animationSpec = tween(280),
            label = "canvasGlow"
        )
        if (glow > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            listOf(
                                song.color.copy(alpha = 0.10f + 0.22f * glow),
                                Color.Transparent
                            ),
                            radius = 1100f
                        )
                    )
            )
        }

        // Readability scrim: darker at the top (header) and bottom
        // (controls/cards), lighter through the artwork band.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            theme.background.copy(alpha = 0.52f),
                            theme.background.copy(alpha = 0.28f),
                            theme.background.copy(alpha = 0.62f),
                            theme.background.copy(alpha = 0.94f)
                        )
                    )
                )
        )
    }
}

@Composable
private fun LivingArtworkBackground(
    song: Song,
    isPlaying: Boolean,
    animate: Boolean
) {
    // Slow cinematic pan + zoom, seamless back-and-forth (~14s each way).
    // Freezes in place when paused; fully static in Still mode.
    val progress = remember(song.id) { Animatable(0f) }
    LaunchedEffect(song.id, isPlaying, animate) {
        if (isPlaying && animate) {
            while (true) {
                progress.animateTo(1f, tween(14_000, easing = LinearEasing))
                progress.animateTo(0f, tween(14_000, easing = LinearEasing))
            }
        }
    }
    val p = progress.value
    val scale = 1.22f + 0.16f * p

    if (!song.imageUrl.isNullOrEmpty()) {
        ArtworkImage(
            url = song.imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(42.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = -36f + 72f * p
                    translationY = 24f - 48f * p
                }
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(song.color, song.color.copy(alpha = 0.45f))
                    )
                )
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        )
    }
}

/**
 * Muted looping canvas video, center-cropped full-screen via TextureView
 * transform. Pauses with playback, releases on leave, and reports errors
 * so the caller can fall back to Living Artwork.
 */
@Composable
private fun CanvasVideoBackground(
    url: String,
    isPlaying: Boolean,
    onError: () -> Unit
) {
    val playingState = rememberUpdatedState(isPlaying)
    val errorState = rememberUpdatedState(onError)
    val playerHolder = remember(url) { arrayOfNulls<MediaPlayer>(1) }

    DisposableEffect(url) {
        onDispose {
            try {
                playerHolder[0]?.release()
            } catch (e: Exception) {
                // already released
            }
            playerHolder[0] = null
        }
    }
    LaunchedEffect(isPlaying, url) {
        val player = playerHolder[0] ?: return@LaunchedEffect
        try {
            if (isPlaying) {
                if (!player.isPlaying) player.start()
            } else if (player.isPlaying) {
                player.pause()
            }
        } catch (e: Exception) {
            // player not prepared yet; onPrepared applies the current state
        }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int
                    ) {
                        val player = MediaPlayer()
                        playerHolder[0] = player
                        try {
                            player.setSurface(Surface(surface))
                            player.setDataSource(url)
                            player.isLooping = true
                            player.setVolume(0f, 0f)
                            player.setOnVideoSizeChangedListener { _, videoW, videoH ->
                                applyCenterCrop(this@apply, videoW, videoH, width, height)
                            }
                            player.setOnPreparedListener { prepared ->
                                prepared.start()
                                if (!playingState.value) prepared.pause()
                            }
                            player.setOnErrorListener { _, _, _ ->
                                errorState.value()
                                true
                            }
                            player.prepareAsync()
                        } catch (e: Exception) {
                            errorState.value()
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int
                    ) = Unit

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        try {
                            playerHolder[0]?.release()
                        } catch (e: Exception) {
                            // already released
                        }
                        playerHolder[0] = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                }
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun applyCenterCrop(
    view: TextureView,
    videoWidth: Int,
    videoHeight: Int,
    viewWidth: Int,
    viewHeight: Int
) {
    if (videoWidth <= 0 || videoHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) return
    val scale = maxOf(
        viewWidth.toFloat() / videoWidth.toFloat(),
        viewHeight.toFloat() / videoHeight.toFloat()
    )
    val scaleX = videoWidth * scale / viewWidth
    val scaleY = videoHeight * scale / viewHeight
    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
    view.setTransform(matrix)
}
