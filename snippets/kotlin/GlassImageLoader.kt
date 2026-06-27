package com.example.esl

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads a backend-rendered ESL glass image (BMP ~296x128) into a Bitmap.
 * BitmapFactory decodes BMP natively, so this is a tiny dependency-free loader
 * with a small in-memory cache — no Glide/Coil needed.
 */
object GlassImageLoader {
    private val cache = LruCache<String, Bitmap>(100)
    fun cached(url: String): Bitmap? = cache.get(url)

    suspend fun load(url: String): Bitmap? = withContext(Dispatchers.IO) {
        cache.get(url)?.let { return@withContext it }
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000; readTimeout = 8_000
            }
            if (conn.responseCode !in 200..299) return@withContext null
            conn.inputStream.use { BitmapFactory.decodeStream(it) }?.also { cache.put(url, it) }
        } catch (e: Exception) { null } finally { conn?.disconnect() }
    }
}
