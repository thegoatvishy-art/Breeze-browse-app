package app.breeze.browser.browser.adblock

import java.util.Locale

/**
 * EasyList / EasyPrivacy compatible network filter-rule parser.
 *
 * Supported syntax:
 * - Comments (`!`, `#`, `[Adblock Plus ...]`) -> classified as [UnsupportedRuleReason.COMMENT_OR_METADATA]
 * - Plain domain & hosts-file entries (`0.0.0.0 ads.example`, `127.0.0.1 ads.example`, `ads.example`)
 * - Exception rules (`@@...`)
 * - Anchors: domain anchor (`||`), start anchor (`|`), end anchor (`|`)
 * - Wildcards (`*`) and separator placeholders (`^`)
 * - Explicit regex rules (`/pattern/`) with length safety guard
 * - Options after `$`: `important`, `third-party`/`3p`, `~third-party`/`first-party`/`1p`,
 *   `domain=a.com|~b.com`, `match-case`, resource types (`script`, `image`/`img`, `stylesheet`/`css`,
 *   `xmlhttprequest`/`xhr`, `subdocument`/`frame`, `font`, `media`, `websocket`, `object`, `ping`,
 *   `document`/`doc`, `other`) and negated resource types (`~script`, etc.)
 *
 * Explicitly classified as unsupported (never silently over-blocked):
 * - Cosmetic element hiding (`##`, `#@#`, `#?#`, `#@?#`)
 * - Scriptlet injection (`##+js(...)`, `#%#`)
 * - HTML filtering (`$$`)
 * - Header modification & response-rewriting options (`redirect=`, `redirect-rule=`, `removeparam=`,
 *   `csp=`, `replace=`, `header=`, `rewrite=`, `badfilter`, `elemhide`, `generichide`, `genericblock`,
 *   `popup`, `webrtc`, unknown options)
 */
object FilterRuleParser {

    private const val MAX_REGEX_LENGTH = 256
    private val GENERIC_TOKENS: HashSet<String> = hashSetOf(
        "http", "https", "www", "com", "net", "org", "edu", "gov", "info", "biz",
        "html", "htm", "php", "asp", "aspx", "jsp", "cgi", "json", "xml", "txt",
        "png", "jpg", "jpeg", "gif", "webp", "svg", "css", "js", "api", "cdn",
        "static", "assets", "media", "index", "true", "false"
    )

    private val TYPE_OPTION_MAP: Map<String, ResourceType> = mapOf(
        "script" to ResourceType.SCRIPT,
        "image" to ResourceType.IMAGE,
        "img" to ResourceType.IMAGE,
        "stylesheet" to ResourceType.STYLESHEET,
        "css" to ResourceType.STYLESHEET,
        "object" to ResourceType.OBJECT,
        "object-subrequest" to ResourceType.OBJECT,
        "xmlhttprequest" to ResourceType.XMLHTTPREQUEST,
        "xhr" to ResourceType.XMLHTTPREQUEST,
        "subdocument" to ResourceType.SUBDOCUMENT,
        "frame" to ResourceType.SUBDOCUMENT,
        "ping" to ResourceType.PING,
        "beacon" to ResourceType.PING,
        "media" to ResourceType.MEDIA,
        "font" to ResourceType.FONT,
        "websocket" to ResourceType.WEBSOCKET,
        "document" to ResourceType.DOCUMENT,
        "doc" to ResourceType.DOCUMENT,
        "other" to ResourceType.OTHER
    )

