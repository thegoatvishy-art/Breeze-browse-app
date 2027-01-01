package app.breeze.browser.browser

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import app.breeze.browser.data.CrashDiagnosticsLogger
import app.breeze.browser.data.DownloadSettingsState
import app.breeze.browser.data.GrabberCategory
import app.breeze.browser.data.LogSeverity
import app.breeze.browser.data.MediaItem
import app.breeze.browser.data.ResumeSupportState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray
import java.util.concurrent.atomic.AtomicReference

data class LinkProbeResult(
    val url: String,
    val fileName: String,
    val extension: String,
    val mimeType: String,
    val contentLength: Long,
    val supportsRange: Boolean,
    val ok: Boolean,
    val error: String = "",
    val resumeState: ResumeSupportState = when {
        supportsRange -> ResumeSupportState.SUPPORTED
        ok -> ResumeSupportState.UNSUPPORTED
        else -> ResumeSupportState.UNKNOWN
    },
    val etag: String = "",
    val lastModified: String = ""
)

data class DownloadProgressUpdate(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val partsProgress: List<Float>,
    val resumable: Boolean,
    val filePath: String = "",
    val resumeState: ResumeSupportState = if (resumable) ResumeSupportState.SUPPORTED else ResumeSupportState.UNKNOWN,
    val activeParts: Int = partsProgress.size.coerceAtLeast(1),
    val etag: String = "",
    val lastModified: String = "",
    val tempFilePath: String = ""
)

data class DownloadSegment(
    val start: Long,
    val downloaded: Long,
    val end: Long
) {
    val length: Long get() = (end - start + 1L).coerceAtLeast(0L)
    val cursor: Long get() = start + downloaded.coerceIn(0L, length)
    val remaining: Long get() = (length - downloaded.coerceIn(0L, length)).coerceAtLeast(0L)
    val isComplete: Boolean get() = downloaded >= length
    val fraction: Float get() = if (length > 0L) (downloaded.toFloat() / length.toFloat()).coerceIn(0f, 1f) else 0f
}

data class LinkCompatibilityResult(
    val compatible: Boolean,
    val reason: String,
    val probe: LinkProbeResult
)

data class PartialDownloadMetadata(
    val url: String,
    val destFileName: String,
    val totalBytes: Long,
    val partsCount: Int,
    val downloadedBytes: Long,
    val resumeState: ResumeSupportState,
    val etag: String = "",
    val lastModified: String = "",
    val singleStreamTempName: String = "",
    val segments: List<DownloadSegment> = emptyList()
)

/**
 * Built-in parallel multi-part HTTP/HTTPS download engine.
 * - Sends real browser User-Agent, Referer, optional Authorization (same-origin only), and WebView CookieManager cookies
 * - Follows HTTP <-> HTTPS & relative 301/302/303/307/308 redirects manually with per-host cookie scoping
 * - Verifies resume support with HEAD + lightweight GET Range: bytes=0-0 (3-state: SUPPORTED / UNSUPPORTED / UNKNOWN)
 * - Preserves and validates ETag (via If-Range for strong ETags) and Last-Modified fallback
 * - Strictly validates HTTP 206 Partial Content and Content-Range start/total bytes before appending
 * - Never appends HTTP 200 to an existing partial file and never truncates partial bytes on failed resume
 * - Persists partial segment metadata sidecars (.breeze.meta) so downloads survive force-close and restarts
 * - Logs structured HTTP & lifecycle diagnostics to CrashDiagnosticsLogger
 */
object MultiPartDownloader {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 10
    private const val IO_BUFFER_BYTES = 256 * 1024
    private const val META_SUFFIX = ".breeze.meta"
    private const val SINGLE_PART_SUFFIX = ".part"
    private const val META_SAVE_INTERVAL_MS = 1_500L
    private const val PROGRESS_EMIT_INTERVAL_MS = 250L
    private const val MIN_SPLIT_SEGMENT_BYTES = 64 * 1024L
    private const val SEGMENT_MAX_RETRIES = 3

    private val fileLocks = ConcurrentHashMap<String, Mutex>()

    private fun lockFor(destFile: File): Mutex {
        val key = runCatching { destFile.canonicalPath }.getOrDefault(destFile.absolutePath)
        return fileLocks.computeIfAbsent(key) { Mutex() }
    }

    const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"

    private const val FALLBACK_GENERIC_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"

    private val BINARY_EXTENSIONS = setOf(
        "MKV", "MP4", "WEBM", "MOV", "AVI", "FLV", "M4V", "WMV", "TS",
        "MP3", "M4A", "FLAC", "WAV", "OGG", "AAC", "OPUS",
        "ZIP", "RAR", "7Z", "TAR", "GZ", "BZ2", "XZ", "ISO",
        "APK", "XAPK", "APKS", "EXE", "DMG", "MSI", "DEB",
        "PDF", "DOC", "DOCX", "XLS", "XLSX", "PPT", "PPTX",
        "PNG", "JPG", "JPEG", "WEBP", "GIF", "AVIF", "BMP"
    )

    private val AMBIGUOUS_EXTENSIONS = setOf(
        "bin", "dat", "dl", "tmp", "part", "partial", "crdownload", "download",
        "php", "asp", "aspx", "jsp", "cgi", "do", "action", "cfm", "pl", "py", "ashx", "octet", "html", "htm"
    )

    private val TRANSFER_TEMP_SUFFIXES = listOf(".part", ".partial", ".crdownload", ".tmp", ".download")

    private val NON_EXT_TITLE_TOKEN_REGEX = Regex(
        """^(?:\d{1,4}|\d{3,4}p|\d+k|x264|x265|h264|h265|hevc|avc|aac|ac3|eac3|dts|web|webrip|webdl|bluray|bdrip|hdrip|dvdrip|remux|proper|repack|amzn|nf|dsnp|hmax|s\d{1,2}e\d{1,2}|v\d{1,2}|ep?\d{1,3})$""",
        RegexOption.IGNORE_CASE
    )

    private enum class HeaderProfile {
        BROWSER_WITH_REFERER,
        BROWSER_NO_REFERER,
        MINIMAL_BROWSER,
        GENERIC_UA_NO_REFERER
    }

    private data class OpenConnectionResult(
        val connection: HttpURLConnection,
        val finalUrl: String,
        val responseCode: Int,
        val headerProfile: HeaderProfile,
        val cookies: String? = null
    )

    private class RangeNotSupportedException(
        reason: String = "Server ignored Range header",
        val resumeState: ResumeSupportState = ResumeSupportState.UNSUPPORTED
    ) : RuntimeException(reason)

    private class ResumeRejectedException(
        message: String,
        val resumeState: ResumeSupportState = ResumeSupportState.UNKNOWN
    ) : IllegalStateException(message)

    private class HttpStatusException(val code: Int, message: String) : IllegalStateException(message)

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

    fun mergeCookieStrings(vararg rawCookies: String?): String? {
        val merged = LinkedHashMap<String, String>()
        for (raw in rawCookies) {
            if (raw.isNullOrBlank()) continue
            for (part in raw.split(";")) {
                val trimmed = part.trim()
                val eq = trimmed.indexOf('=')
                if (eq > 0) {
                    val name = trimmed.substring(0, eq).trim()
                    val value = trimmed.substring(eq + 1).trim()
                    if (name.isNotEmpty() && !merged.containsKey(name)) {
                        merged[name] = value
                    }
                }
            }
        }
        return if (merged.isEmpty()) null else merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    internal fun originKey(url: String): String {
        return try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
            val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
            if (scheme.isEmpty() || host.isEmpty()) return ""
            val port = if (uri.port > 0) uri.port else defaultPortForScheme(scheme)
            if (port <= 0) "" else "$scheme://$host:$port"
        } catch (_: Exception) {
            ""
        }
    }

    internal fun shouldAttachCookieForReferer(targetUrl: String, referer: String?): Boolean =
        !referer.isNullOrBlank() && isSameOrigin(targetUrl, referer)

    private fun safeGetCookie(
        url: String,
        extraCookies: String? = null,
        referer: String? = null,
        profileId: String = "personal",
        isIncognito: Boolean = false
    ): String? {
        val cm = ProfileWebViewManager.isolatedCookieManagerOrNull(profileId, isIncognito)
        val urlCookie = if (cm != null) {
            try {
                cm.getCookie(url)?.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }
        } else null
        val refCookie = if (cm != null && shouldAttachCookieForReferer(url, referer)) {
            try {
                cm.getCookie(referer!!)?.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }
        } else null
        // Never leak cookies across origins or profiles; explicit caller cookies apply only on target origin.
        return mergeCookieStrings(urlCookie, extraCookies, refCookie)
    }

    private fun safeSaveCookies(
        url: String,
        conn: HttpURLConnection,
        profileId: String = "personal",
        isIncognito: Boolean = false
    ) {
        if (ProfileWebViewManager.isEphemeralProfile(profileId, isIncognito)) return
        try {
            val cm = ProfileWebViewManager.isolatedCookieManagerOrNull(profileId, isIncognito) ?: return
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

    internal fun resolveRedirectUrl(currentUrl: String, location: String): String {
        val resolved = try {
            URI(currentUrl).resolve(location.trim()).toString()
        } catch (_: Exception) {
            URL(URL(currentUrl), location.trim()).toString()
        }
        val scheme = runCatching { URI(resolved).scheme?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        if (scheme != "http" && scheme != "https") {
            throw SecurityException("Blocked redirect to unsupported scheme: $scheme")
        }
        return resolved
    }

    private fun hostOf(url: String): String = try {
        URI(url).host.orEmpty().lowercase(Locale.ROOT)
    } catch (_: Exception) {
        ""
    }

    private fun defaultPortForScheme(scheme: String): Int = when (scheme.lowercase(Locale.ROOT)) {
        "https" -> 443
        "http" -> 80
        else -> -1
    }

    internal fun isSameOrigin(urlA: String, urlB: String): Boolean {
        return try {
            val a = URI(urlA)
            val b = URI(urlB)
            val sA = a.scheme?.lowercase(Locale.ROOT).orEmpty()
            val sB = b.scheme?.lowercase(Locale.ROOT).orEmpty()
            val hA = a.host?.lowercase(Locale.ROOT).orEmpty()
            val hB = b.host?.lowercase(Locale.ROOT).orEmpty()
            val pA = if (a.port > 0) a.port else defaultPortForScheme(sA)
            val pB = if (b.port > 0) b.port else defaultPortForScheme(sB)
            sA.isNotEmpty() && hA.isNotEmpty() && sA == sB && hA == hB && pA == pB
        } catch (_: Exception) {
            false
        }
    }

    private fun registrableDomain(host: String): String {
        val parts = host.split('.').filter { it.isNotBlank() }
        return if (parts.size >= 2) parts.takeLast(2).joinToString(".") else host
    }

    private fun sameRegistrableHost(urlA: String, urlB: String): Boolean {
        val hA = hostOf(urlA)
        val hB = hostOf(urlB)
        return hA.isNotEmpty() && hB.isNotEmpty() && registrableDomain(hA) == registrableDomain(hB)
    }

    private fun secFetchSite(targetUrl: String, refererUrl: String?): String {
        if (refererUrl.isNullOrBlank()) return "none"
        return try {
            val t = URI(targetUrl)
            val r = URI(refererUrl)
            val tHost = t.host.orEmpty().lowercase(Locale.ROOT)
            val rHost = r.host.orEmpty().lowercase(Locale.ROOT)
            when {
                tHost.isEmpty() || rHost.isEmpty() -> "none"
                t.scheme.equals(r.scheme, true) && tHost == rHost && t.port == r.port -> "same-origin"
                registrableDomain(tHost) == registrableDomain(rHost) -> "same-site"
                else -> "cross-site"
            }
        } catch (_: Exception) {
            "cross-site"
        }
    }

    private fun buildHeaderProfiles(referer: String?): List<HeaderProfile> {
        return buildList {
            if (!referer.isNullOrBlank()) add(HeaderProfile.BROWSER_WITH_REFERER)
            add(HeaderProfile.BROWSER_NO_REFERER)
            add(HeaderProfile.MINIMAL_BROWSER)
            add(HeaderProfile.GENERIC_UA_NO_REFERER)
        }
    }

    private fun formatHttpError(code: Int, fileName: String): String = when (code) {
        401 -> "HTTP 401: Login required to download $fileName."
        403 -> "HTTP 403: Server blocked direct download. Open the link in browser to pass site check and retry."
        404 -> "HTTP 404: File not found on server."
        410 -> "HTTP 410: Download link has expired."
        429 -> "HTTP 429: Too many requests from server. Try again in a moment."
        else -> "HTTP $code"
    }

    internal fun isStrongEtag(etag: String?): Boolean {
        val trimmed = etag?.trim().orEmpty()
        return trimmed.isNotEmpty() && !trimmed.startsWith("W/", ignoreCase = true)
    }

    internal fun selectIfRangeValidator(etag: String?, lastModified: String?): String? {
        val cleanEtag = etag?.trim().orEmpty()
        if (cleanEtag.isNotEmpty() && isStrongEtag(cleanEtag)) return cleanEtag
        return lastModified?.trim()?.takeIf { it.isNotEmpty() }
    }

    internal fun isResourceModified(
        savedEtag: String?,
        savedLastModified: String?,
        responseEtag: String?,
        responseLastModified: String?
    ): Boolean {
        val sEtag = savedEtag?.trim().orEmpty()
        val rEtag = responseEtag?.trim().orEmpty()
        if (sEtag.isNotEmpty() && rEtag.isNotEmpty()) {
            return sEtag != rEtag
        }
        val sMod = savedLastModified?.trim().orEmpty()
        val rMod = responseLastModified?.trim().orEmpty()
        if (sMod.isNotEmpty() && rMod.isNotEmpty() && sEtag.isEmpty()) {
            return sMod != rMod
        }
        return false
    }

    private fun openWithRedirects(
        initialUrl: String,
        method: String = "GET",
        userAgent: String? = null,
        referer: String? = null,
        cookies: String? = null,
        authorization: String? = null,
        rangeHeader: String? = null,
        ifRangeHeader: String? = null,
        timeoutMs: Int = READ_TIMEOUT_MS,
        profile: HeaderProfile = if (!referer.isNullOrBlank()) HeaderProfile.BROWSER_WITH_REFERER else HeaderProfile.BROWSER_NO_REFERER,
        profileId: String = "personal",
        isIncognito: Boolean = false
    ): OpenConnectionResult {
        var currentUrl = initialUrl
        val effectiveReferer = referer?.takeIf { it.isNotBlank() }
        val effectiveAuth = authorization?.takeIf { it.isNotBlank() }
        val effectiveUa = when (profile) {
            HeaderProfile.GENERIC_UA_NO_REFERER -> FALLBACK_GENERIC_UA
            else -> userAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_USER_AGENT
        }
        val includeReferer = profile == HeaderProfile.BROWSER_WITH_REFERER && effectiveReferer != null
        val includeSecFetch = profile == HeaderProfile.BROWSER_WITH_REFERER || profile == HeaderProfile.BROWSER_NO_REFERER

        // Scope redirect cookies strictly per exact origin (scheme, host, port) so cookies never cross subdomains, ports, or schemes.
        val cookiesByOrigin = LinkedHashMap<String, String>()
        if (!cookies.isNullOrBlank()) {
            val initOrigin = originKey(initialUrl)
            if (initOrigin.isNotEmpty()) cookiesByOrigin[initOrigin] = cookies
        }

        for (hop in 0..MAX_REDIRECTS) {
            val curOrigin = originKey(currentUrl)
            val isSameOriginAsInitial = hop == 0 || isSameOrigin(initialUrl, currentUrl)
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
                if (includeSecFetch) {
                    setRequestProperty("Sec-Fetch-Dest", "document")
                    setRequestProperty("Sec-Fetch-Mode", "navigate")
                    setRequestProperty("Sec-Fetch-Site", secFetchSite(currentUrl, if (includeReferer) effectiveReferer else null))
                    setRequestProperty("Upgrade-Insecure-Requests", "1")
                }
                if (includeReferer) {
                    setRequestProperty("Referer", effectiveReferer)
                }
                // Preserve Authorization strictly on exact same-origin redirects (scheme, host, port).
                if (effectiveAuth != null && isSameOriginAsInitial) {
                    setRequestProperty("Authorization", effectiveAuth)
                }
                val scopedCookies = cookiesByOrigin[curOrigin]
                val refererForCookies = if (includeReferer && effectiveReferer != null && isSameOrigin(currentUrl, effectiveReferer)) {
                    effectiveReferer
                } else null
                val hopCookies = safeGetCookie(
                    url = currentUrl,
                    extraCookies = scopedCookies,
                    referer = refererForCookies,
                    profileId = profileId,
                    isIncognito = isIncognito
                )
                hopCookies?.let { setRequestProperty("Cookie", it) }
                if (rangeHeader != null) {
                    setRequestProperty("Range", rangeHeader)
                }
                if (rangeHeader != null && !ifRangeHeader.isNullOrBlank()) {
                    setRequestProperty("If-Range", ifRangeHeader)
                }
            }
            val code = conn.responseCode
            safeSaveCookies(currentUrl, conn, profileId, isIncognito)
            val setCookies = conn.headerFields
                ?.filterKeys { it != null && it.equals("Set-Cookie", ignoreCase = true) }
                ?.values?.flatten()
                ?.mapNotNull { it.substringBefore(';').trim().takeIf { p -> p.contains('=') } }
                ?.joinToString("; ")
            if (!setCookies.isNullOrBlank() && curOrigin.isNotEmpty()) {
                cookiesByOrigin[curOrigin] = mergeCookieStrings(setCookies, cookiesByOrigin[curOrigin]).orEmpty()
            }

            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) {
                    throw IllegalStateException("Redirect $code without Location header")
                }
                val nextUrl = resolveRedirectUrl(currentUrl, loc)
                CrashDiagnosticsLogger.logDownloadEvent("Redirect", "$code hop=${hop + 1} -> ${hostOf(nextUrl)}")
                currentUrl = nextUrl
                continue
            }
            return OpenConnectionResult(conn, currentUrl, code, profile, cookiesByOrigin[curOrigin])
        }
        throw IllegalStateException("Too many redirects")
    }

