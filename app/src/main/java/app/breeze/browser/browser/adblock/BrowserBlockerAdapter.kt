package app.breeze.browser.browser.adblock

/**
 * Future-proof abstraction isolating browser-specific request/response plumbing
 * from Breeze's pure Kotlin filtering engine.
 *
 * A different browser backend (e.g., GeckoView, Cronet, or a test mock) can implement
 * this adapter contract without altering [AdBlockEngine], [KotlinAdBlockEngine], or UI state.
 */
enum class BrowserInterceptDisposition {
    ALLOWED,
    BLOCKED_SUBRESOURCE,
    BLOCKED_MAIN_FRAME,
    BLOCKED_REDIRECT,
    BLOCKED_SERVICE_WORKER,
    BYPASSED_DOWNLOAD,
    BYPASSED_AUTH_OR_PAYMENT,
    BYPASSED_UNSUPPORTED_SCHEME
}

data class BrowserInterceptOutcome<Res>(
    val disposition: BrowserInterceptDisposition,
    val matchResult: FilterMatchResult? = null,
    val response: Res? = null
) {
    val blocked: Boolean get() = response != null
}

data class BrowserBlockerCapabilities(
    val engineName: String,
    val interceptsSubresources: Boolean,
    val interceptsServiceWorkers: Boolean,
    val supportsCosmeticCssInjection: Boolean,
    val supportsMainFrameEvaluation: Boolean,
    val supportsRedirectEvaluation: Boolean,
    val limitations: List<String>
)

interface BrowserBlockerAdapter<Req, Res> {
    val engine: AdBlockEngine

    fun capabilities(): BrowserBlockerCapabilities
    fun interceptSubresource(request: Req, documentHost: String): BrowserInterceptOutcome<Res>
    fun interceptMainFrame(request: Req, documentHost: String): BrowserInterceptOutcome<Res>
    fun interceptServiceWorker(request: Req, fallbackDocumentHost: String): BrowserInterceptOutcome<Res>
    fun cosmeticCssForHost(host: String): String
    fun createEmptyBlockedResponse(): Res
}
