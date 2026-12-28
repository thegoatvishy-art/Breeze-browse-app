package app.breeze.browser.browser

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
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

data class PartialDownloadMetadata(
    val url: String,
    val destFileName: String,
    val totalBytes: Long,
    val partsCount: Int,
    val downloadedBytes: Long,
    val resumeState: ResumeSupportState,
    val etag: String = "",
    val lastModified: String = "",
    val singleStreamTempName: String = ""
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

    private fun safeGetCookie(url: String, extraCookies: String? = null, referer: String? = null): String? {
        val urlCookie = try {
            CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
        val refCookie = if (!referer.isNullOrBlank() && sameRegistrableHost(url, referer)) {
            try {
                CookieManager.getInstance().getCookie(referer)?.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }
        } else null
        // Never leak another domain's WebView cookies cross-origin; explicit caller cookies apply only on target.
        return mergeCookieStrings(urlCookie, extraCookies, refCookie)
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
        profile: HeaderProfile = if (!referer.isNullOrBlank()) HeaderProfile.BROWSER_WITH_REFERER else HeaderProfile.BROWSER_NO_REFERER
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

        // Scope redirect cookies per registrable domain so A -> B -> A never leaks domain B's cookies to A or vice versa.
        val cookiesByHost = LinkedHashMap<String, String>()
        if (!cookies.isNullOrBlank()) {
            val initDom = registrableDomain(hostOf(initialUrl))
            if (initDom.isNotEmpty()) cookiesByHost[initDom] = cookies
        }

        for (hop in 0..MAX_REDIRECTS) {
            val curDom = registrableDomain(hostOf(currentUrl))
            val isSameSiteAsInitial = hop == 0 || sameRegistrableHost(initialUrl, currentUrl)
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
                if (effectiveAuth != null && (hop == 0 || isSameOrigin(initialUrl, currentUrl))) {
                    setRequestProperty("Authorization", effectiveAuth)
                }
                val scopedCookies = cookiesByHost[curDom]
                val hopCookies = if (isSameSiteAsInitial) {
                    safeGetCookie(currentUrl, scopedCookies, if (includeReferer) effectiveReferer else null)
                } else {
                    safeGetCookie(currentUrl, scopedCookies, null)
                }
                hopCookies?.let { setRequestProperty("Cookie", it) }
                if (rangeHeader != null) {
                    setRequestProperty("Range", rangeHeader)
                }
                if (rangeHeader != null && !ifRangeHeader.isNullOrBlank()) {
                    setRequestProperty("If-Range", ifRangeHeader)
                }
            }
            val code = conn.responseCode
            safeSaveCookies(currentUrl, conn)
            val setCookies = conn.headerFields
                ?.filterKeys { it != null && it.equals("Set-Cookie", ignoreCase = true) }
                ?.values?.flatten()
                ?.mapNotNull { it.substringBefore(';').trim().takeIf { p -> p.contains('=') } }
                ?.joinToString("; ")
            if (!setCookies.isNullOrBlank() && curDom.isNotEmpty()) {
                cookiesByHost[curDom] = mergeCookieStrings(setCookies, cookiesByHost[curDom]).orEmpty()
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
            return OpenConnectionResult(conn, currentUrl, code, profile, cookiesByHost[curDom])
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
        authorization: String? = null
    ): LinkProbeResult = probeLinkInternal(rawUrl, userAgent, referer, cookies, authorization).publicResult

    private suspend fun probeLinkInternal(
        rawUrl: String,
        userAgent: String? = null,
        referer: String? = null,
        cookies: String? = null,
        authorization: String? = null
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
                            profile = profile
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
                    profile = winningProfile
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
        var resolvedExt = extractExt(rawGuessedName).ifBlank { extFromMime(contentType) }
        val hasExplicitBinInUrl = extractExt(finalUrl) == "bin" || extractExt(normalized) == "bin"
        val isAmbiguousExt = resolvedExt.isBlank() || (resolvedExt == "bin" && !hasExplicitBinInUrl)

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
                    profile = winningProfile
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
                    resolvedExt = extractExt(rawGuessedName).ifBlank { extFromMime(contentType) }

                    val stillAmbiguous = resolvedExt.isBlank() || (resolvedExt == "bin" && !hasExplicitBinInUrl)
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

        val name = if (resolvedExt.isNotBlank()) {
            val currentExt = extractExt(rawGuessedName)
            when {
                currentExt.isBlank() -> "$rawGuessedName.$resolvedExt"
                currentExt == "bin" && resolvedExt != "bin" -> "${rawGuessedName.substringBeforeLast('.')}.$resolvedExt"
                else -> rawGuessedName
            }
        } else {
            rawGuessedName
        }
        val ext = extractExt(name).ifBlank { resolvedExt }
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
     * Scans a pasted website URL for downloadable media links (video, audio, images, files, PDFs/docs).
     */
    suspend fun scanRemoteUrl(
        rawUrl: String,
        settings: DownloadSettingsState,
        userAgent: String? = null,
        referer: String? = null,
        cookies: String? = null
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
                timeoutMs = READ_TIMEOUT_MS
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

    private fun extractFormatFromQuery(url: String): String {
        val rawQuery = url.substringAfter('?', "").substringBefore('#')
        if (rawQuery.isBlank()) return ""
        val allowed = setOf("jpg", "jpeg", "png", "webp", "gif", "avif", "bmp", "svg", "mp4", "mkv", "webm", "mov", "m3u8", "mp3", "m4a")
        for (pair in rawQuery.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val k = pair.substring(0, eq).lowercase(Locale.ROOT)
            if (k != "format" && k != "fm" && k != "ext") continue
            val v = pair.substring(eq + 1).trim().removePrefix(".").lowercase(Locale.ROOT)
            if (v in allowed) return v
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
            PartialDownloadMetadata(
                url = map["url"].orEmpty(),
                destFileName = map["destFileName"]?.ifBlank { destFile.name } ?: destFile.name,
                totalBytes = map["totalBytes"]?.toLongOrNull() ?: 0L,
                partsCount = (map["partsCount"]?.toIntOrNull() ?: 1).coerceAtLeast(1),
                downloadedBytes = map["downloadedBytes"]?.toLongOrNull() ?: 0L,
                resumeState = state,
                etag = map["etag"].orEmpty(),
                lastModified = map["lastModified"].orEmpty(),
                singleStreamTempName = map["singleStreamTempName"].orEmpty()
            )
        }.getOrNull()
    }

    internal fun writeMetadata(destFile: File, meta: PartialDownloadMetadata) {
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
            }
            val tmp = File(metaFile.parentFile, "${metaFile.name}.tmp")
            FileOutputStream(tmp, false).use { fos ->
                fos.write(body.toByteArray(Charsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!tmp.renameTo(metaFile)) {
                metaFile.writeText(body, Charsets.UTF_8)
                tmp.delete()
            }
        }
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
        onProgress: (DownloadProgressUpdate) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!outputDir.exists()) outputDir.mkdirs()

        val destFile = resolveDestinationFile(outputDir, fileName, existingFilePath, overwriteExisting)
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
        val priorPartsHint = when {
            sidecar != null && sidecar.partsCount > 1 && existingMultiPartBytes(destFile, sidecar.partsCount) > 0L -> sidecar.partsCount
            savedPartsCount > 1 && existingMultiPartBytes(destFile, savedPartsCount) > 0L -> savedPartsCount
            else -> 0
        }
        val hasExistingSinglePartial = !overwriteExisting && (
            (tempSingleFile.isFile && tempSingleFile.length() > 0L) ||
                (!existingFilePath.isNullOrBlank() && destFile.isFile && destFile.length() > 0L)
            )
        val hasAnyPartial = priorPartsHint > 0 || hasExistingSinglePartial

        val probed = probeLinkInternal(
            rawUrl = url,
            userAgent = userAgent,
            referer = referer,
            cookies = cookies,
            authorization = authorization
        )
        val probe = probed.publicResult
        val winningProfile = probed.headerProfile
        val targetUrl = if (probe.ok && probe.url.isNotBlank()) probe.url else url
        val effectiveCookies = if (sameRegistrableHost(url, targetUrl)) {
            mergeCookieStrings(probed.cookies, cookies)
        } else {
            cookies
        }

        if (expectsBinaryFile(destFile.name, targetUrl) && probe.ok && isHtmlResponse(probe.mimeType)) {
            val msg = "Server returned a webpage instead of ${destFile.name}. Open the link in browser and trigger download again."
            CrashDiagnosticsLogger.logDownloadEvent("Rejected HTML", msg, LogSeverity.WARN)
            return@withContext Result.failure(IllegalStateException(msg))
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
            return@withContext Result.failure(ResumeRejectedException(msg, probe.resumeState))
        }

        val activeEtag = probe.etag.ifBlank { effectiveSavedEtag }
        val activeLastMod = probe.lastModified.ifBlank { effectiveSavedLastMod }
        val total = when {
            probe.contentLength > 0L -> probe.contentLength
            sidecar != null && sidecar.totalBytes > 0L -> sidecar.totalBytes
            savedTotalBytes > 0L -> savedTotalBytes
            else -> 0L
        }

        val activeResumeState = when {
            probe.resumeState == ResumeSupportState.SUPPORTED -> ResumeSupportState.SUPPORTED
            hasAnyPartial && probe.resumeState == ResumeSupportState.UNKNOWN -> sidecar?.resumeState ?: ResumeSupportState.UNKNOWN
            else -> probe.resumeState
        }

        // Keep original segment count if partial segment files already exist on disk!
        var effectiveParts = when {
            priorPartsHint > 1 -> priorPartsHint
            hasExistingSinglePartial -> 1
            activeResumeState == ResumeSupportState.SUPPORTED && total > 64 * 1024L ->
                partsRequested.coerceIn(1, 32)
            else -> 1
        }
        val maxAttempts = if (retryLimit == 0) Int.MAX_VALUE else retryLimit.coerceIn(1, 20)

        val singleResumeTarget = when {
            tempSingleFile.isFile && tempSingleFile.length() > 0L -> tempSingleFile
            !existingFilePath.isNullOrBlank() && destFile.isFile && destFile.length() > 0L && !overwriteExisting -> destFile
            else -> tempSingleFile
        }

        var attempt = 0
        var lastError: Exception? = null
        while (attempt < maxAttempts && coroutineContext.isActive) {
            attempt++
            try {
                if (effectiveParts > 1 && total > 0L) {
                    val existingSegBytes = existingMultiPartBytes(destFile, effectiveParts)
                    try {
                        runMultiPart(
                            url = targetUrl,
                            expectedFileName = destFile.name,
                            totalBytes = total,
                            parts = effectiveParts,
                            maxConcurrentParts = effectiveParts,
                            speedLimitKBps = speedLimitKBps,
                            destFile = destFile,
                            userAgent = userAgent,
                            referer = referer,
                            cookies = effectiveCookies,
                            authorization = authorization,
                            etag = activeEtag,
                            lastModified = activeLastMod,
                            headerProfile = winningProfile,
                            onProgress = onProgress
                        )
                    } catch (rnse: RangeNotSupportedException) {
                        val savedNow = existingMultiPartBytes(destFile, effectiveParts)
                        if (savedNow > 0L || existingSegBytes > 0L) {
                            // Server throttled/rejected parallel connections AFTER partial bytes were saved!
                            // Retry remaining segments sequentially (1 active connection) without losing a single byte!
                            CrashDiagnosticsLogger.logDownloadEvent(
                                "Parallel fallback",
                                "Retrying remaining segments sequentially (saved=$savedNow bytes): ${rnse.message}",
                                LogSeverity.WARN
                            )
                            runMultiPart(
                                url = targetUrl,
                                expectedFileName = destFile.name,
                                totalBytes = total,
                                parts = effectiveParts,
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
                                onProgress = onProgress
                            )
                        } else {
                            // Zero bytes written yet: safe to switch to single-stream download.
                            cleanPartFiles(destFile, effectiveParts)
                            effectiveParts = 1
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
                        onProgress = onProgress
                    )
                }
                metadataFileFor(destFile).delete()
                return@withContext Result.success(destFile)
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
                if (!coroutineContext.isActive) break
                if (attempt < maxAttempts) {
                    delay(retryIntervalSec.coerceIn(1, 60) * 1000L)
                }
            } catch (e: Exception) {
                lastError = e
                CrashDiagnosticsLogger.logError("Downloader", "Attempt $attempt/$maxAttempts failed for ${destFile.name}", e)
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

        fun persistSidecarAndEmit(speedBps: Long, state: ResumeSupportState = ResumeSupportState.SUPPORTED) {
            val (fractions, totalRead) = snapshotFractionsAndTotal()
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
                )
            )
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
                                profile = headerProfile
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
                                        if (rangeRejected.get() || !isActive) return@copyWithThrottle false
                                        segWrittenThisCall += added
                                        partBytes.addAndGet(idx, added)
                                        val now = System.currentTimeMillis()
                                        val prevEmit = lastEmitMs.get()
                                        if (now - prevEmit >= 250L && lastEmitMs.compareAndSet(prevEmit, now)) {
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
            persistSidecarAndEmit(speedBps = 0L)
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
        onProgress: (DownloadProgressUpdate) -> Unit
    ) = withContext(Dispatchers.IO) {
        val existingBytes = if (attemptResume && partialFile.isFile) partialFile.length() else 0L
        val ifRange = if (existingBytes > 0L) selectIfRangeValidator(etag, lastModified) else null
        var activeResumeState = resumeState
        var activeEtag = etag
        var activeLastMod = lastModified
        var effectiveTotal = totalBytes
        var readSoFar = existingBytes

        fun persistAndEmit(speedBps: Long, done: Boolean = false) {
            val frac = when {
                done -> 1f
                effectiveTotal > 0L -> (readSoFar.toFloat() / effectiveTotal.toFloat()).coerceIn(0f, 1f)
                else -> 0f
            }
            if (!done) {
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
                    )
                )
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
                profile = headerProfile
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

            try {
                opened.connection.inputStream.use { input ->
                    FileOutputStream(partialFile, isResumed).use { output ->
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
                                persistAndEmit(speedBps = smoothedSpeed)
                            }
                            true
                        }
                        output.flush()
                    }
                }
            } finally {
                // Flush final exact byte count on pause, cancel, or network drop so metadata agrees with file size.
                if (partialFile.isFile) {
                    readSoFar = partialFile.length()
                    persistAndEmit(speedBps = 0L, done = false)
                }
            }

            if (expectsBinaryFile(expectedFileName, opened.finalUrl) && partialFile.length() == 0L) {
                throw IllegalStateException("Downloaded file was empty")
            }

            finalizeSingleTempFile(partialFile, destFile)
            readSoFar = destFile.length()
            persistAndEmit(speedBps = 0L, done = true)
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
        parseContentDispositionFileName(contentDisposition)?.let { return it }
        extractFileNameFromQuery(url)?.let { qName ->
            val qExt = extractExt(qName)
            val mExt = extFromMime(mimeType)
            return if (qExt.isNotBlank() || mExt.isBlank()) qName else "$qName.$mExt"
        }
        val clean = url.substringBefore('?').substringBefore('#')
        val rawLast = clean.substringAfterLast('/').substringBefore(';').trim()
        val decodedLast = runCatching { URLDecoder.decode(rawLast, "UTF-8") }.getOrDefault(rawLast).trim()
        if (decodedLast.isNotBlank() && extractExt(decodedLast).isNotBlank()) {
            return decodedLast
        }
        val ext = extFromMime(mimeType)
        val genericSegments = setOf("download", "dl", "file", "get", "stream", "video", "media", "watch")
        if (ext.isNotBlank()) {
            return if (decodedLast.length in 2..80 &&
                decodedLast.lowercase(Locale.ROOT) !in genericSegments &&
                !decodedLast.matches(Regex("""^[0-9a-f-]{24,}$""", RegexOption.IGNORE_CASE))
            ) {
                "$decodedLast.$ext"
            } else {
                "download.$ext"
            }
        }
        return decodedLast.ifBlank { "download" }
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
        val trimmedRaw = rawName.trim()
        val urlExplicitExt = extractExt(url)
        val mimeLower = mimeType.lowercase(Locale.ROOT)
        val isGenericBinPlaceholder = trimmedRaw.equals("downloadfile.bin", ignoreCase = true) ||
            (trimmedRaw.equals("download.bin", ignoreCase = true) && urlExplicitExt != "bin") ||
            (trimmedRaw.equals("downloadfile", ignoreCase = true))
        val candidateName = if (trimmedRaw.isBlank() || (isGenericBinPlaceholder && (mimeLower.isBlank() || mimeLower.contains("octet-stream")))) {
            if (url.isNotBlank()) guessFileName(url, null, mimeType) else ""
        } else {
            trimmedRaw
        }
        val decoded = runCatching { URLDecoder.decode(candidateName, "UTF-8") }.getOrDefault(candidateName)
            .substringBefore('?').substringBefore('#').substringAfterLast('/').trim()
        val dotIdx = decoded.lastIndexOf('.')
        val nameHasExt = dotIdx > 0 && dotIdx < decoded.length - 1 &&
            decoded.substring(dotIdx + 1).let { it.length in 1..6 && it.all(Char::isLetterOrDigit) }

        val extFromName = if (nameHasExt) decoded.substring(dotIdx + 1).lowercase(Locale.ROOT) else ""
        val baseName = if (nameHasExt) decoded.substring(0, dotIdx).trim() else decoded
        val resolvedExt = extFromName
            .ifBlank { urlExplicitExt }
            .ifBlank { extFromMime(mimeLower).lowercase(Locale.ROOT) }
        val resolvedBase = baseName.ifBlank {
            if (url.isNotBlank()) "download" else ""
        }
        return resolvedBase to resolvedExt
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
