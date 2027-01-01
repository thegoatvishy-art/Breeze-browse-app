package app.breeze.browser.browser.adblock

/**
 * Pure Kotlin models and engine contract for Breeze's network & cosmetic ad-blocking core.
 * Zero Android framework imports so this layer remains testable on plain JVM and
 * easily swappable for another browser engine or native filtering backend.
 */

enum class AdBlockPreset(
    val title: String,
    val shortDescription: String,
    val breakageRiskNote: String? = null
) {
    NORMAL(
        title = "Normal",
        shortDescription = "Compatibility-first: blocks intrusive ads, malicious ad domains & basic trackers while preserving portals, banking & site scripts."
    ),
    MEDIUM(
        title = "Medium",
        shortDescription = "All Normal protections plus stronger ad networks, expanded third-party trackers & compatible cosmetic element hiding."
    ),
    AGGRESSIVE(
        title = "Aggressive",
        shortDescription = "Strict ad, tracker & third-party nuisance filtering with advanced cosmetic hiding.",
        breakageRiskNote = "Increased website breakage risk: strict third-party tracker, nuisance, and advanced cosmetic rules may hide consent dialogs, embeds, chat widgets, or dynamic page sections. Use Normal or add a per-site exception if a page breaks."
    ),
    CUSTOM(
        title = "Custom",
        shortDescription = "Full control over filter subscriptions, protection categories, cosmetic hiding, tracking-parameter cleaning, allowlist/blocklist rules & per-site exceptions."
    )
}

enum class AdBlockSubscriptionCategory(
    val id: String,
    val title: String,
    val description: String,
    val isCosmetic: Boolean = false,
    val isTrackerBucket: Boolean = false
) {
    INTRUSIVE_ADS(
        id = "intrusive_ads",
        title = "Intrusive & Malicious Ads",
        description = "Common ad networks, popunder domains & malicious ad scripts",
        isTrackerBucket = false
    ),
    BASIC_TRACKERS(
        id = "basic_trackers",
        title = "Basic Trackers",
        description = "High-confidence analytics beacons & conversion pixels",
        isTrackerBucket = true
    ),
    EXPANDED_AD_NETWORKS(
        id = "expanded_ad_networks",
        title = "Expanded Ad Networks",
        description = "Programmatic SSPs, native ad widgets & video ad tags",
        isTrackerBucket = false
    ),
    THIRD_PARTY_TRACKERS(
        id = "third_party_trackers",
        title = "Third-Party Trackers",
        description = "Session replay, heatmaps, cross-site profiling & telemetry",
        isTrackerBucket = true
    ),
    SOCIAL_TRACKERS(
        id = "social_trackers",
        title = "Social Trackers",
        description = "Third-party social pixels, share beacons & tracking embeds",
        isTrackerBucket = true
    ),
    ANNOYANCES(
        id = "annoyances",
        title = "Nuisances & Popups",
        description = "Push-notification prompts, promo overlays & chat widgets",
        isTrackerBucket = false
    ),
    STRICT_THIRD_PARTY_ASSETS(
        id = "strict_third_party",
        title = "Strict Third-Party Filtering",
        description = "Strict third-party ad/telemetry path rules (higher breakage risk)",
        isTrackerBucket = true
    ),
    COSMETIC_COMPATIBLE(
        id = "cosmetic_compatible",
        title = "Compatible Cosmetic Hiding",
        description = "Hide collapsed ad containers cleanly without breaking page layout",
        isCosmetic = true
    ),
    COSMETIC_ADVANCED(
        id = "cosmetic_advanced",
        title = "Advanced Cosmetic Hiding",
        description = "Hide sponsored cards, sticky promo bars & cookie/newsletter overlays",
        isCosmetic = true
    );

    companion object {
        fun categoriesForPreset(preset: AdBlockPreset): Set<AdBlockSubscriptionCategory> = when (preset) {
            AdBlockPreset.NORMAL -> setOf(
                INTRUSIVE_ADS,
                BASIC_TRACKERS
            )
            AdBlockPreset.MEDIUM -> setOf(
                INTRUSIVE_ADS,
                BASIC_TRACKERS,
                EXPANDED_AD_NETWORKS,
                THIRD_PARTY_TRACKERS,
                SOCIAL_TRACKERS,
                COSMETIC_COMPATIBLE
            )
            AdBlockPreset.AGGRESSIVE -> entries.toSet()
            AdBlockPreset.CUSTOM -> defaultCustomCategories()
        }

        fun defaultCustomCategories(): Set<AdBlockSubscriptionCategory> = setOf(
            INTRUSIVE_ADS,
            BASIC_TRACKERS,
            EXPANDED_AD_NETWORKS,
            THIRD_PARTY_TRACKERS,
            SOCIAL_TRACKERS,
            COSMETIC_COMPATIBLE
        )
    }
}

enum class RuleTrafficClass {
    AD,
    TRACKER,
    CUSTOM
}

