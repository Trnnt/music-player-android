package com.example.service

import android.util.Log
import com.example.data.Song
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object OnlineMusicService {
    private const val TAG = "OnlineMusicService"
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val beautifulColors = listOf(
        "#6C5B7B", "#D4C5A0", "#8B4040", "#1A1A1A", 
        "#A0A8B8", "#4A6E8A", "#888888", "#C8C8D0", 
        "#2A2A2A", "#8B4040"
    )

    suspend fun searchSongs(query: String): List<Song> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        
        try {
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val url = "https://itunes.apple.com/search?term=$encodedQuery&media=music&limit=15"
            
            val request = Request.Builder()
                .url(url)
                .get()
                .build()
                
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.e(TAG, "Unsuccessful search response: ${response.code}")
                    return@withContext emptyList()
                }
                
                val body = response.body?.string() ?: return@withContext emptyList()
                val json = JSONObject(body)
                val resultsArray = json.optJSONArray("results") ?: return@withContext emptyList()
                
                val songsList = mutableListOf<Song>()
                for (i in 0 until resultsArray.length()) {
                    val item = resultsArray.getJSONObject(i)
                    val trackName = item.optString("trackName", "Unknown Title")
                    val artistName = item.optString("artistName", "Unknown Artist")
                    val previewUrl = item.optString("previewUrl", "")
                    
                    // Skip items that don't have a valid playable URL
                    if (previewUrl.isNullOrEmpty()) continue
                    
                    val artworkUrl = item.optString("artworkUrl100", "")
                    val durationMillis = item.optLong("trackTimeMillis", 169000L)
                    val durationSecs = (durationMillis / 1000).toInt()
                    
                    // Generate a unique, deterministic ID to avoid key collisions
                    val uniqueId = Math.abs((trackName + artistName + previewUrl).hashCode())
                    val colorHex = beautifulColors[Math.abs(trackName.hashCode()) % beautifulColors.size]
                    
                    songsList.add(
                        Song(
                            id = uniqueId,
                            title = trackName,
                            artist = artistName,
                            colorHex = colorHex,
                            contentUri = previewUrl,
                            duration = durationSecs,
                            imageUrl = artworkUrl
                        )
                    )
                }
                return@withContext songsList
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during online search: ${e.message}", e)
            return@withContext emptyList()
        }
    }
}
