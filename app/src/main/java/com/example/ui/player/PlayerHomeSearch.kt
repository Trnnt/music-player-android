package com.example.ui.player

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ContinueEntry
import com.example.data.Song
import com.example.data.UserPlaylist
import com.example.service.MoodRecommendation
import com.example.ui.theme.LocalPlayerTheme

private fun parseColor(hex: String, fallback: Color): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (e: Exception) {
    fallback
}

@Composable
fun PlayerHomeScreen(
    songs: List<Song>,
    recentlyPlayed: List<Song>,
    continueListening: List<ContinueEntry> = emptyList(),
    onResume: (ContinueEntry) -> Unit = {},
    trendingSongs: List<Song> = emptyList(),
    isTrendingLoading: Boolean = false,
    onRefreshTrending: () -> Unit = {},
    likedSongs: List<Song>,
    playlists: List<UserPlaylist>,
    moodGreeting: String?,
    moodRecommendations: List<MoodRecommendation>,
    isMoodLoading: Boolean,
    permissionGranted: Boolean?,
    userInitial: String,
    actions: SongActions,
    onOpenProfile: () -> Unit,
    onOpenGreatSage: () -> Unit,
    onVoice: () -> Unit,
    onRefreshMood: () -> Unit,
    onMoodPlay: (MoodRecommendation) -> Unit,
    onOpenLiked: () -> Unit,
    onOpenPlaylist: (UserPlaylist) -> Unit,
    onGrantPermission: () -> Unit,
    bridgeStatus: String = "Off",
    onOpenBridge: () -> Unit = {},
    isLoggedIn: Boolean = false,
    onOpenLogin: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    var chip by remember { mutableStateOf("All") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = greetingForNow(),
                            color = theme.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = moodGreeting ?: "Great Sage Audio · MuZik",
                            color = theme.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onVoice, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Mic, contentDescription = "Voice search and commands", tint = theme.textPrimary)
                    }
                    IconButton(onClick = onOpenGreatSage, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "Great Sage analyzer", tint = theme.primary)
                    }
                }
                FilterChips(
                    options = listOf("All", "Music", "Mixes"),
                    selected = chip,
                    onSelect = { chip = it }
                )
            }
        }

        // Bridge Anywhere entry on Home — MuZik's differentiator must
        // not be buried in Profile/Sage Tools (Phase 3).
        if (!isLoggedIn) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(16.dp)).background(theme.surface)
                        .clickable { onOpenLogin() }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Login / Register", color = theme.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Sync likes & playlists. Guest mode works without account.", color = theme.textSecondary, fontSize = 12.sp)
                    }
                    Text("Sign in", color = theme.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(theme.cardBg)
                    .clickable { onOpenBridge() }
                    .semantics {
                        contentDescription =
                            "Open Bridge Anywhere, currently $bridgeStatus"
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(theme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Cast,
                        contentDescription = null,
                        tint = theme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Bridge Anywhere",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        "Play on your laptop, any network · $bridgeStatus",
                        color = theme.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
                Text(
                    "Open",
                    color = theme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }

        if (permissionGranted != true) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(theme.cardBg)
                        .clickable { onGrantPermission() }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Scan your device music library",
                            color = theme.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            "Grant audio permission to add local songs to MuZik",
                            color = theme.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                    Text("Grant", color = theme.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }

        // Continue Listening — real resume positions, persisted across restarts.
        if (continueListening.isNotEmpty() && chip == "All") {
            item {
                Column {
                    SectionTitle("Continue listening")
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(continueListening) { entry ->
                            Column(
                                modifier = Modifier
                                    .width(150.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(theme.cardBg)
                                    .clickable { onResume(entry) }
                                    .semantics {
                                        contentDescription =
                                            "Resume ${entry.song.title} at " +
                                                formatDuration(entry.positionSec)
                                    }
                                    .padding(10.dp)
                            ) {
                                Artwork(song = entry.song, size = 130.dp, corner = 8.dp)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    entry.song.title,
                                    color = theme.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    entry.song.artist,
                                    color = theme.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(theme.surface)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(entry.progress)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(theme.primary)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "${formatDuration(entry.positionSec)} of " +
                                        formatDuration(entry.durationSec) + " · Resume",
                                    color = theme.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Picks — your own liked + recent + library, one tap to play all.
        val quickPicks = (likedSongs + recentlyPlayed + songs)
            .distinctBy { it.title.lowercase() + "|" + it.artist.lowercase() }
            .take(8)
        if (quickPicks.size >= 4 && chip == "All") {
            item {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionTitle("Quick picks", modifier = Modifier.weight(1f))
                        Text(
                            "Play all",
                            color = theme.primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable {
                                    actions.onPlayContext(quickPicks, 0, false, "Quick picks")
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            val quickShared = sharedBannerIndexes(quickPicks)
            items(quickPicks.take(5).withIndex().toList(),
                key = { (_, song) -> "quick-${song.id}-${song.title}" }) { (index, song) ->
                SongRow(
                    song = song,
                    actions = actions,
                    showArtwork = index !in quickShared,
                    onClick = {
                        actions.onPlayContext(quickPicks, index, false, "Quick picks")
                    }
                )
            }
        }

        // Recently played 2-column grid (Liked Songs pinned first, like Player).
        if (chip != "Mixes") {
            item {
                val tiles = buildList<@Composable (Modifier) -> Unit> {
                    add { mod ->
                        RecentTile(
                            title = "Liked Songs",
                            modifier = mod,
                            artwork = { LikedSongsArtwork(56.dp) },
                            onClick = onOpenLiked
                        )
                    }
                    recentlyPlayed.take(5).forEach { song ->
                        add { mod ->
                            RecentTile(
                                title = song.title,
                                modifier = mod,
                                artwork = { Artwork(song, 56.dp, corner = 0.dp) },
                                onClick = { actions.onPlay(song) }
                            )
                        }
                    }
                    if (recentlyPlayed.isEmpty()) {
                        songs.take(5).forEach { song ->
                            add { mod ->
                                RecentTile(
                                    title = song.title,
                                    modifier = mod,
                                    artwork = { Artwork(song, 56.dp, corner = 0.dp) },
                                    onClick = { actions.onPlay(song) }
                                )
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tiles.chunked(2).forEach { rowTiles ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowTiles.forEach { tile -> tile(Modifier.weight(1f)) }
                            if (rowTiles.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Made for you — Great Sage (Gemini) mood mixes.
        if (chip != "Music") {
            item {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionTitle("Made for you", modifier = Modifier.weight(1f))
                        if (isMoodLoading) {
                            CircularProgressIndicator(
                                color = theme.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier
                                    .padding(end = 16.dp)
                                    .size(20.dp)
                            )
                        } else {
                            IconButton(onClick = onRefreshMood, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "Refresh Great Sage recommendations",
                                    tint = theme.textSecondary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (moodRecommendations.isEmpty() && !isMoodLoading) {
                        Text(
                            "Great Sage is tuning your mixes. Tap refresh to try again.",
                            color = theme.textSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val mixArt = (trendingSongs + songs)
                                .mapNotNull { it.imageUrl?.takeIf { u -> u.isNotEmpty() } }
                                .distinct()
                            items(moodRecommendations.withIndex().toList()) { (index, rec) ->
                                MixCard(
                                    title = "${rec.emoji} ${rec.name}",
                                    subtitle = rec.description,
                                    color = parseColor(rec.colorHex, Color(0xFF6C5B7B)),
                                    imageUrl = mixArt.getOrNull(index),
                                    onClick = { onMoodPlay(rec) }
                                )
                            }
                            item {
                                MixCard(
                                    title = "Discovery Mix",
                                    subtitle = "Fresh picks from your library and streams",
                                    color = Color(0xFF1E3264),
                                    imageUrl = (trendingSongs + songs).mapNotNull { it.imageUrl?.takeIf { u -> u.isNotEmpty() } }.distinct().getOrNull(3),
                                    onClick = {
                                        if (songs.isNotEmpty()) {
                                            actions.onPlayContext(songs.shuffled(), 0, false, "Discovery Mix")
                                        }
                                    }
                                )
                            }
                            item {
                                MixCard(
                                    title = "From Your Library",
                                    subtitle = "Newest additions to your library",
                                    color = Color(0xFF503750),
                                    imageUrl = (trendingSongs + songs).mapNotNull { it.imageUrl?.takeIf { u -> u.isNotEmpty() } }.distinct().getOrNull(4),
                                    onClick = {
                                        if (songs.isNotEmpty()) {
                                            actions.onPlayContext(songs, 0, false, "From Your Library")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Jump back in.
        if (recentlyPlayed.isNotEmpty() && chip == "All") {
            item {
                Column {
                    SectionTitle("Jump back in")
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recentlyPlayed) { song ->
                            MixCard(
                                title = song.title,
                                subtitle = song.artist,
                                color = song.color,
                                imageUrl = song.imageUrl,
                                onClick = { actions.onPlay(song) }
                            )
                        }
                    }
                }
            }
        }

        // Your top mixes — derived from real artists in the library.
        val artistMixes = songs.groupBy { it.artist }
            .filter { it.key.isNotBlank() && it.key != "Unknown Artist" }
            .entries.sortedByDescending { it.value.size }
            .take(6)
        if (artistMixes.isNotEmpty() && chip != "Music") {
            item {
                Column {
                    SectionTitle("Your top mixes")
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(artistMixes) { (artist, artistSongs) ->
                            MixCard(
                                title = "$artist Mix",
                                subtitle = artistSongs.take(3).joinToString(", ") { it.title },
                                color = artistSongs.first().color,
                                imageUrl = artistSongs.firstOrNull { !it.imageUrl.isNullOrEmpty() }?.imageUrl,
                                onClick = { actions.onPlayContext(artistSongs, 0, true, "$artist Mix") }
                            )
                        }
                    }
                }
            }
        }

        // Your playlists.
        if (playlists.isNotEmpty() && chip == "All") {
            item {
                Column {
                    SectionTitle("Your playlists")
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(playlists) { playlist ->
                            MixCard(
                                title = playlist.name,
                                subtitle = "${playlist.songs.size} songs",
                                color = playlist.songs.firstOrNull()?.color ?: Color(0xFF282828),
                                imageUrl = playlist.coverUrl,
                                onClick = { onOpenPlaylist(playlist) }
                            )
                        }
                    }
                }
            }
        }

        // Trending online — live results from the online service, real streams.
        if (chip != "Mixes") {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionTitle("Trending online", modifier = Modifier.weight(1f))
                    if (isTrendingLoading) {
                        CircularProgressIndicator(
                            color = theme.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .padding(end = 16.dp)
                                .size(20.dp)
                        )
                    } else {
                        IconButton(onClick = onRefreshTrending, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Refresh trending online songs",
                                tint = theme.textSecondary
                            )
                        }
                    }
                }
            }
            if (!isTrendingLoading && trendingSongs.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Refresh,
                        title = "Trending didn't load",
                        subtitle = "Check your connection, then try again.",
                        actionLabel = "Retry",
                        onAction = onRefreshTrending
                    )
                }
            }
            val trendingShared = sharedBannerIndexes(trendingSongs)
            items(trendingSongs.take(6).withIndex().toList(),
                key = { (_, song) -> "trend-${song.id}-${song.title}" }) { (index, song) ->
                SongRow(
                    song = song,
                    actions = actions,
                    showArtwork = index !in trendingShared,
                    onClick = {
                        actions.onPlayContext(trendingSongs, index, false, "Trending online")
                    }
                )
            }
        }

        // Recommended songs.
        if (chip != "Mixes") {
            item { SectionTitle("Recommended for today") }
            val recommendedShared = sharedBannerIndexes(songs)
            items(songs.take(12).withIndex().toList(),
                key = { (_, song) -> "rec-${song.id}-${song.title}" }) { (index, song) ->
                SongRow(song = song, actions = actions, showArtwork = index !in recommendedShared)
            }
            if (songs.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Album,
                        title = "Nothing here yet",
                        subtitle = "Grant library access or search online to start listening."
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentTile(
    title: String,
    artwork: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    Row(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(theme.cardBg)
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        artwork()
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            color = theme.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
    }
}

// ---------------------------------------------------------------------------
// Search
// ---------------------------------------------------------------------------

private data class BrowseCategory(val name: String, val query: String, val color: Color)

private val browseCategories = listOf(
    BrowseCategory("Music", "top hits", Color(0xFFE13300)),
    BrowseCategory("Bollywood", "bollywood hits", Color(0xFF8D67AB)),
    BrowseCategory("Punjabi", "punjabi hits", Color(0xFFBA5D07)),
    BrowseCategory("Hip-Hop", "hip hop", Color(0xFFBC5900)),
    BrowseCategory("Pop", "pop hits", Color(0xFF148A08)),
    BrowseCategory("Romance", "romantic songs", Color(0xFFA5678E)),
    BrowseCategory("Workout", "workout music", Color(0xFF777777)),
    BrowseCategory("Chill", "chill lofi", Color(0xFF477D95)),
    BrowseCategory("Party", "party hits", Color(0xFFAF2896)),
    BrowseCategory("Devotional", "bhajan devotional", Color(0xFFE1118B)),
    BrowseCategory("Rock", "rock classics", Color(0xFF777777)),
    BrowseCategory("Jazz", "jazz", Color(0xFF1E3264))
)

@Composable
fun PlayerSearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    localSongs: List<Song>,
    onlineResults: List<Song>,
    artistResults: List<com.example.service.ArtistResult> = emptyList(),
    collectionResults: List<com.example.service.CollectionResult> = emptyList(),
    onOpenCollection: (com.example.service.CollectionResult) -> Unit = {},
    isSearching: Boolean,
    recentSearches: List<String>,
    onClearRecentSearches: () -> Unit,
    onVoice: () -> Unit,
    actions: SongActions,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPlayerTheme.current
    var filter by remember { mutableStateOf("All") }

    val localMatches = remember(localSongs, query) {
        if (query.isBlank()) emptyList() else localSongs.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true)
        }
    }
    val combined = remember(localMatches, onlineResults) {
        (localMatches + onlineResults).distinctBy { it.title.lowercase() + "|" + it.artist.lowercase() }
    }
    // Artists as entities: exact-name match pinned first so searching an
    // artist's name leads straight to their full collection page.
    val artists = remember(combined, query, artistResults, collectionResults) {
        val collectionNames = collectionResults.map { it.name.lowercase() }.toSet()
        val counts = (combined.map { it.artist } + artistResults.map { it.name })
            .filter { it.lowercase() !in collectionNames }
            .filter {
                !com.example.service.isCollectionEntity(it, null, null) ||
                    artistResults.any { a -> a.name.equals(it, true) }
            }
            .filter { it.isNotBlank() }
            .groupingBy { it }.eachCount()
        counts.keys.sortedWith(
            compareBy<String> { artist ->
                when {
                    artist.equals(query.trim(), ignoreCase = true) -> 0
                    artist.startsWith(query.trim(), ignoreCase = true) -> 1
                    artist.contains(query.trim(), ignoreCase = true) -> 2
                    else -> 3
                }
            }.thenByDescending { counts[it] ?: 0 }
        )
    }
    val hasExactArtist = artists.any { it.equals(query.trim(), ignoreCase = true) }
    val albums = remember(combined) { combined.map { it.album }.filter { it.isNotBlank() }.distinct() }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Search",
                    color = theme.textPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                        .border(
                            1.dp,
                            if (theme.isDark) Color.Transparent else theme.surface,
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = Color(0xFF121212),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                "What do you want to listen to?",
                                color = Color(0xFF5A5A5A),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(color = Color(0xFF121212), fontSize = 15.sp),
                            cursorBrush = SolidColor(Color(0xFF121212)),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch(query) }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                                .semantics { contentDescription = "Search songs, artists and albums" }
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search", tint = Color(0xFF121212))
                        }
                    } else {
                        IconButton(onClick = onVoice, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Mic, contentDescription = "Voice search", tint = Color(0xFF121212))
                        }
                    }
                }
            }
        }

        if (query.isBlank()) {
            if (recentSearches.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionTitle("Recent searches", modifier = Modifier.weight(1f))
                        Text(
                            "Clear",
                            color = theme.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { onClearRecentSearches() }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
                items(recentSearches) { recent ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSubmitSearch(recent) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = theme.textSecondary)
                        Spacer(Modifier.width(16.dp))
                        Text(recent, color = theme.textPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = theme.textSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }
            item { SectionTitle("Browse all") }
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    browseCategories.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            pair.forEach { category ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(96.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(category.color)
                                        .clickable { onSubmitSearch(category.query) }
                                        .padding(14.dp)
                                ) {
                                    Text(
                                        category.name,
                                        color = Color.White,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            item {
                FilterChips(
                    options = listOf("All", "Songs", "Artists", "Playlists", "Albums"),
                    selected = filter,
                    onSelect = { filter = it }
                )
            }
            if (isSearching) {
                item {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = theme.primary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Searching online…", color = theme.textSecondary, fontSize = 14.sp)
                    }
                }
            }
            if (filter == "All" && combined.isNotEmpty() && !hasExactArtist) {
                item { SectionTitle("Top result") }
                item {
                    val top = combined.first()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(theme.cardBg)
                            .clickable {
                                onSubmitSearch(query)
                                actions.onPlayContext(combined, 0, false, "Search")
                            }
                            .padding(16.dp)
                    ) {
                        Artwork(song = top, size = 92.dp, corner = 6.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            top.title,
                            color = theme.textPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Song · ${top.artist}",
                            color = theme.textSecondary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (filter == "Artists" || (filter == "All" && artists.isNotEmpty())) {
                item { SectionTitle("Artists") }
                items(artists.take(if (filter == "All") 4 else 30),
                    key = { "artist-$it" }) { artist ->
                    val artistImage = artistResults
                        .firstOrNull { it.name.equals(artist, ignoreCase = true) }?.imageUrl
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenArtist(artist) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtistAvatar(name = artist, imageUrl = artistImage, size = 56.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(artist, color = theme.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            val count = combined.count { it.artist == artist }
                            Text(
                                if (count > 1) "Artist · $count songs here · tap for all songs"
                                else "Artist · tap for all songs",
                                color = theme.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
            if ((filter == "Playlists" || filter == "All") && collectionResults.isNotEmpty()) {
                item { SectionTitle("Playlists") }
                items(collectionResults.take(if (filter == "All") 4 else 30),
                    key = { "collection-${it.name}" }) { collection ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenCollection(collection) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!collection.imageUrl.isNullOrEmpty()) {
                            Box(
                                modifier = Modifier.size(56.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            ) {
                                com.example.ui.components.ArtworkImage(
                                    url = collection.imageUrl,
                                    contentDescription = "Artwork for ${collection.name}",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    targetPx = 150
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier.size(56.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(theme.surface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.LibraryMusic,
                                    contentDescription = null,
                                    tint = theme.textSecondary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                collection.name, color = theme.textPrimary,
                                fontSize = 16.sp, fontWeight = FontWeight.Medium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${collection.kind} · tap for songs",
                                color = theme.textSecondary, fontSize = 13.sp
                            )
                        }
                    }
                }
            }
            if (filter == "All" || filter == "Songs") {
                if (combined.isNotEmpty()) item { SectionTitle("Songs") }
                val searchShared = sharedBannerIndexes(combined)
                items(combined.withIndex().toList(),
                    key = { (_, song) -> "search-${song.id}-${song.title}" }) { (index, song) ->
                    SongRow(
                        song = song,
                        actions = actions,
                        showArtwork = index !in searchShared,
                        onClick = {
                            onSubmitSearch(query)
                            actions.onPlayContext(combined, index, false, "Search")
                        }
                    )
                }
                if (!isSearching && combined.isEmpty()) {
                    item {
                        Column {
                            EmptyState(
                                icon = Icons.Filled.Search,
                                title = "No results for \"$query\"",
                                subtitle = "Check the spelling, or check your connection " +
                                    "and try again."
                            )
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 16.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(theme.primary)
                                    .clickable { onSubmitSearch(query) }
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    "Search again",
                                    color = Color.Black,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
            if (filter == "Albums" || (filter == "All" && albums.isNotEmpty())) {
                item { SectionTitle("Albums") }
                items(albums.take(if (filter == "All") 4 else 30)) { album ->
                    val albumSong = combined.firstOrNull { it.album == album }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenAlbum(album) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (albumSong != null) Artwork(song = albumSong, size = 56.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                album,
                                color = theme.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Album · ${albumSong?.artist ?: ""}",
                                color = theme.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            if (!isSearching && combined.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Search,
                        title = "No results for \"$query\"",
                        subtitle = "Check the spelling, or try a different song, artist or album."
                    )
                }
            }
        }
    }
}
