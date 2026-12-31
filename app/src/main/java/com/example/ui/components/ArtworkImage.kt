package com.example.ui.components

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Artwork loader (v1.8.6). Coil AsyncImage silently rendered nothing in
 * the minified release build on the user's phone while the same CDN URLs
 * return 200 image/jpeg live. This loader uses the app's proven OkHttp
 * stack directly, with an in-memory cache, URL normalisation
 * (http->https, 50x50/150x150 -> 500x500) and local content:// support.
 * On failure it renders nothing, so the caller's coloured placeholder
 * with initials/icon stays visible instead of a broken blank.
 */
object ArtworkLoader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
    private val cache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>) = size > 96
    }

    fun normalize(raw: String?): String? {
        val url = raw?.trim()?.replace("\\/", "/")?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
        return url
            .replaceFirst("http://", "https://")
            .replace("50x50", "500x500")
            .replace("150x150", "500x500")
    }

    suspend fun load(context: android.content.Context, raw: String?): ImageBitmap? {
        val url = normalize(raw) ?: return null
        synchronized(cache) { cache[url]?.let { return it } }
        val bitmap = withContext(Dispatchers.IO) {
            try {
                val bytes = if (url.startsWith("content://") || url.startsWith("file://")) {
                    context.contentResolver.openInputStream(Uri.parse(url))?.use { it.readBytes() }
                } else {
                    val req = Request.Builder().url(url)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android) MuZik")
                        .get().build()
                    client.newCall(req).execute().use { r ->
                        if (r.isSuccessful) r.body?.bytes() else null
                    }
                }
                bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            } catch (_: Exception) { null }
        } ?: return null
        val image = bitmap.asImageBitmap()
        synchronized(cache) { cache[url] = image }
        return image
    }
}

@Composable
fun ArtworkImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) { bitmap = ArtworkLoader.load(context, url) }
    bitmap?.let {
        Image(bitmap = it, contentDescription = contentDescription, modifier = modifier, contentScale = contentScale)
    }
}
