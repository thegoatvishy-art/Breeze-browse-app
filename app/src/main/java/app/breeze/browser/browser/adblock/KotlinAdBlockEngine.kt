package app.breeze.browser.browser.adblock

import java.util.Collections
import java.util.LinkedHashMap
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Pure Kotlin, thread-safe, indexed EasyList/EasyPrivacy-compatible network & cosmetic filtering engine.
 *
 * Concurrency & Performance:
 * - Immutable [CompiledSnapshot] swapped atomically via [AtomicReference] (lock-free hot path).
 * - Multi-tier index:
 *   1. Host-only domain maps (`||ads.example^`, hosts-file entries) -> O(domain labels).
 *   2. Inverted alphanumeric token index -> scans only rules sharing a token with the request URL.
 *   3. Compact fallback arrays -> only for short/case-sensitive/regex rules without an index token.
 * - Bounded per-snapshot LRU decision cache cleared automatically whenever a snapshot swaps.
 * - Large rule sets and preset switches compile off the UI thread on a daemon worker with generation guard.
 *
 * Priority Order (matches uBlock Origin / EasyList semantics):
 * 1. Global ad-blocker OFF -> allow.
 * 2. Per-site disabled hosts (`disabledPageHosts`) & `$document` exception rules (`@@||site^$document`) -> allow.
 * 3. Download candidates and essential auth/payment/captcha requests (unless matched by explicit user block rule) -> allow.
 * 4. `$important` block rules -> block (override normal `@@` allow rules).
 * 5. `@@` exception/allow rules -> allow (override normal block rules).
 * 6. Normal block rules -> block.
 */
