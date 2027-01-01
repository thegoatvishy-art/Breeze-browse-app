package app.breeze.browser.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.Charset
import java.security.MessageDigest
import java.util.Locale

data class SubtitleFormatDetection(
    val mimeType: String,
    val badge: String,
    val fileExtension: String,
    val isSupported: Boolean,
    val supportNote: String? = null
)

data class SubtitleValidationResult(
    val isValid: Boolean,
    val normalizedText: String = "",
    val format: SubtitleFormatDetection? = null,
    val errorReason: String? = null
)

data class SubtitleFetchSuccess(
    val content: String,
    val format: SubtitleFormatDetection,
    val displayName: String,
    val forwardedHeaders: Map<String, String>
)

data class SubtitleTrackModel(
    val trackKey: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val trackId: String?,
    val label: String,
    val language: String,
    val normalizedLanguage: String,
    val mimeType: String,
    val formatBadge: String,
    val isSupported: Boolean,
    val supportNote: String?,
    val isSelected: Boolean,
    val isExternal: Boolean,
    val isDefault: Boolean,
    val isForced: Boolean
)

data class AudioTrackModel(
    val trackKey: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val mimeType: String,
    val channelCount: Int,
    val bitrate: Int,
    val isSupported: Boolean,
    val isSelected: Boolean
)

data class AdaptiveVideoVariant(
    val trackKey: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val label: String,
    val isSelected: Boolean
)

sealed class SubtitleSelectionMode {
    data object AutoPreferred : SubtitleSelectionMode()
    data object Off : SubtitleSelectionMode()
    data class Specific(
        val trackKey: String,
        val trackId: String? = null,
        val language: String = "",
        val mimeType: String = "",
        val isExternal: Boolean = false
    ) : SubtitleSelectionMode()
}

data class ExternalSubtitleDescriptor(
    val cacheFilePath: String,
    val displayName: String,
    val mimeType: String,
    val formatBadge: String,
    val language: String = "und",
    val trackId: String = "${SubtitleEngine.EXTERNAL_TRACK_ID_PREFIX}1"
)

object SubtitleEngine {

    const val EXTERNAL_TRACK_ID_PREFIX = "breeze_ext_"
    private const val MAX_SUBTITLE_BYTES = 8 * 1024 * 1024 // 8 MB safety bound

    private val ISO_639_2_TO_1: Map<String, String> = mapOf(
        "eng" to "en",
        "hin" to "hi",
        "spa" to "es",
        "fra" to "fr",
        "fre" to "fr",
        "deu" to "de",
        "ger" to "de",
        "jpn" to "ja",
        "kor" to "ko",
        "zho" to "zh",
        "chi" to "zh",
        "ara" to "ar",
        "por" to "pt",
        "rus" to "ru",
        "ita" to "it",
        "ind" to "id",
        "ben" to "bn",
        "tam" to "ta",
        "tel" to "te",
        "mar" to "mr",
        "tur" to "tr",
        "vie" to "vi",
        "tha" to "th"
    )

    private val LANGUAGE_DISPLAY_NAMES: Map<String, String> = mapOf(
        "en" to "English",
        "hi" to "Hindi",
        "es" to "Spanish",
        "fr" to "French",
        "de" to "German",
        "ja" to "Japanese",
        "ko" to "Korean",
        "zh" to "Chinese",
        "ar" to "Arabic",
        "pt" to "Portuguese",
        "ru" to "Russian",
        "it" to "Italian",
        "id" to "Indonesian",
        "tr" to "Turkish",
        "vi" to "Vietnamese",
        "th" to "Thai"
    )

    private val SRT_HEADER_OR_CUE_REGEX = Regex(
        """(?m)^\s*\d{1,6}\s*\r?\n\s*\d{2}:\d{2}:\d{2}[,.]\d{3}\s*-->\s*\d{2}:\d{2}:\d{2}[,.]\d{3}"""
    )
    private val GENERIC_CUE_TIME_REGEX = Regex(
        """(?m)(\d{1,2}:)?\d{2}:\d{2}[,.]\d{3}\s*-->\s*(\d{1,2}:)?\d{2}:\d{2}[,.]\d{3}"""
    )

