package app.breeze.browser.browser.privacy

import java.util.Locale

/**
 * Pure Kotlin models and engine-agnostic adapter contract for Breeze's Core Privacy layer.
 * Zero Android framework imports so policies remain JVM-testable and decoupled from WebView.
 *
 * Honesty guarantee:
 * - [PrivacySupportStatus.ACTIVE] = enforced by real browser/WebView APIs.
 * - [PrivacySupportStatus.PARTIAL] = best-effort or device/provider-dependent.
 * - [PrivacySupportStatus.UNAVAILABLE] = not exposed by Android System WebView (no fake hacks).
 */
enum class PrivacySupportStatus(val label: String) {
    ACTIVE("Active"),
    PARTIAL("Partial"),
    UNAVAILABLE("Unavailable")
}

enum class PrivacyPreset(
    val title: String,
    val subtitle: String
) {
    BALANCED(
        title = "Balanced",
        subtitle = "HTTPS-Only, URL cleaner & GPC signal with broad site compatibility."
    ),
    STRICT(
        title = "Strict",
        subtitle = "Blocks third-party cookies, mixed content, WebView permissions & sends DNT + GPC."
    ),
    MAXIMUM(
        title = "Maximum",
        subtitle = "Strictest WebView-supported controls with no-referrer policy and strict transport checks."
    )
}

enum class MixedContentPolicy(val label: String) {
    COMPATIBILITY_ONLY("Allow passive media"),
    BLOCK_ALL("Block all mixed content")
}

enum class ReferrerPolicyMode(val label: String, val metaValue: String) {
    DEFAULT("Default", "no-referrer-when-downgrade"),
    STRICT_ORIGIN_WHEN_CROSS_ORIGIN("Cross-origin reduced", "strict-origin-when-cross-origin"),
    NO_REFERRER("Send no referrer", "no-referrer")
}

enum class PrivacySubSection(val title: String, val subtitle: String) {
    PRIVACY_DASHBOARD("Privacy Dashboard", "Blocking stats, status & top domains"),
    PRIVACY_LEVEL("Privacy Level", "Balanced, Strict & Maximum presets"),
    TRACKING_PROTECTION("Tracking Protection", "URL cleaner, DNT/GPC signals & tracker status"),
    FINGERPRINTING_NETWORK("Fingerprinting & Network", "Protection, input, referrer & app lock"),
    CONNECTIONS_DATA("Connections, Cookies & Passwords", "Cookies, site permissions, app lock & vault links"),
    WEBVIEW_COMPATIBILITY("WebView Compatibility", "Supported controls & engine limits")
}

enum class BlockedRequestCategory(val label: String) {
    POPUP_REDIRECT("Popup/Redirect"),
    TRACKER("Tracker"),
    THREAT("Threat"),
    AD("Ad")
}

data class BlockedRequestEntry(
    val domain: String,
    val category: BlockedRequestCategory,
    val timestampMs: Long,
    val detail: String = ""
)

data class BlockedDomainSummary(
    val domain: String,
    val count: Long,
    val primaryCategory: BlockedRequestCategory
)

data class PrivacyDashboardMetrics(
    val popupsRedirectsBlocked: Long = 0L,
    val trackersBlocked: Long = 0L,
    val threatsBlocked: Long = 0L,
    val adsBlocked: Long = 0L,
    val recentBlockedRequests: List<BlockedRequestEntry> = emptyList(),
    val topBlockedDomains: List<BlockedDomainSummary> = emptyList(),
    val protectionScore: Float = 0f,
    val protectionStatusLabel: String = "Balanced"
) {
    val totalBlocked: Long
        get() = popupsRedirectsBlocked + trackersBlocked + threatsBlocked + adsBlocked
}

data class PrivacyCapabilityItem(
    val id: String,
    val title: String,
    val group: String,
    val status: PrivacySupportStatus,
    val detail: String
)

data class SitePrivacyOverride(
    val host: String,
    val preset: PrivacyPreset? = null,
    val urlCleanerDisabled: Boolean? = null,
    val allowThirdPartyCookies: Boolean? = null,
    val allowHttp: Boolean? = null
)

