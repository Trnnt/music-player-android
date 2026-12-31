package com.example.ui.player

import com.example.ui.components.ArtworkImage
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Song
import com.example.data.UserHabitTracker
import com.example.service.OnlineMusicService
import com.example.data.UserPlaylist
import com.example.ui.theme.LocalPlayerTheme

@Composable
fun PlayerLibraryScreen(
    playlists: List<UserPlaylist>,
    likedSongs: List<Song>,
    songs: List<Song>,
    downloadStates: Map<Int, String>,
    followedArtists: Set<String>,
    userInitial: String,
    actions: SongActions,
    onOpenProfile: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenLiked: () -> Unit,
    onOpenPlaylist: (UserPlaylist) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    var chip by remember { mutableStateOf("Playlists") }
    var searchOpen by remember { mutableStateOf(false) }
    var libraryQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf("Recents") }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var gridMode by remember { mutableStateOf(false) }

    val visiblePlaylists = remember(playlists, libraryQuery, sortMode) {
        val filtered = playlists.filter {
            libraryQuery.isBlank() || it.name.contains(libraryQuery, ignoreCase = true)
        }
        when (sortMode) {
            "Alphabetical" -> filtered.sortedBy { it.name.lowercase() }
            else -> filtered.sortedByDescending { it.createdAt }
        }
    }
    val downloadedSongs = remember(songs, downloadStates, libraryQuery) {
        songs.filter { song ->
            (downloadStates[song.id] == "Downloaded" ||
                song.contentUri?.startsWith("content://") == true) &&
                (libraryQuery.isBlank() ||
                    song.title.contains(libraryQuery, ignoreCase = true) ||
                    song.artist.contains(libraryQuery, ignoreCase = true))
        }
    }
    val artists = remember(songs, followedArtists, libraryQuery) {
        val fromSongs = songs.map { it.artist }.filter { it.isNotBlank() }
        (followedArtists.toList() + fromSongs).distinct()
            .filter { libraryQuery.isBlank() || it.contains(libraryQuery, ignoreCase = true) }
            .sortedWith(compareByDescending<String> { followedArtists.contains(it) }.thenBy { it.lowercase() })
    }
    val albums = remember(songs, libraryQuery) {
        songs.map { it.album }.filter { it.isNotBlank() }.distinct()
            .filter { libraryQuery.isBlank() || it.contains(libraryQuery, ignoreCase = true) }
            .sortedBy { it.lowercase() }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(theme.primary)
                            .clickable { onOpenProfile() }
                            .semantics { contentDescription = "Open profile and settings" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(userInitial, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Your Library",
                        color = theme.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { searchOpen = !searchOpen }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Search, contentDescription = "Search your library", tint = theme.textPrimary)
                    }
                    IconButton(onClick = onCreatePlaylist, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Add, contentDescription = "Create playlist", tint = theme.textPrimary)
                    }
                }
                FilterChips(
                    options = listOf("Playlists", "Artists", "Albums", "Downloaded"),
                    selected = chip,
                    onSelect = { chip = it }
                )
                if (searchOpen) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(theme.surface)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = theme.textSecondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (libraryQuery.isEmpty()) {
                                Text("Search in Your Library", color = theme.textSecondary, fontSize = 14.sp)
                            }
                            BasicTextField(
                                value = libraryQuery,
                                onValueChange = { libraryQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = theme.textPrimary, fontSize = 14.sp),
                                cursorBrush = SolidColor(theme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                            )
                        }
                        if (libraryQuery.isNotEmpty()) {
                            IconButton(onClick = { libraryQuery = "" }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear library search", tint = theme.textSecondary)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        Row(
                            modifier = Modifier
                                .clickable { sortMenuOpen = true }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Sort, contentDescription = null, tint = theme.textPrimary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(sortMode, color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            listOf("Recents", "Alphabetical").forEach { mode ->
                                DropdownMenuItem(
                                    text = { Text(mode) },
                                    onClick = {
                                        sortMode = mode
                                        sortMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { gridMode = !gridMode }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            if (gridMode) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = if (gridMode) "Switch to list view" else "Switch to grid view",
                            tint = theme.textPrimary
                        )
                    }
                }
            }
        }

        when (chip) {
            "Playlists" -> {
                item {
                    LibraryRow(
                        title = "Liked Songs",
                        subtitle = "Playlist · ${likedSongs.size} songs",
                        artwork = { LikedSongsArtwork(64.dp) },
                        onClick = onOpenLiked
                    )
                }
                if (gridMode) {
                    item {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            visiblePlaylists.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    pair.forEach { playlist ->
                                        MixCard(
                                            title = playlist.name,
                                            subtitle = "Playlist · ${playlist.songs.size} songs",
                                            color = playlist.songs.firstOrNull()?.color ?: Color(0xFF282828),
                                            imageUrl = playlist.coverUrl,
                                            onClick = { onOpenPlaylist(playlist) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    items(visiblePlaylists) { playlist ->
                        LibraryRow(
                            title = playlist.name,
                            subtitle = "Playlist · ${playlist.songs.size} songs",
                            artwork = { PlaylistArtwork(playlist, 64.dp) },
                            onClick = { onOpenPlaylist(playlist) }
                        )
                    }
                }
                if (visiblePlaylists.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.LibraryMusic,
                            title = "Create your first playlist",
                            subtitle = "Playlists you create will live here, just like Player.",
                            actionLabel = "Create playlist",
                            onAction = onCreatePlaylist
                        )
                    }
                }
            }
            "Artists" -> {
                items(artists, key = { "lib-artist-$it" }) { artist ->
                    LibraryRow(
                        title = artist,
                        subtitle = buildString {
                            append("Artist")
                            val count = songs.count { it.artist == artist }
                            if (count > 0) append(" · $count songs")
                            if (followedArtists.contains(artist)) append(" · Following")
                        },
                        artwork = { ArtistAvatar(name = artist, imageUrl = null, size = 64.dp) },
                        onClick = { onOpenArtist(artist) }
                    )
                }
                if (artists.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Person,
                            title = "No artists yet",
                            subtitle = "Artists from your library and searches will appear here."
                        )
                    }
                }
            }
            "Albums" -> {
                items(albums) { album ->
                    val albumSong = songs.firstOrNull { it.album == album }
                    LibraryRow(
                        title = album,
                        subtitle = "Album · ${albumSong?.artist ?: ""}",
                        artwork = {
                            if (albumSong != null) Artwork(albumSong, 64.dp)
                            else Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(theme.surface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Album, contentDescription = null, tint = theme.textSecondary)
                            }
                        },
                        onClick = { onOpenAlbum(album) }
                    )
                }
                if (albums.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Album,
                            title = "No albums yet",
                            subtitle = "Albums appear here when songs carry album metadata."
                        )
                    }
                }
            }
            else -> { // Downloaded
                item {
                    LibraryRow(
                        title = "Downloaded",
                        subtitle = "${downloadedSongs.size} songs on this device",
                        artwork = {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(theme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.Black, modifier = Modifier.size(30.dp))
                            }
                        },
                        onClick = {
                            if (downloadedSongs.isNotEmpty()) {
                                actions.onPlayContext(downloadedSongs, 0, false, "Downloaded")
                            }
                        }
                    )
                }
                val downloadedShared = sharedBannerIndexes(downloadedSongs)
                items(downloadedSongs.withIndex().toList(),
                    key = { (_, song) -> "dl-${song.id}-${song.title}" }) { (index, song) ->
                    SongRow(song = song, actions = actions, showArtwork = index !in downloadedShared)
                }
                if (downloadedSongs.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Download,
                            title = "No downloads yet",
                            subtitle = "Download songs from the menu and they will be saved on this device."
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(
    title: String,
    subtitle: String,
    artwork: @Composable () -> Unit,
    onClick: () -> Unit
) {
    val theme = LocalPlayerTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        artwork()
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = theme.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                color = theme.textSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Playlist / Liked Songs detail
// ---------------------------------------------------------------------------

@Composable
fun PlayerPlaylistScreen(
    title: String,
    subtitle: String,
    songs: List<Song>,
    isLikedPlaylist: Boolean,
    actions: SongActions,
    onBack: () -> Unit,
    onSongMenu: (Song) -> Unit,
    onDownloadAll: () -> Unit,
    onShare: () -> Unit,
    onMoreOptions: (() -> Unit)?,
    onAddSongs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    val headerColor = if (isLikedPlaylist) Color(0xFF5038A0)
    else songs.firstOrNull()?.color ?: Color(0xFF535353)
    val rowActions = remember(actions, onSongMenu) {
        SongActions(
            onPlay = { song ->
                val index = songs.indexOf(song)
                if (index >= 0) actions.onPlayContext(songs, index, false, title) else actions.onPlay(song)
            },
            onPlayContext = actions.onPlayContext,
            onMenu = onSongMenu,
            onToggleLike = actions.onToggleLike,
            isLiked = actions.isLiked,
            isActive = actions.isActive,
            isPlaying = actions.isPlaying,
            downloadState = actions.downloadState,
            onTogglePlay = actions.onTogglePlay
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(headerColor, theme.background)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isLikedPlaylist) {
                        LikedSongsArtwork(200.dp)
                    } else if (songs.isNotEmpty()) {
                        Artwork(songs.first(), 200.dp, corner = 6.dp)
                    } else {
                        Box(
                            modifier = Modifier
                                .size(200.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(theme.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = theme.textSecondary, modifier = Modifier.size(72.dp))
                        }
                    }
                }
                Text(
                    title,
                    color = theme.textPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(subtitle, color = theme.textSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDownloadAll, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Download, contentDescription = "Download playlist", tint = theme.textSecondary)
                    }
                    IconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share playlist", tint = theme.textSecondary)
                    }
                    if (onMoreOptions != null) {
                        IconButton(onClick = onMoreOptions, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options", tint = theme.textSecondary)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { if (songs.isNotEmpty()) actions.onPlayContext(songs, 0, true, title) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle play", tint = theme.primary, modifier = Modifier.size(28.dp))
                    }
                    GreenPlayButton(
                        isPlaying = actions.isPlaying && songs.any { actions.isActive(it) },
                        onClick = {
                            if (actions.isPlaying && songs.any { actions.isActive(it) }) {
                                actions.onTogglePlay()
                            } else if (songs.isNotEmpty()) {
                                actions.onPlayContext(songs, 0, false, title)
                            }
                        }
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        if (songs.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.LibraryMusic,
                    title = "Let's find something for your playlist",
                    subtitle = "Search for songs and add them here.",
                    actionLabel = "Add songs",
                    onAction = onAddSongs
                )
            }
        } else {
            val playlistShared = sharedBannerIndexes(songs)
            items(songs.withIndex().toList(),
                key = { (_, song) -> "pl-${song.id}-${song.title}" }) { (index, song) ->
                SongRow(song = song, actions = rowActions, showArtwork = index !in playlistShared)
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAddSongs() }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(theme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = theme.textPrimary)
                    }
                    Spacer(Modifier.width(14.dp))
                    Text("Add songs", color = theme.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Artist / Album detail
// ---------------------------------------------------------------------------

@Composable
fun PlayerArtistScreen(
    artist: String,
    songs: List<Song>,
    isFollowing: Boolean,
    /** "Artist" for real artists; "Playlist"/"Collection" otherwise. */
    kindLabel: String = "Artist",
    heroImageUrl: String? = null,
    actions: SongActions,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current

    // Full collection: everything already known locally, plus every song
    // the online catalog has for this artist (cached per session).
    var fetched by remember(artist) {
        mutableStateOf(OnlineMusicService.cachedArtistSongs(artist))
    }
    var isLoading by remember(artist) { mutableStateOf(fetched == null) }
    var retryKey by remember(artist) { mutableIntStateOf(0) }
    LaunchedEffect(artist, retryKey) {
        if (fetched == null) {
            isLoading = true
            fetched = OnlineMusicService.fetchArtistSongs(artist)
            isLoading = false
        }
    }
    val allSongs = remember(songs, fetched) {
        ((fetched ?: emptyList()) + songs)
            .distinctBy { it.title.lowercase() + "|" + it.artist.lowercase() }
    }
    val albums = remember(allSongs) {
        allSongs.groupBy { it.album }
            .filterKeys { it.isNotBlank() }
            .entries
            .sortedByDescending { it.value.size }
    }
    // Real Sage mood tag only when the catalog actually knows these tracks.
    val moodTag = remember(allSongs) {
        allSongs.map { UserHabitTracker.getSongCategory(it) }
            .filter { it != "General" }
            .groupingBy { it }.eachCount()
            .maxByOrNull { it.value }
            ?.takeIf { it.value >= 2 }
            ?.key
    }
    val heroSong = allSongs.firstOrNull { !it.imageUrl.isNullOrEmpty() }
        ?: allSongs.firstOrNull()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            // Full-bleed hero with slow Living motion (reference: Apple /
            // Player / YouTube Music artist pages, MuZik-adapted).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(fallbackColor(artist), theme.background)
                        )
                    )
            ) {
                // Distinct artist identity — never a song/album banner
                // stretched as a fake artist photo.
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 72.dp)
                ) {
                    if (kindLabel == "Artist") {
                        ArtistAvatar(name = artist, imageUrl = heroImageUrl, size = 132.dp)
                    } else if (!heroImageUrl.isNullOrEmpty()) {
                        Box(
                            modifier = Modifier.size(132.dp)
                                .clip(RoundedCornerShape(10.dp))
                        ) {
                            com.example.ui.components.ArtworkImage(
                                url = heroImageUrl,
                                contentDescription = "Artwork for $artist",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                targetPx = 500
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier.size(132.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(theme.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.LibraryMusic,
                                contentDescription = null,
                                tint = theme.textSecondary,
                                modifier = Modifier.size(56.dp)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.35f),
                                    Color.Transparent,
                                    theme.background.copy(alpha = 0.55f),
                                    theme.background
                                )
                            )
                        )
                )
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(8.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(
                        Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 18.dp)
                ) {
                    Text(
                        artist,
                        color = theme.textPrimary,
                        fontSize = 40.sp,
                        lineHeight = 46.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        buildString {
                            append(kindLabel)
                            if (allSongs.isNotEmpty()) {
                                append(" · ${allSongs.size} songs in MuZik")
                            }
                            if (kindLabel == "Artist" && albums.isNotEmpty()) {
                                append(" · ${albums.size} albums")
                            }
                            if (moodTag != null) append(" · $moodTag mood")
                        },
                        color = theme.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (kindLabel == "Artist") Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .border(
                            width = 1.dp,
                            color = if (isFollowing) theme.primary else theme.textSecondary,
                            shape = RoundedCornerShape(20.dp)
                        )
                        .clickable { onToggleFollow() }
                        .semantics {
                            contentDescription =
                                if (isFollowing) "Following $artist" else "Follow $artist"
                        }
                        .padding(horizontal = 20.dp, vertical = 13.dp)
                ) {
                    Text(
                        if (isFollowing) "Following" else "Follow",
                        color = if (isFollowing) theme.primary else theme.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = {
                        if (allSongs.isNotEmpty()) {
                            actions.onPlayContext(allSongs, 0, true, artist)
                        }
                    },
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle play $artist",
                        tint = theme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
                GreenPlayButton(
                    isPlaying = actions.isPlaying && allSongs.any { actions.isActive(it) },
                    onClick = {
                        if (actions.isPlaying && allSongs.any { actions.isActive(it) }) {
                            actions.onTogglePlay()
                        } else if (allSongs.isNotEmpty()) {
                            actions.onPlayContext(allSongs, 0, false, artist)
                        }
                    }
                )
            }
        }

        if (isLoading && allSongs.isEmpty()) {
            item {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = theme.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Loading $artist's full collection…",
                        color = theme.textSecondary,
                        fontSize = 14.sp
                    )
                }
            }
        } else if (allSongs.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Person,
                    title = "No songs found for $artist",
                    subtitle = "Check your connection, or try searching the name again.",
                    actionLabel = "Retry",
                    onAction = {
                        fetched = null
                        retryKey++
                    }
                )
            }
        } else {
            if (isLoading) {
                item {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = theme.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Finding more songs…",
                            color = theme.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                SectionTitle("Popular")
                Spacer(Modifier.height(8.dp))
            }
            val popularShared = sharedBannerIndexes(allSongs.take(10))
            itemsIndexed(allSongs.take(10), key = { _, song -> "pop-${song.id}-${song.title}" }) { index, song ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${index + 1}",
                        color = theme.textSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 16.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        SongRow(
                            song = song,
                            actions = actions,
                            showArtwork = index !in popularShared,
                            onClick = {
                                actions.onPlayContext(
                                    allSongs, allSongs.indexOf(song), false, artist
                                )
                            }
                        )
                    }
                }
            }
            if (albums.isNotEmpty()) {
                item {
                    Column {
                        Spacer(Modifier.height(20.dp))
                        SectionTitle("Albums")
                        Spacer(Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(albums) { (album, albumSongs) ->
                                MixCard(
                                    title = album,
                                    subtitle = "Album · ${albumSongs.size} songs",
                                    color = albumSongs.first().color,
                                    imageUrl = albumSongs.first().imageUrl,
                                    onClick = { onOpenAlbum(album) }
                                )
                            }
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(20.dp))
                SectionTitle("All songs")
                Spacer(Modifier.height(8.dp))
            }
            val allShared = sharedBannerIndexes(allSongs)
            items(allSongs.withIndex().toList(),
                key = { (_, song) -> "all-${song.id}-${song.title}" }) { (index, song) ->
                SongRow(
                    song = song,
                    actions = actions,
                    showArtwork = index !in allShared,
                    onClick = {
                        actions.onPlayContext(allSongs, index, false, artist)
                    }
                )
            }
        }
    }
}