    fun normalizeLanguageTag(raw: String?): String {
        val cleaned = raw.orEmpty()
            .trim()
            .lowercase(Locale.ROOT)
            .replace('_', '-')
            .substringBefore('-')
            .substringBefore(';')
            .trim()
        if (cleaned.isEmpty() || cleaned == "und" || cleaned == "unknown") return ""
        return ISO_639_2_TO_1[cleaned] ?: cleaned
    }

    fun formatLanguageName(raw: String?): String {
        val rawClean = raw.orEmpty().trim()
        if (rawClean.isEmpty() || rawClean.equals("und", ignoreCase = true)) return "Unknown"
        val norm = normalizeLanguageTag(rawClean)
        return LANGUAGE_DISPLAY_NAMES[norm] ?: rawClean.uppercase(Locale.ROOT)
    }

    fun isBitmapOrUnsupportedSubtitleMime(mimeType: String?): Boolean {
        val m = mimeType.orEmpty().lowercase(Locale.ROOT)
        return m == MimeTypes.APPLICATION_PGS ||
            m == MimeTypes.APPLICATION_DVBSUBS ||
            m == MimeTypes.APPLICATION_VOBSUB ||
            m.contains("pgs") ||
            m.contains("vobsub") ||
            m.contains("dvd") ||
            m.contains("dvbsubs")
    }

    fun formatSubtitleBadge(mimeType: String?): String {
        val m = mimeType.orEmpty().lowercase(Locale.ROOT)
        return when {
            m == MimeTypes.TEXT_VTT || m.contains("vtt") -> "VTT"
            m == MimeTypes.APPLICATION_SUBRIP || m.contains("subrip") -> "SRT"
            m == MimeTypes.TEXT_SSA || m.contains("ssa") || m.contains("ass") -> "ASS"
            m == MimeTypes.APPLICATION_TTML || m.contains("ttml") -> "TTML"
            m == MimeTypes.APPLICATION_CEA608 || m.contains("cea-608") -> "CEA-608"
            m == MimeTypes.APPLICATION_CEA708 || m.contains("cea-708") -> "CEA-708"
            m == MimeTypes.APPLICATION_TX3G || m.contains("tx3g") -> "TX3G"
            m == MimeTypes.APPLICATION_PGS || m.contains("pgs") -> "PGS"
            m == MimeTypes.APPLICATION_DVBSUBS || m.contains("dvb") -> "DVB"
            m == MimeTypes.APPLICATION_VOBSUB || m.contains("vobsub") -> "VobSub"
            m.contains("mp4vtt") -> "MP4-VTT"
            m.isNotBlank() -> m.substringAfter('/').uppercase(Locale.ROOT)
            else -> "SUB"
        }
    }