data class PrivacySettingsConfig(
    val preset: PrivacyPreset = PrivacyPreset.BALANCED,
    val urlCleanerEnabled: Boolean = true,
    val urlCleanerExceptions: Set<String> = emptySet(),
    val sendDntSignal: Boolean = false,
    val sendGpcSignal: Boolean = true,
    val blockThirdPartyCookies: Boolean = false,
    val mixedContentPolicy: MixedContentPolicy = MixedContentPolicy.COMPATIBILITY_ONLY,
    val referrerPolicy: ReferrerPolicyMode = ReferrerPolicyMode.STRICT_ORIGIN_WHEN_CROSS_ORIGIN,
    val safeBrowsingEnabled: Boolean = true,
    val blockWebViewPermissions: Boolean = false,
    val strictSslWarnings: Boolean = true,
    val perSiteOverrides: Map<String, SitePrivacyOverride> = emptyMap()
) {
    fun withPreset(target: PrivacyPreset): PrivacySettingsConfig = when (target) {
        PrivacyPreset.BALANCED -> copy(
            preset = target,
            urlCleanerEnabled = true,
            sendDntSignal = false,
            sendGpcSignal = true,
            blockThirdPartyCookies = false,
            mixedContentPolicy = MixedContentPolicy.COMPATIBILITY_ONLY,
            referrerPolicy = ReferrerPolicyMode.STRICT_ORIGIN_WHEN_CROSS_ORIGIN,
            safeBrowsingEnabled = true,
            blockWebViewPermissions = false,
            strictSslWarnings = true
        )
        PrivacyPreset.STRICT -> copy(
            preset = target,
            urlCleanerEnabled = true,
            sendDntSignal = true,
            sendGpcSignal = true,
            blockThirdPartyCookies = true,
            mixedContentPolicy = MixedContentPolicy.BLOCK_ALL,
            referrerPolicy = ReferrerPolicyMode.STRICT_ORIGIN_WHEN_CROSS_ORIGIN,
            safeBrowsingEnabled = true,
            blockWebViewPermissions = true,
            strictSslWarnings = true
        )
        PrivacyPreset.MAXIMUM -> copy(
            preset = target,
            urlCleanerEnabled = true,
            sendDntSignal = true,
            sendGpcSignal = true,
            blockThirdPartyCookies = true,
            mixedContentPolicy = MixedContentPolicy.BLOCK_ALL,
            referrerPolicy = ReferrerPolicyMode.NO_REFERRER,
            safeBrowsingEnabled = true,
            blockWebViewPermissions = true,
            strictSslWarnings = true
        )
    }

    fun normalizeHostKey(rawHost: String): String =
        rawHost.trim().lowercase(Locale.ROOT).removePrefix("www.").removeSuffix(".")
}

data class EffectiveHostPrivacyPolicy(
    val host: String,
    val preset: PrivacyPreset,
    val urlCleanerEnabled: Boolean,
    val sendDntSignal: Boolean,
    val sendGpcSignal: Boolean,
    val blockThirdPartyCookies: Boolean,
    val mixedContentPolicy: MixedContentPolicy,
    val referrerPolicy: ReferrerPolicyMode,
    val safeBrowsingEnabled: Boolean,
    val blockWebViewPermissions: Boolean,
    val allowHttp: Boolean,
    val strictSslWarnings: Boolean
)

data class PrivacyUrlCleanOutcome(
    val originalUrl: String,
    val cleanedUrl: String,
    val removedParams: List<String> = emptyList(),
    val skippedForSafety: Boolean = false,
    val skippedByException: Boolean = false
) {
    val changed: Boolean get() = removedParams.isNotEmpty() && cleanedUrl != originalUrl
}

data class HttpsUpgradeOutcome(
    val originalUrl: String,
    val resolvedUrl: String,
    val upgraded: Boolean,
    val skippedReason: String? = null
)

data class SslErrorDecision(
    val allowProceed: Boolean = false,
    val shouldWarnUser: Boolean = true,
    val host: String,
    val reason: String
)

/**
 * Privacy-only runtime statistics. Intentionally excludes duplicate "Ads blocked" totals.
 * [trackersBlockedRef] is read-only from the existing AdBlocker engine interface.
 */
