package app.breeze.browser.ui.components

import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.SurfaceTexture
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Rational
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import app.breeze.browser.browser.VerifiedVideoQuality
import app.breeze.browser.browser.VideoQualityMatcher
import app.breeze.browser.data.CrashDiagnosticsLogger
import app.breeze.browser.data.VideoPlaybackSession
import app.breeze.browser.player.AdaptiveVideoVariant
import app.breeze.browser.player.AspectRatioMode
import app.breeze.browser.player.AudioTrackModel
import app.breeze.browser.player.ExternalSubtitleDescriptor
import app.breeze.browser.player.PreferredVideoOrientation
import app.breeze.browser.player.SafeExoPlayerController
import app.breeze.browser.player.SafePlayerErrorClassifier
import app.breeze.browser.player.SegmentHapticKind
import app.breeze.browser.player.SpeedGestureMath
import app.breeze.browser.player.SubtitleEngine
import app.breeze.browser.player.SubtitleSelectionMode
import app.breeze.browser.player.SubtitleTrackModel
import app.breeze.browser.player.VideoAspectRatioMath
import app.breeze.browser.player.VideoOrientationMath
import app.breeze.browser.player.VideoTapZone
import app.breeze.browser.player.VideoTapZoneMath
import app.breeze.browser.player.VolumeBrightnessSegmentMath
import app.breeze.browser.player.ZoomMath
import app.breeze.browser.player.ZoomState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ActiveGestureMode {
    NONE,
    LONG_PRESS_SPEED,
    HORIZONTAL_SEEK,
    VERTICAL_BRIGHTNESS,
    VERTICAL_VOLUME,
    PINCH_ZOOM
}

private enum class PlayerSheet {
    NONE, QUALITY, AUDIO, SUBTITLE, OPTIONS
}

/**
 * Full-screen native Material 3 video player powered by AndroidX Media3 ExoPlayer + SubtitleView.
 * Supports progressive MP4/MKV/WebM, HLS, DASH, embedded text & closed-caption tracks
 * (VTT, SRT, ASS/SSA, TTML, TX3G, CEA-608/708), external subtitles with session header forwarding,
 * and Breeze's gesture & Material 3 control HUD.
 */
