package app.breeze.browser.browser

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Low-RAM, allocation-light Kotlin filter-list Ad Blocker.
 * - Uses immutable HashSet snapshots swapped via @Volatile for lock-free reads inside
 *   `WebViewClient.shouldInterceptRequest`.
 * - Walks domain suffixes with `indexOf('.')` (zero regex on the hot path).
 * - Parses large filter lists off the main thread on a single daemon worker.
 * - Preserves per-site allowlist behavior (`disabledPageHosts`).
 */
object AdBlocker {

    private val EMPTY_BYTES = ByteArray(0)
    private val EMPTY_HASH_SET: HashSet<String> = HashSet(0)
    private const val SYNC_PARSE_THRESHOLD = 32

    private val parserExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "breeze-adblock-parser").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
    }

    val BUILTIN_BLOCKED_DOMAINS: HashSet<String> = hashSetOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "googletagservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "ads.pubmatic.com",
        "adnxs.com",
        "rubiconproject.com",
        "criteo.com",
        "criteo.net",
        "outbrain.com",
        "taboola.com",
        "scorecardresearch.com",
        "quantserve.com",
        "advertising.com",
        "adform.net",
        "moatads.com",
        "amazon-adsystem.com",
        "media.net",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "mgid.com",
        "revcontent.com",
        "zedo.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "amplitude.com",
        "bat.bing.com",
        "an.facebook.com",
        "tr.snapchat.com"
    )

    private class Snapshot(
        val globalEnabled: Boolean = true,
        val customDomains: HashSet<String> = EMPTY_HASH_SET,
        val disabledPageHosts: HashSet<String> = EMPTY_HASH_SET
    )

    @Volatile
    private var snapshot = Snapshot()

    private val snapshotGeneration = AtomicLong(0L)
    private val sessionBlockedCount = AtomicLong(0L)

    fun updateSnapshot(
        globalEnabled: Boolean,
        customDomains: List<String>,
        disabledPageHosts: Set<String>,
        initialCount: Long? = null
    ) {
        if (initialCount != null) {
            sessionBlockedCount.set(initialCount.coerceAtLeast(0L))
        }
        val gen = snapshotGeneration.incrementAndGet()
        if (customDomains.size <= SYNC_PARSE_THRESHOLD && disabledPageHosts.size <= SYNC_PARSE_THRESHOLD) {
            val next = buildSnapshot(globalEnabled, customDomains, disabledPageHosts)
            if (gen == snapshotGeneration.get()) {
                snapshot = next
            }
        } else {
            val domainsCopy = ArrayList(customDomains)
            val allowlistCopy = ArrayList(disabledPageHosts)
            parserExecutor.execute {
                val next = buildSnapshot(globalEnabled, domainsCopy, allowlistCopy)
                if (gen == snapshotGeneration.get()) {
                    snapshot = next
                }
            }
        }
    }

    /**
     * Always parses filter rules and allowlist entries off the main thread.
     */
    fun updateSnapshotAsync(
        globalEnabled: Boolean,
        customDomains: Collection<String>,
        disabledPageHosts: Collection<String>,
        initialCount: Long? = null
    ) {
        if (initialCount != null) {
            sessionBlockedCount.set(initialCount.coerceAtLeast(0L))
        }
        val gen = snapshotGeneration.incrementAndGet()
        val domainsCopy = ArrayList(customDomains)
        val allowlistCopy = ArrayList(disabledPageHosts)
        parserExecutor.execute {
            val next = buildSnapshot(globalEnabled, domainsCopy, allowlistCopy)
            if (gen == snapshotGeneration.get()) {
                snapshot = next
            }
        }
    }

    private fun buildSnapshot(
        globalEnabled: Boolean,
        customDomains: Collection<String>,
        disabledPageHosts: Collection<String>
    ): Snapshot {
        val customSet = if (customDomains.isEmpty()) {
            EMPTY_HASH_SET
        } else {
            HashSet<String>(maxOf(4, (customDomains.size * 4) / 3 + 1)).also { set ->
                for (raw in customDomains) {
                    val norm = normalizeFilterDomain(raw)
                    if (norm != null) set.add(norm)
                }
            }
        }
        val allowSet = if (disabledPageHosts.isEmpty()) {
            EMPTY_HASH_SET
        } else {
            HashSet<String>(maxOf(4, (disabledPageHosts.size * 4) / 3 + 1)).also { set ->
                for (raw in disabledPageHosts) {
                    val norm = canonicalHostFast(raw)
                    if (norm.isNotEmpty()) set.add(norm)
                }
            }
        }
        return Snapshot(
            globalEnabled = globalEnabled,
            customDomains = customSet,
            disabledPageHosts = allowSet
        )
    }

    fun blockedCount(): Long = sessionBlockedCount.get()

    /**
     * Zero-regex domain normalizer supporting plain hosts, hosts-file lines, and `||domain^` syntax.
     */
    fun normalizeFilterDomain(line: String): String? {
        var start = 0
        var end = line.length
        while (start < end && line[start] <= ' ') start++
        while (end > start && line[end - 1] <= ' ') end--
        if (start >= end) return null

        val first = line[start]
        if (first == '!' || first == '#' || first == '[') return null

        var s = line.substring(start, end)
        if (s.startsWith("0.0.0.0")) {
            val after = s.removePrefix("0.0.0.0").trimStart()
            if (after.length < s.length - 7) s = after
        } else if (s.startsWith("127.0.0.1")) {
            val after = s.removePrefix("127.0.0.1").trimStart()
            if (after.length < s.length - 9) s = after
        } else if (s.startsWith("||")) {
            s = s.substring(2)
        }

        // Trim at first delimiter: '^', '/', or '$'
        var cut = s.length
        for (i in s.indices) {
            val c = s[i]
            if (c == '^' || c == '/' || c == '$') {
                cut = i
                break
            }
        }
        if (cut < s.length) s = s.substring(0, cut)
        s = canonicalHostFast(s.trim())
        if (s.isEmpty() || !s.contains('.') || s.contains(' ') || s.contains('*')) return null
        return s
    }

    fun shouldBlock(requestUri: Uri, pageHost: String): Boolean {
        val snap = snapshot
        if (!snap.globalEnabled) return false

        val allowlist = snap.disabledPageHosts
        if (allowlist.isNotEmpty() && pageHost.isNotEmpty()) {
            val normalizedPageHost = canonicalHostFast(pageHost)
            if (normalizedPageHost.isNotEmpty() && isDomainOrParentInSet(normalizedPageHost, allowlist)) {
                return false
            }
        }

        val rawReqHost = requestUri.host ?: return false
        if (rawReqHost.isEmpty()) return false
        val reqHost = canonicalHostFast(rawReqHost)
        if (reqHost.isEmpty()) return false

        val custom = snap.customDomains
        var startIdx = 0
        val len = reqHost.length
        while (startIdx < len) {
            val candidate = if (startIdx == 0) reqHost else reqHost.substring(startIdx)
            if (BUILTIN_BLOCKED_DOMAINS.contains(candidate) ||
                (custom.isNotEmpty() && custom.contains(candidate))
            ) {
                sessionBlockedCount.incrementAndGet()
                return true
            }
            val dot = reqHost.indexOf('.', startIdx)
            if (dot < 0) break
            startIdx = dot + 1
        }
        return false
    }

    private fun isDomainOrParentInSet(host: String, set: HashSet<String>): Boolean {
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

    private fun canonicalHostFast(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        var needsLower = false
        for (i in trimmed.indices) {
            val c = trimmed[i]
            if (c in 'A'..'Z') {
                needsLower = true
                break
            }
        }
        val lower = if (needsLower) trimmed.lowercase(Locale.ROOT) else trimmed
        return if (lower.startsWith("www.") && lower.length > 4) lower.substring(4) else lower
    }

    fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(EMPTY_BYTES))
    }
}
