package app.breeze.browser.browser

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Lightweight bounded in-memory WebView snapshot cache for Recent Style tab previews.
 * Uses RGB_565 bitmaps capped at 480px wide to keep RAM usage minimal.
 */
object TabPreviewCache {
    private const val DEFAULT_MAX_MEMORY_BYTES = 6 * 1024 * 1024
    private const val LOW_RAM_MAX_MEMORY_BYTES = 3 * 1024 * 1024
    private const val MAX_PORTRAIT_WIDTH_PX = 480
    private const val MAX_PORTRAIT_HEIGHT_PX = 760
    private const val MAX_LANDSCAPE_WIDTH_PX = 640
    private const val MAX_LANDSCAPE_HEIGHT_PX = 420

    private val cache = object : LruCache<Long, Bitmap>(DEFAULT_MAX_MEMORY_BYTES) {
        override fun sizeOf(key: Long, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    var version by mutableIntStateOf(0)
        private set

    fun configureForLowRam(isLowRam: Boolean) {
        val target = if (isLowRam) LOW_RAM_MAX_MEMORY_BYTES else DEFAULT_MAX_MEMORY_BYTES
        runCatching { cache.resize(target) }
    }

    fun trimMemory(clearAll: Boolean) {
        if (clearAll) {
            cache.evictAll()
        } else {
            runCatching { cache.trimToSize(cache.maxSize() / 2) }
        }
        version++
    }

    fun cachedSizeBytes(): Int = cache.size()

    fun get(tabId: Long): Bitmap? = cache.get(tabId)

    internal fun putForTests(tabId: Long, bitmap: Bitmap) {
        cache.put(tabId, bitmap)
        version++
    }

    fun capture(tabId: Long, webView: WebView?) {
        if (webView == null) return
        val srcW = webView.width
        val srcH = webView.height
        if (srcW <= 32 || srcH <= 32) return
        try {
            val isLandscape = srcW > srcH
            val maxW = if (isLandscape) MAX_LANDSCAPE_WIDTH_PX else MAX_PORTRAIT_WIDTH_PX
            val maxH = if (isLandscape) MAX_LANDSCAPE_HEIGHT_PX else MAX_PORTRAIT_HEIGHT_PX
            val scale = (maxW.toFloat() / srcW.toFloat()).coerceAtMost(1f)
            val dstW = (srcW * scale).toInt().coerceIn(64, maxW)
            val dstH = (srcH * scale).toInt().coerceIn(64, maxH)
            val bmp = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bmp)
            canvas.scale(scale, scale)
            canvas.translate(-webView.scrollX.toFloat(), -webView.scrollY.toFloat())
            webView.draw(canvas)
            cache.put(tabId, bmp)
            version++
        } catch (_: Exception) {
            // Skip snapshot quietly if WebView isn't ready for software draw.
        }
    }

    fun remove(tabId: Long) {
        if (cache.remove(tabId) != null) {
            version++
        }
    }

    fun clear() {
        cache.evictAll()
        version++
    }
}
