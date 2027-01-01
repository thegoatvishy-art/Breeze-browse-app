package app.breeze.browser.browser.adblock

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.Locale

/**
 * Android System WebView integration adapter around [AdBlockEngine] implementing
 * the future-proof [BrowserBlockerAdapter] interface.
 *
 * WebView Integration Capabilities & Honest Limitations:
 * - Supported:
 *   1. Subresource filtering via `WebViewClient.shouldInterceptRequest` (scripts, images, XHR/fetch,
 *      stylesheets, subdocuments/iframes, fonts, media, pings, objects).
 *   2. Separate conservative main-frame & HTTP redirect evaluation (popunder/malicious redirects and
 *      explicit `$document` / user rules) without breaking portals, OAuth, payments, or downloads.
 *   3. Service Worker subresource filtering via `androidx.webkit.ServiceWorkerControllerCompat`
 *      when supported by the device WebView provider.
 *   4. Tiered cosmetic element hiding via injected CSS (`MEDIUM` compatible, `AGGRESSIVE` extended,
 *      `CUSTOM` user-configured) with zero forced page reloads.
 * - Limitations (Android System WebView architecture):
 *   1. WebSocket handshakes and WebSocket frames (`ws://` / `wss://`) are NOT reliably routed
 *      through `shouldInterceptRequest` and cannot be claimed as intercepted.
 *   2. Chromium network-layer transformations (CNAME uncloaking, `header=`/CSP rewriting,
 *      `removeparam=` URL stripping inside Chromium network stack, `redirect=` scriptlet surrogates)
 *      are not exposed by Android WebViewClient APIs.
 *   3. Service Worker `shouldInterceptRequest` does not pass a source `WebView` instance, so
 *      document context relies on `Referer` header with fallback to the active tab host.
 */
