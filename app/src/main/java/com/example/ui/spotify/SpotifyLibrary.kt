package com.example.ui.spotify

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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.UserPlaylist
import com.example.ui.theme.LocalPlayerTheme

@Composable
fun SpotifyLibraryScreen(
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
        contentPadding = PaddingValues(bottom = 24.dp),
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
                            subtitle = "Playlists you create will live here, just like Spotify.",
                            actionLabel = "Create playlist",
                            onAction = onCreatePlaylist
                        )
                    }
                }
            }
            "Artists" -> {
                items(artists) { artist ->
                    val artistSong = songs.firstOrNull { it.artist == artist }
                    LibraryRow(
                        title = artist,
                        subtitle = if (followedArtists.contains(artist)) "Artist · Following" else "Artist",
                        artwork = {
                            if (artistSong != null) {
                                Artwork(artistSong, 64.dp, corner = 32.dp)
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(theme.surface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = theme.textSecondary)
                                }
                            }
                        },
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
                items(downloadedSongs) { song ->
                    SongRow(song = song, actions = actions)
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
fun SpotifyPlaylistScreen(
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
        contentPadding = PaddingValues(bottom = 24.dp)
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
                                .background(Color(0xFF282828)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = Color(0xFFB3B3B3), modifier = Modifier.size(72.dp))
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
            items(songs) { song ->
                SongRow(song = song, actions = rowActions)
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
fun SpotifyArtistScreen(
    artist: String,
    songs: List<Song>,
    isFollowing: Boolean,
    actions: SongActions,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    val headerColor = songs.firstOrNull()?.color ?: Color(0xFF535353)
    val albums = songs.map { it.album }.filter { it.isNotBlank() }.distinct()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(headerColor, theme.background)))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                if (songs.isNotEmpty()) {
                    Box(modifier = Modifier.padding(vertical = 12.dp)) {
                        Artwork(songs.first(), 160.dp, corner = 80.dp)
                    }
                }
                Text(artist, color = theme.textPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "${songs.size} songs available in MuZik",
                    color = theme.textSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .border(
                                width = 1.dp,
                                color = if (isFollowing) theme.primary else theme.textSecondary,
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable { onToggleFollow() }
                            .padding(horizontal = 18.dp, vertical = 13.dp)
                    ) {
                        Text(
                            if (isFollowing) "Following" else "Follow",
                            color = if (isFollowing) theme.primary else theme.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { if (songs.isNotEmpty()) actions.onPlayContext(songs, 0, true, artist) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle play artist", tint = theme.primary, modifier = Modifier.size(28.dp))
                    }
                    GreenPlayButton(
                        isPlaying = actions.isPlaying && songs.any { actions.isActive(it) },
                        onClick = {
                            if (actions.isPlaying && songs.any { actions.isActive(it) }) {
                                actions.onTogglePlay()
                            } else if (songs.isNotEmpty()) {
                                actions.onPlayContext(songs, 0, false, artist)
                            }
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        item { SectionTitle("Popular") }
        items(songs.take(10)) { song ->
            SongRow(
                song = song,
                actions = actions,
                onClick = {
                    val index = songs.indexOf(song)
                    if (index >= 0) actions.onPlayContext(songs, index, false, artist)
                }
            )
        }
        if (songs.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Person,
                    title = "No songs found",
                    subtitle = "Search for $artist to stream their music."
                )
            }
        }
        if (albums.isNotEmpty()) {
            item {
                Column {
                    Spacer(Modifier.height(12.dp))
                    SectionTitle("Albums")
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(albums) { album ->
                            val albumSong = songs.firstOrNull { it.album == album }
                            MixCard(
                                title = album,
                                subtitle = "Album · $artist",
                                color = albumSong?.color ?: Color(0xFF282828),
                                imageUrl = albumSong?.imageUrl,
                                onClick = { onOpenAlbum(album) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpotifyAlbumScreen(
    album: String,
    songs: List<Song>,
    actions: SongActions,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    val artist = songs.firstOrNull()?.artist ?: "Unknown Artist"
    val headerColor = songs.firstOrNull()?.color ?: Color(0xFF535353)
    val totalSeconds = songs.sumOf { it.duration }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(headerColor, theme.background)))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                if (songs.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(vertical = 16.dp)
                    ) {
                        Artwork(songs.first(), 200.dp, corner = 6.dp)
                    }
                }
                Text(album, color = theme.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.clickable { onOpenArtist(artist) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (songs.isNotEmpty()) Artwork(songs.first(), 28.dp, corner = 14.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(artist, color = theme.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Album · ${songs.size} songs · ${totalSeconds / 60} min",
                    color = theme.textSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { if (songs.isNotEmpty()) actions.onPlayContext(songs, 0, true, album) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle play album", tint = theme.primary, modifier = Modifier.size(28.dp))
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
                Spacer(Modifier.height(12.dp))
            }
        }
        items(songs) { song ->
            SongRow(
                song = song,
                actions = actions,
                subtitle = artist,
                onClick = {
                    val index = songs.indexOf(song)
                    if (index >= 0) actions.onPlayContext(songs, index, false, album)
                }
            )
        }
        if (songs.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Album,
                    title = "No songs in this album",
                    subtitle = "Album tracks will appear here when available."
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Profile / Settings
// ---------------------------------------------------------------------------

@Composable
fun SpotifyProfileScreen(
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
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = theme.textPrimary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(theme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            (userEmail?.firstOrNull()?.uppercase() ?: "N"),
                            color = Color.Black,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(
                            userEmail ?: "MuZik listener",
                            color = theme.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Great Sage Audio · Free plan",
                            color = theme.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    ProfileStat(likedCount.toString(), "Liked songs")
                    ProfileStat(playlistCount.toString(), "Playlists")
                    ProfileStat(recentlyPlayedCount.toString(), "Recently played")
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    listeningSummary,
                    color = theme.textSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(20.dp))
                Text(
                    "Settings",
                    color = theme.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        item {
            MenuItemRow(
                icon = Icons.Rounded.CloudSync,
                label = "Account & cloud sync — $firebaseStatus",
                onClick = onOpenFirebase
            )
        }
        item {
            MenuItemRow(
                icon = Icons.Rounded.Palette,
                label = "Theme — $themeName",
                onClick = onOpenTheme
            )
        }
        item {
            MenuItemRow(
                icon = Icons.Rounded.GraphicEq,
                label = "Equalizer & audio effects",
                onClick = onOpenEqualizer
            )
        }
        item {
            MenuItemRow(
                icon = Icons.Rounded.Bedtime,
                label = if (sleepTimerRemainingSeconds > 0) {
                    "Sleep timer — ${formatDuration(sleepTimerRemainingSeconds)} left"
                } else {
                    "Sleep timer"
                },
                onClick = onOpenSleepTimer
            )
        }
        item {
            MenuItemRow(
                icon = Icons.Rounded.Mic,
                label = "Voice assistant",
                onClick = onOpenVoice
            )
        }
        item {
            MenuItemRow(
                icon = Icons.Rounded.AutoAwesome,
                label = "Great Sage analyzer",
                onClick = onOpenGreatSage
            )
        }
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(
                    "Online streaming quality",
                    color = theme.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Applies to online songs from the next track you play. " +
                        "Higher quality uses more data.",
                    color = theme.textSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(96 to "Data saver · 96k", 160 to "Normal · 160k", 320 to "High · 320k")
                        .forEach { (kbps, label) ->
                            val selected = streamQualityKbps == kbps
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(
                                        if (selected) theme.primary else theme.surface
                                    )
                                    .clickable { onSetStreamQuality(kbps) }
                                    .semantics {
                                        contentDescription = "Streaming quality $label"
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    label,
                                    color = if (selected) Color.Black else theme.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                }
            }
        }
        item {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = theme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "MuZik by Nishant · Spotify-style experience, your own features",
                    color = theme.textSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun ProfileStat(value: String, label: String) {
    val theme = LocalPlayerTheme.current
    Column {
        Text(value, color = theme.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(label, color = theme.textSecondary, fontSize = 12.sp)
    }
}
