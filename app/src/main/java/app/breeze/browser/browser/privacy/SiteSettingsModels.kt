package app.breeze.browser.browser.privacy

import java.net.URI
import java.util.Locale

/**
 * Pure Kotlin models and security validators for Breeze Browser Phase 3:
 * Site Settings, All Sites Data, Site Permissions, Clear-on-Exit,
 * Private Session policies, Download Warnings, and External Intent Guards.
 *
 * Zero Android framework imports so all rules are directly JVM-testable.
 */
enum class PermissionDecision(val label: String) {
    ALLOW("Allow"),
    ASK("Ask first"),
    BLOCK("Block")
}

enum class SitePermissionType(
    val id: String,
    val title: String,
    val subtitle: String,
    val supportStatus: PrivacySupportStatus,
    val defaultDecision: PermissionDecision,
    val requiresAndroidRuntime: Boolean = false
) {
    LOCATION(
        id = "location",
        title = "Location",
        subtitle = "Ask before sites access device location",
        supportStatus = PrivacySupportStatus.ACTIVE,
        defaultDecision = PermissionDecision.ASK,
        requiresAndroidRuntime = true
    ),
    CAMERA(
        id = "camera",
        title = "Camera",
        subtitle = "Ask before sites use the camera",
        supportStatus = PrivacySupportStatus.ACTIVE,
        defaultDecision = PermissionDecision.ASK,
        requiresAndroidRuntime = true
    ),
    MICROPHONE(
        id = "microphone",
        title = "Microphone",
        subtitle = "Ask before sites record audio",
        supportStatus = PrivacySupportStatus.ACTIVE,
        defaultDecision = PermissionDecision.ASK,
        requiresAndroidRuntime = true
    ),
    NOTIFICATIONS(
        id = "notifications",
        title = "Notifications",
        subtitle = "Blocks JS notification prompts (no Web Push API)",
        supportStatus = PrivacySupportStatus.PARTIAL,
        defaultDecision = PermissionDecision.BLOCK
    ),
    CLIPBOARD(
        id = "clipboard",
        title = "Clipboard",
        subtitle = "Best-effort JS clipboard read guard",
        supportStatus = PrivacySupportStatus.PARTIAL,
        defaultDecision = PermissionDecision.ASK
    ),
    MOTION_SENSORS(
        id = "motion_sensors",
        title = "Motion & orientation",
        subtitle = "Best-effort guard for sensor events",
        supportStatus = PrivacySupportStatus.PARTIAL,
        defaultDecision = PermissionDecision.BLOCK
    ),
    PROTECTED_CONTENT(
        id = "protected_content",
        title = "Protected content",
        subtitle = "Allow DRM media ID requests in WebView",
        supportStatus = PrivacySupportStatus.PARTIAL,
        defaultDecision = PermissionDecision.ASK
    ),
    AUTO_DOWNLOADS(
        id = "auto_downloads",
        title = "Automatic downloads",
        subtitle = "Ask or block downloads triggered by a site",
        supportStatus = PrivacySupportStatus.ACTIVE,
        defaultDecision = PermissionDecision.ASK
    ),
    EXTERNAL_APPS(
        id = "external_apps",
        title = "External app opening",
        subtitle = "Confirm before leaving Breeze for another app",
        supportStatus = PrivacySupportStatus.ACTIVE,
        defaultDecision = PermissionDecision.ASK
    );

    companion object {
        fun fromId(id: String): SitePermissionType? = entries.firstOrNull { it.id == id }
    }
}

data class SitePermissionRecord(
    val host: String,
    val permission: SitePermissionType,
    val decision: PermissionDecision,
    val lastVisitedMs: Long,
    val updatedAtMs: Long
)

data class ClearDataSelection(
    val history: Boolean = false,
    val cache: Boolean = false,
    val cookies: Boolean = false,
    val storage: Boolean = false,
    val permissions: Boolean = false,
    val openTabs: Boolean = false
) {
    val anySelected: Boolean get() = history || cache || cookies || storage || permissions || openTabs
}

