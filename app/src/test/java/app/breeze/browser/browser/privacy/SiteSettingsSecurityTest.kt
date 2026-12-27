package app.breeze.browser.browser.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteSettingsSecurityTest {

    @Test
    fun normalizeAndValidateHostCanonicalizesValidAndRejectsInvalid() {
        assertEquals("example.com", SiteSecurityValidator.normalizeAndValidateHost("https://www.Example.COM/path?a=1"))
        assertEquals("docs.sub.domain.org", SiteSecurityValidator.normalizeAndValidateHost("http://docs.sub.domain.org:8443/home"))
        assertEquals("shop.example", SiteSecurityValidator.normalizeAndValidateHost("  WWW.SHOP.EXAMPLE.  "))

        assertEquals("", SiteSecurityValidator.normalizeAndValidateHost(""))
        assertEquals("", SiteSecurityValidator.normalizeAndValidateHost("   "))
        assertEquals("", SiteSecurityValidator.normalizeAndValidateHost("javascript:alert(1)"))
        assertEquals("", SiteSecurityValidator.normalizeAndValidateHost("bad host.com"))
        assertEquals("", SiteSecurityValidator.normalizeAndValidateHost("evil..com"))
        assertEquals("", SiteSecurityValidator.normalizeAndValidateHost("-invalid.com"))

        assertEquals("https://example.com", SiteSecurityValidator.originForHost("www.example.com"))
        assertEquals("", SiteSecurityValidator.originForHost("not valid"))
    }

    @Test
    fun pruneUnusedPermissionsRemovesOnlyExpiredRecordsWhenEnabled() {
        val dayMs = 86_400_000L
        val now = 200L * dayMs
        val oldRec = SitePermissionRecord(
            host = "stale.example",
            permission = SitePermissionType.CAMERA,
            decision = PermissionDecision.ALLOW,
            lastVisitedMs = now - 75L * dayMs,
            updatedAtMs = now - 75L * dayMs
        )
        val freshRec = SitePermissionRecord(
            host = "active.example",
            permission = SitePermissionType.MICROPHONE,
            decision = PermissionDecision.ALLOW,
            lastVisitedMs = now - 5L * dayMs,
            updatedAtMs = now - 5L * dayMs
        )
        val unvisitedRec = SitePermissionRecord(
            host = "manual.example",
            permission = SitePermissionType.LOCATION,
            decision = PermissionDecision.BLOCK,
            lastVisitedMs = 0L,
            updatedAtMs = now - 90L * dayMs
        )

        val all = listOf(oldRec, freshRec, unvisitedRec)

        // Disabled -> keeps all
        val (keptDisabled, removedDisabled) = SiteSecurityValidator.pruneUnusedPermissions(
            records = all,
            enabled = false,
            inactivityDays = 60,
            nowMs = now
        )
        assertEquals(3, keptDisabled.size)
        assertEquals(0, removedDisabled)

        // Enabled with 60 days -> removes stale.example only
        val (keptEnabled, removedEnabled) = SiteSecurityValidator.pruneUnusedPermissions(
            records = all,
            enabled = true,
            inactivityDays = 60,
            nowMs = now
        )
        assertEquals(1, removedEnabled)
        assertEquals(listOf("active.example", "manual.example"), keptEnabled.map { it.host })
    }

    @Test
    fun assessDownloadFlagsExecutablesDoubleExtensionsMimeMismatchesAndBlockedSchemes() {
        val apk = SiteSecurityValidator.assessDownload(
            url = "https://cdn.example.com/files/app.apk",
            fileName = "app.apk",
            mimeType = "application/vnd.android.package-archive"
        )
        assertTrue(apk.isSuspicious)
        assertFalse(apk.isBlockedScheme)
        assertEquals("apk", apk.detectedExt)

        val disguised = SiteSecurityValidator.assessDownload(
            url = "https://files.example.com/dl?id=1",
            fileName = "invoice.pdf.exe",
            mimeType = "application/octet-stream"
        )
        assertTrue(disguised.isSuspicious)
        assertFalse(disguised.isBlockedScheme)
        assertEquals("exe", disguised.detectedExt)
        assertTrue(disguised.reason.contains(".pdf.exe"))

        val mimeMismatch = SiteSecurityValidator.assessDownload(
            url = "https://dl.example.com/photo.png",
            fileName = "photo.png",
            mimeType = "application/vnd.android.package-archive"
        )
        assertTrue(mimeMismatch.isSuspicious)
        assertFalse(mimeMismatch.isBlockedScheme)

        val blockedJs = SiteSecurityValidator.assessDownload(
            url = "javascript:alert(1)",
            fileName = "file.txt",
            mimeType = "text/plain"
        )
        assertTrue(blockedJs.isSuspicious)
        assertTrue(blockedJs.isBlockedScheme)

        val blockedFile = SiteSecurityValidator.assessDownload(
            url = "file:///sdcard/secret.txt",
            fileName = "secret.txt",
            mimeType = "text/plain"
        )
        assertTrue(blockedFile.isSuspicious)
        assertTrue(blockedFile.isBlockedScheme)

        val cleanPdf = SiteSecurityValidator.assessDownload(
            url = "https://docs.example.com/report.pdf",
            fileName = "report.pdf",
            mimeType = "application/pdf"
        )
        assertFalse(cleanPdf.isSuspicious)
        assertFalse(cleanPdf.isBlockedScheme)

        val cleanMp4 = SiteSecurityValidator.assessDownload(
            url = "https://media.example.com/clip.mp4",
            fileName = "clip.mp4",
            mimeType = "video/mp4"
        )
        assertFalse(cleanMp4.isSuspicious)
        assertFalse(cleanMp4.isBlockedScheme)
    }

    @Test
    fun evaluateExternalIntentBlocksUnsafeSchemesAndPromptsOnAppLinks() {
        val blockedSchemes = listOf(
            "javascript:alert(1)",
            "file:///etc/passwd",
            "data:text/html,hi",
            "content://com.other/file",
            ""
        )
        for (uri in blockedSchemes) {
            val res = SiteSecurityValidator.evaluateExternalIntent(uri, "example.com")
            assertEquals("Expected BLOCK for $uri", ExternalIntentAction.BLOCK, res.action)
        }

        val promptSchemes = listOf(
            "tel:+1234567890" to "Phone dialer",
            "mailto:user@example.com" to "Email app",
            "upi://pay?pa=test@ybl" to "Payment (UPI) app",
            "intent://open/#Intent;scheme=app;end" to "External app link"
        )
        for ((uri, expectedLabel) in promptSchemes) {
            val res = SiteSecurityValidator.evaluateExternalIntent(uri, "shop.example")
            assertEquals(ExternalIntentAction.PROMPT_USER, res.action)
            assertEquals(expectedLabel, res.displayTarget)
        }

        val webRes = SiteSecurityValidator.evaluateExternalIntent("https://example.com/login", "example.com")
        assertEquals(ExternalIntentAction.ALLOW_IN_WEBVIEW, webRes.action)
    }

    @Test
    fun policyDefaultsClearSelectionAndHonestWebViewLimitsWorkAsExpected() {
        val policy = SiteSettingsPolicyConfig()
        assertFalse(policy.popupsAllowedDefault)
        assertTrue(policy.soundAllowedDefault)
        assertTrue(policy.warnSuspiciousDownloads)
        assertEquals(PermissionDecision.ASK, policy.defaultFor(SitePermissionType.LOCATION))
        assertEquals(PermissionDecision.ASK, policy.defaultFor(SitePermissionType.CAMERA))
        assertEquals(PermissionDecision.BLOCK, policy.defaultFor(SitePermissionType.NOTIFICATIONS))

        val updated = policy.withDefault(SitePermissionType.CAMERA, PermissionDecision.BLOCK)
        assertEquals(PermissionDecision.BLOCK, updated.defaultFor(SitePermissionType.CAMERA))

        assertFalse(ClearDataSelection().anySelected)
        assertTrue(ClearDataSelection(permissions = true).anySelected)

        val limits = SiteSecurityValidator.unsupportedChromeOnlyControls
        assertTrue(limits.any { it.contains("USB", ignoreCase = true) })
        assertTrue(limits.any { it.contains("FedCM", ignoreCase = true) })
        assertTrue(limits.any { it.contains("cookie", ignoreCase = true) })
    }
}
