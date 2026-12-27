package app.breeze.browser.browser.adblock

/**
 * Built-in categorized EasyList / EasyPrivacy-compatible network rules and safe CSS cosmetic
 * selectors for Breeze's four protection presets.
 *
 * IMPORTANT COMPATIBILITY DESIGN:
 * - We NEVER permanently allowlist entire government or banking domains.
 * - Compatibility on portals, banking, government, auth, and e-commerce sites comes from
 *   conservative rule scoping in NORMAL, surgical `$third-party` constraints in MEDIUM, and
 *   isolating nuisance/strict rules to AGGRESSIVE.
 */
object BuiltInFilterLists {

    val INTRUSIVE_ADS_RULES: List<String> = listOf(
        "||doubleclick.net^",
        "||googlesyndication.com^",
        "||googleadservices.com^",
        "||googletagservices.com^",
        "||adservice.google.com^",
        "||pagead2.googlesyndication.com^",
        "||securepubads.g.doubleclick.net^",
        "||tpc.googlesyndication.com^",
        "/pagead/js/adsbygoogle.js\$script",
        "/pagead/lvz?\$third-party",
        "||ads.pubmatic.com^",
        "||adnxs.com^",
        "||rubiconproject.com^",
        "||criteo.com^",
        "||criteo.net^",
        "||outbrain.com^",
        "||widgets.outbrain.com^\$third-party",
        "||taboola.com^",
        "||cdn.taboola.com^\$third-party",
        "||advertising.com^",
        "||pixel.advertising.com^\$third-party",
        "||adform.net^",
        "||moatads.com^",
        "||amazon-adsystem.com^",
        "||media.net^",
        "||popads.net^",
        "||popcash.net^",
        "||propellerads.com^",
        "||mgid.com^",
        "||revcontent.com^",
        "||zedo.com^",
        "||exoclick.com^",
        "||exosrv.com^",
        "||juicyads.com^",
        "||trafficjunky.net^",
        "||trafficstars.com^",
        "||adsterra.com^",
        "||highperformanceformat.com^",
        "||profitablegatecpm.com^",
        "||effectivegatecpm.com^",
        "||hilltopads.net^",
        "||clickadu.com^",
        "||ad-maven.com^",
        "||admaven.com^",
        "||monetag.com^",
        "||a-ads.com^",
        "||galaksion.com^",
        "||richads.com^",
        "||bidvertiser.com^",
        "||infolinks.com^",
        "||adpushup.com^",
        "||andbeyond.media^",
        "||colombiaonline.com^",
        "||jioads.akamaized.net^",
        "||clmbtech.com^",
        "||adroll.com^"
    )

    val BASIC_TRACKERS_RULES: List<String> = listOf(
        "||google-analytics.com^",
        "||googletagmanager.com^\$third-party",
        "||scorecardresearch.com^",
        "||sb.scorecardresearch.com^\$third-party",
        "||quantserve.com^",
        "||bat.bing.com^",
        "||an.facebook.com^",
        "||tr.snapchat.com^",
        "||analytics.tiktok.com^\$third-party",
        "||ads-twitter.com^\$third-party",
        "||connect.facebook.net/signals/\$script,third-party"
    )

    val EXPANDED_AD_NETWORKS_RULES: List<String> = listOf(
        "||casalemedia.com^\$third-party",
        "||openx.net^\$third-party",
        "||yieldmo.com^\$third-party",
        "||sharethrough.com^\$third-party",
        "||smartadserver.com^\$third-party",
        "||3lift.com^\$third-party",
        "||teads.tv^\$third-party",
        "||spotxchange.com^\$third-party",
        "||bidswitch.net^\$third-party",
        "||lijit.com^\$third-party",
        "||sovrn.com^\$third-party",
        "||gumgum.com^\$third-party",
        "||kargo.com^\$third-party",
        "||indexww.com^\$third-party",
        "||adsrvr.org^\$third-party",
        "||zemanta.com^\$third-party",
        "||adroll.com^\$third-party",
        "||adcolony.com^\$third-party",
        "||applovin.com^\$third-party",
        "||unityads.unity3d.com^\$third-party",
        "||vungle.com^\$third-party",
        "||inmobi.com^\$third-party",
        "/gtag/js?id=AW-\$script,third-party"
    )