    /**
     * Parses Content-Range header like "bytes 0-99/500" -> (start=0, end=99, total=500).
     */
    internal fun parseContentRangeStart(contentRange: String?): Long {
        if (contentRange.isNullOrBlank()) return -1L
        val match = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE).find(contentRange.trim())
            ?: return -1L
        return match.groupValues[1].toLongOrNull() ?: -1L
    }

    internal fun parseContentRangeEnd(contentRange: String?): Long {
        if (contentRange.isNullOrBlank()) return -1L
        val match = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE).find(contentRange.trim())
            ?: return -1L
        return match.groupValues[2].toLongOrNull() ?: -1L
    }

    internal fun parseContentRangeTotal(contentRange: String?): Long {
        if (contentRange.isNullOrBlank()) return -1L
        val afterSlash = contentRange.substringAfter('/', "").trim()
        if (afterSlash.isBlank() || afterSlash == "*") return -1L
        return afterSlash.toLongOrNull() ?: -1L
    }

    /**
     * Strictly verifies an HTTP 206 Content-Range response before allowing partial bytes to be appended.
     * Rejects missing/malformed headers, wrong starting offsets, or mismatched total sizes.
     */
    internal fun isValidPartialRange(
        contentRange: String?,
        expectedStart: Long,
        expectedTotal: Long
    ): Boolean {
        val start = parseContentRangeStart(contentRange)
        val end = parseContentRangeEnd(contentRange)
        val total = parseContentRangeTotal(contentRange)
        if (start < 0L || end < start) return false
        if (start != expectedStart) return false
        if (expectedTotal > 0L && total > 0L && total != expectedTotal) return false
        return true
    }

    private fun isHtmlResponse(contentType: String): Boolean {
        val lower = contentType.lowercase(Locale.ROOT)
        return lower.startsWith("text/html") || lower.startsWith("application/xhtml")
    }

    private fun expectsBinaryFile(fileName: String, url: String): Boolean {
        val ext = extractExt(fileName).ifBlank { extractExt(url) }.uppercase(Locale.ROOT)
        return ext in BINARY_EXTENSIONS
    }

    private data class InternalProbeResult(
        val publicResult: LinkProbeResult,
        val headerProfile: HeaderProfile,
        val cookies: String? = null
    )

    suspend fun probeLink(
        rawUrl: String,
        userAgent: String? = null,
        referer: String? = null,
        cookies: String? = null,
        authorization: String? = null,
        profileId: String = "personal",
        isIncognito: Boolean = false
    ): LinkProbeResult = probeLinkInternal(
        rawUrl = rawUrl,
        userAgent = userAgent,
        referer = referer,
        cookies = cookies,
        authorization = authorization,
        profileId = profileId,
        isIncognito = isIncognito
    ).publicResult

    private suspend fun probeLinkInternal(
        rawUrl: String,
        userAgent: String? = null,
        referer: String? = null,
        cookies: String? = null,
        authorization: String? = null,
        profileId: String = "personal",
        isIncognito: Boolean = false
    ): InternalProbeResult = withContext(Dispatchers.IO) {
        val normalized = rawUrl.trim()
        val profiles = buildHeaderProfiles(referer)
        val defaultProfile = profiles.first()
        if (!normalized.startsWith("http://", true) && !normalized.startsWith("https://", true)) {
            return@withContext InternalProbeResult(
                LinkProbeResult(
                    url = normalized,
                    fileName = guessFileName(normalized, null, ""),
                    extension = extractExt(normalized),
                    mimeType = "",
                    contentLength = -1L,
                    supportsRange = false,
                    ok = false,
                    error = "Invalid URL scheme",
                    resumeState = ResumeSupportState.UNKNOWN
                ),
                defaultProfile
            )
        }

        var finalUrl = normalized
        var contentType = ""
        var length = -1L
        var resumeState = ResumeSupportState.UNKNOWN
        var etag = ""
        var lastModified = ""
        var contentDisp: String? = null
        var ok = false
        var lastError = ""
        var winningProfile = defaultProfile
        var winningCookies: String? = cookies

        // 1) Lightweight HEAD probe for metadata, ETag, Last-Modified, and Accept-Ranges hint.
        var headOpened: OpenConnectionResult? = null
        try {
            headOpened = openWithRedirects(
                initialUrl = normalized,
                method = "HEAD",
                userAgent = userAgent,
                referer = referer,
                cookies = cookies,
                authorization = authorization,
                profileId = profileId,
                isIncognito = isIncognito,
                timeoutMs = CONNECT_TIMEOUT_MS,
                profile = defaultProfile
            )
            finalUrl = headOpened.finalUrl
            val code = headOpened.responseCode
            if (code in 200..299) {
                contentType = headOpened.connection.contentType.orEmpty().substringBefore(';').trim()
                length = headOpened.connection.contentLengthLong
                val acceptRanges = headOpened.connection.getHeaderField("Accept-Ranges").orEmpty().trim()
                etag = headOpened.connection.getHeaderField("ETag").orEmpty().trim()
                lastModified = headOpened.connection.getHeaderField("Last-Modified").orEmpty().trim()
                contentDisp = headOpened.connection.getHeaderField("Content-Disposition")
                resumeState = when {
                    acceptRanges.equals("bytes", ignoreCase = true) -> ResumeSupportState.SUPPORTED
                    acceptRanges.equals("none", ignoreCase = true) -> ResumeSupportState.UNKNOWN // Verify via Range GET too!
                    else -> ResumeSupportState.UNKNOWN
                }
                ok = true
                winningProfile = defaultProfile
                winningCookies = headOpened.cookies ?: winningCookies
                CrashDiagnosticsLogger.logDownloadEvent(
                    "HEAD probe",
                    "code=$code len=$length acceptRanges='$acceptRanges' etagPresent=${etag.isNotEmpty()}"
                )
            } else {
                lastError = "HTTP $code"
                CrashDiagnosticsLogger.logDownloadEvent("HEAD probe", "code=$code host=${hostOf(finalUrl)}", LogSeverity.WARN)
            }
        } catch (e: Exception) {
            lastError = e.message ?: "HEAD failed"
            CrashDiagnosticsLogger.logDownloadEvent("HEAD probe failed", lastError, LogSeverity.WARN)
        } finally {
            headOpened?.connection?.disconnect()
        }

        // 2) Always verify actual partial download capability with a tiny GET Range: bytes=0-0 probe
        // whenever HEAD wasn't conclusive, lacked Content-Length, didn't confirm bytes, or returned HTML.
        var verifiedBy206 = false
        var rangeExplicitlyRejected = false
        if (!ok || length <= 0L || resumeState != ResumeSupportState.SUPPORTED || isHtmlResponse(contentType)) {
            outer@ for (profile in profiles) {
                val attempts = listOf("bytes=0-0", null)
                for (rangeHdr in attempts) {
                    var getOpened: OpenConnectionResult? = null
                    try {
                        getOpened = openWithRedirects(
                            initialUrl = if (ok) finalUrl else normalized,
                            method = "GET",
                            userAgent = userAgent,
                            referer = referer,
                            cookies = cookies,
                            authorization = authorization,
                            rangeHeader = rangeHdr,
                            timeoutMs = CONNECT_TIMEOUT_MS,
                            profile = profile,
                            profileId = profileId,
                            isIncognito = isIncognito
                        )
                        val code = getOpened.responseCode
                        val getType = getOpened.connection.contentType.orEmpty().substringBefore(';').trim()
                        val getDisp = getOpened.connection.getHeaderField("Content-Disposition")
                        val acceptRanges = getOpened.connection.getHeaderField("Accept-Ranges").orEmpty().trim()
                        val contentRange = getOpened.connection.getHeaderField("Content-Range")
                        val getEtag = getOpened.connection.getHeaderField("ETag").orEmpty().trim()
                        val getLastMod = getOpened.connection.getHeaderField("Last-Modified").orEmpty().trim()
                        val rangeTotal = parseContentRangeTotal(contentRange)

                        if (code == HttpURLConnection.HTTP_PARTIAL && isValidPartialRange(contentRange, expectedStart = 0L, expectedTotal = -1L)) {
                            finalUrl = getOpened.finalUrl
                            if (getType.isNotBlank()) contentType = getType
                            if (!getDisp.isNullOrBlank()) contentDisp = getDisp
                            if (getEtag.isNotBlank()) etag = getEtag
                            if (getLastMod.isNotBlank()) lastModified = getLastMod
                            if (rangeTotal > 0L) length = rangeTotal
                            resumeState = ResumeSupportState.SUPPORTED
                            verifiedBy206 = true
                            ok = true
                            lastError = ""
                            winningProfile = profile
                            winningCookies = getOpened.cookies ?: winningCookies
                            CrashDiagnosticsLogger.logDownloadEvent(
                                "Range probe OK",
                                "206 Content-Range='$contentRange' total=$length"
                            )
                            break@outer
                        } else if (code in 200..299) {
                            finalUrl = getOpened.finalUrl
                            if (getType.isNotBlank()) contentType = getType
                            if (!getDisp.isNullOrBlank()) contentDisp = getDisp
                            if (getEtag.isNotBlank()) etag = getEtag
                            if (getLastMod.isNotBlank()) lastModified = getLastMod
                            val cl = getOpened.connection.contentLengthLong
                            if (cl > 0L) length = cl
                            if (rangeHdr != null && code == HttpURLConnection.HTTP_OK) {
                                // Server returned full 200 to a Range: bytes=0-0 request -> does not support byte ranges on this endpoint.
                                if (acceptRanges.equals("bytes", ignoreCase = true)) {
                                    // Mixed signal: advertises bytes yet returned 200 on probe -> keep UNKNOWN until tested on offset > 0.
                                    resumeState = ResumeSupportState.UNKNOWN
                                } else {
                                    resumeState = ResumeSupportState.UNSUPPORTED
                                    rangeExplicitlyRejected = true
                                }
                                CrashDiagnosticsLogger.logDownloadEvent(
                                    "Range probe 200",
                                    "Server ignored Range: bytes=0-0 acceptRanges='$acceptRanges' -> $resumeState",
                                    LogSeverity.WARN
                                )
                            } else if (acceptRanges.equals("bytes", ignoreCase = true)) {
                                resumeState = ResumeSupportState.SUPPORTED
                            } else if (acceptRanges.equals("none", ignoreCase = true)) {
                                resumeState = ResumeSupportState.UNSUPPORTED
                                rangeExplicitlyRejected = true
                            }
                            ok = true
                            lastError = ""
                            winningProfile = profile
                            winningCookies = getOpened.cookies ?: winningCookies
                            break@outer
                        } else if (rangeHdr != null && code == 416) {
                            val totalFrom416 = parseContentRangeTotal(contentRange)
                            if (totalFrom416 == 0L) {
                                // Empty 0-byte resource on server.
                                length = 0L
                                resumeState = ResumeSupportState.UNSUPPORTED
                                ok = true
                                break@outer
                            }
                            rangeExplicitlyRejected = true
                            lastError = "HTTP 416"
                            continue
                        } else if (rangeHdr != null && (code == 403 || code == 400)) {
                            // Some firewalls reject Range header on probe; retry same profile without Range header.
                            lastError = "HTTP $code"
                            continue
                        } else if (!ok) {
                            lastError = "HTTP $code"
                            if (code != 403 && code != 406 && code != 400) {
                                break@outer
                            }
                        }
                    } catch (e: Exception) {
                        if (!ok) lastError = e.message ?: lastError
                        CrashDiagnosticsLogger.logDownloadEvent("GET probe failed", lastError, LogSeverity.WARN)
                        break
                    } finally {
                        getOpened?.connection?.disconnect()
                    }
                }
            }
        } else if (ok && resumeState == ResumeSupportState.SUPPORTED) {
            // Confirm HEAD's Accept-Ranges: bytes claim with a tiny 1-byte Range GET when possible.
            var verifyOpened: OpenConnectionResult? = null
            try {
                verifyOpened = openWithRedirects(
                    initialUrl = finalUrl,
                    method = "GET",
                    userAgent = userAgent,
                    referer = referer,
                    cookies = cookies,
                    authorization = authorization,
                    rangeHeader = "bytes=0-0",
                    timeoutMs = CONNECT_TIMEOUT_MS,
                    profile = winningProfile,
                    profileId = profileId,
                    isIncognito = isIncognito
                )
                val vCode = verifyOpened.responseCode
                val vRange = verifyOpened.connection.getHeaderField("Content-Range")
                val vEtag = verifyOpened.connection.getHeaderField("ETag").orEmpty().trim()
                val vMod = verifyOpened.connection.getHeaderField("Last-Modified").orEmpty().trim()
                if (vEtag.isNotBlank()) etag = vEtag
                if (vMod.isNotBlank()) lastModified = vMod
                if (vCode == HttpURLConnection.HTTP_PARTIAL && isValidPartialRange(vRange, 0L, -1L)) {
                    verifiedBy206 = true
                    finalUrl = verifyOpened.finalUrl
                    val total = parseContentRangeTotal(vRange)
                    if (total > 0L) length = total
                } else if (vCode == HttpURLConnection.HTTP_OK) {
                    // Server lied in HEAD Accept-Ranges: bytes!
                    resumeState = ResumeSupportState.UNKNOWN
                    CrashDiagnosticsLogger.logDownloadEvent("HEAD mismatch", "Advertised Accept-Ranges: bytes but returned 200 on bytes=0-0", LogSeverity.WARN)
                }
            } catch (_: Exception) {
                // Keep HEAD hint as UNKNOWN/SUPPORTED conservatively? Keep UNKNOWN only if never verified.
            } finally {
                verifyOpened?.connection?.disconnect()
            }
        }

        if (verifiedBy206) {
            resumeState = ResumeSupportState.SUPPORTED
        } else if (!ok) {
            resumeState = ResumeSupportState.UNKNOWN
        } else if (rangeExplicitlyRejected && resumeState != ResumeSupportState.SUPPORTED) {
            resumeState = ResumeSupportState.UNSUPPORTED
        }

        var rawGuessedName = guessFileName(finalUrl, contentDisp, contentType)
        val mimeExt = extFromMime(contentType)
        val queryExt = extractFormatFromQuery(finalUrl).ifBlank { extractFormatFromQuery(normalized) }
        var resolvedExt = sequenceOf(
            extractExt(rawGuessedName),
            queryExt,
            mimeExt
        ).firstOrNull { it.isNotBlank() && it !in AMBIGUOUS_EXTENSIONS }
            .orEmpty()
            .ifBlank { extractExt(rawGuessedName).ifBlank { mimeExt } }
        val hasExplicitBinInUrl = extractExt(finalUrl) == "bin" || extractExt(normalized) == "bin"
        val isAmbiguousExt = resolvedExt.isBlank() ||
            (resolvedExt in AMBIGUOUS_EXTENSIONS && !(resolvedExt == "bin" && hasExplicitBinInUrl && mimeExt.isBlank()))

        if (ok && isAmbiguousExt && !isHtmlResponse(contentType)) {
            var sniffOpened: OpenConnectionResult? = null
            try {
                sniffOpened = openWithRedirects(
                    initialUrl = finalUrl,
                    method = "GET",
                    userAgent = userAgent,
                    referer = referer,
                    cookies = winningCookies ?: cookies,
                    authorization = authorization,
                    rangeHeader = "bytes=0-255",
                    timeoutMs = CONNECT_TIMEOUT_MS,
                    profile = winningProfile,
                    profileId = profileId,
                    isIncognito = isIncognito
                )
                if (sniffOpened.responseCode in 200..299) {
                    val sniffDisp = sniffOpened.connection.getHeaderField("Content-Disposition")
                    val sniffType = sniffOpened.connection.contentType.orEmpty().substringBefore(';').trim()
                    if (!sniffDisp.isNullOrBlank()) contentDisp = sniffDisp
                    if (sniffType.isNotBlank() && (contentType.isBlank() || contentType.contains("octet-stream", true))) {
                        contentType = sniffType
                    }
                    finalUrl = sniffOpened.finalUrl
                    rawGuessedName = guessFileName(finalUrl, contentDisp, contentType)
                    val sMimeExt = extFromMime(contentType)
                    val sQueryExt = extractFormatFromQuery(finalUrl)
                    val sCandidate = sequenceOf(
                        extractExt(rawGuessedName),
                        sQueryExt,
                        sMimeExt
                    ).firstOrNull { it.isNotBlank() && it !in AMBIGUOUS_EXTENSIONS }
                    if (!sCandidate.isNullOrBlank()) {
                        resolvedExt = sCandidate
                    }

                    val stillAmbiguous = resolvedExt.isBlank() ||
                        (resolvedExt in AMBIGUOUS_EXTENSIONS && !(resolvedExt == "bin" && hasExplicitBinInUrl))
                    if (stillAmbiguous) {
                        val buf = ByteArray(256)
                        var read = 0
                        val ins = sniffOpened.connection.inputStream
                        while (read < buf.size) {
                            val n = ins.read(buf, read, buf.size - read)
                            if (n <= 0) break
                            read += n
                        }
                        val detected = detectExtensionFromMagicBytes(buf, read)
                        if (detected.isNotBlank()) {
                            resolvedExt = detected
                        }
                    }
                }
            } catch (_: Exception) {
                // Keep header/URL-derived name and extension
            } finally {
                sniffOpened?.connection?.disconnect()
            }
        }

        val cleanedGuessedName = stripTransferSuffix(rawGuessedName)
        val name = if (resolvedExt.isNotBlank()) {
            val currentExt = extractExt(cleanedGuessedName)
            when {
                currentExt.isBlank() -> "$cleanedGuessedName.$resolvedExt"
                currentExt in AMBIGUOUS_EXTENSIONS && resolvedExt !in AMBIGUOUS_EXTENSIONS ->
                    "${cleanedGuessedName.substringBeforeLast('.', cleanedGuessedName)}.$resolvedExt"
                else -> cleanedGuessedName
            }
        } else {
            cleanedGuessedName
        }
        val ext = resolvedExt.ifBlank { extractExt(name) }
        InternalProbeResult(
            LinkProbeResult(
                url = finalUrl,
                fileName = name,
                extension = ext,
                mimeType = contentType,
                contentLength = length,
                supportsRange = resumeState == ResumeSupportState.SUPPORTED,
                ok = ok,
                error = lastError,
                resumeState = resumeState,
                etag = etag,
                lastModified = lastModified
            ),
            winningProfile,
            winningCookies
        )
    }

    /**
     * Validates whether a refreshed or manually updated download link is compatible
     * with an existing partial download before overwriting the URL or resuming.
     */
    suspend fun validateReplacementLink(
        newUrl: String,
        expectedFileName: String,
        expectedFileExt: String,
        savedTotalBytes: Long,
        savedDownloadedBytes: Long,
        savedEtag: String,
        savedLastModified: String,
        userAgent: String? = null,
        referer: String? = null,
        cookies: String? = null,
        authorization: String? = null,
        profileId: String = "personal",
        isIncognito: Boolean = false
    ): LinkCompatibilityResult {
        val probe = probeLink(
            rawUrl = newUrl,
            userAgent = userAgent,
            referer = referer,
            cookies = cookies,
            authorization = authorization,
            profileId = profileId,
            isIncognito = isIncognito
        )
        if (!probe.ok) {
            return LinkCompatibilityResult(
                compatible = false,
                reason = "Link is not reachable (${probe.error.ifBlank { "request failed" }}). Partial file kept safe.",
                probe = probe
            )
        }
        val expectedExtNorm = expectedFileExt.trim().removePrefix(".").lowercase(Locale.ROOT)
            .ifBlank { extractExt(expectedFileName) }
        if ((expectsBinaryFile(expectedFileName, newUrl) || expectedExtNorm.uppercase(Locale.ROOT) in BINARY_EXTENSIONS) && isHtmlResponse(probe.mimeType)) {
            return LinkCompatibilityResult(
                compatible = false,
                reason = "Link returned a webpage instead of a downloadable file. Open it in the browser and trigger the real file download.",
                probe = probe
            )
        }
        if (savedTotalBytes > 0L && probe.contentLength > 0L && probe.contentLength != savedTotalBytes) {
            return LinkCompatibilityResult(
                compatible = false,
                reason = "File size mismatch (expected ${savedTotalBytes} bytes, new link is ${probe.contentLength} bytes). Partial file kept safe.",
                probe = probe
            )
        }
        if (savedDownloadedBytes > 0L && isResourceModified(
                savedEtag = savedEtag,
                savedLastModified = savedLastModified,
                responseEtag = probe.etag,
                responseLastModified = probe.lastModified
            )
        ) {
            return LinkCompatibilityResult(
                compatible = false,
                reason = "Remote file has changed (ETag/Last-Modified mismatch). Restart from 0% to download the new version.",
                probe = probe
            )
        }
        val probeExtNorm = probe.extension.trim().removePrefix(".").lowercase(Locale.ROOT)
            .ifBlank { extFromMime(probe.mimeType) }
        if (expectedExtNorm.isNotBlank() &&
            expectedExtNorm !in AMBIGUOUS_EXTENSIONS &&
            probeExtNorm.isNotBlank() &&
            probeExtNorm !in AMBIGUOUS_EXTENSIONS &&
            expectedExtNorm != probeExtNorm
        ) {
            return LinkCompatibilityResult(
                compatible = false,
                reason = "File type mismatch (expected .$expectedExtNorm, new link is .$probeExtNorm). Partial file kept safe.",
                probe = probe
            )
        }
        if (savedDownloadedBytes > 0L && probe.resumeState == ResumeSupportState.UNSUPPORTED) {
            return LinkCompatibilityResult(
                compatible = false,
                reason = "New link does not support resuming partial downloads (no HTTP Range support). Restart from 0% instead.",
                probe = probe
            )
        }
        return LinkCompatibilityResult(
            compatible = true,
            reason = if (probe.supportsRange) "Compatible · resumable" else "Compatible",
            probe = probe
        )
    }

    /**
     * Scans a pasted website URL for downloadable media links (video, audio, images, files, PDFs/docs).
     */
    suspend fun scanRemoteUrl(
        rawUrl: String,
        settings: DownloadSettingsState,
        userAgent: String? = null,
        referer: String? = null,
        cookies: String? = null,
        profileId: String = "personal",
        isIncognito: Boolean = false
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
                cookies = cookies,
                timeoutMs = READ_TIMEOUT_MS,
                profileId = profileId,
                isIncognito = isIncognito
            )
            val finalUrl = opened.finalUrl
            val ctype = opened.connection.contentType.orEmpty().lowercase(Locale.ROOT)
            val baseUri = Uri.parse(finalUrl)

            if (!ctype.contains("text/html") && !ctype.contains("application/xhtml")) {
                val hint = when {
                    ctype.startsWith("image/") -> "image"
                    ctype.startsWith("video/") -> "video"
                    ctype.startsWith("audio/") -> "audio"
                    else -> ""
                }
                val item = buildMediaItem(
                    url = finalUrl,
                    label = guessFileName(finalUrl, opened.connection.getHeaderField("Content-Disposition"), ctype),
                    sizeBytes = opened.connection.contentLengthLong.coerceAtLeast(0L),
                    kindHint = hint
                )
                return@withContext filterItems(listOfNotNull(item), settings)
            }

            val html = opened.connection.inputStream.bufferedReader().use {
                app.breeze.browser.data.BoundedStreamReader.readText(it, 400_000, truncateIfExceeded = true).orEmpty()
            }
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
            val imgRegex = Regex("""<img\b[^>]*?(?:data-src|src)=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            for (match in imgRegex.findAll(html)) {
                if (results.size >= 80) break
                val rawLink = match.groupValues[1].trim()
                val resolved = resolveAgainst(baseUri, rawLink) ?: continue
                if (!seen.add(resolved)) continue
                val built = buildMediaItem(
                    url = resolved,
                    label = guessFileName(resolved, null, "image/jpeg"),
                    sizeBytes = 0L,
                    kindHint = "image"
                ) ?: continue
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

    private fun stripTransferSuffix(rawName: String): String {
        var cur = rawName.trim()
        while (true) {
            val lower = cur.lowercase(Locale.ROOT)
            val matched = TRANSFER_TEMP_SUFFIXES.firstOrNull { suffix ->
                lower.endsWith(suffix) && cur.length > suffix.length + 1
            } ?: break
            val candidate = cur.dropLast(matched.length)
            // Only strip transfer suffix when something meaningful remains (e.g. movie.mkv.part -> movie.mkv)
            cur = if (candidate.contains('.')) candidate else break
        }
        return cur
    }

    private fun extractFormatFromQuery(url: String): String {
        val rawQuery = url.substringAfter('?', "").substringBefore('#')
        if (rawQuery.isBlank()) return ""
        val allowed = setOf(
            "jpg", "jpeg", "png", "webp", "gif", "avif", "bmp", "svg",
            "mp4", "mkv", "webm", "mov", "avi", "flv", "m4v", "ts", "wmv", "m3u8",
            "mp3", "m4a", "flac", "wav", "ogg", "aac", "opus",
            "zip", "rar", "7z", "pdf", "apk"
        )
        for (pair in rawQuery.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val k = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }
                .getOrDefault(pair.substring(0, eq))
                .lowercase(Locale.ROOT)
                .trim()
            val vRaw = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }
                .getOrDefault(pair.substring(eq + 1))
                .trim()
            when (k) {
                "format", "fm", "ext" -> {
                    val v = vRaw.removePrefix(".").lowercase(Locale.ROOT)
                    if (v in allowed) return v
                }
                "response-content-type", "content-type", "mime", "ct" -> {
                    val mExt = extFromMime(vRaw)
                    if (mExt.isNotBlank()) return mExt
                }
            }
        }
        return ""
    }

    fun buildMediaItem(
        url: String,
        label: String,
        sizeBytes: Long,
        kindHint: String = ""
    ): MediaItem? {
        if (url.isBlank() || url.startsWith("data:") || url.startsWith("blob:")) return null
        val ext = extractExt(url)
            .ifBlank { extractExt(label) }
            .ifBlank { extractFormatFromQuery(url) }
            .lowercase(Locale.ROOT)
        val normalizedHint = kindHint.trim().lowercase(Locale.ROOT)
        val (cat, typeLabel, qRank) = when {
            ext in setOf("m3u8", "mkv", "mp4", "webm", "mov", "avi", "m4v", "ts", "flv", "3gp") -> Triple(
                GrabberCategory.VIDEO,
                "Video",
                when (ext) {
                    "mkv" -> 100
                    "mp4" -> 90
                    "m3u8" -> 85
                    else -> 70
                }
            )
            ext in setOf("mp3", "flac", "wav", "m4a", "ogg", "aac", "opus") -> Triple(
                GrabberCategory.AUDIO,
                "Audio",
                if (ext == "flac" || ext == "wav") 95 else 60
            )
            ext in setOf("png", "jpg", "jpeg", "webp", "gif", "svg", "bmp", "avif", "heic", "heif") -> Triple(
                GrabberCategory.IMAGES,
                "Image",
                if (ext == "png" || ext == "avif") 50 else 40
            )
            ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt") -> Triple(
                GrabberCategory.DOCUMENTS,
                "Document",
                45
            )
            normalizedHint == "video" -> Triple(GrabberCategory.VIDEO, "Video", 70)
            normalizedHint == "audio" -> Triple(GrabberCategory.AUDIO, "Audio", 60)
            normalizedHint == "image" -> Triple(GrabberCategory.IMAGES, "Image", 40)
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

    fun readMetadata(destFile: File): PartialDownloadMetadata? {
        val metaFile = metadataFileFor(destFile)
        if (!metaFile.isFile) return null
        return runCatching {
            val map = LinkedHashMap<String, String>()
            metaFile.readLines(Charsets.UTF_8).forEach { line ->
                val idx = line.indexOf('=')
                if (idx > 0) {
                    val key = line.substring(0, idx).trim()
                    val value = unescapeMetaValue(line.substring(idx + 1))
                    map[key] = value
                }
            }
            if (map.isEmpty()) return null
            val stateRaw = map["resumeState"] ?: ResumeSupportState.UNKNOWN.name
            val state = ResumeSupportState.entries.firstOrNull { it.name == stateRaw }
                ?: ResumeSupportState.UNKNOWN
            val parsedSegments = parseSegments(map["segments"].orEmpty())
            PartialDownloadMetadata(
                url = map["url"].orEmpty(),
                destFileName = map["destFileName"]?.ifBlank { destFile.name } ?: destFile.name,
                totalBytes = map["totalBytes"]?.toLongOrNull() ?: 0L,
                partsCount = (map["partsCount"]?.toIntOrNull() ?: 1).coerceAtLeast(1),
                downloadedBytes = map["downloadedBytes"]?.toLongOrNull() ?: 0L,
                resumeState = state,
                etag = map["etag"].orEmpty(),
                lastModified = map["lastModified"].orEmpty(),
                singleStreamTempName = map["singleStreamTempName"].orEmpty(),
                segments = parsedSegments
            )
        }.getOrNull()
    }

    internal fun writeMetadata(destFile: File, meta: PartialDownloadMetadata, fsync: Boolean = false) {
        val metaFile = metadataFileFor(destFile)
        runCatching {
            val body = buildString {
                append("url=").append(escapeMetaValue(meta.url)).append('\n')
                append("destFileName=").append(escapeMetaValue(meta.destFileName)).append('\n')
                append("totalBytes=").append(meta.totalBytes).append('\n')
                append("partsCount=").append(meta.partsCount).append('\n')
                append("downloadedBytes=").append(meta.downloadedBytes).append('\n')
                append("resumeState=").append(meta.resumeState.name).append('\n')
                append("etag=").append(escapeMetaValue(meta.etag)).append('\n')
                append("lastModified=").append(escapeMetaValue(meta.lastModified)).append('\n')
                append("singleStreamTempName=").append(escapeMetaValue(meta.singleStreamTempName)).append('\n')
                if (meta.segments.isNotEmpty()) {
                    append("segments=").append(serializeSegments(meta.segments)).append('\n')
                }
            }
            val tmp = File(metaFile.parentFile, "${metaFile.name}.tmp")
            FileOutputStream(tmp, false).use { fos ->
                fos.write(body.toByteArray(Charsets.UTF_8))
                fos.flush()
                if (fsync) {
                    runCatching { fos.fd.sync() }
                }
            }
            if (!tmp.renameTo(metaFile)) {
                metaFile.writeText(body, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    internal fun serializeSegments(segments: List<DownloadSegment>): String =
        segments.joinToString(";") { "${it.start}:${it.downloaded}:${it.end}" }

    internal fun parseSegments(raw: String): List<DownloadSegment> {
        if (raw.isBlank()) return emptyList()
        return raw.split(';').mapNotNull { entry ->
            val parts = entry.trim().split(':')
            if (parts.size != 3) return@mapNotNull null
            val start = parts[0].toLongOrNull() ?: return@mapNotNull null
            val downloaded = parts[1].toLongOrNull() ?: return@mapNotNull null
            val end = parts[2].toLongOrNull() ?: return@mapNotNull null
            if (start < 0L || end < start || downloaded < 0L) return@mapNotNull null
            val length = end - start + 1L
            DownloadSegment(start = start, downloaded = downloaded.coerceAtMost(length), end = end)
        }
    }

    internal fun initialSegments(totalBytes: Long, parts: Int): List<DownloadSegment> {
        if (totalBytes <= 0L) return emptyList()
        val count = parts.coerceIn(1, 32).let { req ->
            if (totalBytes < MIN_SPLIT_SEGMENT_BYTES * 2L) 1 else minOf(req, (totalBytes / MIN_SPLIT_SEGMENT_BYTES).toInt().coerceAtLeast(1))
        }
        val base = totalBytes / count
        return List(count) { idx ->
            val start = idx * base
            val end = if (idx == count - 1) totalBytes - 1L else (start + base - 1L)
            DownloadSegment(start = start, downloaded = 0L, end = end)
        }
    }

    /**
     * Validates that a segment table forms an exact, contiguous, non-overlapping cover of [0, totalBytes - 1].
     */
    internal fun validateSegmentsIntegrity(segments: List<DownloadSegment>, totalBytes: Long): Boolean {
        if (totalBytes <= 0L || segments.isEmpty()) return false
        var expectedStart = 0L
        for (seg in segments) {
            if (seg.start != expectedStart || seg.end < seg.start) return false
            if (seg.downloaded < 0L || seg.downloaded > seg.length) return false
            expectedStart = seg.end + 1L
        }
        return expectedStart == totalBytes
    }

    /**
     * Safely adjusts a segment list to match a new requested part count WITHOUT discarding
     * or corrupting any already-downloaded byte.
     * - Increasing parts splits the largest remaining unfinished ranges at their midpoint.
     * - Decreasing parts leaves existing intervals intact so workers simply run with lower concurrency.
     */
    internal fun rebalanceSegmentsForPartCount(
        segments: List<DownloadSegment>,
        targetParts: Int,
        minSplitBytes: Long = MIN_SPLIT_SEGMENT_BYTES
    ): List<DownloadSegment> {
        val safeTarget = targetParts.coerceIn(1, 32)
        if (segments.isEmpty()) return segments
        val list = segments.toMutableList()
        while (list.size < safeTarget) {
            val splitIdx = list.indices
                .filter { list[it].remaining >= minSplitBytes * 2L }
                .maxByOrNull { list[it].remaining }
                ?: break
            val seg = list[splitIdx]
            val mid = seg.cursor + (seg.remaining / 2L)
            if (mid <= seg.cursor || mid > seg.end) break
            val left = DownloadSegment(start = seg.start, downloaded = seg.downloaded, end = mid - 1L)
            val right = DownloadSegment(start = mid, downloaded = 0L, end = seg.end)
            list[splitIdx] = left
            list.add(splitIdx + 1, right)
        }
        return list
    }

    private fun escapeMetaValue(raw: String): String =
        raw.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r")

    private fun unescapeMetaValue(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                when (raw[i + 1]) {
                    'n' -> { sb.append('\n'); i += 2; continue }
                    'r' -> { sb.append('\r'); i += 2; continue }
                    '\\' -> { sb.append('\\'); i += 2; continue }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun metadataFileFor(destFile: File): File =
        File(destFile.parentFile, "${destFile.name}$META_SUFFIX")

    private fun singleTempFileFor(destFile: File): File =
        File(destFile.parentFile, "${destFile.name}$SINGLE_PART_SUFFIX")

    private fun existingMultiPartBytes(destFile: File, parts: Int): Long {
        var total = 0L
        for (idx in 0 until parts) {
            val f = File(destFile.parentFile, "${destFile.name}.part$idx")
            if (f.isFile) total += f.length()
        }
        return total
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
        cookies: String? = null,
        authorization: String? = null,
        existingFilePath: String? = null,
        overwriteExisting: Boolean = false,
        savedEtag: String = "",
        savedLastModified: String = "",
        savedTotalBytes: Long = 0L,
        savedPartsCount: Int = 0,
        profileId: String = "personal",
        isIncognito: Boolean = false,
        onProgress: (DownloadProgressUpdate) -> Unit
    ): Result<File> = downloadFileToDir(
        url = url,
        fileName = fileName,
        partsRequested = partsRequested,
        retryLimit = retryLimit,
        retryIntervalSec = retryIntervalSec,
        speedLimitKBps = speedLimitKBps,
        outputDir = outputDir,
        userAgent = userAgent,
        referer = referer,
        cookies = cookies,
        authorization = authorization,
        existingFilePath = existingFilePath,
        overwriteExisting = overwriteExisting,
        savedEtag = savedEtag,
        savedLastModified = savedLastModified,
        savedTotalBytes = savedTotalBytes,
        savedPartsCount = savedPartsCount,
        profileId = profileId,
        isIncognito = isIncognito,
        onProgress = onProgress
    )

    internal suspend fun downloadFileToDir(
        url: String,
        fileName: String,
        partsRequested: Int,
        retryLimit: Int,
        retryIntervalSec: Int,
        speedLimitKBps: Int,
        outputDir: File,
        userAgent: String? = null,
        referer: String? = null,
        cookies: String? = null,
        authorization: String? = null,
        existingFilePath: String? = null,
        overwriteExisting: Boolean = false,
        savedEtag: String = "",
        savedLastModified: String = "",
        savedTotalBytes: Long = 0L,
        savedPartsCount: Int = 0,
        profileId: String = "personal",
        isIncognito: Boolean = false,
        onProgress: (DownloadProgressUpdate) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!outputDir.exists()) outputDir.mkdirs()

        val destFile = resolveDestinationFile(outputDir, fileName, existingFilePath, overwriteExisting)
        // Per-file Mutex guarantees two coroutines can NEVER write/truncate/rename the same file concurrently.
        lockFor(destFile).withLock {
            downloadFileToDirLocked(
                url = url,
                destFile = destFile,
                partsRequested = partsRequested,
                retryLimit = retryLimit,
                retryIntervalSec = retryIntervalSec,
                speedLimitKBps = speedLimitKBps,
                userAgent = userAgent,
                referer = referer,
                cookies = cookies,
                authorization = authorization,
                existingFilePath = existingFilePath,
                overwriteExisting = overwriteExisting,
                savedEtag = savedEtag,
                savedLastModified = savedLastModified,
                savedTotalBytes = savedTotalBytes,
                savedPartsCount = savedPartsCount,
                profileId = profileId,
                isIncognito = isIncognito,
                onProgress = onProgress
            )
        }
    }

    private suspend fun downloadFileToDirLocked(
        url: String,
        destFile: File,
        partsRequested: Int,
        retryLimit: Int,
        retryIntervalSec: Int,
        speedLimitKBps: Int,
        userAgent: String?,
        referer: String?,
        cookies: String?,
        authorization: String?,
        existingFilePath: String?,
        overwriteExisting: Boolean,
        savedEtag: String,
        savedLastModified: String,
        savedTotalBytes: Long,
        savedPartsCount: Int,
        profileId: String,
        isIncognito: Boolean,
        onProgress: (DownloadProgressUpdate) -> Unit
    ): Result<File> {
        val tempSingleFile = singleTempFileFor(destFile)
        if (overwriteExisting) {
            runCatching {
                if (destFile.exists()) destFile.delete()
                if (tempSingleFile.exists()) tempSingleFile.delete()
                cleanPartFiles(destFile, 32)
                metadataFileFor(destFile).delete()
            }
        }

        val sidecar = if (!overwriteExisting) readMetadata(destFile) else null
        val effectiveSavedEtag = savedEtag.ifBlank { sidecar?.etag.orEmpty() }
        val effectiveSavedLastMod = savedLastModified.ifBlank { sidecar?.lastModified.orEmpty() }
        val savedSegments = if (!overwriteExisting && sidecar != null && sidecar.totalBytes > 0L &&
            validateSegmentsIntegrity(sidecar.segments, sidecar.totalBytes)
        ) {
            sidecar.segments
        } else {
            emptyList()
        }
        val legacyPartsHint = if (savedSegments.isEmpty()) {
            when {
                sidecar != null && sidecar.partsCount > 1 && existingMultiPartBytes(destFile, sidecar.partsCount) > 0L -> sidecar.partsCount
                savedPartsCount > 1 && existingMultiPartBytes(destFile, savedPartsCount) > 0L -> savedPartsCount
                else -> 0
            }
        } else 0
        val hasExistingSinglePartial = !overwriteExisting && savedSegments.isEmpty() && (
            (tempSingleFile.isFile && tempSingleFile.length() > 0L) ||
                (!existingFilePath.isNullOrBlank() && destFile.isFile && destFile.length() > 0L)
            )
        val hasAnyPartial = savedSegments.isNotEmpty() || legacyPartsHint > 0 || hasExistingSinglePartial

        val probed = probeLinkInternal(
            rawUrl = url,
            userAgent = userAgent,
            referer = referer,
            cookies = cookies,
            authorization = authorization,
            profileId = profileId,
            isIncognito = isIncognito
        )
        val probe = probed.publicResult
        val winningProfile = probed.headerProfile
        val targetUrl = if (probe.ok && probe.url.isNotBlank()) probe.url else url
        val effectiveCookies = if (isSameOrigin(url, targetUrl)) {
            mergeCookieStrings(probed.cookies, cookies)
        } else {
            cookies
        }

        if (expectsBinaryFile(destFile.name, targetUrl) && probe.ok && isHtmlResponse(probe.mimeType)) {
            val msg = "Server returned a webpage instead of ${destFile.name}. Open the link in browser and trigger download again."
            CrashDiagnosticsLogger.logDownloadEvent("Rejected HTML", msg, LogSeverity.WARN)
            return Result.failure(IllegalStateException(msg))
        }

        // Reject resume cleanly if the remote resource changed its ETag or Last-Modified since partial bytes were saved.
        if (hasAnyPartial && probe.ok && isResourceModified(
                savedEtag = effectiveSavedEtag,
                savedLastModified = effectiveSavedLastMod,
                responseEtag = probe.etag,
                responseLastModified = probe.lastModified
            )
        ) {
            val msg = "Remote file changed on server (ETag/Last-Modified mismatch). Existing partial file preserved — restart to download the new version."
            CrashDiagnosticsLogger.logDownloadEvent("Resource changed", "${destFile.name}: $msg", LogSeverity.WARN)
            return Result.failure(ResumeRejectedException(msg, probe.resumeState))
        }

        val activeEtag = probe.etag.ifBlank { effectiveSavedEtag }
        val activeLastMod = probe.lastModified.ifBlank { effectiveSavedLastMod }
        val total = when {
            probe.contentLength > 0L -> probe.contentLength
            sidecar != null && sidecar.totalBytes > 0L -> sidecar.totalBytes
            savedTotalBytes > 0L -> savedTotalBytes
            else -> 0L
        }

        if (savedSegments.isNotEmpty() && sidecar != null && sidecar.totalBytes > 0L && total > 0L && total != sidecar.totalBytes) {
            val msg = "Remote file size changed (${sidecar.totalBytes} -> $total bytes). Existing partial file preserved — restart to re-download."
            CrashDiagnosticsLogger.logDownloadEvent("Size mismatch", "${destFile.name}: $msg", LogSeverity.WARN)
            return Result.failure(ResumeRejectedException(msg, probe.resumeState))
        }

        val activeResumeState = when {
            probe.resumeState == ResumeSupportState.SUPPORTED -> ResumeSupportState.SUPPORTED
            hasAnyPartial && probe.resumeState == ResumeSupportState.UNKNOWN -> sidecar?.resumeState ?: ResumeSupportState.UNKNOWN
            else -> probe.resumeState
        }

        val requestedParts = partsRequested.coerceIn(1, 32)
        val maxAttempts = if (retryLimit == 0) Int.MAX_VALUE else retryLimit.coerceIn(1, 20)

        val singleResumeTarget = when {
            tempSingleFile.isFile && tempSingleFile.length() > 0L -> tempSingleFile
            !existingFilePath.isNullOrBlank() && destFile.isFile && destFile.length() > 0L && !overwriteExisting -> destFile
            else -> tempSingleFile
        }

        // Legacy .part0..N path ONLY for pre-existing downloads created before the unified segment manifest.
        var useLegacyParts = legacyPartsHint > 1
        var legacyParts = legacyPartsHint

        // Determine if we can run the unified positional FileChannel engine (supports lossless increase/decrease of parts!).
        val canUseSegmented = !useLegacyParts &&
            total > MIN_SPLIT_SEGMENT_BYTES &&
            (savedSegments.isNotEmpty() || (activeResumeState == ResumeSupportState.SUPPORTED && (requestedParts > 1 || hasExistingSinglePartial))) &&
            !(hasExistingSinglePartial && singleResumeTarget.canonicalPath == destFile.canonicalPath)

        var currentSegments: List<DownloadSegment> = when {
            !canUseSegmented -> emptyList()
            savedSegments.isNotEmpty() && total == sidecar?.totalBytes -> {
                val safeDataLen = if (tempSingleFile.isFile) tempSingleFile.length() else 0L
                val clamped = savedSegments.map { seg ->
                    val maxAllowedFromDisk = (safeDataLen - seg.start).coerceIn(0L, seg.length)
                    seg.copy(downloaded = minOf(seg.downloaded, maxAllowedFromDisk))
                }
                if (requestedParts > clamped.size && activeResumeState == ResumeSupportState.SUPPORTED) {
                    rebalanceSegmentsForPartCount(clamped, requestedParts)
                } else {
                    clamped
                }
            }
            hasExistingSinglePartial && tempSingleFile.isFile && tempSingleFile.length() in 1L..total -> {
                val existingLen = tempSingleFile.length()
                val baseSeg = listOf(DownloadSegment(start = 0L, downloaded = existingLen, end = total - 1L))
                if (requestedParts > 1 && activeResumeState == ResumeSupportState.SUPPORTED) {
                    rebalanceSegmentsForPartCount(baseSeg, requestedParts)
                } else {
                    baseSeg
                }
            }
            else -> initialSegments(total, requestedParts)
        }

        var attempt = 0
        var lastError: Exception? = null
        while (attempt < maxAttempts && currentCoroutineContext().isActive) {
            attempt++
            try {
                if (useLegacyParts && total > 0L) {
                    val existingSegBytes = existingMultiPartBytes(destFile, legacyParts)
                    try {
                        runMultiPart(
                            url = targetUrl,
                            expectedFileName = destFile.name,
                            totalBytes = total,
                            parts = legacyParts,
                            maxConcurrentParts = minOf(legacyParts, requestedParts),
                            speedLimitKBps = speedLimitKBps,
                            destFile = destFile,
                            userAgent = userAgent,
                            referer = referer,
                            cookies = effectiveCookies,
                            authorization = authorization,
                            etag = activeEtag,
                            lastModified = activeLastMod,
                            headerProfile = winningProfile,
                            profileId = profileId,
                            isIncognito = isIncognito,
                            onProgress = onProgress
                        )
                    } catch (rnse: RangeNotSupportedException) {
                        val savedNow = existingMultiPartBytes(destFile, legacyParts)
                        if (savedNow > 0L || existingSegBytes > 0L) {
                            CrashDiagnosticsLogger.logDownloadEvent(
                                "Parallel fallback",
                                "Retrying remaining segments sequentially (saved=$savedNow bytes): ${rnse.message}",
                                LogSeverity.WARN
                            )
                            runMultiPart(
                                url = targetUrl,
                                expectedFileName = destFile.name,
                                totalBytes = total,
                                parts = legacyParts,
                                maxConcurrentParts = 1,
                                speedLimitKBps = speedLimitKBps,
                                destFile = destFile,
                                userAgent = userAgent,
                                referer = referer,
                                cookies = effectiveCookies,
                                authorization = authorization,
                                etag = activeEtag,
                                lastModified = activeLastMod,
                                headerProfile = winningProfile,
                                profileId = profileId,
                                isIncognito = isIncognito,
                                onProgress = onProgress
                            )
                        } else {
                            cleanPartFiles(destFile, legacyParts)
                            useLegacyParts = false
                            legacyParts = 1
                            runSingleStreamWithFallbacks(
                                url = targetUrl,
                                expectedFileName = destFile.name,
                                totalBytes = total,
                                speedLimitKBps = speedLimitKBps,
                                destFile = destFile,
                                partialFile = tempSingleFile,
                                userAgent = userAgent,
                                referer = referer,
                                cookies = effectiveCookies,
                                authorization = authorization,
                                etag = activeEtag,
                                lastModified = activeLastMod,
                                preferredProfile = winningProfile,
                                resumeState = rnse.resumeState,
                                profileId = profileId,
                                isIncognito = isIncognito,
                                onProgress = onProgress
                            )
                        }
                    }
                } else if (currentSegments.isNotEmpty() && total > 0L) {
                    try {
                        runSegmentedDownload(
                            url = targetUrl,
                            expectedFileName = destFile.name,
                            totalBytes = total,
                            initialSegs = currentSegments,
                            maxConcurrentParts = requestedParts,
                            speedLimitKBps = speedLimitKBps,
                            destFile = destFile,
                            dataFile = tempSingleFile,
                            userAgent = userAgent,
                            referer = referer,
                            cookies = effectiveCookies,
                            authorization = authorization,
                            etag = activeEtag,
                            lastModified = activeLastMod,
                            headerProfile = winningProfile,
                            profileId = profileId,
                            isIncognito = isIncognito,
                            onProgress = onProgress
                        )
                    } catch (rnse: RangeNotSupportedException) {
                        val reloadedMeta = readMetadata(destFile)
                        val savedNow = reloadedMeta?.segments?.sumOf { it.downloaded } ?: (reloadedMeta?.downloadedBytes ?: 0L)
                        if (savedNow > 0L) {
                            // Server throttled parallel connections after bytes were already written.
                            // Continue remaining segments strictly sequentially (1 active connection) with zero corruption!
                            val updatedSegs = reloadedMeta?.segments?.takeIf { validateSegmentsIntegrity(it, total) } ?: currentSegments
                            currentSegments = updatedSegs
                            CrashDiagnosticsLogger.logDownloadEvent(
                                "Parallel fallback",
                                "Continuing segmented download sequentially (saved=$savedNow bytes): ${rnse.message}",
                                LogSeverity.WARN
                            )
                            runSegmentedDownload(
                                url = targetUrl,
                                expectedFileName = destFile.name,
                                totalBytes = total,
                                initialSegs = updatedSegs,
                                maxConcurrentParts = 1,
                                speedLimitKBps = speedLimitKBps,
                                destFile = destFile,
                                dataFile = tempSingleFile,
                                userAgent = userAgent,
                                referer = referer,
                                cookies = effectiveCookies,
                                authorization = authorization,
                                etag = activeEtag,
                                lastModified = activeLastMod,
                                headerProfile = winningProfile,
                                profileId = profileId,
                                isIncognito = isIncognito,
                                onProgress = onProgress
                            )
                        } else {
                            // Zero real bytes written yet (file may only be pre-allocated with zeros):
                            // delete the pre-allocated temp file and fall back cleanly to single-stream download.
                            currentSegments = emptyList()
                            runCatching { metadataFileFor(destFile).delete() }
                            runCatching { if (tempSingleFile.exists()) tempSingleFile.delete() }
                            runSingleStreamWithFallbacks(
                                url = targetUrl,
                                expectedFileName = destFile.name,
                                totalBytes = total,
                                speedLimitKBps = speedLimitKBps,
                                destFile = destFile,
                                partialFile = tempSingleFile,
                                userAgent = userAgent,
                                referer = referer,
                                cookies = effectiveCookies,
                                authorization = authorization,
                                etag = activeEtag,
                                lastModified = activeLastMod,
                                preferredProfile = winningProfile,
                                resumeState = rnse.resumeState,
                                profileId = profileId,
                                isIncognito = isIncognito,
                                onProgress = onProgress
                            )
                        }
                    }
                } else {
                    runSingleStreamWithFallbacks(
                        url = targetUrl,
                        expectedFileName = destFile.name,
                        totalBytes = total,
                        speedLimitKBps = speedLimitKBps,
                        destFile = destFile,
                        partialFile = singleResumeTarget,
                        userAgent = userAgent,
                        referer = referer,
                        cookies = effectiveCookies,
                        authorization = authorization,
                        etag = activeEtag,
                        lastModified = activeLastMod,
                        preferredProfile = winningProfile,
                        resumeState = activeResumeState,
                        profileId = profileId,
                        isIncognito = isIncognito,
                        onProgress = onProgress
                    )
                }
                metadataFileFor(destFile).delete()
                return Result.success(destFile)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: ResumeRejectedException) {
                lastError = e
                CrashDiagnosticsLogger.logDownloadEvent("Resume rejected", "${destFile.name}: ${e.message}", LogSeverity.WARN)
                break
            } catch (e: HttpStatusException) {
                lastError = e
                CrashDiagnosticsLogger.logDownloadEvent("HTTP error", "${destFile.name}: ${e.message}", LogSeverity.ERROR)
                if (e.code in setOf(401, 403, 404, 410, 416)) {
                    break
                }
                if (!currentCoroutineContext().isActive) break
                if (attempt < maxAttempts) {
                    delay(retryIntervalSec.coerceIn(1, 60) * 1000L)
                }
            } catch (e: Exception) {
                lastError = e
                CrashDiagnosticsLogger.logError("Downloader", "Attempt $attempt/$maxAttempts failed for ${destFile.name}", e)
                if (e.message?.contains("webpage instead of", ignoreCase = true) == true) {
                    break
                }
                if (!currentCoroutineContext().isActive) break
                if (currentSegments.isNotEmpty()) {
                    val latest = readMetadata(destFile)?.segments
                    if (!latest.isNullOrEmpty() && validateSegmentsIntegrity(latest, total)) {
                        currentSegments = latest
                    }
                }
                if (attempt < maxAttempts) {
                    delay(retryIntervalSec.coerceIn(1, 60) * 1000L)
                }
            }
        }
        return Result.failure(lastError ?: IllegalStateException("Download failed"))
    }

    private fun resolveDestinationFile(
        dir: File,
        desiredName: String,
        existingFilePath: String?,
        overwriteExisting: Boolean = false
    ): File {
        if (!existingFilePath.isNullOrBlank()) {
            val existing = File(existingFilePath)
            val parentMatch = runCatching { existing.parentFile?.canonicalPath == dir.canonicalPath }.getOrDefault(false)
            if (parentMatch && existing.name.isNotBlank()) {
                val stripped = if (existing.name.endsWith(SINGLE_PART_SUFFIX)) {
                    existing.name.removeSuffix(SINGLE_PART_SUFFIX)
                } else existing.name
                return File(dir, stripped)
            }
        }
        val safeName = sanitizeFileName(desiredName)
        if (overwriteExisting) {
            return File(dir, safeName)
        }
        return resolveOutputFile(dir, safeName)
    }

    private fun cleanPartFiles(destFile: File, parts: Int) {
        for (idx in 0 until parts) {
            try {
                File(destFile.parentFile, "${destFile.name}.part$idx").delete()
            } catch (_: Exception) {
            }
        }
    }

    private fun writeBufferFullyAt(channel: FileChannel, bytes: ByteArray, length: Int, fileOffset: Long) {
        val buf = ByteBuffer.wrap(bytes, 0, length)
        var pos = fileOffset
        while (buf.hasRemaining()) {
            val written = channel.write(buf, pos)
            if (written <= 0) throw IOException("Disk write returned 0 bytes at offset $pos")
            pos += written
        }
    }

    /**
     * Zero-copy, thread-safe positional download engine inspired by 1DM / ADM / ClintBrowser:
     * - All parallel segment workers write directly into exact byte offsets of a single `.part` file via `FileChannel.write(buf, pos)` (pwrite64).
     * - Eliminates the slow, double-disk-space `.merging` copy step on completion (instant O(1) rename to final `.mkv` / `.mp4`).
     * - Supports lossless increasing/decreasing of part count across pause/resume without moving or discarding any byte.
     * - Handles CDN-capped 206 responses by looping within each segment until its exact range is filled.
     * - Retries transient per-segment errors without aborting healthy sibling workers.
     * - Strictly verifies contiguous coverage and exact `dataFile.length() == totalBytes` before renaming to `destFile`.
     */
    private suspend fun runSegmentedDownload(
        url: String,
        expectedFileName: String,
        totalBytes: Long,
        initialSegs: List<DownloadSegment>,
        maxConcurrentParts: Int,
        speedLimitKBps: Int,
        destFile: File,
        dataFile: File,
        userAgent: String?,
        referer: String?,
        cookies: String?,
        authorization: String?,
        etag: String,
        lastModified: String,
        headerProfile: HeaderProfile,
        profileId: String = "personal",
        isIncognito: Boolean = false,
        onProgress: (DownloadProgressUpdate) -> Unit
    ) = coroutineScope {
        require(validateSegmentsIntegrity(initialSegs, totalBytes)) {
            "Segment manifest integrity check failed for $expectedFileName"
        }
        val segCount = initialSegs.size
        val segStarts = LongArray(segCount) { initialSegs[it].start }
        val segEnds = LongArray(segCount) { initialSegs[it].end }
        val segDownloaded = AtomicLongArray(segCount)
        var initialTotal = 0L
        for (i in 0 until segCount) {
            segDownloaded.set(i, initialSegs[i].downloaded)
            initialTotal += initialSegs[i].downloaded
        }

        val activeConcurrency = maxConcurrentParts.coerceIn(1, segCount)
        val perPartLimit = if (speedLimitKBps > 0) maxOf(8, speedLimitKBps / activeConcurrency) else 0
        val ifRange = selectIfRangeValidator(etag, lastModified)
        val semaphore = Semaphore(activeConcurrency)
        val currentEtagRef = AtomicReference(etag)
        val currentModRef = AtomicReference(lastModified)

        fun snapshotSegments(): List<DownloadSegment> = List(segCount) { i ->
            val len = segEnds[i] - segStarts[i] + 1L
            DownloadSegment(
                start = segStarts[i],
                downloaded = segDownloaded.get(i).coerceIn(0L, len),
                end = segEnds[i]
            )
        }

        fun snapshotFractionsAndTotal(): Pair<List<Float>, Long> {
            var totalRead = 0L
            val fractions = List(segCount) { i ->
                val len = (segEnds[i] - segStarts[i] + 1L).coerceAtLeast(1L)
                val dl = segDownloaded.get(i).coerceIn(0L, len)
                totalRead += dl
                (dl.toFloat() / len.toFloat()).coerceIn(0f, 1f)
            }
            return fractions to totalRead
        }

        val lastMetaWriteMs = AtomicLong(0L)
        fun persistAndEmit(speedBps: Long, state: ResumeSupportState = ResumeSupportState.SUPPORTED, forceMeta: Boolean = false, fsyncMeta: Boolean = false) {
            val (fractions, totalRead) = snapshotFractionsAndTotal()
            val now = System.currentTimeMillis()
            val prevMeta = lastMetaWriteMs.get()
            if (forceMeta || (now - prevMeta >= META_SAVE_INTERVAL_MS && lastMetaWriteMs.compareAndSet(prevMeta, now))) {
                if (forceMeta) lastMetaWriteMs.set(now)
                writeMetadata(
                    destFile,
                    PartialDownloadMetadata(
                        url = url,
                        destFileName = destFile.name,
                        totalBytes = totalBytes,
                        partsCount = segCount,
                        downloadedBytes = totalRead.coerceAtMost(totalBytes),
                        resumeState = state,
                        etag = currentEtagRef.get(),
                        lastModified = currentModRef.get(),
                        singleStreamTempName = dataFile.name,
                        segments = snapshotSegments()
                    ),
                    fsync = fsyncMeta
                )
            }
            onProgress(
                DownloadProgressUpdate(
                    downloadedBytes = totalRead.coerceAtMost(totalBytes),
                    totalBytes = totalBytes,
                    speedBytesPerSec = speedBps,
                    partsProgress = fractions,
                    resumable = state == ResumeSupportState.SUPPORTED,
                    resumeState = state,
                    activeParts = activeConcurrency,
                    etag = currentEtagRef.get(),
                    lastModified = currentModRef.get(),
                    filePath = destFile.absolutePath,
                    tempFilePath = dataFile.absolutePath
                )
            )
        }

        val lastEmitMs = AtomicLong(System.currentTimeMillis())
        val lastSampleBytes = AtomicLong(initialTotal)
        val smoothedSpeed = AtomicLong(0L)
        val rangeRejected = AtomicBoolean(false)
        val rangeRejectReason = AtomicReference("")
        val rangeRejectState = AtomicReference(ResumeSupportState.UNSUPPORTED)

        // Seed immediate restored progress.
        persistAndEmit(speedBps = 0L, forceMeta = true)

        RandomAccessFile(dataFile, "rw").use { raf ->
            // Pre-allocate full file length when possible so parallel pwrite offsets never race on file growth.
            if (raf.length() < totalBytes) {
                runCatching { raf.setLength(totalBytes) }
            }
            val channel = raf.channel
            try {
                val jobs = (0 until segCount).map { idx ->
                    async(Dispatchers.IO) {
                        val segStart = segStarts[idx]
                        val segEnd = segEnds[idx]
                        val segLen = segEnd - segStart + 1L
                        if (segDownloaded.get(idx) >= segLen) return@async

                        semaphore.withPermit {
                            var segRetries = 0
                            while (segDownloaded.get(idx) < segLen) {
                                currentCoroutineContext().ensureActive()
                                if (rangeRejected.get()) return@withPermit
                                val already = segDownloaded.get(idx).coerceIn(0L, segLen)
                                val reqStart = segStart + already
                                if (reqStart > segEnd) break

                                var opened: OpenConnectionResult? = null
                                var bytesThisResponse = 0L
                                try {
                                    opened = openWithRedirects(
                                        initialUrl = url,
                                        method = "GET",
                                        userAgent = userAgent,
                                        referer = referer,
                                        cookies = cookies,
                                        authorization = authorization,
                                        rangeHeader = "bytes=$reqStart-$segEnd",
                                        ifRangeHeader = ifRange,
                                        timeoutMs = READ_TIMEOUT_MS,
                                        profile = headerProfile,
                                        profileId = profileId,
                                        isIncognito = isIncognito
                                    )
                                    val code = opened.responseCode
                                    val ctype = opened.connection.contentType.orEmpty().substringBefore(';').trim()
                                    val rEtag = opened.connection.getHeaderField("ETag").orEmpty().trim()
                                    val rMod = opened.connection.getHeaderField("Last-Modified").orEmpty().trim()

                                    if (expectsBinaryFile(expectedFileName, opened.finalUrl) && isHtmlResponse(ctype)) {
                                        throw IllegalStateException("Server returned a webpage instead of $expectedFileName")
                                    }
                                    if (code == HttpURLConnection.HTTP_OK) {
                                        rangeRejected.set(true)
                                        rangeRejectReason.set("HTTP 200 on range bytes=$reqStart-$segEnd")
                                        rangeRejectState.set(ResumeSupportState.UNSUPPORTED)
                                        if (already > 0L || initialTotal > 0L) {
                                            throw ResumeRejectedException(
                                                "Server returned HTTP 200 instead of 206 while resuming segment ${idx + 1}/$segCount. Partial data preserved.",
                                                ResumeSupportState.UNSUPPORTED
                                            )
                                        }
                                        throw RangeNotSupportedException("HTTP 200 on parallel range", ResumeSupportState.UNSUPPORTED)
                                    }
                                    if (code == 403 || code == 416 || code == 429 || code == 503) {
                                        if ((code == 429 || code == 503) && segRetries < SEGMENT_MAX_RETRIES) {
                                            segRetries++
                                            delay(350L * segRetries)
                                            continue
                                        }
                                        rangeRejected.set(true)
                                        rangeRejectReason.set("HTTP $code on parallel range")
                                        rangeRejectState.set(if (code == 416) ResumeSupportState.UNKNOWN else ResumeSupportState.SUPPORTED)
                                        throw RangeNotSupportedException("HTTP $code on parallel range", rangeRejectState.get())
                                    }
                                    if (code != HttpURLConnection.HTTP_PARTIAL) {
                                        throw HttpStatusException(code, formatHttpError(code, expectedFileName))
                                    }
                                    if (isResourceModified(currentEtagRef.get(), currentModRef.get(), rEtag, rMod)) {
                                        throw ResumeRejectedException(
                                            "Remote resource changed during segment ${idx + 1}/$segCount resume (ETag/Last-Modified mismatch). Partial data preserved.",
                                            ResumeSupportState.SUPPORTED
                                        )
                                    }
                                    if (rEtag.isNotBlank() && currentEtagRef.get().isBlank()) currentEtagRef.set(rEtag)
                                    if (rMod.isNotBlank() && currentModRef.get().isBlank()) currentModRef.set(rMod)

                                    val contentRange = opened.connection.getHeaderField("Content-Range")
                                    if (!isValidPartialRange(contentRange, expectedStart = reqStart, expectedTotal = totalBytes)) {
                                        rangeRejected.set(true)
                                        rangeRejectReason.set("Invalid Content-Range: $contentRange")
                                        rangeRejectState.set(ResumeSupportState.UNKNOWN)
                                        throw ResumeRejectedException(
                                            "Server returned invalid Content-Range '$contentRange' (expected start=$reqStart, total=$totalBytes). Partial data preserved.",
                                            ResumeSupportState.UNKNOWN
                                        )
                                    }

                                    val remainingForSeg = segEnd - reqStart + 1L
                                    val buf = ByteArray(IO_BUFFER_BYTES)
                                    val windowStart = System.nanoTime()
                                    var bytesInWindow = 0L
                                    var writePos = reqStart

                                    opened.connection.inputStream.use { input ->
                                        while (bytesThisResponse < remainingForSeg) {
                                            currentCoroutineContext().ensureActive()
                                            if (rangeRejected.get()) break
                                            val toRead = (remainingForSeg - bytesThisResponse).coerceAtMost(buf.size.toLong()).toInt()
                                            val r = input.read(buf, 0, toRead)
                                            if (r <= 0) break
                                            // Write exact bytes to positional offset BEFORE incrementing segDownloaded!
                                            writeBufferFullyAt(channel, buf, r, writePos)
                                            writePos += r
                                            bytesThisResponse += r
                                            bytesInWindow += r
                                            segDownloaded.addAndGet(idx, r.toLong())

                                            val now = System.currentTimeMillis()
                                            val prevEmit = lastEmitMs.get()
                                            if (now - prevEmit >= PROGRESS_EMIT_INTERVAL_MS && lastEmitMs.compareAndSet(prevEmit, now)) {
                                                val (_, totalRead) = snapshotFractionsAndTotal()
                                                val deltaBytes = (totalRead - lastSampleBytes.getAndSet(totalRead)).coerceAtLeast(0L)
                                                val deltaSec = ((now - prevEmit) / 1000.0).coerceAtLeast(0.1)
                                                val instantBps = (deltaBytes / deltaSec).toLong()
                                                val prevSpeed = smoothedSpeed.get()
                                                val liveSpeed = if (prevSpeed <= 0L) instantBps else ((prevSpeed * 0.45) + (instantBps * 0.55)).toLong()
                                                smoothedSpeed.set(liveSpeed)
                                                persistAndEmit(speedBps = liveSpeed)
                                            }
                                            if (perPartLimit > 0) {
                                                val targetNanos = (bytesInWindow / (perPartLimit * 1024.0)) * 1_000_000_000.0
                                                val elapsedNanos = (System.nanoTime() - windowStart).toDouble()
                                                val sleepMs = ((targetNanos - elapsedNanos) / 1_000_000.0).toLong()
                                                if (sleepMs in 1..1500) {
                                                    delay(sleepMs)
                                                }
                                            }
                                        }
                                    }

                                    // Reset retry counter whenever progress was made (handles CDN-capped 206 responses cleanly).
                                    if (bytesThisResponse > 0L) {
                                        segRetries = 0
                                    } else {
                                        segRetries++
                                        if (segRetries > SEGMENT_MAX_RETRIES) {
                                            throw IOException("Segment ${idx + 1}/$segCount stalled with 0 bytes")
                                        }
                                        delay(300L * segRetries)
                                    }
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (e: ResumeRejectedException) {
                                    throw e
                                } catch (e: RangeNotSupportedException) {
                                    throw e
                                } catch (e: HttpStatusException) {
                                    throw e
                                } catch (ioe: IOException) {
                                    if (rangeRejected.get()) return@withPermit
                                    segRetries++
                                    if (segRetries > SEGMENT_MAX_RETRIES) throw ioe
                                    delay(350L * segRetries)
                                } finally {
                                    opened?.connection?.disconnect()
                                }
                            }
                        }
                    }
                }

                jobs.awaitAll()
                if (rangeRejected.get()) {
                    throw RangeNotSupportedException(rangeRejectReason.get(), rangeRejectState.get())
                }
            } finally {
                // Force-flush all written pages & persist exact segment offsets on pause, cancel, error, or finish.
                runCatching { channel.force(true) }
                persistAndEmit(speedBps = 0L, forceMeta = true, fsyncMeta = true)
            }
        }

        currentCoroutineContext().ensureActive()

        val finalSegs = snapshotSegments()
        if (!validateSegmentsIntegrity(finalSegs, totalBytes) || !finalSegs.all { it.isComplete }) {
            val doneBytes = finalSegs.sumOf { it.downloaded }
            throw IllegalStateException("Incomplete segmented download ($doneBytes/$totalBytes bytes) — partial data preserved")
        }
        val actualFileLen = dataFile.length()
        if (actualFileLen != totalBytes) {
            throw IOException("File integrity check failed ($actualFileLen != $totalBytes bytes) — partial data preserved")
        }

        // Instant O(1) atomic rename from .part to final destination (zero extra disk space, zero merge copy!).
        finalizeSingleTempFile(dataFile, destFile)
        val finalLen = destFile.length()
        onProgress(
            DownloadProgressUpdate(
                downloadedBytes = finalLen,
                totalBytes = maxOf(totalBytes, finalLen),
                speedBytesPerSec = 0L,
                partsProgress = List(segCount) { 1f },
                resumable = true,
                resumeState = ResumeSupportState.SUPPORTED,
                activeParts = activeConcurrency,
                etag = currentEtagRef.get(),
                lastModified = currentModRef.get(),
                filePath = destFile.absolutePath,
                tempFilePath = ""
            )
        )
    }

    private suspend fun runMultiPart(
        url: String,
        expectedFileName: String,
        totalBytes: Long,
        parts: Int,
        maxConcurrentParts: Int,
        speedLimitKBps: Int,
        destFile: File,
        userAgent: String?,
        referer: String?,
        cookies: String?,
        authorization: String?,
        etag: String,
        lastModified: String,
        headerProfile: HeaderProfile,
        profileId: String = "personal",
        isIncognito: Boolean = false,
        onProgress: (DownloadProgressUpdate) -> Unit
    ) = coroutineScope {
        val partFiles = Array(parts) { idx -> File(destFile.parentFile, "${destFile.name}.part$idx") }
        val partBytes = AtomicLongArray(parts)
        val segmentSize = totalBytes / parts
        val perPartLimit = if (speedLimitKBps > 0) maxOf(8, speedLimitKBps / maxConcurrentParts.coerceAtLeast(1)) else 0
        val ifRange = selectIfRangeValidator(etag, lastModified)
        val semaphore = Semaphore(maxConcurrentParts.coerceIn(1, parts))

        var initialTotal = 0L
        for (idx in 0 until parts) {
            val expected = if (idx == parts - 1) totalBytes - idx * segmentSize else segmentSize
            val f = partFiles[idx]
            if (f.exists()) {
                val len = f.length()
                if (len > expected) {
                    // Corrupted oversized segment — trim safely to expected length instead of keeping garbage.
                    f.delete()
                } else {
                    partBytes.set(idx, len)
                    initialTotal += len
                }
            }
        }

        val currentEtagRef = java.util.concurrent.atomic.AtomicReference(etag)
        val currentModRef = java.util.concurrent.atomic.AtomicReference(lastModified)

        fun snapshotFractionsAndTotal(): Pair<List<Float>, Long> {
            var totalRead = 0L
            val fractions = List(parts) { p ->
                val pb = partBytes.get(p)
                totalRead += pb
                val pExp = if (p == parts - 1) totalBytes - p * segmentSize else segmentSize
                (pb.toFloat() / pExp.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            }
            return fractions to totalRead
        }

        val lastMetaWriteMs = AtomicLong(0L)
        fun persistSidecarAndEmit(
            speedBps: Long,
            state: ResumeSupportState = ResumeSupportState.SUPPORTED,
            forceMeta: Boolean = false,
            fsyncMeta: Boolean = false
        ) {
            val (fractions, totalRead) = snapshotFractionsAndTotal()
            val now = System.currentTimeMillis()
            val prevMeta = lastMetaWriteMs.get()
            if (forceMeta || (now - prevMeta >= META_SAVE_INTERVAL_MS && lastMetaWriteMs.compareAndSet(prevMeta, now))) {
                if (forceMeta) lastMetaWriteMs.set(now)
                writeMetadata(
                    destFile,
                    PartialDownloadMetadata(
                        url = url,
                        destFileName = destFile.name,
                        totalBytes = totalBytes,
                        partsCount = parts,
                        downloadedBytes = totalRead.coerceAtMost(totalBytes),
                        resumeState = state,
                        etag = currentEtagRef.get(),
                        lastModified = currentModRef.get()
                    ),
                    fsync = fsyncMeta
                )
            }
            onProgress(
                DownloadProgressUpdate(
                    downloadedBytes = totalRead.coerceAtMost(totalBytes),
                    totalBytes = totalBytes,
                    speedBytesPerSec = speedBps,
                    partsProgress = fractions,
                    resumable = state == ResumeSupportState.SUPPORTED,
                    resumeState = state,
                    activeParts = parts,
                    etag = currentEtagRef.get(),
                    lastModified = currentModRef.get(),
                    filePath = destFile.absolutePath
                )
            )
        }

        // Seed immediate restored progress before issuing network calls.
        persistSidecarAndEmit(speedBps = 0L)

        val lastEmitMs = AtomicLong(System.currentTimeMillis())
        val lastSampleBytes = AtomicLong(initialTotal)
        val smoothedSpeed = AtomicLong(0L)
        val rangeRejected = AtomicBoolean(false)
        val rangeRejectReason = java.util.concurrent.atomic.AtomicReference("")
        val rangeRejectState = java.util.concurrent.atomic.AtomicReference(ResumeSupportState.UNSUPPORTED)
        val completedCount = AtomicInteger(0)

        try {
            val jobs = (0 until parts).map { idx ->
                val segStart = idx * segmentSize
                val segEnd = if (idx == parts - 1) totalBytes - 1 else (segStart + segmentSize - 1)
                val segExpected = (segEnd - segStart + 1).coerceAtLeast(1L)
                val already = partBytes.get(idx).coerceIn(0L, segExpected)

                async(Dispatchers.IO) {
                    if (already >= segExpected) {
                        completedCount.incrementAndGet()
                        return@async
                    }
                    semaphore.withPermit {
                        if (rangeRejected.get() || !isActive) return@withPermit
                        val reqStart = segStart + partBytes.get(idx).coerceIn(0L, segExpected)
                        if (reqStart > segEnd) {
                            completedCount.incrementAndGet()
                            return@withPermit
                        }
                        var opened: OpenConnectionResult? = null
                        try {
                            opened = openWithRedirects(
                                initialUrl = url,
                                method = "GET",
                                userAgent = userAgent,
                                referer = referer,
                                cookies = cookies,
                                authorization = authorization,
                                rangeHeader = "bytes=$reqStart-$segEnd",
                                ifRangeHeader = ifRange,
                                timeoutMs = READ_TIMEOUT_MS,
                                profile = headerProfile,
                                profileId = profileId,
                                isIncognito = isIncognito
                            )
                            val code = opened.responseCode
                            val ctype = opened.connection.contentType.orEmpty().substringBefore(';').trim()
                            val rEtag = opened.connection.getHeaderField("ETag").orEmpty().trim()
                            val rMod = opened.connection.getHeaderField("Last-Modified").orEmpty().trim()

                            if (expectsBinaryFile(expectedFileName, opened.finalUrl) && isHtmlResponse(ctype)) {
                                throw IllegalStateException("Server returned a webpage instead of $expectedFileName")
                            }
                            if (code == HttpURLConnection.HTTP_OK) {
                                rangeRejected.set(true)
                                rangeRejectReason.set("HTTP 200 on range bytes=$reqStart-$segEnd")
                                rangeRejectState.set(ResumeSupportState.UNSUPPORTED)
                                if (already > 0L) {
                                    throw ResumeRejectedException(
                                        "Server returned HTTP 200 instead of 206 while resuming segment ${idx + 1}/$parts. Partial data preserved.",
                                        ResumeSupportState.UNSUPPORTED
                                    )
                                }
                                throw RangeNotSupportedException("HTTP 200 on parallel range", ResumeSupportState.UNSUPPORTED)
                            }
                            if (code == 403 || code == 416 || code == 429 || code == 503) {
                                rangeRejected.set(true)
                                rangeRejectReason.set("HTTP $code on parallel range")
                                rangeRejectState.set(if (code == 416) ResumeSupportState.UNKNOWN else ResumeSupportState.SUPPORTED)
                                throw RangeNotSupportedException("HTTP $code on parallel range", rangeRejectState.get())
                            }
                            if (code != HttpURLConnection.HTTP_PARTIAL) {
                                throw HttpStatusException(code, formatHttpError(code, expectedFileName))
                            }

                            if (isResourceModified(currentEtagRef.get(), currentModRef.get(), rEtag, rMod)) {
                                throw ResumeRejectedException(
                                    "Remote resource changed during segment ${idx + 1}/$parts resume (ETag/Last-Modified mismatch). Partial data preserved.",
                                    ResumeSupportState.SUPPORTED
                                )
                            }
                            if (rEtag.isNotBlank() && currentEtagRef.get().isBlank()) currentEtagRef.set(rEtag)
                            if (rMod.isNotBlank() && currentModRef.get().isBlank()) currentModRef.set(rMod)

                            val contentRange = opened.connection.getHeaderField("Content-Range")
                            if (!isValidPartialRange(contentRange, expectedStart = reqStart, expectedTotal = totalBytes)) {
                                rangeRejected.set(true)
                                rangeRejectReason.set("Invalid Content-Range: $contentRange")
                                rangeRejectState.set(ResumeSupportState.UNKNOWN)
                                throw ResumeRejectedException(
                                    "Server returned invalid Content-Range '$contentRange' (expected start=$reqStart, total=$totalBytes). Partial data preserved.",
                                    ResumeSupportState.UNKNOWN
                                )
                            }

                            val append = (reqStart > segStart)
                            val remainingForSeg = segEnd - reqStart + 1
                            var segWrittenThisCall = 0L
                            opened.connection.inputStream.use { input ->
                                FileOutputStream(partFiles[idx], append).use { output ->
                                    copyWithThrottle(input, output, perPartLimit, maxBytesToWrite = remainingForSeg) { added ->
                                        if (!isActive) throw CancellationException("Download paused")
                                        if (rangeRejected.get()) return@copyWithThrottle false
                                        segWrittenThisCall += added
                                        partBytes.addAndGet(idx, added)
                                        val now = System.currentTimeMillis()
                                        val prevEmit = lastEmitMs.get()
                                        if (now - prevEmit >= PROGRESS_EMIT_INTERVAL_MS && lastEmitMs.compareAndSet(prevEmit, now)) {
                                            val (_, totalRead) = snapshotFractionsAndTotal()
                                            val deltaBytes = (totalRead - lastSampleBytes.getAndSet(totalRead)).coerceAtLeast(0L)
                                            val deltaSec = ((now - prevEmit) / 1000.0).coerceAtLeast(0.1)
                                            val instantBps = (deltaBytes / deltaSec).toLong()
                                            val prevSpeed = smoothedSpeed.get()
                                            val liveSpeed = if (prevSpeed <= 0L) instantBps else ((prevSpeed * 0.45) + (instantBps * 0.55)).toLong()
                                            smoothedSpeed.set(liveSpeed)
                                            persistSidecarAndEmit(speedBps = liveSpeed)
                                        }
                                        true
                                    }
                                    output.flush()
                                }
                            }
                            if (partBytes.get(idx) >= segExpected) {
                                completedCount.incrementAndGet()
                            }
                        } finally {
                            opened?.connection?.disconnect()
                        }
                    }
                }
            }

            jobs.awaitAll()
            if (rangeRejected.get()) {
                throw RangeNotSupportedException(rangeRejectReason.get(), rangeRejectState.get())
            }
        } finally {
            // Always persist exact flushed byte offsets on pause, cancellation, or error.
            persistSidecarAndEmit(speedBps = 0L, forceMeta = true, fsyncMeta = true)
        }

        // Verify all parts arrived intact before merging into destination file
        var mergedBytes = 0L
        for (idx in 0 until parts) {
            val expected = if (idx == parts - 1) totalBytes - idx * segmentSize else segmentSize
            val f = partFiles[idx]
            if (!f.exists() || f.length() < expected) {
                throw IllegalStateException("Incomplete segment ${idx + 1}/$parts (${f.length()}/$expected bytes)")
            }
            mergedBytes += f.length()
        }

        // Merge atomically into a temp file then rename onto destFile so destFile is never half-written.
        val mergedTemp = File(destFile.parentFile, "${destFile.name}.merging")
        FileOutputStream(mergedTemp, false).use { out ->
            val buf = ByteArray(IO_BUFFER_BYTES)
            partFiles.forEach { part ->
                part.inputStream().use { input ->
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                    }
                }
            }
            out.flush()
            runCatching { out.fd.sync() }
        }
        if (destFile.exists()) destFile.delete()
        if (!mergedTemp.renameTo(destFile)) {
            mergedTemp.copyTo(destFile, overwrite = true)
            mergedTemp.delete()
        }
        partFiles.forEach { runCatching { it.delete() } }

        onProgress(
            DownloadProgressUpdate(
                downloadedBytes = destFile.length().coerceAtLeast(mergedBytes),
                totalBytes = maxOf(totalBytes, destFile.length()),
                speedBytesPerSec = 0L,
                partsProgress = List(parts) { 1f },
                resumable = true,
                resumeState = ResumeSupportState.SUPPORTED,
                activeParts = parts,
                etag = currentEtagRef.get(),
                lastModified = currentModRef.get(),
                filePath = destFile.absolutePath
            )
        )
    }

    private suspend fun runSingleStreamWithFallbacks(
        url: String,
        expectedFileName: String,
        totalBytes: Long,
        speedLimitKBps: Int,
        destFile: File,
        partialFile: File,
        userAgent: String?,
        referer: String?,
        cookies: String?,
        authorization: String?,
        etag: String,
        lastModified: String,
        preferredProfile: HeaderProfile,
        resumeState: ResumeSupportState,
        profileId: String = "personal",
        isIncognito: Boolean = false,
        onProgress: (DownloadProgressUpdate) -> Unit
    ) {
        val ordered = buildList {
            add(preferredProfile)
            buildHeaderProfiles(referer).forEach { if (it !in this) add(it) }
        }
        var lastError: Exception? = null
        val hasPartialBytes = partialFile.isFile && partialFile.length() > 0L
        for (profile in ordered) {
            try {
                runSingleStream(
                    url = url,
                    expectedFileName = expectedFileName,
                    totalBytes = totalBytes,
                    speedLimitKBps = speedLimitKBps,
                    destFile = destFile,
                    partialFile = partialFile,
                    userAgent = userAgent,
                    referer = referer,
                    cookies = cookies,
                    authorization = authorization,
                    etag = etag,
                    lastModified = lastModified,
                    headerProfile = profile,
                    resumeState = resumeState,
                    attemptResume = hasPartialBytes,
                    profileId = profileId,
                    isIncognito = isIncognito,
                    onProgress = onProgress
                )
                return
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: ResumeRejectedException) {
                throw e
            } catch (e: HttpStatusException) {
                lastError = e
                // Only cycle header profiles on header-sensitive rejections (403/406/400) — never silently drop partial bytes!
                if (e.code !in setOf(403, 406, 400)) throw e
            }
        }
        throw lastError ?: IllegalStateException("Download failed")
    }

    private suspend fun runSingleStream(
        url: String,
        expectedFileName: String,
        totalBytes: Long,
        speedLimitKBps: Int,
        destFile: File,
        partialFile: File,
        userAgent: String?,
        referer: String?,
        cookies: String?,
        authorization: String?,
        etag: String,
        lastModified: String,
        headerProfile: HeaderProfile,
        resumeState: ResumeSupportState,
        attemptResume: Boolean,
        profileId: String = "personal",
        isIncognito: Boolean = false,
        onProgress: (DownloadProgressUpdate) -> Unit
    ) = withContext(Dispatchers.IO) {
        val existingBytes = if (attemptResume && partialFile.isFile) partialFile.length() else 0L
        val ifRange = if (existingBytes > 0L) selectIfRangeValidator(etag, lastModified) else null
        var activeResumeState = resumeState
        var activeEtag = etag
        var activeLastMod = lastModified
        var effectiveTotal = totalBytes
        var readSoFar = existingBytes

        var lastMetaWriteMs = 0L
        fun persistAndEmit(speedBps: Long, done: Boolean = false, forceMeta: Boolean = false, fsyncMeta: Boolean = false) {
            val frac = when {
                done -> 1f
                effectiveTotal > 0L -> (readSoFar.toFloat() / effectiveTotal.toFloat()).coerceIn(0f, 1f)
                else -> 0f
            }
            if (!done) {
                val now = System.currentTimeMillis()
                if (forceMeta || now - lastMetaWriteMs >= META_SAVE_INTERVAL_MS) {
                    lastMetaWriteMs = now
                    writeMetadata(
                        destFile,
                        PartialDownloadMetadata(
                            url = url,
                            destFileName = destFile.name,
                            totalBytes = effectiveTotal,
                            partsCount = 1,
                            downloadedBytes = readSoFar,
                            resumeState = activeResumeState,
                            etag = activeEtag,
                            lastModified = activeLastMod,
                            singleStreamTempName = partialFile.name
                        ),
                        fsync = fsyncMeta
                    )
                }
            }
            onProgress(
                DownloadProgressUpdate(
                    downloadedBytes = readSoFar,
                    totalBytes = if (done && effectiveTotal <= 0L) readSoFar else effectiveTotal,
                    speedBytesPerSec = speedBps,
                    partsProgress = listOf(frac),
                    resumable = activeResumeState == ResumeSupportState.SUPPORTED,
                    resumeState = activeResumeState,
                    activeParts = 1,
                    etag = activeEtag,
                    lastModified = activeLastMod,
                    filePath = if (done) destFile.absolutePath else destFile.absolutePath,
                    tempFilePath = if (done) "" else partialFile.absolutePath
                )
            )
        }

        var opened: OpenConnectionResult? = null
        try {
            opened = openWithRedirects(
                initialUrl = url,
                method = "GET",
                userAgent = userAgent,
                referer = referer,
                cookies = cookies,
                authorization = authorization,
                rangeHeader = if (existingBytes > 0L) "bytes=$existingBytes-" else null,
                ifRangeHeader = ifRange,
                timeoutMs = READ_TIMEOUT_MS,
                profile = headerProfile,
                profileId = profileId,
                isIncognito = isIncognito
            )
            val code = opened.responseCode
            val contentRange = opened.connection.getHeaderField("Content-Range")
            val rEtag = opened.connection.getHeaderField("ETag").orEmpty().trim()
            val rMod = opened.connection.getHeaderField("Last-Modified").orEmpty().trim()
            val acceptRanges = opened.connection.getHeaderField("Accept-Ranges").orEmpty().trim()

            // Handle HTTP 416 strictly: complete only when existingBytes == remote total; otherwise preserve partial file!
            if (code == 416 && existingBytes > 0L) {
                val remoteTotal = parseContentRangeTotal(contentRange)
                if (remoteTotal > 0L && existingBytes == remoteTotal) {
                    finalizeSingleTempFile(partialFile, destFile)
                    effectiveTotal = remoteTotal
                    readSoFar = destFile.length()
                    activeResumeState = ResumeSupportState.SUPPORTED
                    persistAndEmit(speedBps = 0L, done = true)
                    return@withContext
                }
                val detail = if (remoteTotal > 0L) {
                    "Server file size changed ($remoteTotal bytes vs $existingBytes downloaded). Existing partial file preserved — restart to re-download."
                } else {
                    "Server rejected Range request (HTTP 416). Existing partial file preserved."
                }
                CrashDiagnosticsLogger.logDownloadEvent("HTTP 416", "${destFile.name}: $detail", LogSeverity.WARN)
                throw ResumeRejectedException(detail, if (remoteTotal > 0L) activeResumeState else ResumeSupportState.UNSUPPORTED)
            }

            val ctype = opened.connection.contentType.orEmpty().substringBefore(';').trim()
            if (expectsBinaryFile(expectedFileName, opened.finalUrl) && isHtmlResponse(ctype)) {
                throw IllegalStateException("Server returned a webpage instead of $expectedFileName")
            }
            if (code !in 200..299) {
                throw HttpStatusException(code, formatHttpError(code, expectedFileName))
            }

            // NEVER append HTTP 200 onto an existing partial file, and NEVER silently truncate existing partial bytes!
            if (existingBytes > 0L && code == HttpURLConnection.HTTP_OK) {
                activeResumeState = if (acceptRanges.equals("bytes", ignoreCase = true)) {
                    ResumeSupportState.UNKNOWN
                } else {
                    ResumeSupportState.UNSUPPORTED
                }
                persistAndEmit(speedBps = 0L, done = false)
                throw ResumeRejectedException(
                    "Server returned HTTP 200 instead of 206 Partial Content on resume. Existing partial file (${existingBytes} bytes) was preserved — restart to download from 0%.",
                    activeResumeState
                )
            }

            if (existingBytes > 0L && code == HttpURLConnection.HTTP_PARTIAL) {
                if (isResourceModified(activeEtag, activeLastMod, rEtag, rMod)) {
                    throw ResumeRejectedException(
                        "Remote resource changed on server (ETag/Last-Modified mismatch). Existing partial file preserved — restart to re-download.",
                        ResumeSupportState.SUPPORTED
                    )
                }
                if (!isValidPartialRange(contentRange, expectedStart = existingBytes, expectedTotal = totalBytes)) {
                    throw ResumeRejectedException(
                        "Server returned mismatched Content-Range '$contentRange' for offset $existingBytes. Existing partial file preserved.",
                        ResumeSupportState.UNKNOWN
                    )
                }
                activeResumeState = ResumeSupportState.SUPPORTED
            } else if (existingBytes == 0L) {
                activeResumeState = when {
                    code == HttpURLConnection.HTTP_PARTIAL -> ResumeSupportState.SUPPORTED
                    acceptRanges.equals("bytes", ignoreCase = true) -> ResumeSupportState.SUPPORTED
                    acceptRanges.equals("none", ignoreCase = true) -> ResumeSupportState.UNSUPPORTED
                    else -> resumeState
                }
            }

            if (rEtag.isNotBlank()) activeEtag = rEtag
            if (rMod.isNotBlank()) activeLastMod = rMod

            val isResumed = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
            readSoFar = if (isResumed) existingBytes else 0L
            val contentLen = opened.connection.contentLengthLong
            val rangeTotal = parseContentRangeTotal(contentRange)
            effectiveTotal = when {
                rangeTotal > 0L -> rangeTotal
                isResumed && contentLen > 0L -> existingBytes + contentLen
                contentLen > 0L -> contentLen
                totalBytes > 0L -> totalBytes
                else -> 0L
            }

            CrashDiagnosticsLogger.logDownloadEvent(
                if (isResumed) "Resuming single-stream" else "Starting single-stream",
                "${destFile.name} code=$code start=$readSoFar total=$effectiveTotal state=$activeResumeState"
            )

            var lastEmitMs = System.currentTimeMillis()
            var lastSampleBytes = readSoFar
            var smoothedSpeed = 0L

            var completedNormally = false
            try {
                opened.connection.inputStream.use { input ->
                    FileOutputStream(partialFile, isResumed).use { output ->
                        copyWithThrottle(input, output, speedLimitKBps) { added ->
                            if (!isActive) throw CancellationException("Download paused")
                            readSoFar += added
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS) {
                                val deltaBytes = (readSoFar - lastSampleBytes).coerceAtLeast(0L)
                                val deltaSec = ((now - lastEmitMs) / 1000.0).coerceAtLeast(0.1)
                                val instantBps = (deltaBytes / deltaSec).toLong()
                                smoothedSpeed = if (smoothedSpeed <= 0L) instantBps else ((smoothedSpeed * 0.45) + (instantBps * 0.55)).toLong()
                                lastEmitMs = now
                                lastSampleBytes = readSoFar
                                persistAndEmit(speedBps = smoothedSpeed)
                            }
                            true
                        }
                        output.flush()
                        runCatching { output.fd.sync() }
                    }
                }
                completedNormally = true
            } finally {
                // Flush final exact byte count on pause, cancel, or network drop so metadata agrees with file size.
                if (partialFile.isFile && !completedNormally) {
                    readSoFar = partialFile.length()
                    persistAndEmit(speedBps = 0L, done = false, forceMeta = true, fsyncMeta = true)
                }
            }

            currentCoroutineContext().ensureActive()

            val downloadedLen = partialFile.length()
            if (expectsBinaryFile(expectedFileName, opened.finalUrl) && downloadedLen == 0L) {
                throw IllegalStateException("Downloaded file was empty")
            }
            // CRITICAL INTEGRITY CHECK: Never rename a truncated/incomplete .part file to its final extension (e.g. .mkv)!
            if (effectiveTotal > 0L && downloadedLen != effectiveTotal) {
                readSoFar = downloadedLen
                persistAndEmit(speedBps = 0L, done = false, forceMeta = true, fsyncMeta = true)
                throw IOException("Incomplete download ($downloadedLen / $effectiveTotal bytes) — partial data preserved")
            }

            finalizeSingleTempFile(partialFile, destFile)
            readSoFar = destFile.length()
            persistAndEmit(speedBps = 0L, done = true, forceMeta = true)
        } finally {
            opened?.connection?.disconnect()
        }
    }

    private fun finalizeSingleTempFile(partialFile: File, destFile: File) {
        if (partialFile.canonicalPath == destFile.canonicalPath) return
        if (destFile.exists()) destFile.delete()
        if (!partialFile.renameTo(destFile)) {
            partialFile.copyTo(destFile, overwrite = true)
            partialFile.delete()
        }
    }

    private fun copyWithThrottle(
        input: InputStream,
        output: FileOutputStream,
        limitKBps: Int,
        maxBytesToWrite: Long = Long.MAX_VALUE,
        onChunk: (Long) -> Boolean
    ) {
        val buf = ByteArray(IO_BUFFER_BYTES)
        val windowStart = System.nanoTime()
        var bytesInWindow = 0L
        var totalWritten = 0L
        while (totalWritten < maxBytesToWrite) {
            val remaining = (maxBytesToWrite - totalWritten).coerceAtMost(buf.size.toLong()).toInt()
            val read = input.read(buf, 0, remaining)
            if (read <= 0) break
            output.write(buf, 0, read)
            totalWritten += read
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

    fun sanitizeFileName(rawName: String): String {
        val cleaned = rawName
            .replace(Regex("""[\u0000-\u001F\u007F]"""), "")
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .replace(Regex("""\.{2,}"""), ".")
            .trim()
            .trim('.', ' ')
        return cleaned.ifBlank { "download" }
    }

    fun buildDiskFileName(baseName: String, fileExt: String): String {
        val cleanBase = sanitizeFileName(baseName)
        val cleanExt = fileExt.trim().removePrefix(".").lowercase(Locale.ROOT)
        return if (cleanExt.isNotBlank() && !cleanBase.lowercase(Locale.ROOT).endsWith(".$cleanExt")) {
            "$cleanBase.$cleanExt"
        } else {
            cleanBase
        }
    }

    fun suggestDuplicateBaseName(
        baseName: String,
        fileExt: String,
        existingDiskNames: Set<String>,
        existingRecordDiskNames: Set<String>
    ): String {
        val cleanBase = sanitizeFileName(baseName).let { base ->
            val cleanExt = fileExt.trim().removePrefix(".").lowercase(Locale.ROOT)
            if (cleanExt.isNotBlank() && base.lowercase(Locale.ROOT).endsWith(".$cleanExt")) {
                base.dropLast(cleanExt.length + 1).ifBlank { base }
            } else base
        }.replace(Regex("""\s*\(\d+\)$"""), "").ifBlank { "download" }

        val takenLower = (existingDiskNames + existingRecordDiskNames)
            .map { it.lowercase(Locale.ROOT) }
            .toSet()

        var index = 1
        while (index < 500) {
            val candidateBase = "$cleanBase ($index)"
            val candidateDisk = buildDiskFileName(candidateBase, fileExt).lowercase(Locale.ROOT)
            if (candidateDisk !in takenLower) {
                return candidateBase
            }
            index++
        }
        return "${cleanBase}_${System.currentTimeMillis()}"
    }

    private fun resolveOutputFile(dir: File, desiredName: String): File {
        val safeName = sanitizeFileName(desiredName)
        val rootPath = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        val rootPrefix = if (rootPath.endsWith(File.separator)) rootPath else rootPath + File.separator
        fun confinedFile(name: String): File {
            val candidate = File(dir, name)
            val canon = runCatching { candidate.canonicalPath }.getOrDefault(candidate.absolutePath)
            if (!canon.startsWith(rootPrefix)) {
                throw SecurityException("Output path escaped target directory")
            }
            return candidate
        }
        var f = confinedFile(safeName)
        if (!f.exists()) return f
        val base = safeName.substringBeforeLast('.', safeName)
        val ext = safeName.substringAfterLast('.', "")
        var i = 1
        while (f.exists() && i < 200) {
            f = confinedFile(if (ext.isNotEmpty()) "$base ($i).$ext" else "$base ($i)")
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

    internal fun parseContentDispositionFileName(contentDisposition: String?): String? {
        if (contentDisposition.isNullOrBlank()) return null
        // RFC 5987: filename*=charset'lang'percent-encoded-value
        val extMatch = Regex("""filename\*\s*=\s*([^;'\s]*)'([^';]*)'([^;\r\n]+)""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)
        if (extMatch != null) {
            val charset = extMatch.groupValues[1].ifBlank { "UTF-8" }
            val rawVal = extMatch.groupValues[3].trim().trim('"', '\'')
            if (rawVal.isNotBlank()) {
                val decoded = runCatching { URLDecoder.decode(rawVal, charset) }
                    .getOrElse { runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal) }
                    .substringAfterLast('/')
                    .substringAfterLast('\\')
                    .trim()
                if (decoded.isNotBlank()) return decoded
            }
        }
        val quotedMatch = Regex("""filename\s*=\s*"([^"\r\n]+)"""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)
            ?: Regex("""filename\s*=\s*'([^'\r\n]+)'""", RegexOption.IGNORE_CASE).find(contentDisposition)
            ?: Regex("""filename\s*=\s*([^;\r\n]+)""", RegexOption.IGNORE_CASE).find(contentDisposition)
        val raw = quotedMatch?.groupValues?.getOrNull(1)?.trim()?.trim('"', '\'')
        if (!raw.isNullOrBlank()) {
            val cleaned = runCatching {
                if (raw.contains('%')) URLDecoder.decode(raw, "UTF-8") else raw
            }.getOrDefault(raw)
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .trim()
            if (cleaned.isNotBlank()) return cleaned
        }
        return null
    }

    internal fun extractFileNameFromQuery(url: String): String? {
        val rawQuery = url.substringAfter('?', "").substringBefore('#')
        if (rawQuery.isBlank()) return null
        val params = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val key = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }
                .getOrDefault(pair.substring(0, eq))
                .lowercase(Locale.ROOT)
                .trim()
            val value = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }
                .getOrDefault(pair.substring(eq + 1))
                .trim()
            if (key.isNotEmpty() && value.isNotEmpty()) {
                params[key] = value
            }
        }
        // Check response-content-disposition (S3/R2/Gofile signed URLs) first
        params["response-content-disposition"]?.let { disp ->
            parseContentDispositionFileName(disp)?.let { return it }
        }
        val keys = listOf("filename", "file", "attname", "download", "name", "title")
        for (k in keys) {
            val v = params[k]?.substringAfterLast('/')?.substringAfterLast('\\')?.trim().orEmpty()
            if (v.length >= 2 && (extractExt(v).isNotBlank() || v.any { it.isLetterOrDigit() })) {
                return v
            }
        }
        return null
    }

    internal fun detectExtensionFromMagicBytes(bytes: ByteArray, length: Int = bytes.size): String {
        val len = minOf(length, bytes.size)
        if (len < 4) return ""
        fun b(i: Int) = bytes[i].toInt() and 0xFF
        // MP4 / MOV / M4V / M4A ISO Base Media File Format: [size(4)][ftyp(4)][brand(4)]
        if (len >= 12 && bytes[4] == 'f'.code.toByte() && bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() && bytes[7] == 'p'.code.toByte()
        ) {
            val brand = String(bytes, 8, 4, Charsets.US_ASCII)
            return when {
                brand.startsWith("qt") -> "mov"
                brand.startsWith("M4A") -> "m4a"
                else -> "mp4"
            }
        }
        // EBML (Matroska .mkv / WebM .webm)
        if (b(0) == 0x1A && b(1) == 0x45 && b(2) == 0xDF && b(3) == 0xA3) {
            val ascii = String(bytes, 0, len, Charsets.ISO_8859_1).lowercase(Locale.ROOT)
            return if (ascii.contains("webm")) "webm" else "mkv"
        }
        // RIFF container: AVI or WEBP or WAV
        if (len >= 12 && b(0) == 'R'.code && b(1) == 'I'.code && b(2) == 'F'.code && b(3) == 'F'.code) {
            val fourcc = String(bytes, 8, 4, Charsets.US_ASCII)
            when (fourcc) {
                "AVI " -> return "avi"
                "WEBP" -> return "webp"
                "WAVE" -> return "wav"
            }
        }
        // FLV
        if (b(0) == 'F'.code && b(1) == 'L'.code && b(2) == 'V'.code && b(3) == 0x01) return "flv"
        // M3U8 playlist
        if (len >= 7 && String(bytes, 0, 7, Charsets.US_ASCII) == "#EXTM3U") return "m3u8"
        // MPEG-TS (requires sync byte at 0 and 188)
        if (len >= 189 && b(0) == 0x47 && b(188) == 0x47) return "ts"
        // MP3 (ID3 or MPEG frame sync)
        if (b(0) == 'I'.code && b(1) == 'D'.code && b(2) == '3'.code) return "mp3"
        if (b(0) == 0xFF && (b(1) == 0xFB || b(1) == 0xF3 || b(1) == 0xF2)) return "mp3"
        // FLAC / OGG / PDF / PNG / JPG / GIF / ZIP / RAR / 7z / GZ
        if (b(0) == 'f'.code && b(1) == 'L'.code && b(2) == 'a'.code && b(3) == 'C'.code) return "flac"
        if (b(0) == 'O'.code && b(1) == 'g'.code && b(2) == 'g'.code && b(3) == 'S'.code) return "ogg"
        if (len >= 5 && b(0) == '%'.code && b(1) == 'P'.code && b(2) == 'D'.code && b(3) == 'F'.code && b(4) == '-'.code) return "pdf"
        if (b(0) == 0x89 && b(1) == 0x50 && b(2) == 0x4E && b(3) == 0x47) return "png"
        if (b(0) == 0xFF && b(1) == 0xD8 && b(2) == 0xFF) return "jpg"
        if (b(0) == 'G'.code && b(1) == 'I'.code && b(2) == 'F'.code && b(3) == '8'.code) return "gif"
        if (b(0) == 'P'.code && b(1) == 'K'.code && b(2) == 0x03 && b(3) == 0x04) return "zip"
        if (b(0) == 'R'.code && b(1) == 'a'.code && b(2) == 'r'.code && b(3) == '!'.code) return "rar"
        if (len >= 6 && b(0) == 0x37 && b(1) == 0x7A && b(2) == 0xBC && b(3) == 0xAF && b(4) == 0x27 && b(5) == 0x1C) return "7z"
        if (b(0) == 0x1F && b(1) == 0x8B) return "gz"
        return ""
    }

    fun guessFileName(url: String, contentDisposition: String?, mimeType: String): String {
        parseContentDispositionFileName(contentDisposition)?.let { return stripTransferSuffix(it) }
        extractFileNameFromQuery(url)?.let { qNameRaw ->
            val qName = stripTransferSuffix(qNameRaw)
            val qExt = extractExt(qName)
            val mExt = extFromMime(mimeType).ifBlank { extractFormatFromQuery(url) }
            return when {
                qExt.isNotBlank() && qExt !in AMBIGUOUS_EXTENSIONS -> qName
                mExt.isNotBlank() && mExt !in AMBIGUOUS_EXTENSIONS -> {
                    val base = if (qExt in AMBIGUOUS_EXTENSIONS) qName.substringBeforeLast('.', qName) else qName
                    "$base.$mExt"
                }
                else -> qName
            }
        }
        val clean = url.substringBefore('?').substringBefore('#')
        val rawLast = clean.substringAfterLast('/').substringBefore(';').trim()
        val decodedLast = stripTransferSuffix(
            runCatching { URLDecoder.decode(rawLast, "UTF-8") }.getOrDefault(rawLast).trim()
        )
        val pathExt = extractExt(decodedLast)
        val ext = extFromMime(mimeType).ifBlank { extractFormatFromQuery(url) }
        if (decodedLast.isNotBlank() && pathExt.isNotBlank() && pathExt !in AMBIGUOUS_EXTENSIONS) {
            return decodedLast
        }
        val genericSegments = setOf("download", "dl", "file", "get", "stream", "video", "media", "watch")
        if (ext.isNotBlank()) {
            val baseCandidate = if (pathExt in AMBIGUOUS_EXTENSIONS) {
                decodedLast.substringBeforeLast('.', decodedLast)
            } else {
                decodedLast
            }
            return if (baseCandidate.length in 2..80 &&
                baseCandidate.lowercase(Locale.ROOT) !in genericSegments &&
                !baseCandidate.matches(Regex("""^[0-9a-f-]{24,}$""", RegexOption.IGNORE_CASE))
            ) {
                "$baseCandidate.$ext"
            } else {
                "download.$ext"
            }
        }
        return decodedLast.ifBlank { "download" }
    }

    fun isLikelyFileExtension(ext: String): Boolean {
        val norm = ext.trim().removePrefix(".").lowercase(Locale.ROOT)
        if (norm.isEmpty() || norm.length > 6 || !norm.all { it.isLetterOrDigit() }) return false
        if (NON_EXT_TITLE_TOKEN_REGEX.matches(norm)) return false
        return true
    }

    fun isAmbiguousExtension(ext: String): Boolean {
        val norm = ext.trim().removePrefix(".").lowercase(Locale.ROOT)
        return norm.isBlank() || norm in AMBIGUOUS_EXTENSIONS
    }

    fun extractExt(nameOrUrl: String): String {
        val clean = nameOrUrl.substringBefore('?').substringBefore('#').trim()
        val decoded = stripTransferSuffix(
            runCatching { URLDecoder.decode(clean, "UTF-8") }.getOrDefault(clean)
        )
        val last = decoded.substringAfterLast('/').trim()
        val idx = last.lastIndexOf('.')
        if (idx <= 0 || idx == last.length - 1) return ""
        val candidate = last.substring(idx + 1).trim()
        if (!isLikelyFileExtension(candidate)) return ""
        return candidate.lowercase(Locale.ROOT)
    }

    /**
     * Splits a filename/URL into editable `(baseName, extensionWithoutDot)` pair.
     * Example: `"abc.mp3"` -> `("abc", "mp3")`, `"Movie.2026.1080p"` + `.mkv` URL -> `("Movie.2026.1080p", "mkv")`.
     */
    fun splitFileNameAndExt(
        rawName: String,
        url: String = "",
        mimeType: String = ""
    ): Pair<String, String> {
        val trimmedRaw = stripTransferSuffix(rawName.trim())
        val queryFileName = if (url.isNotBlank()) extractFileNameFromQuery(url)?.let(::stripTransferSuffix) else null
        val urlExplicitExt = sequenceOf(
            extractExt(url),
            queryFileName?.let(::extractExt).orEmpty(),
            extractFormatFromQuery(url)
        ).firstOrNull { it.isNotBlank() && it !in AMBIGUOUS_EXTENSIONS }
            .orEmpty()
            .ifBlank { extractExt(url) }
        val mimeLower = mimeType.lowercase(Locale.ROOT)
        val mimeExt = extFromMime(mimeLower).lowercase(Locale.ROOT)
        val isGenericBinPlaceholder = trimmedRaw.equals("downloadfile.bin", ignoreCase = true) ||
            (trimmedRaw.equals("download.bin", ignoreCase = true) && urlExplicitExt != "bin") ||
            trimmedRaw.equals("downloadfile", ignoreCase = true)
        val candidateName = if (trimmedRaw.isBlank() || (isGenericBinPlaceholder && (mimeLower.isBlank() || mimeLower.contains("octet-stream")))) {
            if (url.isNotBlank()) guessFileName(url, null, mimeType) else ""
        } else {
            trimmedRaw
        }
        val decoded = stripTransferSuffix(
            runCatching { URLDecoder.decode(candidateName, "UTF-8") }.getOrDefault(candidateName)
                .substringBefore('?').substringBefore('#').substringAfterLast('/').trim()
        )
        val dotIdx = decoded.lastIndexOf('.')
        val rawSuffix = if (dotIdx > 0 && dotIdx < decoded.length - 1) decoded.substring(dotIdx + 1).trim() else ""
        val nameHasExt = rawSuffix.isNotEmpty() && isLikelyFileExtension(rawSuffix)

        val extFromName = if (nameHasExt) rawSuffix.lowercase(Locale.ROOT) else ""
        val baseName = if (nameHasExt) decoded.substring(0, dotIdx).trim() else decoded
        val resolvedExt = sequenceOf(
            extFromName,
            urlExplicitExt,
            mimeExt
        ).firstOrNull { it.isNotBlank() && it !in AMBIGUOUS_EXTENSIONS }
            .orEmpty()
            .ifBlank { extFromName.ifBlank { urlExplicitExt }.ifBlank { mimeExt } }
        val resolvedBase = baseName.ifBlank {
            if (url.isNotBlank()) "download" else ""
        }
        return resolvedBase to resolvedExt
    }

    fun mimeTypeForExtension(ext: String): String {
        return when (ext.trim().removePrefix(".").lowercase(Locale.ROOT)) {
            "mkv" -> "video/x-matroska"
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "flv" -> "video/x-flv"
            "wmv" -> "video/x-ms-wmv"
            "ts" -> "video/mp2t"
            "3gp" -> "video/3gpp"
            "m3u8" -> "application/x-mpegURL"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "ogg", "opus" -> "audio/ogg"
            "aac" -> "audio/aac"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "avif" -> "image/avif"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "rar" -> "application/vnd.rar"
            "7z" -> "application/x-7z-compressed"
            "tar" -> "application/x-tar"
            "gz" -> "application/gzip"
            "apk" -> "application/vnd.android.package-archive"
            "txt" -> "text/plain"
            else -> "*/*"
        }
    }

    private fun extFromMime(mime: String): String {
        val m = mime.lowercase(Locale.ROOT)
        return when {
            m.contains("matroska") || m.contains("x-mkv") -> "mkv"
            m.contains("video/mp4") || (m.contains("mp4") && m.startsWith("video/")) -> "mp4"
            m.contains("audio/mp4") || m.contains("x-m4a") || m.contains("m4a") -> "m4a"
            m.contains("webm") -> "webm"
            m.contains("quicktime") -> "mov"
            m.contains("x-m4v") -> "m4v"
            m.contains("x-msvideo") || m.contains("avi") -> "avi"
            m.contains("x-ms-wmv") -> "wmv"
            m.contains("x-flv") -> "flv"
            m.contains("3gpp") -> "3gp"
            m.contains("mp2t") -> "ts"
            m.contains("mpegurl") || m.contains("x-mpegurl") -> "m3u8"
            m.contains("dash+xml") -> "mpd"
            m.contains("video/ogg") -> "ogv"
            m.contains("video/mpeg") -> "mpg"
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
            m.contains("image/heic") -> "heic"
            m.contains("image/heif") -> "heif"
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