    fun detectSubtitleFormat(urlOrName: String, contentSample: String? = null): SubtitleFormatDetection {
        val cleanName = urlOrName.trim()
            .substringBefore('#')
            .substringBefore('?')
            .lowercase(Locale.ROOT)
        val ext = cleanName.substringAfterLast('/', cleanName)
            .substringAfterLast('.', "")

        val sample = contentSample.orEmpty().removePrefix("\uFEFF")
        val trimmedSample = sample.trimStart()

        // Content inspection takes precedence when extension is ambiguous (.xml, .txt, or extensionless URL)
        if (trimmedSample.isNotEmpty()) {
            when {
                trimmedSample.startsWith("WEBVTT", ignoreCase = true) -> {
                    return SubtitleFormatDetection(MimeTypes.TEXT_VTT, "VTT", "vtt", isSupported = true)
                }
                trimmedSample.contains("[Script Info]", ignoreCase = true) ||
                    trimmedSample.contains("[V4+ Styles]", ignoreCase = true) ||
                    trimmedSample.contains("\nDialogue:", ignoreCase = true) ||
                    trimmedSample.startsWith("Dialogue:", ignoreCase = true) -> {
                    return SubtitleFormatDetection(MimeTypes.TEXT_SSA, "ASS", "ass", isSupported = true)
                }
                trimmedSample.contains("<tt", ignoreCase = true) ||
                    trimmedSample.contains("http://www.w3.org/ns/ttml", ignoreCase = true) -> {
                    return SubtitleFormatDetection(MimeTypes.APPLICATION_TTML, "TTML", "ttml", isSupported = true)
                }
                SRT_HEADER_OR_CUE_REGEX.containsMatchIn(trimmedSample) ||
                    GENERIC_CUE_TIME_REGEX.containsMatchIn(trimmedSample) -> {
                    return SubtitleFormatDetection(MimeTypes.APPLICATION_SUBRIP, "SRT", "srt", isSupported = true)
                }
            }
        }

        return when (ext) {
            "vtt", "webvtt" -> SubtitleFormatDetection(MimeTypes.TEXT_VTT, "VTT", "vtt", isSupported = true)
            "srt" -> SubtitleFormatDetection(MimeTypes.APPLICATION_SUBRIP, "SRT", "srt", isSupported = true)
            "ass" -> SubtitleFormatDetection(MimeTypes.TEXT_SSA, "ASS", "ass", isSupported = true)
            "ssa" -> SubtitleFormatDetection(MimeTypes.TEXT_SSA, "SSA", "ssa", isSupported = true)
            "ttml", "dfxp" -> SubtitleFormatDetection(MimeTypes.APPLICATION_TTML, "TTML", "ttml", isSupported = true)
            "sup" -> SubtitleFormatDetection(
                mimeType = MimeTypes.APPLICATION_PGS,
                badge = "PGS",
                fileExtension = "sup",
                isSupported = false,
                supportNote = "Bitmap PGS (.sup) subtitles are image-based and require an external player."
            )
            "idx", "sub" -> SubtitleFormatDetection(
                mimeType = MimeTypes.APPLICATION_VOBSUB,
                badge = "VobSub",
                fileExtension = ext,
                isSupported = false,
                supportNote = "Bitmap VobSub subtitles aren't supported in the built-in subtitle renderer."
            )
            else -> SubtitleFormatDetection(
                mimeType = MimeTypes.APPLICATION_SUBRIP,
                badge = "SRT",
                fileExtension = "srt",
                isSupported = true
            )
        }
    }

    fun validateSubtitleContent(rawText: String, urlOrNameHint: String = ""): SubtitleValidationResult {
        val cleaned = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        val trimmed = cleaned.trim()
        if (trimmed.isEmpty()) {
            return SubtitleValidationResult(isValid = false, errorReason = "Subtitle file is empty.")
        }

        val lowerPrefix = trimmed.take(512).lowercase(Locale.ROOT)
        if (lowerPrefix.startsWith("<!doctype html") ||
            lowerPrefix.startsWith("<html") ||
            lowerPrefix.contains("<head>") ||
            lowerPrefix.contains("<body")
        ) {
            return SubtitleValidationResult(
                isValid = false,
                errorReason = "Server returned an HTML page instead of a subtitle file."
            )
        }

        if (trimmed.contains('\u0000')) {
            return SubtitleValidationResult(
                isValid = false,
                errorReason = "Binary subtitle format is not supported (expected .srt, .vtt, .ass/.ssa, or .ttml)."
            )
        }

        val extOnly = urlOrNameHint.trim().substringBefore('#').substringBefore('?')
            .substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extOnly == "sup" || extOnly == "idx") {
            return SubtitleValidationResult(
                isValid = false,
                errorReason = "Bitmap .$extOnly subtitles are not supported by the built-in player."
            )
        }

        val detected = detectSubtitleFormat(urlOrNameHint, trimmed)
        val looksLikeValidFormat = when (detected.mimeType) {
            MimeTypes.TEXT_VTT -> trimmed.startsWith("WEBVTT", ignoreCase = true) || GENERIC_CUE_TIME_REGEX.containsMatchIn(trimmed)
            MimeTypes.TEXT_SSA -> trimmed.contains("Dialogue:", ignoreCase = true) ||
                trimmed.contains("[Script Info]", ignoreCase = true) ||
                trimmed.contains("[Events]", ignoreCase = true)
            MimeTypes.APPLICATION_TTML -> trimmed.contains("<tt", ignoreCase = true) &&
                (trimmed.contains("<p", ignoreCase = true) || trimmed.contains("<body", ignoreCase = true) || trimmed.contains("ttml", ignoreCase = true))
            MimeTypes.APPLICATION_SUBRIP -> SRT_HEADER_OR_CUE_REGEX.containsMatchIn(trimmed) ||
                GENERIC_CUE_TIME_REGEX.containsMatchIn(trimmed)
            else -> false
        }

