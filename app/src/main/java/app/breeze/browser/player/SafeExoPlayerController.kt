package app.breeze.browser.player

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.SurfaceView
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import app.breeze.browser.data.CrashDiagnosticsLogger
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure JVM-testable single-release & active-state guard for ExoPlayer lifecycle safety.
 */
class ExoPlayerLifecycleGuard {
    private val released = AtomicBoolean(false)
    @Volatile var attachedSurfaceId: Int = 0
        private set
    @Volatile var releaseCount: Int = 0
        private set

    val isReleased: Boolean get() = released.get()

    fun tryAttachSurface(identityHash: Int): Boolean {
        if (released.get() || identityHash == 0) return false
        attachedSurfaceId = identityHash
        return true
    }

    fun tryDetachSurface(identityHash: Int): Boolean {
        if (released.get()) return false
        if (attachedSurfaceId == identityHash) {
            attachedSurfaceId = 0
            return true
        }
        return false
    }

    fun tryBeginRelease(): Boolean {
        if (!released.compareAndSet(false, true)) return false
        attachedSurfaceId = 0
        releaseCount++
        return true
    }
}

object SafePlayerErrorClassifier {

    fun isTransientNetworkError(errorCode: Int): Boolean {
        return errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
            errorCode == PlaybackException.ERROR_CODE_TIMEOUT
    }

    fun formatPlaybackError(error: PlaybackException, currentPosMs: Long, titleOrUrl: String): String {
        val code = error.errorCode
        val msg = error.message.orEmpty()
        val isMkv = titleOrUrl.contains(".mkv", ignoreCase = true)
        return when (code) {
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
                "Server rejected the video stream ($msg). Cookies/Referer may have expired — tap Retry or refresh the page."
            }
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_TIMEOUT -> {
                "Network connection interrupted while streaming. Tap Retry to resume from ${formatPosShort(currentPosMs)}."
            }
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> {
                if (isMkv) {
                    "This MKV stream uses a video/audio codec unsupported on this device. Try an external player like VLC/MPV."
                } else {
                    "Video or audio codec unsupported by this device's hardware decoder. Try an external player."
                }
            }
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> {
                "Stream container or playlist format isn't supported directly. Try opening in an external player."
            }
            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> {
                "Live stream buffer fell behind. Tap Retry to jump back to live."
            }
            else -> {
                "Playback error (${error.errorCodeName}). Tap Retry to resume or open in an external player."
            }
        }
    }

    private fun formatPosShort(ms: Long): String {
        val sec = (ms / 1000L).coerceAtLeast(0L)
        val m = sec / 60L
        val s = sec % 60L
        return String.format("%d:%02d", m, s)
    }
}

/**
 * Crash-safe main-looper owner for an ExoPlayer + DefaultTrackSelector instance.
 * Guarantees single idempotent release(), synchronous surface detachment before stop/release,
 * forwarding of session HTTP headers (User-Agent, Cookie, Referer), and structured diagnostics logging.
 */
