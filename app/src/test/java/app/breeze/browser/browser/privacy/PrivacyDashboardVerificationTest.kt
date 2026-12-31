package app.breeze.browser.browser.privacy

import app.breeze.browser.browser.adblock.AdBlockConfiguration
import app.breeze.browser.browser.adblock.AdBlockPreset
import app.breeze.browser.browser.adblock.KotlinAdBlockEngine
import app.breeze.browser.browser.security.VaultStatus
import app.breeze.browser.data.BackupCategory
import app.breeze.browser.data.SiteConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyDashboardVerificationTest {

    @Test
    fun globalDashboardReflectsPresetCleanupAndHonestUnavailableFingerprinting() {
        val now = 1_000_000_000L
        val config = PrivacySettingsConfig().withPreset(PrivacyPreset.STRICT)
        val stats = PrivacyStatsSnapshot(
            trackersBlockedRef = 14L,
            paramsRemoved = 6L,
            signalsSent = 10L,
            httpsUpgrades = 3L,
            sslErrorsBlocked = 1L
        )

        val summary = GlobalPrivacyDashboardSummary.build(
            config = config,
            stats = stats,
            httpsOnlyMode = true,
            incognitoTabCount = 2,
            appLockEnabled = true,
            vaultStatus = VaultStatus.ENCRYPTED,
            lastCleanupAtMs = now - 5 * 60_000L,
            nowMs = now
        )

        assertEquals(PrivacyPreset.STRICT, summary.preset)
        assertEquals("14 blocked · 6 params", summary.trackingTile.value)
        assertEquals(PrivacySupportStatus.ACTIVE, summary.trackingTile.support)

        // Fingerprinting must report "Unavailable", never fake 0
        assertEquals("Unavailable", summary.fingerprintingTile.value)
        assertEquals(PrivacySupportStatus.UNAVAILABLE, summary.fingerprintingTile.support)

        assertEquals("HTTPS-Only (3)", summary.httpsTile.value)
        assertEquals("3P blocked", summary.cookiesTile.value)
        assertEquals("2 active", summary.privateModeTile.value)
        assertEquals("Keystore + App Lock", summary.passwordLockTile.value)
        assertEquals("5m ago", summary.lastCleanupLabel)

        assertEquals("Never", GlobalPrivacyDashboardSummary.formatCleanupTime(0L, now))
        assertEquals("Just now", GlobalPrivacyDashboardSummary.formatCleanupTime(now - 20_000L, now))
        assertEquals("Yesterday", GlobalPrivacyDashboardSummary.formatCleanupTime(now - 25 * 3_600_000L, now))
    }

    @Test
    fun capabilityMatrixMarksKeystoreVaultActiveAndPreservesHonestWebViewLimits() {
        val vaultItem = PrivacyCapabilityMatrix.items.first { it.id == "password_encryption" }
        assertEquals(PrivacySupportStatus.ACTIVE, vaultItem.status)
        assertTrue(vaultItem.detail.contains("AES-256-GCM"))

        val canvasItem = PrivacyCapabilityMatrix.items.first { it.id == "fp_canvas" }
        val webrtcItem = PrivacyCapabilityMatrix.items.first { it.id == "fp_webrtc" }
        assertEquals(PrivacySupportStatus.UNAVAILABLE, canvasItem.status)
        assertEquals(PrivacySupportStatus.UNAVAILABLE, webrtcItem.status)
    }

    @Test
    fun perSiteDashboardBuildsAccurateMetricsWithoutFabricatingPerSiteCounts() {
        val config = PrivacySettingsConfig().withPreset(PrivacyPreset.BALANCED)
        val stats = PrivacyStatsSnapshot(trackersBlockedRef = 9L, paramsRemoved = 4L)
        val perms = listOf(
            SitePermissionRecord(
                host = "meet.example.com",
                permission = SitePermissionType.CAMERA,
                decision = PermissionDecision.ALLOW,
                lastVisitedMs = 1000L,
                updatedAtMs = 1000L
            ),
            SitePermissionRecord(
                host = "meet.example.com",
                permission = SitePermissionType.MICROPHONE,
                decision = PermissionDecision.BLOCK,
                lastVisitedMs = 1000L,
                updatedAtMs = 1000L
            )
        )

        val snapshot = PerSiteDashboardBuilder.build(
            isHome = false,
            host = "https://meet.example.com/room",
            isHttps = true,
            isIncognito = false,
            adBlockGlobalEnabled = true,
            adBlockTemporarilyPausedHere = false,
            sessionAdsBlockedCount = 42L,
            privacyConfig = config,
            privacyStats = stats,
            siteConfig = SiteConfig(host = "meet.example.com", adBlockEnabled = true),
            sitePolicy = SiteSettingsPolicyConfig(),
            sitePermissions = perms
        )

        assertEquals("meet.example.com", snapshot.host)
        assertTrue(snapshot.adsSubtitle.contains("Session total: 42"))
        assertTrue(snapshot.adsSubtitle.contains("Per-site breakdown unavailable"))
        assertEquals(PrivacySupportStatus.ACTIVE, snapshot.adsSupport)
        assertEquals(PrivacySupportStatus.ACTIVE, snapshot.connectionSupport)
        assertEquals(PrivacySupportStatus.UNAVAILABLE, snapshot.fingerprintingSupport)
        assertEquals(PrivacySupportStatus.PARTIAL, snapshot.permissionsSupport)
        assertTrue(snapshot.permissionsSubtitle.contains("Camera: Allow"))
    }

    @Test
    fun existingAdBlockerPresetsAndBackupCategoriesRemainIntact() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = AdBlockPreset.NORMAL))
        assertEquals(AdBlockPreset.NORMAL, engine.currentPreset())

        // Regular BackupCategory never silently includes passwords/credentials
        assertFalse(BackupCategory.entries.any { it.name.contains("PASSWORD", ignoreCase = true) })
        assertFalse(BackupCategory.entries.any { it.name.contains("CREDENTIAL", ignoreCase = true) })
    }

    @Test
    fun certificateOverviewHandlesValidExpiredUnavailableAndHttpStatesHonestly() {
        val now = 1_700_000_000_000L
        val valid = PerSiteDashboardBuilder.evaluateCertificateOverview(
            isHome = false,
            isHttps = true,
            hasCertificate = true,
            issuedTo = "example.com",
            issuedBy = "Let's Encrypt E6",
            validNotBeforeMs = now - 10_000L,
            validNotAfterMs = now + 86_400_000L,
            nowMs = now
        )
        assertTrue(valid.available)
        assertEquals(CertificateValidityStatus.VALID, valid.validity)
        assertEquals("example.com", valid.domain)
        assertEquals("Let's Encrypt E6", valid.issuer)

        val expired = PerSiteDashboardBuilder.evaluateCertificateOverview(
            isHome = false,
            isHttps = true,
            hasCertificate = true,
            issuedTo = "expired.example.com",
            issuedBy = "Test CA",
            validNotBeforeMs = now - 100_000L,
            validNotAfterMs = now - 1_000L,
            nowMs = now
        )
        assertTrue(expired.available)
        assertEquals(CertificateValidityStatus.EXPIRED, expired.validity)
        assertEquals("Expired", expired.validityLabel)

        val missing = PerSiteDashboardBuilder.evaluateCertificateOverview(
            isHome = false,
            isHttps = true,
            hasCertificate = false,
            issuedTo = null,
            issuedBy = null,
            validNotBeforeMs = null,
            validNotAfterMs = null,
            nowMs = now
        )
        assertFalse(missing.available)
        assertEquals(CertificateValidityStatus.UNAVAILABLE, missing.validity)

        val http = PerSiteDashboardBuilder.evaluateCertificateOverview(
            isHome = false,
            isHttps = false,
            hasCertificate = false,
            issuedTo = null,
            issuedBy = null,
            validNotBeforeMs = null,
            validNotAfterMs = null,
            nowMs = now
        )
        assertFalse(http.available)
        assertEquals(CertificateValidityStatus.NOT_APPLICABLE, http.validity)
    }

    @Test
    fun compactPermissionSummaryMatchesSiteRecords() {
        assertEquals(
            "Default rules · Tap to manage in Site Settings",
            PerSiteDashboardBuilder.summarizePermissionsCompact(isHome = false, sitePermissions = emptyList())
        )
        val recs = listOf(
            SitePermissionRecord("example.com", SitePermissionType.LOCATION, PermissionDecision.ALLOW, 1L, 1L),
            SitePermissionRecord("example.com", SitePermissionType.CAMERA, PermissionDecision.BLOCK, 1L, 1L),
            SitePermissionRecord("example.com", SitePermissionType.MICROPHONE, PermissionDecision.BLOCK, 1L, 1L)
        )
        assertEquals(
            "1 allowed · 2 blocked",
            PerSiteDashboardBuilder.summarizePermissionsCompact(isHome = false, sitePermissions = recs)
        )
    }

    @Test
    fun adaptiveSecurityWindowLayoutCoversPortraitLandscapeAndDesktop() {
        // Portrait phone (e.g. 412x800dp) -> compact single-column vertical card
        val portrait = resolveSecurityWindowLayout(availableWidthDp = 412f, availableHeightDp = 800f)
        assertEquals(AdaptiveWindowMode.PORTRAIT_COMPACT, portrait.mode)
        assertFalse(portrait.useTwoColumns)
        assertFalse(portrait.pinFooterActions)
        assertTrue(portrait.cardMaxWidthDp <= 420)
        assertTrue(portrait.cardMaxHeightDp in 220..640)

        // Landscape phone (e.g. 844x390dp) -> compact centered vertical popup (not stretched across screen)
        val landscape = resolveSecurityWindowLayout(availableWidthDp = 844f, availableHeightDp = 390f)
        assertEquals(AdaptiveWindowMode.LANDSCAPE_COMPACT, landscape.mode)
        assertFalse(landscape.useTwoColumns)
        assertFalse(landscape.pinFooterActions)
        assertTrue(landscape.cardMaxHeightDp <= 374)
        assertTrue(landscape.cardMaxWidthDp in 280..368)

        // Ultra-short split-screen landscape (e.g. 640x270dp) -> safely bounded inside viewport
        val tinySplit = resolveSecurityWindowLayout(availableWidthDp = 640f, availableHeightDp = 270f)
        assertEquals(AdaptiveWindowMode.LANDSCAPE_COMPACT, tinySplit.mode)
        assertFalse(tinySplit.useTwoColumns)
        assertFalse(tinySplit.pinFooterActions)
        assertTrue(tinySplit.cardMaxHeightDp <= 254)
        assertTrue(tinySplit.cardMaxWidthDp <= 368)

        // Laptop / Desktop / Tablet UI (e.g. 1280x800dp) -> compact centered vertical popup
        val desktop = resolveSecurityWindowLayout(availableWidthDp = 1280f, availableHeightDp = 800f)
        assertEquals(AdaptiveWindowMode.DESKTOP_EXPANDED, desktop.mode)
        assertFalse(desktop.useTwoColumns)
        assertFalse(desktop.pinFooterActions)
        assertEquals(420, desktop.cardMaxWidthDp)
        assertTrue(desktop.cardMaxHeightDp in 280..640)
    }
}
