package app.breeze.browser.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class GuestSessionManagerTest {

    private lateinit var filesDir: File

    @Before
    fun setUp() {
        filesDir = Files.createTempDirectory("breeze_guest_test").toFile()
    }

    @After
    fun tearDown() {
        filesDir.deleteRecursively()
    }

    @Test
    fun startAndEndSession_createsMarkerAndCleansUpCompletely() {
        val handle = GuestSessionManager.startSession(filesDir)
        val marker = File(handle.directory, GuestSessionManager.MARKER_FILE_NAME)

        assertTrue(handle.directory.isDirectory)
        assertTrue(handle.directory.name.startsWith(GuestSessionManager.GUEST_DIR_PREFIX))
        assertTrue(handle.prefsName.startsWith(GuestSessionManager.GUEST_PREFS_PREFIX))
        assertTrue(marker.isFile)
        assertTrue(marker.readText().contains(handle.sessionId))

        val deleted = GuestSessionManager.endSession(filesDir, handle)
        assertTrue(deleted)
        assertFalse(handle.directory.exists())
    }

    @Test
    fun cleanupAbandonedDirectories_removesOnlyGuestDirsAndPreservesRegularData() {
        val guest1 = GuestSessionManager.startSession(filesDir)
        val guest2 = GuestSessionManager.startSession(filesDir)
        val regularProfileDir = File(filesDir, "profile_media_personal").apply { mkdirs() }
        val regularFile = File(regularProfileDir, "dp.png").apply { writeText("keep-me") }
        val diagnosticsDir = File(filesDir, "diagnostics").apply { mkdirs() }
        val logFile = File(diagnosticsDir, "breeze_crash_logs.txt").apply { writeText("log-data") }

        val removed = GuestSessionManager.cleanupAbandonedDirectories(filesDir)

        assertEquals(2, removed)
        assertFalse(guest1.directory.exists())
        assertFalse(guest2.directory.exists())
        assertTrue("Regular profile dir must be untouched", regularProfileDir.isDirectory)
        assertEquals("keep-me", regularFile.readText())
        assertTrue("Diagnostics dir must be untouched", diagnosticsDir.isDirectory)
        assertEquals("log-data", logFile.readText())
    }

    @Test
    fun guestProfileModel_isMarkedAsGuestAndNotInDefaultProfiles() {
        assertTrue(BrowserProfile.GUEST.isGuest)
        assertFalse(BrowserProfile.PERSONAL.isGuest)
        assertFalse(BrowserProfile.defaultProfiles.any { it.isGuest })
    }
}
