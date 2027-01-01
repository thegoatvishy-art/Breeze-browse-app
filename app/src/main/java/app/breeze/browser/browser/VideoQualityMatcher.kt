package app.breeze.browser.browser

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.runtime.Immutable
import app.breeze.browser.data.GrabberCategory
import app.breeze.browser.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

@Immutable
data class VerifiedVideoQuality(
    val label: String,
    val url: String,
    val resolutionRank: Int,
    val extension: String,
    val verifiedBy: String
)

/**
 * Verifies that candidate video quality streams actually belong to the same video:
 * 1. Parses real HLS master playlist (#EXT-X-STREAM-INF) quality variants when playing an .m3u8 stream.
 * 2. Cross-checks Media Grabber candidates by container/file type, duration match (<= 3s or <= 3%),
 *    and normalized host/stem identity so unrelated videos on the same page are never mixed in.
 */
object VideoQualityMatcher {

    private val resolutionRegex = Regex("""(\d{3,4})[pP]|(\d{3,4})x(\d{3,4})""")
    private val qualitySuffixRegex = Regex("""(?i)[_\-.]?(2160|1440|1080|720|540|480|360|240|144|uhd|4k|fhd|hd|sd|low|med|high|p)$""")
    private val videoExtensions = setOf(".mp4", ".m3u8", ".webm", ".mkv", ".mov", ".m4v", ".ts", ".flv")

    suspend fun findVerifiedQualities(
        activeUrl: String,
        activeDurationMs: Long,
        headers: Map<String, String>,
        candidates: List<MediaItem>
    ): List<VerifiedVideoQuality> = withContext(Dispatchers.IO) {
        val results = LinkedHashMap<String, VerifiedVideoQuality>()
        val activeExt = extractExtension(activeUrl)
        val activeLabel = inferQualityLabel(activeUrl, "")

        // Always include the currently playing stream first
        results[activeUrl] = VerifiedVideoQuality(
            label = activeLabel.ifBlank { "Auto" },
            url = activeUrl,
            resolutionRank = inferResolutionRank(activeLabel, activeUrl),
            extension = activeExt,
            verifiedBy = "Current"
        )

        // 1. If playing an HLS playlist, extract real quality variants directly from #EXT-X-STREAM-INF
        if (activeExt == ".m3u8" || activeUrl.contains(".m3u8", ignoreCase = true)) {
            parseHlsMasterVariants(activeUrl, headers).forEach { variant ->
                results.putIfAbsent(variant.url, variant)
            }
        }

        // 2. Verify Media Grabber candidates belong to the exact same video
        val videoCandidates = candidates
            .filter { item ->
                item.url.isNotBlank() &&
                    item.url != activeUrl &&
                    !item.url.startsWith("blob:", ignoreCase = true) &&
                    (item.category == GrabberCategory.VIDEO || isVideoUrl(item.url, item.extension))
            }
            .distinctBy { it.url }
            .take(8)

        // Avoid opening extra HTTP connections (e.g. Gofile rate limits) when there are no other candidates to verify
        if (videoCandidates.isEmpty()) {
            return@withContext results.values.toList()
        }

        val resolvedActiveDurationMs = if (activeDurationMs > 1_000L) {
            activeDurationMs
        } else {
            probeDurationMs(activeUrl, headers)
        }
        val activeHost = UrlUtils.canonicalHost(activeUrl)
        val activeStem = normalizedStem(activeUrl)
        val activeTypeFamily = typeFamily(activeExt)

        for (candidate in videoCandidates) {
            val candExt = candidate.extension.lowercase().ifBlank { extractExtension(candidate.url) }
            val candHost = UrlUtils.canonicalHost(candidate.url)
            val candStem = normalizedStem(candidate.url)
            val candFamily = typeFamily(candExt)

            // Must match compatible video file type family
            if (activeTypeFamily.isNotEmpty() && candFamily.isNotEmpty() && activeTypeFamily != candFamily) {
                continue
            }

            // Must share host or base filename stem to avoid mixing in random ad/trailer clips
            val stemMatches = activeStem.length >= 4 && candStem.length >= 4 &&
                (activeStem == candStem || activeStem.startsWith(candStem) || candStem.startsWith(activeStem))
            val sameHost = activeHost.isNotEmpty() && activeHost == candHost
            if (!sameHost && !stemMatches) continue

            // Verify length/duration whenever both durations can be resolved
            var verifiedReason = if (stemMatches) "Name & type match" else "Same source & type"
            if (resolvedActiveDurationMs > 1_500L) {
                val candDurationMs = probeDurationMs(candidate.url, headers)
                if (candDurationMs > 1_500L) {
                    val diff = abs(resolvedActiveDurationMs - candDurationMs)
                    val tolerance = maxOf(3_000L, (resolvedActiveDurationMs * 0.03f).toLong())
                    if (diff > tolerance) {
                        // Length mismatch — different video!
                        continue
                    }
                    verifiedReason = "Length & type verified"
                } else if (!stemMatches) {
                    // Couldn't confirm length and stem doesn't match — skip to stay strictly accurate
                    continue
                }
            } else if (!stemMatches) {
                continue
            }

            val label = inferQualityLabel(candidate.url, candidate.label)
            val rank = inferResolutionRank(label, candidate.url)
            results.putIfAbsent(
                candidate.url,
                VerifiedVideoQuality(
                    label = label.ifBlank { if (rank > 0) "${rank}p" else candExt.removePrefix(".").uppercase().ifBlank { "Stream" } },
                    url = candidate.url,
                    resolutionRank = rank,
                    extension = candExt,
                    verifiedBy = verifiedReason
                )
            )
        }

        results.values.sortedByDescending { it.resolutionRank }
    }

