package app.breeze.browser.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import app.breeze.browser.browser.ProfileWebViewManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Lightweight bounded image thumbnail loader for Media Grabber previews.
 * Decodes data:image base64 URIs and remote HTTP/HTTPS image streams using optional
 * active-tab request headers (Referer, User-Agent, Cookie) so hotlink-protected
 * thumbnails render reliably without OOM risk.
 */
object MediaPreviewLoader {
    private const val DEFAULT_MAX_MEMORY_BYTES = 4 * 1024 * 1024
    private const val LOW_RAM_MAX_MEMORY_BYTES = 2 * 1024 * 1024
    private val memoryCache = object : LruCache<String, Bitmap>(DEFAULT_MAX_MEMORY_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }
    private const val MAX_PREVIEW_PX = 160
    private const val MAX_IMAGE_BYTES = 4 * 1024 * 1024
    private const val CONNECT_TIMEOUT_MS = 5000
    private const val READ_TIMEOUT_MS = 6000
    private val RASTER_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "heic", "heif", "ico")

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

    internal fun cacheKeyFor(
        url: String,
        profileId: String = "personal",
        isIncognito: Boolean = false
    ): String {
        val cleanProfile = profileId.trim().ifBlank { "personal" }
        return if (isIncognito) "incognito:$cleanProfile|$url" else "profile:$cleanProfile|$url"
    }

    internal fun shouldCacheInMemory(profileId: String, isIncognito: Boolean): Boolean =
        !ProfileWebViewManager.isEphemeralProfile(profileId, isIncognito)

    fun getCached(
        url: String,
        profileId: String = "personal",
        isIncognito: Boolean = false
    ): Bitmap? {
        if (url.isBlank() || !shouldCacheInMemory(profileId, isIncognito)) return null
        return memoryCache.get(cacheKeyFor(url, profileId, isIncognito))
    }

    fun isRasterImageMedia(item: MediaItem): Boolean {
        if (item.category == GrabberCategory.IMAGES) return true
        val ext = item.extension.removePrefix(".").lowercase(Locale.ROOT)
        if (ext in RASTER_EXTENSIONS) return true
        return item.url.startsWith("data:image/", ignoreCase = true)
    }

    suspend fun loadPreview(
        url: String,
        headers: Map<String, String> = emptyMap(),
        profileId: String = "personal",
        isIncognito: Boolean = false
    ): Bitmap? {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null
        val canCache = shouldCacheInMemory(profileId, isIncognito)
        val cacheKey = cacheKeyFor(trimmed, profileId, isIncognito)
        if (canCache) {
            memoryCache.get(cacheKey)?.let { return it }
        }

        return withContext(Dispatchers.IO) {
            val bytes = when {
                trimmed.startsWith("data:image/", ignoreCase = true) -> decodeDataImageBytes(trimmed)
                trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true) -> {
                    downloadBoundedImage(
                        urlString = trimmed,
                        headers = headers,
                        profileId = profileId,
                        isIncognito = isIncognito
                    )
                }
                else -> null
            } ?: return@withContext null

            val bmp = decodeBoundedBitmap(bytes) ?: return@withContext null
            if (canCache) {
                memoryCache.put(cacheKey, bmp)
            }
            bmp
        }
    }

    internal fun clearCacheForTests() {
        memoryCache.evictAll()
    }

    internal fun decodeDataImageBytes(dataUri: String): ByteArray? {
        val comma = dataUri.indexOf(',')
        if (comma <= 0 || comma >= dataUri.lastIndex) return null
        val meta = dataUri.substring(0, comma).lowercase(Locale.ROOT)
        if (!meta.contains(";base64")) return null
        val payload = dataUri.substring(comma + 1).trim()
        return runCatching { Base64.decode(payload, Base64.DEFAULT) }.getOrNull()
    }

    private fun downloadBoundedImage(
        urlString: String,
        headers: Map<String, String>,
        redirectsLeft: Int = 4,
        omitRefererOnRetry: Boolean = false,
        profileId: String = "personal",
        isIncognito: Boolean = false
    ): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                requestMethod = "GET"
                val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value
                    ?.takeIf { it.isNotBlank() }
                    ?: "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
                setRequestProperty("User-Agent", ua)
                setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                headers.forEach { (k, v) ->
                    if (k.equals("Referer", true) && omitRefererOnRetry) return@forEach
                    if (k.equals("Cookie", true)) return@forEach
                    if (!k.equals("User-Agent", true) && !k.equals("Accept", true) && v.isNotBlank()) {
                        setRequestProperty(k, v)
                    }
                }
                val explicitCookie = headers.entries.firstOrNull { it.key.equals("Cookie", true) }?.value
                    ?.takeIf { it.isNotBlank() }
                val perHostCookie = runCatching {
                    ProfileWebViewManager.isolatedCookieManagerOrNull(profileId, isIncognito)
                        ?.getCookie(urlString)
                        ?.takeIf { it.isNotBlank() }
                }.getOrNull()
                val cookieHeader = perHostCookie ?: explicitCookie
                if (!cookieHeader.isNullOrBlank()) {
                    setRequestProperty("Cookie", cookieHeader)
                }
            }
            val code = conn.responseCode
            if (code in 300..399 && redirectsLeft > 0) {
                val loc = conn.getHeaderField("Location")?.trim()
                if (!loc.isNullOrBlank()) {
                    val resolved = URL(URL(urlString), loc).toString()
                    val isHttpsSource = urlString.startsWith("https://", ignoreCase = true)
                    val isHttpsTarget = resolved.startsWith("https://", ignoreCase = true)
                    val isWebScheme = isHttpsTarget || resolved.startsWith("http://", ignoreCase = true)
                    conn.disconnect()
                    conn = null
                    if (!isWebScheme || (isHttpsSource && !isHttpsTarget)) return null
                    val nextHeaders = if (isSameOrigin(urlString, resolved)) {
                        headers
                    } else {
                        headers.filterKeys {
                            !it.equals("Authorization", true) &&
                                !it.equals("Proxy-Authorization", true) &&
                                !it.equals("Cookie", true)
                        }
                    }
                    return downloadBoundedImage(resolved, nextHeaders, redirectsLeft - 1, omitRefererOnRetry, profileId, isIncognito)
                }
            }
            if (code == 403 && !omitRefererOnRetry && headers.keys.any { it.equals("Referer", true) }) {
                conn.disconnect()
                conn = null
                return downloadBoundedImage(urlString, headers, redirectsLeft, omitRefererOnRetry = true, profileId = profileId, isIncognito = isIncognito)
            }
            if (code !in 200..299) return null
            val contentType = conn.contentType?.lowercase(Locale.ROOT).orEmpty()
            if (contentType.startsWith("text/html") ||
                contentType.startsWith("application/json") ||
                contentType.startsWith("video/") ||
                contentType.startsWith("audio/")
            ) {
                return null
            }
            val contentLength = conn.contentLengthLong
            if (contentLength > MAX_IMAGE_BYTES) return null

            conn.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_IMAGE_BYTES) return null
                    out.write(buffer, 0, read)
                }
                val bytes = out.toByteArray()
                if (bytes.size >= 32) bytes else null
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun isSameOrigin(urlA: String, urlB: String): Boolean {
        return runCatching {
            val a = java.net.URI(urlA)
            val b = java.net.URI(urlB)
            val sA = a.scheme?.lowercase(Locale.ROOT).orEmpty()
            val sB = b.scheme?.lowercase(Locale.ROOT).orEmpty()
            val pA = if (a.port > 0) a.port else if (sA == "https") 443 else 80
            val pB = if (b.port > 0) b.port else if (sB == "https") 443 else 80
            sA == sB && a.host.equals(b.host, true) && pA == pB
        }.getOrDefault(false)
    }

    internal fun decodeBoundedBitmap(bytes: ByteArray): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val decoded = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                var sample = 1
                while (bounds.outWidth / sample > MAX_PREVIEW_PX || bounds.outHeight / sample > MAX_PREVIEW_PX) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                runCatching {
                    val source = android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
                    android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        val w = info.size.width
                        val h = info.size.height
                        if (w > MAX_PREVIEW_PX || h > MAX_PREVIEW_PX) {
                            val scale = MAX_PREVIEW_PX.toFloat() / maxOf(w, h)
                            decoder.setTargetSize(
                                (w * scale).toInt().coerceAtLeast(16),
                                (h * scale).toInt().coerceAtLeast(16)
                            )
                        }
                    }
                }.getOrNull()
            } else {
                null
            } ?: return null

            if (decoded.width > MAX_PREVIEW_PX || decoded.height > MAX_PREVIEW_PX) {
                val scale = MAX_PREVIEW_PX.toFloat() / maxOf(decoded.width, decoded.height)
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(16),
                    (decoded.height * scale).toInt().coerceAtLeast(16),
                    true
                )
            } else {
                decoded
            }
        } catch (_: Throwable) {
            null
        }
    }
}