data class ClearDataResult(
    val historyCleared: Boolean = false,
    val cacheCleared: Boolean = false,
    val cookiesCleared: Boolean = false,
    val storageCleared: Boolean = false,
    val permissionsCleared: Boolean = false,
    val openTabsCleared: Boolean = false,
    val message: String = ""
)

data class SiteSettingsPolicyConfig(
    val popupsAllowedDefault: Boolean = false,
    val soundAllowedDefault: Boolean = true,
    val permissionDefaults: Map<SitePermissionType, PermissionDecision> =
        SitePermissionType.entries.associateWith { it.defaultDecision },
    val autoRemoveUnusedPermissions: Boolean = true,
    val unusedPermissionDays: Int = 60,
    val clearOnExitEnabled: Boolean = false,
    val clearOnExit: ClearDataSelection = ClearDataSelection(),
    val warnSuspiciousDownloads: Boolean = true
) {
    fun defaultFor(type: SitePermissionType): PermissionDecision =
        permissionDefaults[type] ?: type.defaultDecision

    fun withDefault(type: SitePermissionType, decision: PermissionDecision): SiteSettingsPolicyConfig =
        copy(permissionDefaults = permissionDefaults + (type to decision))
}

data class SiteEntrySummary(
    val host: String,
    val origin: String,
    val hasStorageOrigin: Boolean,
    val storageUsageBytes: Long,
    val storageQuotaBytes: Long,
    val hasCookieHeader: Boolean,
    val permissions: List<SitePermissionRecord>,
    val hasOverrides: Boolean,
    val lastVisitedMs: Long
)

data class DownloadSecurityAssessment(
    val isSuspicious: Boolean,
    val isBlockedScheme: Boolean,
    val reason: String,
    val detectedExt: String
)

enum class ExternalIntentAction {
    ALLOW_IN_WEBVIEW,
    PROMPT_USER,
    BLOCK
}

data class ExternalIntentAssessment(
    val action: ExternalIntentAction,
    val scheme: String,
    val host: String,
    val displayTarget: String,
    val reason: String
)

enum class SiteSettingsSubSection(val title: String, val subtitle: String) {
    ALL_SITES("All Sites", "Search stored sites, permissions & overrides"),
    CONTENT_SETTINGS("Content Settings", "Cookies, JavaScript, pop-ups, sound & ads"),
    PERMISSIONS("Permissions", "Location, camera, mic, downloads & external apps"),
    BEHAVIOR_CLEANUP("Site Behavior & Cleanup", "Desktop mode, Clear on Exit & unused permissions")
}

/**
 * Pure Kotlin validation, origin safety, download assessment, external intent guard,
 * and unused-permission pruning utilities.
 */
object SiteSecurityValidator {

    private val DANGEROUS_DOWNLOAD_EXTENSIONS = setOf(
        "apk", "xapk", "apks", "aab", "dex", "so", "jar",
        "exe", "msi", "msp", "bat", "cmd", "ps1", "vbs", "vbe",
        "scr", "pif", "com", "hta", "wsf", "sh", "dmg", "pkg", "deb", "rpm"
    )

