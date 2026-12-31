package com.example.service

import android.content.Context
import android.util.Log
import com.example.data.ArtworkPolicy
import com.example.data.Song
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** A real artist entity from autocomplete (never derived from a song banner). */
data class ArtistResult(val name: String, val imageUrl: String?, val token: String?)

/** Playlist / compilation entity — never presented as an artist. */
data class CollectionResult(
    val name: String, val imageUrl: String?, val token: String?, val kind: String
)

data class SearchBundle(
    val songs: List<Song>,
    val artists: List<ArtistResult>,
    val collections: List<CollectionResult> = emptyList()
)

/**
 * JioSaavn autocomplete labels compilation entities ("Bollywood HITS",
 * "Popular Bollywood Hits") as type=artist, with a default placeholder
 * image and no artist URL (live-verified 2027-01-01). Classify those as
 * collections so Search never shows a playlist under Artists / Follow.
 */
fun isCollectionEntity(name: String, imageUrl: String?, token: String?): Boolean {
    val img = imageUrl.orEmpty()
    if (img.contains("artist-default")) return true
    if (token != null) return false
    val n = name.lowercase()
    val generic = listOf(
        "hits", "playlist", "top ", "best of", "evergreen", "romantic",
        "party", "workout", "chill", "trending", "bollywood", "punjabi",
        "songs", "collection", "mix", "lofi", "devotional", "bhajan"
    )
    return generic.any { n.contains(it) }
}

/**
 * Online catalog (v1.9.0 rewrite).
 *
 * Live-verified root cause of the same-banner bug: search.getResults
 * returns total=0, so the v1.8.5 fallback resolved autocomplete ALBUMS
 * first — every track then carried that one album/compilation cover and
 * the composer ("music") as artist. Now autocomplete is used properly:
 * artist -> dedicated artist playlist, editorial playlists -> per-track
 * artwork, albums last and capped. Primary artists come from
 * artistMap.primary_artists. Responses are cached in memory + on disk
 * with TTLs so repeat searches/trending render instantly, and all
 * container resolutions run in parallel (was: 4 search queries +
 * sequential container fetches).
 */
object OnlineMusicService {
    private const val TAG = "OnlineMusicService"
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Volatile private var cacheDir: File? = null

