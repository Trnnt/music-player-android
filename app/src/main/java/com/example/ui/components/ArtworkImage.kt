package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.data.AppSettings
import com.example.data.ArtworkPolicy
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Artwork loader (v1.9.0): memory LRU + versioned disk cache, decoded
 * downsampled to the displayed size. List rows fetch the 150px CDN
 * variant (~6 KB live-measured) instead of 500px (~41 KB); Now Playing
 * fetches 500px. Cache keys are unique per URL+size+version, and the
 * v2 disk directory replaces any stale pre-fix artwork on upgrade.
 * Data-saver mode drops list artwork to the 50px variant.
 */
object ArtworkLoader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val cache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>) =
            size > 128
    }

    private fun diskDir(context: Context): File =
        File(context.applicationContext.cacheDir, "artwork_v${ArtworkPolicy.CACHE_VERSION}")
            .apply { mkdirs() }

    private fun diskFile(context: Context, key: String): File {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(diskDir(context), "$hash.img")
    }

    fun normalize(raw: String?, targetPx: Int = 150): String? =
        ArtworkPolicy.normalize(raw, targetPx)

    private fun decodeDownsampled(bytes: ByteArray, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetPx &&
            bounds.outHeight / (sample * 2) >= targetPx
        ) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    suspend fun load(context: Context, raw: String?, targetPx: Int = 150): ImageBitmap? {
        val effectivePx = if (targetPx <= 200 && AppSettings.dataSaver(context)) 50 else targetPx
        val key = ArtworkPolicy.cacheKey(raw, effectivePx) ?: return null
        val url = ArtworkPolicy.normalize(raw, effectivePx) ?: return null
        synchronized(cache) { cache[key]?.let { return it } }
        val bitmap = withContext(Dispatchers.IO) {
            try {
                val file = diskFile(context, key)
                val cachedBytes = if (file.exists() && file.length() > 0) {
                    try { file.readBytes() } catch (_: Exception) { null }
                } else null
                val bytes = cachedBytes ?: run {
                    val fetched = if (url.startsWith("content://") || url.startsWith("file://")) {
                        context.contentResolver.openInputStream(Uri.parse(url))?.use { it.readBytes() }
                    } else {
                        val req = Request.Builder().url(url)
                            .header("User-Agent", "Mozilla/5.0 (Linux; Android) MuZik")
                            .get().build()
                        client.newCall(req).execute().use { r ->
                            if (r.isSuccessful) r.body?.bytes() else null
                        }
                    }
                    if (fetched != null && !url.startsWith("content://")) {
                        try { file.writeBytes(fetched) } catch (_: Exception) {}
                    }
                    fetched
                }
                bytes?.let { decodeDownsampled(it, effectivePx.coerceAtLeast(50)) }
            } catch (_: Exception) { null }
        } ?: return null
        val image = bitmap.asImageBitmap()
        synchronized(cache) { cache[key] = image }
        return image
    }

    /** Warm the cache for the next track while the current one plays. */
    suspend fun prefetch(context: Context, raw: String?, targetPx: Int = 500) {
        load(context, raw, targetPx)
    }

    fun cacheSizeBytes(context: Context): Long = try {
        diskDir(context).listFiles()?.sumOf { it.length() } ?: 0L
    } catch (_: Exception) { 0L }

    fun clearCache(context: Context) {
        synchronized(cache) { cache.clear() }
        try { diskDir(context).listFiles()?.forEach { it.delete() } } catch (_: Exception) {}
    }
}

@Composable
fun ArtworkImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    targetPx: Int = 150
) {
    val context = LocalContext.current
    var bitmap by remember(url, targetPx) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url, targetPx) { bitmap = ArtworkLoader.load(context, url, targetPx) }
    bitmap?.let {
        Image(bitmap = it, contentDescription = contentDescription, modifier = modifier, contentScale = contentScale)
    }
}