data class AdBlockSubscriptionSource(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val rulesText: String = "",
    val url: String = "",
    val isBuiltIn: Boolean = false,
    val regionLabel: String = "Custom",
    val lastUpdatedMs: Long = 0L,
    val previousUpdatedMs: Long = 0L,
    val validRuleCount: Int = 0,
    val unsupportedRuleCount: Int = 0,
    val duplicateRemovedCount: Int = 0,
    val lastError: String? = null,
    val hasRollbackSnapshot: Boolean = false
) {
    val isRemote: Boolean get() = url.isNotBlank()

    fun ruleLines(): List<String> = rulesText
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toList()
}

data class AdBlockCustomConfig(
    val enabledCategories: Set<AdBlockSubscriptionCategory> = AdBlockSubscriptionCategory.defaultCustomCategories(),
    val allowlistRules: List<String> = emptyList(),
    val blocklistRules: List<String> = emptyList(),
    val customSubscriptions: List<AdBlockSubscriptionSource> = emptyList(),
    val cosmeticFilteringEnabled: Boolean = true,
    val trackingParamCleaningEnabled: Boolean = true,
    val shortenerUnwrapEnabled: Boolean = true,
    val antiAdblockDetectionEnabled: Boolean = true,
    val redirectPopupAlertEnabled: Boolean = true,
    val autoUpdateSubscriptions: Boolean = true,
    val lastAutoUpdateCheckMs: Long = 0L
)

data class AdBlockConfiguration(
    val globalEnabled: Boolean = true,
    val preset: AdBlockPreset = AdBlockPreset.NORMAL,
    val customConfig: AdBlockCustomConfig = AdBlockCustomConfig(),
    val legacyCustomDomains: List<String> = emptyList(),
    val disabledPageHosts: Set<String> = emptySet(),
    val temporaryDisabledHosts: Set<String> = emptySet(),
    val cachedRemoteSubscriptionRules: Map<String, List<String>> = emptyMap(),
    val remoteSubscriptions: List<AdBlockSubscriptionSource> = emptyList(),
    val initialBlockedCount: Long? = null
) {
    fun effectiveCategories(): Set<AdBlockSubscriptionCategory> {
        val base = when (preset) {
            AdBlockPreset.CUSTOM -> customConfig.enabledCategories
            else -> AdBlockSubscriptionCategory.categoriesForPreset(preset)
        }
        return if (!customConfig.cosmeticFilteringEnabled) {
            base.filterNot { it.isCosmetic }.toSet()
        } else {
            base
        }
    }

    fun effectiveDisabledHosts(): Set<String> {
        if (temporaryDisabledHosts.isEmpty()) return disabledPageHosts
        if (disabledPageHosts.isEmpty()) return temporaryDisabledHosts
        return HashSet<String>(disabledPageHosts.size + temporaryDisabledHosts.size).apply {
            addAll(disabledPageHosts)
            addAll(temporaryDisabledHosts)
        }
    }
}

enum class ResourceType(val bit: Int) {
    OTHER(1 shl 0),
    SCRIPT(1 shl 1),
    IMAGE(1 shl 2),
    STYLESHEET(1 shl 3),
    OBJECT(1 shl 4),
    XMLHTTPREQUEST(1 shl 5),
    SUBDOCUMENT(1 shl 6),
    PING(1 shl 7),
    MEDIA(1 shl 8),
    FONT(1 shl 9),
    WEBSOCKET(1 shl 10),
    DOCUMENT(1 shl 11),
    UNKNOWN(1 shl 12);

    companion object {
        const val ALL_MASK: Int = (1 shl 13) - 1
    }
}

enum class FilterAction {
    BLOCK,
    ALLOW
}

enum class PartyConstraint {
    ANY,
    THIRD_PARTY_ONLY,
    FIRST_PARTY_ONLY
}

enum class UnsupportedRuleReason {
    COMMENT_OR_METADATA,
    COSMETIC_HIDING,
    COSMETIC_EXCEPTION,
    EXTENDED_CSS,
    SCRIPTLET_INJECTION,
    HTML_FILTERING,
    HEADER_MODIFICATION,
    UNSUPPORTED_OPTION,
    INVALID_REGEX,
    INVALID_SYNTAX
}

data class FilterRequest(
    val url: String,
    val host: String,
    val registrableDomain: String,
    val documentHost: String,
    val documentRegistrableDomain: String,
    val resourceType: ResourceType,
    val isThirdParty: Boolean,
    val isMainFrame: Boolean = false,
    val isRedirect: Boolean = false,
    val isServiceWorker: Boolean = false,
    val isDownloadCandidate: Boolean = false
)

/**
 * Immutable compiled network rule representation.
 * Pre-lowercased (unless [matchCase]) to eliminate allocations during matching.
 */