    /** Call once at startup; enables the disk response cache. */
    fun init(context: Context) {
        try {
            val dir = File(context.applicationContext.cacheDir, "muzik_api_cache_v${ArtworkPolicy.CACHE_VERSION}")
            dir.mkdirs()
            cacheDir = dir
            // Drop pre-v1.9 caches so stale wrong-banner data cannot return.
            context.applicationContext.cacheDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("muzik_api_cache") && f != dir) f.deleteRecursively()
            }
        } catch (t: Throwable) { Log.e(TAG, "cache init failed", t) }
    }

    fun clearCaches() {
        memCache.clear(); artistCache.clear(); bundleCache.clear()
        try { cacheDir?.listFiles()?.forEach { it.delete() } } catch (_: Throwable) {}
    }

    fun cacheSizeBytes(): Long =
        try { cacheDir?.listFiles()?.sumOf { it.length() } ?: 0L } catch (_: Throwable) { 0L }

    // ---- response cache: memory + disk, TTL per call type ----
    private data class MemEntry(val json: JSONObject, val atMs: Long)
    private val memCache = ConcurrentHashMap<String, MemEntry>()

    private fun diskFile(url: String): File? {
        val dir = cacheDir ?: return null
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.json")
    }

    private suspend fun getJson(url: String, ttlMs: Long): JSONObject? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (ttlMs > 0) memCache[url]?.let { if (now - it.atMs < ttlMs) return@withContext it.json }
        val file = if (ttlMs > 0) diskFile(url) else null
        if (file != null && file.exists() && now - file.lastModified() < ttlMs) {
            try {
                val json = JSONObject(file.readText())
                memCache[url] = MemEntry(json, file.lastModified())
                return@withContext json
            } catch (_: Exception) { file.delete() }
        }
        var lastError: Exception? = null
        repeat(2) { attempt -> // bounded retry: one retry on IO failure
            try {
                val req = Request.Builder().url(url).header("User-Agent", UA).get().build()
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@withContext null
                    val body = r.body?.string() ?: return@withContext null
                    val json = JSONObject(body)
                    if (ttlMs > 0) {
                        memCache[url] = MemEntry(json, System.currentTimeMillis())
                        try { file?.writeText(body) } catch (_: Exception) {}
                    }
                    return@withContext json
                }
            } catch (e: Exception) {
                lastError = e
                if (attempt == 0) Thread.sleep(300)
            }
        }
        Log.e(TAG, "getJson failed: ${lastError?.message}")
        // Stale cache beats an empty screen on a flaky connection.
        if (ttlMs <= 0) return@withContext null
        memCache[url]?.json ?: try {
            file?.takeIf { it.exists() }?.let { JSONObject(it.readText()) }
        } catch (_: Exception) { null }
    }

    private fun apiUrl(call: String, params: String) =
        "https://www.jiosaavn.com/api.php?__call=$call&$params&_format=json&_marker=0&api_version=4&ctx=web6dot0"

    private val colors = listOf(
        "#1DB954", "#6C5B7B", "#C0392B", "#2471A3", "#B7950B", "#117A65",
        "#7D3C98", "#CA6F1E", "#2E86C1", "#229954", "#A93226", "#616A6B"
    )

    /** Parse one API song item: primary artists, own artwork, explicit flag. */
    internal fun parseSong(item: JSONObject): Song? {
        val more = item.optJSONObject("more_info") ?: return null
        val enc = more.optString("encrypted_media_url", "")
        if (enc.isBlank()) return null
        val title = ArtworkPolicy.decodeEntities(item.optString("title", "Unknown"))
        val artistMap = more.optJSONObject("artistMap")
        fun names(key: String): List<String> {
            val arr = artistMap?.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull {
                arr.optJSONObject(it)?.optString("name")?.let(ArtworkPolicy::decodeEntities)
                    ?.takeIf { n -> n.isNotBlank() }
            }.distinct()
        }
        val primary = names("primary_artists").ifEmpty { names("artists") }
        val artist = when {
            primary.isNotEmpty() -> primary.take(2).joinToString(", ")
            item.optString("subtitle").isNotBlank() ->
                ArtworkPolicy.decodeEntities(item.optString("subtitle").split(" - ").first())
            else -> ArtworkPolicy.decodeEntities(more.optString("music", "")).ifBlank { "Unknown Artist" }
        }
        val explicit = more.optString("explicit_content") == "1" ||
            item.optString("explicit_content") == "1" ||
            more.optInt("explicit_content", 0) == 1
        return Song(
            id = Math.abs(item.optString("id", title + artist).hashCode()),
            title = title,
            artist = artist,
            colorHex = colors[ArtworkPolicy.paletteIndex(title + artist, colors.size)],
            contentUri = "jiosaavn://$enc",
            duration = more.optString("duration", "169").toIntOrNull() ?: 169,
            imageUrl = ArtworkPolicy.normalize(item.optString("image", ""), 500),
            album = ArtworkPolicy.decodeEntities(more.optString("album", "")),
            explicit = explicit
        )
    }

    private fun parseList(json: JSONObject?, key: String = "list"): List<Song> {
        val arr = json?.optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parseSong) }
    }

    private fun tokenOf(url: String): String? =
        url.trimEnd('/').substringAfterLast('/').takeIf { it.isNotBlank() }

    private data class Container(val token: String, val type: String, val title: String)

    private suspend fun resolveContainer(c: Container, n: Int = 15): List<Song> {
        val json = getJson(
            apiUrl("webapi.get", "token=${URLEncoder.encode(c.token, "UTF-8")}&type=${c.type}&p=1&n=$n"),
            ttlMs = 30 * 60_000L
        ) ?: return emptyList()
        return when (c.type) {
            "artist" -> {
                // topSongs is empty for many artists live; the dedicated
                // artist playlist carries per-track artwork + artists.
                val top = parseList(json, "topSongs")
                if (top.isNotEmpty()) top else {
                    val playlists = json.optJSONArray("dedicated_artist_playlist")
                    val first = playlists?.optJSONObject(0)
                    val token = first?.optString("perma_url")?.let(::tokenOf)
                    if (token != null) resolveContainer(Container(token, "playlist", c.title), n)
                    else emptyList()
                }
            }
            else -> parseList(json, "list")
        }
    }

    private fun containersFromAutocomplete(json: JSONObject, query: String): Triple<List<Container>, List<ArtistResult>, List<CollectionResult>> {
        val q = query.trim().lowercase()
        val generic = q in setOf("trending songs", "trending", "top hits", "bollywood hits",
            "punjabi hits", "pop hits", "party hits", "romantic songs", "workout music") ||
            q.startsWith("trending")
        val artists = mutableListOf<ArtistResult>()
        val collections = mutableListOf<CollectionResult>()
        val artistContainers = mutableListOf<Container>()
        fun addArtist(obj: JSONObject) {
            val name = ArtworkPolicy.decodeEntities(obj.optString("title", ""))
            if (name.isBlank()) return
            // api_version=4 renames url -> perma_url in autocomplete.
            val token = tokenOf(obj.optString("url", "").ifBlank { obj.optString("perma_url", "") })
            val rawImage = obj.optString("image", "")
            val image = ArtworkPolicy.normalize(rawImage, 150)
            if (isCollectionEntity(name, rawImage, token)) {
                if (collections.none { it.name.equals(name, true) }) {
                    collections.add(CollectionResult(name, null, token, "Collection"))
                }
                return
            }
            if (artists.none { it.name.equals(name, true) }) {
                artists.add(ArtistResult(name, image, token))
            }
            // Only resolve an artist container when the query really is
            // that artist — otherwise it floods song searches.
            if (token != null && (name.lowercase() == q || q.startsWith(name.lowercase()))) {
                artistContainers.add(Container(token, "artist", name))
            }
        }
        json.optJSONObject("topquery")?.optJSONArray("data")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let {
                if (it.optString("type") == "artist") addArtist(it)
            }
        }
        json.optJSONObject("artists")?.optJSONArray("data")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 4)) arr.optJSONObject(i)?.let(::addArtist)
        }
        fun containers(key: String, type: String, max: Int): List<Container> {
            val arr = json.optJSONObject(key)?.optJSONArray("data") ?: return emptyList()
            return (0 until minOf(arr.length(), max)).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                // api_version=4 renames url -> perma_url in autocomplete.
            val token = tokenOf(obj.optString("url", "").ifBlank { obj.optString("perma_url", "") }) ?: return@mapNotNull null
                Container(token, type, ArtworkPolicy.decodeEntities(obj.optString("title", "")))
            }
        }
        // Playlists first: per-track artwork. Albums last (one shared
        // cover) and skipped entirely for generic/trending queries,
        // where compilation albums caused the identical-banner list.
        val playlists = containers("playlists", "playlist", 2)
        val albums = if (generic) emptyList() else containers("albums", "album", 2)
        // Editorial playlists are collections with real artwork.
        json.optJSONObject("playlists")?.optJSONArray("data")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 4)) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = ArtworkPolicy.decodeEntities(obj.optString("title", ""))
                if (name.isBlank() || collections.any { it.name.equals(name, true) }) continue
                collections.add(
                    CollectionResult(
                        name,
                        ArtworkPolicy.normalize(obj.optString("image", ""), 150),
                        tokenOf(obj.optString("url", "").ifBlank { obj.optString("perma_url", "") }),
                        "Playlist"
                    )
                )
            }
        }
        return Triple(artistContainers + playlists + albums, artists, collections)
    }

    private val bundleCache = ConcurrentHashMap<String, Pair<SearchBundle, Long>>()

    suspend fun searchBundle(query: String, hideExplicit: Boolean = false): SearchBundle {
        if (com.nishantkumar.muzik.BuildConfig.STORE_SAFE_MODE || query.isBlank()) {
            return SearchBundle(emptyList(), emptyList())
        }
        val key = query.trim().lowercase() + "|explicit=$hideExplicit"
        bundleCache[key]?.let { (bundle, at) ->
            if (System.currentTimeMillis() - at < 5 * 60_000L) return bundle
        }
        val bundle = try {
            coroutineScope {
                val enc = URLEncoder.encode(query, "UTF-8")
                val autocompleteDeferred = async {
                    getJson(apiUrl("autocomplete.get", "query=$enc"), ttlMs = 10 * 60_000L)
                }
                // search.getResults is dead today (total=0 live) but kept
                // in parallel: if it revives, its per-song results win.
                val directDeferred = async {
                    val json = getJson(
                        apiUrl("search.getResults", "p=1&n=20&q=$enc"), ttlMs = 5 * 60_000L
                    )
                    parseList(json, "results")
                }
                val autocomplete = autocompleteDeferred.await()
                val direct = directDeferred.await()
                val (containers, artists, collections) = if (autocomplete != null) {
                    containersFromAutocomplete(autocomplete, query)
                } else Triple(
                    emptyList<Container>(), emptyList<ArtistResult>(),
                    emptyList<CollectionResult>()
                )
                val resolved = containers.map { async { resolveContainer(it) } }
                    .flatMap { it.await() }
                val songs = ArtworkPolicy.curate(
                    direct + resolved, query, limit = 30, hideExplicit = hideExplicit
                )
                SearchBundle(songs, artists, collections)
            }
        } catch (e: Exception) {
            Log.e(TAG, "search failed for $query", e)
            SearchBundle(emptyList(), emptyList())
        }
        if (bundle.songs.isNotEmpty()) bundleCache[key] = bundle to System.currentTimeMillis()
        return bundle
    }

    suspend fun searchSongs(query: String, hideExplicit: Boolean = false): List<Song> =
        searchBundle(query, hideExplicit).songs

    // ---- artist collections ----
    private val artistCache = ConcurrentHashMap<String, Pair<List<Song>, Long>>()

    fun cachedArtistSongs(artist: String): List<Song>? =
        artistCache[artist.trim().lowercase()]?.first

    fun allCachedArtistSongs(): List<Song> =
        artistCache.values.flatMap { it.first }
            .distinctBy { it.title.lowercase() + "|" + it.artist.lowercase() }

    private fun normalizeArtist(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    /** 0 = exact artist, 1 = collaborator, 2 = partial, -1 = no match. */
    fun artistMatchRank(songArtist: String, target: String): Int {
        val songNorm = normalizeArtist(songArtist)
        val targetNorm = normalizeArtist(target)
        if (songNorm.isEmpty() || targetNorm.isEmpty()) return -1
        if (songNorm == targetNorm) return 0
        val collaborators = songArtist
            .split(Regex("[,/&]|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bwith\\b", RegexOption.IGNORE_CASE))
            .map { normalizeArtist(it) }.filter { it.isNotEmpty() }
        if (collaborators.contains(targetNorm)) return 1
        if (songNorm.contains(targetNorm) || targetNorm.contains(songNorm)) return 2
        return -1
    }

    suspend fun fetchArtistSongs(artist: String, hideExplicit: Boolean = false): List<Song> {
        val key = artist.trim().lowercase()
        artistCache[key]?.let { (songs, at) ->
            if (System.currentTimeMillis() - at < 30 * 60_000L) return songs
        }
        if (artist.isBlank()) return emptyList()
        val bundle = searchBundle(artist, hideExplicit)
        val matched = bundle.songs
            .mapIndexed { i, s -> Triple(artistMatchRank(s.artist, artist), i, s) }
            .filter { it.first >= 0 }
            .sortedWith(compareBy({ it.first }, { it.second }))
            .map { it.third }
        val result = if (matched.size >= 5) matched else bundle.songs
        if (result.isNotEmpty()) artistCache[key] = result to System.currentTimeMillis()
        return result
    }

    // ---- stream URL resolution (unchanged contract, cached) ----
    private data class CachedUrl(val url: String, val atMs: Long)
    private val urlCache = ConcurrentHashMap<String, CachedUrl>()
    private const val URL_CACHE_TTL_MS = 5 * 60 * 1000L

    internal fun cachedUrl(key: String, nowMs: Long): String? {
        val hit = urlCache[key] ?: return null
        return if (nowMs - hit.atMs < URL_CACHE_TTL_MS) hit.url else null
    }

    suspend fun resolveJioSaavnUrl(encryptedUrl: String, bitrateKbps: Int = 320): String? =
        withContext(Dispatchers.IO) {
            val bitrate = if (bitrateKbps in listOf(96, 160, 320)) bitrateKbps else 320
            val cacheKey = "$bitrate|$encryptedUrl"
            cachedUrl(cacheKey, System.currentTimeMillis())?.let { return@withContext it }
            try {
                val encodedUrl = URLEncoder.encode(encryptedUrl, "UTF-8")
                val json = getJson(
                    apiUrl("song.generateAuthToken", "url=$encodedUrl&bitrate=$bitrate"),
                    ttlMs = 0 // never serve an auth token from disk cache
                )
                val authUrl = json?.optString("auth_url", "") ?: ""
                if (authUrl.isNotEmpty()) {
                    urlCache[cacheKey] = CachedUrl(authUrl, System.currentTimeMillis())
                    return@withContext authUrl
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error resolving stream URL", e)
            }
            null
        }
}
