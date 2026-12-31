package app.breeze.browser.browser.privacy

import app.breeze.browser.browser.security.VaultStatus
import app.breeze.browser.data.SiteConfig

/**
 * Pure Kotlin summary models for Global and Per-Site Privacy Dashboards.
 * Designed so UI rendering and JVM verification tests share identical truth logic
 * (no fabricated zeros for unsupported WebView metrics).
 */
data class DashboardStatusTile(
    val title: String,
    val value: String,
    val support: PrivacySupportStatus
)

data class GlobalPrivacyDashboardSummary(
    val preset: PrivacyPreset,
    val trackingTile: DashboardStatusTile,
    val fingerprintingTile: DashboardStatusTile,
    val httpsTile: DashboardStatusTile,
    val cookiesTile: DashboardStatusTile,
    val privateModeTile: DashboardStatusTile,
    val passwordLockTile: DashboardStatusTile,
    val lastCleanupLabel: String
) {
    val allTiles: List<DashboardStatusTile>
        get() = listOf(
            trackingTile,
            fingerprintingTile,
            httpsTile,
            cookiesTile,
            privateModeTile,
            passwordLockTile,
            DashboardStatusTile(
                title = "Last cleanup",
                value = lastCleanupLabel,
                support = if (lastCleanupLabel == "Never") PrivacySupportStatus.PARTIAL else PrivacySupportStatus.ACTIVE
            )
        )

    companion object {
        fun formatCleanupTime(lastCleanupAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
            if (lastCleanupAtMs <= 0L) return "Never"
            val diffMs = (nowMs - lastCleanupAtMs).coerceAtLeast(0L)
            val mins = diffMs / 60_000L
            val hrs = mins / 60L
            val days = hrs / 24L
            return when {
                mins < 1L -> "Just now"
                mins < 60L -> "${mins}m ago"
                hrs < 24L -> "${hrs}h ago"
                days == 1L -> "Yesterday"
                else -> "${days}d ago"
            }
        }

        fun build(
            config: PrivacySettingsConfig,
            stats: PrivacyStatsSnapshot,
            httpsOnlyMode: Boolean,
            incognitoTabCount: Int,
            appLockEnabled: Boolean,
            vaultStatus: VaultStatus,
            lastCleanupAtMs: Long,
            nowMs: Long = System.currentTimeMillis()
        ): GlobalPrivacyDashboardSummary {
            val trackingActive = config.urlCleanerEnabled || stats.trackersBlockedRef > 0L
            val trackingVal = "${stats.trackersBlockedRef} blocked · ${stats.paramsRemoved} params"

            val fpVal = "Unavailable"
            val httpsVal = if (httpsOnlyMode) {
                "HTTPS-Only (${stats.httpsUpgrades})"
            } else {
                "Standard (${stats.httpsUpgrades})"
            }
            val cookiesVal = if (config.blockThirdPartyCookies) "3P blocked" else "Standard"
            val privateVal = if (incognitoTabCount > 0) {
                "$incognitoTabCount active"
            } else {
                "Isolated ready"
            }
            val pwLockVal = when (vaultStatus) {
                VaultStatus.KEY_INVALIDATED -> "Key invalidated"
                VaultStatus.MIGRATION_FAILED -> "Check vault"
                else -> if (appLockEnabled) "Keystore + App Lock" else "Keystore AES-256"
            }
            val pwSupport = when (vaultStatus) {
                VaultStatus.KEY_INVALIDATED, VaultStatus.MIGRATION_FAILED -> PrivacySupportStatus.PARTIAL
                else -> PrivacySupportStatus.ACTIVE
            }

            return GlobalPrivacyDashboardSummary(
                preset = config.preset,
                trackingTile = DashboardStatusTile(
                    title = "Tracking",
                    value = trackingVal,
                    support = if (trackingActive) PrivacySupportStatus.ACTIVE else PrivacySupportStatus.PARTIAL
                ),
                fingerprintingTile = DashboardStatusTile(
                    title = "Fingerprinting",
                    value = fpVal,
                    support = PrivacySupportStatus.UNAVAILABLE
                ),
                httpsTile = DashboardStatusTile(
                    title = "HTTPS",
                    value = httpsVal,
                    support = if (httpsOnlyMode) PrivacySupportStatus.ACTIVE else PrivacySupportStatus.PARTIAL
                ),
                cookiesTile = DashboardStatusTile(
                    title = "Cookies",
                    value = cookiesVal,
                    support = if (config.blockThirdPartyCookies) PrivacySupportStatus.ACTIVE else PrivacySupportStatus.PARTIAL
                ),
                privateModeTile = DashboardStatusTile(
                    title = "Private Mode",
                    value = privateVal,
                    support = PrivacySupportStatus.PARTIAL
                ),
                passwordLockTile = DashboardStatusTile(
                    title = "Password Lock",
                    value = pwLockVal,
                    support = pwSupport
                ),
                lastCleanupLabel = formatCleanupTime(lastCleanupAtMs, nowMs)
            )
        }
    }
}

