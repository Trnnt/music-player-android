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
import kotlinx.coroutines.async

object OnlineMusicService {
    private const val TAG = "OnlineMusicService"
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    // Resolved stream-URL cache (v1.7.1): switching songs used to pay a
    // full auth-token network round-trip before prepare could even start.
    // Pre-resolving the next song while the current one plays makes Next
    // near-instant. Auth URLs are short-lived, so entries expire fast.
    private data class CachedUrl(val url: String, val atMs: Long)
    private val urlCache = java.util.concurrent.ConcurrentHashMap<String, CachedUrl>()
    private const val URL_CACHE_TTL_MS = 5 * 60 * 1000L

    /** Pure TTL check, unit-tested via StreamUrlCachePolicy. */
    internal fun cachedUrl(key: String, nowMs: Long): String? {
        val hit = urlCache[key] ?: return null
        return if (nowMs - hit.atMs < URL_CACHE_TTL_MS) hit.url else null
    }

    private val beautifulColors = listOf(
        "#6C5B7B", "#D4C5A0", "#8B4040", "#1A1A1A", 
        "#A0A8B8", "#4A6E8A", "#888888", "#C8C8D0", 
        "#2A2A2A", "#8B4040"
    )

    suspend fun searchSongs(query: String): List<Song> = withContext(Dispatchers.IO) {
        // Store-safe build: no unlicensed third-party catalog streaming.
        if (com.nishantkumar.muzik.BuildConfig.STORE_SAFE_MODE) return@withContext emptyList()
        if (query.isBlank()) return@withContext emptyList()
        
        try {
            val normalDeferred = async { searchSingleQuery(query, 15) }
            val remixDeferred = async { searchSingleQuery("$query remix", 6) }
            val reverbDeferred = async { searchSingleQuery("$query reverb", 6) }
            val lofiDeferred = async { searchSingleQuery("$query lofi", 6) }
            
            val normal = normalDeferred.await()
            val remix = remixDeferred.await()
            val reverb = reverbDeferred.await()
            val lofi = lofiDeferred.await()
            
            val combined = mutableListOf<Song>()
            val seenIds = mutableSetOf<Int>()
            
            // Add normal results first
            for (song in normal) {
                if (seenIds.add(song.id)) {
                    combined.add(song)
                }
            }
            // Add remix, reverb, lofi results
            val secondary = remix + reverb + lofi
            for (song in secondary) {
                if (seenIds.add(song.id)) {
                    combined.add(song)
                }
            }
            
            if (combined.isNotEmpty()) return@withContext combined
            return@withContext searchViaAutocomplete(query)
        } catch (e: Exception) {
            Log.e(TAG, "Exception during combined search: ${e.message}", e)
            return@withContext emptyList()
        }
    }

