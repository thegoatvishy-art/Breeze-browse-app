package app.breeze.browser.webapp

import java.net.URI
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure Kotlin models and URL/manifest rules for Breeze Browser's Install as App (Web App / PWA)
 * customization system. Contains zero Android framework imports so all matching, scope,
 * isolation, and manifest-parsing rules are directly JVM-testable.
 */
data class InstalledWebApp(
    val id: String,
    val url: String,
    val startUrl: String = url,
    val scope: String = "",
    val originHost: String,
    val name: String,
    val detectedName: String = name,
    val customName: String? = null,
    val manifestUrl: String? = null,
    val iconPath: String? = null,
    val detectedIconPath: String? = null,
    val detectedIconUrl: String? = null,
    val customIconSelected: Boolean = false,
    val candidateIconUrls: List<String> = emptyList(),
    val fullScreen: Boolean = true,
    val standalone: Boolean = true,
    val openExternalSeparately: Boolean = true,
    val isolatedData: Boolean = false,
    val themeColorHex: String? = null,
    val backgroundColorHex: String? = null,
    val installedAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val lastLaunchedMs: Long = 0L,
    val perAppPermissions: Map<String, String> = emptyMap()
) {
    /** Display name shown on the shortcut, Recents card, and app manager. */
    val effectiveName: String
        get() = customName?.trim()?.takeIf { it.isNotEmpty() }
            ?: name.trim().takeIf { it.isNotEmpty() }
            ?: detectedName.trim().takeIf { it.isNotEmpty() }
            ?: originHost.ifBlank { "Web App" }

    /**
     * WebView profile identifier used with [app.breeze.browser.browser.ProfileWebViewManager].
     * When [isolatedData] is true, every installed app gets its own dedicated Chromium Profile.
     */
    val effectiveProfileId: String
        get() = if (isolatedData) isolatedProfileIdFor(id) else "personal"

    /** True when [targetUrl] belongs inside this installed app's exact origin (scheme, host, port) and normalized manifest scope. */
    fun isSameAppNavigation(targetUrl: String): Boolean {
        val target = parseHttpUri(targetUrl) ?: return false
        val appOrigin = parseHttpUri(startUrl) ?: parseHttpUri(url) ?: return false
        val targetScheme = target.scheme?.lowercase(Locale.ROOT).orEmpty()
        val appScheme = appOrigin.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (targetScheme.isEmpty() || targetScheme != appScheme) return false
        val targetHost = normalizeHost(target.host.orEmpty())
        val appHost = normalizeHost(appOrigin.host.orEmpty())
        if (targetHost.isEmpty() || appHost.isEmpty() || targetHost != appHost) return false
        val targetPort = effectivePort(target)
        val appPort = effectivePort(appOrigin)
        if (targetPort != appPort) return false

        val normalizedScope = WebAppRules.resolveScopePrefix(scope, startUrl.ifBlank { url })
        if (normalizedScope.isEmpty() || normalizedScope == "/") return true
        val targetPath = WebAppRules.normalizePath(target.rawPath.orEmpty().ifBlank { "/" })
        val scopeBase = WebAppRules.normalizePath(normalizedScope).trimEnd('/')
        if (scopeBase.isEmpty() || scopeBase == "/") return true
        return targetPath == scopeBase || targetPath.startsWith("$scopeBase/")
    }

    /**
     * Returns true if navigating to [targetUrl] should open in a separate closable view
     * rather than replacing the installed app's primary session.
     */
    fun shouldOpenSeparately(targetUrl: String): Boolean {
        if (!openExternalSeparately) return false
        val trimmed = targetUrl.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("about:", ignoreCase = true)) return false
        val uri = parseHttpUri(trimmed) ?: return false
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https")) return false
        return !isSameAppNavigation(trimmed)
    }

    companion object {
        const val ISOLATED_PROFILE_PREFIX = "webapp_"

        fun isolatedProfileIdFor(appId: String): String {
            val safe = appId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }
            return "$ISOLATED_PROFILE_PREFIX$safe"
        }

        fun normalizeHost(raw: String): String =
            raw.trim().lowercase(Locale.ROOT).removePrefix("www.").trimEnd('.')

        fun effectivePort(uri: URI): Int {
            if (uri.port > 0) return uri.port
            return when (uri.scheme?.lowercase(Locale.ROOT)) {
                "https" -> 443
                "http" -> 80
                else -> -1
            }
        }

        fun parseHttpUri(rawUrl: String): URI? {
            if (rawUrl.isBlank()) return null
            return try {
                val uri = URI(rawUrl.trim())
                val scheme = uri.scheme?.lowercase(Locale.ROOT)
                if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) uri else null
            } catch (_: Exception) {
                null
            }
        }
    }
}

