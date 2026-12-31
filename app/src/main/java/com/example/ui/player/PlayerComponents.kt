package com.example.ui.player

import com.example.ui.components.ArtworkImage
import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Song
import com.example.data.UserPlaylist
import com.example.ui.theme.LocalPlayerTheme
import java.util.Calendar

/** Callbacks shared by every Modern screen so song rows behave
 *  identically on Home, Search, Library, playlist and artist pages. */
class SongActions(
    val onPlay: (Song) -> Unit,
    val onPlayContext: (List<Song>, Int, Boolean, String) -> Unit,
    val onMenu: (Song) -> Unit,
    val onToggleLike: (Song) -> Unit,
    val isLiked: (Song) -> Boolean,
    val isActive: (Song) -> Boolean,
    val isPlaying: Boolean,
    val downloadState: (Song) -> String?,
    val onTogglePlay: () -> Unit = {}
)

fun formatDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return "${safe / 60}:${(safe % 60).toString().padStart(2, '0')}"
}

fun greetingForNow(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..21 -> "Good evening"
    else -> "Good night"
}

/** Distinct fallback palette: every song/artist gets its own colour. */
val FallbackPalette = listOf(
    Color(0xFF1DB954), Color(0xFF6C5B7B), Color(0xFFC0392B), Color(0xFF2471A3),
    Color(0xFFB7950B), Color(0xFF117A65), Color(0xFF7D3C98), Color(0xFFCA6F1E),
    Color(0xFF2E86C1), Color(0xFF229954), Color(0xFFA93226), Color(0xFF616A6B)
)

fun fallbackColor(name: String): Color =
    FallbackPalette[com.example.data.ArtworkPolicy.paletteIndex(name, FallbackPalette.size)]

/** Indexes in [songs] whose banner already appeared — render initials. */
fun sharedBannerIndexes(songs: List<Song>): Set<Int> =
    com.example.data.ArtworkPolicy.sharedBannerIndexes(songs.map { it.imageUrl })

@Composable
fun Artwork(
    song: Song,
    size: Dp,
    corner: Dp = 4.dp,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
    showImage: Boolean = true
) {
    val base = fallbackColor(song.title + song.artist)
    Box(
        modifier = modifier
            .then(
                if (fillWidth) Modifier.fillMaxWidth().aspectRatio(1f)
                else Modifier.size(size)
            )
            .clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(listOf(base, base.copy(alpha = 0.45f)))),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = song.initials,
            color = Color.White,
            fontSize = (size.value / 3).sp,
            fontWeight = FontWeight.Bold
        )
        if (showImage && !song.imageUrl.isNullOrEmpty()) {
            ArtworkImage(
                url = song.imageUrl,
                contentDescription = "Artwork for ${song.title}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                targetPx = if (fillWidth || size > 100.dp) 500 else 150
            )
        }
    }
}

/**
 * Artist avatar: real artist photo when the API provides one, otherwise
 * a distinct initials disc in that artist's own colour. Never a song or
 * album banner (that was the same-gold-image-on-every-artist bug).
 */
@Composable
fun ArtistAvatar(name: String, imageUrl: String?, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    val base = fallbackColor(name)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(base, base.copy(alpha = 0.5f)))),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = com.example.data.ArtworkPolicy.initialsFor(name),
            color = Color.White,
            fontSize = (size.value / 2.6f).sp,
            fontWeight = FontWeight.Bold
        )
        if (!imageUrl.isNullOrEmpty()) {
            ArtworkImage(
                url = imageUrl,
                contentDescription = "Photo of $name",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                targetPx = 150
            )
        }
    }
}

@Composable
fun LikedSongsArtwork(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(4.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF450AF5), Color(0xFF8E8EE5), Color(0xFFC7E9D4))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Favorite,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size / 2)
        )
    }
}

@Composable
fun PlaylistArtwork(playlist: UserPlaylist, size: Dp, modifier: Modifier = Modifier) {
    val first = playlist.songs.firstOrNull()
    if (first != null) {
        Artwork(song = first, size = size, modifier = modifier)
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(4.dp))
                .background(LocalPlayerTheme.current.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = LocalPlayerTheme.current.textSecondary,
                modifier = Modifier.size(size / 2)
            )
        }
    }
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    val theme = LocalPlayerTheme.current
    Text(
        text = title,
        color = theme.textPrimary,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(horizontal = 16.dp)
    )
}

@Composable
fun FilterChips(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(options) { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isSelected) theme.primary else theme.surface)
                    .clickable { onSelect(option) }
                    .semantics { contentDescription = "Filter: $option" }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = option,
                    color = if (isSelected) {
                        if (theme.isDark) Color.Black else Color.White
                    } else theme.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/** Modern song row: artwork, title/artist, download state, overflow menu. */
