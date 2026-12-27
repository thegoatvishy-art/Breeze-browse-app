package app.breeze.browser.browser

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class MultiPartDownloaderTest {

    private data class MiniRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>
    ) {
        fun header(name: String): String? = headers[name.lowercase(Locale.ROOT)]
        fun hasHeader(name: String): Boolean = headers.containsKey(name.lowercase(Locale.ROOT))
    }

    private data class MiniResponse(
        val status: Int,
        val reason: String,
        val body: ByteArray = ByteArray(0),
        val headers: List<Pair<String, String>> = emptyList()
    )

    private class MiniHttpServer : AutoCloseable {
        private val socket = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
        private val pool = Executors.newCachedThreadPool()
        private val running = AtomicBoolean(true)
        private val routes = ConcurrentHashMap<String, (MiniRequest) -> MiniResponse>()

        val port: Int get() = socket.localPort

        fun route(path: String, handler: (MiniRequest) -> MiniResponse) {
            routes[path] = handler
        }

        fun start() {
            pool.execute {
                while (running.get()) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    pool.execute { handleClient(client) }
                }
            }
        }

        private fun readLineAscii(input: BufferedInputStream): String? {
            val out = ByteArrayOutputStream()
            var prev = -1
            while (true) {
                val b = input.read()
                if (b == -1) return if (out.size() == 0) null else out.toString(StandardCharsets.US_ASCII.name())
                if (b == '\n'.code) {
                    val bytes = out.toByteArray()
                    val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                    return String(bytes, 0, len, StandardCharsets.US_ASCII)
                }
                out.write(b)
                prev = b
            }
        }

        private fun handleClient(client: Socket) {
            client.use { s ->
                s.soTimeout = 10_000
                val input = BufferedInputStream(s.getInputStream())
                val output = BufferedOutputStream(s.getOutputStream())
                val requestLine = readLineAscii(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].trim().uppercase(Locale.ROOT)
                val path = parts[1].substringBefore('?')
                val headers = LinkedHashMap<String, String>()
                while (true) {
                    val line = readLineAscii(input) ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val k = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                        val v = line.substring(colon + 1).trim()
                        headers[k] = if (headers.containsKey(k)) "${headers[k]}; $v" else v
                    }
                }
                val handler = routes[path]
                val resp = handler?.invoke(MiniRequest(method, path, headers))
                    ?: MiniResponse(404, "Not Found")

                val sb = StringBuilder()
                sb.append("HTTP/1.1 ").append(resp.status).append(' ').append(resp.reason).append("\r\n")
                var hasContentLength = false
                resp.headers.forEach { (k, v) ->
                    if (k.equals("Content-Length", ignoreCase = true)) hasContentLength = true
                    sb.append(k).append(": ").append(v).append("\r\n")
                }
                if (!hasContentLength) {
                    sb.append("Content-Length: ").append(resp.body.size).append("\r\n")
                }
                sb.append("Connection: close\r\n\r\n")
                output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
                if (method != "HEAD" && resp.body.isNotEmpty()) {
                    output.write(resp.body)
                }
                output.flush()
            }
        }

        override fun close() {
            running.set(false)
            runCatching { socket.close() }
            pool.shutdownNow()
        }
    }

    private lateinit var server: MiniHttpServer
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("breeze_dl_test").toFile()
        server = MiniHttpServer().also { it.start() }
    }

    @After
    fun tearDown() {
        server.close()
        tempDir.deleteRecursively()
    }

    private fun baseUrl(path: String): String = "http://127.0.0.1:${server.port}$path"

    private fun makePayload(sizeBytes: Int): ByteArray {
        val data = ByteArray(sizeBytes)
        for (i in data.indices) {
            data[i] = ((i * 31 + 17) and 0xFF).toByte()
        }
        return data
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun parseRange(header: String?, totalSize: Int): Pair<Int, Int>? {
        if (header.isNullOrBlank()) return null
        val match = Regex("""bytes=(\d+)-(\d*)""", RegexOption.IGNORE_CASE).find(header.trim()) ?: return null
        val start = match.groupValues[1].toIntOrNull() ?: return null
        val endRaw = match.groupValues[2]
        val end = if (endRaw.isBlank()) totalSize - 1 else (endRaw.toIntOrNull() ?: return null)
        if (start < 0 || start >= totalSize || end < start) return null
        return start to end.coerceAtMost(totalSize - 1)
    }

    @Test
    fun rejectsOriginHeaderWith403_succeedsWithoutOrigin() = runBlocking {
        val payload = makePayload(64 * 1024)
        val sawOrigin = AtomicBoolean(false)

        server.route("/no-origin.bin") { req ->
            if (req.hasHeader("Origin")) {
                sawOrigin.set(true)
                return@route MiniResponse(403, "Forbidden")
            }
            MiniResponse(
                200, "OK", payload,
                listOf("Content-Type" to "application/octet-stream", "Accept-Ranges" to "none")
            )
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/no-origin.bin"),
            fileName = "no-origin.bin",
            partsRequested = 4,
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            referer = "https://example.com/page",
            onProgress = {}
        )

        assertFalse("Downloader must never send Origin header on GET/HEAD", sawOrigin.get())
        assertTrue("Expected success: ${result.exceptionOrNull()}", result.isSuccess)
        assertArrayEquals(payload, result.getOrThrow().readBytes())
    }

    @Test
    fun headAndRange403_fallsBackToPlainGet() = runBlocking {
        val payload = makePayload(96 * 1024)

        server.route("/plain-only.bin") { req ->
            if (req.method == "HEAD" || req.hasHeader("Range")) {
                return@route MiniResponse(403, "Forbidden")
            }
            MiniResponse(200, "OK", payload, listOf("Content-Type" to "application/octet-stream"))
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/plain-only.bin"),
            fileName = "plain-only.bin",
            partsRequested = 8,
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            onProgress = {}
        )

        assertTrue("Expected success via plain GET fallback: ${result.exceptionOrNull()}", result.isSuccess)
        assertArrayEquals(payload, result.getOrThrow().readBytes())
    }

    @Test
    fun refererRejectedWith403_fallsBackAndDropsReferer() = runBlocking {
        val payload = makePayload(48 * 1024)

        server.route("/no-ref.bin") { req ->
            if (req.hasHeader("Referer")) {
                return@route MiniResponse(403, "Forbidden")
            }
            MiniResponse(200, "OK", payload, listOf("Content-Type" to "application/octet-stream"))
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/no-ref.bin"),
            fileName = "no-ref.bin",
            partsRequested = 4,
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            referer = "https://strict-site.example/download",
            onProgress = {}
        )

        assertTrue("Expected fallback without Referer to succeed: ${result.exceptionOrNull()}", result.isSuccess)
        assertArrayEquals(payload, result.getOrThrow().readBytes())
    }

    @Test
    fun parallelRangeRejectedWith403_fallsBackCleanlyToSingleStream() = runBlocking {
        val payload = makePayload(256 * 1024)

        server.route("/throttle-parallel.bin") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Length" to payload.size.toString(),
                        "Accept-Ranges" to "bytes"
                    )
                )
            }
            val rangeHdr = req.header("Range")
            if (rangeHdr != null) {
                if (!rangeHdr.equals("bytes=0-", ignoreCase = true)) {
                    return@route MiniResponse(403, "Forbidden")
                }
                val parsed = parseRange(rangeHdr, payload.size)
                if (parsed != null) {
                    val (start, end) = parsed
                    val slice = payload.copyOfRange(start, end + 1)
                    return@route MiniResponse(
                        206, "Partial Content", slice,
                        listOf(
                            "Content-Type" to "application/octet-stream",
                            "Accept-Ranges" to "bytes",
                            "Content-Range" to "bytes $start-$end/${payload.size}"
                        )
                    )
                }
            }
            MiniResponse(200, "OK", payload, listOf("Content-Type" to "application/octet-stream"))
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/throttle-parallel.bin"),
            fileName = "throttle-parallel.bin",
            partsRequested = 4,
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            onProgress = {}
        )

        assertTrue("Expected single-stream fallback to succeed: ${result.exceptionOrNull()}", result.isSuccess)
        val file = result.getOrThrow()
        assertEquals(sha256(payload), sha256(file.readBytes()))
        val leftovers = tempDir.listFiles { f -> f.name.contains(".part") }.orEmpty()
        assertEquals("Expected all .part files cleaned up", 0, leftovers.size)
    }

    @Test
    fun multiPart206_downloadsLargePayloadByteForByte() = runBlocking {
        val payload = makePayload(512 * 1024 + 137)
        val partialHits = AtomicInteger(0)

        server.route("/multipart.bin") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Length" to payload.size.toString(),
                        "Accept-Ranges" to "bytes"
                    )
                )
            }
            val parsed = parseRange(req.header("Range"), payload.size)
            if (parsed != null) {
                partialHits.incrementAndGet()
                val (start, end) = parsed
                val slice = payload.copyOfRange(start, end + 1)
                MiniResponse(
                    206, "Partial Content", slice,
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Accept-Ranges" to "bytes",
                        "Content-Range" to "bytes $start-$end/${payload.size}"
                    )
                )
            } else {
                MiniResponse(200, "OK", payload, listOf("Content-Type" to "application/octet-stream"))
            }
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/multipart.bin"),
            fileName = "multipart.bin",
            partsRequested = 4,
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            onProgress = {}
        )

        assertTrue("Expected multi-part download success: ${result.exceptionOrNull()}", result.isSuccess)
        assertTrue("Expected multiple HTTP 206 requests", partialHits.get() >= 4)
        val file = result.getOrThrow()
        assertEquals(payload.size.toLong(), file.length())
        assertEquals(sha256(payload), sha256(file.readBytes()))
        val leftovers = tempDir.listFiles { f -> f.name.contains(".part") }.orEmpty()
        assertEquals(0, leftovers.size)
    }

    @Test
    fun redirect302WithSetCookie_carriesCookieAndCompletes() = runBlocking {
        val payload = makePayload(128 * 1024)

        server.route("/start-redirect") {
            MiniResponse(
                302, "Found", ByteArray(0),
                listOf(
                    "Set-Cookie" to "dl_token=breeze_ok; Path=/; HttpOnly",
                    "Location" to "/protected.bin"
                )
            )
        }

        server.route("/protected.bin") { req ->
            val cookie = req.header("Cookie").orEmpty()
            if (!cookie.contains("dl_token=breeze_ok")) {
                return@route MiniResponse(403, "Forbidden")
            }
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Length" to payload.size.toString(),
                        "Accept-Ranges" to "bytes"
                    )
                )
            }
            val parsed = parseRange(req.header("Range"), payload.size)
            if (parsed != null) {
                val (start, end) = parsed
                val slice = payload.copyOfRange(start, end + 1)
                MiniResponse(
                    206, "Partial Content", slice,
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Accept-Ranges" to "bytes",
                        "Content-Range" to "bytes $start-$end/${payload.size}"
                    )
                )
            } else {
                MiniResponse(
                    200, "OK", payload,
                    listOf("Content-Type" to "application/octet-stream", "Accept-Ranges" to "bytes")
                )
            }
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/start-redirect"),
            fileName = "protected.bin",
            partsRequested = 4,
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            onProgress = {}
        )

        assertTrue("Expected redirect+Set-Cookie download to succeed: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals(sha256(payload), sha256(result.getOrThrow().readBytes()))
    }

    @Test
    fun permanent403_failsFastWithActionableMessage() = runBlocking {
        server.route("/forbidden.bin") {
            MiniResponse(403, "Forbidden")
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/forbidden.bin"),
            fileName = "forbidden.bin",
            partsRequested = 4,
            retryLimit = 5,
            retryIntervalSec = 10,
            speedLimitKBps = 0,
            outputDir = tempDir,
            onProgress = {}
        )

        assertTrue("Expected permanent 403 to fail", result.isFailure)
        val msg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected actionable HTTP 403 message, got: $msg", msg.contains("403"))
        assertFalse("Must not leave corrupt output file", File(tempDir, "forbidden.bin").exists())
    }

    @Test
    fun htmlChallengePage_rejectedForBinaryExtension() = runBlocking {
        val html = "<html><body>Access check</body></html>".toByteArray()
        server.route("/video.mkv") {
            MiniResponse(200, "OK", html, listOf("Content-Type" to "text/html; charset=utf-8"))
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/video.mkv"),
            fileName = "video.mkv",
            partsRequested = 4,
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            onProgress = {}
        )

        assertTrue(result.isFailure)
        val msg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected webpage rejection message, got: $msg", msg.contains("webpage", ignoreCase = true))
    }

    @Test
    fun resume416WhenAlreadyComplete_completesCleanly() = runBlocking {
        val payload = makePayload(32 * 1024)
        val existing = File(tempDir, "already-done.bin").apply { writeBytes(payload) }

        server.route("/already-done.bin") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Length" to payload.size.toString(),
                        "Accept-Ranges" to "bytes"
                    )
                )
            }
            val rangeHdr = req.header("Range").orEmpty()
            if (rangeHdr.startsWith("bytes=${payload.size}-")) {
                return@route MiniResponse(
                    416, "Range Not Satisfiable", ByteArray(0),
                    listOf("Content-Range" to "bytes */${payload.size}")
                )
            }
            MiniResponse(
                200, "OK", payload,
                listOf("Content-Type" to "application/octet-stream", "Accept-Ranges" to "bytes")
            )
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/already-done.bin"),
            fileName = "already-done.bin",
            partsRequested = 1,
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            existingFilePath = existing.absolutePath,
            onProgress = {}
        )

        assertTrue("Expected 416 already-complete resume to succeed: ${result.exceptionOrNull()}", result.isSuccess)
        assertArrayEquals(payload, result.getOrThrow().readBytes())
    }

    @Test
    fun mergeCookieStrings_deduplicatesAndPreservesFirstValue() {
        val merged = MultiPartDownloader.mergeCookieStrings(
            "a=1; b=2",
            "b=override; c=3",
            null,
            "  c=ignored; d=4=5 "
        )
        assertEquals("a=1; b=2; c=3; d=4=5", merged)
    }

    @Test
    fun duplicateFileNameHelpers_buildAndIncrementCleanly() {
        assertEquals("movie.mp4", MultiPartDownloader.buildDiskFileName("movie", "mp4"))
        assertEquals("movie.mp4", MultiPartDownloader.buildDiskFileName("movie.mp4", "mp4"))

        val dup1 = MultiPartDownloader.suggestDuplicateBaseName(
            baseName = "movie",
            fileExt = "mp4",
            existingDiskNames = setOf("movie.mp4"),
            existingRecordDiskNames = setOf("movie (1).mp4")
        )
        assertEquals("movie (2)", dup1)

        val dupFromExistingCopy = MultiPartDownloader.suggestDuplicateBaseName(
            baseName = "movie (1)",
            fileExt = "mp4",
            existingDiskNames = setOf("movie.mp4", "movie (1).mp4"),
            existingRecordDiskNames = emptySet()
        )
        assertEquals("movie (2)", dupFromExistingCopy)
    }

    @Test
    fun overwriteExisting_replacesTargetFileAndLeavesNoDuplicateCopy() = runBlocking {
        val oldPayload = "old-content".toByteArray()
        val newPayload = makePayload(24 * 1024)
        val existingFile = File(tempDir, "clip.bin").apply { writeBytes(oldPayload) }
        File(tempDir, "clip.bin.part0").writeText("stale-part")

        server.route("/clip.bin") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Length" to newPayload.size.toString(),
                        "Accept-Ranges" to "bytes"
                    )
                )
            }
            val rangeHdr = req.header("Range").orEmpty()
            if (rangeHdr.startsWith("bytes=")) {
                val parts = rangeHdr.removePrefix("bytes=").split("-")
                val start = parts[0].toInt()
                val end = parts[1].toInt().coerceAtMost(newPayload.lastIndex)
                val slice = newPayload.copyOfRange(start, end + 1)
                MiniResponse(
                    206, "Partial Content", slice,
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Range" to "bytes $start-$end/${newPayload.size}",
                        "Accept-Ranges" to "bytes"
                    )
                )
            } else {
                MiniResponse(
                    200, "OK", newPayload,
                    listOf("Content-Type" to "application/octet-stream", "Accept-Ranges" to "bytes")
                )
            }
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/clip.bin"),
            fileName = "clip.bin",
            partsRequested = 2,
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            overwriteExisting = true,
            onProgress = {}
        )

        assertTrue("Expected overwrite download to succeed: ${result.exceptionOrNull()}", result.isSuccess)
        val out = result.getOrThrow()
        assertEquals(existingFile.absolutePath, out.absolutePath)
        assertArrayEquals(newPayload, out.readBytes())
        assertFalse(File(tempDir, "clip (1).bin").exists())
        assertFalse(File(tempDir, "clip.bin.part0").exists())
    }
}

