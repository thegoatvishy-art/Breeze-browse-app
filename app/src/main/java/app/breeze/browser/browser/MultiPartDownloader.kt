package app.breeze.browser.browser

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import app.breeze.browser.data.DownloadSettingsState
import app.breeze.browser.data.GrabberCategory
import app.breeze.browser.data.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray

data class LinkProbeResult(
    val url: String,
    val fileName: String,
    val extension: String,
    val mimeType: String,
    val contentLength: Long,
    val supportsRange: Boolean,
    val ok: Boolean,
    val error: String = ""
)

data class DownloadProgressUpdate(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val partsProgress: List<Float>,
    val resumable: Boolean,
    val filePath: String = ""
)

/**
 * Built-in parallel multi-part HTTP/HTTPS download engine.
 * - Sends real browser User-Agent, Referer, Origin, and WebView CookieManager cookies
 * - Follows HTTP <-> HTTPS & relative 301/302/303/307/308 redirects manually while preserving headers
 * - Probes with HEAD and falls back to GET Range: bytes=0-0 for servers blocking HEAD
 * - Rejects HTML challenge/error pages when downloading binary/media files (prevents 3KB fake .mkv files)
 * - Strictly requires HTTP 206 Partial Content for multi-part downloads, falling back to single-stream on 200
 * - Supports live instantaneous sliding-window speed calculation and resumable partial transfers
 */
object MultiPartDownloader {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 10

    const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val BINARY_EXTENSIONS = setOf(
        "MKV", "MP4", "WEBM", "MOV", "AVI", "FLV", "M4V", "WMV", "TS",
        "MP3", "M4A", "FLAC", "WAV", "OGG", "AAC", "OPUS",
        "ZIP", "RAR", "7Z", "TAR", "GZ", "BZ2", "XZ", "ISO",
        "APK", "XAPK", "APKS", "EXE", "DMG", "MSI", "DEB",
        "PDF", "DOC", "DOCX", "XLS", "XLSX", "PPT", "PPTX",
        "PNG", "JPG", "JPEG", "WEBP", "GIF", "AVIF", "BMP"
    )

    private data class OpenConnectionResult(
        val connection: HttpURLConnection,
        val finalUrl: String,
        val responseCode: Int
    )

    private class RangeNotSupportedException : RuntimeException("Server ignored Range header")

