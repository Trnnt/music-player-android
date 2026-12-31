package com.example.service

import android.util.Log
import com.nishantkumar.muzik.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Client for the MuZik backend API (server/ in this repo: Node + MongoDB Atlas).
 *
 * Security model: the app NEVER connects to MongoDB directly and holds no
 * database credentials. It sends the signed-in user's Firebase ID token;
 * the server verifies it with Firebase Admin and derives uid/email from the
 * token only.
 *
 * Disabled honestly when BuildConfig.MUZIK_API_BASE_URL is empty (CI secret
 * MUZIK_API_BASE_URL unset): every call is a no-op, nothing fakes success.
 */
object MuzikApiClient {
    private const val TAG = "MuzikApi"
    private val baseUrl: String = try {
        BuildConfig.MUZIK_API_BASE_URL.trim().trimEnd('/')
    } catch (t: Throwable) { "" }

    val isConfigured: Boolean get() = baseUrl.startsWith("https://") || baseUrl.startsWith("http://")

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json".toMediaType()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Supplies a fresh Firebase ID token, or null when signed out. Set by ViewModel. */
    @Volatile var tokenProvider: (suspend () -> String?)? = null

    // ---- batched, throttled events ----
    private val pendingEvents = mutableListOf<JSONObject>()
    @Volatile private var flushScheduled = false

    fun queueEvent(type: String, songId: Int, title: String, artist: String) {
        if (!isConfigured) return
        synchronized(pendingEvents) {
            pendingEvents.add(JSONObject().apply {
                put("type", type); put("songId", songId.toString())
                put("title", title.take(200)); put("artist", artist.take(200))
            })
            if (pendingEvents.size >= 20) {
                flushLocked()
                return
            }
            if (flushScheduled) return
            flushScheduled = true
        }
        scope.launch {
            delay(15_000)
            synchronized(pendingEvents) { flushScheduled = false; flushLocked() }
        }
    }

    private fun flushLocked() {
        if (pendingEvents.isEmpty()) return
        val batch = JSONArray(pendingEvents.toList())
        pendingEvents.clear()
        scope.launch { post("/api/events", JSONObject().put("events", batch)) }
    }

    /** Upsert profile + activity in MongoDB after login / session restore. */
    fun syncUser(name: String, appVersion: String, deviceModel: String) {
        if (!isConfigured) return
        scope.launch {
            post("/api/users/sync", JSONObject().apply {
                put("name", name); put("appVersion", appVersion); put("deviceModel", deviceModel)
            })
        }
    }

    /** Owner stats from MongoDB; null when unconfigured/unauthorized/offline. */
    suspend fun adminStats(): String? {
        if (!isConfigured) return null
        val body = get("/api/admin/stats") ?: return null
        return try {
            val j = JSONObject(body)
            "Registered: ${j.optInt("registered")} · Active 24h: ${j.optInt("active24h")} · " +
                "Active 7d: ${j.optInt("active7d")} · Total plays: ${j.optInt("totalPlays")} (MongoDB)"
        } catch (t: Throwable) { null }
    }

    private suspend fun post(path: String, payload: JSONObject): String? {
        val token = tokenProvider?.invoke() ?: return null
        val req = Request.Builder()
            .url(baseUrl + path)
            .header("Authorization", "Bearer $token")
            .post(payload.toString().toRequestBody(jsonType))
            .build()
        return execute(req)
    }

    private suspend fun get(path: String): String? {
        val token = tokenProvider?.invoke() ?: return null
        val req = Request.Builder()
            .url(baseUrl + path)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        return execute(req)
    }

    private suspend fun execute(req: Request): String? =
        suspendCancellableCoroutine { cont ->
            http.newCall(req).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    Log.w(TAG, "API call failed: ${e.message}")
                    if (cont.isActive) cont.resume(null)
                }
                override fun onResponse(call: Call, response: Response) {
                    val body = try { response.body?.string() } catch (t: Throwable) { null }
                    if (!response.isSuccessful) Log.w(TAG, "API ${response.code}: $body")
                    if (cont.isActive) cont.resume(if (response.isSuccessful) body else null)
                }
            })
        }
}
