package app.breeze.browser.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppUpdaterTest {

    private lateinit var context: Context

    // Matches the real payload returned by https://api.github.com/repos/thegoatvishy-art/Breeze-browse-app/releases/latest
    private val realV101Json = """
        {
          "html_url": "https://github.com/thegoatvishy-art/Breeze-browse-app/releases/tag/v1.0.1",
          "tag_name": "v1.0.1",
          "name": "Breeze Browser v1.0.1",
          "draft": false,
          "prerelease": false,
          "body": "### New Features\n- feat(media): integrate ExoPlayer and configure media playback support\n\n### Bug Fixes\n- Stability improvements.",
          "assets": [
            {
              "name": "Breeze-Browser-v1.0.1.apk",
              "state": "uploaded",
              "size": 3517508,
              "digest": "sha256:d92c729096539686c700be5f35171070005a29a997a796d93952c7846e5105a9",
              "browser_download_url": "https://github.com/thegoatvishy-art/Breeze-browse-app/releases/download/v1.0.1/Breeze-Browser-v1.0.1.apk"
            },
            {
              "name": "Breeze-Browser-v1.0.1.apk.sha256",
              "state": "uploaded",
              "size": 92,
              "digest": "sha256:07e40ba15223f7225e64905376d6f3f58ef2e7c13f943af5e850f5d772d6a187",
              "browser_download_url": "https://github.com/thegoatvishy-art/Breeze-browse-app/releases/download/v1.0.1/Breeze-Browser-v1.0.1.apk.sha256"
            }
          ]
        }
    """.trimIndent()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("breeze_updater_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppUpdateManager.resetForTests()
        File(context.cacheDir, "updates").deleteRecursively()
    }

    @Test
    fun repositoryConstants_pointToActualBreezeBrowseAppRepo() {
        assertEquals(
            "https://api.github.com/repos/thegoatvishy-art/Breeze-browse-app/releases/latest",
            BREEZE_RELEASES_API_URL
        )
        assertEquals(
            "https://github.com/thegoatvishy-art/Breeze-browse-app",
            BREEZE_REPO_HTML_URL
        )
    }

    @Test
    fun parseReleaseJson_v100DetectsRealV101ReleaseAndSelectsApkNotSha256() {
        val result = AppUpdater.parseReleaseJson(realV101Json, localVersion = "1.0.0")
        assertTrue("Expected Available, got $result", result is AppUpdateCheckResult.Available)
        val info = (result as AppUpdateCheckResult.Available).info
        assertEquals("1.0.0", info.currentVersion)
        assertEquals("1.0.1", info.latestVersion)
        assertEquals("v1.0.1", info.tag)
        assertEquals("Breeze Browser v1.0.1", info.releaseName)
        assertEquals("Breeze-Browser-v1.0.1.apk", info.apkAssetName)
        assertEquals(3517508L, info.apkSizeBytes)
        assertEquals("d92c729096539686c700be5f35171070005a29a997a796d93952c7846e5105a9", info.apkSha256)
        assertEquals(
            "https://github.com/thegoatvishy-art/Breeze-browse-app/releases/download/v1.0.1/Breeze-Browser-v1.0.1.apk",
            info.apkDownloadUrl
        )
        assertEquals(
            "https://github.com/thegoatvishy-art/Breeze-browse-app/releases/tag/v1.0.1",
            info.releaseUrl
        )
        assertTrue(info.releaseNotes.contains("ExoPlayer"))
    }

    @Test
    fun parseReleaseJson_sameOrOlderVersionReturnsUpToDate() {
        assertTrue(AppUpdater.parseReleaseJson(realV101Json, "1.0.1") is AppUpdateCheckResult.UpToDate)
        assertTrue(AppUpdater.parseReleaseJson(realV101Json, "v1.0.1") is AppUpdateCheckResult.UpToDate)
        assertTrue(AppUpdater.parseReleaseJson(realV101Json, "1.0.2") is AppUpdateCheckResult.UpToDate)
    }

    @Test
    fun semVerComparison_isNumericNotAlphabeticalAndRejectsPrereleases() {
        assertTrue(AppUpdater.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(AppUpdater.isNewerVersion("v1.0.2", "1.0.1"))
        assertTrue(AppUpdater.isNewerVersion("v1.10.0", "1.2.0"))
        assertTrue(AppUpdater.isNewerVersion("2.0.0", "1.99.99"))
        assertFalse(AppUpdater.isNewerVersion("1.2.0", "1.10.0"))
        assertFalse(AppUpdater.isNewerVersion("1.0.1", "1.0.1"))
        assertFalse(AppUpdater.isNewerVersion("1.0.0", "1.0.1"))
        assertFalse(AppUpdater.isNewerVersion("v1.0.2-beta.1", "1.0.1"))
        assertFalse(AppUpdater.isNewerVersion("invalid", "1.0.0"))
    }

    @Test
    fun parseReleaseJson_rejectsDraftPrereleaseAndMalformedMetadata() {
        val draftJson = realV101Json.replace("\"draft\": false", "\"draft\": true")
        assertTrue(AppUpdater.parseReleaseJson(draftJson, "1.0.0") is AppUpdateCheckResult.Unavailable)

        val preJson = realV101Json
            .replace("\"prerelease\": false", "\"prerelease\": true")
        assertTrue(AppUpdater.parseReleaseJson(preJson, "1.0.0") is AppUpdateCheckResult.UpToDate)

        assertTrue(AppUpdater.parseReleaseJson("{not json", "1.0.0") is AppUpdateCheckResult.Unavailable)

        val missingTag = """{"draft":false,"prerelease":false,"tag_name":""}"""
        assertTrue(AppUpdater.parseReleaseJson(missingTag, "1.0.0") is AppUpdateCheckResult.Unavailable)
    }

    @Test
    fun parseReleaseJson_handlesFutureReleaseWithoutApkAsset() {
        val noApkJson = """
            {
              "html_url": "https://github.com/thegoatvishy-art/Breeze-browse-app/releases/tag/v1.0.2",
              "tag_name": "v1.0.2",
              "name": "Breeze Browser v1.0.2",
              "draft": false,
              "prerelease": false,
              "body": "Bug fixes",
              "assets": []
            }
        """.trimIndent()
        val result = AppUpdater.parseReleaseJson(noApkJson, "1.0.1")
        assertTrue(result is AppUpdateCheckResult.Available)
        val info = (result as AppUpdateCheckResult.Available).info
        assertEquals("1.0.2", info.latestVersion)
        assertNull(info.apkDownloadUrl)
        assertEquals("https://github.com/thegoatvishy-art/Breeze-browse-app/releases/tag/v1.0.2", info.releaseUrl)
    }

    @Test
    fun parseReleaseJson_rejectsUntrustedApkAssetUrl() {
        val spoofedJson = """
            {
              "html_url": "https://github.com/thegoatvishy-art/Breeze-browse-app/releases/tag/v1.0.2",
              "tag_name": "v1.0.2",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "Breeze-Browser-v1.0.2.apk",
                  "state": "uploaded",
                  "browser_download_url": "https://evil.example.com/fake.apk"
                }
              ]
            }
        """.trimIndent()
        val res = AppUpdater.parseReleaseJson(spoofedJson, "1.0.0") as AppUpdateCheckResult.Available
        assertNull("Untrusted APK asset URL must be rejected", res.info.apkDownloadUrl)
    }

    @Test
    fun updateLaterDismissal_persistsForExactVersionAndShowsAgainForNewerVersion() {
        val prefs = context.getSharedPreferences("breeze_updater_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("dismissed_update_version", "1.0.1").commit()

        AppUpdateManager.hydratePreferences(context)
        assertEquals("1.0.1", AppUpdateManager.state.value.dismissedVersion)

        val v101 = (AppUpdater.parseReleaseJson(realV101Json, "1.0.0") as AppUpdateCheckResult.Available).info
        assertTrue(AppUpdater.isSameVersion(v101.latestVersion, AppUpdateManager.state.value.dismissedVersion))

        val v102 = v101.copy(latestVersion = "1.0.2", tag = "v1.0.2")
        assertFalse(AppUpdater.isSameVersion(v102.latestVersion, AppUpdateManager.state.value.dismissedVersion))
    }

    @Test
    fun downloadUpdateApkParallel_streamsRealProgressAndComputesSha256() = runBlocking {
        val payload = ByteArray(120 * 1024) { idx -> (idx * 31 and 0xFF).toByte() }
        val server = ServerSocket(0)
        val serverThread = thread(start = true) {
            server.use { srv ->
                // Serve HEAD + GET
                repeat(2) {
                    val sock = runCatching { srv.accept() }.getOrNull() ?: return@thread
                    sock.use { s ->
                        val reader = s.getInputStream().bufferedReader(StandardCharsets.UTF_8)
                        val requestLine = reader.readLine().orEmpty()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val out = s.getOutputStream()
                        if (requestLine.startsWith("HEAD")) {
                            out.write(
                                (
                                    "HTTP/1.1 200 OK\r\n" +
                                        "Content-Type: application/vnd.android.package-archive\r\n" +
                                        "Content-Length: ${payload.size}\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(StandardCharsets.UTF_8)
                            )
                            out.flush()
                        } else {
                            out.write(
                                (
                                    "HTTP/1.1 200 OK\r\n" +
                                        "Content-Type: application/vnd.android.package-archive\r\n" +
                                        "Content-Length: ${payload.size}\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(StandardCharsets.UTF_8)
                            )
                            var offset = 0
                            while (offset < payload.size) {
                                val chunk = minOf(16 * 1024, payload.size - offset)
                                out.write(payload, offset, chunk)
                                offset += chunk
                            }
                            out.flush()
                        }
                    }
                }
            }
        }

        val progressCalls = AtomicInteger(0)
        val maxSeenBytes = AtomicInteger(0)
        val url = "http://127.0.0.1:${server.localPort}/Breeze-Browser-v1.0.1.apk"
        val res = AppUpdater.downloadUpdateApkParallel(
            context = context,
            apkUrl = url,
            targetVersion = "1.0.1",
            expectedSizeBytes = payload.size.toLong(),
            allowLocalHttpForTests = true,
            onProgress = { p ->
                progressCalls.incrementAndGet()
                if (p.downloadedBytes > maxSeenBytes.get()) {
                    maxSeenBytes.set(p.downloadedBytes.toInt())
                }
            }
        )
        serverThread.join(4000)

        assertTrue("Expected download success, got ${res.exceptionOrNull()}", res.isSuccess)
        val file = res.getOrThrow()
        assertEquals(payload.size.toLong(), file.length())
        assertTrue(progressCalls.get() >= 2)
        assertEquals(payload.size, maxSeenBytes.get())
        assertTrue(AppUpdater.computeSha256Hex(file).matches(Regex("[0-9a-f]{64}")))
    }

    @Test
    fun downloadUpdateApkParallel_rejectsSizeMismatchAndDeletesPartFile() = runBlocking {
        val payload = ByteArray(20_000) { 0x42 }
        val server = ServerSocket(0)
        val serverThread = thread(start = true) {
            server.use { srv ->
                repeat(2) {
                    val sock = runCatching { srv.accept() }.getOrNull() ?: return@thread
                    sock.use { s ->
                        val reader = s.getInputStream().bufferedReader(StandardCharsets.UTF_8)
                        val req = reader.readLine().orEmpty()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val out = s.getOutputStream()
                        out.write(
                            "HTTP/1.1 200 OK\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n"
                                .toByteArray(StandardCharsets.UTF_8)
                        )
                        if (!req.startsWith("HEAD")) {
                            out.write(payload)
                        }
                        out.flush()
                    }
                }
            }
        }
        val res = AppUpdater.downloadUpdateApkParallel(
            context = context,
            apkUrl = "http://127.0.0.1:${server.localPort}/Breeze-Browser-v1.0.1.apk",
            targetVersion = "1.0.1",
            expectedSizeBytes = 99_999L,
            allowLocalHttpForTests = true,
            onProgress = {}
        )
        serverThread.join(4000)
        assertTrue("Size mismatch must fail cleanly", res.isFailure)
        val updatesDir = File(context.cacheDir, "updates")
        assertTrue(updatesDir.listFiles().orEmpty().none { it.name.endsWith(".part") })
    }

    @Test
    fun cleanupStaleFiles_removesPartAndInstalledVersionsButKeepsNewerApk() {
        val dir = AppUpdater.updatesDir(context)
        val part = File(dir, "breeze-update-1.0.2.apk.part").apply { writeBytes(ByteArray(100)) }
        val oldApk = File(dir, "breeze-update-1.0.0.apk").apply { writeBytes(ByteArray(100)) }
        val newerApk = File(dir, "breeze-update-9.9.9.apk").apply { writeBytes(ByteArray(100)) }

        AppUpdater.cleanupStaleFiles(context)

        assertFalse(part.exists())
        assertFalse(oldApk.exists())
        assertTrue(newerApk.exists())
    }

    @Test
    fun verifyApkIntegrity_rejectsCorruptNonApkAndOutsideDir() {
        val outside = File(context.cacheDir, "outside.apk").apply { writeBytes(ByteArray(20_000)) }
        try {
            assertTrue(AppUpdater.verifyApkIntegrity(context, outside, null, 0L).isFailure)
        } finally {
            outside.delete()
        }

        val corrupt = File(AppUpdater.updatesDir(context), "breeze-update-1.0.1.apk").apply {
            writeBytes(ByteArray(20_000) { 0x01 })
        }
        assertTrue(AppUpdater.verifyApkIntegrity(context, corrupt, null, 0L).isFailure)
        assertNotNull(AppUpdater.verifyApkIntegrity(context, corrupt, "0".repeat(64), 0L).exceptionOrNull())
    }

    @Test
    fun resolveApkPackageAcceptance_allowsOfficialProductionApkOnDebugWhenSignedWithOfficialKey() {
        val officialCert = setOf(AppUpdater.EXPECTED_PRODUCTION_CERT_SHA256)
        val untrustedCert = setOf("deadbeef".repeat(8))

        // Debug build downloading official GitHub release ("app.breeze.browser" signed by Breeze release key) -> ACCEPTED
        assertTrue(
            AppUpdater.resolveApkPackageAcceptance(
                archivePackageName = BREEZE_PRODUCTION_PACKAGE_ID,
                installedPackageName = "app.breeze.browser.debug",
                archiveCerts = officialCert,
                isDebugBuild = true
            ).isSuccess
        )

        // Debug build downloading same debug package -> ACCEPTED
        assertTrue(
            AppUpdater.resolveApkPackageAcceptance(
                archivePackageName = "app.breeze.browser.debug",
                installedPackageName = "app.breeze.browser.debug",
                archiveCerts = emptySet(),
                isDebugBuild = true
            ).isSuccess
        )

        // Debug build must REJECT "app.breeze.browser" if cert does not match official key or is missing
        assertTrue(
            AppUpdater.resolveApkPackageAcceptance(
                archivePackageName = BREEZE_PRODUCTION_PACKAGE_ID,
                installedPackageName = "app.breeze.browser.debug",
                archiveCerts = untrustedCert,
                isDebugBuild = true
            ).isFailure
        )
        assertTrue(
            AppUpdater.resolveApkPackageAcceptance(
                archivePackageName = BREEZE_PRODUCTION_PACKAGE_ID,
                installedPackageName = "app.breeze.browser.debug",
                archiveCerts = emptySet(),
                isDebugBuild = true
            ).isFailure
        )

        // Debug build must strictly REJECT third-party packages even with anything else
        assertTrue(
            AppUpdater.resolveApkPackageAcceptance(
                archivePackageName = "com.evil.spoof",
                installedPackageName = "app.breeze.browser.debug",
                archiveCerts = officialCert,
                isDebugBuild = true
            ).isFailure
        )
    }

    @Test
    fun resolveApkPackageAcceptance_releaseRequiresExactPackageAndOfficialSignature() {
        val officialCert = setOf(AppUpdater.EXPECTED_PRODUCTION_CERT_SHA256)
        val untrustedCert = setOf("cafebabe".repeat(8))

        assertTrue(
            AppUpdater.resolveApkPackageAcceptance(
                archivePackageName = BREEZE_PRODUCTION_PACKAGE_ID,
                installedPackageName = BREEZE_PRODUCTION_PACKAGE_ID,
                archiveCerts = officialCert,
                isDebugBuild = false
            ).isSuccess
        )
        assertTrue(
            AppUpdater.resolveApkPackageAcceptance(
                archivePackageName = "app.breeze.browser.debug",
                installedPackageName = BREEZE_PRODUCTION_PACKAGE_ID,
                archiveCerts = officialCert,
                isDebugBuild = false
            ).isFailure
        )
        assertTrue(
            AppUpdater.resolveApkPackageAcceptance(
                archivePackageName = BREEZE_PRODUCTION_PACKAGE_ID,
                installedPackageName = BREEZE_PRODUCTION_PACKAGE_ID,
                archiveCerts = untrustedCert,
                isDebugBuild = false
            ).isFailure
        )
    }
}

