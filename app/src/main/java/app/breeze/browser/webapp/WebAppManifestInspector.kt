package app.breeze.browser.webapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.webkit.WebView
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.BoundedStreamReader
import app.breeze.browser.data.FaviconLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Detects real W3C Web App Manifest metadata, HTML app-name meta tags, apple-touch-icons,
 * and favicons from either a live [WebView] or an HTTP fetch fallback, downloads bounded icons
 * cleanly, and persists custom icons selected via the zero-permission Photo Picker.
 */
object WebAppManifestInspector {

    private const val MAX_MANIFEST_BYTES = 256_000
    private const val MAX_ICON_BYTES = 1_024_000
    private const val MAX_ICON_PX = 512
    private const val MAX_REDIRECTS = 4
    private const val CONNECT_TIMEOUT_MS = 6000
    private const val READ_TIMEOUT_MS = 6000

    private const val DOM_PROBE_JS = """
        (function() {
          try {
            var manifestEl = document.querySelector('link[rel="manifest" i]');
            var manifestHref = manifestEl ? (manifestEl.href || manifestEl.getAttribute('href') || '') : '';
            var metaContent = function(sel) {
              var el = document.querySelector(sel);
              return el ? String(el.getAttribute('content') || '').trim() : '';
            };
            var siteName = metaContent('meta[name="application-name" i]')
              || metaContent('meta[name="apple-mobile-web-app-title" i]')
              || metaContent('meta[property="og:site_name" i]');
            var themeColor = metaContent('meta[name="theme-color" i]');
            var icons = [];
            var linkNodes = document.querySelectorAll('link[rel*="icon" i], link[rel*="apple-touch-icon" i]');
            for (var i = 0; i < linkNodes.length; i++) {
              var ln = linkNodes[i];
              var href = ln.href || ln.getAttribute('href') || '';
              if (!href) continue;
              icons.push({
                url: String(href),
                sizes: String(ln.getAttribute('sizes') || ''),
                type: String(ln.getAttribute('type') || ''),
                purpose: String(ln.getAttribute('rel') || '').toLowerCase().indexOf('apple-touch-icon') >= 0 ? 'maskable' : 'any'
              });
            }
            return JSON.stringify({
              title: String(document.title || '').trim(),
              siteName: siteName,
              manifestHref: String(manifestHref),
              themeColor: themeColor,
              icons: icons.slice(0, 20)
            });
          } catch (e) {
            return '{}';
          }
        })();
    """

    private data class DomProbeResult(
        val title: String = "",
        val siteName: String = "",
        val manifestHref: String = "",
        val themeColor: String = "",
        val icons: List<WebAppIconCandidate> = emptyList()
    )

    suspend fun inspectForInstall(
        context: Context,
        webView: WebView?,
        pageUrl: String,
        fallbackTitle: String,
        existingApp: InstalledWebApp? = null
    ): WebAppDraft {
        val originHost = UrlUtils.canonicalHost(pageUrl).ifBlank {
            InstalledWebApp.parseHttpUri(pageUrl)?.host?.let(InstalledWebApp::normalizeHost).orEmpty()
        }
        val probe = if (webView != null && runCatching { webView.settings.javaScriptEnabled }.getOrDefault(false)) {
            evaluateDomProbe(webView, pageUrl)
        } else {
            DomProbeResult(title = fallbackTitle)
        }
        val metadata = withContext(Dispatchers.IO) {
            fetchMetadata(pageUrl, fallbackTitle, originHost, probe)
        }

        val appId = existingApp?.id ?: WebAppRules.stableAppId(metadata.startUrl)
        val detectedIconFile = WebAppStore.detectedIconFile(context, appId)
        val bestIconResult = withContext(Dispatchers.IO) {
            downloadBestIcon(context, pageUrl, metadata.icons, detectedIconFile)
        }

        val detectedIconPath = bestIconResult?.first ?: existingApp?.detectedIconPath?.takeIf { File(it).exists() }
        val detectedIconUrl = bestIconResult?.second ?: existingApp?.detectedIconUrl
        val candidateUrls = metadata.icons.map { it.url }.distinct().take(12)

        return WebAppDraft(
            existingAppId = existingApp?.id,
            pageUrl = pageUrl,
            startUrl = metadata.startUrl,
            scope = metadata.scope,
            originHost = originHost,
            name = existingApp?.customName?.takeIf { it.isNotBlank() } ?: metadata.preferredName,
            detectedName = metadata.preferredName,
            manifestUrl = metadata.manifestUrl,
            detectedIconPath = detectedIconPath,
            detectedIconUrl = detectedIconUrl,
            selectedIconPath = if (existingApp?.customIconSelected == true && existingApp.iconPath?.let { File(it).exists() } == true) {
                existingApp.iconPath
            } else {
                detectedIconPath
            },
            selectedIconUrl = if (existingApp?.customIconSelected == true) null else detectedIconUrl,
            customIconSelected = existingApp?.customIconSelected == true,
            candidateIconUrls = candidateUrls,
            fullScreen = existingApp?.fullScreen ?: true,
            standalone = existingApp?.standalone ?: true,
            openExternalSeparately = existingApp?.openExternalSeparately ?: true,
            isolatedData = existingApp?.isolatedData ?: false,
            themeColorHex = metadata.themeColorHex ?: existingApp?.themeColorHex,
            backgroundColorHex = metadata.backgroundColorHex ?: existingApp?.backgroundColorHex,
            hasValidManifest = metadata.hasValidManifest
        )
    }