@OptIn(UnstableApi::class)
@Composable
fun FullScreenVideoPlayer(
    session: VideoPlaybackSession,
    autoPlay: Boolean,
    looping: Boolean,
    mutedByDefault: Boolean,
    showControlsInitially: Boolean,
    defaultSpeed: Float,
    keepScreenOn: Boolean,
    backgroundPlayback: Boolean,
    onToggleBackgroundPlayback: (Boolean) -> Unit,
    onPlayExternal: (String) -> Unit,
    onDismiss: () -> Unit,
    preferredSubtitleLanguage: String = "en",
    autoSelectSubtitles: Boolean = true
) {
    val context = LocalContext.current
    val activity = remember(context) { ProfileAuthHelper.findActivity(context) }
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    var activeUrl by remember(session.url) { mutableStateOf(session.url) }
    var pendingSeekMs by remember(session.url) { mutableLongStateOf(session.startPositionMs.coerceAtLeast(0L)) }
    var isBuffering by remember { mutableStateOf(true) }
    var isPrepared by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(session.startPositionMs.coerceAtLeast(0L)) }
    var bufferedPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(session.initialDurationMs.coerceAtLeast(0L)) }
    var videoWidth by remember { mutableIntStateOf(16) }
    var videoHeight by remember { mutableIntStateOf(9) }
    var videoPixelRatio by remember { mutableFloatStateOf(1f) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var controlsVisible by remember { mutableStateOf(showControlsInitially) }
    var isLocked by remember { mutableStateOf(false) }
    var isInPip by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var isScrubbingSeekbar by remember { mutableStateOf(false) }

    var aspectRatioMode by remember { mutableStateOf(AspectRatioMode.FIT) }
    var pinchZoom by remember { mutableFloatStateOf(1f) }
    var baseSpeed by remember { mutableFloatStateOf(defaultSpeed.coerceIn(SpeedGestureMath.MIN_SPEED, SpeedGestureMath.MAX_SPEED)) }
    var isLongPressSpeedActive by remember { mutableStateOf(false) }
    var longPressSpeed by remember { mutableFloatStateOf(SpeedGestureMath.DEFAULT_BOOST_SPEED) }

    var volumeHud by remember { mutableStateOf<Float?>(null) }
    var brightnessHud by remember { mutableStateOf<Float?>(null) }
    var seekHudText by remember { mutableStateOf<String?>(null) }
    var swipeSeekTargetMs by remember { mutableStateOf<Long?>(null) }
    var swipeSeekDeltaMs by remember { mutableLongStateOf(0L) }
    var currentBrightness by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
        )
    }

    // Tracks, subtitles, and qualities
    var audioTracks by remember { mutableStateOf<List<AudioTrackModel>>(emptyList()) }
    var subtitleTracks by remember { mutableStateOf<List<SubtitleTrackModel>>(emptyList()) }
    var adaptiveQualities by remember { mutableStateOf<List<AdaptiveVideoVariant>>(emptyList()) }
    var subtitleSelectionMode by remember(session.url, autoSelectSubtitles) {
        mutableStateOf<SubtitleSelectionMode>(
            if (autoSelectSubtitles) SubtitleSelectionMode.AutoPreferred else SubtitleSelectionMode.Off
        )
    }
    var externalSubtitle by remember(session.url) { mutableStateOf<ExternalSubtitleDescriptor?>(null) }
    var activeCues by remember { mutableStateOf<List<Cue>>(emptyList()) }
    var verifiedQualities by remember { mutableStateOf<List<VerifiedVideoQuality>>(emptyList()) }
    var isLoadingQualities by remember { mutableStateOf(false) }

    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var controllerRef by remember { mutableStateOf<SafeExoPlayerController?>(null) }
    val dismissGuard = remember { AtomicBoolean(false) }
    var hasRealVideoDimensions by remember(session.url) { mutableStateOf(false) }
    var manualOrientationOverride by remember(session.url) { mutableStateOf(false) }
    var isLandscapeLocked by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var autoRetryUsed by remember(session.url) { mutableStateOf(false) }
    var preparedOnce by remember(session.url) { mutableStateOf(false) }

    var subtitleUrlInput by remember { mutableStateOf("") }
    var subtitleLoadError by remember { mutableStateOf<String?>(null) }
    var isLoadingSubUrl by remember { mutableStateOf(false) }
    var trackSwitchFeedback by remember { mutableStateOf<String?>(null) }
    var externalAttachNonce by remember { mutableIntStateOf(0) }

    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val loadResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val displayName = resolveOpenableDisplayName(context, uri)
                        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                            app.breeze.browser.data.BoundedStreamReader.readBytesOrNull(stream, 8 * 1024 * 1024)
                        } ?: throw IllegalArgumentException("Unable to read subtitle file or file exceeds 8 MB limit")
                        val rawText = bytes.toString(Charsets.UTF_8)
                        val validation = SubtitleEngine.validateSubtitleContent(rawText, displayName)
                        if (!validation.isValid || validation.format == null) {
                            throw IllegalArgumentException(validation.errorReason ?: "Invalid subtitle file")
                        }
                        val cachedFile = SubtitleEngine.persistExternalSubtitleToCache(
                            cacheDir = context.cacheDir,
                            fileNameHint = displayName,
                            content = validation.normalizedText,
                            format = validation.format
                        )
                        val seq = ++externalAttachNonce
                        ExternalSubtitleDescriptor(
                            cacheFilePath = cachedFile.absolutePath,
                            displayName = displayName.ifBlank { "External.${validation.format.fileExtension}" },
                            mimeType = validation.format.mimeType,
                            formatBadge = validation.format.badge,
                            language = preferredSubtitleLanguage.ifBlank { "und" },
                            trackId = "${SubtitleEngine.EXTERNAL_TRACK_ID_PREFIX}$seq"
                        )
                    }
                }
                loadResult.onSuccess { desc ->
                    externalSubtitle = desc
                    subtitleLoadError = null
                    val nextMode = SubtitleSelectionMode.Specific(
                        trackKey = "ext:${desc.trackId}",
                        trackId = desc.trackId,
                        language = desc.language,
                        mimeType = desc.mimeType,
                        isExternal = true
                    )
                    subtitleSelectionMode = nextMode
                    val ctrl = controllerRef
                    if (ctrl != null && !ctrl.isReleased) {
                        val resumePos = ctrl.withPlayer { it.currentPosition } ?: currentPosMs
                        val shouldPlay = ctrl.withPlayer { it.playWhenReady } ?: isPlaying
                        ctrl.updateSubtitleConfigurationInPlace(
                            videoUrl = activeUrl,
                            externalSubtitle = desc,
                            preservePositionMs = resumePos,
                            preservePlayWhenReady = shouldPlay
                        )
                    }
                    trackSwitchFeedback = "Loaded ${desc.formatBadge}: ${desc.displayName}"
                    activeSheet = PlayerSheet.NONE
                }.onFailure { err ->
                    subtitleLoadError = err.message ?: "Could not load selected subtitle file"
                    CrashDiagnosticsLogger.logError("VideoPlayer", "Local subtitle load failed", err)
                }
            }
        }
    }

    LaunchedEffect(trackSwitchFeedback) {
        if (trackSwitchFeedback != null) {
            delay(2_200L)
            trackSwitchFeedback = null
        }
    }

    // Full-screen immersive system bars; restore cleanly on exit
    DisposableEffect(activity, view) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val prevBrightness = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        if (keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            runCatching { controller?.show(WindowInsetsCompat.Type.systemBars()) }
            if (keepScreenOn) runCatching { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            runCatching { activity?.requestedOrientation = prevOrientation }
            runCatching {
                window?.attributes = window?.attributes?.apply { screenBrightness = prevBrightness }
            }
        }
    }

    // Respect background playback toggle on lifecycle pause
    DisposableEffect(lifecycleOwner, backgroundPlayback, activity) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    val inPip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        activity?.isInPictureInPictureMode == true
                    } else false
                    isInPip = inPip
                    if (!backgroundPlayback && !inPip) {
                        controllerRef?.withPlayer { p ->
                            if (p.isPlaying) {
                                p.pause()
                                isPlaying = false
                                CrashDiagnosticsLogger.logPlayerEvent("exo_paused_on_lifecycle")
                            }
                        }
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    isInPip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        activity?.isInPictureInPictureMode == true
                    } else false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun applySpeed(speed: Float) {
        val clamped = speed.coerceIn(SpeedGestureMath.MIN_SPEED, SpeedGestureMath.MAX_SPEED)
        controllerRef?.withPlayer { p ->
            p.playbackParameters = PlaybackParameters(clamped)
        }
    }

    fun releaseController(reason: String) {
        val ctrl = controllerRef
        controllerRef = null
        ctrl?.release(reason)
    }

    fun dismissPlayer(source: String) {
        if (!dismissGuard.compareAndSet(false, true)) return
        CrashDiagnosticsLogger.logPlayerEvent("dismiss_requested", "source=$source")
        releaseController("dismiss_$source")
        onDismiss()
    }

    fun syncTracksAndPreserveSelection(ctrl: SafeExoPlayerController, tracks: Tracks) {
        val mappedAudio = SubtitleEngine.mapAudioTracks(tracks)
        val mappedSubs = SubtitleEngine.mapTextTracks(tracks)
        val mappedVideo = SubtitleEngine.mapVideoQualities(tracks)
        audioTracks = mappedAudio
        subtitleTracks = mappedSubs
        adaptiveQualities = mappedVideo
        val subSig = mappedSubs.joinToString(",") {
            "${it.formatBadge}:${it.normalizedLanguage}:${if (it.isSupported) "ok" else "no"}:${if (it.isSelected) "sel" else "off"}"
        }
        if (subSig.isNotEmpty()) {
            CrashDiagnosticsLogger.logPlayerEvent(
                "exo_sub_tracks",
                "count=${mappedSubs.size} [$subSig]"
            )
        }

        // Keep user's explicit subtitle selection or preferred language auto-selection enforced without resetting on audio/quality updates
        val modeNow = subtitleSelectionMode
        val shouldApply = when (modeNow) {
            is SubtitleSelectionMode.Off -> {
                mappedSubs.any { it.isSelected }
            }
            is SubtitleSelectionMode.Specific -> {
                val activeSelected = mappedSubs.firstOrNull { it.isSelected }
                activeSelected == null || (
                    activeSelected.trackKey != modeNow.trackKey &&
                        (modeNow.trackId.isNullOrBlank() || activeSelected.trackId != modeNow.trackId)
                    )
            }
            is SubtitleSelectionMode.AutoPreferred -> {
                autoSelectSubtitles && mappedSubs.any { it.isSupported } && mappedSubs.none { it.isSelected }
            }
        }
        if (shouldApply) {
            ctrl.applySubtitleSelection(
                mode = modeNow,
                preferredLanguage = preferredSubtitleLanguage,
                autoSelectEnabled = autoSelectSubtitles
            )
            // Refresh selected flags immediately from updated snapshot
            subtitleTracks = SubtitleEngine.mapTextTracks(ctrl.currentTracksSnapshot())
        }
    }

    fun prepareExoPlayer(targetUrl: String, seekToMs: Long) {
        if (dismissGuard.get()) return
        releaseController("reprepare")
        isBuffering = true
        isPrepared = false
        errorMessage = null
        activeCues = emptyList()
        audioTracks = emptyList()
        subtitleTracks = emptyList()
        adaptiveQualities = emptyList()

        try {
            lateinit var ctrl: SafeExoPlayerController
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (controllerRef !== ctrl || ctrl.isReleased || dismissGuard.get()) return
                    when (playbackState) {
                        Player.STATE_BUFFERING -> {
                            isBuffering = true
                        }
                        Player.STATE_READY -> {
                            isBuffering = false
                            isPrepared = true
                            preparedOnce = true
                            autoRetryUsed = false
                            val dur = ctrl.withPlayer { it.duration } ?: -1L
                            if (dur > 0L) durationMs = dur.coerceAtLeast(durationMs)
                            syncTracksAndPreserveSelection(ctrl, ctrl.currentTracksSnapshot())
                        }
                        Player.STATE_ENDED -> {
                            isBuffering = false
                            if (!looping) {
                                isPlaying = false
                                controlsVisible = true
                            }
                        }
                        Player.STATE_IDLE -> Unit
                    }
                }

                override fun onIsPlayingChanged(playing: Boolean) {
                    if (controllerRef !== ctrl || ctrl.isReleased) return
                    isPlaying = playing
                }

                override fun onVideoSizeChanged(size: VideoSize) {
                    if (controllerRef !== ctrl || ctrl.isReleased) return
                    if (size.width > 0 && size.height > 0) {
                        videoWidth = size.width
                        videoHeight = size.height
                        videoPixelRatio = size.pixelWidthHeightRatio
                            .takeIf { it.isFinite() && it > 0f } ?: 1f
                        hasRealVideoDimensions = true
                    }
                }

                override fun onTracksChanged(tracks: Tracks) {
                    if (controllerRef !== ctrl || ctrl.isReleased) return
                    syncTracksAndPreserveSelection(ctrl, tracks)
                }

                override fun onCues(cueGroup: CueGroup) {
                    if (controllerRef !== ctrl || ctrl.isReleased) return
                    activeCues = cueGroup.cues
                }

                override fun onPlayerError(error: PlaybackException) {
                    if (controllerRef !== ctrl || ctrl.isReleased) return
                    CrashDiagnosticsLogger.logError(
                        "VideoPlayer",
                        "ExoPlayer error code=${error.errorCodeName} msg=${error.message.orEmpty()}",
                        error
                    )
                    val posNow = (ctrl.withPlayer { it.currentPosition } ?: currentPosMs).coerceAtLeast(0L)
                    if (SafePlayerErrorClassifier.isTransientNetworkError(error.errorCode) &&
                        preparedOnce &&
                        !autoRetryUsed &&
                        posNow > 0L
                    ) {
                        autoRetryUsed = true
                        pendingSeekMs = posNow
                        reloadNonce++
                        return
                    }
                    isBuffering = false
                    isPlaying = false
                    errorMessage = SafePlayerErrorClassifier.formatPlaybackError(
                        error = error,
                        currentPosMs = posNow,
                        titleOrUrl = "${session.title} $targetUrl"
                    )
                }
            }

            ctrl = SafeExoPlayerController(
                context = context,
                headers = session.headers,
                preferredSubtitleLanguage = preferredSubtitleLanguage,
                autoSelectSubtitles = autoSelectSubtitles,
                keepScreenOn = keepScreenOn,
                looping = looping,
                mutedByDefault = mutedByDefault,
                initialSpeed = baseSpeed,
                listener = listener
            )
            controllerRef = ctrl
            textureViewRef?.let { tv ->
                if (tv.isAvailable) {
                    ctrl.attachTextureView(tv)
                }
            }
            ctrl.prepareMedia(
                videoUrl = targetUrl,
                externalSubtitle = externalSubtitle,
                seekToMs = seekToMs,
                playWhenReady = autoPlay
            )
        } catch (err: Throwable) {
            CrashDiagnosticsLogger.logError("VideoPlayer", "prepareExoPlayer failed", err)
            releaseController("prepare_exception")
            isBuffering = false
            val errType = err.javaClass.simpleName.ifBlank { "Error" }
            val errDetail = app.breeze.browser.data.DiagnosticLogFormatter.redact(
                err.message.orEmpty().trim()
            ).take(140)
            errorMessage = if (errDetail.isNotBlank()) {
                "Couldn't open video stream ($errType: $errDetail). Check the link or try an external player."
            } else {
                "Couldn't open video stream ($errType). Check the link or try an external player."
            }
        }
    }

    // Prepare only when stream URL or explicit reload changes — rotation/resize reuses the live controller!
    LaunchedEffect(activeUrl, reloadNonce) {
        prepareExoPlayer(activeUrl, pendingSeekMs)
    }

    // Re-attach TextureView cleanly after rotation without restarting playback
    LaunchedEffect(textureViewRef) {
        val tv = textureViewRef ?: return@LaunchedEffect
        if (tv.isAvailable) {
            controllerRef?.attachTextureView(tv)
        }
    }

    // Sync subtitle preference changes made live from the sheet
    LaunchedEffect(preferredSubtitleLanguage, autoSelectSubtitles) {
        val ctrl = controllerRef ?: return@LaunchedEffect
        if (!ctrl.isReleased && subtitleSelectionMode is SubtitleSelectionMode.AutoPreferred) {
            ctrl.applySubtitleSelection(
                mode = SubtitleSelectionMode.AutoPreferred,
                preferredLanguage = preferredSubtitleLanguage,
                autoSelectEnabled = autoSelectSubtitles
            )
            subtitleTracks = SubtitleEngine.mapTextTracks(ctrl.currentTracksSnapshot())
        }
    }

    DisposableEffect(Unit) {
        CrashDiagnosticsLogger.logPlayerEvent("screen_open", "title=${session.title.take(40)}")
        onDispose {
            CrashDiagnosticsLogger.logPlayerEvent("screen_dispose")
            releaseController("dispose")
        }
    }

    // Verify alternate HTTP quality URLs only after stream is ready
    LaunchedEffect(activeUrl, session.qualityCandidates, isPrepared) {
        if (!isPrepared || isLoadingQualities) return@LaunchedEffect
        isLoadingQualities = true
        verifiedQualities = VideoQualityMatcher.findVerifiedQualities(
            activeUrl = activeUrl,
            activeDurationMs = if (durationMs > 1_000L) durationMs else session.initialDurationMs,
            headers = session.headers,
            candidates = session.qualityCandidates
        )
        isLoadingQualities = false
    }

    // Live position & buffered position polling
    LaunchedEffect(isPrepared, isPlaying, isScrubbingSeekbar) {
        while (isPrepared && !dismissGuard.get()) {
            val ctrl = controllerRef
            if (ctrl != null && !ctrl.isReleased) {
                ctrl.withPlayer { p ->
                    if (!isScrubbingSeekbar) {
                        val pos = p.currentPosition
                        if (pos >= 0L) currentPosMs = pos
                    }
                    val buf = p.bufferedPosition
                    if (buf >= 0L) bufferedPosMs = buf
                    val dur = p.duration
                    if (dur > 0L && dur != durationMs) durationMs = dur
                }
            }
            delay(250L)
        }
    }

    // Auto-hide controls after 3.5s while playing (paused while scrubbing/boost/sheet active)
    LaunchedEffect(
        controlsVisible,
        isPlaying,
        activeSheet,
        isLocked,
        isScrubbingSeekbar,
        isLongPressSpeedActive
    ) {
        if (controlsVisible &&
            isPlaying &&
            activeSheet == PlayerSheet.NONE &&
            !isScrubbingSeekbar &&
            !isLongPressSpeedActive &&
            !isLocked
        ) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    LaunchedEffect(volumeHud) {
        if (volumeHud != null) {
            delay(900L)
            volumeHud = null
        }
    }
    LaunchedEffect(brightnessHud) {
        if (brightnessHud != null) {
            delay(900L)
            brightnessHud = null
        }
    }
    LaunchedEffect(seekHudText) {
        if (seekHudText != null) {
            delay(750L)
            seekHudText = null
        }
    }

    fun seekBy(deltaMs: Long) {
        val ctrl = controllerRef ?: return
        if (!isPrepared || ctrl.isReleased) return
        val maxDur = durationMs.coerceAtLeast(0L)
        val next = (currentPosMs + deltaMs).coerceIn(0L, if (maxDur > 0L) maxDur else Long.MAX_VALUE)
        ctrl.withPlayer { p ->
            p.seekTo(next)
        }
        currentPosMs = next
        seekHudText = if (deltaMs > 0) "+${deltaMs / 1000}s" else "${deltaMs / 1000}s"
    }

    fun togglePlayPause() {
        val ctrl = controllerRef ?: return
        if (!isPrepared || ctrl.isReleased) return
        val currentlyPlaying = ctrl.withPlayer { it.isPlaying } ?: return
        ctrl.withPlayer { p ->
            if (currentlyPlaying) {
                p.pause()
                isPlaying = false
            } else {
                p.play()
                isPlaying = true
            }
        }
    }

    fun enterPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
            val aspectW = videoWidth.coerceAtLeast(1)
            val aspectH = videoHeight.coerceAtLeast(1)
            val clampedRatio = (aspectW.toFloat() / aspectH.toFloat()).coerceIn(0.45f, 2.35f)
            val rational = Rational((clampedRatio * 100).toInt(), 100)
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(rational)
                .build()
            runCatching {
                isInPip = activity.enterPictureInPictureMode(params)
                controlsVisible = false
            }
        }
    }

    // Automatically match screen orientation to the video's natural aspect ratio
    LaunchedEffect(
        hasRealVideoDimensions,
        videoWidth,
        videoHeight,
        videoPixelRatio,
        manualOrientationOverride,
        activity
    ) {
        val act = activity ?: return@LaunchedEffect
        if (!hasRealVideoDimensions || manualOrientationOverride) return@LaunchedEffect
        when (VideoOrientationMath.resolvePreferredOrientation(videoWidth, videoHeight, videoPixelRatio)) {
            PreferredVideoOrientation.LANDSCAPE -> {
                isLandscapeLocked = true
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            PreferredVideoOrientation.PORTRAIT -> {
                isLandscapeLocked = false
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            }
            PreferredVideoOrientation.UNSPECIFIED -> Unit
        }
    }

    fun toggleOrientation() {
        val act = activity ?: return
        manualOrientationOverride = true
        isLandscapeLocked = !isLandscapeLocked
        act.requestedOrientation = if (isLandscapeLocked) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
    }

    val isSubtitlesActive = subtitleSelectionMode !is SubtitleSelectionMode.Off &&
        (subtitleTracks.any { it.isSelected } || (subtitleSelectionMode is SubtitleSelectionMode.Specific && externalSubtitle != null))

    BackHandler {
        when {
            activeSheet != PlayerSheet.NONE -> activeSheet = PlayerSheet.NONE
            isLocked -> controlsVisible = !controlsVisible
            else -> dismissPlayer("system_back")
        }
    }

    // Keep latest state accessible inside the single unified pointerInput gesture engine
    val latestIsLocked by rememberUpdatedState(isLocked)
    val latestIsPrepared by rememberUpdatedState(isPrepared)
    val latestControlsVisible by rememberUpdatedState(controlsVisible)
    val latestBaseSpeed by rememberUpdatedState(baseSpeed)
    val latestCurrentBrightness by rememberUpdatedState(currentBrightness)
    val latestCurrentPosMs by rememberUpdatedState(currentPosMs)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestPinchZoom by rememberUpdatedState(pinchZoom)

    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
    ) {
        val containerW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val latestContainerW by rememberUpdatedState(containerW)
        val latestContainerH by rememberUpdatedState(containerH)

        // Exact VISH Player aspect-ratio math + pure centered universal pinch zoom (no pan/drag)
        val viewport = remember(
            containerW,
            containerH,
            videoWidth,
            videoHeight,
            videoPixelRatio,
            aspectRatioMode,
            pinchZoom
        ) {
            VideoAspectRatioMath.computeViewportLayout(
                containerW = containerW,
                containerH = containerH,
                videoWidth = videoWidth,
                videoHeight = videoHeight,
                pixelWidthHeightRatio = videoPixelRatio,
                aspectRatioMode = aspectRatioMode,
                zoomState = ZoomState(uniformScale = pinchZoom)
            )
        }
        val surfaceWDp = with(density) { viewport.surfaceWidthPx.toDp() }
        val surfaceHDp = with(density) { viewport.surfaceHeightPx.toDp() }

        // Video TextureView surface layer (participates directly in Compose GPU transform tree)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        val tv = this
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(
                                surface: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                CrashDiagnosticsLogger.logPlayerEvent("exo_texture_available")
                                textureViewRef = tv
                                controllerRef?.attachTextureView(tv)
                            }

                            override fun onSurfaceTextureSizeChanged(
                                surface: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                textureViewRef = tv
                                controllerRef?.attachTextureView(tv)
                            }

                            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                controllerRef?.detachTextureView(tv)
                                if (textureViewRef === tv) textureViewRef = null
                                return true
                            }

                            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                        }
                    }
                },
                modifier = Modifier
                    .requiredSize(surfaceWDp, surfaceHDp)
                    .graphicsLayer {
                        scaleX = viewport.scaleX
                        scaleY = viewport.scaleY
                    }
                    .testTag("video_texture_viewport")
            )
        }

        // Unified gesture layer adapted from VISH Player's PlayerGestureOverlay.kt:
        // - Single state machine eliminates competing pointerInput conflicts
        // - Lock blocks all playback controls/gestures/seeking (tap only toggles Unlock overlay)
        // - 360ms long-press speed-up with horizontal drag presets & guaranteed finally restoration
        // - Discrete segment-boundary & midpoint haptics for brightness (left) & volume (right)
        // - Horizontal swipe seek preview + commit on release
        // - 2-finger centered universal pinch-to-zoom (no pan/drag)
        // - Single-tap toggle controls / Double-tap center = Play/Pause, left/right 30% = ±10s
        var lastTapUptimeMs by remember { mutableLongStateOf(0L) }
        var lastTapZone by remember { mutableStateOf<VideoTapZone?>(null) }
        var lastSeekChainUptimeMs by remember { mutableLongStateOf(0L) }
        var lastSeekChainZone by remember { mutableStateOf<VideoTapZone?>(null) }
        var seekChainAccumulatedMs by remember { mutableLongStateOf(0L) }
        var pendingSingleTapJob by remember { mutableStateOf<Job?>(null) }

        DisposableEffect(Unit) {
            onDispose { pendingSingleTapJob?.cancel() }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val width = latestContainerW
                        val height = latestContainerH

                        var mode = ActiveGestureMode.NONE
                        var hasMoved = false
                        var hadMultiTouch = false
                        var longPressAnchorX = down.position.x
                        var longPressStartSpeed = SpeedGestureMath.DEFAULT_BOOST_SPEED
                        var lastReportedBoostSpeed = longPressStartSpeed

                        var dragBrightness = latestCurrentBrightness
                        var lastBrightnessStep = VolumeBrightnessSegmentMath.hapticStepIndex(dragBrightness)
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        var dragVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat()
                        var lastAppliedVolInt = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        var lastVolumeStep = VolumeBrightnessSegmentMath.hapticStepIndex(dragVolume)

                        var seekStartPosMs = latestCurrentPosMs
                        var seekPreviewLocalMs = seekStartPosMs

                        val lockedAtDown = latestIsLocked
                        val longPressJob = if (!lockedAtDown) {
                            scope.launch {
                                delay(360L)
                                if (mode == ActiveGestureMode.NONE &&
                                    !hasMoved &&
                                    !hadMultiTouch &&
                                    !latestIsLocked &&
                                    latestIsPrepared
                                ) {
                                    mode = ActiveGestureMode.LONG_PRESS_SPEED
                                    longPressAnchorX = down.position.x
                                    longPressStartSpeed = latestBaseSpeed.coerceAtLeast(SpeedGestureMath.DEFAULT_BOOST_SPEED)
                                    lastReportedBoostSpeed = longPressStartSpeed
                                    pendingSingleTapJob?.cancel()
                                    runCatching { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
                                    longPressSpeed = longPressStartSpeed
                                    isLongPressSpeedActive = true
                                    applySpeed(longPressStartSpeed)
                                }
                            }
                        } else null

                        fun endSpeedBoostIfActive() {
                            if (isLongPressSpeedActive || mode == ActiveGestureMode.LONG_PRESS_SPEED) {
                                isLongPressSpeedActive = false
                                applySpeed(latestBaseSpeed)
                            }
                        }

                        try {
                            var finishedNormally = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedChanges = event.changes.filter { it.pressed }
                                if (pressedChanges.isEmpty()) {
                                    finishedNormally = true
                                    break
                                }

                                // Lock blocks all drags, pinch, and long-press immediately
                                if (latestIsLocked) {
                                    longPressJob?.cancel()
                                    if (mode == ActiveGestureMode.LONG_PRESS_SPEED) {
                                        endSpeedBoostIfActive()
                                        mode = ActiveGestureMode.NONE
                                    }
                                    val ch = pressedChanges.firstOrNull { it.id == down.id }
                                    if (ch != null && (ch.position - down.position).getDistance() > touchSlop) {
                                        hasMoved = true
                                    }
                                    continue
                                }

                                // 2+ pointers -> Pure Universal Centered Pinch-to-Zoom (NO drag/pan)
                                if (pressedChanges.size >= 2) {
                                    hadMultiTouch = true
                                    hasMoved = true
                                    longPressJob?.cancel()
                                    pendingSingleTapJob?.cancel()
                                    if (mode == ActiveGestureMode.LONG_PRESS_SPEED) {
                                        endSpeedBoostIfActive()
                                    }
                                    mode = ActiveGestureMode.PINCH_ZOOM
                                    val zoomChange = event.calculateZoom()
                                    if (zoomChange != 1f) {
                                        pinchZoom = (latestPinchZoom * zoomChange).coerceIn(0.4f, 3.5f)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                    continue
                                }

                                val change = pressedChanges.firstOrNull { it.id == down.id } ?: continue
                                val totalDelta = change.position - down.position

                                if (hadMultiTouch || mode == ActiveGestureMode.PINCH_ZOOM) {
                                    if (change.positionChanged()) change.consume()
                                    continue
                                }

                                if (mode == ActiveGestureMode.LONG_PRESS_SPEED) {
                                    val dragDeltaX = change.position.x - longPressAnchorX
                                    val stepWidthPx = (width * 0.11f).coerceIn(48f, 110f)
                                    val adjustedSpeed = SpeedGestureMath.computeAdjustedSpeed(
                                        baseSpeed = longPressStartSpeed,
                                        dragDeltaX = dragDeltaX,
                                        stepWidthPx = stepWidthPx
                                    )
                                    if (abs(adjustedSpeed - lastReportedBoostSpeed) > 0.01f) {
                                        lastReportedBoostSpeed = adjustedSpeed
                                        longPressSpeed = adjustedSpeed
                                        runCatching { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                        applySpeed(adjustedSpeed)
                                    }
                                    change.consume()
                                    continue
                                }

                                if (mode == ActiveGestureMode.NONE && totalDelta.getDistance() > touchSlop) {
                                    hasMoved = true
                                    longPressJob?.cancel()
                                    pendingSingleTapJob?.cancel()
                                    if (abs(totalDelta.x) > abs(totalDelta.y) * 1.15f) {
                                        if (latestIsPrepared && latestDurationMs > 0L) {
                                            mode = ActiveGestureMode.HORIZONTAL_SEEK
                                            seekStartPosMs = latestCurrentPosMs
                                            seekPreviewLocalMs = seekStartPosMs
                                            swipeSeekTargetMs = seekStartPosMs
                                            swipeSeekDeltaMs = 0L
                                        }
                                    } else {
                                        if (down.position.x < width / 2f) {
                                            mode = ActiveGestureMode.VERTICAL_BRIGHTNESS
                                            dragBrightness = latestCurrentBrightness
                                            lastBrightnessStep = VolumeBrightnessSegmentMath.hapticStepIndex(dragBrightness)
                                        } else {
                                            mode = ActiveGestureMode.VERTICAL_VOLUME
                                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                            lastAppliedVolInt = curVol
                                            dragVolume = curVol.toFloat() / maxVol.toFloat()
                                            lastVolumeStep = VolumeBrightnessSegmentMath.hapticStepIndex(dragVolume)
                                        }
                                    }
                                }

                                when (mode) {
                                    ActiveGestureMode.HORIZONTAL_SEEK -> {
                                        val dur = latestDurationMs.coerceAtLeast(1L)
                                        val seekSpanMs = (dur * 0.25f).coerceIn(30_000f, 120_000f)
                                        val deltaMs = ((totalDelta.x / width.coerceAtLeast(1f)) * seekSpanMs).toLong()
                                        seekPreviewLocalMs = (seekStartPosMs + deltaMs).coerceIn(0L, dur)
                                        swipeSeekTargetMs = seekPreviewLocalMs
                                        swipeSeekDeltaMs = seekPreviewLocalMs - seekStartPosMs
                                        change.consume()
                                    }
                                    ActiveGestureMode.VERTICAL_BRIGHTNESS -> {
                                        val stepDelta = -(change.position.y - change.previousPosition.y) / height.coerceAtLeast(1f) * 1.4f
                                        dragBrightness = (dragBrightness + stepDelta).coerceIn(0.02f, 1f)
                                        currentBrightness = dragBrightness
                                        activity?.window?.let { w ->
                                            w.attributes = w.attributes.apply { screenBrightness = dragBrightness }
                                        }
                                        brightnessHud = dragBrightness
                                        val stepIdx = VolumeBrightnessSegmentMath.hapticStepIndex(dragBrightness)
                                        val hapticKind = VolumeBrightnessSegmentMath.classifyStepHaptic(
                                            previousStep = lastBrightnessStep,
                                            currentStep = stepIdx,
                                            minSelectableStep = 1,
                                            hapticsEnabled = true
                                        )
                                        if (hapticKind != SegmentHapticKind.NONE) {
                                            performVolumeBrightnessStepHaptic(
                                                view = view,
                                                composeHaptics = haptics,
                                                kind = hapticKind,
                                                hapticsEnabled = true
                                            )
                                        }
                                        lastBrightnessStep = stepIdx
                                        change.consume()
                                    }
                                    ActiveGestureMode.VERTICAL_VOLUME -> {
                                        val stepDelta = -(change.position.y - change.previousPosition.y) / height.coerceAtLeast(1f) * 1.4f
                                        dragVolume = (dragVolume + stepDelta).coerceIn(0f, 1f)
                                        val targetInt = (dragVolume * maxVol).roundToInt().coerceIn(0, maxVol)
                                        if (targetInt != lastAppliedVolInt) {
                                            lastAppliedVolInt = targetInt
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetInt, 0)
                                        }
                                        volumeHud = dragVolume
                                        val stepIdx = VolumeBrightnessSegmentMath.hapticStepIndex(dragVolume)
                                        val hapticKind = VolumeBrightnessSegmentMath.classifyStepHaptic(
                                            previousStep = lastVolumeStep,
                                            currentStep = stepIdx,
                                            minSelectableStep = 0,
                                            hapticsEnabled = true
                                        )
                                        if (hapticKind != SegmentHapticKind.NONE) {
                                            performVolumeBrightnessStepHaptic(
                                                view = view,
                                                composeHaptics = haptics,
                                                kind = hapticKind,
                                                hapticsEnabled = true
                                            )
                                        }
                                        lastVolumeStep = stepIdx
                                        change.consume()
                                    }
                                    else -> Unit
                                }
                            }

                            if (finishedNormally) {
                                when (mode) {
                                    ActiveGestureMode.HORIZONTAL_SEEK -> {
                                        val target = seekPreviewLocalMs
                                        swipeSeekTargetMs = null
                                        swipeSeekDeltaMs = 0L
                                        controllerRef?.withPlayer { p -> p.seekTo(target) }
                                        currentPosMs = target
                                    }
                                    ActiveGestureMode.NONE -> {
                                        if (!hasMoved && !hadMultiTouch) {
                                            val tapNow = down.uptimeMillis
                                            val zone = VideoTapZoneMath.resolveZone(down.position.x, width)
                                            if (latestIsLocked) {
                                                // Locked: tap only toggles animated Unlock button visibility
                                                controlsVisible = !latestControlsVisible
                                            } else if (
                                                zone != VideoTapZone.CENTER &&
                                                lastSeekChainZone == zone &&
                                                tapNow - lastSeekChainUptimeMs in 0L until VideoTapZoneMath.SEEK_CHAIN_TIMEOUT_MS
                                            ) {
                                                // Follow-up rapid tap inside an active side-seek chain accumulates ±10s
                                                pendingSingleTapJob?.cancel()
                                                lastTapUptimeMs = 0L
                                                lastTapZone = null
                                                val delta = if (zone == VideoTapZone.LEFT) -10_000L else 10_000L
                                                seekChainAccumulatedMs += delta
                                                lastSeekChainUptimeMs = tapNow
                                                seekBy(delta)
                                                val secs = seekChainAccumulatedMs / 1000L
                                                seekHudText = if (secs > 0) "+${secs}s" else "${secs}s"
                                            } else if (VideoTapZoneMath.isDoubleTapMatch(
                                                    previousTapUptimeMs = lastTapUptimeMs,
                                                    currentTapUptimeMs = tapNow,
                                                    previousZone = lastTapZone,
                                                    currentZone = zone
                                                )
                                            ) {
                                                pendingSingleTapJob?.cancel()
                                                lastTapUptimeMs = 0L
                                                lastTapZone = null
                                                when (zone) {
                                                    VideoTapZone.CENTER -> {
                                                        // Center double-tap toggles play/pause (never seeks)
                                                        lastSeekChainZone = null
                                                        lastSeekChainUptimeMs = 0L
                                                        seekChainAccumulatedMs = 0L
                                                        val willPause = isPlaying
                                                        togglePlayPause()
                                                        seekHudText = if (willPause) "Paused" else "Playing"
                                                    }
                                                    VideoTapZone.LEFT -> {
                                                        lastSeekChainZone = VideoTapZone.LEFT
                                                        lastSeekChainUptimeMs = tapNow
                                                        seekChainAccumulatedMs = -10_000L
                                                        seekBy(-10_000L)
                                                    }
                                                    VideoTapZone.RIGHT -> {
                                                        lastSeekChainZone = VideoTapZone.RIGHT
                                                        lastSeekChainUptimeMs = tapNow
                                                        seekChainAccumulatedMs = 10_000L
                                                        seekBy(10_000L)
                                                    }
                                                }
                                            } else {
                                                lastSeekChainZone = null
                                                lastSeekChainUptimeMs = 0L
                                                seekChainAccumulatedMs = 0L
                                                lastTapUptimeMs = tapNow
                                                lastTapZone = zone
                                                pendingSingleTapJob?.cancel()
                                                pendingSingleTapJob = scope.launch {
                                                    delay(VideoTapZoneMath.DOUBLE_TAP_TIMEOUT_MS)
                                                    lastTapUptimeMs = 0L
                                                    lastTapZone = null
                                                    controlsVisible = !latestControlsVisible
                                                }
                                            }
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        } finally {
                            longPressJob?.cancel()
                            endSpeedBoostIfActive()
                            if (swipeSeekTargetMs != null) {
                                swipeSeekTargetMs = null
                                swipeSeekDeltaMs = 0L
                            }
                        }
                    }
                }
                .testTag("player_gesture_overlay")
        )

        // Media3 SubtitleView layer: rendered ABOVE video surface and BELOW player controls,
        // dynamically padded above bottom controls so UI never occludes captions.
        if (subtitleSelectionMode !is SubtitleSelectionMode.Off) {
            AndroidView(
                factory = { ctx ->
                    SubtitleView(ctx).apply {
                        setApplyEmbeddedStyles(true)
                        setApplyEmbeddedFontSizes(true)
                        setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION)
                        setStyle(
                            CaptionStyleCompat(
                                android.graphics.Color.WHITE,
                                android.graphics.Color.argb(172, 0, 0, 0),
                                android.graphics.Color.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                android.graphics.Color.BLACK,
                                null
                            )
                        )
                    }
                },
                update = { subView ->
                    subView.setCues(if (subtitleSelectionMode is SubtitleSelectionMode.Off) emptyList() else activeCues)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                    .padding(
                        start = 18.dp,
                        end = 18.dp,
                        bottom = when {
                            isInPip -> 16.dp
                            controlsVisible && !isLocked -> 124.dp
                            else -> 22.dp
                        }
                    )
            )
        }

        // Loading / Error indicator
        if (isBuffering && errorMessage == null) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        errorMessage?.let { msg ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xE8121318),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp, vertical = 24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = msg,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton(onClick = {
                            pendingSeekMs = currentPosMs
                            autoRetryUsed = false
                            reloadNonce++
                        }) {
                            Text("Retry", color = MaterialTheme.colorScheme.primary)
                        }
                        TextButton(onClick = { onPlayExternal(activeUrl) }) {
                            Text("External player", color = Color.White)
                        }
                    }
                }
            }
        }

        // Animated Long-Press Speed Boost pill adapted from VISH Player (`« 2x »`)
        AnimatedVisibility(
            visible = isLongPressSpeedActive && !isInPip,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .padding(top = 20.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF151917).copy(alpha = 0.86f),
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("video_speed_boost_pill")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "« ${SpeedGestureMath.formatSpeed(longPressSpeed)} »",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = PlayerIcons.FastForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Horizontal Swipe Seek Preview Pill
        AnimatedVisibility(
            visible = swipeSeekTargetMs != null && !isInPip,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val targetMs = swipeSeekTargetMs ?: 0L
            val deltaSec = swipeSeekDeltaMs / 1000L
            val sign = if (deltaSec >= 0) "+" else ""
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF151917).copy(alpha = 0.84f),
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("swipe_seek_preview_pill")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = formatDurationMs(targetMs),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${sign}${deltaSec}s",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }

        // Double-tap seek ±10s indicator
        seekHudText?.let { hud ->
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = hud,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        // Transient track/zoom/background feedback toast pill
        trackSwitchFeedback?.let { msg ->
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                    .padding(top = 58.dp)
            ) {
                Text(
                    text = msg,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        // VISH Player Segmented Brightness HUD (shown on opposite side of left-hand drag)
        AnimatedVisibility(
            visible = brightnessHud != null && !isInPip,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .padding(end = 24.dp)
        ) {
            val level = brightnessHud ?: currentBrightness
            VishSegmentedVolumeBrightnessHud(
                isVolume = false,
                levelFraction = level,
                displayPercent = (level * 100f).roundToInt().coerceIn(0, 100)
            )
        }

        // VISH Player Segmented Volume HUD (shown on opposite side of right-hand drag)
        var lastVolumeHudFraction by remember { mutableFloatStateOf(0f) }
        volumeHud?.let { lastVolumeHudFraction = it }
        AnimatedVisibility(
            visible = volumeHud != null && !isInPip,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .padding(start = 24.dp)
        ) {
            VishSegmentedVolumeBrightnessHud(
                isVolume = true,
                levelFraction = lastVolumeHudFraction,
                displayPercent = (lastVolumeHudFraction * 100f).roundToInt().coerceIn(0, 100)
            )
        }

        // VISH Player animated Unlock overlay (playback & rotation remain live while locked)
        VishPlayerLockButtonOverlay(
            visible = isLocked && controlsVisible && !isInPip,
            alignStart = true,
            onUnlock = {
                isLocked = false
                controlsVisible = true
            },
            modifier = Modifier
                .align(Alignment.CenterStart)
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .padding(start = 18.dp)
        )

        // Full Material 3 player chrome with VISH Player-style translucent pill backgrounds on all controls
        AnimatedVisibility(
            visible = controlsVisible && !isLocked && !isInPip,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(180))
        ) {
            val isZoomModified = aspectRatioMode != AspectRatioMode.FIT || abs(pinchZoom - 1f) > 0.02f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Black.copy(alpha = 0.50f),
                                0.28f to Color.Transparent,
                                0.70f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.58f)
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            ) {
                // Top bar: independent circular Back, title pill, and independent circular action buttons
                // Horizontal padding is 12.dp so 40.dp visual circles inside 48.dp touch targets align
                // flush at 16.dp from both left and right edges.
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    VishControlCircleButton(
                        onClick = { dismissPlayer("top_back_arrow") },
                        modifier = Modifier.testTag("player_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Exit player",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    VishControlPillSurface(
                        alpha = 0.58f,
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Text(
                                text = session.title.ifBlank { "Video" },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    VishControlCircleButton(
                        onClick = { activeSheet = PlayerSheet.AUDIO },
                        modifier = Modifier.testTag("player_audio_button")
                    ) {
                        Icon(
                            imageVector = PlayerIcons.Audiotrack,
                            contentDescription = "Audio track",
                            tint = if (audioTracks.size > 1) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    VishControlCircleButton(
                        onClick = { activeSheet = PlayerSheet.SUBTITLE },
                        modifier = Modifier.testTag("player_subtitle_button")
                    ) {
                        Icon(
                            imageVector = PlayerIcons.ClosedCaption,
                            contentDescription = "Subtitles",
                            tint = if (isSubtitlesActive) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    VishControlCircleButton(
                        onClick = { activeSheet = PlayerSheet.QUALITY },
                        modifier = Modifier.testTag("player_quality_button")
                    ) {
                        Icon(
                            imageVector = PlayerIcons.HighQuality,
                            contentDescription = "Video quality",
                            tint = if (verifiedQualities.size > 1 || adaptiveQualities.size > 1) {
                                MaterialTheme.colorScheme.primary
                            } else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    VishControlCircleButton(
                        onClick = { activeSheet = PlayerSheet.OPTIONS },
                        modifier = Modifier.testTag("player_options_button")
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "Player options",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Bottom seekbar (clean, NO wrapper background layout) + swipeable independent shortcuts + unified transport pill
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val progressFraction = if (durationMs > 0L) {
                        (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val bufferedFraction = if (durationMs > 0L) {
                        (bufferedPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    // Seekbar directly over bottom gradient scrim (aligned flush at 16.dp with top & bottom controls)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = formatDurationMs(currentPosMs),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                        VishWavySeekbar(
                            value = progressFraction,
                            bufferedFraction = bufferedFraction,
                            isPlaying = isPlaying,
                            enabled = isPrepared && durationMs > 0L,
                            onValueChange = { frac ->
                                if (durationMs > 0L) {
                                    currentPosMs = (frac * durationMs).toLong().coerceIn(0L, durationMs)
                                }
                            },
                            onValueChangeStarted = {
                                isScrubbingSeekbar = true
                            },
                            onValueChangeFinished = {
                                isScrubbingSeekbar = false
                                if (durationMs > 0L) {
                                    val target = currentPosMs.coerceIn(0L, durationMs)
                                    controllerRef?.withPlayer { p -> p.seekTo(target) }
                                }
                            },
                            onValueChangeCancelled = {
                                isScrubbingSeekbar = false
                                controllerRef?.withPlayer { p ->
                                    val pos = p.currentPosition
                                    if (pos >= 0L) currentPosMs = pos
                                }
                            },
                            onScrubActiveChanged = { scrubbing ->
                                isScrubbingSeekbar = scrubbing
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatDurationMs(durationMs),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    // Single inline bottom row for BOTH portrait and landscape:
                    // - Left: swipeable independent circular shortcuts (only inner icon tint changes when active)
                    // - Right: unified transport pill anchored flush in the bottom-right corner
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            VishControlCircleButton(
                                onClick = {
                                    val modes = AspectRatioMode.entries
                                    val next = modes[(modes.indexOf(aspectRatioMode) + 1) % modes.size]
                                    aspectRatioMode = next
                                    pinchZoom = 1f
                                    trackSwitchFeedback = "Zoom: ${next.label}"
                                },
                                modifier = Modifier.testTag("player_zoom_button")
                            ) {
                                Icon(
                                    imageVector = PlayerIcons.ZoomOutMap,
                                    contentDescription = "Zoom mode (${aspectRatioMode.label})",
                                    tint = if (isZoomModified) MaterialTheme.colorScheme.primary else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            VishControlCircleButton(
                                onClick = { toggleOrientation() },
                                modifier = Modifier.testTag("player_rotate_button")
                            ) {
                                Icon(
                                    imageVector = BreezeIcons.Rotate,
                                    contentDescription = if (isLandscapeLocked) "Rotate to portrait" else "Rotate to landscape",
                                    tint = if (isLandscapeLocked) MaterialTheme.colorScheme.primary else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            VishControlCircleButton(
                                onClick = { enterPip() },
                                modifier = Modifier.testTag("player_pip_button")
                            ) {
                                Icon(
                                    imageVector = PlayerIcons.PictureInPicture,
                                    contentDescription = "Picture-in-picture",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            VishControlCircleButton(
                                onClick = {
                                    isLocked = true
                                    controlsVisible = true
                                },
                                modifier = Modifier.testTag("player_lock_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Lock controls",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            VishControlCircleButton(
                                onClick = {
                                    val next = !backgroundPlayback
                                    onToggleBackgroundPlayback(next)
                                    trackSwitchFeedback = if (next) "Background playback ON" else "Background playback OFF"
                                },
                                modifier = Modifier.testTag("player_background_button")
                            ) {
                                Icon(
                                    imageVector = PlayerIcons.Headphones,
                                    contentDescription = "Background playback",
                                    tint = if (backgroundPlayback) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (errorMessage == null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            VishUnifiedTransportPill(
                                isPlaying = isPlaying,
                                onRewind = { seekBy(-10_000L) },
                                onPlayPause = { togglePlayPause() },
                                onForward = { seekBy(10_000L) },
                                rewindIcon = PlayerIcons.FastRewind,
                                forwardIcon = PlayerIcons.FastForward
                            )
                        }
                    }
                }
            }
        }
    }

    // Quality picker (Adaptive ABR stream variants + verified candidate URLs)
    if (activeSheet == PlayerSheet.QUALITY) {
        AlertDialog(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            modifier = Modifier.widthIn(max = 420.dp),
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Video Quality") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (adaptiveQualities.size > 1) {
                        Text(
                            text = "Adaptive Stream Qualities",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        val anyOverride = controllerRef?.withPlayer {
                            it.trackSelectionParameters.overrides.keys.any { g -> g.type == androidx.media3.common.C.TRACK_TYPE_VIDEO }
                        } == true
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (!anyOverride) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    controllerRef?.applyVideoQualityVariant(null)
                                    trackSwitchFeedback = "Quality: Auto"
                                    activeSheet = PlayerSheet.NONE
                                }
                        ) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Auto (Adaptive)", modifier = Modifier.weight(1f))
                                if (!anyOverride) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        adaptiveQualities.forEach { variant ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (variant.isSelected && anyOverride) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        controllerRef?.applyVideoQualityVariant(variant)
                                        trackSwitchFeedback = "Quality: ${variant.label}"
                                        activeSheet = PlayerSheet.NONE
                                    }
                            ) {
                                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(variant.label, modifier = Modifier.weight(1f))
                                    if (variant.isSelected && anyOverride) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }

                    if (verifiedQualities.isNotEmpty()) {
                        Text(
                            text = "Alternate Stream Sources",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = if (adaptiveQualities.size > 1) 6.dp else 0.dp)
                        )
                        verifiedQualities.forEach { q ->
                            val selected = q.url == activeUrl
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (q.url != activeUrl) {
                                            pendingSeekMs = currentPosMs
                                            activeUrl = q.url
                                        }
                                        activeSheet = PlayerSheet.NONE
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(q.label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                                        Text(
                                            text = "${q.verifiedBy}${if (q.extension.isNotBlank()) " · ${q.extension.uppercase()}" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    } else if (adaptiveQualities.size <= 1) {
                        Text(
                            text = if (isLoadingQualities) "Verifying available qualities…" else "Only the current stream is verified for this video.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeSheet = PlayerSheet.NONE }) { Text("Close") } }
        )
    }

    // Audio Track picker (Media3 multi-audio; switching preserves active subtitle selection!)
    if (activeSheet == PlayerSheet.AUDIO) {
        AlertDialog(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            modifier = Modifier.widthIn(max = 420.dp),
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Audio Track") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (audioTracks.isEmpty()) {
                        Text(
                            "No alternate audio tracks detected in this stream.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        audioTracks.forEach { track ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (track.isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = track.isSupported) {
                                        val ctrl = controllerRef
                                        if (ctrl == null || !isPrepared || ctrl.isReleased) {
                                            trackSwitchFeedback = "Player not ready to switch audio track"
                                        } else {
                                            ctrl.applyAudioTrackSelection(track.groupIndex, track.trackIndex)
                                            audioTracks = SubtitleEngine.mapAudioTracks(ctrl.currentTracksSnapshot())
                                            trackSwitchFeedback = "Audio: ${track.label}"
                                        }
                                        activeSheet = PlayerSheet.NONE
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(track.label)
                                        if (!track.isSupported) {
                                            Text(
                                                "Audio codec unsupported on this device",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    if (track.isSelected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeSheet = PlayerSheet.NONE }) { Text("Close") } }
        )
    }

    // Subtitle picker (Embedded VTT/SRT/ASS/TTML/CEA-608/708 + Local/URL External only)
    if (activeSheet == PlayerSheet.SUBTITLE) {
        AlertDialog(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            modifier = Modifier.widthIn(max = 440.dp),
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Subtitles") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Off
                    val isOffSelected = subtitleSelectionMode is SubtitleSelectionMode.Off
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isOffSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                subtitleSelectionMode = SubtitleSelectionMode.Off
                                activeCues = emptyList()
                                controllerRef?.applySubtitleSelection(
                                    mode = SubtitleSelectionMode.Off,
                                    preferredLanguage = preferredSubtitleLanguage,
                                    autoSelectEnabled = autoSelectSubtitles
                                )
                                controllerRef?.let {
                                    subtitleTracks = SubtitleEngine.mapTextTracks(it.currentTracksSnapshot())
                                }
                                trackSwitchFeedback = "Subtitles off"
                                activeSheet = PlayerSheet.NONE
                            }
                    ) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Off", modifier = Modifier.weight(1f))
                            if (isOffSelected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }

                    if (subtitleTracks.isEmpty()) {
                        Text(
                            text = "No embedded subtitles detected in this video.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    } else {
                        subtitleTracks.forEach { track ->
                            val selected = !isOffSelected && track.isSelected
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = when {
                                    selected -> MaterialTheme.colorScheme.primaryContainer
                                    !track.isSupported -> MaterialTheme.colorScheme.surfaceContainerLow
                                    else -> MaterialTheme.colorScheme.surfaceContainer
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = track.isSupported) {
                                        val mode = SubtitleSelectionMode.Specific(
                                            trackKey = track.trackKey,
                                            trackId = track.trackId,
                                            language = track.language,
                                            mimeType = track.mimeType,
                                            isExternal = track.isExternal
                                        )
                                        subtitleSelectionMode = mode
                                        controllerRef?.applySubtitleSelection(
                                            mode = mode,
                                            preferredLanguage = preferredSubtitleLanguage,
                                            autoSelectEnabled = autoSelectSubtitles
                                        )
                                        controllerRef?.let {
                                            subtitleTracks = SubtitleEngine.mapTextTracks(it.currentTracksSnapshot())
                                        }
                                        trackSwitchFeedback = "Subtitle: ${track.label}"
                                        activeSheet = PlayerSheet.NONE
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.label,
                                            color = if (track.isSupported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        track.supportNote?.let { note ->
                                            Text(
                                                text = note,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Add External Subtitle (.srt / .vtt / .ass / .ttml)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    TextButton(
                        onClick = {
                            subtitleLoadError = null
                            subtitlePicker.launch(
                                arrayOf(
                                    "text/*",
                                    "application/x-subrip",
                                    "application/ttml+xml",
                                    "*/*"
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Pick local subtitle file")
                    }
                    OutlinedTextField(
                        value = subtitleUrlInput,
                        onValueChange = {
                            subtitleUrlInput = it
                            subtitleLoadError = null
                        },
                        label = { Text("Subtitle URL (.srt / .vtt / .ass / .ttml)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    subtitleLoadError?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(
                        enabled = subtitleUrlInput.trim().startsWith("http", ignoreCase = true) && !isLoadingSubUrl,
                        onClick = {
                            val url = subtitleUrlInput.trim()
                            isLoadingSubUrl = true
                            subtitleLoadError = null
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    SubtitleEngine.fetchRemoteSubtitlePayload(
                                        url = url,
                                        headers = session.headers
                                    ).map { fetched ->
                                        val cachedFile = SubtitleEngine.persistExternalSubtitleToCache(
                                            cacheDir = context.cacheDir,
                                            fileNameHint = fetched.displayName,
                                            content = fetched.content,
                                            format = fetched.format
                                        )
                                        val seq = ++externalAttachNonce
                                        ExternalSubtitleDescriptor(
                                            cacheFilePath = cachedFile.absolutePath,
                                            displayName = fetched.displayName,
                                            mimeType = fetched.format.mimeType,
                                            formatBadge = fetched.format.badge,
                                            language = preferredSubtitleLanguage.ifBlank { "und" },
                                            trackId = "${SubtitleEngine.EXTERNAL_TRACK_ID_PREFIX}$seq"
                                        )
                                    }
                                }
                                isLoadingSubUrl = false
                                res.onSuccess { desc ->
                                    externalSubtitle = desc
                                    val mode = SubtitleSelectionMode.Specific(
                                        trackKey = "ext:${desc.trackId}",
                                        trackId = desc.trackId,
                                        language = desc.language,
                                        mimeType = desc.mimeType,
                                        isExternal = true
                                    )
                                    subtitleSelectionMode = mode
                                    val ctrl = controllerRef
                                    if (ctrl != null && !ctrl.isReleased) {
                                        val resumePos = ctrl.withPlayer { it.currentPosition } ?: currentPosMs
                                        val shouldPlay = ctrl.withPlayer { it.playWhenReady } ?: isPlaying
                                        ctrl.updateSubtitleConfigurationInPlace(
                                            videoUrl = activeUrl,
                                            externalSubtitle = desc,
                                            preservePositionMs = resumePos,
                                            preservePlayWhenReady = shouldPlay
                                        )
                                    }
                                    subtitleUrlInput = ""
                                    activeSheet = PlayerSheet.NONE
                                    trackSwitchFeedback = "Loaded ${desc.formatBadge}: ${desc.displayName}"
                                }.onFailure { err ->
                                    subtitleLoadError = err.message ?: "Could not load subtitle URL"
                                    CrashDiagnosticsLogger.logError("VideoPlayer", "Remote subtitle load failed", err)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isLoadingSubUrl) "Loading subtitle…" else "Load from URL")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeSheet = PlayerSheet.NONE }) { Text("Close") } }
        )
    }

    // Player Options
    if (activeSheet == PlayerSheet.OPTIONS) {
        AlertDialog(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            modifier = Modifier.widthIn(max = 420.dp),
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Player Options") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Background playback", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Keep audio playing when minimized",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = backgroundPlayback,
                            onCheckedChange = onToggleBackgroundPlayback
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f).forEach { spd ->
                            val selected = abs(baseSpeed - spd) < 0.05f
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .widthIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        baseSpeed = spd
                                        applySpeed(spd)
                                    }
                            ) {
                                Text(
                                    text = SpeedGestureMath.formatSpeed(spd),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                    if (aspectRatioMode != AspectRatioMode.FIT || abs(pinchZoom - 1f) > 0.02f) {
                        TextButton(
                            onClick = {
                                aspectRatioMode = AspectRatioMode.FIT
                                pinchZoom = 1f
                                activeSheet = PlayerSheet.NONE
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reset zoom (${aspectRatioMode.label} · ${ZoomMath.formatScale(pinchZoom)})")
                        }
                    }
                    TextButton(
                        onClick = {
                            activeSheet = PlayerSheet.NONE
                            onPlayExternal(activeUrl)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open in external player")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeSheet = PlayerSheet.NONE }) { Text("Close") } }
        )
    }
}

private fun resolveOpenableDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx).orEmpty().trim()
                    if (name.isNotEmpty()) return name
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "subtitle.srt" } ?: "subtitle.srt"
}

private fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format("%d:%02d:%02d", h, m, s)
    else String.format("%d:%02d", m, s)
}

private object PlayerIcons {
    val Audiotrack: ImageVector by lazy {
        ImageVector.Builder("Audiotrack", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f); verticalLineTo(13.55f)
                curveTo(11.41f, 13.21f, 10.73f, 13f, 10f, 13f)
                curveTo(7.79f, 13f, 6f, 14.79f, 6f, 17f)
                curveTo(6f, 19.21f, 7.79f, 21f, 10f, 21f)
                curveTo(12.21f, 21f, 14f, 19.21f, 14f, 17f)
                verticalLineTo(7f); horizontalLineTo(18f); verticalLineTo(3f); horizontalLineTo(12f); close()
            }
        }.build()
    }

    val ClosedCaption: ImageVector by lazy {
        ImageVector.Builder("ClosedCaption", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 4f); horizontalLineTo(5f)
                curveTo(3.89f, 4f, 3f, 4.9f, 3f, 6f)
                verticalLineTo(18f)
                curveTo(3f, 19.1f, 3.89f, 20f, 5f, 20f)
                horizontalLineTo(19f)
                curveTo(20.1f, 20f, 21f, 19.1f, 21f, 18f)
                verticalLineTo(6f)
                curveTo(21f, 4.9f, 20.1f, 4f, 19f, 4f); close()
                moveTo(11f, 11f); horizontalLineTo(9.5f); verticalLineTo(10.5f); horizontalLineTo(7.5f)
                verticalLineTo(13.5f); horizontalLineTo(9.5f); verticalLineTo(13f); horizontalLineTo(11f)
                verticalLineTo(14f); curveTo(11f, 14.55f, 10.55f, 15f, 10f, 15f)
                horizontalLineTo(7f); curveTo(6.45f, 15f, 6f, 14.55f, 6f, 14f)
                verticalLineTo(10f); curveTo(6f, 9.45f, 6.45f, 9f, 7f, 9f)
                horizontalLineTo(10f); curveTo(10.55f, 9f, 11f, 9.45f, 11f, 10f); close()
                moveTo(18f, 11f); horizontalLineTo(16.5f); verticalLineTo(10.5f); horizontalLineTo(14.5f)
                verticalLineTo(13.5f); horizontalLineTo(16.5f); verticalLineTo(13f); horizontalLineTo(18f)
                verticalLineTo(14f); curveTo(18f, 14.55f, 17.55f, 15f, 17f, 15f)
                horizontalLineTo(14f); curveTo(13.45f, 15f, 13f, 14.55f, 13f, 14f)
                verticalLineTo(10f); curveTo(13f, 9.45f, 13.45f, 9f, 14f, 9f)
                horizontalLineTo(17f); curveTo(17.55f, 9f, 18f, 9.45f, 18f, 10f); close()
            }
        }.build()
    }

    val HighQuality: ImageVector by lazy {
        ImageVector.Builder("HighQuality", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 4f); horizontalLineTo(5f)
                curveTo(3.89f, 4f, 3f, 4.9f, 3f, 6f); verticalLineTo(18f)
                curveTo(3f, 19.1f, 3.89f, 20f, 5f, 20f); horizontalLineTo(19f)
                curveTo(20.1f, 20f, 21f, 19.1f, 21f, 18f); verticalLineTo(6f)
                curveTo(21f, 4.9f, 20.1f, 4f, 19f, 4f); close()
                moveTo(11f, 15f); horizontalLineTo(9.5f); verticalLineTo(13f); horizontalLineTo(7.5f)
                verticalLineTo(15f); horizontalLineTo(6f); verticalLineTo(9f); horizontalLineTo(7.5f)
                verticalLineTo(11.5f); horizontalLineTo(9.5f); verticalLineTo(9f); horizontalLineTo(11f); close()
                moveTo(18f, 14f); curveTo(18f, 14.55f, 17.55f, 15f, 17f, 15f)
                horizontalLineTo(16.25f); verticalLineTo(16.5f); horizontalLineTo(14.75f); verticalLineTo(15f)
                horizontalLineTo(14f); curveTo(13.45f, 15f, 13f, 14.55f, 13f, 14f)
                verticalLineTo(10f); curveTo(13f, 9.45f, 13.45f, 9f, 14f, 9f)
                horizontalLineTo(17f); curveTo(17.55f, 9f, 18f, 9.45f, 18f, 10f); close()
                moveTo(14.5f, 13.5f); horizontalLineTo(16.5f); verticalLineTo(10.5f); horizontalLineTo(14.5f); close()
            }
        }.build()
    }

    val FastRewind: ImageVector by lazy {
        ImageVector.Builder("FastRewind", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11f, 18f); verticalLineTo(6f); lineTo(2.5f, 12f); close()
                moveTo(11.5f, 12f); lineTo(20f, 18f); verticalLineTo(6f); close()
            }
        }.build()
    }

    val FastForward: ImageVector by lazy {
        ImageVector.Builder("FastForward", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(4f, 18f); lineTo(12.5f, 12f); lineTo(4f, 6f); close()
                moveTo(13f, 6f); verticalLineTo(18f); lineTo(21.5f, 12f); close()
            }
        }.build()
    }

    val ZoomOutMap: ImageVector by lazy {
        ImageVector.Builder("ZoomOutMap", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(15f, 3f); lineTo(17.3f, 5.3f); lineTo(14.41f, 8.17f); lineTo(15.83f, 9.59f)
                lineTo(18.7f, 6.7f); lineTo(21f, 9f); verticalLineTo(3f); close()
                moveTo(3f, 9f); lineTo(5.3f, 6.7f); lineTo(8.17f, 9.59f); lineTo(9.59f, 8.17f)
                lineTo(6.7f, 5.3f); lineTo(9f, 3f); horizontalLineTo(3f); close()
                moveTo(9f, 21f); lineTo(6.7f, 18.7f); lineTo(9.59f, 15.83f); lineTo(8.17f, 14.41f)
                lineTo(5.3f, 17.3f); lineTo(3f, 15f); verticalLineTo(21f); close()
                moveTo(21f, 15f); lineTo(18.7f, 17.3f); lineTo(15.83f, 14.41f); lineTo(14.41f, 15.83f)
                lineTo(17.3f, 18.7f); lineTo(15f, 21f); horizontalLineTo(21f); close()
            }
        }.build()
    }

    val PictureInPicture: ImageVector by lazy {
        ImageVector.Builder("PictureInPicture", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 11f); horizontalLineTo(11f); verticalLineTo(17f); horizontalLineTo(19f); close()
                moveTo(21f, 3f); horizontalLineTo(3f)
                curveTo(1.9f, 3f, 1f, 3.88f, 1f, 4.98f); verticalLineTo(19f)
                curveTo(1f, 20.1f, 1.9f, 21f, 3f, 21f); horizontalLineTo(21f)
                curveTo(22.1f, 21f, 23f, 20.1f, 23f, 19f); verticalLineTo(4.98f)
                curveTo(23f, 3.88f, 22.1f, 3f, 21f, 3f); close()
                moveTo(21f, 19.02f); horizontalLineTo(3f); verticalLineTo(4.97f); horizontalLineTo(21f); close()
            }
        }.build()
    }

    val Headphones: ImageVector by lazy {
        ImageVector.Builder("Headphones", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f)
                curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f); verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f); horizontalLineTo(9f); verticalLineTo(13f); horizontalLineTo(5f)
                verticalLineTo(12f); curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
                curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f); verticalLineTo(13f); horizontalLineTo(15f)
                verticalLineTo(21f); horizontalLineTo(19f); curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(12f); curveTo(21f, 7.03f, 16.97f, 3f, 12f, 3f); close()
            }
        }.build()
    }
}