    fun parse(
        rawLine: String,
        isUserRule: Boolean = false,
        trafficClass: RuleTrafficClass = RuleTrafficClass.AD
    ): ParsedRuleResult {
        val line = rawLine.trim()
        if (line.isEmpty()) {
            return ParsedRuleResult.Unsupported(rawLine, UnsupportedRuleReason.COMMENT_OR_METADATA, "empty line")
        }
        if (line.startsWith("!") || line.startsWith("[Adblock", ignoreCase = true) ||
            (line.startsWith("#") && !line.startsWith("##") && !line.startsWith("#@#") && !line.startsWith("#?#"))
        ) {
            return ParsedRuleResult.Unsupported(rawLine, UnsupportedRuleReason.COMMENT_OR_METADATA, "comment or header")
        }

        // Detect cosmetic, extended CSS, scriptlet, and HTML filtering syntax before network parsing
        detectNonNetworkSyntax(line)?.let { (reason, detail) ->
            return ParsedRuleResult.Unsupported(rawLine, reason, detail)
        }

        // Hosts-file entry support: "0.0.0.0 example.com" or "127.0.0.1 example.com"
        parseHostsLine(line)?.let { domain ->
            return ParsedRuleResult.Supported(
                CompiledNetworkRule(
                    rawRule = rawLine,
                    action = FilterAction.BLOCK,
                    domainOnly = domain,
                    pattern = domain,
                    anchorDomain = true,
                    indexToken = domain,
                    isUserRule = isUserRule,
                    trafficClass = trafficClass
                )
            )
        }

        var working = line
        var action = FilterAction.BLOCK
        if (working.startsWith("@@")) {
            action = FilterAction.ALLOW
            working = working.substring(2)
            if (working.isEmpty()) {
                return ParsedRuleResult.Unsupported(rawLine, UnsupportedRuleReason.INVALID_SYNTAX, "empty exception rule")
            }
        }

        // Split pattern and $options using the last unescaped '$' that isn't inside /regex/
        val isRegexRaw = working.startsWith("/") && working.length > 2 &&
            working.lastIndexOf('/') > 0 && !working.substring(working.lastIndexOf('/') + 1).let {
            it.isNotEmpty() && !it.startsWith("$")
        }

        val optionsSeparatorIdx = if (isRegexRaw) {
            val closingSlash = working.lastIndexOf('/')
            val afterSlash = working.indexOf('$', closingSlash + 1)
            afterSlash
        } else {
            findOptionsSeparator(working)
        }

        val patternPart: String
        val optionsPart: String
        if (optionsSeparatorIdx >= 0) {
            patternPart = working.substring(0, optionsSeparatorIdx)
            optionsPart = working.substring(optionsSeparatorIdx + 1)
        } else {
            patternPart = working
            optionsPart = ""
        }

        var important = false
        var matchCase = false
        var partyConstraint = PartyConstraint.ANY
        var includedTypesMask = 0
        var excludedTypesMask = 0
        val includedDomains = HashSet<String>()
        val excludedDomains = HashSet<String>()
        var isDocumentAllow = false

        if (optionsPart.isNotEmpty()) {
            val tokens = optionsPart.split(',')
            for (rawOpt in tokens) {
                val opt = rawOpt.trim().lowercase(Locale.ROOT)
                if (opt.isEmpty()) continue
                when {
                    opt == "important" -> important = true
                    opt == "match-case" -> matchCase = true
                    opt == "elemhide" && action == FilterAction.ALLOW -> {
                        // Cosmetic-disabling exception treated like document cosmetic bypass
                        isDocumentAllow = true
                    }
                    opt == "third-party" || opt == "3p" -> {
                        partyConstraint = PartyConstraint.THIRD_PARTY_ONLY
                    }
                    opt == "~third-party" || opt == "first-party" || opt == "1p" || opt == "~3p" -> {
                        partyConstraint = PartyConstraint.FIRST_PARTY_ONLY
                    }
                    opt.startsWith("domain=") || opt.startsWith("from=") -> {
                        val eqIdx = opt.indexOf('=')
                        val domainExpr = opt.substring(eqIdx + 1)
                        if (domainExpr.isEmpty()) {
                            return ParsedRuleResult.Unsupported(rawLine, UnsupportedRuleReason.INVALID_SYNTAX, "empty domain option")
                        }
                        for (dRaw in domainExpr.split('|')) {
                            val dTrim = dRaw.trim()
                            if (dTrim.isEmpty()) continue
                            if (dTrim.startsWith("~")) {
                                val norm = DomainMatcher.canonicalHost(dTrim.substring(1))
                                if (norm.isNotEmpty()) excludedDomains.add(norm)
                            } else {
                                val norm = DomainMatcher.canonicalHost(dTrim)
                                if (norm.isNotEmpty()) includedDomains.add(norm)
                            }
                        }
                    }
                    opt.startsWith("header=") -> {
                        return ParsedRuleResult.Unsupported(
                            rawLine,
                            UnsupportedRuleReason.HEADER_MODIFICATION,
                            "header option not supported"
                        )
                    }
                    else -> {
                        val negated = opt.startsWith("~")
                        val typeKey = if (negated) opt.substring(1) else opt
                        val resType = TYPE_OPTION_MAP[typeKey]
                        if (resType != null) {
                            if (resType == ResourceType.DOCUMENT && !negated && action == FilterAction.ALLOW) {
                                isDocumentAllow = true
                            }
                            if (negated) {
                                excludedTypesMask = excludedTypesMask or resType.bit
                            } else {
                                includedTypesMask = includedTypesMask or resType.bit
                            }
                        } else {
                            return ParsedRuleResult.Unsupported(
                                rawLine,
                                UnsupportedRuleReason.UNSUPPORTED_OPTION,
                                "unsupported option: $opt"
                            )
                        }
                    }
                }
            }
        }

        // Explicit /regex/ rule
        if (patternPart.startsWith("/") && patternPart.endsWith("/") && patternPart.length > 2) {
            val regexBody = patternPart.substring(1, patternPart.length - 1)
            if (regexBody.length > MAX_REGEX_LENGTH) {
                return ParsedRuleResult.Unsupported(rawLine, UnsupportedRuleReason.INVALID_REGEX, "regex too long")
            }
            val compiledRegex = try {
                if (matchCase) Regex(regexBody) else Regex(regexBody, RegexOption.IGNORE_CASE)
            } catch (e: Exception) {
                return ParsedRuleResult.Unsupported(rawLine, UnsupportedRuleReason.INVALID_REGEX, e.message ?: "bad regex")
            }
            return ParsedRuleResult.Supported(
                CompiledNetworkRule(
                    rawRule = rawLine,
                    action = action,
                    important = important,
                    matchCase = matchCase,
                    isDocumentAllow = isDocumentAllow,
                    isRegex = true,
                    regex = compiledRegex,
                    pattern = regexBody,
                    partyConstraint = partyConstraint,
                    includedTypesMask = includedTypesMask,
                    excludedTypesMask = excludedTypesMask,
                    includedDomains = includedDomains,
                    excludedDomains = excludedDomains,
                    indexToken = null,
                    isUserRule = isUserRule,
                    trafficClass = trafficClass
                )
            )
        }

        var core = patternPart
        var anchorDomain = false
        var anchorStart = false
        var anchorEnd = false

        when {
            core.startsWith("||") -> {
                anchorDomain = true
                core = core.substring(2)
            }
            core.startsWith("|") -> {
                anchorStart = true
                core = core.substring(1)
            }
        }
        if (core.endsWith("|")) {
            anchorEnd = true
            core = core.substring(0, core.length - 1)
        }

        // Collapse leading/trailing wildcards (they match identically without them unless anchored)
        if (!anchorStart && !anchorDomain) {
            while (core.startsWith("*")) core = core.substring(1)
        }
        if (!anchorEnd) {
            while (core.endsWith("*")) core = core.substring(0, core.length - 1)
        }

        if (core.isEmpty()) {
            return ParsedRuleResult.Unsupported(rawLine, UnsupportedRuleReason.INVALID_SYNTAX, "empty pattern")
        }

        val normalizedCore = if (matchCase) core else core.lowercase(Locale.ROOT)
        val hasWildcardOrSep = normalizedCore.indexOf('*') >= 0 || normalizedCore.indexOf('^') >= 0

        // Fast-path: pure domain-only rule like "||doubleclick.net^" or "||ads.example.com" or "example.com"
        val candidateDomainOnly = extractPureDomainOnly(
            core = normalizedCore,
            anchorDomain = anchorDomain,
            anchorStart = anchorStart,
            anchorEnd = anchorEnd,
            rawWasPlainDomain = optionsPart.isEmpty() && !anchorStart && !anchorEnd && !hasWildcardOrSep
        )
        if (candidateDomainOnly != null && !matchCase &&
            partyConstraint == PartyConstraint.ANY &&
            includedTypesMask == 0 && excludedTypesMask == 0 &&
            includedDomains.isEmpty() && excludedDomains.isEmpty()
        ) {
            return ParsedRuleResult.Supported(
                CompiledNetworkRule(
                    rawRule = rawLine,
                    action = action,
                    important = important,
                    matchCase = false,
                    isDocumentAllow = isDocumentAllow,
                    domainOnly = candidateDomainOnly,
                    pattern = candidateDomainOnly,
                    anchorDomain = true,
                    indexToken = candidateDomainOnly,
                    isUserRule = isUserRule,
                    trafficClass = trafficClass
                )
            )
        }

        // Even with options (e.g., ||tracker.com^$third-party,script), preserve domainOnly when it's strictly a domain anchor!
        val optDomainOnly = if (anchorDomain && !anchorStart && !anchorEnd && !matchCase) {
            extractPureDomainOnly(
                core = normalizedCore,
                anchorDomain = true,
                anchorStart = false,
                anchorEnd = false,
                rawWasPlainDomain = false
            )
        } else null

        val indexToken = extractBestIndexToken(normalizedCore, matchCase)
        return ParsedRuleResult.Supported(
            CompiledNetworkRule(
                rawRule = rawLine,
                action = action,
                important = important,
                matchCase = matchCase,
                isDocumentAllow = isDocumentAllow,
                domainOnly = optDomainOnly,
                pattern = normalizedCore,
                anchorDomain = anchorDomain,
                anchorStart = anchorStart,
                anchorEnd = anchorEnd,
                hasWildcardOrSeparator = hasWildcardOrSep,
                partyConstraint = partyConstraint,
                includedTypesMask = includedTypesMask,
                excludedTypesMask = excludedTypesMask,
                includedDomains = includedDomains,
                excludedDomains = excludedDomains,
                indexToken = indexToken,
                isUserRule = isUserRule,
                trafficClass = trafficClass
            )
        )
    }

