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

        return if (looksLikeDomain) {
            if (lower.startsWith("localhost")) "http://$trimmed" else "https://$trimmed"
        } else {
            val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
            val template = if (engine == SearchEngine.CUSTOM && customUrlTemplate.isNotBlank()) {
                val base = customUrlTemplate.trim()
                val normalized = if (base.startsWith("http://", true) || base.startsWith("https://", true)) base else "https://$base"
                if (normalized.contains("%s")) normalized else "$normalized$encoded"
            } else {
                engine.searchUrlTemplate.ifBlank { SearchEngine.GOOGLE.searchUrlTemplate }
            }
            if (template.contains("%s")) template.replace("%s", encoded) else template
        }
    }

    fun upgradeToHttpsIfNeeded(url: String, httpsOnlyMode: Boolean): String {
        if (!httpsOnlyMode || !url.startsWith("http://", ignoreCase = true)) return url
        val host = try {
            Uri.parse(url).host?.lowercase(Locale.ROOT).orEmpty()
        } catch (_: Exception) {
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
        } catch (_: Exception) {
            url
        }
    }

    fun canonicalHost(url: String): String {
        if (url.isBlank()) return ""
        return try {
            Uri.parse(url).host?.lowercase(Locale.ROOT)?.removePrefix("www.").orEmpty()
        } catch (_: Exception) {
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