data class WebAppIconCandidate(
    val url: String,
    val sizes: String = "",
    val type: String = "",
    val purpose: String = "any",
    val maxDimensionPx: Int = 0
)

data class WebAppManifestMetadata(
    val pageUrl: String,
    val startUrl: String,
    val scope: String,
    val originHost: String,
    val name: String,
    val shortName: String,
    val manifestUrl: String? = null,
    val themeColorHex: String? = null,
    val backgroundColorHex: String? = null,
    val icons: List<WebAppIconCandidate> = emptyList(),
    val hasValidManifest: Boolean = false
) {
    val preferredName: String
        get() = shortName.trim().takeIf { it.isNotEmpty() }
            ?: name.trim().takeIf { it.isNotEmpty() }
            ?: originHost.ifBlank { "Web App" }
}

data class WebAppDraft(
    val existingAppId: String? = null,
    val pageUrl: String,
    val startUrl: String,
    val scope: String,
    val originHost: String,
    val name: String,
    val detectedName: String,
    val manifestUrl: String? = null,
    val detectedIconPath: String? = null,
    val detectedIconUrl: String? = null,
    val selectedIconPath: String? = null,
    val selectedIconUrl: String? = null,
    val customIconSelected: Boolean = false,
    val candidateIconUrls: List<String> = emptyList(),
    val fullScreen: Boolean = true,
    val standalone: Boolean = true,
    val openExternalSeparately: Boolean = true,
    val isolatedData: Boolean = false,
    val themeColorHex: String? = null,
    val backgroundColorHex: String? = null,
    val hasValidManifest: Boolean = false
)

object WebAppRules {

    const val MAX_APP_NAME_LENGTH = 40
    const val SHORTCUT_SHORT_LABEL_MAX = 24

    fun sanitizeAppName(raw: String, fallbackHost: String): String {
        val cleaned = raw.replace(Regex("\\s+"), " ").trim().take(MAX_APP_NAME_LENGTH)
        return cleaned.ifEmpty { fallbackHost.ifBlank { "Web App" }.take(MAX_APP_NAME_LENGTH) }
    }

    fun shortLabel(name: String): String {
        val trimmed = name.trim().ifBlank { "Web App" }
        return if (trimmed.length <= SHORTCUT_SHORT_LABEL_MAX) trimmed else trimmed.take(SHORTCUT_SHORT_LABEL_MAX)
    }

    fun resolveHttpUrl(baseUrl: String, relativeOrAbsolute: String?): String? {
        if (relativeOrAbsolute.isNullOrBlank()) return null
        val trimmed = relativeOrAbsolute.trim()
        if (trimmed.startsWith("data:", ignoreCase = true) ||
            trimmed.startsWith("javascript:", ignoreCase = true) ||
            trimmed.startsWith("blob:", ignoreCase = true)
        ) {
            return null
        }
        return try {
            val base = URI(baseUrl.trim())
            val resolved = base.resolve(trimmed)
            val scheme = resolved.scheme?.lowercase(Locale.ROOT)
            if (scheme == "http" || scheme == "https") resolved.toString() else null
        } catch (_: Exception) {
            null
        }
    }

    fun normalizePath(rawPath: String): String {
        val base = rawPath.ifBlank { "/" }
        return try {
            val normalized = URI("https", "example.invalid", base, null).normalize().rawPath.orEmpty()
            normalized.ifBlank { "/" }
        } catch (_: Exception) {
            "/"
        }
    }

    fun isValidAppId(rawId: String?): Boolean {
        val trimmed = rawId?.trim().orEmpty()
        return trimmed.isNotEmpty() && Regex("^[a-zA-Z0-9_-]{1,64}$").matches(trimmed)
    }