    /**
     * Zero-regex domain normalizer kept for backward compatibility with Breeze's existing
     * "Add custom filter domain" dialog while accepting hosts-file & `||domain^` syntax.
     */
    fun normalizeFilterDomain(line: String): String? {
        val parsed = parse(line)
        return when (parsed) {
            is ParsedRuleResult.Supported -> parsed.rule.domainOnly
            is ParsedRuleResult.Unsupported -> null
        }
    }

    private fun detectNonNetworkSyntax(line: String): Pair<UnsupportedRuleReason, String>? {
        val jsIdx = line.indexOf("##+js(")
        if (jsIdx >= 0) return UnsupportedRuleReason.SCRIPTLET_INJECTION to "scriptlet injection"
        if (line.contains("#%#")) return UnsupportedRuleReason.SCRIPTLET_INJECTION to "ABP snippet / scriptlet"
        if (line.contains("#?#") || line.contains("#@?#")) return UnsupportedRuleReason.EXTENDED_CSS to "extended CSS selector"
        if (line.contains("#@#")) return UnsupportedRuleReason.COSMETIC_EXCEPTION to "cosmetic exception rule"
        if (line.contains("##")) return UnsupportedRuleReason.COSMETIC_HIDING to "cosmetic element hiding rule"
        if (line.contains("$$")) return UnsupportedRuleReason.HTML_FILTERING to "HTML filtering rule"
        return null
    }

