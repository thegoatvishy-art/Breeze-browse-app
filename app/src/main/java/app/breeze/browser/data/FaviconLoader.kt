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
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight, zero-dependency real website favicon fetcher with memory + disk caching.
 * Never fabricates icons: if a site's icon cannot be fetched, returns null so callers
 * can keep their existing generic text avatar fallback.
 */
object FaviconLoader {
    private const val DEFAULT_MAX_MEMORY_BYTES = 2 * 1024 * 1024
    private const val LOW_RAM_MAX_MEMORY_BYTES = 1 * 1024 * 1024
    private const val MAX_DISK_CACHE_BYTES = 8L * 1024L * 1024L
    private const val MAX_DISK_CACHE_FILES = 200
    private const val MAX_ICON_BYTES = 512_000
    private const val MAX_REDIRECTS = 4

    private val memoryCache = object : LruCache<String, Bitmap>(DEFAULT_MAX_MEMORY_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }
    private val failedHosts = ConcurrentHashMap<String, Long>()
    private const val FAILED_RETRY_MS = 5 * 60 * 1000L
    private const val MAX_ICON_PX = 192
    private const val CONNECT_TIMEOUT_MS = 5000
    private const val READ_TIMEOUT_MS = 5000

    fun configureForLowRam(isLowRam: Boolean) {
        val target = if (isLowRam) LOW_RAM_MAX_MEMORY_BYTES else DEFAULT_MAX_MEMORY_BYTES
        runCatching { memoryCache.resize(target) }
    }

    fun trimMemory(clearAll: Boolean) {
        if (clearAll) {
            memoryCache.evictAll()
        } else {
            runCatching { memoryCache.trimToSize(memoryCache.maxSize() / 2) }
        }
    }

    fun cachedSizeBytes(): Int = memoryCache.size()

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
            if (cacheFile.exists() && cacheFile.length() in 33L..MAX_ICON_BYTES.toLong()) {
                val diskBytes = runCatching {
                    cacheFile.inputStream().use { BoundedStreamReader.readBytesOrNull(it, MAX_ICON_BYTES) }
                }.getOrNull()
                val cached = diskBytes?.let(::decodeBounded)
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

    internal fun isAllowedFaviconUrl(rawUrl: String): Boolean {
        return try {
            val scheme = URI(rawUrl.trim()).scheme?.lowercase(Locale.ROOT).orEmpty()
            scheme == "http" || scheme == "https"
        } catch (_: Exception) {
            false
        }
    }

    internal fun isSafeRedirect(fromUrl: String, toUrl: String): Boolean {
        if (!isAllowedFaviconUrl(toUrl)) return false
        return try {
            val fromScheme = URI(fromUrl.trim()).scheme?.lowercase(Locale.ROOT).orEmpty()
            val toScheme = URI(toUrl.trim()).scheme?.lowercase(Locale.ROOT).orEmpty()
            !(fromScheme == "https" && toScheme != "https")
        } catch (_: Exception) {
            false
        }
    }

    private fun downloadBytes(urlString: String, redirectsLeft: Int = MAX_REDIRECTS): ByteArray? {
        if (!isAllowedFaviconUrl(urlString)) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) BreezeBrowser")
            }
            val code = conn.responseCode
            if (code in 300..399 && redirectsLeft > 0) {
                val loc = conn.getHeaderField("Location")?.trim()
                if (!loc.isNullOrBlank()) {
                    val resolved = URI(urlString).resolve(loc).toString()
                    conn.disconnect()
                    conn = null
                    return if (isSafeRedirect(urlString, resolved)) {
                        downloadBytes(resolved, redirectsLeft - 1)
                    } else {
                        null
                    }
                }
            }
            if (code !in 200..299) return null
            val contentType = conn.contentType?.lowercase(Locale.ROOT).orEmpty()
            if (contentType.startsWith("text/html") || contentType.startsWith("application/json")) {
                return null
            }
            if (conn.contentLengthLong > MAX_ICON_BYTES) return null
            conn.inputStream.use { input ->
                val out = BoundedStreamReader.readBytesOrNull(input, MAX_ICON_BYTES) ?: return null
                if (out.size >= 32) out else null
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
            file.parentFile?.let(::pruneDiskCacheIfNeeded)
        } catch (_: Exception) {}
    }

    internal fun pruneDiskCacheIfNeeded(dir: File) {
        runCatching {
            val files = dir.listFiles()?.filter { it.isFile } ?: return
            var totalBytes = files.sumOf { it.length().coerceAtLeast(0L) }
            if (files.size <= MAX_DISK_CACHE_FILES && totalBytes <= MAX_DISK_CACHE_BYTES) return
            val ordered = files.sortedBy { it.lastModified() }
            var remaining = ordered.size
            for (old in ordered) {
                if (remaining <= MAX_DISK_CACHE_FILES && totalBytes <= MAX_DISK_CACHE_BYTES) break
                val len = old.length().coerceAtLeast(0L)
                if (old.delete()) {
                    remaining--
                    totalBytes -= len
                }
            }
        }
    }

    /**
     * Checks whether the bitmap has a predominantly transparent perimeter/border
     * (e.g. cutout vector/PNG logos) vs an opaque full-bleed square icon.
     */
    fun hasTransparentBorder(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return false
        var transparentCount = 0
        var totalSamples = 0
        val stepX = maxOf(1, w / 8)
        val stepY = maxOf(1, h / 8)

        fun checkPixel(x: Int, y: Int) {
            totalSamples++
            val alpha = android.graphics.Color.alpha(bitmap.getPixel(x, y))
            if (alpha < 235) transparentCount++
        }

        for (x in 0 until w step stepX) {
            checkPixel(x, 0)
            checkPixel(x, h - 1)
        }
        for (y in 0 until h step stepY) {
            checkPixel(0, y)
            checkPixel(w - 1, y)
        }
        // Corners explicitly
        checkPixel(0, 0)
        checkPixel(w - 1, 0)
        checkPixel(0, h - 1)
        checkPixel(w - 1, h - 1)

        return totalSamples > 0 && transparentCount.toFloat() / totalSamples >= 0.25f
    }

    /**
     * Estimates whether opaque pixels in a transparent-edge favicon are predominantly dark,
     * so transparent cutouts can be placed over a clean light backing (and vice versa).
     */
    fun isMostlyDarkForeground(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return false
        val stepX = maxOf(1, w / 10)
        val stepY = maxOf(1, h / 10)
        var lumSum = 0.0
        var count = 0
        for (y in 0 until h step stepY) {
            for (x in 0 until w step stepX) {
                val px = bitmap.getPixel(x, y)
                if (android.graphics.Color.alpha(px) >= 128) {
                    val r = android.graphics.Color.red(px) / 255.0
                    val g = android.graphics.Color.green(px) / 255.0
                    val b = android.graphics.Color.blue(px) / 255.0
                    lumSum += 0.299 * r + 0.587 * g + 0.114 * b
                    count++
                }
            }
        }
        if (count == 0) return false
        return (lumSum / count) < 0.44
    }
}
