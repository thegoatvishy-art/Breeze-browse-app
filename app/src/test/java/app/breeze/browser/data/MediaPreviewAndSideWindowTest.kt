package app.breeze.browser.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaPreviewAndSideWindowTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MediaPreviewLoader.clearCacheForTests()
    }

    @Test
    fun faviconBorderDetectionDistinguishesOpaqueSquaresFromTransparentCutouts() {
        val opaque = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        opaque.eraseColor(Color.RED)
        assertFalse(FaviconLoader.hasTransparentBorder(opaque))

        val darkCutout = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        darkCutout.eraseColor(Color.TRANSPARENT)
        for (y in 8 until 24) {
            for (x in 8 until 24) {
                darkCutout.setPixel(x, y, Color.BLACK)
            }
        }
        assertTrue(FaviconLoader.hasTransparentBorder(darkCutout))
        assertTrue(FaviconLoader.isMostlyDarkForeground(darkCutout))

        val lightCutout = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        lightCutout.eraseColor(Color.TRANSPARENT)
        for (y in 8 until 24) {
            for (x in 8 until 24) {
                lightCutout.setPixel(x, y, Color.WHITE)
            }
        }
        assertTrue(FaviconLoader.hasTransparentBorder(lightCutout))
        assertFalse(FaviconLoader.isMostlyDarkForeground(lightCutout))
    }

    @Test
    fun mediaPreviewLoaderDecodesDataUriAndFetchesHttpImageWithHeaders() = runBlocking {
        val bmp = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.BLUE)
        val pngBytes = ByteArrayOutputStream().apply {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()

        val dataUri = "data:image/png;base64," + Base64.encodeToString(pngBytes, Base64.NO_WRAP)
        val fromData = MediaPreviewLoader.loadPreview(dataUri)
        assertNotNull(fromData)
        assertEquals(24, fromData!!.width)

        val capturedHeaders = AtomicReference("")
        val server = ServerSocket(0)
        val port = server.localPort
        val worker = thread(isDaemon = true) {
            server.use { srv ->
                srv.accept().use { client ->
                    val reader = client.getInputStream().bufferedReader()
                    val sb = StringBuilder()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        sb.appendLine(line)
                    }
                    capturedHeaders.set(sb.toString())
                    val out = client.getOutputStream()
                    val head = "HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: ${pngBytes.size}\r\nConnection: close\r\n\r\n"
                    out.write(head.toByteArray(Charsets.US_ASCII))
                    out.write(pngBytes)
                    out.flush()
                }
            }
        }

        val fetched = MediaPreviewLoader.loadPreview(
            url = "http://127.0.0.1:$port/sample_preview.png",
            headers = mapOf(
                "Referer" to "https://example.com/gallery",
                "User-Agent" to "BreezeTestAgent/1.0"
            )
        )
        worker.join(3000)

        assertNotNull("Expected HTTP image preview to decode", fetched)
        assertEquals(24, fetched!!.width)
        val reqText = capturedHeaders.get()
        assertTrue(reqText.contains("Referer: https://example.com/gallery", ignoreCase = true))
        assertTrue(reqText.contains("User-Agent: BreezeTestAgent/1.0", ignoreCase = true))
    }

    @Test
    fun browserStoreSideWindowDefaultsAndV2MigrationWorkCorrectly() {
        val prefs = context.getSharedPreferences("breeze_browser_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val store = BrowserStore(context)
        val fresh = store.loadSideWindowCustomization()
        assertEquals(1.0f, fresh.windowHeightPercent, 0.0001f)
        assertEquals(SideWindowShortcutLayout.COLORED, fresh.shortcutLayout)

        // Simulate legacy stored v1 defaults (0.65f + MATERIAL)
        prefs.edit()
            .remove("side_window_defaults_v2")
            .putString(
                "side_window_customization",
                """{"shortcutLayout":"MATERIAL","windowHeightPercent":0.65,"bottomOffsetPercent":0.0}"""
            )
            .commit()

        val migrated = store.loadSideWindowCustomization()
        assertEquals(1.0f, migrated.windowHeightPercent, 0.0001f)
        assertEquals(SideWindowShortcutLayout.COLORED, migrated.shortcutLayout)

        // Explicit user changes after migration are respected
        store.saveSideWindowCustomization(
            migrated.copy(windowHeightPercent = 0.72f, shortcutLayout = SideWindowShortcutLayout.SQUIRCLE)
        )
        val persisted = store.loadSideWindowCustomization()
        assertEquals(0.72f, persisted.windowHeightPercent, 0.0001f)
        assertEquals(SideWindowShortcutLayout.SQUIRCLE, persisted.shortcutLayout)
    }

    @Test
    fun mediaPreviewLoaderDecodesExtensionlessImageUrl() = runBlocking {
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.GREEN)
        val pngBytes = ByteArrayOutputStream().apply {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()

        val server = ServerSocket(0)
        val port = server.localPort
        val worker = thread(isDaemon = true) {
            server.use { srv ->
                srv.accept().use { client ->
                    val reader = client.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val out = client.getOutputStream()
                    val head = "HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: ${pngBytes.size}\r\nConnection: close\r\n\r\n"
                    out.write(head.toByteArray(Charsets.US_ASCII))
                    out.write(pngBytes)
                    out.flush()
                }
            }
        }

        val fetched = MediaPreviewLoader.loadPreview(
            url = "http://127.0.0.1:$port/proxy/AF1QipN_thumbnail=w320-h168",
            headers = mapOf("Referer" to "https://news.google.com/")
        )
        worker.join(3000)

        assertNotNull("Expected extensionless image preview to decode", fetched)
        assertEquals(16, fetched!!.width)
    }
}
