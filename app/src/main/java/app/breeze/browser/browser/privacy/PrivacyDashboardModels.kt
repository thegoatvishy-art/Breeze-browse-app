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
}