data class PrivacyStatsSnapshot(
    val trackersBlockedRef: Long = 0L,
    val paramsRemoved: Long = 0L,
    val signalsSent: Long = 0L,
    val httpsUpgrades: Long = 0L,
    val sslErrorsBlocked: Long = 0L,
    val popupsRedirectsBlocked: Long = 0L,
    val threatsBlocked: Long = 0L,
    val adsBlockedRef: Long = 0L
)

/**
 * Engine-agnostic privacy policy contract separating policy rules from Android System WebView APIs.
 */
interface PrivacyEngineAdapter {
    fun updateConfig(config: PrivacySettingsConfig)
    fun currentConfig(): PrivacySettingsConfig
    fun effectivePolicyForHost(host: String, isIncognito: Boolean): EffectiveHostPrivacyPolicy
    fun buildNavigationHeaders(host: String, isIncognito: Boolean): Map<String, String>
    fun cleanNavigationUrl(url: String): PrivacyUrlCleanOutcome
    fun upgradeToHttpsIfNeeded(url: String, globalHttpsOnly: Boolean): HttpsUpgradeOutcome
    fun evaluateSslErrorAction(primaryError: Int, host: String): SslErrorDecision
    fun capabilityMatrix(): List<PrivacyCapabilityItem>
    fun stats(trackersBlockedRef: Long = 0L): PrivacyStatsSnapshot
    fun resetStats()
}

/**
 * Honest capability matrix reflecting real Android System WebView support (no fake toggles).
 */
