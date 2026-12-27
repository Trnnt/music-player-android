package com.example.data

import android.content.Context
import java.util.Calendar

/**
 * Sage Insight — MuZik's signature "Great Sage" note on Now Playing.
 *
 * Every line is computed from data the app actually recorded: per-song play
 * counts and day-part habits (UserHabitTracker), the mood profile, the
 * recently-played list and the live queue. Nothing is invented: when there
 * is no history yet, the insight honestly says Great Sage is still learning.
 */
data class SageInsight(
    val headline: String,
    val lines: List<String>
)

object SageInsightEngine {

    fun build(
        context: Context,
        song: Song,
        recentlyPlayed: List<Song>,
        queue: List<Song>
    ): SageInsight {
        val plays = UserHabitTracker.getSongPlayCount(context, song.id)
        val category = UserHabitTracker.getSongCategory(song)
        val profile = UserHabitTracker.getListeningProfile(context)
        val lines = mutableListOf<String>()

        // How often this exact track has been played.
        when {
            plays <= 1 ->
                lines += "First listen — Great Sage is learning how this one fits your taste."
            plays in 2..4 ->
                lines += "You've played this $plays times. It's becoming a regular."
            else ->
                lines += "You've played this $plays times — one of your repeat tracks."
        }

        // When the listener usually reaches for it.
        val usualPart = UserHabitTracker.getSongUsualDayPart(context, song.id)
        val nowPart = UserHabitTracker.dayPart(
            Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        )
        if (usualPart != null && plays >= 3) {
            lines += if (usualPart == nowPart) {
                "Right on time: you usually play this in the $usualPart."
            } else {
                "You usually play this in the $usualPart — a $nowPart listen is a change of pace."
            }
        }

        // Mood fit against the listener's real profile.
        val categoryPlays = profile[category] ?: 0
        val topCategory = profile.entries
            .filter { it.value > 0 }
            .maxByOrNull { it.value }
        if (category != "General" && categoryPlays > 0) {
            lines += if (topCategory?.key == category) {
                "$category is your most-played mood (${topCategory.value} plays) — this track is home turf."
            } else {
                "This sits in your $category mood ($categoryPlays plays so far)."
            }
        }

        // Artist presence in recent listening.
        val artistRecent = recentlyPlayed.count {
            it.artist.equals(song.artist, ignoreCase = true) && it.id != song.id
        }
        if (artistRecent >= 2) {
            lines += "${song.artist} is all over your recent listening — $artistRecent other tracks lately."
        }

        // What the queue does next, honestly described.
        val next = queue.firstOrNull()
        if (next != null) {
            val nextCategory = UserHabitTracker.getSongCategory(next)
            lines += if (nextCategory == category && category != "General") {
                "Up next: ${next.title} by ${next.artist} keeps the $category flow going."
            } else {
                "Up next: ${next.title} by ${next.artist} shifts the mood to $nextCategory."
            }
        }

        val headline = when {
            plays >= 10 -> "Great Sage knows this one well"
            plays >= 3 -> "Great Sage is noticing a pattern"
            else -> "Great Sage is listening"
        }
        return SageInsight(headline = headline, lines = lines.take(4))
    }
}
