package app.breeze.browser.browser.screenshot

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.WebView
import androidx.annotation.VisibleForTesting
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pixel crop rectangle in bitmap coordinate space.
 */
data class ScreenshotRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

/**
 * Pure Kotlin normalized crop bounds for top/bottom interactive cropping.
 */
data class LongScreenshotCropBounds(
    val topFraction: Float = 0f,
    val bottomFraction: Float = 1f
) {
    val isCropped: Boolean
        get() = topFraction > 0.002f || bottomFraction < 0.998f

    val spanFraction: Float
        get() = (bottomFraction - topFraction).coerceIn(MIN_SPAN_FRACTION, 1f)

    fun updateTop(rawTop: Float): LongScreenshotCropBounds {
        if (rawTop.isNaN()) return this
        val maxTop = (bottomFraction - MIN_SPAN_FRACTION).coerceAtLeast(0f)
        return copy(topFraction = rawTop.coerceIn(0f, maxTop))
    }

    fun updateBottom(rawBottom: Float): LongScreenshotCropBounds {
        if (rawBottom.isNaN()) return this
        val minBottom = (topFraction + MIN_SPAN_FRACTION).coerceAtMost(1f)
        return copy(bottomFraction = rawBottom.coerceIn(minBottom, 1f))
    }

    fun reset(): LongScreenshotCropBounds = LongScreenshotCropBounds()

    fun computePixelRect(bitmapWidth: Int, bitmapHeight: Int): ScreenshotRect {
        val safeW = bitmapWidth.coerceAtLeast(1)
        val safeH = bitmapHeight.coerceAtLeast(1)
        val topPx = (topFraction.coerceIn(0f, 1f) * safeH).roundToInt().coerceIn(0, safeH - 1)
        val bottomPx = (bottomFraction.coerceIn(0f, 1f) * safeH).roundToInt().coerceIn(topPx + 1, safeH)
        return ScreenshotRect(
            left = 0,
            top = topPx,
            width = safeW,
            height = (bottomPx - topPx).coerceAtLeast(1)
        )
    }

    companion object {
        const val MIN_SPAN_FRACTION = 0.08f
    }
}

/**
 * Safe scaled bitmap dimensions honoring max height and total pixel budget.
 */
data class ScreenshotCaptureLayout(
    val sourceWidthPx: Int,
    val sourceHeightPx: Int,
    val outputWidthPx: Int,
    val outputHeightPx: Int,
    val scale: Float,
    val wasTruncated: Boolean
)

data class SavedScreenshotResult(
    val uri: Uri?,
    val displayLocation: String,
    val fileName: String
)

object LongScreenshotEngine {
    const val MAX_CAPTURE_HEIGHT_PX = 14_000
    const val MAX_TOTAL_PIXELS = 12_000_000L
    const val MAX_SCROLL_STEPS = 48
    private const val MIN_OUTPUT_WIDTH_PX = 360
    private const val SHARE_CACHE_DIR = "screenshots"
    private const val SHARE_CACHE_MAX_AGE_MS = 24L * 60L * 60L * 1000L