    private suspend fun searchSingleQuery(
        query: String,
        limit: Int,
        page: Int = 1
    ): List<Song> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        try {
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val url = "https://www.jiosaavn.com/api.php?__call=search.getResults&p=$page&n=$limit&q=$encodedQuery&_format=json&_marker=0&api_version=4&ctx=web6dot0"
            
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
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
                    val trackName = item.optString("title", "Unknown Title")
                        .replace("&quot;", "\"")
                        .replace("&amp;", "&")
                        .replace("&#039;", "'")
                    
                    val image = item.optString("image", "")
                    val artworkUrl = if (image.isNotEmpty()) {
                        image.replace("\\/", "/").replaceFirst("http://", "https://").replace("50x50", "500x500").replace("150x150", "500x500")
                    } else {
                        ""
                    }
                    
                    val moreInfo = item.optJSONObject("more_info") ?: continue
                    val encryptedMediaUrl = moreInfo.optString("encrypted_media_url", "")
                    if (encryptedMediaUrl.isNullOrEmpty()) continue
                    
                    val durationStr = moreInfo.optString("duration", "169")
                    val durationSecs = durationStr.toIntOrNull() ?: 169
                    
                    // Parse artist name
                    var artistName = "Unknown Artist"
                    val artistMap = moreInfo.optJSONObject("artistMap")
                    if (artistMap != null) {
                        val primaryArtists = artistMap.optJSONArray("primary_artists")
                        if (primaryArtists != null && primaryArtists.length() > 0) {
                            artistName = primaryArtists.getJSONObject(0).optString("name", "Unknown Artist")
                        } else {
                            val artists = artistMap.optJSONArray("artists")
                            if (artists != null && artists.length() > 0) {
                                artistName = artists.getJSONObject(0).optString("name", "Unknown Artist")
                            }
                        }
                    }
                    if (artistName == "Unknown Artist") {
                        val music = moreInfo.optString("music", "")
                        if (music.isNotEmpty()) {
                            artistName = music
                        } else {
                            val subtitle = item.optString("subtitle", "")
                            if (subtitle.isNotEmpty()) {
                                artistName = subtitle.split("-").first().trim()
                            }
                        }
                    }
                    
                    artistName = artistName
                        .replace("&quot;", "\"")
                        .replace("&amp;", "&")
                        .replace("&#039;", "'")

                    val songId = item.optString("id", "")
                    val uniqueId = Math.abs(songId.hashCode())
                    val colorHex = beautifulColors[Math.abs(trackName.hashCode()) % beautifulColors.size]
                    
                    val albumName = moreInfo.optString("album", "")
                        .replace("&quot;", "\"")
                        .replace("&amp;", "&")
                        .replace("&#039;", "'")

                    songsList.add(
                        Song(
                            id = uniqueId,
                            title = trackName,
                            artist = artistName,
                            colorHex = colorHex,
                            contentUri = "jiosaavn://$encryptedMediaUrl",
                            duration = durationSecs,
                            imageUrl = artworkUrl,
                            album = albumName
                        )
                    )
                }
                return@withContext songsList
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during single query search ($query): ${e.message}", e)
            return@withContext emptyList()
        }
    }


    // Fallback (v1.8.5): search.getResults now returns total=0 for many
    // clients/regions while autocomplete + webapi.get still work live.
    // Resolve albums/playlists from autocomplete into real song lists.
    private suspend fun searchViaAutocomplete(query: String): List<Song> = withContext(Dispatchers.IO) {
        try {
            val enc = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://www.jiosaavn.com/api.php?__call=autocomplete.get&_format=json&_marker=0&ctx=web6dot0&query=$enc")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36")
                .get().build()
            val tokens = mutableListOf<Pair<String,String>>()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext emptyList()
                val json = JSONObject(r.body?.string() ?: return@withContext emptyList())
                for ((key,type) in listOf("albums" to "album", "playlists" to "playlist")) {
                    val data = json.optJSONObject(key)?.optJSONArray("data") ?: continue
                    for (i in 0 until minOf(data.length(), 3)) {
                        val perma = data.getJSONObject(i).optString("url","")
                        val token = perma.trimEnd('/').substringAfterLast('/')
                        if (token.isNotBlank()) tokens.add(token to type)
                    }
                }
            }
            val out = mutableListOf<Song>(); val seen = mutableSetOf<String>()
            for ((token,type) in tokens) {
                val req2 = Request.Builder()
                    .url("https://www.jiosaavn.com/api.php?__call=webapi.get&token=$token&type=$type&p=1&n=20&_format=json&_marker=0&api_version=4&ctx=web6dot0")
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36")
                    .get().build()
                client.newCall(req2).execute().use { r ->
                    if (!r.isSuccessful) return@use
                    val list = JSONObject(r.body?.string() ?: return@use).optJSONArray("list") ?: return@use
                    for (i in 0 until list.length()) {
                        val item = list.getJSONObject(i)
                        val more = item.optJSONObject("more_info") ?: continue
                        val encUrl = more.optString("encrypted_media_url","")
                        if (encUrl.isBlank() || !seen.add(encUrl)) continue
                        val title = item.optString("title","Unknown").replace("&quot;","\"").replace("&amp;","&")
                        val artist = more.optString("music","").ifBlank { item.optString("subtitle","").split("-").first().trim() }
                        out.add(Song(id = Math.abs(item.optString("id",title).hashCode()), title = title,
                            artist = artist.ifBlank { "Unknown Artist" },
                            colorHex = beautifulColors[Math.abs(title.hashCode()) % beautifulColors.size],
                            contentUri = "jiosaavn://$encUrl",
                            duration = more.optString("duration","169").toIntOrNull() ?: 169,
                            imageUrl = item.optString("image","").replace("\\/","/").replaceFirst("http://","https://").replace("50x50","500x500").replace("150x150","500x500"),
                            album = more.optString("album","")))
                    }
                }
                if (out.size >= 20) break
            }
            out
        } catch (e: Exception) { Log.e(TAG, "Autocomplete fallback failed", e); emptyList() }
    }

    // ------------------------------------------------------------------
    // Artist collections: every song we can find for one artist, ranked
    // so true matches come first. Cached for the session so reopening an
    // artist page is instant.
    // ------------------------------------------------------------------

    private val artistCache = mutableMapOf<String, List<Song>>()

    fun cachedArtistSongs(artist: String): List<Song>? =
        artistCache[artist.trim().lowercase()]

    /** Every song fetched for any artist this session (album pages use it). */
    fun allCachedArtistSongs(): List<Song> =
        artistCache.values.flatten()
            .distinctBy { it.title.lowercase() + "|" + it.artist.lowercase() }

    private fun normalizeArtist(name: String): String =
        name.lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** 0 = exact artist, 1 = collaborator/featuring, 2 = partial, -1 = no match. */
    fun artistMatchRank(songArtist: String, target: String): Int {
        val songNorm = normalizeArtist(songArtist)
        val targetNorm = normalizeArtist(target)
        if (songNorm.isEmpty() || targetNorm.isEmpty()) return -1
        if (songNorm == targetNorm) return 0
        val collaborators = songArtist
            .split(Regex("[,/&]|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bwith\\b", RegexOption.IGNORE_CASE))
            .map { normalizeArtist(it) }
            .filter { it.isNotEmpty() }
        if (collaborators.contains(targetNorm)) return 1
        if (songNorm.contains(targetNorm) || targetNorm.contains(songNorm)) return 2
        return -1
    }

    /**
     * Fetches the artist's full available collection: several result pages
     * for the artist name, filtered to real artist matches (featuring and
     * collaboration credits included), deduped and ranked exact-first.
     */
    suspend fun fetchArtistSongs(artist: String): List<Song> {
        val key = artist.trim().lowercase()
        artistCache[key]?.let { return it }
        if (artist.isBlank()) return emptyList()
        val fetched = try {
            withContext(Dispatchers.IO) {
                val pages = listOf(
                    async { searchSingleQuery(artist, 25, page = 1) },
                    async { searchSingleQuery(artist, 25, page = 2) },
                    async { searchSingleQuery(artist, 25, page = 3) },
                    async { searchSingleQuery("$artist hits", 15, page = 1) }
                )
                pages.flatMap { it.await() }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Artist fetch failed for $artist: ${e.message}", e)
            emptyList()
        }
        val ranked = fetched
            .mapIndexed { index, song -> Triple(artistMatchRank(song.artist, artist), index, song) }
            .filter { it.first >= 0 }
            .sortedWith(compareBy({ it.first }, { it.second }))
            .map { it.third }
            .distinctBy { it.title.lowercase() + "|" + it.artist.lowercase() }
        if (ranked.isNotEmpty()) { artistCache[key] = ranked; return ranked }
        val fallback = try { searchViaAutocomplete(artist) } catch (_: Exception) { emptyList() }
        if (fallback.isNotEmpty()) artistCache[key] = fallback
        return fallback
    }

    suspend fun resolveJioSaavnUrl(encryptedUrl: String, bitrateKbps: Int = 320): String? = withContext(Dispatchers.IO) {
        val bitrate = if (bitrateKbps in listOf(96, 160, 320)) bitrateKbps else 320
        val cacheKey = "$bitrate|$encryptedUrl"
        cachedUrl(cacheKey, System.currentTimeMillis())?.let { return@withContext it }
        try {
            val encodedUrl = URLEncoder.encode(encryptedUrl, "UTF-8")
            val url = "https://www.jiosaavn.com/api.php?__call=song.generateAuthToken&url=$encodedUrl&bitrate=$bitrate&api_version=4&_format=json&ctx=web6dot0&_marker=0"
            
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                .get()
                .build()
                
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.e(TAG, "Failed resolving URL: ${response.code}")
                    return@withContext null
                }
                val body = response.body?.string() ?: return@withContext null
                val json = JSONObject(body)
                val authUrl = json.optString("auth_url", "")
                if (authUrl.isNotEmpty()) {
                    urlCache[cacheKey] = CachedUrl(authUrl, System.currentTimeMillis())
                    return@withContext authUrl
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving JioSaavn URL", e)
        }
        return@withContext null
    }
}

