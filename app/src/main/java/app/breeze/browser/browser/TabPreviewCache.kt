package app.breeze.browser.browser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.breeze.browser.data.BrowserTab
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * Bounded in-memory + disk WebView snapshot cache for Recent Style tab previews.
 * - Normal tabs persist compressed RGB_565 JPEG previews under filesDir/tab_previews/<profileId>/
 *   so last viewed pages survive process kill/restart without falling back to blank placeholders.
 * - Incognito tabs are strictly RAM-only and are never written to disk (any stray disk file is purged).
 */
object TabPreviewCache {
    private const val DEFAULT_MAX_MEMORY_BYTES = 6 * 1024 * 1024
    private const val LOW_RAM_MAX_MEMORY_BYTES = 3 * 1024 * 1024
    private const val MAX_PORTRAIT_WIDTH_PX = 480
    private const val MAX_PORTRAIT_HEIGHT_PX = 760
    private const val MAX_LANDSCAPE_WIDTH_PX = 640
    private const val MAX_LANDSCAPE_HEIGHT_PX = 420
    private const val DISK_JPEG_QUALITY = 82
    private const val PREVIEWS_DIR = "tab_previews"

    private val ioExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "breeze-tab-preview-io").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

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
        bumpVersionOnMain()
    }

    fun cachedSizeBytes(): Int = cache.size()

    fun get(tabId: Long): Bitmap? = cache.get(tabId)

    internal fun putForTests(tabId: Long, bitmap: Bitmap) {
        cache.put(tabId, bitmap)
        bumpVersionOnMain()
    }

    internal fun sanitizeProfileKey(profileId: String): String {
        val cleaned = profileId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return cleaned.ifBlank { "default" }
    }

    internal fun previewDir(context: Context, profileId: String): File =
        File(File(context.filesDir, PREVIEWS_DIR), sanitizeProfileKey(profileId))

    internal fun previewFile(context: Context, profileId: String, tabId: Long): File =
        File(previewDir(context, profileId), "tab_$tabId.jpg")

    private fun bumpVersionOnMain() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            version++
        } else {
            mainHandler.post { version++ }
        }
    }

    fun capture(
        tabId: Long,
        webView: WebView?,
        isIncognito: Boolean = false,
        context: Context? = null,
        profileId: String = "personal"
    ) {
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
            bumpVersionOnMain()

            val appContext = context?.applicationContext
            if (appContext != null) {
                if (isIncognito) {
                    // Never write Incognito previews to disk; also delete any stale file if present.
                    ioExecutor.execute {
                        runCatching { previewFile(appContext, profileId, tabId).delete() }
                    }
                } else {
                    persistBitmapAsync(appContext, profileId, tabId, bmp)
                }
            }
        } catch (_: Exception) {
            // Skip snapshot quietly if WebView isn't ready for software draw.
        }
    }

    internal fun persistBitmapSync(
        context: Context,
        profileId: String,
        tabId: Long,
        bitmap: Bitmap,
        isIncognito: Boolean
    ): Boolean {
        val target = previewFile(context, profileId, tabId)
        if (isIncognito) {
            runCatching { target.delete() }
            return false
        }
        return runCatching {
            val dir = target.parentFile ?: return@runCatching false
            if (!dir.exists()) dir.mkdirs()
            val tmp = File(dir, "${target.name}.tmp")
            var ok = FileOutputStream(tmp).use { out ->
                val direct = bitmap.compress(Bitmap.CompressFormat.JPEG, DISK_JPEG_QUALITY, out)
                if (direct) out.flush()
                direct
            }
            if (!ok && !bitmap.isRecycled && bitmap.config != Bitmap.Config.ARGB_8888) {
                val argbCopy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                if (argbCopy != null) {
                    try {
                        ok = FileOutputStream(tmp, false).use { out ->
                            val fallback = argbCopy.compress(Bitmap.CompressFormat.JPEG, DISK_JPEG_QUALITY, out)
                            if (fallback) out.flush()
                            fallback
                        }
                    } finally {
                        argbCopy.recycle()
                    }
                }
            }
            if (!ok) {
                tmp.delete()
                return@runCatching false
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
    }

    private fun persistBitmapAsync(
        context: Context,
        profileId: String,
        tabId: Long,
        bitmap: Bitmap
    ) {
        ioExecutor.execute {
            persistBitmapSync(context, profileId, tabId, bitmap, isIncognito = false)
        }
    }

    fun preloadProfile(
        context: Context,
        profileId: String,
        tabs: List<BrowserTab>
    ) {
        val appContext = context.applicationContext
        val normalTabs = tabs.filter { !it.isIncognito && !it.isHome }
        val keepIds = normalTabs.map { it.id }.toSet()
        ioExecutor.execute {
            preloadProfileSync(appContext, profileId, keepIds)
        }
    }

    internal fun preloadProfileSync(
        context: Context,
        profileId: String,
        normalNonHomeTabIds: Set<Long>
    ): Int {
        val dir = previewDir(context, profileId)
        if (!dir.isDirectory) return 0
        var loadedCount = 0
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        dir.listFiles()?.forEach { file ->
            val name = file.name
            if (name.endsWith(".tmp")) {
                runCatching { file.delete() }
                return@forEach
            }
            val parsedId = name.removePrefix("tab_").removeSuffix(".jpg").toLongOrNull()
            if (parsedId == null || parsedId !in normalNonHomeTabIds) {
                runCatching { file.delete() }
                return@forEach
            }
            if (cache.get(parsedId) == null) {
                val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
                if (decoded != null) {
                    cache.put(parsedId, decoded)
                    loadedCount++
                }
            }
        }
        if (loadedCount > 0) {
            bumpVersionOnMain()
        }
        return loadedCount
    }

    fun remove(
        tabId: Long,
        context: Context? = null,
        profileId: String? = null
    ) {
        if (cache.remove(tabId) != null) {
            bumpVersionOnMain()
        }
        val appContext = context?.applicationContext
        if (appContext != null && !profileId.isNullOrBlank()) {
            ioExecutor.execute {
                runCatching { previewFile(appContext, profileId, tabId).delete() }
            }
        }
    }

    fun clear(
        context: Context? = null,
        profileId: String? = null
    ) {
        cache.evictAll()
        bumpVersionOnMain()
        val appContext = context?.applicationContext
        if (appContext != null && !profileId.isNullOrBlank()) {
            ioExecutor.execute {
                runCatching { previewDir(appContext, profileId).deleteRecursively() }
            }
        }
    }
}