    private fun parseHlsMasterVariants(
        playlistUrl: String,
        headers: Map<String, String>
    ): List<VerifiedVideoQuality> {
        var conn: HttpURLConnection? = null
        return try {
            var currentUrl = playlistUrl
            val activeHeaders = LinkedHashMap<String, String>()
            headers.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) activeHeaders[k] = v }
            var hops = 0
            while (true) {
                val parsed = java.net.URI(currentUrl)
                val scheme = parsed.scheme?.lowercase(java.util.Locale.ROOT).orEmpty()
                if (scheme != "http" && scheme != "https") return emptyList()
                val opened = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    activeHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
                }
                val code = opened.responseCode
                if (code in 300..399 && hops < 4) {
                    val loc = opened.getHeaderField("Location").orEmpty().trim()
                    opened.disconnect()
                    if (loc.isBlank()) return emptyList()
                    val nextUri = parsed.resolve(loc)
                    val nextScheme = nextUri.scheme?.lowercase(java.util.Locale.ROOT).orEmpty()
                    if (nextScheme != "http" && nextScheme != "https") return emptyList()
                    if (scheme == "https" && nextScheme != "https") return emptyList()
                    val prevPort = if (parsed.port > 0) parsed.port else if (scheme == "https") 443 else 80
                    val nextPort = if (nextUri.port > 0) nextUri.port else if (nextScheme == "https") 443 else 80
                    val sameOrigin = scheme == nextScheme &&
                        parsed.host.orEmpty().equals(nextUri.host.orEmpty(), ignoreCase = true) &&
                        prevPort == nextPort
                    if (!sameOrigin) {
                        activeHeaders.entries.removeAll {
                            it.key.equals("Cookie", ignoreCase = true) ||
                                it.key.equals("Authorization", ignoreCase = true) ||
                                it.key.equals("Proxy-Authorization", ignoreCase = true)
                        }
                    }
                    currentUrl = nextUri.toString()
                    hops++
                    continue
                }
                conn = opened
                break
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val text = conn.inputStream.bufferedReader().use {
                app.breeze.browser.data.BoundedStreamReader.readText(it, 256 * 1024, truncateIfExceeded = false)
            } ?: return emptyList()
            if (!text.contains("#EXT-X-STREAM-INF")) return emptyList()
            val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            val baseUri = URL(currentUrl)
            buildList {
                var i = 0
                while (i < lines.size) {
                    val line = lines[i]
                    if (line.startsWith("#EXT-X-STREAM-INF:") && i + 1 < lines.size) {
                        val nextUrlLine = lines[i + 1]
                        if (!nextUrlLine.startsWith("#")) {
                            val resolved = runCatching { URL(baseUri, nextUrlLine).toString() }.getOrNull()
                            if (resolved != null) {
                                val resMatch = Regex("""RESOLUTION=(\d+)x(\d+)""").find(line)
                                val height = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                                val bw = Regex("""BANDWIDTH=(\d+)""").find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                                val label = when {
                                    height > 0 -> "${height}p"
                                    bw > 0L -> "${(bw / 1000L)} kbps"
                                    else -> "Auto"
                                }
                                add(
                                    VerifiedVideoQuality(
                                        label = label,
                                        url = resolved,
                                        resolutionRank = if (height > 0) height else (bw / 10_000L).toInt(),
                                        extension = ".m3u8",
                                        verifiedBy = "HLS master playlist"
                                    )
                                )
                            }
                        }
                    }
                    i++
                }
            }
        } catch (_: Exception) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    private fun probeDurationMs(url: String, headers: Map<String, String>): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                retriever.setDataSource(url, headers)
            } else {
                return -1L
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: -1L
        } catch (_: Exception) {
            -1L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractExtension(url: String): String {
        val path = Uri.parse(url).lastPathSegment.orEmpty().lowercase()
        val dot = path.lastIndexOf('.')
        return if (dot >= 0 && dot < path.length - 1) path.substring(dot) else ""
    }

    private fun isVideoUrl(url: String, extHint: String): Boolean {
        val e = extHint.lowercase().ifBlank { extractExtension(url) }
        return e in videoExtensions || url.contains(".m3u8", true) || url.contains(".mp4", true)
    }

    private fun typeFamily(ext: String): String = when (ext.lowercase()) {
        ".mp4", ".m4v", ".mov" -> "mp4"
        ".m3u8", ".ts" -> "hls"
        ".webm" -> "webm"
        ".mkv" -> "mkv"
        else -> ext.lowercase()
    }

    private fun normalizedStem(url: String): String {
        val segment = Uri.parse(url).lastPathSegment.orEmpty().lowercase()
        val withoutExt = segment.substringBeforeLast('.')
        return withoutExt
            .replace(qualitySuffixRegex, "")
            .replace(qualitySuffixRegex, "")
            .replace(Regex("""[^a-z0-9]+"""), "")
    }

    private fun inferQualityLabel(url: String, fallbackLabel: String): String {
        val combined = "$fallbackLabel $url"
        val match = resolutionRegex.find(combined)
        val pVal = match?.groupValues?.getOrNull(1)?.toIntOrNull()
        val hVal = match?.groupValues?.getOrNull(3)?.toIntOrNull()
        val height = pVal ?: hVal
        if (height != null && height in 144..4320) return "${height}p"
        val low = combined.lowercase()
        return when {
            low.contains("4k") || low.contains("uhd") -> "2160p"
            low.contains("fhd") || low.contains("fullhd") -> "1080p"
            low.contains("hd") -> "720p"
            low.contains("sd") -> "480p"
            else -> ""
        }
    }

    private fun inferResolutionRank(label: String, url: String): Int {
        val match = Regex("""(\d{3,4})p""").find("$label $url")
        val p = match?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (p != null) return p
        return when {
            label.contains("4K", true) -> 2160
            label.contains("1080") -> 1080
            label.contains("720") -> 720
            label.contains("480") -> 480
            label.contains("360") -> 360
            else -> 0
        }
    }
}