@Composable
fun SongRow(
    song: Song,
    actions: SongActions,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** False when this row's banner already appeared in the list. */
    showArtwork: Boolean = true
) {
    val theme = LocalPlayerTheme.current
    val active = actions.isActive(song)
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                if (com.example.data.AppSettings.haptics(context)) {
                    haptics.performHapticFeedback(
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
                    )
                }
                if (onClick != null) onClick() else actions.onPlay(song)
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(song = song, size = 52.dp, showImage = showArtwork)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = if (active) theme.primary else theme.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (actions.downloadState(song)) {
                    "Downloaded" -> Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "Downloaded",
                        tint = theme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    "Downloading" -> CircularProgressIndicator(
                        color = theme.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                    else -> Unit
                }
                if (actions.downloadState(song) != null) Spacer(Modifier.width(4.dp))
                Text(
                    text = subtitle ?: song.artist,
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (active && actions.isPlaying) {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = "Now playing",
                tint = theme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        if (trailing != null) {
            trailing()
        } else {
            IconButton(onClick = { actions.onMenu(song) }, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "More options for ${song.title}",
                    tint = theme.textSecondary
                )
            }
        }
    }
}

/** Large horizontal card used for mixes / jump-back-in rows. */
@Composable
fun MixCard(
    title: String,
    subtitle: String,
    color: Color,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    Column(
        modifier = modifier
            .width(156.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(theme.cardBg)
            .clickable { onClick() }
            .padding(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.55f)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(44.dp)
            )
            if (!imageUrl.isNullOrEmpty()) {
                ArtworkImage(
                    url = imageUrl,
                    contentDescription = "Artwork for $title",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            color = theme.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = subtitle,
            color = theme.textSecondary,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val theme = LocalPlayerTheme.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = theme.textSecondary, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            color = theme.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Text(text = subtitle, color = theme.textSecondary, fontSize = 14.sp)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(theme.primary)
                    .clickable { onAction() }
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                Text(actionLabel, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

/** Bottom sheet overlay (scrim + rounded sheet) used for menus and the queue. */
@Composable
fun BottomSheetOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val theme = LocalPlayerTheme.current
    // Slide-up entrance; the sheet then follows a swipe-down on its handle.
    val offsetY = remember { Animatable(900f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { offsetY.animateTo(0f, tween(320)) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 720.dp)
                .graphicsLayer { translationY = offsetY.value + dragY.coerceAtLeast(0f) }
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(theme.panelBg)
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            // Drag handle: swipe down to dismiss (scrim tap also dismisses).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { dragY = 0f },
                            onDragEnd = {
                                if (dragY > 140f) onDismiss() else dragY = 0f
                            },
                            onDragCancel = { dragY = 0f },
                            onVerticalDrag = { change, amount ->
                                change.consume()
                                dragY += amount
                            }
                        )
                    }
                    .semantics { contentDescription = "Swipe down to close" },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(theme.textSecondary.copy(alpha = 0.5f))
                )
            }
            content()
        }
    }
}

@Composable
fun MenuItemRow(
    icon: ImageVector,
    label: String,
    tint: Color? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val theme = LocalPlayerTheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint ?: theme.textPrimary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            color = tint ?: theme.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun GreenPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp
) {
    val theme = LocalPlayerTheme.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(theme.primary)
            .clickable { onClick() }
            .semantics { contentDescription = if (isPlaying) "Pause" else "Play" },
        contentAlignment = Alignment.Center
    ) {
        if (isPlaying) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(width = 5.dp, height = 20.dp).background(Color.Black))
                Box(Modifier.size(width = 5.dp, height = 20.dp).background(Color.Black))
            }
        } else {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(size / 2)
            )
        }
    }
}

@Composable
fun DownloadBadge(state: String?) {
    val theme = LocalPlayerTheme.current
    when (state) {
        "Downloaded" -> Icon(
            Icons.Rounded.CheckCircle,
            contentDescription = "Downloaded",
            tint = theme.primary,
            modifier = Modifier.size(22.dp)
        )
        "Downloading" -> CircularProgressIndicator(
            color = theme.primary,
            strokeWidth = 2.dp,
            modifier = Modifier.size(22.dp)
        )
        else -> Icon(
            Icons.Rounded.Download,
            contentDescription = "Download",
            tint = theme.textSecondary,
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * Professional slim slider: 4dp track, 14dp round thumb, generous touch
 * target. Replaces the Material3 default slider, whose tall pill thumb and
 * thick track made Now Playing look broken in the user's screenshot.
 */
@Composable
fun SlimSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color = activeColor,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    fun valueAt(x: Float): Float =
        valueRange.start + (x / widthPx).coerceIn(0f, 1f) * span

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .semantics { this.contentDescription = contentDescription }
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(valueRange) {
                detectTapGestures { offset ->
                    onValueChange(valueAt(offset.x))
                    onValueChangeFinished()
                }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> onValueChange(valueAt(offset.x)) },
                    onDragEnd = { onValueChangeFinished() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        onValueChange(valueAt(change.position.x))
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(inactiveColor)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(activeColor)
        )
        // Thumb positioned by offset within the track so it stays a full
        // 14dp circle at 0% and 100% (the old fraction-width box clipped
        // it into a pill at the start, as in the user's screenshot).
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
        ) {
            val thumbTravel = (maxWidth - 14.dp).coerceAtLeast(0.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = thumbTravel * fraction)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }
    }
}
