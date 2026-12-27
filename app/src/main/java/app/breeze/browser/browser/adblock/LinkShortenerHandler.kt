package app.breeze.browser.browser.adblock

import java.net.URI
import java.net.URLDecoder
import java.util.Locale

/**
 * Pure Kotlin handler for supported advertising/tracking redirect shorteners & click wrappers.
 *
 * Guarantees:
 * - Preserves destination transparency (`originalHost -> destinationHost` and final URL returned explicitly).
 * - Unwraps deterministic query-encoded redirect wrappers (Google `/url`, Facebook `l.php`, YouTube `/redirect`,
 *   Reddit `out.reddit.com`, DoubleClick `adclick`, Awin, Rakuten LinkSynergy, Steam LinkFilter, etc.).
 * - Honors a strict redirect-loop cap (`MAX_UNWRAP_HOPS = 3`).
 * - NEVER attempts to bypass CAPTCHA, authentication, paywalls, security verification, `.gov`, or banking flows.
 * - Honestly classifies server-side / JS countdown shorteners without claiming unsupported bypasses.
 */
object LinkShortenerHandler {

    const val MAX_UNWRAP_HOPS: Int = 3

    enum class Disposition {
        UNWRAPPED,
        COUNTDOWN_INTERSTITIAL_DETECTED,
        SECURITY_OR_AUTH_PROTECTED,
        UNCHANGED
    }

    data class ShortenerEvaluation(
        val originalUrl: String,
        val destinationUrl: String,
        val disposition: Disposition,
        val originalHost: String = "",
        val destinationHost: String = "",
        val hopCount: Int = 0,
        val note: String = ""
    ) {
        val wasUnwrapped: Boolean get() = disposition == Disposition.UNWRAPPED && destinationUrl != originalUrl
    }

    private data class WrapperSpec(
        val hostMatcher: (String) -> Boolean,
        val pathPrefix: String,
        val paramKeys: List<String>,
        val label: String
    )

    private val TRANSPARENT_WRAPPERS: List<WrapperSpec> = listOf(
        WrapperSpec(
            hostMatcher = { h -> h == "google.com" || h.startsWith("www.google.") || h.startsWith("google.") },
            pathPrefix = "/url",
            paramKeys = listOf("q", "url"),
            label = "Google redirect wrapper"
        ),
        WrapperSpec(
            hostMatcher = { h -> h == "l.facebook.com" || h == "lm.facebook.com" || h == "m.facebook.com" },
            pathPrefix = "/l.php",
            paramKeys = listOf("u"),
            label = "Facebook outbound wrapper"
        ),
        WrapperSpec(
            hostMatcher = { h -> h == "youtube.com" || h == "www.youtube.com" || h == "m.youtube.com" },
            pathPrefix = "/redirect",
            paramKeys = listOf("q"),
            label = "YouTube outbound wrapper"
        ),
        WrapperSpec(
            hostMatcher = { h -> h == "out.reddit.com" },
            pathPrefix = "/",
            paramKeys = listOf("url"),
            label = "Reddit outbound wrapper"
        ),
        WrapperSpec(
            hostMatcher = { h -> h == "steamcommunity.com" },
            pathPrefix = "/linkfilter",
            paramKeys = listOf("u", "url"),
            label = "Steam linkfilter wrapper"
        ),
        WrapperSpec(
            hostMatcher = { h -> h == "adclick.g.doubleclick.net" || h == "clickserve.dartsearch.net" },
            pathPrefix = "/",
            paramKeys = listOf("adurl", "url", "ds_dest_url"),
            label = "Ad click redirect wrapper"
        ),
        WrapperSpec(
            hostMatcher = { h -> h == "awin1.com" || h == "www.awin1.com" },
            pathPrefix = "/",
            paramKeys = listOf("ued"),
            label = "Affiliate click wrapper"
        ),
        WrapperSpec(
            hostMatcher = { h -> h == "click.linksynergy.com" },
            pathPrefix = "/",
            paramKeys = listOf("murl", "rd_parm1"),
            label = "LinkSynergy click wrapper"
        ),
        WrapperSpec(
            hostMatcher = { h -> h == "go.redirectingat.com" || h == "go.skimresources.com" },
            pathPrefix = "/",
            paramKeys = listOf("url"),
            label = "Commerce redirect wrapper"
        ),
        WrapperSpec(
            hostMatcher = { h -> h == "vk.com" },
            pathPrefix = "/away.php",
            paramKeys = listOf("to"),
            label = "VK outbound wrapper"
        ),
        WrapperSpec(
            hostMatcher = { h -> h == "t.umblr.com" },
            pathPrefix = "/redirect",
            paramKeys = listOf("z"),
            label = "Tumblr outbound wrapper"
        )
    )

    private val COUNTDOWN_OR_INTERSTITIAL_SHORTENER_HOSTS: Set<String> = setOf(
        "adf.ly",
        "bc.vc",
        "ouo.io",
        "ouo.press",
        "shrinkme.io",
        "exe.io",
        "fc.lc",
        "linkvertise.com",
        "gplinks.co",
        "droplink.co"
    )