    fun isOnWifi(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: Throwable) {
            true
        }
    }

    fun isOnline(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            true
        }
    }

    /**
     * Returns true when the active connection is mobile data or a Wi-Fi network flagged as metered.
     */
    fun isActiveNetworkMetered(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return true
            cm.isActiveNetworkMetered
        } catch (_: Throwable) {
            false
        }
    }

    fun playCompleteChime() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 45)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 180)
            tg.release()
        } catch (_: Exception) {
            // Audio hardware unavailable or muted.
        }
    }

    private fun safeGetCookie(url: String): String? {
        return try {
            CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun safeSaveCookies(url: String, conn: HttpURLConnection) {
        try {
            val cm = CookieManager.getInstance()
            val headers = conn.headerFields ?: return
            for ((key, values) in headers) {
                if (key != null && key.equals("Set-Cookie", ignoreCase = true)) {
                    values.forEach { v -> cm.setCookie(url, v) }
                }
            }
            cm.flush()
        } catch (_: Exception) {
            // Ignore CookieManager errors in non-WebView contexts.
        }
    }

    private fun resolveRedirectUrl(currentUrl: String, location: String): String {
        return try {
            URI(currentUrl).resolve(location.trim()).toString()
        } catch (_: Exception) {
            URL(URL(currentUrl), location.trim()).toString()
        }
    }

    private fun originOf(url: String): String? {
        return try {
            val u = URI(url)
            val scheme = u.scheme ?: return null
            val host = u.host ?: return null
            val port = if (u.port > 0) ":${u.port}" else ""
            "$scheme://$host$port"
        } catch (_: Exception) {
            null
        }
    }

    private fun openWithRedirects(
        initialUrl: String,
        method: String = "GET",
        userAgent: String? = null,
        referer: String? = null,
        rangeHeader: String? = null,
        timeoutMs: Int = READ_TIMEOUT_MS
    ): OpenConnectionResult {
        var currentUrl = initialUrl
        val effectiveUa = userAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_USER_AGENT
        val effectiveReferer = referer?.takeIf { it.isNotBlank() }

        for (hop in 0..MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", effectiveUa)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("Connection", "keep-alive")
                if (effectiveReferer != null) {
                    setRequestProperty("Referer", effectiveReferer)
                    originOf(effectiveReferer)?.let { setRequestProperty("Origin", it) }
                }
                safeGetCookie(currentUrl)?.let { setRequestProperty("Cookie", it) }
                if (rangeHeader != null) {
                    setRequestProperty("Range", rangeHeader)
                }
            }
            val code = conn.responseCode
            safeSaveCookies(currentUrl, conn)

            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) {
                    throw IllegalStateException("Redirect $code without Location header")
                }
                currentUrl = resolveRedirectUrl(currentUrl, loc)
                continue
            }
            return OpenConnectionResult(conn, currentUrl, code)
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun parseContentRangeTotal(contentRange: String?): Long {
        if (contentRange.isNullOrBlank()) return -1L
        val afterSlash = contentRange.substringAfter('/', "").trim()
        if (afterSlash.isBlank() || afterSlash == "*") return -1L
        return afterSlash.toLongOrNull() ?: -1L
    }

    private fun isHtmlResponse(contentType: String): Boolean {
        val lower = contentType.lowercase(Locale.ROOT)
        return lower.startsWith("text/html") || lower.startsWith("application/xhtml")
    }

    private fun expectsBinaryFile(fileName: String, url: String): Boolean {
        val ext = extractExt(fileName).ifBlank { extractExt(url) }.uppercase(Locale.ROOT)
        return ext in BINARY_EXTENSIONS
    }

    suspend fun probeLink(
        rawUrl: String,
        userAgent: String? = null,
        referer: String? = null
    ): LinkProbeResult = withContext(Dispatchers.IO) {
        val normalized = rawUrl.trim()
        if (!normalized.startsWith("http://", true) && !normalized.startsWith("https://", true)) {
            return@withContext LinkProbeResult(
                url = normalized,
                fileName = guessFileName(normalized, null, ""),
                extension = extractExt(normalized),
                mimeType = "",
                contentLength = -1L,
                supportsRange = false,
                ok = false,
                error = "Invalid URL scheme"
            )
        }

        // 1) Try HEAD first
        var finalUrl = normalized
        var contentType = ""
        var length = -1L
        var supportsRange = false
        var contentDisp: String? = null
        var headOk = false
        var headError = ""

        var opened: OpenConnectionResult? = null
        try {
            opened = openWithRedirects(
                initialUrl = normalized,
                method = "HEAD",
                userAgent = userAgent,
                referer = referer,
                timeoutMs = CONNECT_TIMEOUT_MS
            )
            finalUrl = opened.finalUrl
            val code = opened.responseCode
            contentType = opened.connection.contentType.orEmpty().substringBefore(';').trim()
            length = opened.connection.contentLengthLong
            val acceptRanges = opened.connection.getHeaderField("Accept-Ranges").orEmpty()
            supportsRange = acceptRanges.contains("bytes", ignoreCase = true) && length > 0L
            contentDisp = opened.connection.getHeaderField("Content-Disposition")
            headOk = code in 200..299
            if (!headOk) headError = "HTTP $code"
        } catch (e: Exception) {
            headError = e.message ?: "HEAD failed"
        } finally {
            opened?.connection?.disconnect()
        }

        // 2) Fallback to GET with Range: bytes=0-0 if HEAD failed, returned unknown size, or didn't report ranges
        if (!headOk || length <= 0L || !supportsRange || isHtmlResponse(contentType)) {
            var getOpened: OpenConnectionResult? = null
            try {
                getOpened = openWithRedirects(
                    initialUrl = finalUrl,
                    method = "GET",
                    userAgent = userAgent,
                    referer = referer,
                    rangeHeader = "bytes=0-0",
                    timeoutMs = CONNECT_TIMEOUT_MS
                )
                val code = getOpened.responseCode
                finalUrl = getOpened.finalUrl
                val getType = getOpened.connection.contentType.orEmpty().substringBefore(';').trim()
                val getDisp = getOpened.connection.getHeaderField("Content-Disposition")
                val acceptRanges = getOpened.connection.getHeaderField("Accept-Ranges").orEmpty()
                val contentRange = getOpened.connection.getHeaderField("Content-Range")
                val rangeTotal = parseContentRangeTotal(contentRange)

                if (code == HttpURLConnection.HTTP_PARTIAL || code in 200..299) {
                    if (getType.isNotBlank()) contentType = getType
                    if (!getDisp.isNullOrBlank()) contentDisp = getDisp
                    if (code == HttpURLConnection.HTTP_PARTIAL) {
                        supportsRange = true
                        if (rangeTotal > 0L) length = rangeTotal
                    } else {
                        val cl = getOpened.connection.contentLengthLong
                        if (cl > 0L) length = cl
                        if (acceptRanges.contains("bytes", ignoreCase = true) && length > 0L) {
                            supportsRange = true
                        }
                    }
                    headOk = true
                    headError = ""
                } else if (!headOk) {
                    headError = "HTTP $code"
                }
            } catch (e: Exception) {
                if (!headOk) headError = e.message ?: headError
            } finally {
                getOpened?.connection?.disconnect()
            }
        }

        val name = guessFileName(finalUrl, contentDisp, contentType)
        val ext = extractExt(name).ifBlank { extFromMime(contentType) }
        LinkProbeResult(
            url = finalUrl,
            fileName = name,
            extension = ext,
            mimeType = contentType,
            contentLength = length,
            supportsRange = supportsRange && length > 0L,
            ok = headOk,
            error = headError
        )
    }

    /**
     * Scans a pasted website URL for downloadable media links (video, audio, images, files, PDFs/docs).
     */
    suspend fun scanRemoteUrl(
        rawUrl: String,
        settings: DownloadSettingsState,
        userAgent: String? = null,
        referer: String? = null
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val target = rawUrl.trim()
        if (!target.startsWith("http://", true) && !target.startsWith("https://", true)) {
            return@withContext emptyList()
        }
        var opened: OpenConnectionResult? = null
        try {
            opened = openWithRedirects(
                initialUrl = target,
                method = "GET",
                userAgent = userAgent,
                referer = referer,
                timeoutMs = READ_TIMEOUT_MS
            )
            val finalUrl = opened.finalUrl
            val ctype = opened.connection.contentType.orEmpty().lowercase(Locale.ROOT)
            val baseUri = Uri.parse(finalUrl)

            if (!ctype.contains("text/html") && !ctype.contains("application/xhtml")) {
                val item = buildMediaItem(
                    url = finalUrl,
                    label = guessFileName(finalUrl, opened.connection.getHeaderField("Content-Disposition"), ctype),
                    sizeBytes = opened.connection.contentLengthLong.coerceAtLeast(0L)
                )
                return@withContext filterItems(listOfNotNull(item), settings)
            }

            val html = opened.connection.inputStream.bufferedReader().use { it.readText().take(400_000) }
            val regex = Regex("""(?:src|href|data-src|content)=["']([^"']+\.(?:mp4|mkv|webm|mov|m3u8|ts|mp3|m4a|flac|wav|ogg|aac|png|jpg|jpeg|webp|gif|svg|avif|pdf|doc|docx|xls|xlsx|ppt|pptx|txt|zip|rar|7z|tar|gz|apk)(?:\?[^"']*)?)["']""", RegexOption.IGNORE_CASE)
            val seen = LinkedHashSet<String>()
            val results = ArrayList<MediaItem>()

            for (match in regex.findAll(html)) {
                if (results.size >= 60) break
                val rawLink = match.groupValues[1].trim()
                val resolved = resolveAgainst(baseUri, rawLink) ?: continue
                if (!seen.add(resolved)) continue
                val built = buildMediaItem(resolved, guessFileName(resolved, null, ""), 0L) ?: continue
                results.add(built)
            }
            filterItems(results, settings)
        } catch (_: Exception) {
            emptyList()
        } finally {
            opened?.connection?.disconnect()
        }
    }

    fun filterItems(items: List<MediaItem>, settings: DownloadSettingsState): List<MediaItem> {
        return items.filter { item ->
            when (item.category) {
                GrabberCategory.IMAGES -> !settings.grabberDisableImages
                GrabberCategory.AUDIO -> !settings.grabberDisableAudio
                GrabberCategory.FILE -> !settings.grabberDisableFiles
                GrabberCategory.DOCUMENTS -> !settings.grabberDisableDocuments && !settings.grabberDisableFiles
                else -> true
            }
        }
    }

    fun buildMediaItem(url: String, label: String, sizeBytes: Long): MediaItem? {
        if (url.isBlank() || url.startsWith("data:") || url.startsWith("blob:")) return null
        val ext = extractExt(url).ifBlank { extractExt(label) }.lowercase(Locale.ROOT)
        val (cat, typeLabel, qRank) = when (ext) {
            "m3u8", "mkv", "mp4", "webm", "mov", "avi", "m4v", "ts" -> Triple(
                GrabberCategory.VIDEO,
                "Video",
                when (ext) {
                    "mkv" -> 100
                    "mp4" -> 90
                    "m3u8" -> 85
                    else -> 70
                }
            )
            "mp3", "flac", "wav", "m4a", "ogg", "aac", "opus" -> Triple(
                GrabberCategory.AUDIO,
                "Audio",
                if (ext == "flac" || ext == "wav") 95 else 60
            )
            "png", "jpg", "jpeg", "webp", "gif", "svg", "bmp", "avif" -> Triple(
                GrabberCategory.IMAGES,
                "Image",
                if (ext == "png" || ext == "avif") 50 else 40
            )
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt" -> Triple(
                GrabberCategory.DOCUMENTS,
                "Document",
                45
            )
            else -> Triple(GrabberCategory.FILE, "File", 55)
        }
        val cleanName = label.ifBlank { "media${if (ext.isNotBlank()) ".$ext" else ""}" }
        return MediaItem(
            url = url,
            type = typeLabel,
            label = cleanName,
            extension = if (ext.isNotBlank()) ".$ext" else "",
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            qualityRank = qRank,
            category = cat
        )
    }

    suspend fun downloadFile(
        context: Context,
        url: String,
        fileName: String,
        partsRequested: Int,
        retryLimit: Int,
        retryIntervalSec: Int,
        speedLimitKBps: Int,
        outputDir: File,
        userAgent: String? = null,
        referer: String? = null,
        existingFilePath: String? = null,
        onProgress: (DownloadProgressUpdate) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!outputDir.exists()) outputDir.mkdirs()

        val destFile = resolveDestinationFile(outputDir, fileName, existingFilePath)
        val probe = probeLink(url, userAgent = userAgent, referer = referer)
        val targetUrl = if (probe.ok && probe.url.isNotBlank()) probe.url else url

        if (expectsBinaryFile(destFile.name, targetUrl) && probe.ok && isHtmlResponse(probe.mimeType)) {
            return@withContext Result.failure(
                IllegalStateException("Server returned a webpage instead of ${destFile.name}. Open the link in browser and trigger download again.")
            )
        }

        val total = probe.contentLength.coerceAtLeast(0L)
        var effectiveParts = if (probe.supportsRange && total > 64 * 1024L) {
            partsRequested.coerceIn(1, 32)
        } else {
            1
        }
        val maxAttempts = if (retryLimit == 0) Int.MAX_VALUE else retryLimit.coerceAtLeast(1)

        var attempt = 0
        var lastError: Exception? = null
        while (attempt < maxAttempts && coroutineContext.isActive) {
            attempt++
            try {
                if (effectiveParts > 1 && total > 0L) {
                    try {
                        runMultiPart(
                            url = targetUrl,
                            expectedFileName = destFile.name,
                            totalBytes = total,
                            parts = effectiveParts,
                            speedLimitKBps = speedLimitKBps,
                            destFile = destFile,
                            userAgent = userAgent,
                            referer = referer,
                            onProgress = onProgress
                        )
                    } catch (_: RangeNotSupportedException) {
                        // Server ignored Range header during parallel fetch; safely fall back to single stream.
                        cleanPartFiles(destFile, effectiveParts)
                        effectiveParts = 1
                        runSingleStream(
                            url = targetUrl,
                            expectedFileName = destFile.name,
                            totalBytes = total,
                            speedLimitKBps = speedLimitKBps,
                            destFile = destFile,
                            userAgent = userAgent,
                            referer = referer,
                            allowResume = false,
                            onProgress = onProgress
                        )
                    }
                } else {
                    runSingleStream(
                        url = targetUrl,
                        expectedFileName = destFile.name,
                        totalBytes = total,
                        speedLimitKBps = speedLimitKBps,
                        destFile = destFile,
                        userAgent = userAgent,
                        referer = referer,
                        allowResume = probe.supportsRange,
                        onProgress = onProgress
                    )
                }
                return@withContext Result.success(destFile)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e
                // Do not retry permanent HTML-instead-of-binary errors
                if (e.message?.contains("webpage instead of", ignoreCase = true) == true) {
                    break
                }
                if (!coroutineContext.isActive) break
                if (attempt < maxAttempts) {
                    delay(retryIntervalSec.coerceIn(1, 60) * 1000L)
                }
            }
        }
        Result.failure(lastError ?: IllegalStateException("Download failed"))
    }

    private fun resolveDestinationFile(dir: File, desiredName: String, existingFilePath: String?): File {
        if (!existingFilePath.isNullOrBlank()) {
            val existing = File(existingFilePath)
            if (existing.parentFile?.canonicalPath == dir.canonicalPath && existing.name.isNotBlank()) {
                return existing
            }
        }
        return resolveOutputFile(dir, desiredName)
    }

    private fun cleanPartFiles(destFile: File, parts: Int) {
        for (idx in 0 until parts) {
            try {
                File(destFile.parentFile, "${destFile.name}.part$idx").delete()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun runMultiPart(
        url: String,
        expectedFileName: String,
        totalBytes: Long,
        parts: Int,
        speedLimitKBps: Int,
        destFile: File,
        userAgent: String?,
        referer: String?,
        onProgress: (DownloadProgressUpdate) -> Unit
    ) = coroutineScope {
        val partFiles = Array(parts) { idx -> File(destFile.parentFile, "${destFile.name}.part$idx") }
        val partBytes = AtomicLongArray(parts)
        val segmentSize = totalBytes / parts
        val perPartLimit = if (speedLimitKBps > 0) maxOf(8, speedLimitKBps / parts) else 0

        // Seed existing partial progress so pause/resume continues where each part stopped
        var initialTotal = 0L
        for (idx in 0 until parts) {
            val expected = if (idx == parts - 1) totalBytes - idx * segmentSize else segmentSize
            val f = partFiles[idx]
            if (f.exists()) {
                val len = f.length().coerceIn(0L, expected)
                if (f.length() > expected) f.delete() else {
                    partBytes.set(idx, len)
                    initialTotal += len
                }
            }
        }

        val lastEmitMs = AtomicLong(System.currentTimeMillis())
        val lastSampleBytes = AtomicLong(initialTotal)
        val smoothedSpeed = AtomicLong(0L)
        val rangeRejected = AtomicBoolean(false)

        val jobs = (0 until parts).map { idx ->
            val segStart = idx * segmentSize
            val segEnd = if (idx == parts - 1) totalBytes - 1 else (segStart + segmentSize - 1)
            val segExpected = (segEnd - segStart + 1).coerceAtLeast(1L)
            val already = partBytes.get(idx).coerceIn(0L, segExpected)

            async(Dispatchers.IO) {
                if (already >= segExpected) return@async
                val reqStart = segStart + already
                var opened: OpenConnectionResult? = null
                try {
                    opened = openWithRedirects(
                        initialUrl = url,
                        method = "GET",
                        userAgent = userAgent,
                        referer = referer,
                        rangeHeader = "bytes=$reqStart-$segEnd",
                        timeoutMs = READ_TIMEOUT_MS
                    )
                    val code = opened.responseCode
                    val ctype = opened.connection.contentType.orEmpty().substringBefore(';').trim()

                    if (expectsBinaryFile(expectedFileName, opened.finalUrl) && isHtmlResponse(ctype)) {
                        throw IllegalStateException("Server returned a webpage instead of $expectedFileName")
                    }
                    if (code == HttpURLConnection.HTTP_OK) {
                        rangeRejected.set(true)
                        throw RangeNotSupportedException()
                    }
                    if (code != HttpURLConnection.HTTP_PARTIAL) {
                        throw IllegalStateException("HTTP $code")
                    }

                    val append = already > 0L
                    opened.connection.inputStream.use { input ->
                        FileOutputStream(partFiles[idx], append).use { output ->
                            copyWithThrottle(input, output, perPartLimit) { added ->
                                if (rangeRejected.get() || !isActive) return@copyWithThrottle false
                                partBytes.addAndGet(idx, added)
                                val now = System.currentTimeMillis()
                                val prevEmit = lastEmitMs.get()
                                if (now - prevEmit >= 250L && lastEmitMs.compareAndSet(prevEmit, now)) {
                                    var totalRead = 0L
                                    val fractions = List(parts) { p ->
                                        val pb = partBytes.get(p)
                                        totalRead += pb
                                        val pExp = if (p == parts - 1) {
                                            totalBytes - p * segmentSize
                                        } else segmentSize
                                        (pb.toFloat() / pExp.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                                    }
                                    val deltaBytes = (totalRead - lastSampleBytes.getAndSet(totalRead)).coerceAtLeast(0L)
                                    val deltaSec = ((now - prevEmit) / 1000.0).coerceAtLeast(0.1)
                                    val instantBps = (deltaBytes / deltaSec).toLong()
                                    val prevSpeed = smoothedSpeed.get()
                                    val liveSpeed = if (prevSpeed <= 0L) instantBps else ((prevSpeed * 0.45) + (instantBps * 0.55)).toLong()
                                    smoothedSpeed.set(liveSpeed)

                                    onProgress(
                                        DownloadProgressUpdate(
                                            downloadedBytes = totalRead.coerceAtMost(totalBytes),
                                            totalBytes = totalBytes,
                                            speedBytesPerSec = liveSpeed,
                                            partsProgress = fractions,
                                            resumable = true,
                                            filePath = destFile.absolutePath
                                        )
                                    )
                                }
                                true
                            }
                        }
                    }
                } finally {
                    opened?.connection?.disconnect()
                }
            }
        }

        jobs.awaitAll()
        if (rangeRejected.get()) throw RangeNotSupportedException()

        // Verify all parts arrived intact before merging
        var mergedBytes = 0L
        for (idx in 0 until parts) {
            val expected = if (idx == parts - 1) totalBytes - idx * segmentSize else segmentSize
            val f = partFiles[idx]
            if (!f.exists() || f.length() < expected) {
                throw IllegalStateException("Incomplete segment ${idx + 1}/$parts")
            }
            mergedBytes += f.length()
        }

        // Merge segments into final destination file
        FileOutputStream(destFile, false).use { out ->
            val buf = ByteArray(32 * 1024)
            partFiles.forEach { part ->
                part.inputStream().use { input ->
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                    }
                }
                part.delete()
            }
        }

        onProgress(
            DownloadProgressUpdate(
                downloadedBytes = destFile.length().coerceAtLeast(mergedBytes),
                totalBytes = maxOf(totalBytes, destFile.length()),
                speedBytesPerSec = 0L,
                partsProgress = List(parts) { 1f },
                resumable = true,
                filePath = destFile.absolutePath
            )
        )
    }

    private suspend fun runSingleStream(
        url: String,
        expectedFileName: String,
        totalBytes: Long,
        speedLimitKBps: Int,
        destFile: File,
        userAgent: String?,
        referer: String?,
        allowResume: Boolean,
        onProgress: (DownloadProgressUpdate) -> Unit
    ) = withContext(Dispatchers.IO) {
        val existingBytes = if (allowResume && destFile.exists()) destFile.length() else 0L
        var opened: OpenConnectionResult? = null
        try {
            opened = openWithRedirects(
                initialUrl = url,
                method = "GET",
                userAgent = userAgent,
                referer = referer,
                rangeHeader = if (existingBytes > 0L) "bytes=$existingBytes-" else null,
                timeoutMs = READ_TIMEOUT_MS
            )
            val code = opened.responseCode
            val ctype = opened.connection.contentType.orEmpty().substringBefore(';').trim()

            if (expectsBinaryFile(expectedFileName, opened.finalUrl) && isHtmlResponse(ctype)) {
                throw IllegalStateException("Server returned a webpage instead of $expectedFileName")
            }
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }

            val isResumed = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
            var readSoFar = if (isResumed) existingBytes else 0L
            val contentLen = opened.connection.contentLengthLong
            val rangeTotal = parseContentRangeTotal(opened.connection.getHeaderField("Content-Range"))
            val effectiveTotal = when {
                rangeTotal > 0L -> rangeTotal
                isResumed && contentLen > 0L -> existingBytes + contentLen
                contentLen > 0L -> contentLen
                totalBytes > 0L -> totalBytes
                else -> 0L
            }

            var lastEmitMs = System.currentTimeMillis()
            var lastSampleBytes = readSoFar
            var smoothedSpeed = 0L

            opened.connection.inputStream.use { input ->
                FileOutputStream(destFile, isResumed).use { output ->
                    copyWithThrottle(input, output, speedLimitKBps) { added ->
                        if (!isActive) return@copyWithThrottle false
                        readSoFar += added
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 250L) {
                            val deltaBytes = (readSoFar - lastSampleBytes).coerceAtLeast(0L)
                            val deltaSec = ((now - lastEmitMs) / 1000.0).coerceAtLeast(0.1)
                            val instantBps = (deltaBytes / deltaSec).toLong()
                            smoothedSpeed = if (smoothedSpeed <= 0L) instantBps else ((smoothedSpeed * 0.45) + (instantBps * 0.55)).toLong()
                            lastEmitMs = now
                            lastSampleBytes = readSoFar

                            val frac = if (effectiveTotal > 0L) {
                                (readSoFar.toFloat() / effectiveTotal.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            onProgress(
                                DownloadProgressUpdate(
                                    downloadedBytes = readSoFar,
                                    totalBytes = effectiveTotal,
                                    speedBytesPerSec = smoothedSpeed,
                                    partsProgress = listOf(frac),
                                    resumable = allowResume,
                                    filePath = destFile.absolutePath
                                )
                            )
                        }
                        true
                    }
                }
            }

            if (expectsBinaryFile(expectedFileName, opened.finalUrl) && destFile.length() == 0L) {
                throw IllegalStateException("Downloaded file was empty")
            }

            onProgress(
                DownloadProgressUpdate(
                    downloadedBytes = readSoFar,
                    totalBytes = if (effectiveTotal > 0L) effectiveTotal else readSoFar,
                    speedBytesPerSec = 0L,
                    partsProgress = listOf(1f),
                    resumable = allowResume,
                    filePath = destFile.absolutePath
                )
            )
        } finally {
            opened?.connection?.disconnect()
        }
    }

    private fun copyWithThrottle(
        input: InputStream,
        output: FileOutputStream,
        limitKBps: Int,
        onChunk: (Long) -> Boolean
    ) {
        val buf = ByteArray(32 * 1024)
        val windowStart = System.nanoTime()
        var bytesInWindow = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            output.write(buf, 0, read)
            bytesInWindow += read
            if (!onChunk(read.toLong())) break
            if (limitKBps > 0) {
                val targetNanos = (bytesInWindow / (limitKBps * 1024.0)) * 1_000_000_000.0
                val elapsedNanos = (System.nanoTime() - windowStart).toDouble()
                val sleepMs = ((targetNanos - elapsedNanos) / 1_000_000.0).toLong()
                if (sleepMs in 1..1500) {
                    Thread.sleep(sleepMs)
                }
            }
        }
    }

    fun defaultOutputDir(context: Context): File {
        val ext = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        return File(ext ?: context.filesDir, "Breeze").apply { if (!exists()) mkdirs() }
    }

    private fun resolveOutputFile(dir: File, desiredName: String): File {
        val safeName = desiredName.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "download" }
        var f = File(dir, safeName)
        if (!f.exists()) return f
        val base = safeName.substringBeforeLast('.', safeName)
        val ext = safeName.substringAfterLast('.', "")
        var i = 1
        while (f.exists() && i < 200) {
            f = File(dir, if (ext.isNotEmpty()) "${base}_$i.$ext" else "${base}_$i")
            i++
        }
        return f
    }

    private fun resolveAgainst(base: Uri, link: String): String? {
        return try {
            when {
                link.startsWith("http://", true) || link.startsWith("https://", true) -> link
                link.startsWith("//") -> "${base.scheme ?: "https"}:$link"
                else -> Uri.parse(base.toString()).buildUpon()
                    .path(if (link.startsWith("/")) link else "${base.path?.substringBeforeLast('/') ?: ""}/$link")
                    .build().toString()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun guessFileName(url: String, contentDisposition: String?, mimeType: String): String {
        if (!contentDisposition.isNullOrBlank()) {
            val utf8Match = Regex("""filename\*\s*=\s*UTF-8''([^;\r\n]+)""", RegexOption.IGNORE_CASE)
                .find(contentDisposition)
            val rawUtf8 = utf8Match?.groupValues?.getOrNull(1)?.trim()?.trim('"', '\'')
            if (!rawUtf8.isNullOrBlank()) {
                return try {
                    URLDecoder.decode(rawUtf8, "UTF-8")
                } catch (_: Exception) {
                    rawUtf8
                }
            }
            val match = Regex("""filename\s*=\s*["']?([^"';\r\n]+)["']?""", RegexOption.IGNORE_CASE)
                .find(contentDisposition)
            val fromHeader = match?.groupValues?.getOrNull(1)?.trim()
            if (!fromHeader.isNullOrBlank()) return fromHeader
        }
        val clean = url.substringBefore('?').substringBefore('#')
        val last = clean.substringAfterLast('/').trim()
        if (last.isNotBlank() && last.contains('.')) {
            return try {
                URLDecoder.decode(last, "UTF-8")
            } catch (_: Exception) {
                last
            }
        }
        val ext = extFromMime(mimeType)
        return if (ext.isNotBlank()) "download.$ext" else (last.ifBlank { "download" })
    }

    fun extractExt(nameOrUrl: String): String {
        val clean = nameOrUrl.substringBefore('?').substringBefore('#').trim()
        val decoded = runCatching { URLDecoder.decode(clean, "UTF-8") }.getOrDefault(clean)
        val last = decoded.substringAfterLast('/').trim()
        val idx = last.lastIndexOf('.')
        if (idx <= 0 || idx == last.length - 1) return ""
        val candidate = last.substring(idx + 1).trim()
        if (candidate.length > 6 || !candidate.all { it.isLetterOrDigit() }) return ""
        return candidate.lowercase(Locale.ROOT)
    }

    /**
     * Splits a filename/URL into editable `(baseName, extensionWithoutDot)` pair.
     * Example: `"abc.mp3"` -> `("abc", "mp3")`, URL without ext + `image/png` -> `("download", "png")`.
     */
    fun splitFileNameAndExt(
        rawName: String,
        url: String = "",
        mimeType: String = ""
    ): Pair<String, String> {
        val candidateName = rawName.trim().ifBlank {
            if (url.isNotBlank()) guessFileName(url, null, mimeType) else ""
        }
        val decoded = runCatching { URLDecoder.decode(candidateName, "UTF-8") }.getOrDefault(candidateName)
            .substringBefore('?').substringBefore('#').substringAfterLast('/').trim()
        val dotIdx = decoded.lastIndexOf('.')
        val nameHasExt = dotIdx > 0 && dotIdx < decoded.length - 1 &&
            decoded.substring(dotIdx + 1).let { it.length in 1..6 && it.all(Char::isLetterOrDigit) }

        val extFromName = if (nameHasExt) decoded.substring(dotIdx + 1).lowercase(Locale.ROOT) else ""
        val baseName = if (nameHasExt) decoded.substring(0, dotIdx).trim() else decoded
        val resolvedExt = extFromName
            .ifBlank { extractExt(url) }
            .ifBlank { extFromMime(mimeType.lowercase(Locale.ROOT)).lowercase(Locale.ROOT) }
        val resolvedBase = baseName.ifBlank {
            if (url.isNotBlank()) "download" else ""
        }
        return resolvedBase to resolvedExt
    }

    private fun extFromMime(mime: String): String {
        val m = mime.lowercase(Locale.ROOT)
        return when {
            m.contains("matroska") || m.contains("x-mkv") -> "mkv"
            m.contains("video/mp4") || m.contains("mp4") && m.startsWith("video/") -> "mp4"
            m.contains("audio/mp4") || m.contains("x-m4a") || m.contains("m4a") -> "m4a"
            m.contains("webm") -> "webm"
            m.contains("quicktime") -> "mov"
            m.contains("x-msvideo") || m.contains("avi") -> "avi"
            m.contains("x-flv") -> "flv"
            m.contains("3gpp") -> "3gp"
            m.contains("mpegurl") || m.contains("x-mpegurl") -> "m3u8"
            m.contains("audio/mpeg") || m.contains("audio/mp3") || m.contains("mpeg") -> "mp3"
            m.contains("audio/flac") -> "flac"
            m.contains("audio/wav") || m.contains("audio/x-wav") -> "wav"
            m.contains("audio/ogg") || m.contains("application/ogg") -> "ogg"
            m.contains("audio/aac") -> "aac"
            m.contains("audio/opus") -> "opus"
            m.contains("image/png") || m.contains("png") -> "png"
            m.contains("image/jpeg") || m.contains("jpeg") -> "jpg"
            m.contains("image/webp") || m.contains("webp") -> "webp"
            m.contains("image/gif") -> "gif"
            m.contains("image/avif") -> "avif"
            m.contains("image/svg") -> "svg"
            m.contains("image/bmp") -> "bmp"
            m.contains("pdf") -> "pdf"
            m.contains("zip") -> "zip"
            m.contains("rar") -> "rar"
            m.contains("7z") -> "7z"
            m.contains("gzip") -> "gz"
            m.contains("x-tar") -> "tar"
            m.contains("android.package-archive") -> "apk"
            m.contains("application/json") -> "json"
            m.contains("text/plain") -> "txt"
            m.contains("text/csv") -> "csv"
            else -> ""
        }
    }
}