    private fun parseHostsLine(line: String): String? {
        val prefixLen = when {
            line.startsWith("0.0.0.0 ") || line.startsWith("0.0.0.0\t") -> 8
            line.startsWith("127.0.0.1 ") || line.startsWith("127.0.0.1\t") -> 10
            else -> return null
        }
        val rest = line.substring(prefixLen).substringBefore('#').trim()
        if (rest.isEmpty() || rest.contains(' ') || rest.contains('\t')) return null
        val host = DomainMatcher.canonicalHost(rest)
        if (host.isEmpty() || !host.contains('.') || host == "localhost" || DomainMatcher.isIpAddress(host)) {
            return null
        }
        return host
    }

    private fun findOptionsSeparator(s: String): Int {
        // Scan backwards for '$' since options follow the last '$'; ignore '$' inside URL query if clearly non-option
        val idx = s.lastIndexOf('$')
        if (idx < 0) return -1
        if (idx == s.length - 1) return -1
        // Reject if it looks like a JS/path snippet with whitespace before '$'
        return idx
    }

    private fun extractPureDomainOnly(
        core: String,
        anchorDomain: Boolean,
        anchorStart: Boolean,
        anchorEnd: Boolean,
        rawWasPlainDomain: Boolean
    ): String? {
        if (!anchorDomain && !rawWasPlainDomain) return null
        if (anchorStart || anchorEnd) return null
        var domain = core
        if (domain.endsWith("^")) {
            domain = domain.substring(0, domain.length - 1)
        }
        if (domain.isEmpty() || domain.indexOf('*') >= 0 || domain.indexOf('^') >= 0 ||
            domain.indexOf('/') >= 0 || domain.indexOf('?') >= 0 || domain.indexOf(':') >= 0 ||
            domain.indexOf(' ') >= 0 || domain.indexOf('.') < 0
        ) {
            return null
        }
        val clean = DomainMatcher.canonicalHost(domain)
        if (clean.isEmpty() || !isValidDomainChars(clean) || DomainMatcher.isIpAddress(clean)) return null
        return clean
    }

    private fun isValidDomainChars(host: String): Boolean {
        for (i in host.indices) {
            val c = host[i]
            val ok = (c in 'a'..'z') || (c in '0'..'9') || c == '.' || c == '-'
            if (!ok) return false
        }
        return !host.startsWith('.') && !host.endsWith('.') && !host.contains("..")
    }

    private fun extractBestIndexToken(pattern: String, matchCase: Boolean): String? {
        if (matchCase) return null // Keep case-sensitive rules in fallback to avoid lowercase-token misses
        var best: String? = null
        var start = -1
        for (i in 0..pattern.length) {
            val isTokenChar = i < pattern.length && pattern[i].let { (it in 'a'..'z') || (it in '0'..'9') }
            if (isTokenChar) {
                if (start < 0) start = i
            } else if (start >= 0) {
                val len = i - start
                if (len >= 3) {
                    val tok = pattern.substring(start, i)
                    if (!GENERIC_TOKENS.contains(tok) && (best == null || len > best.length)) {
                        best = tok
                    }
                }
                start = -1
            }
        }
        return best
    }
}