    private val SECURITY_OR_AUTH_URL_MARKERS: Array<String> = arrayOf(
        "captcha",
        "recaptcha",
        "hcaptcha",
        "turnstile",
        "challenges.cloudflare.com",
        "/oauth",
        "/oauth2",
        "/openid",
        "/saml",
        "/sso",
        "/signin",
        "/login",
        "/verify",
        "/2fa",
        "/mfa",
        "checkout.",
        "/checkout",
        "/payment"
    )

    fun evaluate(rawUrl: String): ShortenerEvaluation {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return ShortenerEvaluation(rawUrl, rawUrl, Disposition.UNCHANGED)
        }

        val initialUri = parseHttpUri(trimmed)
            ?: return ShortenerEvaluation(rawUrl, rawUrl, Disposition.UNCHANGED)
        val initialHost = DomainMatcher.canonicalHost(initialUri.host.orEmpty())

        if (isSecurityOrAuthProtected(trimmed, initialHost)) {
            return ShortenerEvaluation(
                originalUrl = rawUrl,
                destinationUrl = rawUrl,
                disposition = Disposition.SECURITY_OR_AUTH_PROTECTED,
                originalHost = initialHost,
                destinationHost = initialHost,
                note = "Protected auth/CAPTCHA/security flow preserved untouched."
            )
        }

        var currentUrl = trimmed
        var hops = 0
        var lastLabel = ""
        val visited = HashSet<String>(4).apply { add(currentUrl) }

        while (hops < MAX_UNWRAP_HOPS) {
            val uri = parseHttpUri(currentUrl) ?: break
            val host = DomainMatcher.canonicalHost(uri.host.orEmpty())
            val path = uri.rawPath.orEmpty().lowercase(Locale.ROOT).ifEmpty { "/" }

            if (isSecurityOrAuthProtected(currentUrl, host)) {
                break
            }

            val spec = TRANSPARENT_WRAPPERS.firstOrNull {
                it.hostMatcher(host) && (it.pathPrefix == "/" || path.startsWith(it.pathPrefix))
            } ?: break

            val candidate = extractCandidateTarget(uri, spec.paramKeys) ?: break
            val candidateUri = parseHttpUri(candidate) ?: break
            val candidateHost = DomainMatcher.canonicalHost(candidateUri.host.orEmpty())
            if (candidateHost.isEmpty() || candidate in visited) break
            if (candidateHost in BuiltInFilterLists.HIGH_CONFIDENCE_POPUNDER_REDIRECT_HOSTS) break

            visited.add(candidate)
            currentUrl = candidate
            lastLabel = spec.label
            hops++
        }

        if (hops > 0) {
            val destUri = parseHttpUri(currentUrl)
            val destHost = DomainMatcher.canonicalHost(destUri?.host.orEmpty())
            return ShortenerEvaluation(
                originalUrl = rawUrl,
                destinationUrl = currentUrl,
                disposition = Disposition.UNWRAPPED,
                originalHost = initialHost,
                destinationHost = destHost,
                hopCount = hops,
                note = "Removed $lastLabel ($initialHost -> $destHost)."
            )
        }

        if (DomainMatcher.isHostOrParentInSet(initialHost, COUNTDOWN_OR_INTERSTITIAL_SHORTENER_HOSTS)) {
            return ShortenerEvaluation(
                originalUrl = rawUrl,
                destinationUrl = rawUrl,
                disposition = Disposition.COUNTDOWN_INTERSTITIAL_DETECTED,
                originalHost = initialHost,
                destinationHost = initialHost,
                note = "Server/timer shortener interstitial; not force-bypassed when anti-bot or security checks apply."
            )
        }

        return ShortenerEvaluation(
            originalUrl = rawUrl,
            destinationUrl = rawUrl,
            disposition = Disposition.UNCHANGED,
            originalHost = initialHost,
            destinationHost = initialHost
        )
    }

    private fun isSecurityOrAuthProtected(url: String, host: String): Boolean {
        if (host.endsWith(".gov") || host.contains(".gov.") || host.endsWith(".nic.in")) {
            return true
        }
        val lower = url.lowercase(Locale.ROOT)
        return SECURITY_OR_AUTH_URL_MARKERS.any { lower.contains(it) }
    }

    private fun parseHttpUri(url: String): URI? {
        return try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
            if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) uri else null
        } catch (_: Exception) {
            null
        }
    }

    private fun extractCandidateTarget(uri: URI, keys: List<String>): String? {
        val rawQuery = uri.rawQuery ?: return null
        if (rawQuery.isBlank()) return null
        val params = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val k = (if (eq >= 0) pair.substring(0, eq) else pair).lowercase(Locale.ROOT)
            val rawV = if (eq >= 0) pair.substring(eq + 1) else ""
            if (k !in params && rawV.isNotEmpty()) {
                val decoded = try {
                    URLDecoder.decode(rawV, "UTF-8")
                } catch (_: Exception) {
                    rawV
                }.trim()
                params[k] = decoded
            }
        }
        for (key in keys) {
            val candidate = params[key.lowercase(Locale.ROOT)] ?: continue
            val lower = candidate.lowercase(Locale.ROOT)
            if (lower.startsWith("http://") || lower.startsWith("https://")) {
                return candidate
            }
        }
        return null
    }
}