data class PerSiteDashboardSnapshot(
    val host: String,
    val isHttps: Boolean,
    val isIncognito: Boolean,
    val adsSubtitle: String,
    val adsSupport: PrivacySupportStatus,
    val trackersSubtitle: String,
    val trackersSupport: PrivacySupportStatus,
    val connectionSubtitle: String,
    val connectionSupport: PrivacySupportStatus,
    val cookiesAndRedirectsSubtitle: String,
    val cookiesAndRedirectsSupport: PrivacySupportStatus,
    val fingerprintingSubtitle: String,
    val fingerprintingSupport: PrivacySupportStatus,
    val permissionsSubtitle: String,
    val permissionsSupport: PrivacySupportStatus
)

object PerSiteDashboardBuilder {
    fun build(
        isHome: Boolean,
        host: String,
        isHttps: Boolean,
        isIncognito: Boolean,
        adBlockGlobalEnabled: Boolean,
        adBlockTemporarilyPausedHere: Boolean,
        sessionAdsBlockedCount: Long,
        privacyConfig: PrivacySettingsConfig,
        privacyStats: PrivacyStatsSnapshot,
        siteConfig: SiteConfig?,
        sitePolicy: SiteSettingsPolicyConfig,
        sitePermissions: List<SitePermissionRecord>
    ): PerSiteDashboardSnapshot {
        val effectiveSiteAdBlock = adBlockGlobalEnabled &&
            !adBlockTemporarilyPausedHere &&
            siteConfig?.adBlockEnabled != false
        val normHost = if (host.isNotBlank()) SiteSecurityValidator.normalizeAndValidateHost(host) else ""
        val siteOv = if (normHost.isNotEmpty()) privacyConfig.perSiteOverrides[normHost] else null
        val thirdPartyCookiesBlocked = isIncognito ||
            (siteConfig?.thirdPartyCookiesAllowed?.let { !it }
                ?: (siteOv?.allowThirdPartyCookies?.let { !it } ?: privacyConfig.blockThirdPartyCookies))
        val popupsAllowedHere = siteConfig?.popupsAllowed ?: sitePolicy.popupsAllowedDefault
        val urlCleanerActiveHere = privacyConfig.urlCleanerEnabled && siteOv?.urlCleanerDisabled != true

        val permissionSummary = if (sitePermissions.isEmpty()) {
            "Default (${sitePolicy.permissionDefaults.size} categories)"
        } else {
            sitePermissions.take(3).joinToString(" · ") { "${it.permission.title}: ${it.decision.label}" }
        }

        return PerSiteDashboardSnapshot(
            host = normHost,
            isHttps = isHttps,
            isIncognito = isIncognito,
            adsSubtitle = if (effectiveSiteAdBlock) {
                "Session total: $sessionAdsBlockedCount · Per-site breakdown unavailable"
            } else {
                "Paused on this site · Session total: $sessionAdsBlockedCount"
            },
            adsSupport = if (effectiveSiteAdBlock) PrivacySupportStatus.ACTIVE else PrivacySupportStatus.PARTIAL,
            trackersSubtitle = "Session trackers: ${privacyStats.trackersBlockedRef} · Params cleaned: ${privacyStats.paramsRemoved}" +
                if (!urlCleanerActiveHere) " (cleaner off here)" else "",
            trackersSupport = if (adBlockGlobalEnabled || urlCleanerActiveHere) PrivacySupportStatus.ACTIVE else PrivacySupportStatus.PARTIAL,
            connectionSubtitle = when {
                isHome -> "Local browser home page"
                isHttps -> "Encrypted HTTPS · strict SSL error blocking active"
                else -> "Not encrypted (HTTP) · strict cert check on HTTPS"
            },
            connectionSupport = if (isHome || isHttps) PrivacySupportStatus.ACTIVE else PrivacySupportStatus.PARTIAL,
            cookiesAndRedirectsSubtitle = "${if (thirdPartyCookiesBlocked) "3P cookies blocked" else "3P cookies allowed"} · ${if (popupsAllowedHere) "Popups allowed" else "Popups blocked"}",
            cookiesAndRedirectsSupport = if (thirdPartyCookiesBlocked && !popupsAllowedHere) PrivacySupportStatus.ACTIVE else PrivacySupportStatus.PARTIAL,
            fingerprintingSubtitle = "Unavailable · System WebView lacks native Canvas/WebRTC APIs",
            fingerprintingSupport = PrivacySupportStatus.UNAVAILABLE,
            permissionsSubtitle = permissionSummary,
            permissionsSupport = if (sitePermissions.any { it.decision == PermissionDecision.ALLOW }) {
                PrivacySupportStatus.PARTIAL
            } else {
                PrivacySupportStatus.ACTIVE
            }
        )
    }

