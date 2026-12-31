package com.example.service

import android.content.Context
import android.util.Log
import com.nishantkumar.muzik.BuildConfig
import com.example.data.Song
import com.example.data.MusicPlayerManager
import com.example.data.UserHabitTracker
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class MoodRecommendation(
    val name: String,
    val description: String,
    val emoji: String,
    val colorHex: String,
    val matchingSongIds: List<Int>
)

data class GeminiMoodResponse(
    val greeting: String,
    val recommendations: List<MoodRecommendation>
)

object GeminiMoodService {
    private const val TAG = "GeminiMoodService"
    private const val MODEL_NAME = "gemini-3.5-flash"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_NAME:generateContent"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun getTimeOfDayContext(): Pair<String, String> {
        val calendar = Calendar.getInstance()
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val timeText = String.format("%02d:%02d", hour, minute)
        
        val period = when (hour) {
            in 5..11 -> "Morning 🌅"
            in 12..16 -> "Afternoon ☀️"
            in 17..21 -> "Evening 🌆"
            else -> "Night 🌌"
        }
        return Pair(period, timeText)
    }

    suspend fun fetchMoodRecommendations(context: Context): GeminiMoodResponse = withContext(Dispatchers.IO) {
        val apiKey = try { BuildConfig.GEMINI_API_KEY } catch (e: Throwable) { "" }
        if (apiKey.isEmpty() || apiKey == "AIzaSyDummyKeyValueHereForCompilation") {
            Log.i(TAG, "No Gemini API key configured; using on-device habit mixes.")
            return@withContext getHabitRecommendations(context)
        }

        val (timePeriod, currentTimeText) = getTimeOfDayContext()
        val habitsSummary = UserHabitTracker.getListeningProfileSummary(context)

        // Catalog = the user's real library only. No demo/fake songs.
        val allSongs = MusicPlayerManager.songs.value
        val songsCatalogList = allSongs.distinctBy { it.id }.map { 
            "ID: ${it.id} | Title: ${it.title} | Artist: ${it.artist}"
        }.joinToString(separator = "\n")

        val prompt = """
            You are the 'Great Sage' Music AI oracle (inspired by the wise fantasy companion). 
            Analyze the user's localized song list, current time of day, and typical listening habits to suggest 3 tailored musical playlists/moods.
            
            Context Parameters:
            - Time Context: $timePeriod ($currentTimeText)
            - User's Typical Play History Habits: $habitsSummary
            
            Song Catalog (Only suggest song IDs from this list!):
            $songsCatalogList
            
            You MUST return a JSON response matching this schema:
            {
              "greeting": "A short, friendly, supportive Great Sage response summarizing the context and their mood. Address them as 'Individual' or similar wise fantasy terms, keeping it warm yet highly analytical.",
              "moods": [
                {
                  "name": "Creative playlist name",
                  "description": "Short explanation of why this was chosen for their habits and $timePeriod.",
                  "emoji": "A single matching emoji",
                  "colorHex": "A beautiful Material 3 color hex (e.g. #3D5AFE, #00B0FF, #E040FB)",
                  "matchingSongIds": [List of exact integers from the Song Catalog IDs provided above that match this mood. Select 2-4 IDs per mood]
                }
              ]
            }
            
            Double-check that matchingSongIds are integers taken only from the verified Song Catalog.
            Do not include any greeting outside the JSON output. Output MUST be valid, readable raw JSON.
        """.trimIndent()

        // Construct Gemini REST raw body
        val requestBodyJson = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", prompt)
                        })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.7)
            })
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val request = Request.Builder()
            .url("$BASE_URL?key=$apiKey")
            .post(requestBodyJson.toString().toRequestBody(mediaType))
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string() ?: "Empty body"
                    Log.e(TAG, "Gemini API request failed with status: ${response.code}, body: $errBody")
                    return@withContext getHabitRecommendations(context)
                }

                val bodyStr = response.body?.string()
                if (bodyStr.isNullOrEmpty()) {
                    Log.e(TAG, "Empty response body from Gemini API")
                    return@withContext getHabitRecommendations(context)
                }

                val jsonResponse = JSONObject(bodyStr)
                val candidates = jsonResponse.getJSONArray("candidates")
                if (candidates.length() == 0) {
                    return@withContext getHabitRecommendations(context)
                }
                
                val textResponse = candidates.getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")

                // Parse the nested JSON structure
                val outputObj = JSONObject(textResponse)
                val greeting = outputObj.optString("greeting", "Synthesizer online. Analyzing species habits.")
                val moodsArray = outputObj.getJSONArray("moods")
                val recommendationsList = mutableListOf<MoodRecommendation>()

                for (i in 0 until moodsArray.length()) {
                    val moodObj = moodsArray.getJSONObject(i)
                    val name = moodObj.getString("name")
                    val description = moodObj.optString("description", "")
                    val emoji = moodObj.optString("emoji", "🎵")
                    val colorHex = moodObj.optString("colorHex", "#6C5B7B")
                    
                    val idsArray = moodObj.getJSONArray("matchingSongIds")
                    val songIdsList = mutableListOf<Int>()
                    for (j in 0 until idsArray.length()) {
                        songIdsList.add(idsArray.getInt(j))
                    }

                    recommendationsList.add(
                        MoodRecommendation(
                            name = name,
                            description = description,
                            emoji = emoji,
                            colorHex = colorHex,
                            matchingSongIds = songIdsList
                        )
                    )
                }

                return@withContext GeminiMoodResponse(greeting, recommendationsList)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gemini request failed; using on-device habit mixes: ${e.localizedMessage}")
            return@withContext getHabitRecommendations(context)
        }
    }

    /**
     * On-device mixes built from the user's real listening history.
     * Used when no Gemini API key is configured or a request fails.
     * Honest by construction: every mix is your own songs, labelled by
     * where the data came from. Empty library -> no mixes, no fake content.
     */
    private fun getHabitRecommendations(context: Context): GeminiMoodResponse {
        val (timePeriod, _) = getTimeOfDayContext()
        val library = MusicPlayerManager.songs.value
        if (library.isEmpty()) {
            return GeminiMoodResponse(
                greeting = "Your library is empty. Add music from your device or search online, and mixes will be built from what you actually play.",
                recommendations = emptyList()
            )
        }
        val byId = library.associateBy { it.id }
        val mixes = mutableListOf<MoodRecommendation>()

        val heavyRotation = library
            .map { it to UserHabitTracker.getSongPlayCount(context, it.id) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(12)
        if (heavyRotation.isNotEmpty()) {
            mixes.add(
                MoodRecommendation(
                    name = "Heavy Rotation",
                    description = "Your most-played songs on this device.",
                    emoji = "🔁",
                    colorHex = "#1DB954",
                    matchingSongIds = heavyRotation.map { it.first.id }
                )
            )
        }

        val recent = MusicPlayerManager.recentlyPlayed.value
            .mapNotNull { byId[it.id] }
            .distinctBy { it.id }
            .take(12)
        if (recent.isNotEmpty()) {
            mixes.add(
                MoodRecommendation(
                    name = "Recently Played",
                    description = "Pick up where you left off.",
                    emoji = "🕘",
                    colorHex = "#3D5AFE",
                    matchingSongIds = recent.map { it.id }
                )
            )
        }

        val likedIds = MusicPlayerManager.favorites.value
        val liked = library.filter { it.id in likedIds }.take(12)
        if (liked.isNotEmpty()) {
            mixes.add(
                MoodRecommendation(
                    name = "Liked Songs Mix",
                    description = "Built from the songs you liked.",
                    emoji = "💚",
                    colorHex = "#E040FB",
                    matchingSongIds = liked.map { it.id }
                )
            )
        }

        if (mixes.isEmpty()) {
            mixes.add(
                MoodRecommendation(
                    name = "From Your Library",
                    description = "Everything in your library, in order.",
                    emoji = "🎵",
                    colorHex = "#00B0FF",
                    matchingSongIds = library.take(12).map { it.id }
                )
            )
        }

        return GeminiMoodResponse(
            greeting = "$timePeriod mixes from your own listening on this device.",
            recommendations = mixes
        )
    }
}