    val THIRD_PARTY_TRACKERS_RULES: List<String> = listOf(
        "||hotjar.com^\$third-party",
        "||mixpanel.com^\$third-party",
        "||segment.io^\$third-party",
        "||cdn.segment.com^\$third-party",
        "||amplitude.com^\$third-party",
        "||clarity.ms^\$third-party",
        "||mouseflow.com^\$third-party",
        "||crazyegg.com^\$third-party",
        "||fullstory.com^\$third-party",
        "||heapanalytics.com^\$third-party",
        "||omtrdc.net^\$third-party",
        "||demdex.net^\$third-party",
        "||krxd.net^\$third-party",
        "||bluekai.com^\$third-party",
        "||rlcdn.com^\$third-party",
        "||adsafeprotected.com^\$third-party",
        "||doubleverify.com^\$third-party",
        "||chartbeat.com^\$third-party",
        "||parsely.com^\$third-party",
        "||branch.io^\$third-party,xmlhttprequest,script",
        "||appsflyer.com^\$third-party,xmlhttprequest,script",
        "||adjust.com^\$third-party,xmlhttprequest,script"
    )

    val SOCIAL_TRACKERS_RULES: List<String> = listOf(
        "||connect.facebook.net/*/fbevents.js\$script,third-party",
        "||facebook.com/tr/\$image,ping,xmlhttprequest,third-party",
        "||analytics.twitter.com^\$third-party",
        "||static.ads-twitter.com^\$third-party",
        "||px.ads.linkedin.com^\$third-party",
        "||snap.licdn.com/li.lms-analytics/\$script,third-party",
        "||ct.pinterest.com^\$third-party",
        "||alb.reddit.com^\$third-party",
        "||events.reddit.com^\$third-party"
    )

    val ANNOYANCES_RULES: List<String> = listOf(
        "||cdn.onesignal.com^\$third-party",
        "||onesignal.com/sdks/\$script,third-party",
        "||pushcrew.com^\$third-party",
        "||pushengage.com^\$third-party",
        "||izooto.com^\$third-party",
        "||widget.intercom.io^\$third-party,script",
        "||js.driftt.com^\$third-party,script",
        "||embed.tawk.to^\$third-party,script",
        "||cdn.cookielaw.org^\$third-party",
        "||consent.cookiebot.com^\$third-party",
        "||consent.trustarc.com^\$third-party",
        "||optanon.blob.core.windows.net^\$third-party",
        "||sumome.com^\$third-party",
        "||privy.com^\$third-party"
    )

    val STRICT_THIRD_PARTY_RULES: List<String> = listOf(
        "||doubleclick.net^\$important",
        "||popads.net^\$important",
        "||popcash.net^\$important",
        "||propellerads.com^\$important",
        "/prebid*.js\$script,third-party",
        "/vast*.xml\$xmlhttprequest,third-party",
        "/adserver/*\$third-party",
        "/adbanner/*\$image,subdocument,third-party",
        "/banner_ad*\$image,subdocument,third-party",
        "/sponsored-content*\$script,xmlhttprequest,subdocument,third-party",
        "/telemetry/*\$ping,xmlhttprequest,third-party",
        "/beacon/*\$ping,image,xmlhttprequest,third-party",
        "/collect?v=\$ping,image,xmlhttprequest,third-party",
        "||telemetry.*^\$third-party,script,xmlhttprequest,ping",
        "||metrics.*^\$third-party,script,xmlhttprequest,ping",
        "||tracking.*^\$third-party,script,xmlhttprequest,ping,image",
        "||adsystem.*^\$third-party"
    )