    /**
     * Computes a memory-safe output bitmap size for a webpage of [sourceWidthPx] x [sourceHeightPx].
     * First caps ultra-long page height, then scales down proportionally if total pixels exceed
     * [maxTotalPixels] so capture never triggers an OutOfMemoryError.
     */
    fun computeSafeCaptureLayout(
        sourceWidthPx: Int,
        sourceHeightPx: Int,
        maxHeightPx: Int = MAX_CAPTURE_HEIGHT_PX,
        maxTotalPixels: Long = MAX_TOTAL_PIXELS
    ): ScreenshotCaptureLayout {
        val safeW = sourceWidthPx.coerceAtLeast(1)
        val rawH = sourceHeightPx.coerceAtLeast(1)
        val clampedH = rawH.coerceAtMost(maxHeightPx.coerceAtLeast(1))
        val wasTruncated = rawH > clampedH

        val rawPixels = safeW.toLong() * clampedH.toLong()
        val scale = if (rawPixels > maxTotalPixels && maxTotalPixels > 0L) {
            val factor = kotlin.math.sqrt(maxTotalPixels.toDouble() / rawPixels.toDouble()).toFloat()
            val minScale = min(1f, MIN_OUTPUT_WIDTH_PX.toFloat() / safeW.toFloat())
            factor.coerceIn(minScale, 1f)
        } else {
            1f
        }

        val outW = max(1, (safeW * scale).roundToInt())
        val outH = max(1, (clampedH * scale).roundToInt())
        return ScreenshotCaptureLayout(
            sourceWidthPx = safeW,
            sourceHeightPx = clampedH,
            outputWidthPx = outW,
            outputHeightPx = outH,
            scale = scale,
            wasTruncated = wasTruncated
        )
    }

