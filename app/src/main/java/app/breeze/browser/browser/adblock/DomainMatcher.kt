package app.breeze.browser.browser.adblock

import java.util.Locale

/**
 * Allocation-light domain, eTLD+1 approximation, third-party detection,
 * and EasyList separator matching utilities. Pure Kotlin (no Android types).
 *
 * NOTE: [TWO_PART_PUBLIC_SUFFIXES] is a compact built-in list covering common
 * multi-part ccTLDs — it is NOT the full Mozilla Public Suffix List (PSL).
 */
object DomainMatcher {

    private val TWO_PART_PUBLIC_SUFFIXES: HashSet<String> = hashSetOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk", "net.uk", "me.uk",
        "co.in", "net.in", "org.in", "gov.in", "ac.in", "firm.in", "gen.in",
        "com.au", "net.au", "org.au", "edu.au", "gov.au", "id.au",
        "co.jp", "ne.jp", "or.jp", "ac.jp", "go.jp", "gr.jp",
        "com.br", "net.br", "org.br", "gov.br",
        "co.nz", "net.nz", "org.nz", "govt.nz",
        "co.za", "org.za", "net.za", "gov.za",
        "co.kr", "ne.kr", "or.kr", "re.kr",
        "com.cn", "net.cn", "org.cn", "gov.cn",
        "com.tw", "net.tw", "org.tw",
        "com.hk", "net.hk", "org.hk",
        "com.sg", "net.sg", "org.sg",
        "com.mx", "org.mx", "net.mx",
        "com.ar", "org.ar", "net.ar",
        "com.tr", "org.tr", "net.tr",
        "co.id", "or.id", "web.id",
        "co.il", "org.il", "net.il",
        "com.ua", "org.ua", "net.ua",
        "com.pl", "net.pl", "org.pl",
        "com.my", "org.my", "net.my",
        "com.ph", "org.ph", "net.ph",
        "com.vn", "org.vn", "net.vn",
        "com.eg", "org.eg", "net.eg",
        "eu.org", "github.io", "gitlab.io", "pages.dev", "vercel.app", "netlify.app"
    )

    fun canonicalHost(raw: String): String {
        var start = 0
        var end = raw.length
        while (start < end && raw[start] <= ' ') start++
        while (end > start && raw[end - 1] <= ' ') end--
        if (start >= end) return ""

        // Strip trailing dot (FQDN form)
        if (raw[end - 1] == '.') {
            end--
            if (start >= end) return ""
        }

        // Fast bracket stripping for IPv6 literals like [::1]
        if (raw[start] == '[' && raw[end - 1] == ']') {
            start++
            end--
            if (start >= end) return ""
        }

        var needsLower = false
        for (i in start until end) {
            if (raw[i] in 'A'..'Z') {
                needsLower = true
                break
            }
        }
        val normalized = if (needsLower) {
            raw.substring(start, end).lowercase(Locale.ROOT)
        } else if (start == 0 && end == raw.length) {
            raw
        } else {
            raw.substring(start, end)
        }
        return if (normalized.startsWith("www.") && normalized.length > 4) {
            normalized.substring(4)
        } else {
            normalized
        }
    }

    fun isIpAddress(host: String): Boolean {
        if (host.isEmpty()) return false
        if (host.indexOf(':') >= 0) return true // IPv6 literal
        var dots = 0
        var partVal = 0
        var partDigits = 0
        for (i in host.indices) {
            val c = host[i]
            if (c == '.') {
                if (partDigits == 0 || partVal > 255) return false
                dots++
                partVal = 0
                partDigits = 0
            } else if (c in '0'..'9') {
                partVal = partVal * 10 + (c - '0')
                partDigits++
                if (partDigits > 3) return false
            } else {
                return false
            }
        }
        return dots == 3 && partDigits > 0 && partVal <= 255
    }

    fun registrableDomain(host: String): String {
        val clean = canonicalHost(host)
        if (clean.isEmpty() || isIpAddress(clean)) return clean
        val lastDot = clean.lastIndexOf('.')
        if (lastDot <= 0) return clean
        val secondLastDot = clean.lastIndexOf('.', lastDot - 1)
        if (secondLastDot < 0) return clean

        val lastTwo = clean.substring(secondLastDot + 1)
        if (TWO_PART_PUBLIC_SUFFIXES.contains(lastTwo)) {
            val thirdLastDot = clean.lastIndexOf('.', secondLastDot - 1)
            return if (thirdLastDot >= 0) clean.substring(thirdLastDot + 1) else clean
        }
        return lastTwo
    }

    fun isThirdParty(requestRegistrableDomain: String, documentRegistrableDomain: String): Boolean {
        if (requestRegistrableDomain.isEmpty() || documentRegistrableDomain.isEmpty()) return false
        return requestRegistrableDomain != documentRegistrableDomain
    }

    /**
     * Checks if [host] or any parent domain suffix exists in [set].
     * Uses `indexOf('.')` without allocating split arrays.
     */
    fun isHostOrParentInSet(host: String, set: Set<String>): Boolean {
        if (host.isEmpty() || set.isEmpty()) return false
        var startIdx = 0
        val len = host.length
        while (startIdx < len) {
            val candidate = if (startIdx == 0) host else host.substring(startIdx)
            if (set.contains(candidate)) return true
            val dot = host.indexOf('.', startIdx)
            if (dot < 0) break
            startIdx = dot + 1
        }
        return false
    }

    /**
     * Returns true if [char] is an EasyList separator character (`^`):
     * anything other than a letter, digit, `_`, `-`, `.`, or `%`.
     */
    fun isEasyListSeparator(c: Char): Boolean {
        return !((c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9') ||
            c == '_' || c == '-' || c == '.' || c == '%')
    }

    /**
     * Checks whether [host] starts right after the scheme (or subdomain dot) for `||domain` anchor.
     */
    fun extractHostFromUrl(url: String): String {
        val schemeIdx = url.indexOf("://")
        val start = if (schemeIdx >= 0) schemeIdx + 3 else 0
        var end = url.length
        for (i in start until url.length) {
            val c = url[i]
            if (c == '/' || c == '?' || c == '#' || c == ':') {
                end = i
                break
            }
        }
        if (start >= end) return ""
        return canonicalHost(url.substring(start, end))
    }

    /**
     * Finds the start index of the host authority inside a lowercased URL.
     */
    fun authorityStartIndex(url: String): Int {
        val schemeIdx = url.indexOf("://")
        return if (schemeIdx >= 0) schemeIdx + 3 else 0
    }
}
