package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A track the listener left mid-way, offered on Home as Continue Listening. */
data class ContinueEntry(
    val song: Song,
    val positionSec: Int,
    val durationSec: Int,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val progress: Float
        get() = if (durationSec > 0) {
            (positionSec.toFloat() / durationSec.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

/**
 * Persistence for playback continuity: recently played tracks, resume
 * positions and the online streaming quality. SharedPreferences + JSON,
 * same pattern as PlaylistStore (no new dependencies). Songs are stored
 * as full snapshots so online tracks survive restarts.
 */
object PlaybackStore {
    private const val PREFS = "muzik_playback"
    private const val KEY_RECENT = "recently_played_json"
    private const val KEY_CONTINUE = "continue_listening_json"
    private const val KEY_QUALITY = "stream_quality_kbps"
    private const val KEY_BG_MODE = "now_playing_background_mode"

    /** JioSaavn auth-token bitrates the resolver genuinely supports. */
    val SUPPORTED_QUALITIES = listOf(96, 160, 320)
    const val DEFAULT_QUALITY = 320

    fun loadRecentlyPlayed(context: Context): List<Song> {
        val raw = prefs(context).getString(KEY_RECENT, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { songFromJson(it) }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveRecentlyPlayed(context: Context, songs: List<Song>) {
        val arr = JSONArray()
        songs.take(20).forEach { arr.put(songToJson(it)) }
        prefs(context).edit().putString(KEY_RECENT, arr.toString()).apply()
    }

    fun loadContinueListening(context: Context): List<ContinueEntry> {
        val raw = prefs(context).getString(KEY_CONTINUE, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val song = obj.optJSONObject("song")?.let { songFromJson(it) }
                    ?: return@mapNotNull null
                ContinueEntry(
                    song = song,
                    positionSec = obj.optInt("positionSec", 0),
                    durationSec = obj.optInt("durationSec", song.duration),
                    updatedAt = obj.optLong("updatedAt", 0L)
                )
            }.sortedByDescending { it.updatedAt }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveContinueListening(context: Context, entries: List<ContinueEntry>) {
        val arr = JSONArray()
        entries.take(12).forEach { entry ->
            arr.put(
                JSONObject()
                    .put("song", songToJson(entry.song))
                    .put("positionSec", entry.positionSec)
                    .put("durationSec", entry.durationSec)
                    .put("updatedAt", entry.updatedAt)
            )
        }
        prefs(context).edit().putString(KEY_CONTINUE, arr.toString()).apply()
    }

    fun loadStreamQuality(context: Context): Int {
        val stored = prefs(context).getInt(KEY_QUALITY, DEFAULT_QUALITY)
        return if (stored in SUPPORTED_QUALITIES) stored else DEFAULT_QUALITY
    }

    fun saveStreamQuality(context: Context, kbps: Int) {
        if (kbps in SUPPORTED_QUALITIES) {
            prefs(context).edit().putInt(KEY_QUALITY, kbps).apply()
        }
    }

    /** Now Playing background: "LIVING" (default), "STILL" or "OFF". */
    fun loadBackgroundMode(context: Context): String =
        prefs(context).getString(KEY_BG_MODE, "LIVING") ?: "LIVING"

    fun saveBackgroundMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_BG_MODE, mode).apply()
    }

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