    fun summarizePermissionsCompact(
        isHome: Boolean,
        sitePermissions: List<SitePermissionRecord>
    ): String {
        if (isHome) return "Manage default site rules in Site Settings"
        if (sitePermissions.isEmpty()) return "Default rules · Tap to manage in Site Settings"
        val allowed = sitePermissions.count { it.decision == PermissionDecision.ALLOW }
        val blocked = sitePermissions.count { it.decision == PermissionDecision.BLOCK }
        val customDetails = sitePermissions.take(2).joinToString(" · ") { "${it.permission.title}: ${it.decision.label}" }
        return if (sitePermissions.size <= 2) {
            customDetails
        } else {
            val parts = buildList {
                if (allowed > 0) add("$allowed allowed")
                if (blocked > 0) add("$blocked blocked")
                val ask = sitePermissions.size - allowed - blocked
                if (ask > 0) add("$ask ask")
            }
            parts.joinToString(" · ")
        }
    }

    fun evaluateCertificateOverview(
        isHome: Boolean,
        isHttps: Boolean,
        hasCertificate: Boolean,
        issuedTo: String?,
        issuedBy: String?,
        validNotBeforeMs: Long?,
        validNotAfterMs: Long?,
        nowMs: Long = System.currentTimeMillis()
    ): CertificateOverviewInfo {
        if (isHome) {
            return CertificateOverviewInfo(
                available = false,
                validity = CertificateValidityStatus.NOT_APPLICABLE,
                validityLabel = "Built-in page · No TLS certificate",
                domain = null,
                issuer = null,
                validNotAfterMs = null
            )
        }
        if (!isHttps) {
            return CertificateOverviewInfo(
                available = false,
                validity = CertificateValidityStatus.NOT_APPLICABLE,
                validityLabel = "Not encrypted (HTTP)",
                domain = null,
                issuer = null,
                validNotAfterMs = null
            )
        }
        if (!hasCertificate) {
            return CertificateOverviewInfo(
                available = false,
                validity = CertificateValidityStatus.UNAVAILABLE,
                validityLabel = "Unavailable from WebView",
                domain = null,
                issuer = null,
                validNotAfterMs = null
            )
        }
        val validity = when {
            validNotAfterMs != null && nowMs > validNotAfterMs -> CertificateValidityStatus.EXPIRED
            validNotBeforeMs != null && nowMs < validNotBeforeMs -> CertificateValidityStatus.NOT_YET_VALID
            else -> CertificateValidityStatus.VALID
        }
        val validityLabel = when (validity) {
            CertificateValidityStatus.VALID -> "Valid"
            CertificateValidityStatus.EXPIRED -> "Expired"
            CertificateValidityStatus.NOT_YET_VALID -> "Not yet valid"
            else -> "Unavailable"
        }
        return CertificateOverviewInfo(
            available = true,
            validity = validity,
            validityLabel = validityLabel,
            domain = issuedTo?.trim()?.takeIf { it.isNotEmpty() },
            issuer = issuedBy?.trim()?.takeIf { it.isNotEmpty() },
            validNotAfterMs = validNotAfterMs
        )
    }
}

