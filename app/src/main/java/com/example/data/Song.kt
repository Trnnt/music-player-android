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
     * (MuZik "Living Canvas"). Null for almost every
     * track today — the player then animates the artwork instead.
     */
    val canvasVideoUrl: String? = null,
    /** API explicit flag; honoured by the explicit-content filter. */
    val explicit: Boolean = false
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
