package com.example.data

/**
 * Pure artwork / search-result policy (v1.9.0), unit-tested.
 *
 * Root cause of the "same banner everywhere" bug: search.getResults
 * returns total=0, so every online result came from the autocomplete
 * fallback resolving ALBUMS first. Every track of an album/compilation
 * carries that one album cover in the API, and the composer field
 * ("music") was shown as the artist. The service now resolves artist
 * playlists + editorial playlists (per-track artwork, primary artists)
 * and this policy guarantees a list never repeats one banner: repeat
 * occurrences render a distinct per-song initials tile instead.
 */
object ArtworkPolicy {
    /** Bump when cached artwork semantics change; old caches are dropped. */
    const val CACHE_VERSION = 2

    private val SIZE_TOKENS = listOf("50x50", "150x150", "500x500")

    /**
     * Normalise a CDN artwork URL to the size actually displayed.
     * List rows request 150px (~6 KB) instead of 500px (~41 KB measured
     * live) — a ~7x smaller download per row on slow connections.
     */
    fun normalize(raw: String?, targetPx: Int = 150): String? {
        var url = raw?.trim()?.replace("\\/", "/")?.replace("&amp;", "&")
            ?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
        if (url.contains("artist-default")) return null // generic placeholder, not a real photo
        url = url.replaceFirst("http://", "https://")
        val size = when {
            targetPx <= 60 -> "50x50"
            targetPx <= 200 -> "150x150"
            else -> "500x500"
        }
        for (token in SIZE_TOKENS) url = url.replace(token, size)
        return url
    }

    /** Unique per URL+size+version: two songs can never share a cache slot. */
    fun cacheKey(raw: String?, targetPx: Int = 150): String? =
        normalize(raw, targetPx)?.let { "v$CACHE_VERSION|$targetPx|$it" }

    /**
     * Indexes whose artwork URL already appeared earlier in the list.
     * Those rows show a distinct initials/gradient tile, so one album or
     * compilation banner is never repeated down a list.
     */
    fun sharedBannerIndexes(imageUrls: List<String?>): Set<Int> {
        val seen = HashSet<String>()
        val shared = HashSet<Int>()
        imageUrls.forEachIndexed { index, raw ->
            val key = normalize(raw, 150) ?: return@forEachIndexed
            if (!seen.add(key)) shared.add(index)
        }
        return shared
    }

    fun initialsFor(name: String): String {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            words.isEmpty() -> "?"
            words.size == 1 -> words[0].take(1).uppercase()
            else -> (words[0].take(1) + words[1].take(1)).uppercase()
        }
    }

    /** Stable per-name palette index so fallbacks differ per artist/song. */
    fun paletteIndex(name: String, paletteSize: Int): Int =
        if (paletteSize <= 0) 0 else (name.lowercase().hashCode() and Int.MAX_VALUE) % paletteSize

    fun decodeEntities(text: String): String = text
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
        .trim()

    /** Lower is better. Exact title/artist matches first, covers last. */
    fun relevanceRank(title: String, artist: String, album: String, query: String): Int {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return 50
        val t = title.lowercase(); val a = artist.lowercase(); val al = album.lowercase()
        var rank = when {
            t == q -> 0
            a == q -> 1
            t.startsWith(q) -> 2
            a.startsWith(q) -> 3
            t.contains(q) -> 4
            a.contains(q) -> 5
            al.contains(q) -> 6
            q.split(Regex("\\s+")).all { t.contains(it) || a.contains(it) } -> 7
            else -> 8
        }
        // Irrelevant cover/karaoke versions must not dominate real results.
        val coverWords = listOf("karaoke", "cover version", "tribute", "instrumental version", "ringtone")
        if (coverWords.any { it in t || it in al } && coverWords.none { it in q }) rank += 10
        return rank
    }

    /**
     * Dedupe + rank + cap repetition: at most [maxPerAlbum] tracks from
     * one album and [maxPerImage] rows sharing one banner in a result
     * list (album pages bypass this; they are one album by definition).
     */
    fun curate(
        songs: List<Song>,
        query: String,
        limit: Int = 30,
        maxPerAlbum: Int = 4,
        maxPerImage: Int = 3,
        hideExplicit: Boolean = false
    ): List<Song> {
        val seen = HashSet<String>()
        val perAlbum = HashMap<String, Int>()
        val perImage = HashMap<String, Int>()
        return songs
            .filter { !hideExplicit || !it.explicit }
            .sortedBy { relevanceRank(it.title, it.artist, it.album, query) }
            .filter { song ->
                val key = song.title.lowercase() + "|" + song.artist.lowercase()
                if (!seen.add(key)) return@filter false
                val albumKey = song.album.lowercase()
                if (albumKey.isNotEmpty() && (perAlbum[albumKey] ?: 0) >= maxPerAlbum) return@filter false
                val imageKey = normalize(song.imageUrl, 150)
                if (imageKey != null && (perImage[imageKey] ?: 0) >= maxPerImage) return@filter false
                if (albumKey.isNotEmpty()) perAlbum[albumKey] = (perAlbum[albumKey] ?: 0) + 1
                if (imageKey != null) perImage[imageKey] = (perImage[imageKey] ?: 0) + 1
                true
            }
            .take(limit)
    }
}
