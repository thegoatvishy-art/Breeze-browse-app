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

    @Test
    fun pauseAndResumeSingleStream_sendsRangeFromOffsetAndDoesNotRestartFromZero() = runBlocking {
        val payload = makePayload(256 * 1024)
        val partialBytes = 100_000
        val tempPart = File(tempDir, "single.bin.part").apply {
            writeBytes(payload.copyOfRange(0, partialBytes))
        }
        val requestedStarts = mutableListOf<Long>()

        server.route("/single.bin") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Length" to payload.size.toString(),
                        "Accept-Ranges" to "bytes",
                        "ETag" to "\"v1-single\""
                    )
                )
            }
            val parsed = parseRange(req.header("Range"), payload.size)
            if (parsed != null) {
                requestedStarts.add(parsed.first.toLong())
                val slice = payload.copyOfRange(parsed.first, parsed.second + 1)
                MiniResponse(
                    206, "Partial Content", slice,
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Range" to "bytes ${parsed.first}-${parsed.second}/${payload.size}",
                        "ETag" to "\"v1-single\""
                    )
                )
            } else {
                MiniResponse(200, "OK", payload)
            }
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/single.bin"),
            fileName = "single.bin",
            partsRequested = 4,
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            savedEtag = "\"v1-single\"",
            savedTotalBytes = payload.size.toLong(),
            onProgress = {}
        )

        assertTrue("Expected resume success: ${result.exceptionOrNull()}", result.isSuccess)
        assertTrue("Expected Range request starting at exact offset $partialBytes, saw $requestedStarts", partialBytes.toLong() in requestedStarts)
        assertArrayEquals(payload, result.getOrThrow().readBytes())
        assertFalse("Temp .part file should be finalized", tempPart.exists())
    }

    @Test
    fun missingAcceptRangesHeader_detectedAsSupportedViaBytes0To0Probe() = runBlocking {
        val payload = makePayload(128 * 1024)
        server.route("/no-accept-ranges.bin") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Length" to payload.size.toString()
                    )
                )
            }
            val parsed = parseRange(req.header("Range"), payload.size)
            if (parsed != null) {
                val slice = payload.copyOfRange(parsed.first, parsed.second + 1)
                MiniResponse(
                    206, "Partial Content", slice,
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Range" to "bytes ${parsed.first}-${parsed.second}/${payload.size}"
                    )
                )
            } else {
                MiniResponse(200, "OK", payload)
            }
        }

        val probe = MultiPartDownloader.probeLink(baseUrl("/no-accept-ranges.bin"))
        assertEquals(app.breeze.browser.data.ResumeSupportState.SUPPORTED, probe.resumeState)
        assertTrue(probe.supportsRange)
        assertEquals(payload.size.toLong(), probe.contentLength)
    }

    @Test
    fun serverRejectingRangeReturns200_detectedAsUnsupported() = runBlocking {
        val payload = makePayload(16 * 1024)
        server.route("/no-range-200.bin") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Length" to payload.size.toString()
                    )
                )
            }
            MiniResponse(
                200, "OK", payload,
                listOf("Content-Type" to "application/octet-stream")
            )
        }

        val probe = MultiPartDownloader.probeLink(baseUrl("/no-range-200.bin"))
        assertEquals(app.breeze.browser.data.ResumeSupportState.UNSUPPORTED, probe.resumeState)
        assertFalse(probe.supportsRange)
    }

    @Test
    fun resumeChangedEtag_failsSafelyAndPreservesPartialBytes() = runBlocking {
        val payload = makePayload(96 * 1024)
        val partialBytes = payload.copyOfRange(0, 40_000)
        val partFile = File(tempDir, "changed.bin.part").apply { writeBytes(partialBytes) }

        server.route("/changed.bin") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Length" to payload.size.toString(),
                        "Accept-Ranges" to "bytes",
                        "ETag" to "\"v2-new\""
                    )
                )
            }
            val parsed = parseRange(req.header("Range"), payload.size)
            if (parsed != null) {
                MiniResponse(
                    206, "Partial Content", payload.copyOfRange(parsed.first, parsed.second + 1),
                    listOf(
                        "Content-Range" to "bytes ${parsed.first}-${parsed.second}/${payload.size}",
                        "ETag" to "\"v2-new\""
                    )
                )
            } else {
                MiniResponse(200, "OK", payload, listOf("ETag" to "\"v2-new\""))
            }
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/changed.bin"),
            fileName = "changed.bin",
            partsRequested = 1,
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            savedEtag = "\"v1-old\"",
            savedTotalBytes = payload.size.toLong(),
            onProgress = {}
        )

        assertTrue("Expected failure on changed ETag", result.isFailure)
        assertTrue("Partial file must be preserved untouched", partFile.exists())
        assertArrayEquals(partialBytes, partFile.readBytes())
    }

    @Test
    fun resumeReceivingHttp200_neverAppendsOrTruncatesPartialFile() = runBlocking {
        val payload = makePayload(80 * 1024)
        val partialBytes = payload.copyOfRange(0, 25_000)
        val partFile = File(tempDir, "ignore-range.bin.part").apply { writeBytes(partialBytes) }

        server.route("/ignore-range.bin") { req ->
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
            MiniResponse(200, "OK", payload, listOf("Content-Type" to "application/octet-stream"))
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/ignore-range.bin"),
            fileName = "ignore-range.bin",
            partsRequested = 1,
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            onProgress = {}
        )

        assertTrue("Expected failure when server replies 200 to resume Range request", result.isFailure)
        assertTrue("Partial file must remain intact", partFile.exists())
        assertArrayEquals(partialBytes, partFile.readBytes())
    }

    @Test
    fun parallelMultiPartRestartFromSidecar_resumesRemainingOffsetsWithoutResetting() = runBlocking {
        val payload = makePayload(2 * 1024 * 1024) // 2 MB large file
        val parts = 4
        val chunkSize = (payload.size.toLong() + parts - 1) / parts
        val prefilledOffsets = LongArray(parts)

        // Pre-populate 50% of each part file + sidecar to simulate force-close / app restart.
        for (i in 0 until parts) {
            val start = i * chunkSize
            val end = ((i + 1) * chunkSize - 1).coerceAtMost(payload.size.toLong() - 1)
            val partLen = (end - start + 1)
            val half = (partLen / 2).toInt()
            File(tempDir, "large.bin.part$i").writeBytes(payload.copyOfRange(start.toInt(), start.toInt() + half))
            prefilledOffsets[i] = start + half
        }
        MultiPartDownloader.writeMetadata(
            File(tempDir, "large.bin"),
            PartialDownloadMetadata(
                url = baseUrl("/large.bin"),
                destFileName = "large.bin",
                totalBytes = payload.size.toLong(),
                partsCount = parts,
                downloadedBytes = payload.size.toLong() / 2L,
                resumeState = app.breeze.browser.data.ResumeSupportState.SUPPORTED,
                etag = "\"v1-2mb\""
            )
        )

        val seenRanges = ConcurrentHashMap.newKeySet<Long>()
        server.route("/large.bin") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Length" to payload.size.toString(),
                        "Accept-Ranges" to "bytes",
                        "ETag" to "\"v1-2mb\""
                    )
                )
            }
            val parsed = parseRange(req.header("Range"), payload.size)
            if (parsed != null) {
                if (!(parsed.first == 0 && parsed.second == 0)) {
                    seenRanges.add(parsed.first.toLong())
                }
                MiniResponse(
                    206, "Partial Content", payload.copyOfRange(parsed.first, parsed.second + 1),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Range" to "bytes ${parsed.first}-${parsed.second}/${payload.size}",
                        "ETag" to "\"v1-2mb\""
                    )
                )
            } else {
                MiniResponse(200, "OK", payload)
            }
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/large.bin"),
            fileName = "large.bin",
            partsRequested = 8, // intentionally different from saved 4 to verify sidecar part count is preserved!
            retryLimit = 2,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            onProgress = {}
        )

        assertTrue("Expected large restart resume success: ${result.exceptionOrNull()}", result.isSuccess)
        for (expectedStart in prefilledOffsets) {
            assertTrue("Expected Range start $expectedStart, saw $seenRanges", seenRanges.contains(expectedStart))
        }
        val out = result.getOrThrow()
        assertEquals(payload.size.toLong(), out.length())
        assertEquals(sha256(payload), sha256(out.readBytes()))
        assertFalse("Sidecar metadata should be deleted after completion", File(tempDir, "large.bin.breeze.meta").exists())
    }

    @Test
    fun parallelThrottledAfterPartialBytes_fallsBackSequentiallyAndCompletes() = runBlocking {
        val payload = makePayload(512 * 1024)
        val activeConnections = AtomicInteger(0)

        // Pre-seed part 0 so partial bytes exist before parallel rejection occurs.
        File(tempDir, "seq-fallback.bin.part0").writeBytes(payload.copyOfRange(0, 64 * 1024))
        MultiPartDownloader.writeMetadata(
            File(tempDir, "seq-fallback.bin"),
            PartialDownloadMetadata(
                url = baseUrl("/seq-fallback.bin"),
                destFileName = "seq-fallback.bin",
                totalBytes = payload.size.toLong(),
                partsCount = 4,
                downloadedBytes = 65536L,
                resumeState = app.breeze.browser.data.ResumeSupportState.SUPPORTED,
                etag = "\"seq-v1\""
            )
        )

        server.route("/seq-fallback.bin") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Length" to payload.size.toString(),
                        "Accept-Ranges" to "bytes",
                        "ETag" to "\"seq-v1\""
                    )
                )
            }
            val parsed = parseRange(req.header("Range"), payload.size)
            if (parsed != null) {
                if (parsed.first == 0 && parsed.second == 0) {
                    return@route MiniResponse(
                        206, "Partial Content", payload.copyOfRange(0, 1),
                        listOf("Content-Range" to "bytes 0-0/${payload.size}", "ETag" to "\"seq-v1\"")
                    )
                }
                val concurrent = activeConnections.incrementAndGet()
                try {
                    if (concurrent > 1) {
                        return@route MiniResponse(503, "Too Many Connections")
                    }
                    Thread.sleep(25L)
                    MiniResponse(
                        206, "Partial Content", payload.copyOfRange(parsed.first, parsed.second + 1),
                        listOf("Content-Range" to "bytes ${parsed.first}-${parsed.second}/${payload.size}", "ETag" to "\"seq-v1\"")
                    )
                } finally {
                    activeConnections.decrementAndGet()
                }
            } else {
                MiniResponse(200, "OK", payload)
            }
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/seq-fallback.bin"),
            fileName = "seq-fallback.bin",
            partsRequested = 4,
            retryLimit = 3,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            onProgress = {}
        )

        assertTrue("Expected sequential fallback to succeed without wiping partial bytes: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals(sha256(payload), sha256(result.getOrThrow().readBytes()))
    }

    @Test
    fun pureHelperTests_etagAndContentRangeValidation() {
        assertTrue(MultiPartDownloader.isStrongEtag("\"abc123\""))
        assertFalse(MultiPartDownloader.isStrongEtag("W/\"abc123\""))
        assertFalse(MultiPartDownloader.isStrongEtag(""))

        assertEquals("\"abc\"", MultiPartDownloader.selectIfRangeValidator("\"abc\"", "Wed, 21 Oct 2015 07:28:00 GMT"))
        assertEquals("Wed, 21 Oct 2015 07:28:00 GMT", MultiPartDownloader.selectIfRangeValidator("W/\"weak\"", "Wed, 21 Oct 2015 07:28:00 GMT"))

        assertTrue(MultiPartDownloader.isValidPartialRange("bytes 100-199/1000", expectedStart = 100L, expectedTotal = 1000L))
        assertFalse(MultiPartDownloader.isValidPartialRange("bytes 0-199/1000", expectedStart = 100L, expectedTotal = 1000L))
        assertFalse(MultiPartDownloader.isValidPartialRange("bytes 100-199/2000", expectedStart = 100L, expectedTotal = 1000L))
        assertFalse(MultiPartDownloader.isValidPartialRange(null, expectedStart = 0L, expectedTotal = -1L))

        assertTrue(MultiPartDownloader.isResourceModified("\"v1\"", "", "\"v2\"", ""))
        assertFalse(MultiPartDownloader.isResourceModified("\"v1\"", "", "\"v1\"", ""))
        assertTrue(MultiPartDownloader.isResourceModified("", "Mon, 01 Jan 2024 00:00:00 GMT", "", "Tue, 02 Jan 2024 00:00:00 GMT"))
    }

    @Test
    fun probeLink_extractsRfc5987FilenameAndSniffsMp4AndMkvMagicBytes() = runBlocking {
        val mp4Payload = ByteArray(1024).apply {
            byteArrayOf(0x00, 0x00, 0x00, 0x20, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte())
                .copyInto(this)
        }
        server.route("/dl/stream-mp4") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Length" to mp4Payload.size.toString(),
                        "Accept-Ranges" to "bytes",
                        "Content-Disposition" to "attachment; filename*=UTF-8''Cool%20Trailer"
                    )
                )
            }
            val parsed = parseRange(req.header("Range"), mp4Payload.size)
            if (parsed != null) {
                MiniResponse(
                    206, "Partial Content", mp4Payload.copyOfRange(parsed.first, parsed.second + 1),
                    listOf(
                        "Content-Type" to "application/octet-stream",
                        "Content-Range" to "bytes ${parsed.first}-${parsed.second}/${mp4Payload.size}",
                        "Content-Disposition" to "attachment; filename*=UTF-8''Cool%20Trailer"
                    )
                )
            } else {
                MiniResponse(200, "OK", mp4Payload, listOf("Content-Type" to "application/octet-stream"))
            }
        }

        val mp4Probe = MultiPartDownloader.probeLink(baseUrl("/dl/stream-mp4"))
        assertTrue(mp4Probe.ok)
        assertEquals("mp4", mp4Probe.extension)
        assertEquals("Cool Trailer.mp4", mp4Probe.fileName)
        assertEquals(mp4Payload.size.toLong(), mp4Probe.contentLength)
    }

    @Test
    fun segmentedDownload_mkvPayloadCompletesWithoutPartSuffixOrCorruption() = runBlocking {
        val mkvPayload = ByteArray(160 * 1024) { i -> ((i * 31 + 17) and 0xFF).toByte() }.apply {
            byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x9F.toByte(), 0x42, 0x86.toByte(), 0x81.toByte())
                .copyInto(this)
        }
        server.route("/movie.mkv") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "video/x-matroska",
                        "Content-Length" to mkvPayload.size.toString(),
                        "Accept-Ranges" to "bytes",
                        "ETag" to "\"mkv-1\""
                    )
                )
            }
            val parsed = parseRange(req.header("Range"), mkvPayload.size)
            if (parsed != null) {
                MiniResponse(
                    206, "Partial Content", mkvPayload.copyOfRange(parsed.first, parsed.second + 1),
                    listOf(
                        "Content-Type" to "video/x-matroska",
                        "Content-Range" to "bytes ${parsed.first}-${parsed.second}/${mkvPayload.size}",
                        "ETag" to "\"mkv-1\""
                    )
                )
            } else {
                MiniResponse(200, "OK", mkvPayload, listOf("Content-Type" to "video/x-matroska"))
            }
        }

        var lastTempPath = "unset"
        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/movie.mkv"),
            fileName = "movie.mkv",
            partsRequested = 8,
            retryLimit = 3,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            onProgress = { lastTempPath = it.tempFilePath }
        )

        assertTrue("Expected MKV download success: ${result.exceptionOrNull()}", result.isSuccess)
        val outFile = result.getOrThrow()
        assertEquals("movie.mkv", outFile.name)
        assertEquals("", lastTempPath)
        assertFalse(File(tempDir, "movie.mkv.part").exists())
        assertFalse(File(tempDir, "movie.mkv.breeze.meta").exists())
        assertEquals(sha256(mkvPayload), sha256(outFile.readBytes()))
    }

    @Test
    fun segmentedDownload_rebalancePartsUpAndDownPreservesIntegrity() {
        val total = 1_000_000L
        val initial = MultiPartDownloader.initialSegments(total, 1)
        assertEquals(1, initial.size)

        // Simulate partial progress on single segment
        val progressed = listOf(initial[0].copy(downloaded = 120_000L))
        val scaledUp4 = MultiPartDownloader.rebalanceSegmentsForPartCount(progressed, 4)
        assertTrue(scaledUp4.size == 4)
        assertTrue(MultiPartDownloader.validateSegmentsIntegrity(scaledUp4, total))
        assertEquals(120_000L, scaledUp4.sumOf { it.downloaded })

        val scaledUp8 = MultiPartDownloader.rebalanceSegmentsForPartCount(scaledUp4, 8)
        assertTrue(scaledUp8.size == 8)
        assertTrue(MultiPartDownloader.validateSegmentsIntegrity(scaledUp8, total))
        assertEquals(120_000L, scaledUp8.sumOf { it.downloaded })

        // Scaling down keeps all existing byte intervals valid without losing any bytes
        val scaledDown2 = MultiPartDownloader.rebalanceSegmentsForPartCount(scaledUp8, 2)
        assertTrue(MultiPartDownloader.validateSegmentsIntegrity(scaledDown2, total))
        assertEquals(120_000L, scaledDown2.sumOf { it.downloaded })
    }

    @Test
    fun singleStream_truncatedResponseDoesNotRenamePartToMkv() = runBlocking {
        val declaredTotal = 50_000
        val truncatedBody = ByteArray(12_000) { (it % 251).toByte() }
        server.route("/truncated.mkv") { req ->
            if (req.method == "HEAD") {
                MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "video/x-matroska",
                        "Content-Length" to declaredTotal.toString(),
                        "Accept-Ranges" to "none"
                    )
                )
            } else {
                MiniResponse(
                    200, "OK", truncatedBody,
                    listOf(
                        "Content-Type" to "video/x-matroska",
                        "Content-Length" to declaredTotal.toString(),
                        "Accept-Ranges" to "none"
                    )
                )
            }
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/truncated.mkv"),
            fileName = "truncated.mkv",
            partsRequested = 1,
            retryLimit = 0,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            onProgress = {}
        )

        assertTrue("Expected truncated MKV download to fail rather than corrupt", result.isFailure)
        assertFalse("Truncated file must NEVER be renamed to final .mkv", File(tempDir, "truncated.mkv").exists())
    }

    @Test
    fun segmentedDownload_cdnCappedRangeRepliesCompleteCleanly() = runBlocking {
        val payload = ByteArray(96 * 1024) { i -> ((i * 19 + 3) and 0xFF).toByte() }
        val maxChunk = 16 * 1024
        server.route("/capped.mkv") { req ->
            if (req.method == "HEAD") {
                return@route MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "video/x-matroska",
                        "Content-Length" to payload.size.toString(),
                        "Accept-Ranges" to "bytes",
                        "ETag" to "\"cap-1\""
                    )
                )
            }
            val parsed = parseRange(req.header("Range"), payload.size)
            if (parsed != null) {
                val cappedEnd = minOf(parsed.second, parsed.first + maxChunk - 1)
                MiniResponse(
                    206, "Partial Content", payload.copyOfRange(parsed.first, cappedEnd + 1),
                    listOf(
                        "Content-Type" to "video/x-matroska",
                        "Content-Range" to "bytes ${parsed.first}-$cappedEnd/${payload.size}",
                        "ETag" to "\"cap-1\""
                    )
                )
            } else {
                MiniResponse(200, "OK", payload)
            }
        }

        val result = MultiPartDownloader.downloadFileToDir(
            url = baseUrl("/capped.mkv"),
            fileName = "capped.mkv",
            partsRequested = 4,
            retryLimit = 3,
            retryIntervalSec = 1,
            speedLimitKBps = 0,
            outputDir = tempDir,
            onProgress = {}
        )

        assertTrue("Expected CDN-capped 206 download success: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals(sha256(payload), sha256(result.getOrThrow().readBytes()))
    }

    @Test
    fun extensionDetection_stripsPartSuffixAndResolvesAmbiguousLinks() {
        val partStripped = MultiPartDownloader.splitFileNameAndExt(
            rawName = "Episode.01.1080p.mkv.part",
            url = "https://cdn.example.com/Episode.01.1080p.mkv.part",
            mimeType = "application/octet-stream"
        )
        assertEquals("Episode.01.1080p", partStripped.first)
        assertEquals("mkv", partStripped.second)

        val phpMkv = MultiPartDownloader.splitFileNameAndExt(
            rawName = "download.php",
            url = "https://cdn.example.com/download.php?id=99",
            mimeType = "video/x-matroska"
        )
        assertEquals("mkv", phpMkv.second)

        val titleWithYear = MultiPartDownloader.splitFileNameAndExt(
            rawName = "Movie.2026.1080p",
            url = "https://cdn.example.com/files/Movie.2026.1080p.mkv",
            mimeType = ""
        )
        assertEquals("Movie.2026.1080p", titleWithYear.first)
        assertEquals("mkv", titleWithYear.second)

        val queryMime = MultiPartDownloader.splitFileNameAndExt(
            rawName = "stream",
            url = "https://cdn.example.com/get?response-content-type=video%2Fx-matroska",
            mimeType = ""
        )
        assertEquals("mkv", queryMime.second)
    }

    @Test
    fun validateReplacementLink_acceptsCompatibleAndRejectsMismatches() = runBlocking {
        val mkvSize = 4096
        server.route("/fresh-good.mkv") { req ->
            if (req.method == "HEAD") {
                MiniResponse(
                    200, "OK", ByteArray(0),
                    listOf(
                        "Content-Type" to "video/x-matroska",
                        "Content-Length" to mkvSize.toString(),
                        "Accept-Ranges" to "bytes",
                        "ETag" to "\"same-etag\""
                    )
                )
            } else {
                MiniResponse(206, "Partial Content", ByteArray(1), listOf("Content-Range" to "bytes 0-0/$mkvSize", "ETag" to "\"same-etag\""))
            }
        }
        server.route("/wrong-size.mkv") {
            MiniResponse(
                200, "OK", ByteArray(0),
                listOf("Content-Type" to "video/x-matroska", "Content-Length" to "8192", "Accept-Ranges" to "bytes")
            )
        }
        server.route("/wrong-ext.mp4") {
            MiniResponse(
                200, "OK", ByteArray(0),
                listOf("Content-Type" to "video/mp4", "Content-Length" to mkvSize.toString(), "Accept-Ranges" to "bytes")
            )
        }
        server.route("/expired.html") {
            MiniResponse(
                200, "OK", "<html>expired</html>".toByteArray(),
                listOf("Content-Type" to "text/html; charset=utf-8")
            )
        }
        server.route("/no-range.mkv") {
            MiniResponse(
                200, "OK", ByteArray(0),
                listOf("Content-Type" to "video/x-matroska", "Content-Length" to mkvSize.toString(), "Accept-Ranges" to "none")
            )
        }

        val good = MultiPartDownloader.validateReplacementLink(
            newUrl = baseUrl("/fresh-good.mkv"),
            expectedFileName = "sample.mkv",
            expectedFileExt = "mkv",
            savedTotalBytes = mkvSize.toLong(),
            savedDownloadedBytes = 1024L,
            savedEtag = "\"same-etag\"",
            savedLastModified = ""
        )
        assertTrue("Expected compatible fresh link: ${good.reason}", good.compatible)

        val badSize = MultiPartDownloader.validateReplacementLink(
            newUrl = baseUrl("/wrong-size.mkv"),
            expectedFileName = "sample.mkv",
            expectedFileExt = "mkv",
            savedTotalBytes = mkvSize.toLong(),
            savedDownloadedBytes = 1024L,
            savedEtag = "",
            savedLastModified = ""
        )
        assertFalse(badSize.compatible)

        val badExt = MultiPartDownloader.validateReplacementLink(
            newUrl = baseUrl("/wrong-ext.mp4"),
            expectedFileName = "sample.mkv",
            expectedFileExt = "mkv",
            savedTotalBytes = mkvSize.toLong(),
            savedDownloadedBytes = 1024L,
            savedEtag = "",
            savedLastModified = ""
        )
        assertFalse(badExt.compatible)

        val badHtml = MultiPartDownloader.validateReplacementLink(
            newUrl = baseUrl("/expired.html"),
            expectedFileName = "sample.mkv",
            expectedFileExt = "mkv",
            savedTotalBytes = mkvSize.toLong(),
            savedDownloadedBytes = 1024L,
            savedEtag = "",
            savedLastModified = ""
        )
        assertFalse(badHtml.compatible)

        val badRange = MultiPartDownloader.validateReplacementLink(
            newUrl = baseUrl("/no-range.mkv"),
            expectedFileName = "sample.mkv",
            expectedFileExt = "mkv",
            savedTotalBytes = mkvSize.toLong(),
            savedDownloadedBytes = 1024L,
            savedEtag = "",
            savedLastModified = ""
        )
        assertFalse(badRange.compatible)
    }
}
