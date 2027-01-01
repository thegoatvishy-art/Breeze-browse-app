package app.breeze.browser.browser.security

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import app.breeze.browser.browser.BreezeWebViewFactory
import app.breeze.browser.browser.MultiPartDownloader
import app.breeze.browser.browser.TabPreviewCache
import app.breeze.browser.data.AppUpdater
import app.breeze.browser.data.BoundedStreamReader
import app.breeze.browser.data.FaviconLoader
import app.breeze.browser.data.MediaPreviewLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.StringReader
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SecurityAndHardeningTest {

    @Test
    fun isPathInsideDir_blocksPrefixBypassAndTraversal() {
        val tempRoot = kotlin.io.path.createTempDirectory(prefix = "breeze_sec_").toFile()
        try {
            val allowedDir = File(tempRoot, "saved_pages").apply { mkdirs() }
            val evilSibling = File(tempRoot, "saved_pages_evil").apply { mkdirs() }
            val validFile = File(allowedDir, "article.mht").apply { writeText("ok") }
            val evilFile = File(evilSibling, "steal.mht").apply { writeText("nope") }
            val traversal = File(allowedDir, "../saved_pages_evil/steal.mht")

            assertTrue(BreezeWebViewFactory.isPathInsideDir(validFile, allowedDir))
            assertFalse("Prefix sibling dir must be rejected", BreezeWebViewFactory.isPathInsideDir(evilFile, allowedDir))
            assertFalse("Dot-dot traversal must be rejected", BreezeWebViewFactory.isPathInsideDir(traversal, allowedDir))
            assertFalse("Directory itself must be rejected", BreezeWebViewFactory.isPathInsideDir(allowedDir, allowedDir))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun sanitizeTranslateLang_blocksQueryInjection() {
        assertEquals("en", BreezeWebViewFactory.sanitizeTranslateLang("en"))
        assertEquals("pt-BR", BreezeWebViewFactory.sanitizeTranslateLang("pt-BR"))
        assertEquals("en", BreezeWebViewFactory.sanitizeTranslateLang("en&u=https://evil.example"))
        assertEquals("en", BreezeWebViewFactory.sanitizeTranslateLang("../xx"))

        val url = BreezeWebViewFactory.buildTranslateUrl("https://example.com", "en&evil=1")
        assertTrue(url.contains("tl=en&u="))
        assertFalse(url.contains("evil=1"))
    }

    @Test
    fun sanitizeFileName_stripsTraversalAndControlCharacters() {
        val evil = "../../evil\u0000\u0007name:test?.apk"
        val clean = MultiPartDownloader.sanitizeFileName(evil)
        assertFalse(clean.contains(".."))
        assertFalse(clean.contains("/"))
        assertFalse(clean.contains("\\"))
        assertFalse(clean.contains("\u0000"))
        assertFalse(clean.contains(":"))
        assertFalse(clean.contains("?"))
        assertTrue(clean.endsWith(".apk"))
        assertEquals("download", MultiPartDownloader.sanitizeFileName("..."))
    }

    @Test
    fun resolveRedirectUrl_blocksNonHttpSchemes() {
        assertEquals(
            "https://cdn.example.com/file.mp4",
            MultiPartDownloader.resolveRedirectUrl("https://example.com/start", "https://cdn.example.com/file.mp4")
        )
        var threwFile = false
        try {
            MultiPartDownloader.resolveRedirectUrl("https://example.com/start", "file:///etc/passwd")
        } catch (_: SecurityException) {
            threwFile = true
        }
        assertTrue("file:// redirect must be blocked", threwFile)

        var threwJs = false
        try {
            MultiPartDownloader.resolveRedirectUrl("https://example.com/start", "javascript:alert(1)")
        } catch (_: SecurityException) {
            threwJs = true
        }
        assertTrue("javascript: redirect must be blocked", threwJs)
    }

    @Test
    fun isSameOrigin_distinguishesSubdomainsSchemesAndPorts() {
        assertTrue(MultiPartDownloader.isSameOrigin("https://a.example.com/1", "https://a.example.com:443/2"))
        assertFalse("Subdomain mismatch must not share origin", MultiPartDownloader.isSameOrigin("https://a.example.com/1", "https://b.example.com/2"))
        assertFalse("HTTP vs HTTPS must not share origin", MultiPartDownloader.isSameOrigin("https://a.example.com/1", "http://a.example.com/1"))
        assertFalse("Port mismatch must not share origin", MultiPartDownloader.isSameOrigin("https://a.example.com:8443/1", "https://a.example.com/1"))
    }

    @Test
    fun appUpdater_trustsOnlyHttpsGitHubHosts() {
        assertTrue(AppUpdater.isTrustedUpdateUrl("https://api.github.com/repos/thegoatvishy-art/Breeze-browse-app/releases/latest"))
        assertTrue(AppUpdater.isTrustedUpdateUrl("https://github.com/thegoatvishy-art/Breeze-browse-app/releases/download/v1.0.1/Breeze-Browser-v1.0.1.apk"))
        assertTrue(AppUpdater.isTrustedUpdateUrl("https://objects.githubusercontent.com/github-production-release-asset/123"))
        assertFalse("HTTP downgrade must be rejected", AppUpdater.isTrustedUpdateUrl("http://github.com/a.apk"))
        assertFalse("Untrusted host must be rejected", AppUpdater.isTrustedUpdateUrl("https://evil.example.com/breeze.apk"))
        assertFalse("Suffix spoof must be rejected", AppUpdater.isTrustedUpdateUrl("https://github.com.evil.example/breeze.apk"))
        assertFalse("file:// must be rejected", AppUpdater.isTrustedUpdateUrl("file:///sdcard/evil.apk"))
    }

    @Test
    fun appUpdater_launchApkInstaller_rejectsFileOutsideUpdatesDir() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val outside = File(context.cacheDir, "evil.apk").apply { writeText("fake") }
        try {
            assertFalse(AppUpdater.launchApkInstaller(context, outside))
        } finally {
            outside.delete()
        }
    }

    @Test
    fun faviconLoader_blocksNonWebSchemesAndPrunesDiskCache() {
        assertTrue(FaviconLoader.isAllowedFaviconUrl("https://example.com/favicon.ico"))
        assertTrue(FaviconLoader.isAllowedFaviconUrl("http://127.0.0.1:8080/favicon.ico"))
        assertFalse(FaviconLoader.isAllowedFaviconUrl("file:///etc/passwd"))
        assertFalse(FaviconLoader.isAllowedFaviconUrl("content://settings/system"))

        val dir = kotlin.io.path.createTempDirectory(prefix = "fav_prune_").toFile()
        try {
            val baseTime = 1_700_000_000_000L
            for (i in 0 until 215) {
                File(dir, "site_$i.png").apply {
                    writeBytes(ByteArray(64))
                    setLastModified(baseTime + i * 1000L)
                }
            }
            FaviconLoader.pruneDiskCacheIfNeeded(dir)
            val remaining = dir.listFiles()?.size ?: 0
            assertTrue("Expected disk cache pruned to <= 200 files, got $remaining", remaining <= 200)
            assertFalse("Oldest file should be evicted first", File(dir, "site_0.png").exists())
            assertTrue("Newest file should be preserved", File(dir, "site_214.png").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun boundedStreamReader_enforcesByteAndCharLimits() {
        val exact = ByteArray(100) { it.toByte() }
        assertNotNull(BoundedStreamReader.readBytesOrNull(ByteArrayInputStream(exact), 100))
        assertNull(BoundedStreamReader.readBytesOrNull(ByteArrayInputStream(exact), 99))

        val text = "a".repeat(250)
        assertNull(BoundedStreamReader.readText(StringReader(text), 200, truncateIfExceeded = false))
        val truncated = BoundedStreamReader.readText(StringReader(text), 200, truncateIfExceeded = true)
        assertEquals(200, truncated?.length)
    }

    @Test
    fun caches_trimMemoryEvictsCleanly() {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.RGB_565)
        TabPreviewCache.configureForLowRam(true)
        TabPreviewCache.putForTests(1L, bmp)
        assertNotNull(TabPreviewCache.get(1L))
        assertTrue(TabPreviewCache.cachedSizeBytes() > 0)

        TabPreviewCache.trimMemory(clearAll = true)
        assertNull(TabPreviewCache.get(1L))
        assertEquals(0, TabPreviewCache.cachedSizeBytes())

        FaviconLoader.configureForLowRam(true)
        FaviconLoader.trimMemory(clearAll = true)
        assertEquals(0, FaviconLoader.cachedSizeBytes())

        MediaPreviewLoader.configureForLowRam(true)
        MediaPreviewLoader.trimMemory(clearAll = true)
        assertEquals(0, MediaPreviewLoader.cachedSizeBytes())
    }

    @Test
    fun openWithRedirects_doesNotForwardAuthorizationToDifferentOrigin() {
        val capturedAuth = AtomicReference<String?>("UNSET")
        val targetServer = ServerSocket(0)
        val sourceServer = ServerSocket(0)

        val targetThread = thread(start = true) {
            targetServer.use { srv ->
                srv.accept().use { sock ->
                    val reader = sock.getInputStream().bufferedReader(StandardCharsets.UTF_8)
                    var line: String?
                    var foundAuth: String? = null
                    while (reader.readLine().also { line = it } != null && line!!.isNotEmpty()) {
                        if (line!!.startsWith("Authorization:", ignoreCase = true)) {
                            foundAuth = line!!.substringAfter(':').trim()
                        }
                    }
                    capturedAuth.set(foundAuth)
                    val out = sock.getOutputStream()
                    out.write(
                        "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok"
                            .toByteArray(StandardCharsets.UTF_8)
                    )
                    out.flush()
                }
            }
        }

        val sourceThread = thread(start = true) {
            sourceServer.use { srv ->
                srv.accept().use { sock ->
                    val reader = sock.getInputStream().bufferedReader(StandardCharsets.UTF_8)
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val loc = "http://127.0.0.1:${targetServer.localPort}/dest"
                    val out = sock.getOutputStream()
                    out.write(
                        "HTTP/1.1 302 Found\r\nLocation: $loc\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                            .toByteArray(StandardCharsets.UTF_8)
                    )
                    out.flush()
                }
            }
        }

        val method = MultiPartDownloader::class.java.declaredMethods.first { it.name == "openWithRedirects" }.apply {
            isAccessible = true
        }
        val profileClass = method.parameterTypes[9]
        val profileEnum = profileClass.enumConstants?.firstOrNull { it.toString() == "BROWSER_NO_REFERER" }
        val opened = method.invoke(
            MultiPartDownloader,
            "http://127.0.0.1:${sourceServer.localPort}/start",
            "GET",
            null,
            null,
            null,
            "Bearer TOP_SECRET_TOKEN",
            null,
            null,
            5_000,
            profileEnum,
            "personal",
            false
        )
        assertNotNull(opened)
        targetThread.join(3000)
        sourceThread.join(3000)
        assertNull("Authorization header must NOT be forwarded to a different port/origin", capturedAuth.get())
    }
}