    /**
     * Builds a filesystem-safe PNG filename for a saved or shared screenshot.
     */
    fun buildScreenshotFileName(pageTitle: String, timestampMs: Long = System.currentTimeMillis()): String {
        val sanitized = pageTitle
            .trim()
            .replace(Regex("[^a-zA-Z0-9 _-]"), "")
            .replace(Regex("\\s+"), "_")
            .take(28)
            .trim('_')
            .ifBlank { "page" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMs))
        return "Breeze_${sanitized}_$stamp.png"
    }

    /**
     * Crops a bitmap vertically according to [bounds]. Returns a recycled-safe copy.
     */
    fun cropBitmap(source: Bitmap, bounds: LongScreenshotCropBounds): Bitmap {
        val rect = bounds.computePixelRect(source.width, source.height)
        return if (rect.top == 0 && rect.height == source.height && rect.width == source.width) {
            source.copy(source.config ?: Bitmap.Config.ARGB_8888, false)
        } else {
            Bitmap.createBitmap(source, rect.left, rect.top, rect.width, rect.height)
        }
    }

    /**
     * Automatically scrolls [webView] from top to bottom and stitches ONLY the WebView's
     * rendered content into a single continuous Bitmap (excluding browser toolbars, search bar,
     * navigation bar, and status bar). Always restores original scroll offset and scrollbar state.
     */
    suspend fun captureWebViewLongScreenshot(
        webView: WebView,
        onProgress: (Float) -> Unit = {}
    ): Result<Bitmap> = withContext(Dispatchers.Main) {
        val viewWidth = webView.width
        val viewHeight = webView.height
        if (viewWidth <= 0 || viewHeight <= 0) {
            return@withContext Result.failure(
                IllegalStateException("Webpage is not visible yet. Try again after it finishes loading.")
            )
        }

        val savedScrollX = webView.scrollX
        val savedScrollY = webView.scrollY
        val savedVerticalScrollBar = webView.isVerticalScrollBarEnabled
        val savedHorizontalScrollBar = webView.isHorizontalScrollBarEnabled

        var outputBitmap: Bitmap? = null
        var tileBitmap: Bitmap? = null

        try {
            onProgress(0.05f)
            webView.isVerticalScrollBarEnabled = false
            webView.isHorizontalScrollBarEnabled = false

            // Gently nudge lazy-loaded images to load before scrolling through the document.
            evaluateJsSafely(
                webView,
                """
                (function() {
                  try {
                    var imgs = document.querySelectorAll('img[loading="lazy"]');
                    for (var i = 0; i < imgs.length; i++) {
                      imgs[i].loading = 'eager';
                    }
                    var b = document.body;
                    var d = document.documentElement;
                    return Math.max(
                      b ? b.scrollHeight : 0,
                      d ? d.scrollHeight : 0,
                      b ? b.offsetHeight : 0,
                      d ? d.offsetHeight : 0
                    );
                  } catch (e) { return 0; }
                })();
                """.trimIndent()
            )

            // Jump to top first so stitched content always begins at y = 0.
            webView.scrollTo(0, 0)
            delay(140L)
            currentCoroutineContext().ensureActive()

            val measuredCssHeight = measureDocumentCssHeight(webView)
            val viewScale = webView.resources.displayMetrics.density.coerceAtLeast(1f)
            @Suppress("DEPRECATION")
            val contentHeightPx = (webView.contentHeight * webView.scale).roundToInt()
            val jsHeightPx = (measuredCssHeight * viewScale).roundToInt()
            val estimatedTotalHeight = max(viewHeight, max(contentHeightPx, jsHeightPx))

            val maxStepsHeight = viewHeight * MAX_SCROLL_STEPS
            val cappedSourceHeight = min(estimatedTotalHeight, maxStepsHeight)
            val layout = computeSafeCaptureLayout(
                sourceWidthPx = viewWidth,
                sourceHeightPx = cappedSourceHeight
            )

            outputBitmap = try {
                Bitmap.createBitmap(layout.outputWidthPx, layout.outputHeightPx, Bitmap.Config.ARGB_8888)
            } catch (oom: OutOfMemoryError) {
                val fallbackLayout = computeSafeCaptureLayout(
                    sourceWidthPx = viewWidth,
                    sourceHeightPx = min(cappedSourceHeight, 6_000),
                    maxHeightPx = 6_000,
                    maxTotalPixels = 5_000_000L
                )
                Bitmap.createBitmap(fallbackLayout.outputWidthPx, fallbackLayout.outputHeightPx, Bitmap.Config.ARGB_8888)
            }
            val effectiveScaleX = outputBitmap.width.toFloat() / viewWidth.toFloat()
            val effectiveScaleY = outputBitmap.height.toFloat() / layout.sourceHeightPx.toFloat()
            val effectiveScale = min(effectiveScaleX, effectiveScaleY)

            val outputCanvas = Canvas(outputBitmap)
            outputCanvas.drawColor(Color.WHITE)

            tileBitmap = Bitmap.createBitmap(viewWidth, viewHeight, Bitmap.Config.ARGB_8888)
            val tileCanvas = Canvas(tileBitmap)

            val totalSteps = max(1, ceil(layout.sourceHeightPx.toDouble() / viewHeight.toDouble()).toInt())
                .coerceAtMost(MAX_SCROLL_STEPS)

            var currentTopPx = 0
            var stepIndex = 0
            var lastActualScrollY = -1
            var bottomReached = false

            while (stepIndex < totalSteps && currentTopPx < layout.sourceHeightPx && !bottomReached) {
                currentCoroutineContext().ensureActive()

                val targetScrollY = currentTopPx.coerceAtMost(
                    max(0, estimatedTotalHeight - viewHeight)
                )
                webView.scrollTo(0, targetScrollY)

                // Wait for layout & lazy-loaded images to settle smoothly without freezing UI.
                val settleMs = if (totalSteps > 12) 115L else 155L
                delay(settleMs)
                currentCoroutineContext().ensureActive()

                val actualScrollY = webView.scrollY
                if (stepIndex > 0 && actualScrollY <= lastActualScrollY) {
                    bottomReached = true
                    break
                }

                // Draw strictly the WebView's own viewport translated by current scroll offset.
                tileCanvas.drawColor(Color.WHITE)
                tileCanvas.save()
                tileCanvas.translate(-webView.scrollX.toFloat(), -actualScrollY.toFloat())
                webView.draw(tileCanvas)
                tileCanvas.restore()

                val alreadyCapturedPx = if (stepIndex == 0) 0 else lastActualScrollY + viewHeight
                val overlapTopInTilePx = (alreadyCapturedPx - actualScrollY).coerceIn(0, viewHeight)
                val remainingSourcePx = (layout.sourceHeightPx - max(alreadyCapturedPx, actualScrollY))
                    .coerceAtLeast(0)
                val usableTileHeightPx = min(viewHeight - overlapTopInTilePx, remainingSourcePx)

                if (usableTileHeightPx > 0) {
                    val destTopPx = (max(alreadyCapturedPx, actualScrollY)) * effectiveScale
                    val destBottomPx = (max(alreadyCapturedPx, actualScrollY) + usableTileHeightPx) * effectiveScale
                    val srcRect = Rect(0, overlapTopInTilePx, viewWidth, overlapTopInTilePx + usableTileHeightPx)
                    val dstRect = RectF(0f, destTopPx, outputBitmap.width.toFloat(), destBottomPx)
                    outputCanvas.drawBitmap(tileBitmap, srcRect, dstRect, null)
                }

                val capturedBottomPx = actualScrollY + viewHeight
                if (capturedBottomPx >= layout.sourceHeightPx || !webView.canScrollVertically(1)) {
                    bottomReached = true
                    currentTopPx = capturedBottomPx
                } else {
                    currentTopPx = capturedBottomPx
                }

                lastActualScrollY = actualScrollY
                stepIndex++
                val progress = 0.08f + (0.88f * (stepIndex.toFloat() / totalSteps.toFloat())).coerceIn(0f, 0.88f)
                onProgress(progress)
            }

            // Trim unused trailing space if page ended slightly shorter than initial estimate.
            val finalSourceHeight = max(viewHeight, min(layout.sourceHeightPx, lastActualScrollY + viewHeight))
            val finalOutputHeight = (finalSourceHeight * effectiveScale).roundToInt().coerceIn(1, outputBitmap.height)
            val finalBitmap = if (finalOutputHeight < outputBitmap.height - 8) {
                val trimmed = Bitmap.createBitmap(outputBitmap, 0, 0, outputBitmap.width, finalOutputHeight)
                outputBitmap.recycle()
                outputBitmap = null
                trimmed
            } else {
                val result = outputBitmap
                outputBitmap = null
                result
            }

            onProgress(1f)
            Result.success(finalBitmap)
        } catch (ce: CancellationException) {
            outputBitmap?.recycle()
            throw ce
        } catch (oom: OutOfMemoryError) {
            outputBitmap?.recycle()
            Result.failure(IllegalStateException("This webpage is too large to capture in memory.", oom))
        } catch (err: Throwable) {
            outputBitmap?.recycle()
            Result.failure(err)
        } finally {
            tileBitmap?.recycle()
            runCatching {
                webView.isVerticalScrollBarEnabled = savedVerticalScrollBar
                webView.isHorizontalScrollBarEnabled = savedHorizontalScrollBar
                webView.scrollTo(savedScrollX, savedScrollY)
            }
        }
    }

    private suspend fun measureDocumentCssHeight(webView: WebView): Int {
        val raw = evaluateJsSafely(
            webView,
            """
            (function() {
              try {
                var b = document.body;
                var d = document.documentElement;
                return Math.max(
                  b ? b.scrollHeight : 0,
                  d ? d.scrollHeight : 0,
                  b ? b.offsetHeight : 0,
                  d ? d.offsetHeight : 0
                );
              } catch (e) { return 0; }
            })();
            """.trimIndent()
        )
        return raw?.trim()?.toDoubleOrNull()?.roundToInt() ?: 0
    }

    private suspend fun evaluateJsSafely(webView: WebView, script: String): String? {
        return withTimeoutOrNull(900L) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    webView.evaluateJavascript(script) { result ->
                        if (cont.isActive) cont.resume(result)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    /**
     * Saves the screenshot PNG directly into the phone's shared `Pictures/Screenshots` folder
     * so it appears immediately in Gallery and File Manager apps.
     * - API 29+: uses MediaStore.Images.Media with universally allowed `Pictures/Screenshots`
     *   (zero runtime storage permission required).
     * - API 26–28: writes to public `Pictures/Screenshots` (requires `WRITE_EXTERNAL_STORAGE`)
     *   and triggers MediaScannerConnection.
     */
    suspend fun saveScreenshotToGallery(
        context: Context,
        bitmap: Bitmap,
        pageTitle: String
    ): Result<SavedScreenshotResult> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = buildScreenshotFileName(pageTitle)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val candidatePaths = listOf(
                    "${Environment.DIRECTORY_PICTURES}/Screenshots",
                    "${Environment.DIRECTORY_PICTURES}/Breeze",
                    Environment.DIRECTORY_PICTURES
                )
                var lastError: Throwable? = null
                for (relativePath in candidatePaths) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = try {
                        resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    } catch (err: Throwable) {
                        lastError = err
                        continue
                    } ?: continue

                    try {
                        resolver.openOutputStream(uri, "w")?.use { stream ->
                            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                                "Failed to encode screenshot PNG"
                            }
                            stream.flush()
                        } ?: throw IllegalStateException("Could not open screenshot output stream")
                        val publishValues = ContentValues().apply {
                            put(MediaStore.Images.Media.IS_PENDING, 0)
                        }
                        resolver.update(uri, publishValues, null, null)
                        return@runCatching SavedScreenshotResult(
                            uri = uri,
                            displayLocation = relativePath,
                            fileName = fileName
                        )
                    } catch (err: Throwable) {
                        runCatching { resolver.delete(uri, null, null) }
                        lastError = err
                    }
                }
                throw lastError ?: IllegalStateException("Could not save screenshot to Pictures/Screenshots")
            } else {
                if (app.breeze.browser.browser.PublicMediaStorageHelper.needsLegacyWritePermission(context)) {
                    throw SecurityException("Storage permission is required to save screenshots")
                }
                @Suppress("DEPRECATION")
                val picturesRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val targetDir = File(picturesRoot, "Screenshots").apply {
                    if (!exists()) mkdirs()
                }
                if (!targetDir.exists()) {
                    throw IllegalStateException("Could not access Pictures/Screenshots folder")
                }
                val targetFile = app.breeze.browser.browser.PublicMediaStorageHelper.resolveUniquePublicFile(
                    targetDir,
                    fileName
                )
                FileOutputStream(targetFile).use { stream ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        "Failed to encode screenshot PNG"
                    }
                    stream.flush()
                    runCatching { stream.fd.sync() }
                }
                runCatching {
                    android.media.MediaScannerConnection.scanFile(
                        context,
                        arrayOf(targetFile.absolutePath),
                        arrayOf("image/png"),
                        null
                    )
                }
                SavedScreenshotResult(
                    uri = Uri.fromFile(targetFile),
                    displayLocation = "Pictures/Screenshots",
                    fileName = targetFile.name
                )
            }
        }
    }

    /**
     * Writes the screenshot PNG into `cacheDir/screenshots/` and returns a FileProvider URI
     * suitable for [Intent.ACTION_SEND].
     */
    suspend fun prepareShareScreenshotUri(
        context: Context,
        bitmap: Bitmap,
        pageTitle: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheFolder = File(context.cacheDir, SHARE_CACHE_DIR).apply { mkdirs() }
            cleanupOldShareCacheFiles(cacheFolder)
            val file = File(cacheFolder, buildScreenshotFileName(pageTitle))
            FileOutputStream(file).use { stream ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    "Failed to encode screenshot PNG for sharing"
                }
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }
    }

    fun launchShareScreenshot(context: Context, uri: Uri, pageTitle: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            if (pageTitle.isNotBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, pageTitle)
            }
            clipData = ClipData.newRawUri("Long screenshot", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val chooser = Intent.createChooser(shareIntent, "Share screenshot").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }

    @VisibleForTesting
    internal fun cleanupOldShareCacheFiles(
        folder: File,
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = SHARE_CACHE_MAX_AGE_MS
    ) {
        folder.listFiles()?.forEach { file ->
            if (file.isFile && (nowMs - file.lastModified()) > maxAgeMs) {
                runCatching { file.delete() }
            }
        }
    }
}
