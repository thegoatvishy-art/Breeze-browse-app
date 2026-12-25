package app.breeze.browser.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import app.breeze.browser.browser.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight, zero-dependency real website favicon fetcher with memory + disk caching.
 * Never fabricates icons: if a site's icon cannot be fetched, returns null so callers
 * can keep their existing generic text avatar fallback.
 */
object FaviconLoader {
    private val memoryCache = LruCache<String, Bitmap>(64)
    private val failedHosts = ConcurrentHashMap<String, Long>()
    private const val FAILED_RETRY_MS = 5 * 60 * 1000L
    private const val MAX_ICON_PX = 192
    private const val CONNECT_TIMEOUT_MS = 5000
    private const val READ_TIMEOUT_MS = 5000

    fun getCached(url: String): Bitmap? {
        val host = normalizeHost(url) ?: return null
        return memoryCache.get(host)
    }

    suspend fun loadFavicon(context: Context, url: String): Bitmap? {
        val host = normalizeHost(url) ?: return null
        memoryCache.get(host)?.let { return it }

        val lastFail = failedHosts[host]
        if (lastFail != null && System.currentTimeMillis() - lastFail < FAILED_RETRY_MS) {
            return null
        }

        val appContext = context.applicationContext
        return withContext(Dispatchers.IO) {
            // 1. Check disk cache
            val cacheFile = diskFileFor(appContext, host)
            if (cacheFile.exists() && cacheFile.length() > 32L) {
                val cached = decodeBounded(cacheFile.readBytes())
                if (cached != null) {
                    memoryCache.put(host, cached)
                    return@withContext cached
                }
            }

            // 2. Fetch real icon from origin / favicon services
            val candidates = listOf(
                "https://www.google.com/s2/favicons?sz=128&domain=$host",
                "https://icons.duckduckgo.com/ip3/$host.ico",
                "https://$host/favicon.ico"
            )
            for (candidate in candidates) {
                val bytes = downloadBytes(candidate) ?: continue
                val bmp = decodeBounded(bytes) ?: continue
                memoryCache.put(host, bmp)
                failedHosts.remove(host)
                saveToDisk(cacheFile, bmp)
                return@withContext bmp
            }

            failedHosts[host] = System.currentTimeMillis()
            null
        }
    }

    private fun normalizeHost(rawUrl: String): String? {
        val host = UrlUtils.canonicalHost(rawUrl).lowercase().trim()
        if (host.isBlank() || !host.contains('.') || host.contains(' ')) return null
        return host
    }

    private fun diskFileFor(context: Context, host: String): File {
        val dir = File(context.cacheDir, "favicons")
        if (!dir.exists()) dir.mkdirs()
        val safeName = host.replace(Regex("[^a-z0-9.-]"), "_")
        return File(dir, "$safeName.png")
    }

    private fun downloadBytes(urlString: String): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) BreezeBrowser")
            }
            val code = conn.responseCode
            if (code !in 200..299) return null
            val contentType = conn.contentType?.lowercase().orEmpty()
            if (contentType.startsWith("text/html") || contentType.startsWith("application/json")) {
                return null
            }
            conn.inputStream.use { input ->
                val out = input.readBytes()
                if (out.size in 32..512_000) out else null
            }
        } catch (_: Exception) {
            null
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Exception) {}
        }
    }

    private fun decodeBounded(bytes: ByteArray): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth < 16 || bounds.outHeight < 16) return null
            var sample = 1
            while (bounds.outWidth / sample > MAX_ICON_PX || bounds.outHeight / sample > MAX_ICON_PX) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            if (decoded.width > MAX_ICON_PX || decoded.height > MAX_ICON_PX) {
                val scale = MAX_ICON_PX.toFloat() / maxOf(decoded.width, decoded.height)
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(16),
                    (decoded.height * scale).toInt().coerceAtLeast(16),
                    true
                )
            } else {
                decoded
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun saveToDisk(file: File, bitmap: Bitmap) {
        try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
        } catch (_: Exception) {}
    }
}
