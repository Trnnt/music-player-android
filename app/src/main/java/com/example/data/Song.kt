package com.example.data

import androidx.compose.ui.graphics.Color

data class Song(
    val id: Int,
    val title: String,
    val artist: String,
    val colorHex: String,
    val contentUri: String? = null,
    val duration: Int = 169,
    val imageUrl: String? = null,
    val album: String = "",
    /**
     * Optional short silent looping background video for Now Playing
     * (MuZik "Living Canvas", like Spotify Canvas). Null for almost every
     * track today — the player then animates the artwork instead.
     */
    val canvasVideoUrl: String? = null
) {
    val color: Color
        get() = try {
            Color(android.graphics.Color.parseColor(colorHex))
        } catch (e: Exception) {
            Color.LightGray
        }

    val initials: String
        get() {
            val words = title.trim().split("\\s+".toRegex())
            return when {
                words.isEmpty() -> ""
                words.size == 1 -> words[0].take(1).uppercase()
                else -> (words[0].take(1) + words[1].take(1)).uppercase()
            }
        }

    val formattedTitle: String
        get() {
            val clean = title.replace("_", " ").replace("-", " ")
            return if (clean.length > 18) {
                clean.take(15).trim() + "..."
            } else {
                clean
            }
        }
}

val songs = listOf(
    Song(1, "Dreams", "Miles, Esther", "#C8C8D0", imageUrl = "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=300&q=80"),
    Song(2, "Horizon", "Kristin", "#D4C5A0", imageUrl = "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=300&q=80"),
    Song(3, "Day Light", "Kernin Joki", "#2A2A2A", imageUrl = "https://images.unsplash.com/photo-1498038432885-c6f3f1b912ee?w=300&q=80"),
    Song(4, "Cassette", "Black, Marvin", "#888888", imageUrl = "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=300&q=80"),
    Song(5, "Crimson", "Henry, Arthur", "#8B4040", imageUrl = "https://images.unsplash.com/photo-1507838153414-b4b713384a76?w=300&q=80"),
    Song(6, "Forgotten", "Nguyen, Shine", "#A0A8B8", imageUrl = "https://images.unsplash.com/photo-1511379938547-c1f69419868d?w=300&q=80"),
    Song(7, "Phantom", "Sullivan", "#606070", imageUrl = "https://images.unsplash.com/photo-1459749411175-04bf5292ceea?w=300&q=80"),
    Song(8, "One Week Last", "Justin Bibber", "#1A1A1A", imageUrl = "https://images.unsplash.com/photo-1516450360452-9312f5e86fc7?w=300&q=80")
)
