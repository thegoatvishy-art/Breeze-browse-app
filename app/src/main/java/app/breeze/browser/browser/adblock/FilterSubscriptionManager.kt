package app.breeze.browser.browser.adblock

import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Pure Kotlin + java.io / HttpURLConnection filter subscription validator, deduplicator,
 * file-snapshot cache, and rollback manager.
 *
 * Design guarantees:
 * - Zero SharedPreferences bloat: large rule lists live on app-private files (`adblock_cache/`).
 * - Atomic snapshot rotation: a valid update rotates `<id>.txt` -> `<id>.bak.txt` before writing
 *   the new validated list, enabling deterministic rollback on bad updates or user request.
 * - Strict validation: rejects HTML error pages, empty payloads, and oversized (> 12 MB / 120k lines)
 *   downloads to protect low-RAM Android devices.
 */
object FilterSubscriptionManager {

    const val AUTO_UPDATE_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L // 24 hours
    const val MAX_SUBSCRIPTION_BYTES: Int = 12 * 1024 * 1024 // 12 MB cap
    const val MAX_RULES_PER_SUBSCRIPTION: Int = 120_000

    fun defaultBuiltInSubscriptions(): List<AdBlockSubscriptionSource> = listOf(
        AdBlockSubscriptionSource(
            id = "builtin_easylist",
            name = "EasyList",
            enabled = true,
            url = "https://easylist.to/easylist/easylist.txt",
            isBuiltIn = true,
            regionLabel = "Global · English Ads"
        ),
        AdBlockSubscriptionSource(
            id = "builtin_adguard_base",
            name = "AdGuard Base Filter",
            enabled = true,
            url = "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt",
            isBuiltIn = true,
            regionLabel = "Global · Strong Base"
        ),
        AdBlockSubscriptionSource(
            id = "builtin_easyprivacy",
            name = "EasyPrivacy",
            enabled = true,
            url = "https://easylist.to/easylist/easyprivacy.txt",
            isBuiltIn = true,
            regionLabel = "Global · Trackers"
        ),
        AdBlockSubscriptionSource(
            id = "builtin_ublock_filters",
            name = "uBlock Filters",
            enabled = true,
            url = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt",
            isBuiltIn = true,
            regionLabel = "Global · Core Rules"
        ),
        AdBlockSubscriptionSource(
            id = "builtin_fanboy_annoyance",
            name = "Fanboy's Annoyance List",
            enabled = true,
            url = "https://easylist.to/easylist/fanboy-annoyance.txt",
            isBuiltIn = true,
            regionLabel = "Global · Popups & Nags"
        ),
        AdBlockSubscriptionSource(
            id = "builtin_fanboy_social",
            name = "Fanboy's Social Blocking",
            enabled = true,
            url = "https://easylist.to/easylist/fanboy-social.txt",
            isBuiltIn = true,
            regionLabel = "Global · Social Widgets"
        ),
        AdBlockSubscriptionSource(
            id = "builtin_adguard_mobile",
            name = "AdGuard Mobile Ads",
            enabled = true,
            url = "https://raw.githubusercontent.com/AdguardTeam/FiltersRegistry/master/filters/filter_11_Mobile/filter.txt",
            isBuiltIn = true,
            regionLabel = "Global · Mobile Ads"
        ),
        AdBlockSubscriptionSource(
            id = "builtin_ublock_badware",
            name = "uBlock Badware Risks",
            enabled = true,
            url = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/badware.txt",
            isBuiltIn = true,
            regionLabel = "Global · Malware & Scams"
        ),
        AdBlockSubscriptionSource(
            id = "builtin_indianlist",
            name = "IndianList (Regional)",
            enabled = true,
            url = "https://easylist-downloads.adblockplus.org/indianlist.txt",
            isBuiltIn = true,
            regionLabel = "India · Regional Ads"
        )
    )

    sealed class ValidationResult {
        data class Valid(
            val normalizedRules: List<String>,
            val validRuleCount: Int,
            val unsupportedCount: Int,
            val duplicateRemovedCount: Int
        ) : ValidationResult()

        data class Invalid(val error: String) : ValidationResult()
    }

