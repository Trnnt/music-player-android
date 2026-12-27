package com.example.ui.spotify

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
import androidx.compose.material.icons.rounded.Bedtime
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PlaybackStatus
import com.example.data.Song
import com.example.ui.components.ArcCarousel
import com.example.ui.components.VinylRecord
import com.example.ui.theme.LocalPlayerTheme

enum class SpotifyTab { Home, Search, Library }

@Composable
fun SpotifyBottomNav(
    selected: SpotifyTab,
    onSelect: (SpotifyTab) -> Unit,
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
            selected = selected == SpotifyTab.Home,
            onClick = { onSelect(SpotifyTab.Home) },
            modifier = Modifier.weight(1f)
        )
        NavItem(
            icon = Icons.Filled.Search,
            label = "Search",
            selected = selected == SpotifyTab.Search,
            onClick = { onSelect(SpotifyTab.Search) },
            modifier = Modifier.weight(1f)
        )
        NavItem(
            icon = Icons.Rounded.LibraryMusic,
            label = "Your Library",
            selected = selected == SpotifyTab.Library,
            onClick = { onSelect(SpotifyTab.Library) },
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
fun SpotifyMiniPlayer(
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
fun SpotifyNowPlaying(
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
    allSongs: List<Song> = emptyList(),
    activeIndex: Int = -1,
    onArcSelect: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    var showQueue by remember { mutableStateOf(false) }
    var visualMode by remember { mutableStateOf(0) } // 0 artwork, 1 vinyl, 2 arc carousel
    var speedMenuOpen by remember { mutableStateOf(false) }
    var seekValue by remember(song.id) { mutableFloatStateOf(currentTime.toFloat()) }
    var isSeeking by remember { mutableStateOf(false) }
    if (!isSeeking) seekValue = currentTime.toFloat()

    var artworkDragX by remember { mutableFloatStateOf(0f) }
    var artworkDragY by remember { mutableFloatStateOf(0f) }
    var seekIndicator by remember { mutableStateOf<String?>(null) }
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
        // Album tint gradient, composited over the solid background above so
        // the screen behind can never bleed through (the reported bug).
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
                        fontSize = 10.sp,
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 300.dp, max = 380.dp)
                    .pointerInput(song.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { artworkDragX = 0f },
                            onDragEnd = {
                                when {
                                    artworkDragX < -140f -> onNext()
                                    artworkDragX > 140f -> onPrev()
                                }
                            },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                artworkDragX += amount
                            }
                        )
                    }
                    .pointerInput(song.id) {
                        detectVerticalDragGestures(
                            onDragStart = { artworkDragY = 0f },
                            onDragEnd = {
                                if (artworkDragY > 160f) onMinimize()
                            },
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
                        translationX = artworkDragX * 0.25f
                    },
                contentAlignment = Alignment.Center
            ) {
                if (visualMode == 2 && allSongs.isNotEmpty()) {
                    // Original MuZik arc carousel identity, kept as an alternate visual.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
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
                            .fillMaxWidth()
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
                    Artwork(song = song, size = 340.dp, corner = 12.dp, fillWidth = true)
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
                    if (isShuffle) {
                        Box(Modifier.size(4.dp).clip(CircleShape).background(theme.primary))
                    }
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
                    if (repeatMode != 0) {
                        Box(Modifier.size(4.dp).clip(CircleShape).background(theme.primary))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Secondary actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share song", tint = theme.textSecondary)
                }
                IconButton(onClick = onOpenSleepTimer, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Bedtime, contentDescription = "Sleep timer", tint = theme.textSecondary)
                }
                IconButton(onClick = onOpenEqualizer, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = "Equalizer", tint = theme.textSecondary)
                }
                Box {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clickable { speedMenuOpen = true }
                            .semantics { contentDescription = "Playback speed" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${playbackSpeed}x",
                            color = if (playbackSpeed != 1.0f) theme.primary else theme.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    DropdownMenu(expanded = speedMenuOpen, onDismissRequest = { speedMenuOpen = false }) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            DropdownMenuItem(
                                text = { Text("${speed}x") },
                                onClick = {
                                    onSetSpeed(speed)
                                    speedMenuOpen = false
                                }
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clickable { onCycleAbLoop() }
                        .semantics {
                            contentDescription = when {
                                abLoopEnd != null ->
                                    "A-B loop on, ${formatDuration(abLoopStart ?: 0)} to " +
                                        "${formatDuration(abLoopEnd)}; tap to clear"
                                abLoopStart != null ->
                                    "A-B loop start set at ${formatDuration(abLoopStart)}; " +
                                        "tap to set the end point"
                                else -> "Set A-B loop start point"
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when {
                            abLoopEnd != null -> "A-B"
                            abLoopStart != null -> "A-"
                            else -> "A-B"
                        },
                        color = if (abLoopStart != null) theme.primary
                        else theme.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = { showQueue = true }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Rounded.QueueMusic,
                        contentDescription = "Open queue, ${queue.size} songs up next",
                        tint = if (queue.isNotEmpty()) theme.primary else theme.textSecondary
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Volume — subtle slim control (system volume still works too).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Icon(
                    Icons.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                SlimSlider(
                    value = volume,
                    valueRange = 0f..1f,
                    onValueChange = onVolumeChange,
                    activeColor = theme.textSecondary,
                    inactiveColor = theme.surface,
                    thumbColor = theme.textSecondary,
                    contentDescription = "Volume",
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                DownloadBadge(downloadState)
            }

            Spacer(Modifier.height(20.dp))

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