class KotlinAdBlockEngine(
    private val includeBuiltinDefaults: Boolean = true,
    private val cacheCapacity: Int = DEFAULT_CACHE_CAPACITY
) : AdBlockEngine {

    private val parserExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "breeze-adblock-compiler").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
    }

    private class RuleBuckets(
        val domainMap: Map<String, Array<CompiledNetworkRule>> = emptyMap(),
        val tokenIndex: Map<String, Array<CompiledNetworkRule>> = emptyMap(),
        val fallback: Array<CompiledNetworkRule> = emptyArray()
    ) {
        val isEmpty: Boolean
            get() = domainMap.isEmpty() && tokenIndex.isEmpty() && fallback.isEmpty()
    }

    private class CompiledSnapshot(
        val config: AdBlockConfiguration = AdBlockConfiguration(),
        val disabledPageHosts: Set<String> = emptySet(),
        val documentAllowHosts: Set<String> = emptySet(),
        val importantBlocks: RuleBuckets = RuleBuckets(),
        val allows: RuleBuckets = RuleBuckets(),
        val normalBlocks: RuleBuckets = RuleBuckets(),
        val cosmeticSelectors: List<String> = emptyList(),
        val cosmeticCssText: String = "",
        val stats: FilterListStats = FilterListStats(),
        val decisionCache: MutableMap<String, FilterMatchResult> = createLruCache(0)
    )

    private val configRef = AtomicReference(AdBlockConfiguration())
    private val snapshotRef = AtomicReference(CompiledSnapshot())
    private val snapshotGeneration = AtomicLong(0L)
    private val blockedCounter = AtomicLong(0L)
    private val adsBlockedCounter = AtomicLong(0L)
    private val trackersBlockedCounter = AtomicLong(0L)
    private val trackingParamsCleanedCounter = AtomicLong(0L)
    private val shortenersUnwrappedCounter = AtomicLong(0L)
    private val antiAdblockDetectedCounter = AtomicLong(0L)
    private val cacheHits = AtomicLong(0L)
    private val cacheMisses = AtomicLong(0L)
    private val mainFrameEvaluatedCount = AtomicLong(0L)
    private val serviceWorkerInspectedCount = AtomicLong(0L)
    private val serviceWorkerBlockedCount = AtomicLong(0L)
    private val perHostAdsCounters = java.util.concurrent.ConcurrentHashMap<String, AtomicLong>()
    private val perHostTrackerCounters = java.util.concurrent.ConcurrentHashMap<String, AtomicLong>()
    private val blockedDomainAdsCounters = java.util.concurrent.ConcurrentHashMap<String, AtomicLong>()
    private val blockedDomainTrackerCounters = java.util.concurrent.ConcurrentHashMap<String, AtomicLong>()
    private val recentEventsLock = Any()
    private val recentEventsDeque = ArrayDeque<AdBlockBlockedEvent>()

    init {
        if (includeBuiltinDefaults) {
            val initialConfig = AdBlockConfiguration(
                globalEnabled = true,
                preset = AdBlockPreset.NORMAL
            )
            configRef.set(initialConfig)
            snapshotRef.set(compileConfigurationSnapshot(initialConfig, useBuiltins = true))
        }
    }

    override fun updateSnapshot(
        globalEnabled: Boolean,
        rules: List<String>,
        disabledPageHosts: Set<String>,
        initialBlockedCount: Long?
    ) {
        val prev = configRef.get()
        val updated = prev.copy(
            globalEnabled = globalEnabled,
            legacyCustomDomains = rules.toList(),
            disabledPageHosts = disabledPageHosts.toSet(),
            initialBlockedCount = initialBlockedCount
        )
        if (initialBlockedCount != null) {
            blockedCounter.set(initialBlockedCount.coerceAtLeast(0L))
        }
        configRef.set(updated)
        val gen = snapshotGeneration.incrementAndGet()
        if (rules.size <= SYNC_COMPILE_THRESHOLD && disabledPageHosts.size <= SYNC_COMPILE_THRESHOLD) {
            val next = compileConfigurationSnapshot(updated, useBuiltins = includeBuiltinDefaults)
            if (gen == snapshotGeneration.get()) {
                snapshotRef.set(next)
            }
        } else {
            parserExecutor.execute {
                val next = compileConfigurationSnapshot(updated, useBuiltins = includeBuiltinDefaults)
                if (gen == snapshotGeneration.get()) {
                    snapshotRef.set(next)
                }
            }
        }
    }

    override fun updateSnapshotAsync(
        globalEnabled: Boolean,
        rules: Collection<String>,
        disabledPageHosts: Collection<String>,
        initialBlockedCount: Long?
    ) {
        val prev = configRef.get()
        val updated = prev.copy(
            globalEnabled = globalEnabled,
            legacyCustomDomains = rules.toList(),
            disabledPageHosts = disabledPageHosts.toSet(),
            initialBlockedCount = initialBlockedCount
        )
        updateConfigurationAsync(updated)
    }

    override fun updateConfiguration(config: AdBlockConfiguration) {
        if (config.initialBlockedCount != null) {
            blockedCounter.set(config.initialBlockedCount.coerceAtLeast(0L))
        }
        configRef.set(config)
        val gen = snapshotGeneration.incrementAndGet()
        val effectiveDisabled = config.effectiveDisabledHosts()
        val totalUserLines = config.legacyCustomDomains.size +
            config.customConfig.allowlistRules.size +
            config.customConfig.blocklistRules.size +
            config.customConfig.customSubscriptions.sumOf { if (it.enabled) it.ruleLines().size else 0 } +
            config.remoteSubscriptions.sumOf { sub ->
                if (sub.enabled) config.cachedRemoteSubscriptionRules[sub.id]?.size ?: 0 else 0
            }
        if (totalUserLines <= SYNC_COMPILE_THRESHOLD && effectiveDisabled.size <= SYNC_COMPILE_THRESHOLD) {
            val next = compileConfigurationSnapshot(config, useBuiltins = includeBuiltinDefaults)
            if (gen == snapshotGeneration.get()) {
                snapshotRef.set(next)
            }
        } else {
            parserExecutor.execute {
                val next = compileConfigurationSnapshot(config, useBuiltins = includeBuiltinDefaults)
                if (gen == snapshotGeneration.get()) {
                    snapshotRef.set(next)
                }
            }
        }
    }

    override fun updateConfigurationAsync(config: AdBlockConfiguration) {
        if (config.initialBlockedCount != null) {
            blockedCounter.set(config.initialBlockedCount.coerceAtLeast(0L))
        }
        configRef.set(config)
        val gen = snapshotGeneration.incrementAndGet()
        parserExecutor.execute {
            val next = compileConfigurationSnapshot(config, useBuiltins = includeBuiltinDefaults)
            if (gen == snapshotGeneration.get()) {
                snapshotRef.set(next)
            }
        }
    }

    override fun currentConfiguration(): AdBlockConfiguration = configRef.get()

    override fun currentPreset(): AdBlockPreset = configRef.get().preset

    internal fun awaitPendingCompilation() {
        parserExecutor.submit {}.get()
    }

    override fun evaluate(request: FilterRequest): FilterMatchResult {
        val snap = snapshotRef.get()
        if (!snap.config.globalEnabled) {
            return FilterMatchResult(blocked = false, action = null, reason = "global_disabled")
        }

        if (request.isDownloadCandidate) {
            return FilterMatchResult(blocked = false, action = FilterAction.ALLOW, reason = "download_allowed")
        }

        // Check page-level allowlist & $document exception rules first
        val docHost = DomainMatcher.canonicalHost(request.documentHost)
        if (docHost.isNotEmpty()) {
            if (DomainMatcher.isHostOrParentInSet(docHost, snap.disabledPageHosts)) {
                return FilterMatchResult(
                    blocked = false,
                    action = FilterAction.ALLOW,
                    reason = "site_disabled"
                )
            }
            if (DomainMatcher.isHostOrParentInSet(docHost, snap.documentAllowHosts)) {
                return FilterMatchResult(
                    blocked = false,
                    action = FilterAction.ALLOW,
                    reason = "document_exception"
                )
            }
        }

        val essentialAuthOrPayment = isEssentialAuthOrPaymentRequest(request)

        // Decision cache lookup (keyed by docHost, resourceType, redirect, essentialFlag, and URL)
        val cacheKey = if (cacheCapacity > 0 && !request.isMainFrame) {
            "${docHost}|${request.resourceType.ordinal}|${if (essentialAuthOrPayment) 1 else 0}|${request.url}"
        } else null

        if (cacheKey != null) {
            val cached = synchronized(snap.decisionCache) { snap.decisionCache[cacheKey] }
            if (cached != null) {
                cacheHits.incrementAndGet()
                if (cached.blocked) {
                    val reqHostCached = DomainMatcher.canonicalHost(request.host)
                    recordVerifiedBlock(cached.trafficClass, docHost, reqHostCached)
                }
                return if (cached.fromCache) cached else cached.copy(fromCache = true)
            }
            cacheMisses.incrementAndGet()
        }

        val lowerUrl = request.url.lowercase(Locale.ROOT)
        val reqHost = DomainMatcher.canonicalHost(request.host)
        val reqRegDomain = request.registrableDomain.ifEmpty { DomainMatcher.registrableDomain(reqHost) }
        val docRegDomain = request.documentRegistrableDomain.ifEmpty { DomainMatcher.registrableDomain(docHost) }
        val isThirdParty = if (reqRegDomain.isNotEmpty() && docRegDomain.isNotEmpty()) {
            DomainMatcher.isThirdParty(reqRegDomain, docRegDomain)
        } else {
            request.isThirdParty
        }

        val urlTokens = extractUrlTokens(lowerUrl)

        // Priority 1: $important block rules override normal @@ allow rules
        val importantHit = findMatchingRule(
            buckets = snap.importantBlocks,
            request = request,
            lowerUrl = lowerUrl,
            reqHost = reqHost,
            docHost = docHost,
            isThirdParty = isThirdParty,
            urlTokens = urlTokens
        )
        val result = if (importantHit != null && (!essentialAuthOrPayment || importantHit.isUserRule)) {
            FilterMatchResult(
                blocked = true,
                action = FilterAction.BLOCK,
                matchedRule = importantHit.rawRule,
                reason = "important_block",
                trafficClass = importantHit.trafficClass
            )
        } else {
            // Priority 2: @@ exception/allow rules override normal block rules
            val allowHit = findMatchingRule(
                buckets = snap.allows,
                request = request,
                lowerUrl = lowerUrl,
                reqHost = reqHost,
                docHost = docHost,
                isThirdParty = isThirdParty,
                urlTokens = urlTokens
            )
            if (allowHit != null) {
                FilterMatchResult(
                    blocked = false,
                    action = FilterAction.ALLOW,
                    matchedRule = allowHit.rawRule,
                    reason = "exception_allow",
                    trafficClass = allowHit.trafficClass
                )
            } else {
                // Priority 3: normal block rules (built-in rules never break essential auth/payment flows)
                val blockHit = findMatchingRule(
                    buckets = snap.normalBlocks,
                    request = request,
                    lowerUrl = lowerUrl,
                    reqHost = reqHost,
                    docHost = docHost,
                    isThirdParty = isThirdParty,
                    urlTokens = urlTokens
                )
                if (blockHit != null) {
                    if (essentialAuthOrPayment && !blockHit.isUserRule) {
                        FilterMatchResult(
                            blocked = false,
                            action = FilterAction.ALLOW,
                            matchedRule = blockHit.rawRule,
                            reason = "essential_auth_or_payment_preserved",
                            trafficClass = blockHit.trafficClass
                        )
                    } else {
                        FilterMatchResult(
                            blocked = true,
                            action = FilterAction.BLOCK,
                            matchedRule = blockHit.rawRule,
                            reason = "network_block",
                            trafficClass = blockHit.trafficClass
                        )
                    }
                } else {
                    FilterMatchResult(blocked = false, action = null, reason = "no_match")
                }
            }
        }

        if (cacheKey != null) {
            synchronized(snap.decisionCache) {
                snap.decisionCache[cacheKey] = result
            }
        }
        if (result.blocked) {
            recordVerifiedBlock(result.trafficClass, docHost, reqHost)
        }
        return result
    }

    /**
     * Separate conservative evaluation for top-level / main-frame navigations & redirects.
     * Ensures ordinary websites, government/banking portals, OAuth redirects, and file downloads
     * continue working while catching explicit `$document` blocks, explicit user-domain blocks,
     * and high-confidence malicious popunder redirect targets.
     */
    override fun evaluateMainFrame(request: FilterRequest): FilterMatchResult {
        mainFrameEvaluatedCount.incrementAndGet()
        val snap = snapshotRef.get()
        if (!snap.config.globalEnabled) {
            return FilterMatchResult(blocked = false, action = null, reason = "global_disabled")
        }
        if (request.isDownloadCandidate) {
            return FilterMatchResult(blocked = false, action = FilterAction.ALLOW, reason = "download_allowed")
        }

        val docHost = DomainMatcher.canonicalHost(request.documentHost)
        val targetHost = DomainMatcher.canonicalHost(request.host)
        if (docHost.isNotEmpty() && (
                DomainMatcher.isHostOrParentInSet(docHost, snap.disabledPageHosts) ||
                    DomainMatcher.isHostOrParentInSet(docHost, snap.documentAllowHosts)
                )
        ) {
            return FilterMatchResult(blocked = false, action = FilterAction.ALLOW, reason = "site_disabled")
        }
        if (targetHost.isNotEmpty() && (
                DomainMatcher.isHostOrParentInSet(targetHost, snap.disabledPageHosts) ||
                    DomainMatcher.isHostOrParentInSet(targetHost, snap.documentAllowHosts)
                )
        ) {
            return FilterMatchResult(blocked = false, action = FilterAction.ALLOW, reason = "document_exception")
        }
        if (isEssentialAuthOrPaymentRequest(request)) {
            return FilterMatchResult(blocked = false, action = FilterAction.ALLOW, reason = "essential_auth_or_payment_preserved")
        }

        val evalReq = request.copy(
            resourceType = ResourceType.DOCUMENT,
            isMainFrame = true
        )
        val lowerUrl = evalReq.url.lowercase(Locale.ROOT)
        val reqRegDomain = evalReq.registrableDomain.ifEmpty { DomainMatcher.registrableDomain(targetHost) }
        val docRegDomain = evalReq.documentRegistrableDomain.ifEmpty { DomainMatcher.registrableDomain(docHost) }
        val isThirdParty = if (reqRegDomain.isNotEmpty() && docRegDomain.isNotEmpty()) {
            DomainMatcher.isThirdParty(reqRegDomain, docRegDomain)
        } else {
            evalReq.isThirdParty
        }
        val urlTokens = extractUrlTokens(lowerUrl)

        // Allow exception always wins for main-frame navigation unless $important user rule
        val allowHit = findMatchingRule(snap.allows, evalReq, lowerUrl, targetHost, docHost, isThirdParty, urlTokens)
        if (allowHit != null) {
            return FilterMatchResult(blocked = false, action = FilterAction.ALLOW, matchedRule = allowHit.rawRule, reason = "exception_allow")
        }

        val impHit = findMatchingRule(snap.importantBlocks, evalReq, lowerUrl, targetHost, docHost, isThirdParty, urlTokens)
        if (impHit != null && shouldTriggerMainFrameBlock(impHit, evalReq, targetHost, isThirdParty)) {
            recordVerifiedBlock(impHit.trafficClass, docHost.ifEmpty { targetHost })
            return FilterMatchResult(
                blocked = true,
                action = FilterAction.BLOCK,
                matchedRule = impHit.rawRule,
                reason = "main_frame_important_block",
                trafficClass = impHit.trafficClass
            )
        }

        val normHit = findMatchingRule(snap.normalBlocks, evalReq, lowerUrl, targetHost, docHost, isThirdParty, urlTokens)
        if (normHit != null && shouldTriggerMainFrameBlock(normHit, evalReq, targetHost, isThirdParty)) {
            recordVerifiedBlock(normHit.trafficClass, docHost.ifEmpty { targetHost })
            return FilterMatchResult(
                blocked = true,
                action = FilterAction.BLOCK,
                matchedRule = normHit.rawRule,
                reason = "main_frame_block",
                trafficClass = normHit.trafficClass
            )
        }

        return FilterMatchResult(blocked = false, action = null, reason = "main_frame_allowed")
    }

    private fun shouldTriggerMainFrameBlock(
        rule: CompiledNetworkRule,
        request: FilterRequest,
        targetHost: String,
        isThirdParty: Boolean
    ): Boolean {
        // Explicit user-entered rule OR explicit `$document` rule always applies
        if (rule.isUserRule) return true
        if ((rule.includedTypesMask and ResourceType.DOCUMENT.bit) != 0) return true

        // High-confidence popunder / ad-redirect targets only when redirected or cross-site popup
        val isPopunderTarget = DomainMatcher.isHostOrParentInSet(
            targetHost,
            BuiltInFilterLists.HIGH_CONFIDENCE_POPUNDER_REDIRECT_HOSTS
        )
        return isPopunderTarget && (request.isRedirect || isThirdParty)
    }

    override fun evaluateServiceWorker(request: FilterRequest): FilterMatchResult {
        serviceWorkerInspectedCount.incrementAndGet()
        val swReq = if (request.isServiceWorker) request else request.copy(isServiceWorker = true)
        val result = evaluate(swReq)
        if (result.blocked) {
            serviceWorkerBlockedCount.incrementAndGet()
        }
        return result
    }

    override fun cosmeticSelectorsForHost(host: String): List<String> {
        val snap = snapshotRef.get()
        if (!snap.config.globalEnabled || snap.cosmeticSelectors.isEmpty()) return emptyList()
        val cleanHost = DomainMatcher.canonicalHost(host)
        if (cleanHost.isNotEmpty() && (
                DomainMatcher.isHostOrParentInSet(cleanHost, snap.disabledPageHosts) ||
                    DomainMatcher.isHostOrParentInSet(cleanHost, snap.documentAllowHosts)
                )
        ) {
            return emptyList()
        }
        return snap.cosmeticSelectors
    }

    override fun cosmeticCssForHost(host: String): String {
        val snap = snapshotRef.get()
        if (!snap.config.globalEnabled || snap.cosmeticCssText.isEmpty()) return ""
        val cleanHost = DomainMatcher.canonicalHost(host)
        if (cleanHost.isNotEmpty() && (
                DomainMatcher.isHostOrParentInSet(cleanHost, snap.disabledPageHosts) ||
                    DomainMatcher.isHostOrParentInSet(cleanHost, snap.documentAllowHosts)
                )
        ) {
            return ""
        }
        return snap.cosmeticCssText
    }

    /**
     * Surgical guard protecting essential OAuth/SSO/2FA/captcha/payment checkout flows from
     * false-positive built-in network rules (especially in AGGRESSIVE mode).
     * Does NOT whitelist entire `.gov` or banking domains.
     */
    override fun isEssentialAuthOrPaymentRequest(request: FilterRequest): Boolean {
        val host = DomainMatcher.canonicalHost(request.host)
        val regDomain = request.registrableDomain.ifEmpty { DomainMatcher.registrableDomain(host) }
        val lowerUrl = request.url.lowercase(Locale.ROOT)

        if (host in ESSENTIAL_AUTH_AND_PAYMENT_HOSTS || regDomain in ESSENTIAL_AUTH_AND_PAYMENT_ROOTS) {
            return true
        }
        if (request.resourceType == ResourceType.DOCUMENT || request.isMainFrame || request.isRedirect) {
            for (marker in ESSENTIAL_FLOW_PATH_MARKERS) {
                if (lowerUrl.contains(marker)) return true
            }
        }
        return false
    }

    private fun recordVerifiedBlock(
        trafficClass: RuleTrafficClass,
        docHost: String = "",
        blockedHost: String = ""
    ) {
        blockedCounter.incrementAndGet()
        val isTracker = trafficClass == RuleTrafficClass.TRACKER
        if (isTracker) {
            trackersBlockedCounter.incrementAndGet()
        } else {
            adsBlockedCounter.incrementAndGet()
        }
        val cleanDocHost = DomainMatcher.canonicalHost(docHost)
        if (cleanDocHost.isNotEmpty()) {
            val map = if (isTracker) perHostTrackerCounters else perHostAdsCounters
            if (map.size < 512 || map.containsKey(cleanDocHost)) {
                map.computeIfAbsent(cleanDocHost) { AtomicLong(0L) }.incrementAndGet()
            }
        }
        val cleanBlockedHost = DomainMatcher.canonicalHost(blockedHost).ifEmpty { cleanDocHost }
        if (cleanBlockedHost.isNotEmpty()) {
            val dMap = if (isTracker) blockedDomainTrackerCounters else blockedDomainAdsCounters
            if (dMap.size < 256 || dMap.containsKey(cleanBlockedHost)) {
                dMap.computeIfAbsent(cleanBlockedHost) { AtomicLong(0L) }.incrementAndGet()
            }
            val event = AdBlockBlockedEvent(
                domain = cleanBlockedHost,
                trafficClass = if (isTracker) RuleTrafficClass.TRACKER else RuleTrafficClass.AD,
                timestampMs = System.currentTimeMillis()
            )
            synchronized(recentEventsLock) {
                recentEventsDeque.addFirst(event)
                while (recentEventsDeque.size > 40) {
                    recentEventsDeque.removeLast()
                }
            }
        }
    }

    override fun recordTrackingParamsCleaned(count: Int) {
        if (count > 0) trackingParamsCleanedCounter.addAndGet(count.toLong())
    }

    override fun recordShortenerUnwrapped() {
        shortenersUnwrappedCounter.incrementAndGet()
    }

    override fun recordAntiAdblockDetected() {
        antiAdblockDetectedCounter.incrementAndGet()
    }

    override fun resetVerifiedStats() {
        blockedCounter.set(0L)
        adsBlockedCounter.set(0L)
        trackersBlockedCounter.set(0L)
        trackingParamsCleanedCounter.set(0L)
        shortenersUnwrappedCounter.set(0L)
        antiAdblockDetectedCounter.set(0L)
        cacheHits.set(0L)
        cacheMisses.set(0L)
        mainFrameEvaluatedCount.set(0L)
        serviceWorkerInspectedCount.set(0L)
        serviceWorkerBlockedCount.set(0L)
        perHostAdsCounters.clear()
        perHostTrackerCounters.clear()
        blockedDomainAdsCounters.clear()
        blockedDomainTrackerCounters.clear()
        synchronized(recentEventsLock) {
            recentEventsDeque.clear()
        }
    }

    override fun siteBlockCountsForHost(host: String): SiteBlockCounts {
        val cleanHost = DomainMatcher.canonicalHost(host)
        if (cleanHost.isEmpty()) return SiteBlockCounts()
        return SiteBlockCounts(
            adsBlocked = perHostAdsCounters[cleanHost]?.get() ?: 0L,
            trackersBlocked = perHostTrackerCounters[cleanHost]?.get() ?: 0L
        )
    }

    override fun recentBlockedEvents(limit: Int): List<AdBlockBlockedEvent> {
        val capped = limit.coerceIn(1, 40)
        return synchronized(recentEventsLock) {
            recentEventsDeque.take(capped)
        }
    }

    override fun topBlockedDomains(limit: Int): List<AdBlockDomainStat> {
        val capped = limit.coerceIn(1, 50)
        val merged = HashMap<String, Pair<Long, Long>>() // domain -> (ads, trackers)
        blockedDomainAdsCounters.forEach { (domain, cnt) ->
            val v = cnt.get()
            if (v > 0L) {
                val prev = merged[domain] ?: (0L to 0L)
                merged[domain] = (prev.first + v) to prev.second
            }
        }
        blockedDomainTrackerCounters.forEach { (domain, cnt) ->
            val v = cnt.get()
            if (v > 0L) {
                val prev = merged[domain] ?: (0L to 0L)
                merged[domain] = prev.first to (prev.second + v)
            }
        }
        return merged.entries.map { (domain, counts) ->
            val total = counts.first + counts.second
            val primary = if (counts.second >= counts.first) RuleTrafficClass.TRACKER else RuleTrafficClass.AD
            AdBlockDomainStat(domain = domain, count = total, trafficClass = primary)
        }.sortedByDescending { it.count }.take(capped)
    }

    override fun blockedCount(): Long = blockedCounter.get()

    override fun stats(): FilterListStats {
        val base = snapshotRef.get().stats
        return base.copy(
            cacheHits = cacheHits.get(),
            cacheMisses = cacheMisses.get(),
            adsBlockedCount = adsBlockedCounter.get(),
            trackersBlockedCount = trackersBlockedCounter.get(),
            mainFrameEvaluated = mainFrameEvaluatedCount.get(),
            serviceWorkerInspected = serviceWorkerInspectedCount.get(),
            serviceWorkerBlocked = serviceWorkerBlockedCount.get(),
            trackingParamsCleaned = trackingParamsCleanedCounter.get(),
            shortenersUnwrapped = shortenersUnwrappedCounter.get(),
            antiAdblockDetected = antiAdblockDetectedCounter.get()
        )
    }

    override fun normalizeFilterDomain(line: String): String? = FilterRuleParser.normalizeFilterDomain(line)

    private fun compileConfigurationSnapshot(
        config: AdBlockConfiguration,
        useBuiltins: Boolean
    ): CompiledSnapshot {
        val effectiveDisabled = config.effectiveDisabledHosts()
        val allowHosts = if (effectiveDisabled.isEmpty()) {
            emptySet()
        } else {
            HashSet<String>(maxOf(4, effectiveDisabled.size * 2)).apply {
                for (raw in effectiveDisabled) {
                    val norm = DomainMatcher.canonicalHost(raw)
                    if (norm.isNotEmpty()) add(norm)
                }
            }
        }

        val documentAllowHosts = HashSet<String>()
        val impDomain = HashMap<String, MutableList<CompiledNetworkRule>>()
        val impToken = HashMap<String, MutableList<CompiledNetworkRule>>()
        val impFallback = ArrayList<CompiledNetworkRule>()

        val allowDomain = HashMap<String, MutableList<CompiledNetworkRule>>()
        val allowToken = HashMap<String, MutableList<CompiledNetworkRule>>()
        val allowFallback = ArrayList<CompiledNetworkRule>()

        val normDomain = HashMap<String, MutableList<CompiledNetworkRule>>()
        val normToken = HashMap<String, MutableList<CompiledNetworkRule>>()
        val normFallback = ArrayList<CompiledNetworkRule>()

        val unsupportedByReason = HashMap<UnsupportedRuleReason, Int>()
        var totalLines = 0
        var blockCount = 0
        var allowCount = 0
        var domainIndexedCount = 0
        var tokenIndexedCount = 0
        var fallbackCount = 0
        var unsupportedCount = 0
        var duplicateCount = 0
        val seenRawRules = HashSet<String>(1024)

        fun indexRule(rule: CompiledNetworkRule) {
            if (rule.isDocumentAllow && rule.domainOnly != null &&
                rule.includedDomains.isEmpty() && rule.excludedDomains.isEmpty() &&
                rule.partyConstraint == PartyConstraint.ANY
            ) {
                documentAllowHosts.add(rule.domainOnly)
                allowCount++
                domainIndexedCount++
                return
            }

            val targetDomain: HashMap<String, MutableList<CompiledNetworkRule>>
            val targetToken: HashMap<String, MutableList<CompiledNetworkRule>>
            val targetFallback: ArrayList<CompiledNetworkRule>

            when {
                rule.action == FilterAction.BLOCK && rule.important -> {
                    blockCount++
                    targetDomain = impDomain
                    targetToken = impToken
                    targetFallback = impFallback
                }
                rule.action == FilterAction.ALLOW -> {
                    allowCount++
                    targetDomain = allowDomain
                    targetToken = allowToken
                    targetFallback = allowFallback
                }
                else -> {
                    blockCount++
                    targetDomain = normDomain
                    targetToken = normToken
                    targetFallback = normFallback
                }
            }

            when {
                rule.domainOnly != null -> {
                    targetDomain.getOrPut(rule.domainOnly) { ArrayList(2) }.add(rule)
                    domainIndexedCount++
                }
                rule.indexToken != null -> {
                    targetToken.getOrPut(rule.indexToken) { ArrayList(2) }.add(rule)
                    tokenIndexedCount++
                }
                else -> {
                    targetFallback.add(rule)
                    fallbackCount++
                }
            }
        }

        fun consumeLines(
            lines: Collection<String>,
            isUserRule: Boolean,
            trafficClass: RuleTrafficClass
        ) {
            for (rawLine in lines) {
                totalLines++
                val trimmed = rawLine.trim()
                if (trimmed.isEmpty()) continue
                if (!seenRawRules.add("${if (isUserRule) 'U' else 'B'}|$trimmed")) {
                    duplicateCount++
                    continue
                }
                when (
                    val parsed = FilterRuleParser.parse(
                        rawLine = trimmed,
                        isUserRule = isUserRule,
                        trafficClass = trafficClass
                    )
                ) {
                    is ParsedRuleResult.Supported -> indexRule(parsed.rule)
                    is ParsedRuleResult.Unsupported -> {
                        if (parsed.reason != UnsupportedRuleReason.COMMENT_OR_METADATA) {
                            unsupportedCount++
                            unsupportedByReason[parsed.reason] =
                                (unsupportedByReason[parsed.reason] ?: 0) + 1
                        }
                    }
                }
            }
        }

        val activeCategories = config.effectiveCategories()
        if (useBuiltins) {
            for (category in activeCategories) {
                val catRules = BuiltInFilterLists.networkRulesForCategory(category)
                if (catRules.isNotEmpty()) {
                    consumeLines(
                        lines = catRules,
                        isUserRule = false,
                        trafficClass = if (category.isTrackerBucket) RuleTrafficClass.TRACKER else RuleTrafficClass.AD
                    )
                }
            }
        }

        // Enabled remote filter subscriptions (EasyList, EasyPrivacy, Regional, Custom URLs)
        var enabledSubsCount = 0
        for (sub in config.remoteSubscriptions) {
            if (!sub.enabled) continue
            enabledSubsCount++
            val cachedLines = config.cachedRemoteSubscriptionRules[sub.id].orEmpty()
            if (cachedLines.isNotEmpty()) {
                val subClass = if (
                    sub.id.contains("privacy", ignoreCase = true) ||
                    sub.name.contains("privacy", ignoreCase = true)
                ) {
                    RuleTrafficClass.TRACKER
                } else {
                    RuleTrafficClass.AD
                }
                consumeLines(
                    lines = cachedLines,
                    isUserRule = false,
                    trafficClass = subClass
                )
            }
        }

        // User-defined custom subscriptions (active in CUSTOM preset)
        if (config.preset == AdBlockPreset.CUSTOM) {
            for (sub in config.customConfig.customSubscriptions) {
                if (sub.enabled) {
                    enabledSubsCount++
                    consumeLines(
                        lines = sub.ruleLines(),
                        isUserRule = true,
                        trafficClass = RuleTrafficClass.CUSTOM
                    )
                }
            }
        }

        // User allowlist entries: plain hosts also add `$document` exception so allowlisting a site works seamlessly
        if (config.customConfig.allowlistRules.isNotEmpty()) {
            val expandedAllows = ArrayList<String>(config.customConfig.allowlistRules.size * 2)
            for (entry in config.customConfig.allowlistRules) {
                val trimmed = entry.trim()
                if (trimmed.isEmpty()) continue
                if (trimmed.startsWith("@@")) {
                    expandedAllows.add(trimmed)
                } else {
                    val plainHost = FilterRuleParser.normalizeFilterDomain(trimmed)
                    if (plainHost != null) {
                        expandedAllows.add("@@||$plainHost^")
                        expandedAllows.add("@@||$plainHost^\$document")
                    } else {
                        expandedAllows.add("@@$trimmed")
                    }
                }
            }
            consumeLines(expandedAllows, isUserRule = true, trafficClass = RuleTrafficClass.CUSTOM)
        }

        // Custom blocklist & legacy custom filter domains always apply across presets
        if (config.customConfig.blocklistRules.isNotEmpty()) {
            consumeLines(config.customConfig.blocklistRules, isUserRule = true, trafficClass = RuleTrafficClass.CUSTOM)
        }
        if (config.legacyCustomDomains.isNotEmpty()) {
            consumeLines(config.legacyCustomDomains, isUserRule = true, trafficClass = RuleTrafficClass.CUSTOM)
        }

        val cosmeticSelectors = if (useBuiltins && config.globalEnabled && config.customConfig.cosmeticFilteringEnabled) {
            BuiltInFilterLists.cosmeticSelectorsForCategories(activeCategories)
        } else {
            emptyList()
        }
        val cosmeticCssText = if (cosmeticSelectors.isEmpty()) {
            ""
        } else {
            "${cosmeticSelectors.joinToString(", ")} { display: none !important; }"
        }

        return CompiledSnapshot(
            config = config,
            disabledPageHosts = allowHosts,
            documentAllowHosts = documentAllowHosts,
            importantBlocks = RuleBuckets(
                domainMap = impDomain.mapValues { it.value.toTypedArray() },
                tokenIndex = impToken.mapValues { it.value.toTypedArray() },
                fallback = impFallback.toTypedArray()
            ),
            allows = RuleBuckets(
                domainMap = allowDomain.mapValues { it.value.toTypedArray() },
                tokenIndex = allowToken.mapValues { it.value.toTypedArray() },
                fallback = allowFallback.toTypedArray()
            ),
            normalBlocks = RuleBuckets(
                domainMap = normDomain.mapValues { it.value.toTypedArray() },
                tokenIndex = normToken.mapValues { it.value.toTypedArray() },
                fallback = normFallback.toTypedArray()
            ),
            cosmeticSelectors = cosmeticSelectors,
            cosmeticCssText = cosmeticCssText,
            stats = FilterListStats(
                totalLines = totalLines,
                compiledBlockRules = blockCount,
                compiledAllowRules = allowCount,
                duplicateRulesRemoved = duplicateCount,
                domainIndexedRules = domainIndexedCount,
                tokenIndexedRules = tokenIndexedCount,
                fallbackRules = fallbackCount,
                unsupportedCount = unsupportedCount,
                unsupportedByReason = unsupportedByReason,
                activePreset = config.preset,
                enabledCategoriesCount = activeCategories.size,
                enabledSubscriptionsCount = enabledSubsCount,
                cosmeticSelectorCount = cosmeticSelectors.size
            ),
            decisionCache = createLruCache(cacheCapacity)
        )
    }

    private fun findMatchingRule(
        buckets: RuleBuckets,
        request: FilterRequest,
        lowerUrl: String,
        reqHost: String,
        docHost: String,
        isThirdParty: Boolean,
        urlTokens: Set<String>
    ): CompiledNetworkRule? {
        if (buckets.isEmpty) return null

        // 1. O(labels) domain-suffix lookup
        if (buckets.domainMap.isNotEmpty() && reqHost.isNotEmpty()) {
            var startIdx = 0
            val len = reqHost.length
            while (startIdx < len) {
                val suffix = if (startIdx == 0) reqHost else reqHost.substring(startIdx)
                val candidates = buckets.domainMap[suffix]
                if (candidates != null) {
                    for (rule in candidates) {
                        if (matchesOptions(rule, request.resourceType, docHost, isThirdParty)) {
                            return rule
                        }
                    }
                }
                val dot = reqHost.indexOf('.', startIdx)
                if (dot < 0) break
                startIdx = dot + 1
            }
        }

        // 2. Inverted token index lookup
        if (buckets.tokenIndex.isNotEmpty() && urlTokens.isNotEmpty()) {
            for (token in urlTokens) {
                val candidates = buckets.tokenIndex[token] ?: continue
                for (rule in candidates) {
                    if (matchesOptions(rule, request.resourceType, docHost, isThirdParty) &&
                        matchesPattern(rule, request.url, lowerUrl, reqHost)
                    ) {
                        return rule
                    }
                }
            }
        }

        // 3. Fallback bucket (regex, match-case, very short patterns)
        if (buckets.fallback.isNotEmpty()) {
            for (rule in buckets.fallback) {
                if (matchesOptions(rule, request.resourceType, docHost, isThirdParty) &&
                    matchesPattern(rule, request.url, lowerUrl, reqHost)
                ) {
                    return rule
                }
            }
        }

        return null
    }

    private fun matchesOptions(
        rule: CompiledNetworkRule,
        resourceType: ResourceType,
        docHost: String,
        isThirdParty: Boolean
    ): Boolean {
        when (rule.partyConstraint) {
            PartyConstraint.THIRD_PARTY_ONLY -> if (!isThirdParty) return false
            PartyConstraint.FIRST_PARTY_ONLY -> if (isThirdParty) return false
            PartyConstraint.ANY -> Unit
        }

        val typeBit = resourceType.bit
        if (rule.includedTypesMask != 0 && (rule.includedTypesMask and typeBit) == 0) {
            return false
        }
        if (rule.excludedTypesMask != 0 && (rule.excludedTypesMask and typeBit) != 0) {
            return false
        }

        if (rule.excludedDomains.isNotEmpty() && docHost.isNotEmpty() &&
            DomainMatcher.isHostOrParentInSet(docHost, rule.excludedDomains)
        ) {
            return false
        }
        if (rule.includedDomains.isNotEmpty()) {
            if (docHost.isEmpty() || !DomainMatcher.isHostOrParentInSet(docHost, rule.includedDomains)) {
                return false
            }
        }
        return true
    }

    private fun matchesPattern(
        rule: CompiledNetworkRule,
        rawUrl: String,
        lowerUrl: String,
        reqHost: String
    ): Boolean {
        if (rule.isRegex) {
            val regex = rule.regex ?: return false
            val target = if (rule.matchCase) rawUrl else lowerUrl
            return regex.containsMatchIn(target)
        }

        val url = if (rule.matchCase) rawUrl else lowerUrl
        val pat = rule.pattern

        if (!rule.hasWildcardOrSeparator) {
            return when {
                rule.anchorDomain -> matchesDomainAnchor(url, pat, rule.anchorEnd)
                rule.anchorStart && rule.anchorEnd -> url == pat
                rule.anchorStart -> url.startsWith(pat)
                rule.anchorEnd -> url.endsWith(pat)
                else -> url.indexOf(pat) >= 0
            }
        }

        return when {
            rule.anchorDomain -> {
                val authStart = DomainMatcher.authorityStartIndex(url)
                if (matchAtWithAnchor(url, authStart, pat, rule.anchorEnd)) {
                    true
                } else {
                    var search = url.indexOf('.', authStart)
                    val pathLimit = findPathLimit(url, authStart)
                    var matched = false
                    while (search in authStart until pathLimit) {
                        if (matchAtWithAnchor(url, search + 1, pat, rule.anchorEnd)) {
                            matched = true
                            break
                        }
                        search = url.indexOf('.', search + 1)
                    }
                    matched
                }
            }
            rule.anchorStart -> matchAtWithAnchor(url, 0, pat, rule.anchorEnd)
            else -> {
                val firstPartEnd = pat.indexOfFirst { it == '*' || it == '^' }
                val firstLiteral = if (firstPartEnd > 0) pat.substring(0, firstPartEnd) else ""
                if (firstLiteral.isEmpty()) {
                    var i = 0
                    while (i <= url.length) {
                        if (matchAtWithAnchor(url, i, pat, rule.anchorEnd)) return true
                        i++
                    }
                    false
                } else {
                    var pos = url.indexOf(firstLiteral, 0)
                    while (pos >= 0) {
                        if (matchAtWithAnchor(url, pos, pat, rule.anchorEnd)) return true
                        pos = url.indexOf(firstLiteral, pos + 1)
                    }
                    false
                }
            }
        }
    }

    private fun matchesDomainAnchor(url: String, pat: String, anchorEnd: Boolean): Boolean {
        val authStart = DomainMatcher.authorityStartIndex(url)
        val pathLimit = findPathLimit(url, authStart)
        if (matchesAtExact(url, authStart, pat, anchorEnd)) return true
        var dot = url.indexOf('.', authStart)
        while (dot in authStart until pathLimit) {
            if (matchesAtExact(url, dot + 1, pat, anchorEnd)) return true
            dot = url.indexOf('.', dot + 1)
        }
        return false
    }

    private fun matchesAtExact(url: String, start: Int, pat: String, anchorEnd: Boolean): Boolean {
        if (!url.startsWith(pat, start)) return false
        return !anchorEnd || start + pat.length == url.length
    }

    private fun findPathLimit(url: String, authStart: Int): Int {
        for (i in authStart until url.length) {
            val c = url[i]
            if (c == '/' || c == '?' || c == '#') return i
        }
        return url.length
    }

    private fun matchAtWithAnchor(url: String, start: Int, pat: String, anchorEnd: Boolean): Boolean {
        var ui = start
        var pi = 0
        var starPi = -1
        var starUi = -1
        val uLen = url.length
        val pLen = pat.length

        while (pi < pLen) {
            val pc = pat[pi]
            when {
                pc == '*' -> {
                    starPi = ++pi
                    starUi = ui
                }
                pc == '^' -> {
                    if (ui == uLen) {
                        pi++
                    } else if (DomainMatcher.isEasyListSeparator(url[ui])) {
                        ui++
                        pi++
                    } else if (starPi >= 0 && starUi < uLen) {
                        ui = ++starUi
                        pi = starPi
                    } else {
                        return false
                    }
                }
                ui < uLen && url[ui] == pc -> {
                    ui++
                    pi++
                }
                starPi >= 0 && starUi < uLen -> {
                    ui = ++starUi
                    pi = starPi
                }
                else -> return false
            }
        }
        return !anchorEnd || ui == uLen
    }

    private fun extractUrlTokens(lowerUrl: String): Set<String> {
        val tokens = HashSet<String>(16)
        var start = -1
        for (i in 0..lowerUrl.length) {
            val isTokenChar = i < lowerUrl.length && lowerUrl[i].let { (it in 'a'..'z') || (it in '0'..'9') }
            if (isTokenChar) {
                if (start < 0) start = i
            } else if (start >= 0) {
                if (i - start >= 3) {
                    tokens.add(lowerUrl.substring(start, i))
                }
                start = -1
            }
        }
        return tokens
    }

    companion object {
        private const val SYNC_COMPILE_THRESHOLD = 32
        const val DEFAULT_CACHE_CAPACITY = 1024

        // Preserved alias for Phase 1 callers/tests
        val BUILTIN_DEFAULT_RULES: List<String> =
            BuiltInFilterLists.INTRUSIVE_ADS_RULES + BuiltInFilterLists.BASIC_TRACKERS_RULES

        private val ESSENTIAL_AUTH_AND_PAYMENT_HOSTS: Set<String> = setOf(
            "accounts.google.com",
            "login.microsoftonline.com",
            "login.live.com",
            "appleid.apple.com",
            "challenges.cloudflare.com",
            "js.stripe.com",
            "m.stripe.com",
            "checkout.stripe.com",
            "checkout.razorpay.com",
            "api.razorpay.com"
        )

        private val ESSENTIAL_AUTH_AND_PAYMENT_ROOTS: Set<String> = setOf(
            "stripe.com",
            "razorpay.com",
            "paypal.com",
            "adyen.com",
            "cashfree.com",
            "paytm.in",
            "auth0.com",
            "okta.com",
            "hcaptcha.com",
            "recaptcha.net"
        )

        private val ESSENTIAL_FLOW_PATH_MARKERS: Array<String> = arrayOf(
            "/oauth/",
            "/oauth2/",
            "/openid/",
            "/saml/",
            "/sso/",
            "/3ds",
            "/acs/"
        )

        private fun createLruCache(capacity: Int): MutableMap<String, FilterMatchResult> {
            if (capacity <= 0) return HashMap(0)
            return Collections.synchronizedMap(
                object : LinkedHashMap<String, FilterMatchResult>(minOf(capacity, 64), 0.75f, true) {
                    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FilterMatchResult>?): Boolean {
                        return size > capacity
                    }
                }
            )
        }
    }
}