@OptIn(UnstableApi::class)
class SafeExoPlayerController(
    context: Context,
    headers: Map<String, String>,
    preferredSubtitleLanguage: String,
    autoSelectSubtitles: Boolean,
    keepScreenOn: Boolean,
    looping: Boolean,
    mutedByDefault: Boolean,
    initialSpeed: Float,
    private val listener: Player.Listener
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val guard = ExoPlayerLifecycleGuard()
    private val keepScreenOnEnabled = keepScreenOn
    private val hasWakeLockPermission: Boolean = ContextCompat.checkSelfPermission(
        appContext,
        Manifest.permission.WAKE_LOCK
    ) == PackageManager.PERMISSION_GRANTED
    private var attachedSurfaceView: SurfaceView? = null
    private var attachedTextureView: TextureView? = null

    val trackSelector: DefaultTrackSelector = DefaultTrackSelector(appContext).apply {
        val normLang = SubtitleEngine.normalizeLanguageTag(preferredSubtitleLanguage)
        parameters = buildUponParameters()
            .apply {
                if (normLang.isNotEmpty()) {
                    setPreferredTextLanguages(normLang)
                }
                setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !autoSelectSubtitles)
                setSelectUndeterminedTextLanguage(autoSelectSubtitles)
            }
            .build()
    }

    val player: ExoPlayer

    val isReleased: Boolean get() = guard.isReleased

    init {
        val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
            ?.takeIf { it.isNotBlank() }
            ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36"

        val requestProps = LinkedHashMap<String, String>()
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank() && !k.equals("User-Agent", ignoreCase = true)) {
                requestProps[k] = v
            }
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(ua)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(20_000)
            .apply {
                if (requestProps.isNotEmpty()) {
                    setDefaultRequestProperties(requestProps)
                }
            }

        val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)
        val subtitleParserFactory = DefaultSubtitleParserFactory()
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setSubtitleParserFactory(subtitleParserFactory)
            .setTextTrackTranscodingEnabled(true)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setSubtitleParserFactory(subtitleParserFactory)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 1_500, 3_000)
            .build()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        // Default to WAKE_MODE_NONE at construction; prepareMedia upgrades to LOCAL/NETWORK only
        // when WAKE_LOCK permission is granted so playback can never fail with SecurityException.
        player = ExoPlayer.Builder(appContext)
            .setLooper(Looper.getMainLooper())
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttrs, !mutedByDefault)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NONE)
            .build()

        player.repeatMode = if (looping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.volume = if (mutedByDefault) 0f else 1f
        player.playbackParameters = PlaybackParameters(initialSpeed.coerceIn(0.5f, 4.0f))
        player.addListener(listener)

        CrashDiagnosticsLogger.logPlayerEvent(
            "exo_init",
            "prefSub=${preferredSubtitleLanguage.ifBlank { "none" }} autoSub=$autoSelectSubtitles wakePerm=$hasWakeLockPermission"
        )
    }

    fun prepareMedia(
        videoUrl: String,
        externalSubtitle: ExternalSubtitleDescriptor?,
        seekToMs: Long,
        playWhenReady: Boolean
    ) {
        if (isReleased) return
        runOnMain {
            if (isReleased) return@runOnMain
            try {
                val parsed = Uri.parse(videoUrl)
                val scheme = parsed.scheme.orEmpty().lowercase()
                val isNetwork = scheme == "http" || scheme == "https"
                val wakeMode = if (keepScreenOnEnabled && hasWakeLockPermission) {
                    if (isNetwork) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL
                } else {
                    C.WAKE_MODE_NONE
                }
                runCatching { player.setWakeMode(wakeMode) }.onFailure { err ->
                    CrashDiagnosticsLogger.logWarn("VideoPlayer", "setWakeMode($wakeMode) ignored", err)
                    runCatching { player.setWakeMode(C.WAKE_MODE_NONE) }
                }

                val item = buildMediaItem(videoUrl, externalSubtitle)
                player.setMediaItem(item, seekToMs.coerceAtLeast(0L))
                player.playWhenReady = playWhenReady
                player.prepare()
                CrashDiagnosticsLogger.logPlayerEvent(
                    "exo_prepare",
                    "scheme=$scheme host=${if (isNetwork) parsed.host.orEmpty() else "local"} seek=$seekToMs wakeMode=$wakeMode extSub=${externalSubtitle != null}"
                )
            } catch (t: Throwable) {
                CrashDiagnosticsLogger.logError("VideoPlayer", "prepareMedia failed", t)
                throw t
            }
        }
    }

    fun updateSubtitleConfigurationInPlace(
        videoUrl: String,
        externalSubtitle: ExternalSubtitleDescriptor?,
        preservePositionMs: Long,
        preservePlayWhenReady: Boolean
    ) {
        if (isReleased) return
        runOnMain {
            if (isReleased) return@runOnMain
            try {
                val pos = if (player.currentPosition > 0L) player.currentPosition else preservePositionMs
                val item = buildMediaItem(videoUrl, externalSubtitle)
                player.setMediaItem(item, pos.coerceAtLeast(0L))
                player.playWhenReady = preservePlayWhenReady
                player.prepare()
                CrashDiagnosticsLogger.logPlayerEvent(
                    "exo_attach_ext_sub",
                    "pos=${pos}ms mime=${externalSubtitle?.mimeType.orEmpty()}"
                )
            } catch (t: Throwable) {
                CrashDiagnosticsLogger.logError("VideoPlayer", "updateSubtitleConfigurationInPlace failed", t)
            }
        }
    }

    fun attachSurfaceView(surfaceView: SurfaceView?) {
        if (isReleased) return
        runOnMain {
            if (isReleased) return@runOnMain
            if (surfaceView == null) {
                attachedSurfaceView?.let { runCatching { player.clearVideoSurfaceView(it) } }
                attachedSurfaceView = null
                return@runOnMain
            }
            val id = System.identityHashCode(surfaceView)
            if (attachedSurfaceView !== surfaceView && guard.tryAttachSurface(id)) {
                attachedSurfaceView = surfaceView
                runCatching { player.setVideoSurfaceView(surfaceView) }
                    .onFailure { err ->
                        CrashDiagnosticsLogger.logError("VideoPlayer", "setVideoSurfaceView failed", err)
                    }
            }
        }
    }

    fun detachSurfaceView(surfaceView: SurfaceView) {
        if (isReleased) return
        val id = System.identityHashCode(surfaceView)
        if (guard.tryDetachSurface(id) || attachedSurfaceView === surfaceView) {
            attachedSurfaceView = null
            if (Looper.myLooper() == Looper.getMainLooper()) {
                runCatching { player.clearVideoSurfaceView(surfaceView) }
            } else {
                mainHandler.postAtFrontOfQueue {
                    runCatching { player.clearVideoSurfaceView(surfaceView) }
                }
            }
            CrashDiagnosticsLogger.logPlayerEvent("exo_surface_detached")
        }
    }

    fun attachTextureView(textureView: TextureView?) {
        if (isReleased) return
        runOnMain {
            if (isReleased) return@runOnMain
            if (textureView == null) {
                attachedTextureView?.let { runCatching { player.clearVideoTextureView(it) } }
                attachedTextureView = null
                return@runOnMain
            }
            val id = System.identityHashCode(textureView)
            if (attachedTextureView !== textureView && guard.tryAttachSurface(id)) {
                attachedSurfaceView?.let { runCatching { player.clearVideoSurfaceView(it) } }
                attachedSurfaceView = null
                attachedTextureView = textureView
                runCatching { player.setVideoTextureView(textureView) }
                    .onFailure { err ->
                        CrashDiagnosticsLogger.logError("VideoPlayer", "setVideoTextureView failed", err)
                    }
            }
        }
    }

    fun detachTextureView(textureView: TextureView) {
        if (isReleased) return
        val id = System.identityHashCode(textureView)
        if (guard.tryDetachSurface(id) || attachedTextureView === textureView) {
            attachedTextureView = null
            if (Looper.myLooper() == Looper.getMainLooper()) {
                runCatching { player.clearVideoTextureView(textureView) }
            } else {
                mainHandler.postAtFrontOfQueue {
                    runCatching { player.clearVideoTextureView(textureView) }
                }
            }
            CrashDiagnosticsLogger.logPlayerEvent("exo_texture_detached")
        }
    }

    fun currentTracksSnapshot(): Tracks {
        if (isReleased) return Tracks.EMPTY
        return runCatching { player.currentTracks }.getOrDefault(Tracks.EMPTY)
    }

    fun applySubtitleSelection(
        mode: SubtitleSelectionMode,
        preferredLanguage: String,
        autoSelectEnabled: Boolean
    ) {
        if (isReleased) return
        runOnMain {
            if (isReleased) return@runOnMain
            val nextParams = SubtitleEngine.applySubtitleSelectionToParams(
                currentParams = player.trackSelectionParameters,
                tracks = player.currentTracks,
                selectionMode = mode,
                preferredLanguage = preferredLanguage,
                autoSelectEnabled = autoSelectEnabled
            )
            player.trackSelectionParameters = nextParams
            CrashDiagnosticsLogger.logPlayerEvent(
                "exo_sub_selection",
                "mode=${mode::class.simpleName} disabled=${nextParams.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)}"
            )
        }
    }

    fun applyAudioTrackSelection(groupIndex: Int, trackIndex: Int) {
        if (isReleased) return
        runOnMain {
            if (isReleased) return@runOnMain
            val nextParams = SubtitleEngine.applyAudioOverrideToParams(
                currentParams = player.trackSelectionParameters,
                tracks = player.currentTracks,
                groupIndex = groupIndex,
                trackIndex = trackIndex
            )
            player.trackSelectionParameters = nextParams
            CrashDiagnosticsLogger.logPlayerEvent("exo_audio_switch", "group=$groupIndex track=$trackIndex")
        }
    }

    fun applyVideoQualityVariant(variant: AdaptiveVideoVariant?) {
        if (isReleased) return
        runOnMain {
            if (isReleased) return@runOnMain
            val nextParams = if (variant == null) {
                SubtitleEngine.clearVideoOverrideFromParams(player.trackSelectionParameters)
            } else {
                SubtitleEngine.applyVideoOverrideToParams(
                    currentParams = player.trackSelectionParameters,
                    tracks = player.currentTracks,
                    groupIndex = variant.groupIndex,
                    trackIndex = variant.trackIndex
                )
            }
            player.trackSelectionParameters = nextParams
            CrashDiagnosticsLogger.logPlayerEvent(
                "exo_video_quality_switch",
                variant?.label ?: "auto"
            )
        }
    }

    inline fun <T> withPlayer(crossinline block: (ExoPlayer) -> T): T? {
        if (isReleased) return null
        return try {
            block(player)
        } catch (t: Throwable) {
            CrashDiagnosticsLogger.logError("VideoPlayer", "ExoPlayer operation failed", t)
            null
        }
    }

    fun release(reason: String) {
        if (!guard.tryBeginRelease()) return
        CrashDiagnosticsLogger.logPlayerEvent("exo_release_start", "reason=$reason")
        val releaseAction = {
            attachedSurfaceView?.let { sv ->
                runCatching { player.clearVideoSurfaceView(sv) }
            }
            attachedSurfaceView = null
            attachedTextureView?.let { tv ->
                runCatching { player.clearVideoTextureView(tv) }
            }
            attachedTextureView = null
            runCatching { player.clearVideoSurface() }
            runCatching { player.removeListener(listener) }
            runCatching { player.stop() }
            runCatching { player.release() }
            CrashDiagnosticsLogger.logPlayerEvent("exo_release_complete", "reason=$reason")
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            releaseAction()
        } else {
            mainHandler.postAtFrontOfQueue(releaseAction)
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        fun buildMediaItem(
            videoUrl: String,
            externalSubtitle: ExternalSubtitleDescriptor?
        ): MediaItem {
            val builder = MediaItem.Builder().setUri(Uri.parse(videoUrl))
            if (externalSubtitle != null) {
                val subFile = File(externalSubtitle.cacheFilePath)
                if (subFile.exists() && subFile.length() > 0L) {
                    val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(subFile))
                        .setMimeType(externalSubtitle.mimeType)
                        .setLanguage(externalSubtitle.language.ifBlank { "und" })
                        .setLabel(externalSubtitle.displayName)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .setId(externalSubtitle.trackId)
                        .build()
                    builder.setSubtitleConfigurations(listOf(subConfig))
                }
            }
            return builder.build()
        }
    }
}
