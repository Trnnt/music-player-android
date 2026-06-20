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

    fun trackSongPlay(context: Context, song: Song) {
        val category = getSongCategory(song)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentPlayCount = prefs.getInt("play_count_$category", 0)
        val newPlayCount = currentPlayCount + 1

        prefs.edit().putInt("play_count_$category", newPlayCount).apply()
        Log.d(TAG, "Tracked play for song ID ${song.id} in category '$category'. Total count: $newPlayCount")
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
