package app.breeze.browser.data

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.Reader

/**
 * Memory-safe bounded stream readers that abort immediately when a response or file exceeds
 * the configured limit, preventing out-of-memory crashes on large or hostile payloads.
 */
object BoundedStreamReader {

    /**
     * Reads at most [maxBytes] from [input].
     * If more than [maxBytes] bytes are present, returns `null` immediately without allocating the rest.
     */
    fun readBytesOrNull(input: InputStream, maxBytes: Int): ByteArray? {
        if (maxBytes <= 0) return null
        val buffer = ByteArray(minOf(8 * 1024, maxBytes))
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val remaining = maxBytes - total
            val toRead = minOf(buffer.size, remaining + 1)
            val read = input.read(buffer, 0, toRead)
            if (read == -1) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /**
     * Reads at most [maxChars] characters from [reader].
     * When [truncateIfExceeded] is true, returns the first [maxChars] characters cleanly.
     * When false, returns `null` if the stream exceeds [maxChars].
     */
    fun readText(reader: Reader, maxChars: Int, truncateIfExceeded: Boolean = false): String? {
        if (maxChars <= 0) return if (truncateIfExceeded) "" else null
        val buffer = CharArray(minOf(4 * 1024, maxChars))
        val sb = StringBuilder()
        while (true) {
            val remaining = maxChars - sb.length
            val toRead = if (truncateIfExceeded) {
                minOf(buffer.size, remaining)
            } else {
                minOf(buffer.size, remaining + 1)
            }
            if (toRead <= 0) break
            val read = reader.read(buffer, 0, toRead)
            if (read == -1) break
            if (!truncateIfExceeded && sb.length + read > maxChars) {
                return null
            }
            sb.appendRange(buffer, 0, read)
        }
        return sb.toString()
    }
}
