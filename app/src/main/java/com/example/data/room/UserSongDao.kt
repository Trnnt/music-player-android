package com.example.data.room

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UserSongDao {
    @Query("SELECT * FROM user_song_data WHERE isFavorite = 1")
    fun getFavorites(): Flow<List<UserSongData>>

    @Query("SELECT * FROM user_song_data WHERE lastPlayedTimestamp > 0 ORDER BY lastPlayedTimestamp DESC LIMIT 10")
    fun getRecentlyPlayed(): Flow<List<UserSongData>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(data: UserSongData)

    @Query("SELECT * FROM user_song_data WHERE songId = :id")
    suspend fun getSongData(id: Int): UserSongData?
    
    @Query("UPDATE user_song_data SET isFavorite = :isFav WHERE songId = :id")
    suspend fun updateFavorite(id: Int, isFav: Boolean)
}
