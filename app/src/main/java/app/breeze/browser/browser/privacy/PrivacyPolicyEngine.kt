package app.breeze.browser.browser.privacy

import app.breeze.browser.browser.adblock.UrlTrackingCleaner
import java.net.URI
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Pure Kotlin core privacy policy engine implementing [PrivacyEngineAdapter].
 *
 * Design rules:
 * - Zero duplication of the ad-blocking engine: delegates tracking-parameter parsing to
 *   [UrlTrackingCleaner] while layering Core Privacy per-site exceptions, extra auth/session/CSRF
 *   guards, DNT/GPC headers, HTTPS upgrade safety rules, and strict SSL error decisions.
 * - Zero fake JS fingerprint spoofing or silent SSL error bypasses.
 */
class PrivacyPolicyEngine(
    initialConfig: PrivacySettingsConfig = PrivacySettingsConfig()
) : PrivacyEngineAdapter {

    private val configRef = AtomicReference(initialConfig)
    private val paramsRemovedCounter = AtomicLong(0L)
    private val signalsSentCounter = AtomicLong(0L)
    private val httpsUpgradesCounter = AtomicLong(0L)
    private val sslErrorsBlockedCounter = AtomicLong(0L)
    private val popupsRedirectsBlockedCounter = AtomicLong(0L)
    private val safeBrowsingThreatsCounter = AtomicLong(0L)
    private val popupDomainCounters = java.util.concurrent.ConcurrentHashMap<String, AtomicLong>()
    private val threatDomainCounters = java.util.concurrent.ConcurrentHashMap<String, AtomicLong>()
    private val policyEventsLock = Any()
    private val recentPolicyEventsDeque = ArrayDeque<BlockedRequestEntry>()

    override fun updateConfig(config: PrivacySettingsConfig) {
        configRef.set(config)
    }

    override fun currentConfig(): PrivacySettingsConfig = configRef.get()

    override fun effectivePolicyForHost(host: String, isIncognito: Boolean): EffectiveHostPrivacyPolicy {
        val cfg = configRef.get()
        val key = cfg.normalizeHostKey(host)
        val site = if (key.isNotEmpty()) findMatchingSiteOverride(key, cfg.perSiteOverrides) else null
        val presetConfig = if (site?.preset != null) cfg.withPreset(site.preset) else cfg

        val urlCleanerAllowed = presetConfig.urlCleanerEnabled &&
            site?.urlCleanerDisabled != true &&
            !isHostExcluded(key, cfg.urlCleanerExceptions)

        val block3pCookies = when {
            isIncognito -> true
            site?.allowThirdPartyCookies == true -> false
            else -> presetConfig.blockThirdPartyCookies
        }

        return EffectiveHostPrivacyPolicy(
            host = key,
            preset = presetConfig.preset,
            urlCleanerEnabled = urlCleanerAllowed,
            sendDntSignal = presetConfig.sendDntSignal,
            sendGpcSignal = presetConfig.sendGpcSignal,
            blockThirdPartyCookies = block3pCookies,
            mixedContentPolicy = presetConfig.mixedContentPolicy,
            referrerPolicy = presetConfig.referrerPolicy,
            safeBrowsingEnabled = presetConfig.safeBrowsingEnabled,
            blockWebViewPermissions = presetConfig.blockWebViewPermissions || isIncognito,
            allowHttp = site?.allowHttp == true,
            strictSslWarnings = true // Never silently bypass SSL errors
        )
    }

    override fun buildNavigationHeaders(host: String, isIncognito: Boolean): Map<String, String> {
        val policy = effectivePolicyForHost(host, isIncognito)
        val headers = LinkedHashMap<String, String>(2)
        if (policy.sendDntSignal) headers["DNT"] = "1"
        if (policy.sendGpcSignal) headers["Sec-GPC"] = "1"
        return headers
    }

    fun recordSignalsSent(headerCount: Int) {
        if (headerCount > 0) signalsSentCounter.addAndGet(headerCount.toLong())
    }

    fun recordHttpsUpgrade() {
        httpsUpgradesCounter.incrementAndGet()
    }

    fun recordParamsRemoved(count: Int) {
        if (count > 0) paramsRemovedCounter.addAndGet(count.toLong())
    }

    fun recordSslErrorBlocked() {
        recordSslErrorBlocked(domain = "", detail = "SSL certificate error")
    }

    fun recordSslErrorBlocked(domain: String, detail: String = "SSL certificate error") {
        sslErrorsBlockedCounter.incrementAndGet()
        recordPolicyEvent(domain, BlockedRequestCategory.THREAT, detail)
    }

    fun recordSafeBrowsingThreatBlocked(domain: String, detail: String = "Safe Browsing threat") {
        safeBrowsingThreatsCounter.incrementAndGet()
        recordPolicyEvent(domain, BlockedRequestCategory.THREAT, detail)
    }

    fun recordPopupOrRedirectBlocked(domain: String, detail: String = "Popup or redirect blocked") {
        popupsRedirectsBlockedCounter.incrementAndGet()
        recordPolicyEvent(domain, BlockedRequestCategory.POPUP_REDIRECT, detail)
    }

    private fun recordPolicyEvent(rawDomain: String, category: BlockedRequestCategory, detail: String) {
        val cleanDomain = configRef.get().normalizeHostKey(rawDomain)
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        if (cleanDomain.isNotEmpty()) {
            val map = when (category) {
                BlockedRequestCategory.POPUP_REDIRECT -> popupDomainCounters
                BlockedRequestCategory.THREAT -> threatDomainCounters
                else -> return
            }
            if (map.size < 256 || map.containsKey(cleanDomain)) {
                map.computeIfAbsent(cleanDomain) { AtomicLong(0L) }.incrementAndGet()
            }
            val entry = BlockedRequestEntry(
                domain = cleanDomain,
                category = category,
                timestampMs = System.currentTimeMillis(),
                detail = detail
            )
            synchronized(policyEventsLock) {
                recentPolicyEventsDeque.addFirst(entry)
                while (recentPolicyEventsDeque.size > 40) {
                    recentPolicyEventsDeque.removeLast()
                }
            }
        }
    }

    fun recentPolicyEvents(limit: Int = 25): List<BlockedRequestEntry> {
        val capped = limit.coerceIn(1, 40)
        return synchronized(policyEventsLock) { recentPolicyEventsDeque.take(capped) }
    }

    fun policyDomainCounts(): Map<String, Pair<Long, BlockedRequestCategory>> {
        val out = HashMap<String, Pair<Long, BlockedRequestCategory>>()
        popupDomainCounters.forEach { (domain, cnt) ->
            val v = cnt.get()
            if (v > 0L) out[domain] = v to BlockedRequestCategory.POPUP_REDIRECT
        }
        threatDomainCounters.forEach { (domain, cnt) ->
            val v = cnt.get()
            if (v > 0L) {
                val prev = out[domain]
                val total = v + (prev?.first ?: 0L)
                out[domain] = total to BlockedRequestCategory.THREAT
            }
        }
        return out
    }

    override fun cleanNavigationUrl(url: String): PrivacyUrlCleanOutcome {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return PrivacyUrlCleanOutcome(url, url)

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return PrivacyUrlCleanOutcome(url, url)
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return PrivacyUrlCleanOutcome(url, url)
        }

        val cfg = configRef.get()
        val host = cfg.normalizeHostKey(uri.host.orEmpty())
        val effective = effectivePolicyForHost(host, isIncognito = false)
        if (!effective.urlCleanerEnabled) {
            return PrivacyUrlCleanOutcome(
                originalUrl = url,
                cleanedUrl = url,
                skippedByException = cfg.urlCleanerEnabled
            )
        }

        val lowerPath = uri.rawPath.orEmpty().lowercase(Locale.ROOT)
        if (EXTRA_AUTH_SESSION_PATH_MARKERS.any { lowerPath.contains(it) }) {
            return PrivacyUrlCleanOutcome(
                originalUrl = url,
                cleanedUrl = url,
                skippedForSafety = true
            )
        }

        val rawQuery = uri.rawQuery.orEmpty()
        if (rawQuery.isNotEmpty() && containsSensitiveSessionParam(rawQuery)) {
            return PrivacyUrlCleanOutcome(
                originalUrl = url,
                cleanedUrl = url,
                skippedForSafety = true
            )
        }

        // Reuse existing validated UrlTrackingCleaner from adblock package (no duplication)
        val delegated = UrlTrackingCleaner.clean(trimmed)
        return PrivacyUrlCleanOutcome(
            originalUrl = url,
            cleanedUrl = delegated.cleanedUrl,
            removedParams = delegated.removedParams,
            skippedForSafety = delegated.skippedForSafety
        )
    }

    override fun upgradeToHttpsIfNeeded(url: String, globalHttpsOnly: Boolean): HttpsUpgradeOutcome {
        val trimmed = url.trim()
        if (!globalHttpsOnly || !trimmed.startsWith("http://", ignoreCase = true)) {
            return HttpsUpgradeOutcome(url, url, upgraded = false)
        }

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return HttpsUpgradeOutcome(url, url, upgraded = false, skippedReason = "invalid_uri")
        }
        val host = uri.host.orEmpty().lowercase(Locale.ROOT).removePrefix("www.").removeSuffix(".")
        if (host.isEmpty()) {
            return HttpsUpgradeOutcome(url, url, upgraded = false, skippedReason = "empty_host")
        }
        if (isLocalOrPrivateHost(host)) {
            return HttpsUpgradeOutcome(url, url, upgraded = false, skippedReason = "local_network")
        }

        val cfg = configRef.get()
        val site = findMatchingSiteOverride(host, cfg.perSiteOverrides)
        if (site?.allowHttp == true) {
            return HttpsUpgradeOutcome(url, url, upgraded = false, skippedReason = "site_exception")
        }

        val upgraded = "https://" + trimmed.substring(7)
        return HttpsUpgradeOutcome(url, upgraded, upgraded = true)
    }

    override fun evaluateSslErrorAction(primaryError: Int, host: String): SslErrorDecision {
        val reason = when (primaryError) {
            SSL_NOT_YET_VALID -> "Certificate is not yet valid."
            SSL_EXPIRED -> "Certificate has expired."
            SSL_ID_MISMATCH -> "Certificate hostname does not match $host."
            SSL_UNTRUSTED -> "Certificate authority is not trusted."
            SSL_DATE_INVALID -> "Certificate date is invalid."
            else -> "SSL/TLS certificate verification failed."
        }
        // Strict rule: NEVER bypass SSL errors.
        return SslErrorDecision(
            allowProceed = false,
            shouldWarnUser = true,
            host = host,
            reason = reason
        )
    }

    override fun capabilityMatrix(): List<PrivacyCapabilityItem> = PrivacyCapabilityMatrix.items

    override fun stats(trackersBlockedRef: Long): PrivacyStatsSnapshot = statsWithRefs(
        trackersBlockedRef = trackersBlockedRef,
        adsBlockedRef = 0L
    )

    fun statsWithRefs(
        trackersBlockedRef: Long = 0L,
        adsBlockedRef: Long = 0L
    ): PrivacyStatsSnapshot = PrivacyStatsSnapshot(
        trackersBlockedRef = trackersBlockedRef.coerceAtLeast(0L),
        paramsRemoved = paramsRemovedCounter.get(),
        signalsSent = signalsSentCounter.get(),
        httpsUpgrades = httpsUpgradesCounter.get(),
        sslErrorsBlocked = sslErrorsBlockedCounter.get(),
        popupsRedirectsBlocked = popupsRedirectsBlockedCounter.get(),
        threatsBlocked = sslErrorsBlockedCounter.get() + safeBrowsingThreatsCounter.get(),
        adsBlockedRef = adsBlockedRef.coerceAtLeast(0L)
    )

    override fun resetStats() {
        paramsRemovedCounter.set(0L)
        signalsSentCounter.set(0L)
        httpsUpgradesCounter.set(0L)
        sslErrorsBlockedCounter.set(0L)
        popupsRedirectsBlockedCounter.set(0L)
        safeBrowsingThreatsCounter.set(0L)
        popupDomainCounters.clear()
        threatDomainCounters.clear()
        synchronized(policyEventsLock) {
            recentPolicyEventsDeque.clear()
        }
    }

    fun referrerStrictnessRank(rawPolicy: String): Int = when (rawPolicy.trim().lowercase(Locale.ROOT)) {
        "no-referrer" -> 6
        "same-origin" -> 5
        "strict-origin" -> 4
        "strict-origin-when-cross-origin" -> 3
        "origin" -> 2
        "origin-when-cross-origin" -> 1
        "no-referrer-when-downgrade" -> 0
        "unsafe-url" -> -1
        else -> -1
    }

    fun buildReferrerMetaJs(mode: ReferrerPolicyMode): String {
        val safeValue = mode.metaValue
        val targetRank = referrerStrictnessRank(safeValue)
        return """
            (function() {
              try {
                var rankMap = {
                  'no-referrer': 6,
                  'same-origin': 5,
                  'strict-origin': 4,
                  'strict-origin-when-cross-origin': 3,
                  'origin': 2,
                  'origin-when-cross-origin': 1,
                  'no-referrer-when-downgrade': 0,
                  'unsafe-url': -1
                };
                var desired = '$safeValue';
                var desiredRank = $targetRank;
                var applyMeta = function() {
                  var head = document.head || document.documentElement;
                  if (!head) return false;
                  var metas = document.querySelectorAll('meta[name="referrer" i]');
                  var primary = metas.length > 0 ? metas[0] : null;
                  var strictestExistingRank = -999;
                  var strictestExistingVal = null;
                  for (var i = 0; i < metas.length; i++) {
                    var c = String(metas[i].getAttribute('content') || '').trim().toLowerCase();
                    if (Object.prototype.hasOwnProperty.call(rankMap, c)) {
                      var r = rankMap[c];
                      if (r > strictestExistingRank) {
                        strictestExistingRank = r;
                        strictestExistingVal = c;
                      }
                    }
                  }
                  var finalVal = (strictestExistingVal !== null && strictestExistingRank >= desiredRank) ? strictestExistingVal : desired;
                  if (!primary) {
                    primary = document.createElement('meta');
                    primary.setAttribute('name', 'referrer');
                    if (head.firstChild) {
                      head.insertBefore(primary, head.firstChild);
                    } else {
                      head.appendChild(primary);
                    }
                  }
                  primary.setAttribute('content', finalVal);
                  for (var j = 1; j < metas.length; j++) {
                    if (metas[j].parentNode) metas[j].parentNode.removeChild(metas[j]);
                  }
                  return true;
                };
                if (!applyMeta()) {
                  document.addEventListener('DOMContentLoaded', applyMeta, { once: true });
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }

    fun buildDocumentStartReferrerJs(mode: ReferrerPolicyMode): String {
        val core = buildReferrerMetaJs(mode)
        return """
            (function() {
              try {
                if (window.__breezeReferrerPolicyValue === '${mode.metaValue}') return;
                window.__breezeReferrerPolicyValue = '${mode.metaValue}';
                $core
              } catch (e) {}
            })();
        """.trimIndent()
    }

    fun buildNavigationHeadersForUrl(url: String, isIncognito: Boolean): Map<String, String> {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return emptyMap()
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return emptyMap()
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") return emptyMap()
        val host = uri.host.orEmpty()
        return buildNavigationHeaders(host, isIncognito)
    }

    private fun findMatchingSiteOverride(
        normalizedHost: String,
        overrides: Map<String, SitePrivacyOverride>
    ): SitePrivacyOverride? {
        overrides[normalizedHost]?.let { return it }
        var dot = normalizedHost.indexOf('.')
        while (dot >= 0 && dot + 1 < normalizedHost.length) {
            val parent = normalizedHost.substring(dot + 1)
            overrides[parent]?.let { return it }
            dot = normalizedHost.indexOf('.', dot + 1)
        }
        return null
    }

    private fun isHostExcluded(host: String, excluded: Set<String>): Boolean {
        if (host.isEmpty() || excluded.isEmpty()) return false
        for (entry in excluded) {
            val norm = entry.trim().lowercase(Locale.ROOT).removePrefix("www.").removeSuffix(".")
            if (norm.isNotEmpty() && (host == norm || host.endsWith(".$norm"))) return true
        }
        return false
    }

    private fun containsSensitiveSessionParam(rawQuery: String): Boolean {
        val pairs = rawQuery.split('&')
        for (pair in pairs) {
            val eq = pair.indexOf('=')
            val key = (if (eq >= 0) pair.substring(0, eq) else pair).trim().lowercase(Locale.ROOT)
            if (key in SENSITIVE_SESSION_AND_AUTH_PARAMS) return true
        }
        return false
    }

    private fun isLocalOrPrivateHost(host: String): Boolean {
        val clean = host.trim('[', ']')
        if (clean == "localhost" || clean == "127.0.0.1" || clean == "::1" || clean == "10.0.2.2") return true
        if (clean.endsWith(".local") || clean.endsWith(".localhost")) return true
        if (clean.startsWith("192.168.") || clean.startsWith("10.")) return true
        if (clean.startsWith("172.")) {
            val secondOctet = clean.substringAfter("172.").substringBefore('.').toIntOrNull()
            if (secondOctet != null && secondOctet in 16..31) return true
        }
        return false
    }

    companion object {
        // Mirrors android.net.http.SslError constants without importing Android SDK
        const val SSL_NOT_YET_VALID = 0
        const val SSL_EXPIRED = 1
        const val SSL_ID_MISMATCH = 2
        const val SSL_UNTRUSTED = 3
        const val SSL_DATE_INVALID = 4
        const val SSL_INVALID = 5

        private val EXTRA_AUTH_SESSION_PATH_MARKERS: Array<String> = arrayOf(
            "/callback",
            "/auth/",
            "/auth/callback",
            "/oauth2/callback",
            "/session",
            "/logout",
            "/signout",
            "/reset-password",
            "/magic-link",
            "/verify-email"
        )

        private val SENSITIVE_SESSION_AND_AUTH_PARAMS: Set<String> = setOf(
            "code",
            "state",
            "nonce",
            "session",
            "sessionid",
            "session_id",
            "sid",
            "csrf",
            "csrf_token",
            "xsrf",
            "xsrf_token",
            "token",
            "auth",
            "auth_token",
            "api_key",
            "apikey",
            "password",
            "passwd",
            "otp",
            "challenge",
            "code_challenge",
            "code_verifier"
        )
    }
}
