package app.breeze.browser.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CrashDiagnosticsLoggerPersistenceTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CrashDiagnosticsLogger.clear(context)
        CrashDiagnosticsLogger.setEnabled(context, true)
    }

    @Test
    fun install_createsDiagnosticsDirAndDeletesLegacyActivityLogs() {
        val dir = File(context.filesDir, "diagnostics").apply { mkdirs() }
        val legacyActivity = File(dir, "breeze_activity_logs.txt").apply {
            writeText("[2026-01-01 00:00:00.000] [INFO] [Navigation] visited secret.example.com\n")
        }
        val legacyArchive = File(dir, "breeze_activity_logs.1.txt").apply {
            writeText("[2026-01-01 00:00:00.000] [INFO] [Navigation] visited old.example.com\n")
        }
        assertTrue(legacyActivity.exists())
        assertTrue(legacyArchive.exists())

        CrashDiagnosticsLogger.install(context)

        assertTrue("diagnostics dir must exist", dir.isDirectory)
        assertFalse("legacy activity log must be wiped on startup", legacyActivity.exists())
        assertFalse("legacy activity archive must be wiped on startup", legacyArchive.exists())
    }

    @Test
    fun routinePlayerDownloadAndNavigationEvents_doNotPersistToDisk() {
        CrashDiagnosticsLogger.install(context)
        CrashDiagnosticsLogger.logBreadcrumb("Navigation", "Visited https://private.example.com/profile")
        CrashDiagnosticsLogger.logPlayerEvent("exo_prepare", "scheme=https host=cdn.example.com")
        CrashDiagnosticsLogger.logDownloadEvent("resume_ok", "url=https://cdn.example.com/file.mp4")

        val activityFile = CrashDiagnosticsLogger.getActivityLogFile(context)!!
        assertFalse("routine activity log file must not be written", activityFile.exists())
        assertEquals("", CrashDiagnosticsLogger.readActivityLogs(context))
        assertEquals("", CrashDiagnosticsLogger.readFullReport(context))

        val info = CrashDiagnosticsLogger.storageInfo(context)
        assertEquals(0, info.activityLineCount)
        assertEquals(0, info.crashEventCount)
        assertEquals(0L, info.totalBytes)
    }

    @Test
    fun logError_persistsCrashWithoutBrowsingHistoryAndRedactsSecrets() {
        CrashDiagnosticsLogger.install(context)
        CrashDiagnosticsLogger.logBreadcrumb("Navigation", "Visited https://should-not-appear.example.com")
        CrashDiagnosticsLogger.logError(
            "VideoPlayer",
            "Stream open failure token=SUPER_SECRET_123",
            IllegalStateException("codec rejected stream")
        )

        val crashReport = CrashDiagnosticsLogger.readReport(context)
        assertTrue(crashReport.contains("=== BREEZE ERROR ==="))
        assertTrue(crashReport.contains("codec rejected stream"))
        assertFalse("visited site breadcrumbs must never leak into crash logs", crashReport.contains("should-not-appear.example.com"))
        assertFalse("secrets must be redacted", crashReport.contains("SUPER_SECRET_123"))
        assertTrue(crashReport.contains("[REDACTED]"))
        assertEquals(1, CrashDiagnosticsLogger.entryCount(context))

        val full = CrashDiagnosticsLogger.readFullReport(context)
        assertTrue(full.contains("BREEZE CRASH & ERROR REPORT"))
        assertTrue(full.contains("Stream open failure"))
        assertFalse(full.contains("should-not-appear.example.com"))
        assertFalse(full.contains("SESSION & VIDEO PLAYER ACTIVITY"))

        val exportFile = CrashDiagnosticsLogger.ensureShareableLogFile(context)
        assertNotNull(exportFile)
        val exported = exportFile!!.readText(Charsets.UTF_8)
        assertTrue(exported.contains("codec rejected stream"))
        assertFalse(exported.contains("should-not-appear.example.com"))
    }

    @Test
    fun clear_removesCrashAndExportFiles() {
        CrashDiagnosticsLogger.install(context)
        CrashDiagnosticsLogger.logError("Test", "sample error")
        val exportFile = CrashDiagnosticsLogger.ensureShareableLogFile(context)
        assertTrue(exportFile != null && exportFile.exists())

        CrashDiagnosticsLogger.clear(context)

        assertEquals("", CrashDiagnosticsLogger.readReport(context))
        assertEquals("", CrashDiagnosticsLogger.readActivityLogs(context))
        assertEquals("", CrashDiagnosticsLogger.readFullReport(context))
        assertEquals(0, CrashDiagnosticsLogger.storageInfo(context).crashEventCount)
        assertEquals(0, CrashDiagnosticsLogger.storageInfo(context).activityLineCount)
        assertFalse(exportFile!!.exists())
    }
}