    val HIGH_CONFIDENCE_POPUNDER_REDIRECT_HOSTS: Set<String> = setOf(
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "doubleclick.net",
        "googleadservices.com",
        "adsterra.com",
        "highperformanceformat.com",
        "profitablegatecpm.com",
        "effectivegatecpm.com",
        "hilltopads.net",
        "clickadu.com",
        "ad-maven.com",
        "admaven.com",
        "monetag.com",
        "exoclick.com",
        "exosrv.com",
        "juicyads.com",
        "trafficjunky.net",
        "trafficstars.com",
        "galaksion.com",
        "richads.com",
        "onclickads.net",
        "onclkds.com",
        "dolohen.com",
        "whoursie.com",
        "go.oclasrv.com",
        "syndication.realsrv.com",
        "a.magsrv.com",
        "pl234.top",
        "shrinkme.io",
        "ouo.io",
        "bc.vc",
        "adf.ly"
    )

    /**
     * Compatible CSS hiding selectors (used by MEDIUM and CUSTOM when cosmetic_compatible is enabled).
     * Carefully scoped to dedicated ad container classes/attributes to minimize false positives.
     */
    val COSMETIC_COMPATIBLE_SELECTORS: List<String> = listOf(
        "ins.adsbygoogle",
        ".adsbygoogle",
        "[id^=\"google_ads_iframe\"]",
        "[id^=\"div-gpt-ad\"]",
        "[data-ad-slot]",
        "[data-google-query-id]",
        "#taboola-below-article-thumbnails",
        ".trc_rbox_outer",
        ".OUTBRAIN",
        "[data-widget-host=\"habitat\"]",
        ".mgbox"
    )

    /**
     * Extended CSS hiding selectors (used by AGGRESSIVE and CUSTOM when cosmetic_advanced is enabled).
     * Targets promotional banners, sticky footer ads, sponsored widgets, and consent/newsletter nags.
     */
    val COSMETIC_ADVANCED_SELECTORS: List<String> = listOf(
        "[aria-label=\"Advertisement\"]",
        "[data-testid=\"ad-slot\"]",
        "[class*=\"sponsored-card\"]",
        "[class*=\"sponsored-content\"]",
        ".ad-sticky-footer",
        ".sticky-ad-banner",
        ".promo-interstitial",
        ".newsletter-popup-overlay",
        "#onetrust-banner-sdk",
        ".qc-cmp2-container"
    )

    fun networkRulesForCategory(category: AdBlockSubscriptionCategory): List<String> = when (category) {
        AdBlockSubscriptionCategory.INTRUSIVE_ADS -> INTRUSIVE_ADS_RULES
        AdBlockSubscriptionCategory.BASIC_TRACKERS -> BASIC_TRACKERS_RULES
        AdBlockSubscriptionCategory.EXPANDED_AD_NETWORKS -> EXPANDED_AD_NETWORKS_RULES
        AdBlockSubscriptionCategory.THIRD_PARTY_TRACKERS -> THIRD_PARTY_TRACKERS_RULES
        AdBlockSubscriptionCategory.SOCIAL_TRACKERS -> SOCIAL_TRACKERS_RULES
        AdBlockSubscriptionCategory.ANNOYANCES -> ANNOYANCES_RULES
        AdBlockSubscriptionCategory.STRICT_THIRD_PARTY_ASSETS -> STRICT_THIRD_PARTY_RULES
        AdBlockSubscriptionCategory.COSMETIC_COMPATIBLE,
        AdBlockSubscriptionCategory.COSMETIC_ADVANCED -> emptyList()
    }

    fun cosmeticSelectorsForCategories(categories: Set<AdBlockSubscriptionCategory>): List<String> {
        val result = ArrayList<String>()
        if (AdBlockSubscriptionCategory.COSMETIC_COMPATIBLE in categories) {
            result.addAll(COSMETIC_COMPATIBLE_SELECTORS)
        }
        if (AdBlockSubscriptionCategory.COSMETIC_ADVANCED in categories) {
            result.addAll(COSMETIC_ADVANCED_SELECTORS)
        }
        return result
    }
}