@Composable
fun PlayerAlbumScreen(
    album: String,
    songs: List<Song>,
    actions: SongActions,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    val artist = songs.firstOrNull()?.artist ?: "Unknown Artist"
    val totalSeconds = songs.sumOf { it.duration }
    val heroSong = songs.firstOrNull { !it.imageUrl.isNullOrEmpty() }
        ?: songs.firstOrNull()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            // Hero treatment matching the artist page.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .background(heroSong?.color ?: Color(0xFF535353))
            ) {
                if (heroSong != null && !heroSong.imageUrl.isNullOrEmpty()) {
                    ArtworkImage(
                        url = heroSong.imageUrl,
                        contentDescription = "$album artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(18.dp)
                            .graphicsLayer {
                                scaleX = 1.25f
                                scaleY = 1.25f
                            }
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.35f),
                                    theme.background.copy(alpha = 0.45f),
                                    theme.background
                                )
                            )
                        )
                )
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(8.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(
                        Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    if (heroSong != null) {
                        Artwork(heroSong, 120.dp, corner = 8.dp)
                        Spacer(Modifier.height(14.dp))
                    }
                    Text(
                        album,
                        color = theme.textPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .clickable { onOpenArtist(artist) }
                            .semantics { contentDescription = "Open artist $artist" },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (heroSong != null) Artwork(heroSong, 26.dp, corner = 13.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            artist,
                            color = theme.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Album · ${songs.size} songs · ${totalSeconds / 60} min",
                        color = theme.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = {
                        if (songs.isNotEmpty()) actions.onPlayContext(songs, 0, true, album)
                    },
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle play album",
                        tint = theme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
                GreenPlayButton(
                    isPlaying = actions.isPlaying && songs.any { actions.isActive(it) },
                    onClick = {
                        if (actions.isPlaying && songs.any { actions.isActive(it) }) {
                            actions.onTogglePlay()
                        } else if (songs.isNotEmpty()) {
                            actions.onPlayContext(songs, 0, false, album)
                        }
                    }
                )
            }
        }
        val albumShared = sharedBannerIndexes(songs)
        itemsIndexed(songs, key = { _, song -> "album-${song.id}-${song.title}" }) { index, song ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${index + 1}",
                    color = theme.textSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 16.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    SongRow(
                        song = song,
                        actions = actions,
                        showArtwork = index !in albumShared,
                        onClick = {
                            actions.onPlayContext(songs, index, false, album)
                        }
                    )
                }
            }
        }
        if (songs.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Album,
                    title = "No songs in this album",
                    subtitle = "Open the artist page to load their full collection first."
                )
            }
        }
    }
}


// Profile / Settings lives in PlayerSettings.kt (v1.9.0 redesign).