    /**
     * Ensures an externally provided launch URL override stays inside the installed app's
     * exact origin (scheme, host, port) and manifest scope; otherwise falls back to startUrl/url.
     */
    fun resolveSafeLaunchUrl(app: InstalledWebApp, candidateUrl: String?): String {
        val fallback = app.startUrl.ifBlank { app.url }
        val candidate = candidateUrl?.trim().orEmpty()
        if (candidate.isEmpty()) return fallback
        val parsed = InstalledWebApp.parseHttpUri(candidate) ?: return fallback
        if (parsed.userInfo != null) return fallback
        return if (app.isSameAppNavigation(candidate)) candidate else fallback
    }

    fun resolveScopePrefix(rawScope: String, startUrl: String): String {
        if (rawScope.isBlank()) return ""
        val resolved = resolveHttpUrl(startUrl, rawScope) ?: return ""
        val uri = InstalledWebApp.parseHttpUri(resolved) ?: return ""
        val startUri = InstalledWebApp.parseHttpUri(startUrl) ?: return ""
        if (uri.scheme?.lowercase(Locale.ROOT) != startUri.scheme?.lowercase(Locale.ROOT)) return ""
        if (InstalledWebApp.normalizeHost(uri.host.orEmpty()) !=
            InstalledWebApp.normalizeHost(startUri.host.orEmpty())
        ) {
            return ""
        }
        if (InstalledWebApp.effectivePort(uri) != InstalledWebApp.effectivePort(startUri)) return ""
        return normalizePath(uri.rawPath.orEmpty().ifBlank { "/" })
    }

    fun normalizeColorHex(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val t = raw.trim()
        return if (Regex("^#([0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$").matches(t)) t else null
    }

    fun parseMaxIconDimension(sizes: String): Int {
        if (sizes.isBlank()) return 0
        if (sizes.contains("any", ignoreCase = true)) return 512
        var best = 0
        sizes.split(Regex("\\s+")).forEach { token ->
            val dim = token.substringBefore('x').substringBefore('X').toIntOrNull() ?: 0
            if (dim > best) best = dim
        }
        return best
    }

    fun rankIconCandidates(candidates: List<WebAppIconCandidate>): List<WebAppIconCandidate> {
        return candidates
            .distinctBy { it.url }
            .sortedWith(
                compareByDescending<WebAppIconCandidate> { c ->
                    // Prefer crisp raster icons 128..512px (PNG/WebP ideal for Android shortcuts).
                    val typeScore = when {
                        c.type.contains("png", ignoreCase = true) || c.url.endsWith(".png", true) -> 40
                        c.type.contains("webp", ignoreCase = true) || c.url.endsWith(".webp", true) -> 35
                        c.type.contains("jpeg", ignoreCase = true) || c.url.endsWith(".jpg", true) -> 25
                        c.url.endsWith(".ico", true) -> 15
                        c.type.contains("svg", ignoreCase = true) || c.url.endsWith(".svg", true) -> 5
                        else -> 20
                    }
                    val sizeScore = when {
                        c.maxDimensionPx in 180..512 -> 50
                        c.maxDimensionPx in 128..179 -> 42
                        c.maxDimensionPx in 96..127 -> 34
                        c.maxDimensionPx > 512 -> 30
                        c.maxDimensionPx in 48..95 -> 20
                        c.maxDimensionPx in 1..47 -> 8
                        else -> 12
                    }
                    val purposeScore = when {
                        c.purpose.contains("maskable", ignoreCase = true) -> 12
                        c.purpose.contains("any", ignoreCase = true) -> 8
                        c.purpose.contains("monochrome", ignoreCase = true) -> -10
                        else -> 0
                    }
                    typeScore + sizeScore + purposeScore
                }.thenByDescending { it.maxDimensionPx }
            )
    }