        if (!looksLikeValidFormat) {
            return SubtitleValidationResult(
                isValid = false,
                errorReason = "Unrecognized or malformed subtitle cues. Supported: .srt, .vtt, .ass/.ssa, .ttml."
            )
        }

        return SubtitleValidationResult(
            isValid = true,
            normalizedText = cleaned,
            format = detected
        )
    }

    fun fetchRemoteSubtitlePayload(
        url: String,
        headers: Map<String, String> = emptyMap(),
        connectTimeoutMs: Int = 8_000,
        readTimeoutMs: Int = 10_000
    ): Result<SubtitleFetchSuccess> = runCatching {
        val cleanUrl = url.trim()
        require(cleanUrl.startsWith("http://", ignoreCase = true) || cleanUrl.startsWith("https://", ignoreCase = true)) {
            "Subtitle URL must start with http:// or https://"
        }

        val forwarded = LinkedHashMap<String, String>()
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) forwarded[k] = v
        }

        var currentUrl = cleanUrl
        var redirectsLeft = 4
        while (true) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                forwarded.forEach { (k, v) -> setRequestProperty(k, v) }
                if (!forwarded.keys.any { it.equals("User-Agent", ignoreCase = true) }) {
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                }
            }
            try {
                val code = conn.responseCode
                if (code in 300..399 && redirectsLeft > 0) {
                    val loc = conn.getHeaderField("Location").orEmpty().trim()
                    if (loc.isBlank()) throw IllegalStateException("Redirect missing Location header (HTTP $code)")
                    val prevUri = URI(currentUrl)
                    val prevScheme = prevUri.scheme?.lowercase(Locale.ROOT).orEmpty()
                    val nextUri = prevUri.resolve(loc)
                    val nextScheme = nextUri.scheme?.lowercase(Locale.ROOT).orEmpty()
                    if (nextScheme != "http" && nextScheme != "https") {
                        throw IllegalStateException("Unsupported subtitle redirect scheme: $nextScheme")
                    }
                    if (prevScheme == "https" && nextScheme != "https") {
                        throw SecurityException("Rejected HTTPS-to-$nextScheme subtitle redirect downgrade")
                    }
                    val prevPort = if (prevUri.port > 0) prevUri.port else if (prevScheme == "https") 443 else 80
                    val nextPort = if (nextUri.port > 0) nextUri.port else if (nextScheme == "https") 443 else 80
                    val sameOrigin = prevScheme == nextScheme &&
                        prevUri.host.orEmpty().equals(nextUri.host.orEmpty(), ignoreCase = true) &&
                        prevPort == nextPort
                    if (!sameOrigin) {
                        forwarded.entries.removeAll {
                            it.key.equals("Cookie", ignoreCase = true) ||
                                it.key.equals("Authorization", ignoreCase = true) ||
                                it.key.equals("Proxy-Authorization", ignoreCase = true)
                        }
                    }
                    currentUrl = nextUri.toString()
                    redirectsLeft--
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code while loading subtitle")
                }

                val rawBytes = readBoundedBytes(conn.inputStream, MAX_SUBTITLE_BYTES)
                val charset = parseCharsetFromContentType(conn.contentType)
                val rawText = rawBytes.toString(charset)
                val validation = validateSubtitleContent(rawText, currentUrl)
                if (!validation.isValid || validation.format == null) {
                    throw IllegalArgumentException(validation.errorReason ?: "Invalid subtitle content")
                }
                val fileName = currentUrl
                    .substringBefore('#')
                    .substringBefore('?')
                    .substringAfterLast('/')
                    .ifBlank { "External.${validation.format.fileExtension}" }
                return@runCatching SubtitleFetchSuccess(
                    content = validation.normalizedText,
                    format = validation.format,
                    displayName = fileName,
                    forwardedHeaders = forwarded.toMap()
                )
            } finally {
                conn.disconnect()
            }
        }
        @Suppress("UNREACHABLE_CODE")
        error("Unreachable")
    }

    fun persistExternalSubtitleToCache(
        cacheDir: File,
        fileNameHint: String,
        content: String,
        format: SubtitleFormatDetection
    ): File {
        val dir = File(cacheDir, "breeze_subtitles").apply { mkdirs() }
        // Keep cache compact: clear stale temporary subtitle files older than 24h or exceeding 16 files
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(15)?.forEach {
            runCatching { it.delete() }
        }
        val hash = sha1Short("$fileNameHint|${content.length}|${content.take(128)}")
        val outFile = File(dir, "ext_$hash.${format.fileExtension}")
        outFile.writeText(content, Charsets.UTF_8)
        return outFile
    }

    fun mapTextTracks(
        tracks: Tracks,
        externalTrackIdPrefix: String = EXTERNAL_TRACK_ID_PREFIX
    ): List<SubtitleTrackModel> {
        val result = ArrayList<SubtitleTrackModel>()
        var embeddedCounter = 0
        tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type != C.TRACK_TYPE_TEXT) return@forEachIndexed
            for (trackIdx in 0 until group.length) {
                val fmt = group.getTrackFormat(trackIdx)
                val mime = fmt.sampleMimeType.orEmpty()
                val rawId = fmt.id
                val isExternal = rawId?.startsWith(externalTrackIdPrefix) == true
                val bitmapUnsupported = isBitmapOrUnsupportedSubtitleMime(mime)
                val media3Supported = runCatching { group.isTrackSupported(trackIdx) }.getOrDefault(false)
                val isSupported = !bitmapUnsupported && media3Supported
                val badge = formatSubtitleBadge(mime)
                val langRaw = fmt.language.orEmpty().ifBlank { "und" }
                val langNorm = normalizeLanguageTag(langRaw)
                val supportNote = when {
                    bitmapUnsupported -> "Bitmap $badge subtitles aren't supported by Android Media3 text renderer."
                    !media3Supported -> "$badge codec isn't supported by this decoder."
                    else -> null
                }
                if (!isExternal) embeddedCounter++
                val displayLabel = buildSubtitleLabel(
                    index = embeddedCounter,
                    rawLabel = fmt.label,
                    language = langRaw,
                    mimeType = mime,
                    isExternal = isExternal
                )
                val flags = fmt.selectionFlags
                result += SubtitleTrackModel(
                    trackKey = buildTrackKey(groupIdx, trackIdx, fmt),
                    groupIndex = groupIdx,
                    trackIndex = trackIdx,
                    trackId = rawId,
                    label = displayLabel,
                    language = langRaw,
                    normalizedLanguage = langNorm,
                    mimeType = mime,
                    formatBadge = badge,
                    isSupported = isSupported,
                    supportNote = supportNote,
                    isSelected = runCatching { group.isTrackSelected(trackIdx) }.getOrDefault(false),
                    isExternal = isExternal,
                    isDefault = (flags and C.SELECTION_FLAG_DEFAULT) != 0,
                    isForced = (flags and C.SELECTION_FLAG_FORCED) != 0
                )
            }
        }
        return result
    }

    fun mapAudioTracks(tracks: Tracks): List<AudioTrackModel> {
        val result = ArrayList<AudioTrackModel>()
        var audioCounter = 0
        tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type != C.TRACK_TYPE_AUDIO) return@forEachIndexed
            for (trackIdx in 0 until group.length) {
                val fmt = group.getTrackFormat(trackIdx)
                audioCounter++
                val langRaw = fmt.language.orEmpty().ifBlank { "und" }
                val langLabel = formatLanguageName(langRaw)
                val baseLabel = fmt.label?.takeIf { it.isNotBlank() } ?: "Audio $audioCounter ($langLabel)"
                val channelsTag = when (fmt.channelCount) {
                    6 -> "5.1"
                    8 -> "7.1"
                    2 -> "Stereo"
                    1 -> "Mono"
                    else -> ""
                }
                val finalLabel = if (channelsTag.isNotEmpty() && !baseLabel.contains(channelsTag, ignoreCase = true)) {
                    "$baseLabel • $channelsTag"
                } else {
                    baseLabel
                }
                result += AudioTrackModel(
                    trackKey = buildTrackKey(groupIdx, trackIdx, fmt),
                    groupIndex = groupIdx,
                    trackIndex = trackIdx,
                    label = finalLabel,
                    language = langRaw,
                    mimeType = fmt.sampleMimeType.orEmpty(),
                    channelCount = fmt.channelCount,
                    bitrate = fmt.bitrate,
                    isSupported = runCatching { group.isTrackSupported(trackIdx) }.getOrDefault(false),
                    isSelected = runCatching { group.isTrackSelected(trackIdx) }.getOrDefault(false)
                )
            }
        }
        return result
    }

    fun mapVideoQualities(tracks: Tracks): List<AdaptiveVideoVariant> {
        val result = ArrayList<AdaptiveVideoVariant>()
        tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type != C.TRACK_TYPE_VIDEO) return@forEachIndexed
            for (trackIdx in 0 until group.length) {
                if (!runCatching { group.isTrackSupported(trackIdx) }.getOrDefault(false)) continue
                val fmt = group.getTrackFormat(trackIdx)
                if (fmt.height <= 0 && fmt.bitrate <= 0) continue
                val heightLabel = if (fmt.height > 0) "${fmt.height}p" else "Stream ${result.size + 1}"
                val kbpsLabel = if (fmt.bitrate > 0) " • ${fmt.bitrate / 1000} kbps" else ""
                result += AdaptiveVideoVariant(
                    trackKey = buildTrackKey(groupIdx, trackIdx, fmt),
                    groupIndex = groupIdx,
                    trackIndex = trackIdx,
                    width = fmt.width,
                    height = fmt.height,
                    bitrate = fmt.bitrate,
                    label = "$heightLabel$kbpsLabel",
                    isSelected = runCatching { group.isTrackSelected(trackIdx) }.getOrDefault(false)
                )
            }
        }
        return result.sortedWith(compareByDescending<AdaptiveVideoVariant> { it.height }.thenByDescending { it.bitrate })
    }

    fun choosePreferredSubtitleTrack(
        tracks: List<SubtitleTrackModel>,
        preferredLanguage: String,
        autoSelectEnabled: Boolean
    ): SubtitleTrackModel? {
        if (!autoSelectEnabled) return null
        val supported = tracks.filter { it.isSupported }
        if (supported.isEmpty()) return null

        // External track attached by user always takes priority when active
        supported.firstOrNull { it.isExternal }?.let { return it }

        val prefRaw = preferredLanguage.trim().lowercase(Locale.ROOT)
        val prefNorm = normalizeLanguageTag(prefRaw)
        if (prefRaw.isNotEmpty() && prefNorm.isNotEmpty()) {
            supported.firstOrNull {
                !it.language.equals("und", ignoreCase = true) &&
                    it.language.lowercase(Locale.ROOT) == prefRaw
            }?.let { return it }

            supported.firstOrNull {
                it.normalizedLanguage.isNotEmpty() && it.normalizedLanguage == prefNorm
            }?.let { return it }
        }

        supported.firstOrNull { it.isDefault }?.let { return it }
        supported.firstOrNull { it.isForced }?.let { return it }
        return supported.firstOrNull()
    }

    fun applySubtitleSelectionToParams(
        currentParams: TrackSelectionParameters,
        tracks: Tracks,
        selectionMode: SubtitleSelectionMode,
        preferredLanguage: String,
        autoSelectEnabled: Boolean
    ): TrackSelectionParameters {
        val builder = currentParams.buildUpon()
        val mapped = mapTextTracks(tracks)
        val textGroups = tracks.groups.withIndex().filter { it.value.type == C.TRACK_TYPE_TEXT }

        when (selectionMode) {
            is SubtitleSelectionMode.Off -> {
                builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                return builder.build()
            }
            is SubtitleSelectionMode.Specific -> {
                val target = findMatchingTrackModel(mapped, selectionMode)
                if (target != null && target.isSupported) {
                    val group = tracks.groups.getOrNull(target.groupIndex)
                    if (group != null && group.type == C.TRACK_TYPE_TEXT && target.trackIndex in 0 until group.length) {
                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(target.trackIndex)))
                        return builder.build()
                    }
                }
                // Fallback safely without accidentally disabling C.TRACK_TYPE_TEXT if track temporarily re-indexed
                val normPref = normalizeLanguageTag(preferredLanguage)
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                if (normPref.isNotEmpty()) builder.setPreferredTextLanguages(normPref)
                return builder.build()
            }
            is SubtitleSelectionMode.AutoPreferred -> {
                val normPref = normalizeLanguageTag(preferredLanguage)
                if (normPref.isNotEmpty()) {
                    builder.setPreferredTextLanguages(normPref)
                }
                if (!autoSelectEnabled) {
                    builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    return builder.build()
                }
                // Always keep C.TRACK_TYPE_TEXT enabled when auto-select is on!
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                val chosen = choosePreferredSubtitleTrack(mapped, preferredLanguage, autoSelectEnabled = true)
                if (chosen != null) {
                    val group = tracks.groups.getOrNull(chosen.groupIndex)
                    if (group != null && group.type == C.TRACK_TYPE_TEXT && chosen.trackIndex in 0 until group.length) {
                        builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(chosen.trackIndex)))
                    }
                } else if (textGroups.isEmpty()) {
                    builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                }
                return builder.build()
            }
        }
    }

    fun applyAudioOverrideToParams(
        currentParams: TrackSelectionParameters,
        tracks: Tracks,
        groupIndex: Int,
        trackIndex: Int
    ): TrackSelectionParameters {
        val group = tracks.groups.getOrNull(groupIndex) ?: return currentParams
        if (group.type != C.TRACK_TYPE_AUDIO || trackIndex !in 0 until group.length) return currentParams
        // Preserves C.TRACK_TYPE_TEXT disabled/override state untouched!
        return currentParams.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(trackIndex)))
            .build()
    }

    fun applyVideoOverrideToParams(
        currentParams: TrackSelectionParameters,
        tracks: Tracks,
        groupIndex: Int,
        trackIndex: Int
    ): TrackSelectionParameters {
        val group = tracks.groups.getOrNull(groupIndex) ?: return currentParams
        if (group.type != C.TRACK_TYPE_VIDEO || trackIndex !in 0 until group.length) return currentParams
        // Preserves C.TRACK_TYPE_TEXT and C.TRACK_TYPE_AUDIO overrides untouched!
        return currentParams.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(trackIndex)))
            .build()
    }

    fun clearVideoOverrideFromParams(currentParams: TrackSelectionParameters): TrackSelectionParameters {
        return currentParams.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .build()
    }

    fun buildSubtitleLabel(
        index: Int,
        rawLabel: String?,
        language: String?,
        mimeType: String?,
        isExternal: Boolean
    ): String {
        val cleanLabel = rawLabel.orEmpty().trim()
        val langName = formatLanguageName(language)
        val badge = formatSubtitleBadge(mimeType)
        return when {
            isExternal && cleanLabel.isNotEmpty() -> "$cleanLabel • $badge"
            isExternal -> "External Subtitle • $badge"
            cleanLabel.isNotEmpty() -> {
                val base = if (langName != "Unknown" && !cleanLabel.contains(langName, ignoreCase = true)) {
                    "$cleanLabel ($langName)"
                } else {
                    cleanLabel
                }
                "$base • $badge"
            }
            langName != "Unknown" -> "Subtitle $index ($langName) • $badge"
            else -> "Subtitle $index • $badge"
        }
    }

    private fun findMatchingTrackModel(
        mapped: List<SubtitleTrackModel>,
        spec: SubtitleSelectionMode.Specific
    ): SubtitleTrackModel? {
        mapped.firstOrNull { it.trackKey == spec.trackKey }?.let { return it }
        if (!spec.trackId.isNullOrBlank()) {
            mapped.firstOrNull { it.trackId == spec.trackId }?.let { return it }
        }
        if (spec.isExternal) {
            mapped.firstOrNull { it.isExternal }?.let { return it }
        }
        val normLang = normalizeLanguageTag(spec.language)
        if (normLang.isNotEmpty()) {
            mapped.firstOrNull {
                it.normalizedLanguage == normLang &&
                    (spec.mimeType.isBlank() || it.mimeType == spec.mimeType)
            }?.let { return it }
        }
        return null
    }

    private fun buildTrackKey(groupIdx: Int, trackIdx: Int, fmt: Format): String {
        return "$groupIdx:$trackIdx:${fmt.id.orEmpty()}:${fmt.language.orEmpty()}:${fmt.sampleMimeType.orEmpty()}"
    }

    private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Subtitle file exceeds 8 MB limit")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun parseCharsetFromContentType(contentType: String?): Charset {
        val cs = contentType.orEmpty()
            .split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("charset=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.trim('"', '\'', ' ')
        return if (!cs.isNullOrBlank()) {
            runCatching { Charset.forName(cs) }.getOrDefault(Charsets.UTF_8)
        } else {
            Charsets.UTF_8
        }
    }

    private fun sha1Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