class WebViewAdBlockAdapter(
    override val engine: AdBlockEngine
) : BrowserBlockerAdapter<WebResourceRequest, WebResourceResponse> {

    private val emptyBytes = ByteArray(0)

    override fun capabilities(): BrowserBlockerCapabilities = BrowserBlockerCapabilities(
        engineName = "KotlinAdBlockEngine + Android System WebView",
        interceptsSubresources = true,
        interceptsServiceWorkers = true,
        supportsCosmeticCssInjection = true,
        supportsMainFrameEvaluation = true,
        supportsRedirectEvaluation = true,
        limitations = listOf(
            "WebSocket (ws/wss) connections are not reliably intercepted by Android System WebView.",
            "Chromium network-layer features (CNAME uncloaking, CSP/header rewriting, removeparam, scriptlets) are unavailable in WebViewClient.",
            "Service Worker requests lack direct tab association and fall back to Referer or active tab host."
        )
    )

    override fun interceptSubresource(
        request: WebResourceRequest,
        documentHost: String
    ): BrowserInterceptOutcome<WebResourceResponse> {
        val uri = request.url ?: return BrowserInterceptOutcome(BrowserInterceptDisposition.BYPASSED_UNSUPPORTED_SCHEME)
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return BrowserInterceptOutcome(BrowserInterceptDisposition.BYPASSED_UNSUPPORTED_SCHEME)
        }
        val filterRequest = toFilterRequest(
            uri = uri,
            documentHost = documentHost,
            requestHeaders = request.requestHeaders,
            isMainFrame = false,
            isRedirect = request.isRedirect,
            isServiceWorker = false
        )
        if (filterRequest.isDownloadCandidate) {
            return BrowserInterceptOutcome(BrowserInterceptDisposition.BYPASSED_DOWNLOAD)
        }
        val result = engine.evaluate(filterRequest)
        return when {
            result.blocked -> BrowserInterceptOutcome(
                disposition = if (filterRequest.isRedirect) {
                    BrowserInterceptDisposition.BLOCKED_REDIRECT
                } else {
                    BrowserInterceptDisposition.BLOCKED_SUBRESOURCE
                },
                matchResult = result,
                response = createEmptyBlockedResponse()
            )
            result.reason == "essential_auth_or_payment_preserved" -> BrowserInterceptOutcome(
                disposition = BrowserInterceptDisposition.BYPASSED_AUTH_OR_PAYMENT,
                matchResult = result
            )
            else -> BrowserInterceptOutcome(
                disposition = BrowserInterceptDisposition.ALLOWED,
                matchResult = result
            )
        }
    }

    override fun interceptMainFrame(
        request: WebResourceRequest,
        documentHost: String
    ): BrowserInterceptOutcome<WebResourceResponse> {
        val uri = request.url ?: return BrowserInterceptOutcome(BrowserInterceptDisposition.BYPASSED_UNSUPPORTED_SCHEME)
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return BrowserInterceptOutcome(BrowserInterceptDisposition.BYPASSED_UNSUPPORTED_SCHEME)
        }
        val targetDocHost = documentHost.ifBlank { uri.host.orEmpty() }
        val filterRequest = toFilterRequest(
            uri = uri,
            documentHost = targetDocHost,
            requestHeaders = request.requestHeaders,
            isMainFrame = true,
            isRedirect = request.isRedirect,
            isServiceWorker = false
        )
        if (filterRequest.isDownloadCandidate) {
            return BrowserInterceptOutcome(BrowserInterceptDisposition.BYPASSED_DOWNLOAD)
        }
        val result = engine.evaluateMainFrame(filterRequest)
        return if (result.blocked) {
            BrowserInterceptOutcome(
                disposition = if (request.isRedirect) {
                    BrowserInterceptDisposition.BLOCKED_REDIRECT
                } else {
                    BrowserInterceptDisposition.BLOCKED_MAIN_FRAME
                },
                matchResult = result,
                response = createEmptyBlockedResponse()
            )
        } else {
            BrowserInterceptOutcome(
                disposition = BrowserInterceptDisposition.ALLOWED,
                matchResult = result
            )
        }
    }

    override fun interceptServiceWorker(
        request: WebResourceRequest,
        fallbackDocumentHost: String
    ): BrowserInterceptOutcome<WebResourceResponse> {
        val uri = request.url ?: return BrowserInterceptOutcome(BrowserInterceptDisposition.BYPASSED_UNSUPPORTED_SCHEME)
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return BrowserInterceptOutcome(BrowserInterceptDisposition.BYPASSED_UNSUPPORTED_SCHEME)
        }

        // Preserve Service Worker script registrations/updates so PWAs continue functioning cleanly.
        val secFetchDest = request.requestHeaders?.getIgnoreCase("Sec-Fetch-Dest")?.lowercase(Locale.ROOT).orEmpty()
        if (secFetchDest == "serviceworker") {
            return BrowserInterceptOutcome(BrowserInterceptDisposition.ALLOWED)
        }

        val refererHost = request.requestHeaders?.getIgnoreCase("Referer")?.let { ref ->
            DomainMatcher.extractHostFromUrl(ref)
        }.orEmpty()
        val originHost = request.requestHeaders?.getIgnoreCase("Origin")?.let { orig ->
            DomainMatcher.extractHostFromUrl(orig)
        }.orEmpty()
        val effectiveDocHost = refererHost.ifBlank { originHost }.ifBlank { fallbackDocumentHost }

        val filterRequest = toFilterRequest(
            uri = uri,
            documentHost = effectiveDocHost,
            requestHeaders = request.requestHeaders,
            isMainFrame = request.isForMainFrame,
            isRedirect = request.isRedirect,
            isServiceWorker = true
        )
        if (filterRequest.isDownloadCandidate) {
            return BrowserInterceptOutcome(BrowserInterceptDisposition.BYPASSED_DOWNLOAD)
        }
        val result = engine.evaluateServiceWorker(filterRequest)
        return if (result.blocked) {
            BrowserInterceptOutcome(
                disposition = BrowserInterceptDisposition.BLOCKED_SERVICE_WORKER,
                matchResult = result,
                response = createEmptyBlockedResponse()
            )
        } else {
            BrowserInterceptOutcome(
                disposition = BrowserInterceptDisposition.ALLOWED,
                matchResult = result
            )
        }
    }

    override fun cosmeticCssForHost(host: String): String = engine.cosmeticCssForHost(host)

    override fun createEmptyBlockedResponse(): WebResourceResponse {
        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(emptyBytes))
    }

    fun intercept(request: WebResourceRequest, documentHost: String): WebResourceResponse? {
        return if (request.isForMainFrame) {
            interceptMainFrame(request, documentHost).response
        } else {
            interceptSubresource(request, documentHost).response
        }
    }

    fun shouldBlockNavigationRedirect(
        uri: Uri,
        documentHost: String,
        isRedirect: Boolean
    ): FilterMatchResult {
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return FilterMatchResult(blocked = false, action = null, reason = "unsupported_scheme")
        }
        val req = toFilterRequest(
            uri = uri,
            documentHost = documentHost,
            requestHeaders = null,
            isMainFrame = true,
            isRedirect = isRedirect,
            isServiceWorker = false
        )
        return if (req.isDownloadCandidate) {
            FilterMatchResult(blocked = false, action = FilterAction.ALLOW, reason = "download_allowed")
        } else {
            engine.evaluateMainFrame(req)
        }
    }

    fun shouldBlock(uri: Uri, documentHost: String, requestHeaders: Map<String, String>? = null): Boolean {
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") return false
        return engine.shouldBlock(
            toFilterRequest(
                uri = uri,
                documentHost = documentHost,
                requestHeaders = requestHeaders,
                isMainFrame = false
            )
        )
    }

    fun toFilterRequest(
        uri: Uri,
        documentHost: String,
        requestHeaders: Map<String, String>?,
        isMainFrame: Boolean,
        isRedirect: Boolean = false,
        isServiceWorker: Boolean = false
    ): FilterRequest {
        val rawUrl = uri.toString()
        val reqHost = DomainMatcher.canonicalHost(uri.host.orEmpty())
        val docHost = DomainMatcher.canonicalHost(documentHost)
        val reqReg = DomainMatcher.registrableDomain(reqHost)
        val docReg = DomainMatcher.registrableDomain(docHost)
        val resourceType = if (isMainFrame) {
            ResourceType.DOCUMENT
        } else {
            inferResourceType(uri, requestHeaders)
        }
        val isDownload = isLikelyDownloadRequest(uri, requestHeaders, isMainFrame)
        return FilterRequest(
            url = rawUrl,
            host = reqHost,
            registrableDomain = reqReg,
            documentHost = docHost,
            documentRegistrableDomain = docReg,
            resourceType = resourceType,
            isThirdParty = DomainMatcher.isThirdParty(reqReg, docReg),
            isMainFrame = isMainFrame,
            isRedirect = isRedirect,
            isServiceWorker = isServiceWorker,
            isDownloadCandidate = isDownload
        )
    }

    fun emptyResponse(): WebResourceResponse = createEmptyBlockedResponse()

    private fun isLikelyDownloadRequest(
        uri: Uri,
        headers: Map<String, String>?,
        isMainFrame: Boolean
    ): Boolean {
        val accept = headers?.getIgnoreCase("Accept")?.lowercase(Locale.ROOT).orEmpty()
        if (accept.contains("application/octet-stream")) return true
        val path = uri.path?.lowercase(Locale.ROOT).orEmpty()
        val query = uri.query?.lowercase(Locale.ROOT).orEmpty()
        if (query.contains("response-content-disposition=attachment") ||
            query.contains("dl=1") || query.contains("download=1")
        ) {
            return true
        }
        if (isMainFrame) {
            return DOWNLOAD_EXTENSIONS.any { path.endsWith(it) }
        }
        return false
    }

    private fun inferResourceType(uri: Uri, headers: Map<String, String>?): ResourceType {
        val secFetchDest = headers?.getIgnoreCase("Sec-Fetch-Dest")?.lowercase(Locale.ROOT).orEmpty()
        when (secFetchDest) {
            "script" -> return ResourceType.SCRIPT
            "image" -> return ResourceType.IMAGE
            "style" -> return ResourceType.STYLESHEET
            "font" -> return ResourceType.FONT
            "video", "audio" -> return ResourceType.MEDIA
            "iframe", "frame", "fencedframe" -> return ResourceType.SUBDOCUMENT
            "document" -> return ResourceType.DOCUMENT
            "object", "embed" -> return ResourceType.OBJECT
            "empty" -> return ResourceType.XMLHTTPREQUEST
        }

        val accept = headers?.getIgnoreCase("Accept")?.lowercase(Locale.ROOT).orEmpty()
        when {
            accept.startsWith("text/css") -> return ResourceType.STYLESHEET
            accept.startsWith("image/") -> return ResourceType.IMAGE
            accept.startsWith("video/") || accept.startsWith("audio/") -> return ResourceType.MEDIA
            accept.startsWith("font/") -> return ResourceType.FONT
            accept.contains("application/javascript") || accept.contains("text/javascript") -> return ResourceType.SCRIPT
            accept.contains("application/json") -> return ResourceType.XMLHTTPREQUEST
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme == "ws" || scheme == "wss") return ResourceType.WEBSOCKET

        val path = uri.path?.lowercase(Locale.ROOT).orEmpty()
        return when {
            path.endsWith(".js") || path.endsWith(".mjs") -> ResourceType.SCRIPT
            path.endsWith(".css") -> ResourceType.STYLESHEET
            path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
                path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".svg") ||
                path.endsWith(".ico") || path.endsWith(".avif") -> ResourceType.IMAGE
            path.endsWith(".woff2") || path.endsWith(".woff") || path.endsWith(".ttf") ||
                path.endsWith(".otf") -> ResourceType.FONT
            path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".m3u8") ||
                path.endsWith(".mpd") || path.endsWith(".mp3") || path.endsWith(".m4a") ||
                path.endsWith(".ogg") -> ResourceType.MEDIA
            path.endsWith(".json") || path.endsWith(".xml") -> ResourceType.XMLHTTPREQUEST
            path.endsWith(".html") || path.endsWith(".htm") -> ResourceType.SUBDOCUMENT
            else -> ResourceType.UNKNOWN
        }
    }

    private fun Map<String, String>.getIgnoreCase(targetKey: String): String? {
        this[targetKey]?.let { return it }
        for ((k, v) in this) {
            if (k.equals(targetKey, ignoreCase = true)) return v
        }
        return null
    }

    companion object {
        private val DOWNLOAD_EXTENSIONS = arrayOf(
            ".apk", ".xapk", ".apks", ".zip", ".rar", ".7z", ".tar", ".gz", ".xz",
            ".pdf", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx",
            ".mp4", ".mkv", ".webm", ".mov", ".avi", ".mp3", ".flac", ".m4a", ".wav",
            ".iso", ".bin", ".exe", ".dmg", ".deb"
        )
    }
}
