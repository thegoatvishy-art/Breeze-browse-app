package app.breeze.browser.security

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.test.core.app.ApplicationProvider
import app.breeze.browser.browser.BreezeWebViewFactory
import app.breeze.browser.browser.MultiPartDownloader
import app.breeze.browser.browser.ProfileWebViewManager
import app.breeze.browser.browser.security.PasswordSecurityHelper
import app.breeze.browser.data.ArchivedTabEntry
import app.breeze.browser.data.ArchivedTabGroup
import app.breeze.browser.data.BackupCategory
import app.breeze.browser.data.BrowserStore
import app.breeze.browser.data.BrowserTab
import app.breeze.browser.data.MediaPreviewLoader
import app.breeze.browser.data.TabGroup
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Phase1SecurityRegressionTest {

    private lateinit var context: Context
    private lateinit var store: BrowserStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = BrowserStore(context)
    }

    @Test
    fun browserStore_excludesIncognitoFromOpenTabsAndRemapsActiveId() {
        val normalTab = BrowserTab(id = 10L, title = "Normal", url = "https://example.com", isIncognito = false)
        val incognitoTab = BrowserTab(id = 20L, title = "Private", url = "https://secret.example", isIncognito = true)

        store.saveOpenTabs(listOf(normalTab, incognitoTab), activeTabId = 20L)

        val loaded = store.loadOpenTabs()
        assertEquals(1, loaded.size)
        assertEquals(10L, loaded.first().id)
        assertFalse(loaded.first().isIncognito)
        assertEquals(10L, store.loadActiveTabId())

        assertFalse(store.appendTabToProfile("personal", incognitoTab))
        assertEquals(1, store.loadOpenTabs().size)
    }

    @Test
    fun browserStore_excludesIncognitoFromGroupsAndArchives() {
        val normalGroup = TabGroup(id = "g-norm", name = "Work", colorHex = 0xFF112233L, incognito = false)
        val privateGroup = TabGroup(id = "g-priv", name = "Private", colorHex = 0xFF445566L, incognito = true)
        store.saveTabGroups(listOf(normalGroup, privateGroup))
        val loadedGroups = store.loadTabGroups()
        assertEquals(listOf("g-norm"), loadedGroups.map { it.id })

        val normalArchived = ArchivedTabEntry("a1", "News", "https://news.example", isIncognito = false, isDesktopMode = false, archivedAtMs = 100L)
        val privateArchived = ArchivedTabEntry("a2", "Secret", "https://secret.example", isIncognito = true, isDesktopMode = false, archivedAtMs = 200L)
        store.saveArchivedTabs(listOf(normalArchived, privateArchived))
        assertEquals(listOf("a1"), store.loadArchivedTabs().map { it.id })

        val mixedArchivedGroup = ArchivedTabGroup(
            id = "ag-mixed",
            name = "Mixed",
            colorHex = 0xFF111111L,
            incognito = false,
            tabs = listOf(normalArchived, privateArchived),
            archivedAtMs = 300L
        )
        val privateOnlyArchivedGroup = ArchivedTabGroup(
            id = "ag-priv",
            name = "PrivateGroup",
            colorHex = 0xFF222222L,
            incognito = true,
            tabs = listOf(privateArchived),
            archivedAtMs = 400L
        )
        val allIncognitoInNormalGroup = ArchivedTabGroup(
            id = "ag-empty",
            name = "Hidden",
            colorHex = 0xFF333333L,
            incognito = false,
            tabs = listOf(privateArchived),
            archivedAtMs = 500L
        )
        store.saveArchivedGroups(listOf(mixedArchivedGroup, privateOnlyArchivedGroup, allIncognitoInNormalGroup))
        val loadedArchivedGroups = store.loadArchivedGroups()
        assertEquals(listOf("ag-mixed"), loadedArchivedGroups.map { it.id })
        assertEquals(listOf("a1"), loadedArchivedGroups.first().tabs.map { it.id })
    }

    @Test
    fun browserStore_backupExportAndImportExcludeAllIncognitoData() {
        val normalTab = BrowserTab(id = 1L, title = "Home", url = "https://normal.example", isIncognito = false)
        val privateTab = BrowserTab(id = 2L, title = "Secret", url = "https://incognito.example", isIncognito = true)
        val normalGroup = TabGroup(id = "gn", name = "Normal", colorHex = 0xFF123456L, incognito = false)
        val privateGroup = TabGroup(id = "gp", name = "SecretGroup", colorHex = 0xFF654321L, incognito = true)
        val normalArchived = ArchivedTabEntry("an", "Old", "https://old.example", isIncognito = false, isDesktopMode = false, archivedAtMs = 1L)
        val privateArchived = ArchivedTabEntry("ap", "OldSecret", "https://old-secret.example", isIncognito = true, isDesktopMode = false, archivedAtMs = 2L)
        val mixedArchivedGroup = ArchivedTabGroup("agn", "Mixed", 0xFF111111L, incognito = false, tabs = listOf(normalArchived, privateArchived), archivedAtMs = 3L)
        val privateArchivedGroup = ArchivedTabGroup("agp", "SecretArch", 0xFF222222L, incognito = true, tabs = listOf(privateArchived), archivedAtMs = 4L)

        val exported = store.exportBackupJson(
            selectedCategories = setOf(BackupCategory.TABS, BackupCategory.TAB_GROUPS, BackupCategory.ARCHIVED_TABS),
            tabs = listOf(normalTab, privateTab),
            tabGroups = listOf(normalGroup, privateGroup),
            archivedTabs = listOf(normalArchived, privateArchived),
            archivedGroups = listOf(mixedArchivedGroup, privateArchivedGroup)
        )
        assertFalse(exported.contains("incognito.example"))
        assertFalse(exported.contains("SecretGroup"))
        assertFalse(exported.contains("old-secret.example"))
        assertFalse(exported.contains("SecretArch"))
        assertTrue(exported.contains("normal.example"))

        // Import crafted backup containing incognito records and verify they are stripped.
        val crafted = JSONObject()
            .put("version", 2)
            .put(
                "tabs",
                JSONArray()
                    .put(JSONObject().put("id", 101L).put("title", "Ok").put("url", "https://ok.example").put("isIncognito", false))
                    .put(JSONObject().put("id", 102L).put("title", "Bad").put("url", "https://bad-incog.example").put("isIncognito", true))
            )
            .put(
                "tabGroups",
                JSONArray()
                    .put(JSONObject().put("id", "g1").put("name", "OkG").put("colorHex", 0xFF0000L).put("incognito", false))
                    .put(JSONObject().put("id", "g2").put("name", "BadG").put("colorHex", 0xFF0000L).put("incognito", true))
            )
            .put(
                "archivedTabs",
                JSONArray()
                    .put(JSONObject().put("id", "at1").put("title", "OkA").put("url", "https://oka.example").put("isIncognito", false).put("isDesktopMode", false).put("archivedAtMs", 1L))
                    .put(JSONObject().put("id", "at2").put("title", "BadA").put("url", "https://bada.example").put("isIncognito", true).put("isDesktopMode", false).put("archivedAtMs", 2L))
            )
            .put(
                "archivedGroups",
                JSONArray()
                    .put(
                        JSONObject()
                            .put("id", "ag1")
                            .put("name", "MixedG")
                            .put("colorHex", 0xFF0000L)
                            .put("incognito", false)
                            .put("archivedAtMs", 10L)
                            .put(
                                "tabs",
                                JSONArray()
                                    .put(JSONObject().put("id", "at1").put("title", "OkA").put("url", "https://oka.example").put("isIncognito", false).put("isDesktopMode", false).put("archivedAtMs", 1L))
                                    .put(JSONObject().put("id", "at2").put("title", "BadA").put("url", "https://bada.example").put("isIncognito", true).put("isDesktopMode", false).put("archivedAtMs", 2L))
                            )
                    )
                    .put(
                        JSONObject()
                            .put("id", "ag2")
                            .put("name", "BadArchG")
                            .put("colorHex", 0xFF0000L)
                            .put("incognito", true)
                            .put("archivedAtMs", 11L)
                            .put("tabs", JSONArray())
                    )
            )

        val imported = store.importBackupJson(
            crafted.toString(),
            selectedCategories = setOf(BackupCategory.TABS, BackupCategory.TAB_GROUPS, BackupCategory.ARCHIVED_TABS)
        )
        assertTrue(imported.ok)
        assertEquals(listOf("https://ok.example"), imported.tabs?.map { it.url })
        assertEquals(listOf("g1"), imported.tabGroups?.map { it.id })
        assertEquals(listOf("at1"), imported.archivedTabs?.map { it.id })
        assertEquals(listOf("ag1"), imported.archivedGroups?.map { it.id })
        assertEquals(listOf("at1"), imported.archivedGroups?.first()?.tabs?.map { it.id })
    }

    @Test
    fun profileWebViewManager_neverFallsBackToSharedStorageForIsolatedContexts() {
        var defaultCookieCalls = 0
        var defaultStorageCalls = 0
        val defaultCookieProvider: () -> CookieManager? = {
            defaultCookieCalls++
            CookieManager.getInstance()
        }
        val defaultStorageProvider: () -> WebStorage? = {
            defaultStorageCalls++
            WebStorage.getInstance()
        }

        // Legacy WebView without MULTI_PROFILE: isolated contexts MUST return null without calling default provider
        val isolatedCases = listOf(
            "personal" to true,
            ProfileWebViewManager.PRIVATE_PROFILE_ID to true,
            ProfileWebViewManager.GUEST_PROFILE_ID to false,
            "work_profile" to false
        )
        for ((profileId, isIncognito) in isolatedCases) {
            assertNull(
                ProfileWebViewManager.isolatedCookieManagerOrNull(
                    profileId = profileId,
                    isIncognito = isIncognito,
                    multiProfileSupported = false,
                    profileProvider = { _, _ -> null },
                    defaultCookieManagerProvider = defaultCookieProvider
                )
            )
            assertNull(
                ProfileWebViewManager.isolatedWebStorageOrNull(
                    profileId = profileId,
                    isIncognito = isIncognito,
                    multiProfileSupported = false,
                    profileProvider = { _, _ -> null },
                    defaultWebStorageProvider = defaultStorageProvider
                )
            )
            // Also when MULTI_PROFILE is advertised but ProfileStore returns null
            assertNull(
                ProfileWebViewManager.isolatedCookieManagerOrNull(
                    profileId = profileId,
                    isIncognito = isIncognito,
                    multiProfileSupported = true,
                    profileProvider = { _, _ -> null },
                    defaultCookieManagerProvider = defaultCookieProvider
                )
            )
            assertNull(
                ProfileWebViewManager.isolatedWebStorageOrNull(
                    profileId = profileId,
                    isIncognito = isIncognito,
                    multiProfileSupported = true,
                    profileProvider = { _, _ -> null },
                    defaultWebStorageProvider = defaultStorageProvider
                )
            )
        }
        assertEquals(0, defaultCookieCalls)
        assertEquals(0, defaultStorageCalls)

        // Default Personal profile still uses default provider cleanly
        assertNotNull(
            ProfileWebViewManager.isolatedCookieManagerOrNull(
                profileId = "personal",
                isIncognito = false,
                multiProfileSupported = false,
                profileProvider = { _, _ -> null },
                defaultCookieManagerProvider = defaultCookieProvider
            )
        )
        assertNotNull(
            ProfileWebViewManager.isolatedWebStorageOrNull(
                profileId = "personal",
                isIncognito = false,
                multiProfileSupported = false,
                profileProvider = { _, _ -> null },
                defaultWebStorageProvider = defaultStorageProvider
            )
        )
        assertEquals(1, defaultCookieCalls)
        assertEquals(1, defaultStorageCalls)
    }

    @Test
    fun multiPartDownloader_scopesCookiesStrictlyByOrigin() {
        assertNotEquals(
            MultiPartDownloader.originKey("https://example.com/a"),
            MultiPartDownloader.originKey("http://example.com/a")
        )
        assertNotEquals(
            MultiPartDownloader.originKey("https://example.com:443/a"),
            MultiPartDownloader.originKey("https://example.com:8443/a")
        )
        assertEquals(
            MultiPartDownloader.originKey("https://example.com/a"),
            MultiPartDownloader.originKey("https://example.com:443/b")
        )

        assertTrue(
            MultiPartDownloader.shouldAttachCookieForReferer(
                targetUrl = "https://cdn.example.com/video.mkv",
                referer = "https://cdn.example.com/watch"
            )
        )
        assertFalse(
            MultiPartDownloader.shouldAttachCookieForReferer(
                targetUrl = "https://b.example.com/video.mkv",
                referer = "https://a.example.com/watch"
            )
        )
        assertFalse(
            MultiPartDownloader.shouldAttachCookieForReferer(
                targetUrl = "http://example.com/file.bin",
                referer = "https://example.com/page"
            )
        )
        assertFalse(
            MultiPartDownloader.shouldAttachCookieForReferer(
                targetUrl = "https://example.com:8443/file.bin",
                referer = "https://example.com/page"
            )
        )
        assertFalse(
            MultiPartDownloader.shouldAttachCookieForReferer(
                targetUrl = "https://other.org/file.bin",
                referer = "https://example.com/page"
            )
        )
    }

    @Test
    fun mediaPreviewLoader_separatesProfileCacheKeysAndDisablesEphemeralCaching() {
        val url = "https://media.example.com/thumb.jpg"
        val personalKey = MediaPreviewLoader.cacheKeyFor(url, profileId = "personal", isIncognito = false)
        val workKey = MediaPreviewLoader.cacheKeyFor(url, profileId = "work", isIncognito = false)
        val incogKey = MediaPreviewLoader.cacheKeyFor(url, profileId = "personal", isIncognito = true)

        assertNotEquals(personalKey, workKey)
        assertNotEquals(personalKey, incogKey)
        assertNotEquals(workKey, incogKey)

        assertTrue(MediaPreviewLoader.shouldCacheInMemory("personal", isIncognito = false))
        assertTrue(MediaPreviewLoader.shouldCacheInMemory("work", isIncognito = false))
        assertFalse(MediaPreviewLoader.shouldCacheInMemory("personal", isIncognito = true))
        assertFalse(MediaPreviewLoader.shouldCacheInMemory(ProfileWebViewManager.PRIVATE_PROFILE_ID, isIncognito = true))
        assertFalse(MediaPreviewLoader.shouldCacheInMemory(ProfileWebViewManager.GUEST_PROFILE_ID, isIncognito = false))

        assertNull(MediaPreviewLoader.getCached(url, profileId = "personal", isIncognito = true))
        assertNull(MediaPreviewLoader.getCached(url, profileId = ProfileWebViewManager.GUEST_PROFILE_ID, isIncognito = false))
    }

    @Test
    fun webMessageOriginValidator_enforcesMainFrameExactOriginAndHttps() {
        val verify = BreezeWebViewFactory.WebMessageOriginValidator::verify

        // Valid HTTPS main-frame origin returns normalized native host
        assertEquals(
            "example.com",
            verify("https://example.com", true, "https://example.com:443", true)
        )
        assertEquals(
            "example.com:8443",
            verify("https://example.com:8443", true, "https://example.com:8443", true)
        )
        // Reject subframe
        assertNull(verify("https://example.com", false, "https://example.com:443", true))
        // Reject mismatched/spoofed origin
        assertNull(verify("https://evil.com", true, "https://example.com:443", true))
        assertNull(verify("https://www.example.com", true, "https://example.com:443", true))
        // Reject port mismatch
        assertNull(verify("https://example.com:8443", true, "https://example.com:443", true))
        // Reject HTTP and unsafe schemes when HTTPS is required
        assertNull(verify("http://example.com", true, "http://example.com:80", true))
        assertNull(verify("http://example.com", true, "https://example.com:443", true))
        assertNull(verify("file:///etc/passwd", true, "https://example.com:443", true))
        assertNull(verify("javascript:alert(1)", true, "https://example.com:443", true))
        // Allow HTTP for non-password bridges only when exact match and main frame
        assertEquals(
            "example.com",
            verify("http://example.com", true, "http://example.com:80", false)
        )
    }

    @Test
    fun passwordSecurityHelper_enforcesExactHttpsSchemeAndPort() {
        assertTrue(PasswordSecurityHelper.isStrictOriginMatch("example.com", "https://example.com/login"))
        assertTrue(PasswordSecurityHelper.isStrictOriginMatch("https://example.com:8443", "https://example.com:8443/login"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("http://example.com", "https://example.com/login"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("example.com", "https://example.com:8443/login"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("example.com:8443", "https://example.com/login"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("example.com", "https://sub.example.com/login"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("example.com", "https://notexample.com/login"))

        assertEquals("example.com:8443", PasswordSecurityHelper.normalizeCredentialHost("https://www.example.com:8443/signin"))
        assertEquals("example.com", PasswordSecurityHelper.normalizeCredentialHost("https://www.example.com:443/signin"))
    }
}