data class CompiledNetworkRule(
    val rawRule: String,
    val action: FilterAction,
    val important: Boolean = false,
    val matchCase: Boolean = false,
    val isDocumentAllow: Boolean = false,
    val isRegex: Boolean = false,
    val regex: Regex? = null,
    val domainOnly: String? = null,
    val pattern: String = "",
    val anchorDomain: Boolean = false,
    val anchorStart: Boolean = false,
    val anchorEnd: Boolean = false,
    val hasWildcardOrSeparator: Boolean = false,
    val partyConstraint: PartyConstraint = PartyConstraint.ANY,
    val includedTypesMask: Int = 0,
    val excludedTypesMask: Int = 0,
    val includedDomains: Set<String> = emptySet(),
    val excludedDomains: Set<String> = emptySet(),
    val indexToken: String? = null,
    val isUserRule: Boolean = false,
    val trafficClass: RuleTrafficClass = RuleTrafficClass.AD
)

sealed class ParsedRuleResult {
    data class Supported(val rule: CompiledNetworkRule) : ParsedRuleResult()
    data class Unsupported(
        val rawRule: String,
        val reason: UnsupportedRuleReason,
        val detail: String = ""
    ) : ParsedRuleResult()
}

data class FilterMatchResult(
    val blocked: Boolean,
    val action: FilterAction?,
    val matchedRule: String? = null,
    val reason: String = "no_match",
    val fromCache: Boolean = false,
    val trafficClass: RuleTrafficClass = RuleTrafficClass.AD
)

data class FilterListStats(
    val totalLines: Int = 0,
    val compiledBlockRules: Int = 0,
    val compiledAllowRules: Int = 0,
    val duplicateRulesRemoved: Int = 0,
    val domainIndexedRules: Int = 0,
    val tokenIndexedRules: Int = 0,
    val fallbackRules: Int = 0,
    val unsupportedCount: Int = 0,
    val unsupportedByReason: Map<UnsupportedRuleReason, Int> = emptyMap(),
    val cacheHits: Long = 0L,
    val cacheMisses: Long = 0L,
    val activePreset: AdBlockPreset = AdBlockPreset.NORMAL,
    val enabledCategoriesCount: Int = 0,
    val enabledSubscriptionsCount: Int = 0,
    val cosmeticSelectorCount: Int = 0,
    val adsBlockedCount: Long = 0L,
    val trackersBlockedCount: Long = 0L,
    val mainFrameEvaluated: Long = 0L,
    val serviceWorkerInspected: Long = 0L,
    val serviceWorkerBlocked: Long = 0L,
    val trackingParamsCleaned: Long = 0L,
    val shortenersUnwrapped: Long = 0L,
    val antiAdblockDetected: Long = 0L
)

data class SiteBlockCounts(
    val adsBlocked: Long = 0L,
    val trackersBlocked: Long = 0L
) {
    val totalBlocked: Long get() = adsBlocked + trackersBlocked
}

data class AdBlockBlockedEvent(
    val domain: String,
    val trafficClass: RuleTrafficClass,
    val timestampMs: Long
)

data class AdBlockDomainStat(
    val domain: String,
    val count: Long,
    val trafficClass: RuleTrafficClass
)

/**
 * Engine interface decoupling filtering logic from Android WebView.
 * Another browser engine or native filtering core can implement this contract without changing callers.
 */
interface AdBlockEngine {
    fun updateSnapshot(
        globalEnabled: Boolean,
        rules: List<String>,
        disabledPageHosts: Set<String>,
        initialBlockedCount: Long? = null
    )

    fun updateSnapshotAsync(
        globalEnabled: Boolean,
        rules: Collection<String>,
        disabledPageHosts: Collection<String>,
        initialBlockedCount: Long? = null
    )

    fun updateConfiguration(config: AdBlockConfiguration)
    fun updateConfigurationAsync(config: AdBlockConfiguration)
    fun currentConfiguration(): AdBlockConfiguration
    fun currentPreset(): AdBlockPreset

    fun evaluate(request: FilterRequest): FilterMatchResult
    fun evaluateMainFrame(request: FilterRequest): FilterMatchResult
    fun evaluateServiceWorker(request: FilterRequest): FilterMatchResult

    fun shouldBlock(request: FilterRequest): Boolean = evaluate(request).blocked
    fun cosmeticSelectorsForHost(host: String): List<String>
    fun cosmeticCssForHost(host: String): String
    fun isEssentialAuthOrPaymentRequest(request: FilterRequest): Boolean

    fun recordTrackingParamsCleaned(count: Int)
    fun recordShortenerUnwrapped()
    fun recordAntiAdblockDetected()
    fun resetVerifiedStats()

    fun blockedCount(): Long
    fun stats(): FilterListStats
    fun siteBlockCountsForHost(host: String): SiteBlockCounts = SiteBlockCounts()
    fun recentBlockedEvents(limit: Int = 25): List<AdBlockBlockedEvent> = emptyList()
    fun topBlockedDomains(limit: Int = 10): List<AdBlockDomainStat> = emptyList()
    fun normalizeFilterDomain(line: String): String?
}