object PrivacyCapabilityMatrix {
    val items: List<PrivacyCapabilityItem> = listOf(
        // Tracking & URLs
        PrivacyCapabilityItem(
            id = "tracker_blocking",
            title = "Third-party tracker blocking",
            group = "Tracking",
            status = PrivacySupportStatus.ACTIVE,
            detail = "Uses Breeze's existing ad-blocking filter hooks; stats tracked separately."
        ),
        PrivacyCapabilityItem(
            id = "url_cleaner",
            title = "URL tracking-parameter cleaner",
            group = "Tracking",
            status = PrivacySupportStatus.ACTIVE,
            detail = "Strips utm_*, fbclid, gclid, etc. while preserving auth, OAuth, payment & session params."
        ),
        PrivacyCapabilityItem(
            id = "dnt_gpc",
            title = "DNT & GPC signals",
            group = "Tracking",
            status = PrivacySupportStatus.PARTIAL,
            detail = "Sent as HTTP preference headers on main-frame requests only; site compliance is voluntary."
        ),

        // Network & Transport
        PrivacyCapabilityItem(
            id = "https_only",
            title = "HTTPS-Only safe upgrade",
            group = "Network",
            status = PrivacySupportStatus.ACTIVE,
            detail = "Upgrades HTTP navigations to HTTPS; skips localhost, LAN IPs & per-site HTTP exceptions."
        ),
        PrivacyCapabilityItem(
            id = "mixed_content",
            title = "Mixed-content blocking",
            group = "Network",
            status = PrivacySupportStatus.ACTIVE,
            detail = "Applies MIXED_CONTENT_NEVER_ALLOW in Strict/Maximum presets."
        ),
        PrivacyCapabilityItem(
            id = "ssl_errors",
            title = "Strict SSL error blocking",
            group = "Network",
            status = PrivacySupportStatus.ACTIVE,
            detail = "Certificate errors are always cancelled and surfaced with a native warning dialog."
        ),
        PrivacyCapabilityItem(
            id = "third_party_cookies",
            title = "Third-party cookie blocking",
            group = "Network",
            status = PrivacySupportStatus.ACTIVE,
            detail = "Enforced via CookieManager.setAcceptThirdPartyCookies (always blocked in Incognito)."
        ),
        PrivacyCapabilityItem(
            id = "referrer_reduction",
            title = "Referrer reduction",
            group = "Network",
            status = PrivacySupportStatus.PARTIAL,
            detail = "Uses meta referrer policy & strips cross-origin Referer header on main navigations."
        ),
        PrivacyCapabilityItem(
            id = "safe_browsing",
            title = "WebView Safe Browsing",
            group = "Network",
            status = PrivacySupportStatus.PARTIAL,
            detail = "Uses AndroidX WebKit Safe Browsing when supported by the device WebView provider."
        ),
        PrivacyCapabilityItem(
            id = "cleartext_policy",
            title = "Cleartext HTTP policy",
            group = "Network",
            status = PrivacySupportStatus.PARTIAL,
            detail = "Manifest permits cleartext so user-allowed HTTP/LAN sites work when HTTPS-Only is off."
        ),
        PrivacyCapabilityItem(
            id = "doh",
            title = "DNS-over-HTTPS (DoH)",
            group = "Network",
            status = PrivacySupportStatus.UNAVAILABLE,
            detail = "System WebView has no public DoH API. Configure Android Private DNS in system settings."
        ),

        // Fingerprinting Surfaces (no fake random JS spoofing!)
        PrivacyCapabilityItem(
            id = "fp_client_hints",
            title = "Client Hints (UA-CH)",
            group = "Fingerprinting",
            status = PrivacySupportStatus.PARTIAL,
            detail = "Managed internally by System WebView; Breeze avoids unstable JS spoofing hacks."
        ),
        PrivacyCapabilityItem(
            id = "fp_webrtc",
            title = "WebRTC IP leak protection",
            group = "Fingerprinting",
            status = PrivacySupportStatus.UNAVAILABLE,
            detail = "System WebView exposes no public WebRTC IP-handling policy API."
        ),
        PrivacyCapabilityItem(
            id = "fp_canvas",
            title = "Canvas fingerprint protection",
            group = "Fingerprinting",
            status = PrivacySupportStatus.UNAVAILABLE,
            detail = "Not supported natively in WebView; randomized JS noise breaks sites and is avoided."
        ),
        PrivacyCapabilityItem(
            id = "fp_webgl",
            title = "WebGL fingerprint protection",
            group = "Fingerprinting",
            status = PrivacySupportStatus.UNAVAILABLE,
            detail = "Not supported natively in Android System WebView."
        ),
        PrivacyCapabilityItem(
            id = "fp_audio",
            title = "AudioContext fingerprinting",
            group = "Fingerprinting",
            status = PrivacySupportStatus.UNAVAILABLE,
            detail = "Not supported natively in Android System WebView."
        ),
        PrivacyCapabilityItem(
            id = "fp_fonts",
            title = "Font enumeration protection",
            group = "Fingerprinting",
            status = PrivacySupportStatus.UNAVAILABLE,
            detail = "Not supported natively in Android System WebView."
        ),
        PrivacyCapabilityItem(
            id = "fp_screen",
            title = "Screen & viewport masking",
            group = "Fingerprinting",
            status = PrivacySupportStatus.UNAVAILABLE,
            detail = "Not supported natively in Android System WebView."
        ),
        PrivacyCapabilityItem(
            id = "fp_concurrency",
            title = "Hardware concurrency masking",
            group = "Fingerprinting",
            status = PrivacySupportStatus.UNAVAILABLE,
            detail = "Not supported natively in Android System WebView."
        ),
        PrivacyCapabilityItem(
            id = "fp_locale",
            title = "Locale & timezone masking",
            group = "Fingerprinting",
            status = PrivacySupportStatus.UNAVAILABLE,
            detail = "Not supported natively in Android System WebView."
        ),

        // Storage, Permissions & Vault
        PrivacyCapabilityItem(
            id = "site_permissions",
            title = "Camera / Mic / Location gating",
            group = "Permissions",
            status = PrivacySupportStatus.ACTIVE,
            detail = "WebChromeClient denies WebView hardware permission & geolocation requests cleanly."
        ),
        PrivacyCapabilityItem(
            id = "profile_isolation",
            title = "Profile storage isolation",
            group = "Storage",
            status = PrivacySupportStatus.PARTIAL,
            detail = "Uses AndroidX MULTI_PROFILE when available; fallback cookie jar swap on older WebViews."
        ),
        PrivacyCapabilityItem(
            id = "password_encryption",
            title = "Encrypted credential vault",
            group = "Storage",
            status = PrivacySupportStatus.ACTIVE,
            detail = "AES-256-GCM Android Keystore vault with PIN/biometric gate & allowBackup=false."
        )
    )
}
