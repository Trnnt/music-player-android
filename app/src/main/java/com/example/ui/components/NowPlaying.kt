package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Song
import com.example.data.AudioVisualizerHelper
import com.example.ui.theme.LocalPlayerTheme
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.VolumeMute
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Subject
import androidx.compose.animation.core.tween
import com.example.utils.LyricsParser

@Composable
fun NowPlaying(
    activeSong: Song,
    isPlaying: Boolean,
    currentTime: Int,
    totalDuration: Int,
    isFavorite: Boolean,
    isSingleLoop: Boolean,
    isShuffle: Boolean,
    volume: Float,
    onVolumeChange: (Float) -> Unit,
    onBackClick: () -> Unit,
    onMenuClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onPrevClick: () -> Unit,
    onNextClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onSingleLoopToggle: () -> Unit,
    onShuffleToggle: () -> Unit,
    onMinimize: () -> Unit,
    onSeek: (Int) -> Unit,
    downloadStates: Map<Int, String> = emptyMap(),
    onDownloadClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val themeColors = LocalPlayerTheme.current

    var isLyricsVisible by remember { mutableStateOf(false) }
    
    val mockLyrics = remember(activeSong) {
        val lrc = """
            [00:00.00] (Instrumental Intro)
            [00:05.00] Yeah... feeling the vibe
            [00:10.00] Every time I close my eyes
            [00:15.00] I can see the horizon shining
            [00:20.50] Dreams are calling out to me
            [00:25.00] Let the music set you free
            [00:30.00] (Chorus)
            [00:32.00] And we fly high!
            [00:35.00] Touching the stars in the night
            [00:40.00] Nothing can hold us down
            [00:45.00] We rule this town
            [00:50.00] (Guitar Solo)
            [01:05.00] Through the rain and the storm
            [01:10.00] The beat keeps us warm
            [01:15.00] (Chorus)
            [01:18.00] And we fly high!
            [01:23.00] Touching the stars in the night
            [01:28.00] Yeah, we rule this town...
            [01:35.00] (Fading out...)
        """.trimIndent()
        LyricsParser.parseLrc(lrc)
    }

    // Helper mm:ss timestamp formatter
    val fmt = { s: Int ->
        val mins = s / 60
        val secs = s % 60
        "$mins:${secs.toString().padStart(2, '0')}"
    }

    var dragAccumX by remember { mutableStateOf(0f) }
    var dragAccumY by remember { mutableStateOf(0f) }

    var isDraggingVolume by remember { mutableStateOf(false) }
    var dragVolumeAccumY by remember { mutableStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(themeColors.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            dragAccumX = 0f
                            dragAccumY = 0f
                        },
                        onDragEnd = {
                            if (kotlin.math.abs(dragAccumX) > kotlin.math.abs(dragAccumY)) {
                                // Horizontal Swipe priority
                                if (dragAccumX < -150f) {
                                    // Swipe left -> Skip to next track
                                    onNextClick()
                                } else if (dragAccumX > 150f) {
                                    // Swipe right -> Return to previous track
                                    onPrevClick()
                                }
                            } else {
                                // Vertical Swipe priority
                                if (dragAccumY > 100f) {
                                    onMinimize()
                                }
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragAccumX += dragAmount.x
                            dragAccumY += dragAmount.y
                        }
                    )
                }
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
        // SWIPE Visual handle hint
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 8.dp)
                .size(width = 36.dp, height = 4.dp)
                .background(Color(0xFFC0C0C0), RoundedCornerShape(2.dp))
        )

        // HEADER ROW
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Back button "<"
            Text(
                text = "‹",
                fontSize = 32.sp,
                fontWeight = FontWeight.Light,
                color = themeColors.textPrimary,
                modifier = Modifier
                    .clickable { onBackClick() }
                    .padding(horizontal = 8.dp)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                // Lyrics toggle
                Icon(
                    imageVector = Icons.Rounded.Subject,
                    contentDescription = "Toggle Lyrics",
                    tint = if (isLyricsVisible) themeColors.primary else themeColors.textSecondary,
                    modifier = Modifier
                        .size(28.dp)
                        .clickable { isLyricsVisible = !isLyricsVisible }
                        .padding(horizontal = 4.dp)
                )
                
                Spacer(modifier = Modifier.width(16.dp))

                // Three dot menu button "···"
                Text(
                    text = "···",
                    fontSize = 24.sp,
                    color = themeColors.textSecondary,
                    modifier = Modifier
                        .clickable { onMenuClick() }
                        .padding(horizontal = 8.dp)
                )
            }
        }

        // TURNTABLE CARD
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .shadow(
                    elevation = 12.dp,
                    shape = RoundedCornerShape(28.dp),
                    ambientColor = Color(0xFFAEAEC0).copy(alpha = 0.35f),
                    spotColor = Color(0xFFAEAEC0).copy(alpha = 0.35f)
                )
                .background(Color.White, RoundedCornerShape(28.dp))
        ) {
            androidx.compose.animation.Crossfade(
                targetState = isLyricsVisible,
                animationSpec = tween(500),
                modifier = Modifier.fillMaxSize()
            ) { showLyrics ->
                if (showLyrics) {
                    LyricsView(
                        lyrics = mockLyrics,
                        currentTimeSecs = currentTime,
                        onSeek = { onSeek(it) },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Nested vinyl disc with arm
                        VinylRecord(
                            initials = activeSong.initials,
                            isPlaying = isPlaying,
                            modifier = Modifier.align(Alignment.Center),
                            imageUrl = activeSong.imageUrl,
                            onDoubleTapHeart = {
                                if (!isFavorite) {
                                    onFavoriteToggle()
                                }
                            },
                            onScratch = { dragAmount ->
                                // Scratching logic: 1px drag = ~0.2 seconds
                                val deltaSeconds = dragAmount * 0.2f
                                val maxRange = totalDuration.coerceAtLeast(1)
                                val newTime = (currentTime + deltaSeconds).toInt().coerceIn(0, maxRange)
                                onSeek(newTime)
                            }
                        )
                    }
                }
            }
        }

        // METADATA SONG INFO
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = activeSong.formattedTitle,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = themeColors.textPrimary,
                fontFamily = FontFamily.SansSerif,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = activeSong.artist,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                color = themeColors.textSecondary,
                fontFamily = FontFamily.SansSerif,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // THE 4 ACTION BUTTONS (LIKE, SHUFFLE, REPEAT, DOWNLOAD)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Like (Favorite)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .shadow(elevation = 1.dp, shape = CircleShape)
                    .background(
                        color = if (isFavorite) Color(0xFFFFE8E8) else Color(0xFFF0F0F0),
                        shape = CircleShape
                    )
                    .clickable { onFavoriteToggle() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = "Toggle Like",
                    tint = if (isFavorite) Color(0xFFFF4444) else Color(0xFF666666),
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(24.dp))

            // Shuffle
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .shadow(elevation = 1.dp, shape = CircleShape)
                    .background(
                        color = if (isShuffle) Color(0xFFE8EEFF) else Color(0xFFF0F0F0),
                        shape = CircleShape
                    )
                    .clickable { onShuffleToggle() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Toggle Shuffle",
                    tint = if (isShuffle) Color(0xFF1A56DB) else Color(0xFF666666),
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(24.dp))

            // Repeat (Single Loop)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .shadow(elevation = 1.dp, shape = CircleShape)
                    .background(
                        color = if (isSingleLoop) Color(0xFFE8EEFF) else Color(0xFFF0F0F0),
                        shape = CircleShape
                    )
                    .clickable { onSingleLoopToggle() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Repeat,
                    contentDescription = "Toggle Repeat",
                    tint = if (isSingleLoop) Color(0xFF1A56DB) else Color(0xFF666666),
                    modifier = Modifier.size(20.dp)
                )
            }

            // Download (or Downloaded checkmark)
            val downloadState = downloadStates[activeSong.id]
            val isOnline = activeSong.contentUri?.startsWith("jiosaavn://") == true || activeSong.contentUri?.startsWith("http") == true
            
            Spacer(modifier = Modifier.width(24.dp))

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .shadow(elevation = 1.dp, shape = CircleShape)
                    .background(
                        color = when {
                            !isOnline || downloadState == "Downloaded" -> Color(0xFFE8F5E9)
                            downloadState == "Downloading" -> Color(0xFFFFF3E0)
                            else -> Color(0xFFF0F0F0)
                        },
                        shape = CircleShape
                    )
                    .clickable(enabled = isOnline && downloadState != "Downloading" && downloadState != "Downloaded") {
                        onDownloadClick()
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isOnline && downloadState == "Downloading") {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color(0xFFFF9800),
                        strokeWidth = 2.dp
                    )
                } else if (!isOnline || downloadState == "Downloaded") {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Downloaded to Device",
                        tint = Color(0xFF2E7D32),
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download Song",
                        tint = Color(0xFF666666),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // WAVEFORM VISUALIZER
        WaveformBars(
            isPlaying = isPlaying,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 20.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        // INTERACTIVE TIMESTAMP SEEK CONTROL AND COGNITIVE INVISIBLE GESTURE VOLUME PAD
        val currentTotalDuration by rememberUpdatedState(totalDuration)
        val currentCurrentTime by rememberUpdatedState(currentTime)
        val currentOnSeek by rememberUpdatedState(onSeek)

        var isDragging by remember { mutableStateOf(false) }
        var dragStartValue by remember { mutableStateOf(0f) }
        var accumulatedDrag by remember { mutableStateOf(0f) }

        val displayedTime = if (isDragging) {
            val deltaSeconds = accumulatedDrag * 0.2f // 10px swipe = 2s seek -> factor = 0.2
            val maxRange = currentTotalDuration.coerceAtLeast(1)
            (dragStartValue + deltaSeconds).toInt().coerceIn(0, maxRange)
        } else {
            currentTime
        }

        val currentVolume by rememberUpdatedState(volume)
        val currentOnVolumeChange by rememberUpdatedState(onVolumeChange)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            // Interactive Timestamp seek control in the center
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(min = 160.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isDragging) Color(0xFF6C63FF).copy(alpha = 0.12f) else Color.Transparent)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { _ ->
                                isDragging = true
                                dragStartValue = currentCurrentTime.toFloat()
                                accumulatedDrag = 0f
                            },
                            onDragEnd = {
                                val deltaSeconds = accumulatedDrag * 0.2f
                                val maxRange = currentTotalDuration.coerceAtLeast(1)
                                val finalTarget = (dragStartValue + deltaSeconds).toInt().coerceIn(0, maxRange)
                                currentOnSeek(finalTarget)
                                isDragging = false
                            },
                            onDragCancel = {
                                isDragging = false
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                accumulatedDrag += dragAmount
                            }
                        )
                    }
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${fmt(displayedTime)} / ${fmt(totalDuration)}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = if (isDragging) 17.sp else 15.sp,
                    color = if (isDragging) themeColors.primary else themeColors.textPrimary,
                    fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }

            // INVISIBLE volume gesture drag pad on the right (hidden, looks normal)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp)
                    .size(width = 80.dp, height = 70.dp)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                dragVolumeAccumY = 0f
                                isDraggingVolume = true
                            },
                            onDragEnd = {
                                isDraggingVolume = false
                            },
                            onDragCancel = {
                                isDraggingVolume = false
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragVolumeAccumY += dragAmount.y
                                // Drag up is negative y, dragging down is positive y
                                val sensitivity = 300f // scroll distance to cover total volume range
                                val deltaVal = -dragAmount.y / sensitivity
                                val targetVol = (currentVolume + deltaVal).coerceIn(0f, 1f)
                                currentOnVolumeChange(targetVol)
                            }
                        )
                    }
                    .background(Color.Transparent)
            )
        }

        // Volume slider is hidden to optimize screen space and reduce layout noise.
        // Users can easily adjust app/media volume via their physical device buttons.
        // VolumeSlider(
        //     volume = volume,
        //     onVolumeChange = onVolumeChange,
        //     modifier = Modifier.padding(top = 10.dp)
        // )

        // PLAYBACK CONTROL ROW
        PlayerControls(
            isPlaying = isPlaying,
            onPrevClick = onPrevClick,
            onPlayPauseClick = onPlayPauseClick,
            onNextClick = onNextClick,
            onRewind = {
                val newTime = (currentCurrentTime - 2).coerceAtLeast(0)
                currentOnSeek(newTime)
            },
            onFastForward = {
                val newTime = (currentCurrentTime + 2).coerceAtMost(currentTotalDuration.coerceAtLeast(1))
                currentOnSeek(newTime)
            },
            modifier = Modifier.padding(top = 28.dp, bottom = 24.dp)
        )
    }

    // High fidelity transient volume indicator HUD (transient overlay)
    if (isDraggingVolume) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .fillMaxWidth()
                    .shadow(16.dp, RoundedCornerShape(20.dp))
                    .background(
                        color = if (themeColors.isDark) Color(0xEE1E1E2E) else Color(0xEEFFFFFF),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = if (themeColors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val volumePct = (volume * 100).toInt()
                    val volumeIcon = when {
                        volume <= 0.01f -> Icons.Rounded.VolumeMute
                        volume < 0.5f -> Icons.Rounded.VolumeDown
                        else -> Icons.Rounded.VolumeUp
                    }
                    Icon(
                        imageVector = volumeIcon,
                        contentDescription = "VolumeHUD",
                        tint = themeColors.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    
                    // Elegantly styled linear volume bar
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .background(
                                color = if (themeColors.isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(4.dp)
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(volume.coerceIn(0f, 1f))
                                .background(
                                    color = themeColors.primary,
                                    shape = RoundedCornerShape(4.dp)
                                )
                        )
                    }

                    Text(
                        text = "$volumePct%",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = themeColors.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.widthIn(min = 38.dp),
                        textAlign = TextAlign.End
                    )
                }
            }
        }
    }
    }
}
