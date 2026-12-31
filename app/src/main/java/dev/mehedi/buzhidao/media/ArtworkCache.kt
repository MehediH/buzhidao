package dev.mehedi.buzhidao.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object ArtworkCache {
    private val cache = object : LruCache<String, Bitmap>(64) {}

    fun getCached(url: String?): Bitmap? = if (url.isNullOrBlank()) null else cache.get(url)

    suspend fun load(url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                }
                val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                conn.disconnect()
                if (bmp != null) cache.put(url, bmp)
                bmp
            }.getOrNull()
        }
    }
}