    data class UpdateProgress(
        val subscriptionId: String,
        val subscriptionName: String,
        val currentIndex: Int,
        val totalCount: Int,
        val bytesRead: Long,
        val totalBytes: Long
    ) {
        val fraction: Float
            get() = when {
                totalBytes > 0L -> (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                totalCount > 0 -> ((currentIndex + 1).toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
                else -> 0f
            }
    }

    data class SubscriptionUpdateOutcome(
        val subscription: AdBlockSubscriptionSource,
        val updated: Boolean,
        val cachedRules: List<String>? = null,
        val error: String? = null
    )

    /**
     * Merges a completed download's metadata into the *latest* subscription list without
     * clobbering concurrent user toggles (`enabled`) or resurrecting deleted custom filters.
     */
    fun mergeSubscriptionOutcome(
        currentList: List<AdBlockSubscriptionSource>,
        outcome: SubscriptionUpdateOutcome
    ): List<AdBlockSubscriptionSource> {
        val targetId = outcome.subscription.id
        var matched = false
        val merged = currentList.map { existing ->
            if (existing.id == targetId) {
                matched = true
                existing.copy(
                    previousUpdatedMs = outcome.subscription.previousUpdatedMs,
                    lastUpdatedMs = outcome.subscription.lastUpdatedMs,
                    validRuleCount = outcome.subscription.validRuleCount,
                    unsupportedRuleCount = outcome.subscription.unsupportedRuleCount,
                    duplicateRemovedCount = outcome.subscription.duplicateRemovedCount,
                    lastError = outcome.subscription.lastError,
                    hasRollbackSnapshot = outcome.subscription.hasRollbackSnapshot
                )
            } else {
                existing
            }
        }
        return if (matched) merged else currentList
    }

    fun isValidSubscriptionUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.any { it == '\r' || it == '\n' || it == '\u0000' }) return false
        return try {
            val uri = java.net.URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
            val host = uri.host?.trim().orEmpty()
            scheme == "https" && host.isNotEmpty() && uri.userInfo == null
        } catch (_: Exception) {
            false
        }
    }

    internal fun isAllowedSubscriptionUrl(rawUrl: String, allowLocalHttpForTests: Boolean): Boolean {
        if (isValidSubscriptionUrl(rawUrl)) return true
        if (!allowLocalHttpForTests) return false
        return try {
            val uri = java.net.URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
            val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
            scheme == "http" && (host == "127.0.0.1" || host == "localhost")
        } catch (_: Exception) {
            false
        }
    }

    internal fun resolveAndValidateRedirect(
        currentUrl: String,
        locationHeader: String?,
        allowLocalHttpForTests: Boolean = false
    ): String {
        val loc = locationHeader?.trim().orEmpty()
        if (loc.isEmpty() || loc.any { it == '\r' || it == '\n' || it == '\u0000' }) {
            throw IllegalStateException("Redirect missing or malformed Location header")
        }
        val base = java.net.URI(currentUrl)
        val resolved = base.resolve(loc).toString()
        val fromScheme = base.scheme?.lowercase(Locale.ROOT).orEmpty()
        val toScheme = java.net.URI(resolved).scheme?.lowercase(Locale.ROOT).orEmpty()
        if (fromScheme == "https" && toScheme != "https") {
            throw SecurityException("Rejected HTTPS-to-$toScheme redirect downgrade")
        }
        if (!isAllowedSubscriptionUrl(resolved, allowLocalHttpForTests)) {
            throw SecurityException("Rejected non-HTTPS or invalid filter redirect URL")
        }
        return resolved
    }

    /**
     * Validates, parses, and deduplicates raw filter list text.
     * Preserves valid EasyList/EasyPrivacy/Hosts network rules; rejects HTML or malformed inputs.
     */
    fun validateAndNormalizeFilterText(rawText: String): ValidationResult {
        if (rawText.isBlank()) {
            return ValidationResult.Invalid("Filter list is empty.")
        }
        if (rawText.length > MAX_SUBSCRIPTION_BYTES) {
            return ValidationResult.Invalid("Filter list exceeds 12 MB limit.")
        }
        if (rawText.indexOf('\u0000') >= 0) {
            return ValidationResult.Invalid("Filter list contains unexpected binary data.")
        }
        val sample = rawText.trimStart().take(512).lowercase(Locale.ROOT)
        if (sample.startsWith("<!doctype html") ||
            sample.startsWith("<html") ||
            sample.contains("<head>") ||
            sample.contains("<body>")
        ) {
            return ValidationResult.Invalid("URL returned an HTML webpage instead of a filter list.")
        }

        val deduped = LinkedHashSet<String>()
        var validCount = 0
        var unsupportedCount = 0
        var duplicateCount = 0

        rawText.lineSequence().forEach { rawLine ->
            if (deduped.size >= MAX_RULES_PER_SUBSCRIPTION) return@forEach
            if (rawLine.length > 4096) {
                unsupportedCount++
                return@forEach
            }
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("!") || line.startsWith("[Adblock", ignoreCase = true) ||
                (line.startsWith("#") && !line.startsWith("##") && !line.startsWith("#@#") && !line.startsWith("#?#"))
            ) {
                return@forEach
            }
            when (FilterRuleParser.parse(line)) {
                is ParsedRuleResult.Supported -> {
                    if (deduped.add(line)) {
                        validCount++
                    } else {
                        duplicateCount++
                    }
                }
                is ParsedRuleResult.Unsupported -> {
                    unsupportedCount++
                }
            }
        }

