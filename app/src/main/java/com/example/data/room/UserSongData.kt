package com.example.data.room

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_song_data")
data class UserSongData(
    @PrimaryKey val songId: Int,
    val title: String,
    val artist: String,
    val colorHex: String,
    val contentUri: String?,
    val duration: Int,
    val imageUrl: String?,
    val isFavorite: Boolean = false,
    val lastPlayedTimestamp: Long = 0L
)
