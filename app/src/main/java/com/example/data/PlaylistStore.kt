package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A user-created playlist. Songs are stored as full snapshots so online
 *  (JioSaavn) tracks survive app restarts even though their ids are unstable. */
data class UserPlaylist(
    val id: String,
    val name: String,
    val songs: List<Song> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
) {
    val coverUrl: String? get() = songs.firstOrNull { !it.imageUrl.isNullOrEmpty() }?.imageUrl
}

/**
 * Local persistence for Spotify-style library data: user playlists,
 * recent searches and followed artists. SharedPreferences + JSON,
 * matching the existing UserHabitTracker pattern (no new dependencies).
 */
object PlaylistStore {
    private const val PREFS = "muzik_library"
    private const val KEY_PLAYLISTS = "playlists_json"
    private const val KEY_RECENT_SEARCHES = "recent_searches_json"
    private const val KEY_FOLLOWED_ARTISTS = "followed_artists_json"
    private const val KEY_LIKED_SONGS = "liked_songs_json"

    // ---------- Playlists ----------

    fun loadPlaylists(context: Context): List<UserPlaylist> {
        val raw = prefs(context).getString(KEY_PLAYLISTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val songsArr = obj.optJSONArray("songs") ?: JSONArray()
                UserPlaylist(
                    id = obj.optString("id"),
                    name = obj.optString("name", "My Playlist"),
                    songs = (0 until songsArr.length()).mapNotNull { j ->
                        songsArr.optJSONObject(j)?.let { songFromJson(it) }
                    },
                    createdAt = obj.optLong("createdAt", 0L)
                )
            }.filter { it.id.isNotEmpty() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun savePlaylists(context: Context, playlists: List<UserPlaylist>) {
        val arr = JSONArray()
        playlists.forEach { playlist ->
            val songsArr = JSONArray()
            playlist.songs.forEach { songsArr.put(songToJson(it)) }
            arr.put(
                JSONObject()
                    .put("id", playlist.id)
                    .put("name", playlist.name)
                    .put("createdAt", playlist.createdAt)
                    .put("songs", songsArr)
            )
        }
        prefs(context).edit().putString(KEY_PLAYLISTS, arr.toString()).apply()
    }

    // ---------- Recent searches ----------

    fun loadRecentSearches(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveRecentSearches(context: Context, searches: List<String>) {
        val arr = JSONArray()
        searches.take(12).forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_RECENT_SEARCHES, arr.toString()).apply()
    }

    // ---------- Followed artists ----------

    fun loadFollowedArtists(context: Context): Set<String> {
        val raw = prefs(context).getString(KEY_FOLLOWED_ARTISTS, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }.toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    fun saveFollowedArtists(context: Context, artists: Set<String>) {
        val arr = JSONArray()
        artists.forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_FOLLOWED_ARTISTS, arr.toString()).apply()
    }

    // ---------- Liked songs (snapshots, so online likes persist) ----------

    fun loadLikedSongs(context: Context): List<Song> {
        val raw = prefs(context).getString(KEY_LIKED_SONGS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { songFromJson(it) }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveLikedSongs(context: Context, songs: List<Song>) {
        val arr = JSONArray()
        songs.forEach { arr.put(songToJson(it)) }
        prefs(context).edit().putString(KEY_LIKED_SONGS, arr.toString()).apply()
    }

    // ---------- Song (de)serialization ----------

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun songToJson(song: Song): JSONObject = JSONObject()
        .put("id", song.id)
        .put("title", song.title)
        .put("artist", song.artist)
        .put("colorHex", song.colorHex)
        .put("contentUri", song.contentUri ?: JSONObject.NULL)
        .put("duration", song.duration)
        .put("imageUrl", song.imageUrl ?: JSONObject.NULL)
        .put("album", song.album)
        .put("canvasVideoUrl", song.canvasVideoUrl ?: JSONObject.NULL)

    private fun songFromJson(obj: JSONObject): Song? {
        val title = obj.optString("title")
        if (title.isBlank()) return null
        return Song(
            id = obj.optInt("id", title.hashCode()),
            title = title,
            artist = obj.optString("artist", "Unknown Artist"),
            colorHex = obj.optString("colorHex", "#2A2A2A"),
            contentUri = obj.optString("contentUri").takeIf { it.isNotEmpty() && it != "null" },
            duration = obj.optInt("duration", 169),
            imageUrl = obj.optString("imageUrl").takeIf { it.isNotEmpty() && it != "null" },
            album = obj.optString("album", ""),
            canvasVideoUrl = obj.optString("canvasVideoUrl")
                .takeIf { it.isNotEmpty() && it != "null" }
        )
    }
}