        if (validCount == 0) {
            return ValidationResult.Invalid("No valid network filter rules were found.")
        }

        return ValidationResult.Valid(
            normalizedRules = deduped.toList(),
            validRuleCount = validCount,
            unsupportedCount = unsupportedCount,
            duplicateRemovedCount = duplicateCount
        )
    }

    /**
     * File-based cache storing `<id>.txt` and `<id>.bak.txt` snapshots inside [cacheDir].
     */
    class SnapshotFileCache(private val cacheDir: File) {

        private fun safeFileName(id: String): String =
            id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64).ifBlank { "sub" }

        fun currentFile(id: String): File = File(cacheDir, "${safeFileName(id)}.txt")
        fun backupFile(id: String): File = File(cacheDir, "${safeFileName(id)}.bak.txt")

        fun hasCurrent(id: String): Boolean = currentFile(id).let { it.exists() && it.length() > 0L }
        fun hasRollback(id: String): Boolean = backupFile(id).let { it.exists() && it.length() > 0L }

        fun saveSnapshot(id: String, rules: List<String>): Boolean {
            return try {
                if (!cacheDir.exists()) cacheDir.mkdirs()
                val cur = currentFile(id)
                val bak = backupFile(id)
                val tmp = File(cacheDir, "${safeFileName(id)}.tmp")

                tmp.bufferedWriter(Charsets.UTF_8).use { writer ->
                    rules.forEach { rule ->
                        writer.write(rule)
                        writer.newLine()
                    }
                }

                if (cur.exists() && cur.length() > 0L) {
                    cur.copyTo(bak, overwrite = true)
                }
                if (cur.exists()) cur.delete()
                if (!tmp.renameTo(cur)) {
                    tmp.copyTo(cur, overwrite = true)
                    tmp.delete()
                }
                true
            } catch (_: Exception) {
                false
            }
        }

        fun loadCachedRules(id: String): List<String> {
            val file = currentFile(id)
            if (!file.exists() || file.length() <= 0L) return emptyList()
            return try {
                file.bufferedReader(Charsets.UTF_8).useLines { seq ->
                    seq.map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .take(MAX_RULES_PER_SUBSCRIPTION)
                        .toList()
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun rollbackToPrevious(id: String): List<String>? {
            val bak = backupFile(id)
            if (!bak.exists() || bak.length() <= 0L) return null
            return try {
                val cur = currentFile(id)
                val restored = bak.bufferedReader(Charsets.UTF_8).useLines { seq ->
                    seq.map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .take(MAX_RULES_PER_SUBSCRIPTION)
                        .toList()
                }
                if (restored.isEmpty()) return null
                bak.copyTo(cur, overwrite = true)
                bak.delete()
                restored
            } catch (_: Exception) {
                null
            }
        }

        fun deleteSnapshot(id: String) {
            try { currentFile(id).delete() } catch (_: Exception) {}
            try { backupFile(id).delete() } catch (_: Exception) {}
        }

        fun clearAll() {
            try {
                cacheDir.listFiles()?.forEach { it.delete() }
            } catch (_: Exception) {}
        }
    }

    /**
     * Downloads, validates, deduplicates, and caches a single subscription.
     * On network or validation failure, existing cached rules are preserved intact.
     */
    fun updateSubscription(
        subscription: AdBlockSubscriptionSource,
        cache: SnapshotFileCache,
        index: Int = 0,
        total: Int = 1,
        onProgress: (UpdateProgress) -> Unit = {},
        fetcher: ((String, (Long, Long) -> Unit) -> String)? = null,
        nowMs: Long = System.currentTimeMillis(),
        allowLocalHttpForTests: Boolean = false
    ): SubscriptionUpdateOutcome {
        val cleanUrl = subscription.url.trim()
        if (!isAllowedSubscriptionUrl(cleanUrl, allowLocalHttpForTests)) {
            val err = if (cleanUrl.startsWith("http://", ignoreCase = true)) {
                "HTTPS is required for remote filter subscriptions"
            } else {
                "Invalid subscription URL (HTTPS required)"
            }
            return SubscriptionUpdateOutcome(
                subscription = subscription.copy(
                    lastError = err,
                    hasRollbackSnapshot = cache.hasRollback(subscription.id)
                ),
                updated = false,
                cachedRules = cache.loadCachedRules(subscription.id).takeIf { it.isNotEmpty() },
                error = err
            )
        }

        return try {
            val rawText = if (fetcher != null) {
                fetcher(cleanUrl) { read, totalBytes ->
                    onProgress(UpdateProgress(subscription.id, subscription.name, index, total, read, totalBytes))
                }
            } else {
                downloadFilterText(
                    urlStr = cleanUrl,
                    allowLocalHttpForTests = allowLocalHttpForTests
                ) { read, totalBytes ->
                    onProgress(UpdateProgress(subscription.id, subscription.name, index, total, read, totalBytes))
                }
            }

            when (val validation = validateAndNormalizeFilterText(rawText)) {
                is ValidationResult.Invalid -> {
                    val existing = cache.loadCachedRules(subscription.id).takeIf { it.isNotEmpty() }
                    SubscriptionUpdateOutcome(
                        subscription = subscription.copy(
                            lastError = validation.error,
                            hasRollbackSnapshot = cache.hasRollback(subscription.id)
                        ),
                        updated = false,
                        cachedRules = existing,
                        error = validation.error
                    )
                }
                is ValidationResult.Valid -> {
                    val saved = cache.saveSnapshot(subscription.id, validation.normalizedRules)
                    if (!saved) {
                        val err = "Failed to write cached filter snapshot"
                        SubscriptionUpdateOutcome(
                            subscription = subscription.copy(lastError = err),
                            updated = false,
                            cachedRules = cache.loadCachedRules(subscription.id).takeIf { it.isNotEmpty() },
                            error = err
                        )
                    } else {
                        val updatedSub = subscription.copy(
                            previousUpdatedMs = if (subscription.lastUpdatedMs > 0L) subscription.lastUpdatedMs else subscription.previousUpdatedMs,
                            lastUpdatedMs = nowMs,
                            validRuleCount = validation.validRuleCount,
                            unsupportedRuleCount = validation.unsupportedCount,
                            duplicateRemovedCount = validation.duplicateRemovedCount,
                            lastError = null,
                            hasRollbackSnapshot = cache.hasRollback(subscription.id)
                        )
                        SubscriptionUpdateOutcome(
                            subscription = updatedSub,
                            updated = true,
                            cachedRules = validation.normalizedRules
                        )
                    }
                }
            }
        } catch (e: Exception) {
            val err = e.message?.take(120).orEmpty().ifBlank { "Download failed" }
            val existing = cache.loadCachedRules(subscription.id).takeIf { it.isNotEmpty() }
            SubscriptionUpdateOutcome(
                subscription = subscription.copy(
                    lastError = err,
                    hasRollbackSnapshot = cache.hasRollback(subscription.id)
                ),
                updated = false,
                cachedRules = existing,
                error = err
            )
        }
    }

    internal fun downloadFilterText(
        urlStr: String,
        allowLocalHttpForTests: Boolean = false,
        onBytes: (read: Long, total: Long) -> Unit
    ): String {
        var currentUrl = urlStr
        var redirects = 0
        var conn: HttpURLConnection? = null
        try {
            while (redirects < 5) {
                if (!isAllowedSubscriptionUrl(currentUrl, allowLocalHttpForTests)) {
                    throw SecurityException("Filter subscription URL must use HTTPS")
                }
                val url = URL(currentUrl)
                val opened = (url.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "BreezeBrowser/1.0")
                    setRequestProperty("Accept", "text/plain,*/*")
                }
                val code = opened.responseCode
                if (code in 300..399) {
                    val loc = opened.getHeaderField("Location")
                    opened.disconnect()
                    currentUrl = resolveAndValidateRedirect(currentUrl, loc, allowLocalHttpForTests)
                    redirects++
                    continue
                }
                conn = opened
                break
            }
            val active = conn ?: throw IllegalStateException("Too many redirects")
            val status = active.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("HTTP $status")
            }
            val contentType = active.contentType?.lowercase(Locale.ROOT).orEmpty()
            if (contentType.startsWith("text/html") ||
                contentType.startsWith("application/json") ||
                contentType.startsWith("image/") ||
                contentType.startsWith("video/") ||
                contentType.startsWith("audio/") ||
                contentType.startsWith("application/octet-stream")
            ) {
                throw IllegalStateException("Unexpected content type: ${contentType.substringBefore(';')}")
            }
            val contentLength = active.contentLengthLong
            if (contentLength > MAX_SUBSCRIPTION_BYTES) {
                throw IllegalStateException("Filter list exceeds 12 MB limit")
            }
            val bytes = readBoundedStream(active.inputStream, MAX_SUBSCRIPTION_BYTES) { read ->
                onBytes(read, contentLength)
            }
            return bytes.toString(Charsets.UTF_8)
        } finally {
            conn?.disconnect()
        }
    }

    private fun readBoundedStream(
        input: InputStream,
        maxBytes: Int,
        onProgress: (Long) -> Unit
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        var lastReport = 0L
        input.use { stream ->
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) {
                    throw IllegalStateException("Filter list exceeds 12 MB limit")
                }
                out.write(buf, 0, n)
                if (total - lastReport >= 32 * 1024) {
                    lastReport = total
                    onProgress(total)
                }
            }
        }
        onProgress(total)
        return out.toByteArray()
    }
}