    private suspend fun evaluateDomProbe(webView: WebView, pageUrl: String): DomProbeResult =
        suspendCancellableCoroutine { cont ->
            try {
                webView.evaluateJavascript(DOM_PROBE_JS) { raw ->
                    val parsed = parseDomProbe(raw, pageUrl)
                    if (cont.isActive) cont.resume(parsed)
                }
            } catch (_: Throwable) {
                if (cont.isActive) cont.resume(DomProbeResult())
            }
        }

    private fun parseDomProbe(rawEvalResult: String?, pageUrl: String): DomProbeResult {
        if (rawEvalResult.isNullOrBlank() || rawEvalResult == "null") return DomProbeResult()
        return try {
            val decoded = JSONTokener(rawEvalResult).nextValue()
            val jsonStr = decoded as? String ?: return DomProbeResult()
            val obj = JSONObject(jsonStr)
            val iconList = mutableListOf<WebAppIconCandidate>()
            val arr = obj.optJSONArray("icons")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val resolved = WebAppRules.resolveHttpUrl(pageUrl, item.optString("url")) ?: continue
                    val sizes = item.optString("sizes").trim()
                    iconList.add(
                        WebAppIconCandidate(
                            url = resolved,
                            sizes = sizes,
                            type = item.optString("type").trim(),
                            purpose = item.optString("purpose").trim().ifBlank { "any" },
                            maxDimensionPx = WebAppRules.parseMaxIconDimension(sizes)
                        )
                    )
                }
            }
            DomProbeResult(
                title = obj.optString("title").trim(),
                siteName = obj.optString("siteName").trim(),
                manifestHref = WebAppRules.resolveHttpUrl(pageUrl, obj.optString("manifestHref")).orEmpty(),
                themeColor = obj.optString("themeColor").trim(),
                icons = iconList
            )
        } catch (_: Exception) {
            DomProbeResult()
        }
    }

    private fun fetchMetadata(
        pageUrl: String,
        fallbackTitle: String,
        originHost: String,
        probe: DomProbeResult
    ): WebAppManifestMetadata {
        val baseFallbackName = probe.siteName
            .ifBlank { probe.title }
            .ifBlank { fallbackTitle.trim() }
            .ifBlank { originHost }

        val fallbackIconCandidates = buildList {
            addAll(probe.icons)
            if (originHost.isNotEmpty()) {
                add(WebAppIconCandidate("https://$originHost/apple-touch-icon.png", sizes = "180x180", type = "image/png", purpose = "maskable", maxDimensionPx = 180))
                add(WebAppIconCandidate("https://$originHost/favicon.ico", sizes = "48x48", type = "image/x-icon", purpose = "any", maxDimensionPx = 48))
                add(WebAppIconCandidate("https://www.google.com/s2/favicons?sz=256&domain=$originHost", sizes = "256x256", type = "image/png", purpose = "any", maxDimensionPx = 256))
            }
        }

        val manifestUrl = probe.manifestHref.takeIf { it.isNotBlank() }
        if (manifestUrl != null) {
            val manifestBody = downloadText(manifestUrl, MAX_MANIFEST_BYTES)
            if (!manifestBody.isNullOrBlank()) {
                val parsed = WebAppRules.parseManifestJson(
                    manifestJson = manifestBody,
                    manifestUrl = manifestUrl,
                    pageUrl = pageUrl,
                    fallbackTitle = baseFallbackName,
                    fallbackHost = originHost,
                    extraIcons = fallbackIconCandidates
                )
                if (parsed != null) return parsed
            }
        }

        return WebAppManifestMetadata(
            pageUrl = pageUrl,
            startUrl = pageUrl,
            scope = "",
            originHost = originHost,
            name = baseFallbackName,
            shortName = baseFallbackName,
            manifestUrl = manifestUrl,
            themeColorHex = WebAppRules.normalizeColorHex(probe.themeColor),
            backgroundColorHex = null,
            icons = WebAppRules.rankIconCandidates(fallbackIconCandidates),
            hasValidManifest = false
        )
    }

    private fun downloadBestIcon(
        context: Context,
        pageUrl: String,
        candidates: List<WebAppIconCandidate>,
        targetFile: File
    ): Pair<String, String>? {
        for (cand in candidates) {
            if (cand.type.contains("svg", true) || cand.url.endsWith(".svg", true)) continue
            val bmp = downloadBitmap(cand.url) ?: continue
            val saved = saveSquarePng(bmp, targetFile)
            bmp.recycle()
            if (saved) return targetFile.absolutePath to cand.url
        }
        // Fallback to existing FaviconLoader cache/fetcher.
        val cached = FaviconLoader.getCached(pageUrl)
        if (cached != null) {
            val copy = cached.copy(Bitmap.Config.ARGB_8888, false)
            if (copy != null) {
                val saved = saveSquarePng(copy, targetFile)
                copy.recycle()
                if (saved) return targetFile.absolutePath to "favicon://cached"
            }
        }
        return null
    }

    suspend fun downloadCandidateIcon(
        context: Context,
        appId: String,
        iconUrl: String
    ): String? = withContext(Dispatchers.IO) {
        val bmp = downloadBitmap(iconUrl) ?: return@withContext null
        val target = File(WebAppStore.appDir(context, appId), "candidate_${System.currentTimeMillis()}.png")
        val saved = saveSquarePng(bmp, target)
        bmp.recycle()
        if (saved) target.absolutePath else null
    }

    suspend fun saveCustomIconFromUri(
        context: Context,
        appId: String,
        sourceUri: Uri
    ): String? = withContext(Dispatchers.IO) {
        var decoded: Bitmap? = null
        try {
            decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching {
                    val src = ImageDecoder.createSource(context.contentResolver, sourceUri)
                    ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val w = info.size.width
                        val h = info.size.height
                        if (w > MAX_ICON_PX || h > MAX_ICON_PX) {
                            val ratio = MAX_ICON_PX.toFloat() / maxOf(w, h).coerceAtLeast(1)
                            decoder.setTargetSize(
                                (w * ratio).toInt().coerceAtLeast(1),
                                (h * ratio).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                }.getOrNull()
            } else null

            if (decoded == null) {
                val tmp = File(context.cacheDir, "webapp_icon_pick_${System.currentTimeMillis()}.tmp")
                try {
                    context.contentResolver.openInputStream(sourceUri)?.use { input ->
                        FileOutputStream(tmp).use { out -> input.copyTo(out) }
                    }
                    if (tmp.exists() && tmp.length() > 0L) {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(tmp.absolutePath, bounds)
                        var sample = 1
                        while (bounds.outWidth / sample > MAX_ICON_PX || bounds.outHeight / sample > MAX_ICON_PX) {
                            sample *= 2
                        }
                        decoded = BitmapFactory.decodeFile(
                            tmp.absolutePath,
                            BitmapFactory.Options().apply { inSampleSize = sample }
                        )
                    }
                } finally {
                    runCatching { if (tmp.exists()) tmp.delete() }
                }
            }

            val src = decoded ?: return@withContext null
            val target = File(WebAppStore.appDir(context, appId), "custom_${System.currentTimeMillis()}.png")
            val ok = saveSquarePng(src, target)
            if (ok) target.absolutePath else null
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { decoded?.recycle() }
        }
    }

    suspend fun commitIconSelection(
        context: Context,
        appId: String,
        sourcePath: String?
    ): String? = withContext(Dispatchers.IO) {
        if (sourcePath.isNullOrBlank()) return@withContext null
        val src = File(sourcePath)
        if (!src.exists()) return@withContext null
        val dest = WebAppStore.customIconFile(context, appId)
        return@withContext try {
            if (src.absolutePath != dest.absolutePath) {
                src.copyTo(dest, overwrite = true)
            }
            dest.absolutePath
        } catch (_: Exception) {
            src.absolutePath
        }
    }

    suspend fun loadPreviewBitmap(path: String?, reqPx: Int = 192): Bitmap? = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext null
        val file = File(path)
        if (!file.exists()) return@withContext null
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > reqPx * 2 || bounds.outHeight / sample > reqPx * 2) {
                sample *= 2
            }
            BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (_: Throwable) {
            null
        }
    }

    fun generateFallbackIconBitmap(name: String, themeColorHex: String? = null, sizePx: Int = 192): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgColor = themeColorHex?.let { runCatching { Color.parseColor(it) }.getOrNull() }
            ?: Color.parseColor("#2563EB")
        canvas.drawColor(bgColor)
        val letter = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "W"
        val lum = 0.299 * Color.red(bgColor) + 0.587 * Color.green(bgColor) + 0.114 * Color.blue(bgColor)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (lum > 160) Color.parseColor("#111827") else Color.WHITE
            textSize = sizePx * 0.46f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val bounds = Rect()
        textPaint.getTextBounds(letter, 0, letter.length, bounds)
        canvas.drawText(letter, sizePx / 2f, sizePx / 2f - bounds.exactCenterY(), textPaint)
        return bmp
    }

    private fun saveSquarePng(src: Bitmap, targetFile: File): Boolean {
        return try {
            targetFile.parentFile?.mkdirs()
            val outSize = minOf(maxOf(src.width, src.height), MAX_ICON_PX).coerceAtLeast(96)
            val square = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(square)
            val scale = minOf(outSize.toFloat() / src.width.coerceAtLeast(1), outSize.toFloat() / src.height.coerceAtLeast(1))
            val drawW = src.width * scale
            val drawH = src.height * scale
            val left = (outSize - drawW) / 2f
            val top = (outSize - drawH) / 2f
            val dst = android.graphics.RectF(left, top, left + drawW, top + drawH)
            canvas.drawBitmap(src, null, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            FileOutputStream(targetFile).use { out ->
                square.compress(Bitmap.CompressFormat.PNG, 96, out)
            }
            square.recycle()
            targetFile.exists() && targetFile.length() > 0L
        } catch (_: Throwable) {
            false
        }
    }

    private fun downloadText(urlString: String, maxBytes: Int, redirectsLeft: Int = MAX_REDIRECTS): String? {
        if (!FaviconLoader.isAllowedFaviconUrl(urlString)) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("Accept", "application/manifest+json, application/json;q=0.9, */*;q=0.5")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) BreezeBrowser")
            }
            val code = conn.responseCode
            if (code in 300..399 && redirectsLeft > 0) {
                val loc = conn.getHeaderField("Location")?.trim()
                if (!loc.isNullOrBlank()) {
                    val resolved = URI(urlString).resolve(loc).toString()
                    conn.disconnect()
                    conn = null
                    return if (FaviconLoader.isSafeRedirect(urlString, resolved)) {
                        downloadText(resolved, maxBytes, redirectsLeft - 1)
                    } else null
                }
            }
            if (code !in 200..299) return null
            val contentType = conn.contentType?.lowercase(Locale.ROOT).orEmpty()
            if (contentType.startsWith("image/") || contentType.startsWith("video/") || contentType.startsWith("audio/")) {
                return null
            }
            conn.inputStream.use { input ->
                val bytes = BoundedStreamReader.readBytesOrNull(input, maxBytes) ?: return null
                bytes.toString(Charsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun downloadBitmap(urlString: String, redirectsLeft: Int = MAX_REDIRECTS): Bitmap? {
        if (!FaviconLoader.isAllowedFaviconUrl(urlString)) return null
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
                    return if (FaviconLoader.isSafeRedirect(urlString, resolved)) {
                        downloadBitmap(resolved, redirectsLeft - 1)
                    } else null
                }
            }
            if (code !in 200..299) return null
            val contentType = conn.contentType?.lowercase(Locale.ROOT).orEmpty()
            if (contentType.startsWith("text/html") || contentType.startsWith("application/json")) return null
            if (conn.contentLengthLong > MAX_ICON_BYTES) return null
            val bytes = conn.inputStream.use { BoundedStreamReader.readBytesOrNull(it, MAX_ICON_BYTES) } ?: return null
            if (bytes.size < 32) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth < 16 || bounds.outHeight < 16) return null
            var sample = 1
            while (bounds.outWidth / sample > MAX_ICON_PX || bounds.outHeight / sample > MAX_ICON_PX) {
                sample *= 2
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