data class TabSecurityTelemetry(
    val mixedContentCount: Int = 0,
    val mixedContentBlockedCount: Int = 0,
    val sslWarningCount: Int = 0,
    val lastSslWarningReason: String = ""
)

enum class CertificateValidityStatus {
    VALID,
    EXPIRED,
    NOT_YET_VALID,
    UNAVAILABLE,
    NOT_APPLICABLE
}

data class CertificateOverviewInfo(
    val available: Boolean,
    val validity: CertificateValidityStatus,
    val validityLabel: String,
    val domain: String?,
    val issuer: String?,
    val validNotAfterMs: Long?
)

enum class AdaptiveWindowMode {
    PORTRAIT_COMPACT,
    LANDSCAPE_COMPACT,
    DESKTOP_EXPANDED
}

data class SecurityWindowLayoutSpec(
    val mode: AdaptiveWindowMode,
    val useTwoColumns: Boolean,
    val pinFooterActions: Boolean,
    val cardMaxWidthDp: Int,
    val cardMaxHeightDp: Int,
    val cardCornerRadiusDp: Int
)

fun resolveSecurityWindowLayout(
    availableWidthDp: Float,
    availableHeightDp: Float
): SecurityWindowLayoutSpec {
    val safeW = availableWidthDp.coerceAtLeast(280f)
    val safeH = availableHeightDp.coerceAtLeast(220f)
    val mode = when {
        safeW >= 600f && safeH >= 500f -> AdaptiveWindowMode.DESKTOP_EXPANDED
        safeW > safeH && safeW >= 480f -> AdaptiveWindowMode.LANDSCAPE_COMPACT
        safeH < 500f && safeW >= 480f -> AdaptiveWindowMode.LANDSCAPE_COMPACT
        else -> AdaptiveWindowMode.PORTRAIT_COMPACT
    }
    return when (mode) {
        AdaptiveWindowMode.DESKTOP_EXPANDED -> SecurityWindowLayoutSpec(
            mode = mode,
            useTwoColumns = false,
            pinFooterActions = false,
            cardMaxWidthDp = 420,
            cardMaxHeightDp = (safeH - 32f).toInt().coerceIn(280, 640),
            cardCornerRadiusDp = 24
        )
        AdaptiveWindowMode.LANDSCAPE_COMPACT -> SecurityWindowLayoutSpec(
            mode = mode,
            useTwoColumns = false,
            pinFooterActions = false,
            cardMaxWidthDp = (safeW - 24f).toInt().coerceIn(280, 368),
            cardMaxHeightDp = (safeH - 16f).toInt().coerceIn(210, 440),
            cardCornerRadiusDp = 22
        )
        AdaptiveWindowMode.PORTRAIT_COMPACT -> SecurityWindowLayoutSpec(
            mode = mode,
            useTwoColumns = false,
            pinFooterActions = false,
            cardMaxWidthDp = (safeW - 24f).toInt().coerceIn(280, 420),
            cardMaxHeightDp = (safeH - 24f).toInt().coerceIn(220, 640),
            cardCornerRadiusDp = 24
        )
    }
}