    private val DOCUMENT_OR_MEDIA_EXTENSIONS = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv",
        "jpg", "jpeg", "png", "gif", "webp", "mp4", "mkv", "mp3", "wav", "zip"
    )

    private val BLOCKED_EXTERNAL_SCHEMES = setOf(
        "javascript", "vbscript", "data", "blob", "file", "content", "about", "chrome", "devtools"
    )

    private val SAFE_PROMPT_SCHEMES = setOf(
        "tel", "mailto", "sms", "smsto", "geo", "market", "upi", "intent"
    )

    private val ALLOWED_DOWNLOAD_SCHEMES = setOf("http", "https")

    private val HOST_REGEX = Regex("^[a-z0-9](?:[a-z0-9.-]*[a-z0-9])?$")

    /**
     * Canonicalizes and validates a domain/host string from URLs or user input.
     * Returns empty string for invalid, blank, or non-network hosts.
     */
    fun normalizeAndValidateHost(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val extracted = try {
            if (trimmed.contains("://")) {
                val uri = URI(trimmed)
                val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
                if (scheme !in setOf("http", "https", "ws", "wss")) return ""
                uri.host.orEmpty()
            } else {
                val colonIdx = trimmed.indexOf(':')
                if (colonIdx > 0 && !trimmed.startsWith("[")) {
                    val afterColon = trimmed.substring(colonIdx + 1)
                    val portPart = afterColon.substringBefore('/').substringBefore('?').substringBefore('#')
                    if (portPart.isEmpty() || !portPart.all { it.isDigit() }) {
                        return ""
                    }
                }
                trimmed.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
            }
        } catch (_: Exception) {
            return ""
        }
        val clean = extracted.trim().lowercase(Locale.ROOT).removePrefix("www.").removeSuffix(".")
        if (clean.isEmpty() || clean.length > 253) return ""
        if (clean.contains("..") || clean.contains(' ')) return ""
        if (!HOST_REGEX.matches(clean) && clean != "::1" && !clean.startsWith("[")) return ""
        return clean
    }

    fun originForHost(host: String): String {
        val norm = normalizeAndValidateHost(host)
        return if (norm.isNotEmpty()) "https://$norm" else ""
    }

    /**
     * Prunes permission records whose [SitePermissionRecord.lastVisitedMs] exceeds [inactivityDays].
     * Returns the retained records and the count removed.
     * Never touches Android system permissions.
     */
    fun pruneUnusedPermissions(
        records: List<SitePermissionRecord>,
        enabled: Boolean,
        inactivityDays: Int,
        nowMs: Long
    ): Pair<List<SitePermissionRecord>, Int> {
        if (!enabled || records.isEmpty()) return records to 0
        val days = inactivityDays.coerceIn(7, 365)
        val cutoffMs = nowMs - days * 86_400_000L
        val kept = ArrayList<SitePermissionRecord>(records.size)
        var removed = 0
        for (rec in records) {
            if (rec.lastVisitedMs in 1L until cutoffMs) {
                removed++
            } else {
                kept.add(rec)
            }
        }
        return kept to removed
    }

    /**
     * Evaluates a download request using URL scheme, filename extensions (including double extensions),
     * and MIME type consistency — never trusting MIME alone.
     */
    fun assessDownload(url: String, fileName: String, mimeType: String?): DownloadSecurityAssessment {
        val trimmedUrl = url.trim()
        val uri = try {
            URI(trimmedUrl)
        } catch (_: Exception) {
            return DownloadSecurityAssessment(
                isSuspicious = true,
                isBlockedScheme = true,
                reason = "Invalid download URL.",
                detectedExt = ""
            )
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme !in ALLOWED_DOWNLOAD_SCHEMES) {
            return DownloadSecurityAssessment(
                isSuspicious = true,
                isBlockedScheme = true,
                reason = "Blocked non-web download scheme ($scheme).",
                detectedExt = ""
            )
        }

        val cleanName = fileName.trim().substringAfterLast('/').substringBefore('?').lowercase(Locale.ROOT)
        val urlPathName = uri.rawPath.orEmpty().substringAfterLast('/').lowercase(Locale.ROOT)
        val nameParts = cleanName.split('.').filter { it.isNotBlank() }
        val urlParts = urlPathName.split('.').filter { it.isNotBlank() }
        val ext = (if (nameParts.size >= 2) nameParts.last() else "").ifBlank {
            if (urlParts.size >= 2) urlParts.last() else ""
        }
        val prevExt = if (nameParts.size >= 3) nameParts[nameParts.size - 2] else ""
        val lowerMime = mimeType.orEmpty().lowercase(Locale.ROOT)

        if (ext in DANGEROUS_DOWNLOAD_EXTENSIONS) {
            val doubleExtNote = if (prevExt in DOCUMENT_OR_MEDIA_EXTENSIONS) {
                " Disguised double extension (.$prevExt.$ext)."
            } else ""
            return DownloadSecurityAssessment(
                isSuspicious = true,
                isBlockedScheme = false,
                reason = "Executable or installer file (.$ext) can harm your device.$doubleExtNote",
                detectedExt = ext
            )
        }

        val mimeSaysApk = lowerMime.contains("android.package-archive")
        val mimeSaysExec = lowerMime.contains("x-msdownload") ||
            lowerMime.contains("x-executable") ||
            lowerMime.contains("x-sh") ||
            lowerMime.contains("java-archive")
        if ((mimeSaysApk || mimeSaysExec) && ext !in DANGEROUS_DOWNLOAD_EXTENSIONS) {
            return DownloadSecurityAssessment(
                isSuspicious = true,
                isBlockedScheme = false,
                reason = "Server reports an executable/installer MIME type ($lowerMime) that does not match .$ext.",
                detectedExt = ext
            )
        }

        if (lowerMime.startsWith("image/") || lowerMime.startsWith("video/") || lowerMime.startsWith("audio/")) {
            // Normal media
            return DownloadSecurityAssessment(false, false, "", ext)
        }
        if (ext in DOCUMENT_OR_MEDIA_EXTENSIONS && lowerMime.contains("octet-stream")) {
            // Common CDN response, not executable by itself
            return DownloadSecurityAssessment(false, false, "", ext)
        }
        return DownloadSecurityAssessment(false, false, "", ext)
    }

    /**
     * Validates non-http(s) navigation intents before launching external apps.
     * Blocks script/file/data schemes outright and requires user confirmation for app links.
     */
    fun evaluateExternalIntent(rawUri: String, sourceHost: String): ExternalIntentAssessment {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) {
            return ExternalIntentAssessment(
                action = ExternalIntentAction.BLOCK,
                scheme = "",
                host = sourceHost,
                displayTarget = "",
                reason = "Empty link target."
            )
        }
        val scheme = trimmed.substringBefore(':', missingDelimiterValue = "").lowercase(Locale.ROOT)
        if (scheme == "http" || scheme == "https" || scheme == "about") {
            return ExternalIntentAssessment(
                action = ExternalIntentAction.ALLOW_IN_WEBVIEW,
                scheme = scheme,
                host = sourceHost,
                displayTarget = trimmed.take(120),
                reason = ""
            )
        }
        if (scheme.isEmpty() || scheme in BLOCKED_EXTERNAL_SCHEMES) {
            return ExternalIntentAssessment(
                action = ExternalIntentAction.BLOCK,
                scheme = scheme.ifEmpty { "unknown" },
                host = sourceHost,
                displayTarget = trimmed.take(80),
                reason = "Blocked unsafe link scheme (${scheme.ifEmpty { "unknown" }})."
            )
        }
        val label = when {
            scheme == "tel" -> "Phone dialer"
            scheme == "mailto" -> "Email app"
            scheme == "sms" || scheme == "smsto" -> "Messages app"
            scheme == "geo" -> "Maps app"
            scheme == "upi" -> "Payment (UPI) app"
            scheme == "market" -> "App store"
            scheme == "intent" -> "External app link"
            scheme in SAFE_PROMPT_SCHEMES -> "$scheme app"
            else -> "External app ($scheme://)"
        }
        return ExternalIntentAssessment(
            action = ExternalIntentAction.PROMPT_USER,
            scheme = scheme,
            host = sourceHost,
            displayTarget = label,
            reason = "${sourceHost.ifBlank { "This site" }} wants to open $label."
        )
    }

    /**
     * Honest list of Chrome-only site controls intentionally NOT exposed as fake toggles
     * because Android System WebView provides no public API for them.
     */
    val unsupportedChromeOnlyControls: List<String> = listOf(
        "USB, Serial Port, HID & NFC device access",
        "VR / AR sessions",
        "Background Sync & Auto-verify",
        "Third-party Sign-in (FedCM)",
        "Local Network device permission",
        "Per-site saved zoom levels (global text size only)",
        "Per-domain cookie counts & guaranteed single-domain cookie wipe"
    )
}
