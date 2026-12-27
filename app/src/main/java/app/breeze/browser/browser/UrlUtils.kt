package app.breeze.browser.browser

import android.net.Uri
import android.util.Patterns
import app.breeze.browser.data.SearchEngine
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object UrlUtils {

    fun resolveInput(input: String, engine: SearchEngine, customUrlTemplate: String = ""): String {
        return try {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return ""

            val lower = trimmed.lowercase(Locale.ROOT)
            if (lower.startsWith("http://") || lower.startsWith("https://")) {
                return trimmed
            }

            val hasNoSpaces = !trimmed.contains(' ')
            val looksLikeDomain = hasNoSpaces && (
                Patterns.WEB_URL.matcher(trimmed).matches() ||
                    lower == "localhost" ||
                    lower.startsWith("localhost:")
                )

            if (looksLikeDomain) {
                if (lower.startsWith("localhost")) "http://$trimmed" else "https://$trimmed"
            } else {
                buildSearchUrlForEngine(trimmed, engine, customUrlTemplate)
            }
        } catch (_: Throwable) {
            buildSearchUrlForEngine(input.trim(), SearchEngine.GOOGLE, "")
        }
    }

    data class DetectedSearch(
        val engine: SearchEngine,
        val query: String
    )

    fun buildSearchUrlForEngine(
        query: String,
        engine: SearchEngine,
        customUrlTemplate: String = ""
    ): String {
        return try {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return engine.homeUrl
            val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
            val template = if (engine == SearchEngine.CUSTOM && customUrlTemplate.isNotBlank()) {
                val base = customUrlTemplate.trim()
                val normalized = if (base.startsWith("http://", true) || base.startsWith("https://", true)) base else "https://$base"
                if (normalized.contains("%s")) normalized else "$normalized$encoded"
            } else {
                engine.searchUrlTemplate.ifBlank { SearchEngine.GOOGLE.searchUrlTemplate }
            }
            if (template.contains("%s")) template.replace("%s", encoded) else template
        } catch (_: Throwable) {
            val fallbackQuery = runCatching {
                URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
            }.getOrDefault("")
            if (fallbackQuery.isEmpty()) SearchEngine.GOOGLE.homeUrl
            else SearchEngine.GOOGLE.searchUrlTemplate.replace("%s", fallbackQuery)
        }
    }

    fun isSameSearchProvider(a: SearchEngine, b: SearchEngine): Boolean {
        if (a == b) return true
        val braveSet = setOf(SearchEngine.BRAVE, SearchEngine.BRAVE_SEARCH)
        return a in braveSet && b in braveSet
    }

    fun detectSearchPage(url: String, customUrlTemplate: String = ""): DetectedSearch? {
        if (url.isBlank()) return null
        return try {
            val uri = Uri.parse(url) ?: return null
            val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.")?.removePrefix("m.").orEmpty()
            if (host.isEmpty()) return null
            val path = uri.path?.lowercase(Locale.ROOT).orEmpty()

            fun param(name: String): String? = try {
                uri.getQueryParameter(name)?.trim()?.takeIf { it.isNotEmpty() }
            } catch (_: Throwable) {
                null
            }

            val match: DetectedSearch? = when {
                (host == "google.com" || host.startsWith("google.")) &&
                    (path.startsWith("/search") || path == "/") ->
                    param("q")?.let { DetectedSearch(SearchEngine.GOOGLE, it) }

                host.endsWith("bing.com") && path.startsWith("/search") ->
                    param("q")?.let { DetectedSearch(SearchEngine.BING, it) }

                host == "search.brave.com" && (path.startsWith("/search") || path.startsWith("/images") || path.startsWith("/news") || path.startsWith("/videos")) ->
                    param("q")?.let { DetectedSearch(SearchEngine.BRAVE, it) }

                host.endsWith("startpage.com") && (path.contains("/search") || path.startsWith("/sp/")) ->
                    (param("query") ?: param("q"))?.let { DetectedSearch(SearchEngine.STARTPAGE, it) }

                host == "duckduckgo.com" || host.endsWith(".duckduckgo.com") ->
                    param("q")?.let { DetectedSearch(SearchEngine.DUCKDUCKGO, it) }

                host.startsWith("searx.") || host == "searxng.org" || host.contains("searx") ->
                    param("q")?.let { DetectedSearch(SearchEngine.SEARXNG, it) }

                host.endsWith("mojeek.com") && path.startsWith("/search") ->
                    param("q")?.let { DetectedSearch(SearchEngine.MOJEEK, it) }

                host.contains("yacy") && path.contains("yacysearch") ->
                    (param("query") ?: param("q"))?.let { DetectedSearch(SearchEngine.YACY, it) }

                host.endsWith("metager.org") ->
                    (param("eingabe") ?: param("q"))?.let { DetectedSearch(SearchEngine.METAGER, it) }

                host.endsWith("qwant.com") ->
                    param("q")?.let { DetectedSearch(SearchEngine.QWANT, it) }

                host.endsWith("kagi.com") && path.startsWith("/search") ->
                    param("q")?.let { DetectedSearch(SearchEngine.KAGI, it) }

                host.endsWith("swisscows.com") ->
                    (param("query") ?: param("q"))?.let { DetectedSearch(SearchEngine.SWISSCOWS, it) }

                host.endsWith("ecosia.org") && path.startsWith("/search") ->
                    param("q")?.let { DetectedSearch(SearchEngine.ECOSIA, it) }

                else -> null
            }
            if (match != null) return match

            // Check user's configured custom search engine template
            val trimmedCustom = customUrlTemplate.trim()
            if (trimmedCustom.isNotBlank()) {
                val sample = if (trimmedCustom.contains("%s")) {
                    trimmedCustom.replace("%s", "BREEZE_PROBE")
                } else {
                    "${trimmedCustom}BREEZE_PROBE"
                }
                val normSample = if (sample.startsWith("http://", true) || sample.startsWith("https://", true)) sample else "https://$sample"
                val customUri = Uri.parse(normSample)
                val customHost = customUri?.host?.lowercase(Locale.ROOT)?.removePrefix("www.")?.removePrefix("m.").orEmpty()
                if (customHost.isNotEmpty() && host == customHost) {
                    val paramNames = runCatching { customUri.queryParameterNames }.getOrDefault(emptySet())
                    val queryParamName = paramNames.firstOrNull { name ->
                        runCatching { customUri.getQueryParameter(name)?.contains("BREEZE_PROBE") == true }.getOrDefault(false)
                    }
                    val extracted = queryParamName?.let { param(it) } ?: param("q") ?: param("query")
                    if (!extracted.isNullOrBlank()) {
                        return DetectedSearch(SearchEngine.CUSTOM, extracted)
                    }
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    fun upgradeToHttpsIfNeeded(url: String, httpsOnlyMode: Boolean): String {
        if (!httpsOnlyMode || !url.startsWith("http://", ignoreCase = true)) return url
        val host = try {
            Uri.parse(url).host?.lowercase(Locale.ROOT).orEmpty()
        } catch (_: Throwable) {
            return url
        }
        val isLocalHost = host.isEmpty() ||
            host == "localhost" ||
            host == "127.0.0.1" ||
            host == "10.0.2.2" ||
            host.startsWith("192.168.") ||
            host.startsWith("10.")
        return if (isLocalHost) url else "https://" + url.substring(7)
    }

    fun normalizeFavoriteUrl(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase(Locale.ROOT)
        return if (lower.startsWith("http://") || lower.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun displayHost(url: String): String {
        if (url.isBlank()) return ""
        return try {
            val host = Uri.parse(url).host.orEmpty()
            host.removePrefix("www.").removePrefix("m.").ifBlank { url }
        } catch (_: Throwable) {
            url
        }
    }

    fun canonicalHost(url: String): String {
        if (url.isBlank()) return ""
        return try {
            Uri.parse(url).host?.lowercase(Locale.ROOT)?.removePrefix("www.").orEmpty()
        } catch (_: Throwable) {
            ""
        }
    }

    fun isSecureUrl(url: String): Boolean {
        return url.startsWith("https://", ignoreCase = true)
    }

    fun monogram(title: String, url: String): String {
        val source = title.trim().ifBlank { displayHost(url) }
        return source.firstOrNull()?.uppercaseChar()?.toString() ?: "B"
    }

    fun formatRelativeTime(timestamp: Long): String {
        if (timestamp <= 0L) return ""
        val diffMs = System.currentTimeMillis() - timestamp
        val minutes = diffMs / 60_000L
        val hours = minutes / 60L
        val days = hours / 24L
        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            days == 1L -> "Yesterday"
            days < 7 -> "${days}d ago"
            else -> SimpleDateFormat("MMM d", Locale.ENGLISH).format(Date(timestamp))
        }
    }
}
