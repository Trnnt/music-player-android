package com.example.data

import android.content.Context
import android.util.Log

object UserHabitTracker {
    private const val PREFS_NAME = "music_player_habits"
    private const val TAG = "UserHabitTracker"

    // Coarse category from real metadata only (album/title keywords).
    // No demo catalog, no invented genres for songs we know nothing about.
    fun getSongCategory(song: Song): String {
        val text = (song.title + " " + song.album).lowercase()
        return when {
            "lofi" in text || "lo-fi" in text || "chill" in text -> "Chill"
            "acoustic" in text || "unplugged" in text -> "Acoustic"
            "remix" in text || "dj " in text -> "Energetic"
            "instrumental" in text || "ambient" in text -> "Ambient"
            else -> "General"
        }
    }

    /** Time-of-day bucket used by Sage Insight ("you usually play this in the evening"). */
    fun dayPart(hour: Int): String = when (hour) {
        in 5..11 -> "morning"
        in 12..16 -> "afternoon"
        in 17..21 -> "evening"
        else -> "night"
    }

    fun trackSongPlay(context: Context, song: Song) {
        val category = getSongCategory(song)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentPlayCount = prefs.getInt("play_count_$category", 0)
        val newPlayCount = currentPlayCount + 1

        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val part = dayPart(hour)
        prefs.edit()
            .putInt("play_count_$category", newPlayCount)
            // Per-song stats powering Sage Insight (real counts, no estimates).
            .putInt("song_plays_${song.id}", prefs.getInt("song_plays_${song.id}", 0) + 1)
            .putLong("song_last_${song.id}", System.currentTimeMillis())
            .putInt(
                "song_daypart_${song.id}_$part",
                prefs.getInt("song_daypart_${song.id}_$part", 0) + 1
            )
            .apply()
        Log.d(TAG, "Tracked play for song ID ${song.id} in category '$category'. Total count: $newPlayCount")
    }

    fun getSongPlayCount(context: Context, songId: Int): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt("song_plays_$songId", 0)

    fun getSongLastPlayed(context: Context, songId: Int): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("song_last_$songId", 0L)

    /** The day-part this song is most often played in, or null if never played. */
    fun getSongUsualDayPart(context: Context, songId: Int): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return listOf("morning", "afternoon", "evening", "night")
            .map { it to prefs.getInt("song_daypart_${songId}_$it", 0) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first
    }

    fun getListeningProfile(context: Context): Map<String, Int> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        // Must include every category getSongCategory can return —
        // "General" was missing, so most plays never showed in the
        // profile summary ("No previous songs" next to 8 recent plays).
        val categories = listOf(
            "General", "Chill", "Acoustic", "Energetic", "Ambient",
            "Bright", "Retro", "Dark", "Melancholy", "Cinematic",
            "Cosmic", "Cyberpunk", "Jazz"
        )
        return categories.associateWith { prefs.getInt("play_count_$it", 0) }
    }

    fun getListeningProfileSummary(context: Context): String {
        val profile = getListeningProfile(context)
        val nonZero = profile.filter { it.value > 0 }
        if (nonZero.isEmpty()) {
            return "No previous songs listened to. Defaulting to general pop/chill listening behavior."
        }
        return nonZero.entries.sortedByDescending { it.value }
            .joinToString(separator = ", ") { "${it.key}: ${it.value} plays" }
    }
}
