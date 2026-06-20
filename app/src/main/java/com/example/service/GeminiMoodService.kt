package com.example.service

import android.content.Context
import android.util.Log
import com.example.BuildConfig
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
            Log.w(TAG, "Gemini API key is empty or dummy. Generating mock intelligent recommendation.")
            return@withContext getMockRecommendations(context)
        }

        val (timePeriod, currentTimeText) = getTimeOfDayContext()
        val habitsSummary = UserHabitTracker.getListeningProfileSummary(context)

        // Compile catalog of all possible songs (local + online)
        val localSongs = MusicPlayerManager.songs.value
        val onlineSongs = MusicPlayerManager.onlineDatabase
        val allSongs = localSongs + onlineSongs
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
                    return@withContext getMockRecommendations(context)
                }

                val bodyStr = response.body?.string()
                if (bodyStr.isNullOrEmpty()) {
                    Log.e(TAG, "Empty response body from Gemini API")
                    return@withContext getMockRecommendations(context)
                }

                val jsonResponse = JSONObject(bodyStr)
                val candidates = jsonResponse.getJSONArray("candidates")
                if (candidates.length() == 0) {
                    return@withContext getMockRecommendations(context)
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
            Log.e(TAG, "Error executing Gemini REST call, fallback to mock AI recommendations: ${e.localizedMessage}")
            return@withContext getMockRecommendations(context)
        }
    }

    private fun getMockRecommendations(context: Context): GeminiMoodResponse {
        val (timePeriod, currentTimeText) = getTimeOfDayContext()
        val habitsSummary = UserHabitTracker.getListeningProfileSummary(context)
        Log.i(TAG, "Synthesizing Mock AI suggestions based on Time = $timePeriod and Profile = $habitsSummary")

        val greeting = "Notice. Current Time $currentTimeText coincides with $timePeriod. Based on typical play behavior, Great Sage has compiled optimal harmonic profiles."

        val localSongs = MusicPlayerManager.songs.value
        val onlineSongs = MusicPlayerManager.onlineDatabase
        val allSongs = localSongs + onlineSongs

        val recs = when (timePeriod) {
            "Morning 🌅" -> listOf(
                MoodRecommendation(
                    name = "Serene Sunrise",
                    description = "Gentle morning ambient acoustic vibrations to restore magicule balance.",
                    emoji = "🌅",
                    colorHex = "#2E7D32",
                    matchingSongIds = listOf(1, 2, 1005)
                ),
                MoodRecommendation(
                    name = "Acoustic Daylight",
                    description = "Warm folk strings matching your active morning daylight cycle.",
                    emoji = "🌱",
                    colorHex = "#D4C5A0",
                    matchingSongIds = listOf(2, 3, 1005)
                ),
                MoodRecommendation(
                    name = "Ethereal Journey",
                    description = "Spiritual synthwaves to heighten spatial acuity and focus.",
                    emoji = "🌌",
                    colorHex = "#6C5B7B",
                    matchingSongIds = listOf(1, 1001, 1006)
                )
            )
            "Afternoon ☀️" -> listOf(
                MoodRecommendation(
                    name = "Energetic Slime Drive",
                    description = "Uplifting, bright rhythmic beats to power through the midday tasks.",
                    emoji = "⚡",
                    colorHex = "#00B0FF",
                    matchingSongIds = listOf(3, 8, 1002)
                ),
                MoodRecommendation(
                    name = "Deep Ocean Lounge",
                    description = "Relaxed afternoon beats with deep low frequency filter sweeps.",
                    emoji = "🌊",
                    colorHex = "#4A6E8A",
                    matchingSongIds = listOf(1006, 1007, 4)
                ),
                MoodRecommendation(
                    name = "Retro Nostalgia",
                    description = "Warm analog tape-saturation vibes perfect with afternoon coffee.",
                    emoji = "💾",
                    colorHex = "#888888",
                    matchingSongIds = listOf(4, 1002, 6)
                )
            )
            "Evening 🌆" -> listOf(
                MoodRecommendation(
                    name = "Synthwave Sunset",
                    description = "Vibrant synth chords mirroring dusk sunset horizons.",
                    emoji = "🌆",
                    colorHex = "#D4C5A0",
                    matchingSongIds = listOf(1002, 1003, 1)
                ),
                MoodRecommendation(
                    name = "Neo-Soul Haven",
                    description = "Smooth rhythm & blues lounge to winding down after intense focus.",
                    emoji = "🍷",
                    colorHex = "#8B4040",
                    matchingSongIds = listOf(1007, 5, 2)
                ),
                MoodRecommendation(
                    name = "Cinematic Introspection",
                    description = "Mysterious cinematic sound tracks to heighten visual imagination.",
                    emoji = "🎭",
                    colorHex = "#606070",
                    matchingSongIds = listOf(7, 5, 1003)
                )
            )
            else -> listOf( // Night
                MoodRecommendation(
                    name = "Cyberpunk Rain",
                    description = "Neon night cyber beats blending rain sounds and synthetic keys.",
                    emoji = "🌧️",
                    colorHex = "#1A1A1A",
                    matchingSongIds = listOf(1004, 1002, 7)
                ),
                MoodRecommendation(
                    name = "Deep Dream Space",
                    description = "Ultimate relaxation field. Ambient sleep waves for resting phase.",
                    emoji = "🌌",
                    colorHex = "#6C5B7B",
                    matchingSongIds = listOf(1, 6, 1001, 1006)
                ),
                MoodRecommendation(
                    name = "Melancholy Echoes",
                    description = "Somber yet beautiful minor scales for late night thoughts.",
                    emoji = "🖤",
                    colorHex = "#A0A8B8",
                    matchingSongIds = listOf(6, 7, 5)
                )
            )
        }

        // Filter recommended songs that actually exist in allSongs list to prevent errors
        val validRecs = recs.map { rec ->
            val filterIds = rec.matchingSongIds.filter { id -> allSongs.any { it.id == id } }
            if (filterIds.isEmpty()) {
                rec.copy(matchingSongIds = listOf(allSongs.first().id))
            } else {
                rec.copy(matchingSongIds = filterIds)
            }
        }

        return GeminiMoodResponse(greeting, validRecs)
    }
}
