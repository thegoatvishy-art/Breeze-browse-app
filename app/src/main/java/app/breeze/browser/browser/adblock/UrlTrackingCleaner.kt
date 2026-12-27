package app.breeze.browser.browser.adblock

import java.net.URI
import java.util.Locale

/**
 * Pure Kotlin tracking-parameter cleaner for HTTP/HTTPS navigation URLs.
 *
 * Removes well-known marketing & cross-site click-tracking query parameters (such as
 * `utm_*`, `fbclid`, `gclid`, `mc_eid`, `igshid`, `yclid`, `_hsenc`) while strictly
 * preserving OAuth/SSO/authentication, payment checkout, CAPTCHA, and cryptographic signature URLs.
 */
object UrlTrackingCleaner {

    data class CleanResult(
        val originalUrl: String,
        val cleanedUrl: String,
        val removedParams: List<String> = emptyList(),
        val skippedForSafety: Boolean = false
    ) {
        val changed: Boolean get() = removedParams.isNotEmpty() && cleanedUrl != originalUrl
    }

    private val EXACT_TRACKING_PARAMS: Set<String> = setOf(
        "fbclid",
        "gclid",
        "gbraid",
        "wbraid",
        "dclid",
        "msclkid",
        "mc_cid",
        "mc_eid",
        "igshid",
        "igsh",
        "yclid",
        "ymclid",
        "_hsenc",
        "_hsmi",
        "hsctatracking",
        "mkt_tok",
        "vero_id",
        "vero_conv",
        "wickedid",
        "oly_enc_id",
        "oly_anon_id",
        "s_kwcid",
        "ef_id",
        "rb_clickid",
        "twclid",
        "ttclid",
        "li_fat_id",
        "scid",
        "irclickid"
    )

    private val AUTH_OR_PAYMENT_HOST_MARKERS: Array<String> = arrayOf(
        "accounts.google.com",
        "login.microsoftonline.com",
        "login.live.com",
        "appleid.apple.com",
        "auth0.com",
        "okta.com",
        "stripe.com",
        "razorpay.com",
        "paypal.com",
        "adyen.com",
        "cashfree.com",
        "challenges.cloudflare.com",
        "recaptcha.net",
        "hcaptcha.com"
    )

    private val AUTH_OR_PAYMENT_PATH_MARKERS: Array<String> = arrayOf(
        "/oauth",
        "/authorize",
        "/openid",
        "/saml",
        "/sso",
        "/signin",
        "/login",
        "/checkout",
        "/payment",
        "/3ds",
        "/captcha"
    )

    private val SENSITIVE_SIGNATURE_PARAM_KEYS: Set<String> = setOf(
        "x-amz-signature",
        "x-amz-credential",
        "x-goog-signature",
        "signature",
        "sig",
        "hmac",
        "policy",
        "redirect_uri",
        "id_token",
        "access_token",
        "samlrequest",
        "samlresponse"
    )

    fun isTrackingParameter(rawParamName: String): Boolean {
        val key = rawParamName.trim().lowercase(Locale.ROOT)
        if (key.isEmpty()) return false
        return key.startsWith("utm_") || key in EXACT_TRACKING_PARAMS
    }

    fun clean(rawUrl: String): CleanResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return CleanResult(rawUrl, rawUrl)
        val qIdx = trimmed.indexOf('?')
        if (qIdx < 0) return CleanResult(rawUrl, rawUrl)

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return CleanResult(rawUrl, rawUrl)
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return CleanResult(rawUrl, rawUrl)
        }

        val host = DomainMatcher.canonicalHost(uri.host.orEmpty())
        val lowerPath = uri.rawPath.orEmpty().lowercase(Locale.ROOT)
        if (AUTH_OR_PAYMENT_HOST_MARKERS.any { host == it || host.endsWith(".$it") } ||
            AUTH_OR_PAYMENT_PATH_MARKERS.any { lowerPath.contains(it) }
        ) {
            return CleanResult(rawUrl, rawUrl, skippedForSafety = true)
        }

        val fragIdx = trimmed.indexOf('#', qIdx + 1)
        val rawQuery = if (fragIdx >= 0) trimmed.substring(qIdx + 1, fragIdx) else trimmed.substring(qIdx + 1)
        val rawFragment = if (fragIdx >= 0) trimmed.substring(fragIdx) else ""
        if (rawQuery.isEmpty()) return CleanResult(rawUrl, rawUrl)

        val pairs = rawQuery.split('&')
        var hasSignedOrAuthParam = false
        for (pair in pairs) {
            val eq = pair.indexOf('=')
            val key = (if (eq >= 0) pair.substring(0, eq) else pair).trim().lowercase(Locale.ROOT)
            if (key in SENSITIVE_SIGNATURE_PARAM_KEYS) {
                hasSignedOrAuthParam = true
                break
            }
        }
        if (hasSignedOrAuthParam) {
            return CleanResult(rawUrl, rawUrl, skippedForSafety = true)
        }

        val kept = ArrayList<String>(pairs.size)
        val removed = ArrayList<String>()
        for (pair in pairs) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val key = (if (eq >= 0) pair.substring(0, eq) else pair).trim()
            if (isTrackingParameter(key)) {
                removed.add(key.lowercase(Locale.ROOT))
            } else {
                kept.add(pair)
            }
        }

        if (removed.isEmpty()) {
            return CleanResult(rawUrl, rawUrl)
        }

        val base = trimmed.substring(0, qIdx)
        val rebuilt = if (kept.isEmpty()) {
            base + rawFragment
        } else {
            "$base?${kept.joinToString("&")}$rawFragment"
        }

        return CleanResult(
            originalUrl = rawUrl,
            cleanedUrl = rebuilt,
            removedParams = removed,
            skippedForSafety = false
        )
    }
}