    /**
     * Parses a real W3C Web App Manifest JSON string safely into [WebAppManifestMetadata].
     * Never throws on malformed manifests; returns null when the payload is not a valid JSON object.
     */
    fun parseManifestJson(
        manifestJson: String,
        manifestUrl: String,
        pageUrl: String,
        fallbackTitle: String,
        fallbackHost: String,
        extraIcons: List<WebAppIconCandidate> = emptyList()
    ): WebAppManifestMetadata? {
        val trimmed = manifestJson.trim()
        if (!trimmed.startsWith("{")) return null
        return try {
            val obj = JSONObject(trimmed)
            val name = obj.optString("name").trim()
            val shortName = obj.optString("short_name").trim()
            val rawStartUrl = obj.optString("start_url").trim()
            val startUrl = resolveHttpUrl(manifestUrl, rawStartUrl) ?: pageUrl
            val pageUri = InstalledWebApp.parseHttpUri(pageUrl)
            val startUri = InstalledWebApp.parseHttpUri(startUrl)
            val startOriginHost = startUri?.host
                ?.let(InstalledWebApp::normalizeHost)
                ?.takeIf { it.isNotEmpty() }
                ?: fallbackHost
            // Security: ensure manifest start_url keeps the exact same scheme, host, and port as the page.
            val sameScheme = pageUri == null || startUri == null ||
                pageUri.scheme.equals(startUri.scheme, ignoreCase = true)
            val samePort = pageUri == null || startUri == null ||
                InstalledWebApp.effectivePort(pageUri) == InstalledWebApp.effectivePort(startUri)
            val safeStartUrl = if (!sameScheme || !samePort ||
                (fallbackHost.isNotEmpty() && startOriginHost != fallbackHost)
            ) {
                pageUrl
            } else {
                startUrl
            }
            val safeScope = resolveScopePrefix(obj.optString("scope").trim(), safeStartUrl)
            val themeColor = normalizeColorHex(obj.optString("theme_color"))
            val bgColor = normalizeColorHex(obj.optString("background_color"))

            val manifestIcons = mutableListOf<WebAppIconCandidate>()
            val iconsArr: JSONArray? = obj.optJSONArray("icons")
            if (iconsArr != null) {
                for (i in 0 until iconsArr.length()) {
                    val item = iconsArr.optJSONObject(i) ?: continue
                    val src = resolveHttpUrl(manifestUrl, item.optString("src")) ?: continue
                    val sizes = item.optString("sizes").trim()
                    val type = item.optString("type").trim()
                    val purpose = item.optString("purpose").trim().ifBlank { "any" }
                    manifestIcons.add(
                        WebAppIconCandidate(
                            url = src,
                            sizes = sizes,
                            type = type,
                            purpose = purpose,
                            maxDimensionPx = parseMaxIconDimension(sizes)
                        )
                    )
                }
            }

            val allIcons = rankIconCandidates(manifestIcons + extraIcons)
            val resolvedName = name.ifBlank { fallbackTitle.trim() }.ifBlank { fallbackHost }
            val resolvedShort = shortName.ifBlank { resolvedName }

            WebAppManifestMetadata(
                pageUrl = pageUrl,
                startUrl = safeStartUrl,
                scope = safeScope,
                originHost = fallbackHost,
                name = resolvedName,
                shortName = resolvedShort,
                manifestUrl = manifestUrl,
                themeColorHex = themeColor,
                backgroundColorHex = bgColor,
                icons = allIcons,
                hasValidManifest = name.isNotEmpty() || shortName.isNotEmpty() || manifestIcons.isNotEmpty()
            )
        } catch (_: Exception) {
            null
        }
    }

    /** Generates a deterministic, URL-safe ID for an installed web app based on origin + startUrl. */
    fun stableAppId(url: String): String {
        val uri = InstalledWebApp.parseHttpUri(url)
        val host = InstalledWebApp.normalizeHost(uri?.host.orEmpty()).ifBlank { "site" }
        val cleanHost = host.replace(Regex("[^a-z0-9]"), "_").take(20)
        val hash = (url.trim().lowercase(Locale.ROOT).hashCode().toLong() and 0xFFFFFFFFL)
            .toString(16)
            .padStart(8, '0')
        return "${cleanHost}_$hash"
    }

    /**
     * Checks whether a `breeze-webapp://<id>` URI matches a valid installed app ID.
     */
    fun extractAppIdFromDataUri(uriString: String?): String? {
        if (uriString.isNullOrBlank()) return null
        val prefix = "breeze-webapp://"
        if (!uriString.startsWith(prefix, ignoreCase = true)) return null
        val id = uriString.substring(prefix.length).trim().trimEnd('/')
        return id.takeIf { it.isNotEmpty() && Regex("^[a-zA-Z0-9_-]{1,64}$").matches(it) }
    }
}
