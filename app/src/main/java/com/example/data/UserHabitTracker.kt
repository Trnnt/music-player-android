package com.example.data

import android.content.Context
import android.util.Log

object UserHabitTracker {
    private const val PREFS_NAME = "music_player_habits"
    private const val TAG = "UserHabitTracker"

    // Map song ID to primary mood category
    fun getSongCategory(song: Song): String {
        return when (song.id) {
            1 -> "Chill"       // Dreams
            2 -> "Acoustic"    // Horizon
            3 -> "Bright"      // Day Light
            4 -> "Retro"       // Cassette
            5 -> "Dark"        // Crimson
            6 -> "Melancholy"  // Forgotten
            7 -> "Cinematic"   // Phantom
            8 -> "Energetic"   // One Week Last
            1001 -> "Chill"      // Ethereal Journey
            1002 -> "Retro"      // Synthwave Sunset
            1003 -> "Cosmic"     // Cosmic Horizon
            1004 -> "Cyberpunk"  // Cyberpunk Rain
            1005 -> "Acoustic"   // Acoustic Breeze
            1006 -> "Ambient"    // Deep Ocean Echo
            1007 -> "Jazz"       // Neo-Soul Lounge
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
        val categories = listOf(
            "Chill", "Acoustic", "Bright", "Retro", "Dark", 
            "Melancholy", "Cinematic", "Energetic", "Cosmic", 
            "Cyberpunk", "Ambient", "Jazz"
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
