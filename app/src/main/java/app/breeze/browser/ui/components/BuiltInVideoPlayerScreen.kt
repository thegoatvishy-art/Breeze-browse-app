package app.breeze.browser.ui.components

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.breeze.browser.browser.VerifiedVideoQuality
import app.breeze.browser.browser.VideoQualityMatcher
import app.breeze.browser.data.CrashDiagnosticsLogger
import app.breeze.browser.data.VideoPlaybackSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class VideoZoomMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    STRETCH("Stretch"),
    RATIO_16_9("16:9")
}

private data class VideoTrackOption(
    val index: Int,
    val label: String,
    val language: String
)

private data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

private enum class PlayerSheet {
    NONE, QUALITY, AUDIO, SUBTITLE, OPTIONS
}

/**
 * Full-screen native Material 3 video player powered by Android MediaPlayer + SurfaceView.
 * Zero ExoPlayer/Media3 dependencies.
 */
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
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { ProfileAuthHelper.findActivity(context) }
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    var activeUrl by remember(session.url) { mutableStateOf(session.url) }
    var pendingSeekMs by remember(session.url) { mutableLongStateOf(session.startPositionMs) }
    var isBuffering by remember { mutableStateOf(true) }
    var isPrepared by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(session.startPositionMs.coerceAtLeast(0L)) }
    var durationMs by remember { mutableLongStateOf(session.initialDurationMs.coerceAtLeast(0L)) }
    var videoWidth by remember { mutableIntStateOf(16) }
    var videoHeight by remember { mutableIntStateOf(9) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var controlsVisible by remember { mutableStateOf(showControlsInitially) }
    var isLocked by remember { mutableStateOf(false) }
    var isInPip by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(PlayerSheet.NONE) }

    var zoomMode by remember { mutableStateOf(VideoZoomMode.FIT) }
    var pinchZoom by remember { mutableFloatStateOf(1f) }
    var baseSpeed by remember { mutableFloatStateOf(defaultSpeed.coerceIn(0.5f, 2.5f)) }
    var isFastForward2x by remember { mutableStateOf(false) }

    // Brightness & volume HUD state
    var volumeHud by remember { mutableStateOf<Float?>(null) }
    var brightnessHud by remember { mutableStateOf<Float?>(null) }
    var seekHudText by remember { mutableStateOf<String?>(null) }
    var currentBrightness by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
        )
    }

    // Tracks & verified qualities
    var audioTracks by remember { mutableStateOf<List<VideoTrackOption>>(emptyList()) }
    var selectedAudioTrack by remember { mutableIntStateOf(-1) }
    var subtitleTracks by remember { mutableStateOf<List<VideoTrackOption>>(emptyList()) }
    var selectedSubtitleTrack by remember { mutableIntStateOf(-1) }
    var embeddedSubtitleText by remember { mutableStateOf<String?>(null) }
    var detectedContainerSubtitles by remember { mutableStateOf<List<String>>(emptyList()) }
    var externalSubtitles by remember { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var externalSubtitleName by remember { mutableStateOf<String?>(null) }
    var verifiedQualities by remember { mutableStateOf<List<VerifiedVideoQuality>>(emptyList()) }
    var isLoadingQualities by remember { mutableStateOf(false) }

    var surfaceHolderRef by remember { mutableStateOf<SurfaceHolder?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var isLandscapeLocked by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var autoRetryUsed by remember(session.url) { mutableStateOf(false) }
    var preparedOnce by remember(session.url) { mutableStateOf(false) }

    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val parsed = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?.let { parseSubtitles(it) }
                        .orEmpty()
                }.getOrDefault(emptyList())
                if (parsed.isNotEmpty()) {
                    externalSubtitles = parsed
                    externalSubtitleName = uri.lastPathSegment?.substringAfterLast('/') ?: "Subtitle"
                    selectedSubtitleTrack = -2
                }
            }
        }
    }
    var subtitleUrlInput by remember { mutableStateOf("") }
    var subtitleLoadError by remember { mutableStateOf<String?>(null) }
    var isLoadingSubUrl by remember { mutableStateOf(false) }
    var trackSwitchFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(trackSwitchFeedback) {
        if (trackSwitchFeedback != null) {
            delay(2_200L)
            trackSwitchFeedback = null
        }
    }

    // Full-screen immersive system bars; restore on exit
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
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (keepScreenOn) window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = prevOrientation
            window?.attributes = window?.attributes?.apply { screenBrightness = prevBrightness }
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
                        runCatching {
                            if (mediaPlayerRef?.isPlaying == true) {
                                mediaPlayerRef?.pause()
                                isPlaying = false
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
        val mp = mediaPlayerRef ?: return
        runCatching {
            val clamped = speed.coerceIn(0.5f, 2.5f)
            mp.playbackParams = mp.playbackParams.setSpeed(clamped)
        }
    }

    fun releasePlayer() {
        val mp = mediaPlayerRef
        mediaPlayerRef = null
        if (mp != null) {
            runCatching { mp.setOnErrorListener(null) }
            runCatching { mp.setOnPreparedListener(null) }
            runCatching { mp.setOnCompletionListener(null) }
            runCatching { mp.setOnInfoListener(null) }
            runCatching { mp.setOnVideoSizeChangedListener(null) }
            runCatching { mp.setDisplay(null) }
            // Release off the main thread so Back navigation is instant and never ANRs/crashes.
            Thread({
                runCatching { mp.stop() }
                runCatching { mp.reset() }
                runCatching { mp.release() }
            }, "breeze-mp-release").apply {
                isDaemon = true
                start()
            }
        }
    }

    fun formatPlayerError(what: Int, extra: Int, url: String): String {
        val isMkv = url.contains(".mkv", ignoreCase = true) || session.title.contains(".mkv", ignoreCase = true)
        return when {
            what == MediaPlayer.MEDIA_ERROR_SERVER_DIED ->
                "Media service restarted during playback. Tap Retry to resume from ${formatDurationMs(currentPosMs)}."
            extra == MediaPlayer.MEDIA_ERROR_IO ->
                "Connection to the video server was interrupted (IO error). Tap Retry to resume, or open in an external player."
            extra == MediaPlayer.MEDIA_ERROR_TIMED_OUT ->
                "The video server timed out while streaming. Tap Retry to resume."
            extra == MediaPlayer.MEDIA_ERROR_MALFORMED ->
                "The stream data couldn't be read properly. Tap Retry or try an external player."
            extra == MediaPlayer.MEDIA_ERROR_UNSUPPORTED ->
                if (isMkv) {
                    "This MKV video uses a codec or audio track unsupported by Android's built-in player. Try an external player like VLC/MPV."
                } else {
                    "This video or audio codec isn't supported by Android's built-in player. Try opening in an external player."
                }
            else ->
                if (isMkv) {
                    "Playback stopped (code $what/$extra). Built-in player has limited MKV/multi-audio support — tap Retry to resume or open in an external player."
                } else {
                    "Playback stopped (code $what/$extra). Tap Retry to resume or try an external player."
                }
        }
    }

    fun refreshEmbeddedTracks(player: MediaPlayer) {
        val (discoveredAudio, discoveredSubs) = discoverPlayerTracks(player)
        if (discoveredAudio.isNotEmpty()) {
            audioTracks = discoveredAudio
            if (selectedAudioTrack < 0) selectedAudioTrack = discoveredAudio.first().index
        }
        if (discoveredSubs.isNotEmpty()) {
            subtitleTracks = discoveredSubs
        }
    }

    fun preparePlayer(holder: SurfaceHolder, targetUrl: String, seekToMs: Long) {
        releasePlayer()
        isBuffering = true
        isPrepared = false
        errorMessage = null
        audioTracks = emptyList()
        subtitleTracks = emptyList()
        embeddedSubtitleText = null
        detectedContainerSubtitles = emptyList()
        selectedAudioTrack = -1
        if (selectedSubtitleTrack != -2) selectedSubtitleTrack = -1

        try {
            val mp = MediaPlayer()
            mediaPlayerRef = mp
            mp.apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                setDisplay(holder)
                setScreenOnWhilePlaying(keepScreenOn)
                isLooping = looping
                val vol = if (mutedByDefault) 0f else 1f
                setVolume(vol, vol)

                val uri = Uri.parse(targetUrl)
                val isHttp = targetUrl.startsWith("http://", true) || targetUrl.startsWith("https://", true)
                if (isHttp && session.headers.isNotEmpty()) {
                    setDataSource(context, uri, session.headers)
                } else {
                    setDataSource(context, uri)
                }

                setOnVideoSizeChangedListener { player, w, h ->
                    if (mediaPlayerRef !== player) return@setOnVideoSizeChangedListener
                    if (w > 0 && h > 0) {
                        videoWidth = w
                        videoHeight = h
                    }
                }
                setOnInfoListener { player, what, _ ->
                    if (mediaPlayerRef !== player) return@setOnInfoListener false
                    when (what) {
                        MediaPlayer.MEDIA_INFO_BUFFERING_START -> {
                            isBuffering = true
                            true
                        }
                        MediaPlayer.MEDIA_INFO_BUFFERING_END,
                        MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> {
                            isBuffering = false
                            if (subtitleTracks.isEmpty() || audioTracks.isEmpty()) {
                                refreshEmbeddedTracks(player)
                            }
                            true
                        }
                        else -> false
                    }
                }
                setOnTimedTextListener { player, text ->
                    if (mediaPlayerRef !== player) return@setOnTimedTextListener
                    embeddedSubtitleText = text?.text?.trim()?.takeIf { it.isNotEmpty() }
                }
                setOnCompletionListener { player ->
                    if (mediaPlayerRef !== player) return@setOnCompletionListener
                    if (!looping) {
                        isPlaying = false
                        controlsVisible = true
                    }
                }
                setOnErrorListener { player, what, extra ->
                    if (mediaPlayerRef !== player) return@setOnErrorListener true
                    CrashDiagnosticsLogger.logError(
                        "VideoPlayer",
                        "MediaPlayer error what=$what extra=$extra url=${targetUrl.take(120)}"
                    )
                    val isTransient = extra == MediaPlayer.MEDIA_ERROR_IO ||
                        extra == MediaPlayer.MEDIA_ERROR_TIMED_OUT ||
                        what == MediaPlayer.MEDIA_ERROR_SERVER_DIED
                    if (isTransient && preparedOnce && !autoRetryUsed && currentPosMs > 0L) {
                        autoRetryUsed = true
                        pendingSeekMs = currentPosMs
                        reloadNonce++
                        return@setOnErrorListener true
                    }
                    isBuffering = false
                    isPlaying = false
                    errorMessage = formatPlayerError(what, extra, targetUrl)
                    true
                }
                setOnPreparedListener { player ->
                    if (mediaPlayerRef !== player) return@setOnPreparedListener
                    runCatching {
                        isPrepared = true
                        preparedOnce = true
                        autoRetryUsed = false
                        isBuffering = false
                        val dur = runCatching { player.duration.toLong() }.getOrDefault(0L)
                        durationMs = dur.coerceAtLeast(durationMs).coerceAtLeast(0L)
                        val vw = runCatching { player.videoWidth }.getOrDefault(0)
                        val vh = runCatching { player.videoHeight }.getOrDefault(0)
                        if (vw > 0 && vh > 0) {
                            videoWidth = vw
                            videoHeight = vh
                        }
                        // Discover embedded audio and subtitle tracks
                        refreshEmbeddedTracks(player)

                        if (seekToMs > 0L) {
                            runCatching { player.seekTo(seekToMs, MediaPlayer.SEEK_CLOSEST_SYNC) }
                                .onFailure { runCatching { player.seekTo(seekToMs.toInt()) } }
                            currentPosMs = seekToMs
                        }
                        if (autoPlay) {
                            runCatching { player.start() }
                                .onSuccess { isPlaying = true }
                                .onFailure { err ->
                                    CrashDiagnosticsLogger.logError("VideoPlayer", "start() failed", err)
                                    isPlaying = false
                                }
                        }
                        if (abs(baseSpeed - 1.0f) > 0.05f) {
                            applySpeed(baseSpeed)
                        }
                    }.onFailure { err ->
                        CrashDiagnosticsLogger.logError("VideoPlayer", "onPrepared handler failed", err)
                        isBuffering = false
                        errorMessage = "Couldn't finish loading video. Tap Retry or try an external player."
                    }
                }
                prepareAsync()
            }
        } catch (err: Throwable) {
            CrashDiagnosticsLogger.logError("VideoPlayer", "preparePlayer failed for ${targetUrl.take(120)}", err)
            releasePlayer()
            isBuffering = false
            errorMessage = "Couldn't open video stream. Check the link or try an external player."
        }
    }

    // Prepare only when URL or explicit reload changes — do NOT destroy & reset playback on rotation/resize!
    LaunchedEffect(activeUrl, reloadNonce) {
        while (surfaceHolderRef == null) {
            delay(40L)
        }
        val holder = surfaceHolderRef ?: return@LaunchedEffect
        preparePlayer(holder, activeUrl, pendingSeekMs)
    }

    // Re-attach display surface cleanly on rotation/resize without restarting playback
    LaunchedEffect(surfaceHolderRef) {
        val mp = mediaPlayerRef ?: return@LaunchedEffect
        runCatching { mp.setDisplay(surfaceHolderRef) }
    }

    DisposableEffect(Unit) {
        onDispose { releasePlayer() }
    }

    // Retry embedded track discovery once rendering settles, and fallback to MediaExtractor scan
    LaunchedEffect(activeUrl, isPrepared) {
        if (!isPrepared) return@LaunchedEffect
        delay(600L)
        mediaPlayerRef?.let { mp ->
            if (subtitleTracks.isEmpty() || audioTracks.isEmpty()) {
                refreshEmbeddedTracks(mp)
            }
        }
        if (subtitleTracks.isEmpty()) {
            detectedContainerSubtitles = withContext(Dispatchers.IO) {
                scanContainerSubtitleTracks(context, activeUrl, session.headers)
            }
        }
    }

    // Verify available quality streams only once prepared (avoids concurrent HTTP hits during stream startup)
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

    // Live position polling
    LaunchedEffect(isPrepared, isPlaying) {
        while (isPrepared) {
            val mp = mediaPlayerRef
            if (mp != null) {
                runCatching {
                    currentPosMs = mp.currentPosition.toLong().coerceAtLeast(0L)
                    if (durationMs <= 0L && mp.duration > 0) {
                        durationMs = mp.duration.toLong()
                    }
                }
            }
            delay(250L)
        }
    }

    // Auto-hide controls after 3.5s while playing
    LaunchedEffect(controlsVisible, isPlaying, activeSheet, isLocked) {
        if (controlsVisible && isPlaying && activeSheet == PlayerSheet.NONE && !isLocked) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    // Clear transient gesture HUD pills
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
        val mp = mediaPlayerRef ?: return
        val maxDur = durationMs.coerceAtLeast(0L)
        val next = (currentPosMs + deltaMs).coerceIn(0L, if (maxDur > 0L) maxDur else Long.MAX_VALUE)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                mp.seekTo(next, MediaPlayer.SEEK_CLOSEST_SYNC)
            } else {
                mp.seekTo(next.toInt())
            }
        }
        currentPosMs = next
        seekHudText = if (deltaMs > 0) "+${deltaMs / 1000}s" else "${deltaMs / 1000}s"
    }

    fun togglePlayPause() {
        val mp = mediaPlayerRef ?: return
        if (!isPrepared) return
        if (mp.isPlaying) {
            runCatching { mp.pause() }
            isPlaying = false
        } else {
            runCatching { mp.start() }
            isPlaying = true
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

    fun toggleOrientation() {
        val act = activity ?: return
        isLandscapeLocked = !isLandscapeLocked
        act.requestedOrientation = if (isLandscapeLocked) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val activeSubtitleText = remember(currentPosMs, externalSubtitles, embeddedSubtitleText, selectedSubtitleTrack) {
        when {
            selectedSubtitleTrack == -2 && externalSubtitles.isNotEmpty() -> {
                externalSubtitles.firstOrNull { currentPosMs in it.startMs..it.endMs }?.text
            }
            selectedSubtitleTrack >= 0 -> embeddedSubtitleText
            else -> null
        }
    }

    BackHandler {
        when {
            activeSheet != PlayerSheet.NONE -> activeSheet = PlayerSheet.NONE
            isLocked -> controlsVisible = !controlsVisible
            else -> onDismiss()
        }
    }

    var containerWidthPx by remember { mutableIntStateOf(1) }
    var containerHeightPx by remember { mutableIntStateOf(1) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged {
                containerWidthPx = it.width.coerceAtLeast(1)
                containerHeightPx = it.height.coerceAtLeast(1)
            }
    ) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val computedW = remember(containerWidthPx, containerHeightPx, videoWidth, videoHeight, zoomMode, density) {
            val cw = containerWidthPx.toFloat()
            val ch = containerHeightPx.toFloat()
            val vAspect = (videoWidth.toFloat() / videoHeight.toFloat().coerceAtLeast(1f)).coerceIn(0.25f, 4f)
            val cAspect = cw / ch
            val pxW = when (zoomMode) {
                VideoZoomMode.STRETCH -> cw
                VideoZoomMode.FILL -> if (vAspect > cAspect) ch * vAspect else cw
                VideoZoomMode.RATIO_16_9 -> if (16f / 9f > cAspect) cw else ch * (16f / 9f)
                VideoZoomMode.FIT -> if (vAspect > cAspect) cw else ch * vAspect
            }
            with(density) { pxW.toDp() }
        }
        val computedH = remember(containerWidthPx, containerHeightPx, videoWidth, videoHeight, zoomMode, density) {
            val cw = containerWidthPx.toFloat()
            val ch = containerHeightPx.toFloat()
            val vAspect = (videoWidth.toFloat() / videoHeight.toFloat().coerceAtLeast(1f)).coerceIn(0.25f, 4f)
            val cAspect = cw / ch
            val pxH = when (zoomMode) {
                VideoZoomMode.STRETCH -> ch
                VideoZoomMode.FILL -> if (vAspect > cAspect) ch else cw / vAspect
                VideoZoomMode.RATIO_16_9 -> if (16f / 9f > cAspect) cw / (16f / 9f) else ch
                VideoZoomMode.FIT -> if (vAspect > cAspect) cw / vAspect else ch
            }
            with(density) { pxH.toDp() }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = pinchZoom
                    scaleY = pinchZoom
                },
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                surfaceHolderRef = holder
                            }
                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                                surfaceHolderRef = holder
                            }
                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                if (surfaceHolderRef == holder) surfaceHolderRef = null
                            }
                        })
                    }
                },
                modifier = Modifier.size(computedW, computedH)
            )
        }

        // Gesture layer: pinch-to-zoom (no dragging), double-tap ±10s, long-press 2x speed,
        // left vertical drag = brightness, right vertical drag = volume
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked) {
                    if (isLocked) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } >= 2) {
                                val zoomChange = event.calculateZoom()
                                if (zoomChange != 1f) {
                                    pinchZoom = (pinchZoom * zoomChange).coerceIn(0.4f, 3.5f)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(isLocked, containerWidthPx) {
                    detectTapGestures(
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = { offset ->
                            if (isLocked) return@detectTapGestures
                            if (offset.x < containerWidthPx / 2f) {
                                seekBy(-10_000L)
                            } else {
                                seekBy(10_000L)
                            }
                        },
                        onLongPress = {
                            if (isLocked || !isPrepared) return@detectTapGestures
                            isFastForward2x = true
                            applySpeed(2.0f)
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (isFastForward2x) {
                                isFastForward2x = false
                                applySpeed(baseSpeed)
                            }
                        }
                    )
                }
                .pointerInput(isLocked, containerWidthPx, containerHeightPx) {
                    if (isLocked) return@pointerInput
                    var dragStartX = 0f
                    var dragVolumeFloat = 0f
                    var dragBrightnessFloat = currentBrightness
                    var lastAppliedVolInt = -1
                    detectVerticalDragGestures(
                        onDragStart = { start ->
                            dragStartX = start.x
                            dragBrightnessFloat = currentBrightness
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            dragVolumeFloat = curVol.toFloat() / maxVol.toFloat()
                            lastAppliedVolInt = curVol
                        },
                        onVerticalDrag = { _, dragAmount ->
                            val delta = -dragAmount / containerHeightPx.toFloat().coerceAtLeast(1f) * 1.45f
                            if (dragStartX < containerWidthPx / 2f) {
                                dragBrightnessFloat = (dragBrightnessFloat + delta).coerceIn(0.02f, 1f)
                                currentBrightness = dragBrightnessFloat
                                activity?.window?.let { w ->
                                    w.attributes = w.attributes.apply { screenBrightness = dragBrightnessFloat }
                                }
                                brightnessHud = dragBrightnessFloat
                            } else {
                                // Smooth float accumulation eliminates integer truncation stalling
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                dragVolumeFloat = (dragVolumeFloat + delta).coerceIn(0f, 1f)
                                val targetInt = (dragVolumeFloat * maxVol).roundToInt().coerceIn(0, maxVol)
                                if (targetInt != lastAppliedVolInt) {
                                    lastAppliedVolInt = targetInt
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetInt, 0)
                                }
                                volumeHud = dragVolumeFloat
                            }
                        }
                    )
                }
        )

        // External subtitle overlay
        activeSubtitleText?.let { subText ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.68f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (controlsVisible && !isLocked && !isInPip) 110.dp else 28.dp, start = 24.dp, end = 24.dp)
            ) {
                Text(
                    text = subText,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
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

        // 2x Speed badge during long press
        if (isFastForward2x && !isInPip) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                    .padding(top = 18.dp)
            ) {
                Text(
                    text = "2x Speed",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Seek ±10s indicator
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

        // Transient track/background feedback toast pill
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

        // Brightness HUD (opposite side of left swipe -> shown on RIGHT)
        brightnessHud?.let { level ->
            VerticalGestureHud(
                label = "Brightness",
                percent = (level * 100).roundToInt().coerceIn(0, 100),
                fraction = level,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 28.dp)
            )
        }

        // Volume HUD (opposite side of right swipe -> shown on LEFT)
        volumeHud?.let { level ->
            VerticalGestureHud(
                label = "Volume",
                percent = (level * 100).roundToInt().coerceIn(0, 100),
                fraction = level,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 28.dp)
            )
        }

        // Locked overlay: only an unlock pill
        if (isLocked && controlsVisible && !isInPip) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                    .padding(start = 16.dp)
                    .clip(CircleShape)
                    .clickable { isLocked = false }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Unlock controls", tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("Unlock", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Full Material 3 player chrome (hidden in PiP & lock mode)
        AnimatedVisibility(
            visible = controlsVisible && !isLocked && !isInPip,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Black.copy(alpha = 0.68f),
                                0.30f to Color.Transparent,
                                0.70f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.78f)
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            ) {
                // Top bar: Back, Title | Right side: Audio Track, Subtitle, Quality, MoreVert
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit player", tint = Color.White)
                    }
                    Text(
                        text = session.title.ifBlank { "Video" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    // Top-right requested icons: Audio Track, Subtitle, Quality (+ MoreVert)
                    IconButton(onClick = { activeSheet = PlayerSheet.AUDIO }) {
                        Icon(
                            imageVector = PlayerIcons.Audiotrack,
                            contentDescription = "Audio track",
                            tint = if (audioTracks.size > 1) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }
                    IconButton(onClick = { activeSheet = PlayerSheet.SUBTITLE }) {
                        Icon(
                            imageVector = PlayerIcons.ClosedCaption,
                            contentDescription = "Subtitles",
                            tint = if (selectedSubtitleTrack != -1) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }
                    IconButton(onClick = { activeSheet = PlayerSheet.QUALITY }) {
                        Icon(
                            imageVector = PlayerIcons.HighQuality,
                            contentDescription = "Video quality",
                            tint = if (verifiedQualities.size > 1) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }
                    IconButton(onClick = { activeSheet = PlayerSheet.OPTIONS }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Player options", tint = Color.White)
                    }
                }

                // Center controls: Fast Rewind | Play/Pause | Fast Forward
                if (errorMessage == null) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(28.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f),
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .clickable { seekBy(-10_000L) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = PlayerIcons.FastRewind,
                                    contentDescription = "Rewind 10 seconds",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .clickable { togglePlayPause() }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isPlaying) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Box(Modifier.width(5.dp).height(24.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.onPrimary))
                                        Box(Modifier.width(5.dp).height(24.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.onPrimary))
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f),
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .clickable { seekBy(10_000L) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = PlayerIcons.FastForward,
                                    contentDescription = "Fast forward 10 seconds",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom area: Wavy Seekbar + times + left-aligned icon controls (Zoom, Rotate, PiP, Lock, Background Playback)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = formatDurationMs(currentPosMs),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                        WavySeekbar(
                            progress = if (durationMs > 0L) (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                            isPlaying = isPlaying,
                            onSeek = { frac ->
                                if (durationMs > 0L) {
                                    val target = (frac * durationMs).toLong().coerceIn(0L, durationMs)
                                    runCatching {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                            mediaPlayerRef?.seekTo(target, MediaPlayer.SEEK_CLOSEST_SYNC)
                                        } else {
                                            mediaPlayerRef?.seekTo(target.toInt())
                                        }
                                    }
                                    currentPosMs = target
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                        )
                        Text(
                            text = formatDurationMs(durationMs),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    // Below seek bar, left side: Zoom, Rotate, PiP, Lock, Background Playback
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.Start),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                val modes = VideoZoomMode.entries
                                val next = modes[(modes.indexOf(zoomMode) + 1) % modes.size]
                                zoomMode = next
                                pinchZoom = 1f
                                trackSwitchFeedback = "Zoom: ${next.label}"
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = PlayerIcons.ZoomOutMap,
                                contentDescription = "Zoom mode (${zoomMode.label})",
                                tint = if (zoomMode != VideoZoomMode.FIT) MaterialTheme.colorScheme.primary else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = { toggleOrientation() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = BreezeIcons.Rotate,
                                contentDescription = if (isLandscapeLocked) "Rotate to portrait" else "Rotate to landscape",
                                tint = if (isLandscapeLocked) MaterialTheme.colorScheme.primary else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = { enterPip() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = PlayerIcons.PictureInPicture,
                                contentDescription = "Picture-in-picture",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = { isLocked = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Lock controls",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val next = !backgroundPlayback
                                onToggleBackgroundPlayback(next)
                                trackSwitchFeedback = if (next) "Background playback ON" else "Background playback OFF"
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = PlayerIcons.Headphones,
                                contentDescription = "Background playback",
                                tint = if (backgroundPlayback) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Quality picker (verified variants only)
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
                    if (verifiedQualities.isEmpty()) {
                        Text(
                            text = if (isLoadingQualities) "Verifying available qualities…" else "Only the current stream is verified for this video.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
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
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeSheet = PlayerSheet.NONE }) { Text("Close") } }
        )
    }

    // Audio Track picker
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
                            "No alternate audio tracks detected in this stream. Note: Android's built-in MediaPlayer supports multi-audio mainly in local MP4/MKV containers and may not expose separate HLS/DASH audio tracks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        audioTracks.forEach { track ->
                            val selected = selectedAudioTrack == track.index
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        val mp = mediaPlayerRef
                                        if (mp == null || !isPrepared) {
                                            trackSwitchFeedback = "Player not ready to switch audio track"
                                        } else {
                                            val savedPos = runCatching { mp.currentPosition }.getOrDefault(currentPosMs.toInt())
                                            val ok = runCatching { mp.selectTrack(track.index) }.isSuccess
                                            if (ok) {
                                                selectedAudioTrack = track.index
                                                runCatching {
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                        mp.seekTo(savedPos.toLong(), MediaPlayer.SEEK_CLOSEST_SYNC)
                                                    } else {
                                                        mp.seekTo(savedPos)
                                                    }
                                                }
                                                trackSwitchFeedback = "Audio: ${track.label}"
                                            } else {
                                                trackSwitchFeedback = "Codec doesn't support switching to ${track.label}"
                                            }
                                        }
                                        activeSheet = PlayerSheet.NONE
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(track.label, modifier = Modifier.weight(1f))
                                    if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeSheet = PlayerSheet.NONE }) { Text("Close") } }
        )
    }

    // Subtitle picker (embedded + external .srt/.vtt)
    if (activeSheet == PlayerSheet.SUBTITLE) {
        AlertDialog(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            modifier = Modifier.widthIn(max = 420.dp),
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Subtitles") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selectedSubtitleTrack == -1) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (selectedSubtitleTrack >= 0) runCatching { mediaPlayerRef?.deselectTrack(selectedSubtitleTrack) }
                                embeddedSubtitleText = null
                                selectedSubtitleTrack = -1
                                activeSheet = PlayerSheet.NONE
                            }
                    ) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Off", modifier = Modifier.weight(1f))
                            if (selectedSubtitleTrack == -1) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    subtitleTracks.forEach { track ->
                        val selected = selectedSubtitleTrack == track.index
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    embeddedSubtitleText = null
                                    runCatching { mediaPlayerRef?.selectTrack(track.index) }
                                    selectedSubtitleTrack = track.index
                                    activeSheet = PlayerSheet.NONE
                                }
                        ) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(track.label, modifier = Modifier.weight(1f))
                                if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    if (subtitleTracks.isEmpty() && detectedContainerSubtitles.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Embedded tracks detected in file:",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                detectedContainerSubtitles.forEach { desc ->
                                    Text(
                                        text = "• $desc",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "This format can't be rendered directly by the built-in decoder. Load a .srt/.vtt file below or open in an external player.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else if (subtitleTracks.isEmpty() && externalSubtitleName == null) {
                        Text(
                            text = "No embedded subtitles detected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    externalSubtitleName?.let { name ->
                        val selected = selectedSubtitleTrack == -2
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    embeddedSubtitleText = null
                                    selectedSubtitleTrack = -2
                                    activeSheet = PlayerSheet.NONE
                                }
                        ) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    Text(
                        text = "Add External Subtitle",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    TextButton(
                        onClick = {
                            subtitlePicker.launch(arrayOf("text/*", "application/x-subrip", "*/*"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Pick local .srt / .vtt file")
                    }
                    OutlinedTextField(
                        value = subtitleUrlInput,
                        onValueChange = {
                            subtitleUrlInput = it
                            subtitleLoadError = null
                        },
                        label = { Text("Subtitle URL (.srt / .vtt)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    subtitleLoadError?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(
                        enabled = subtitleUrlInput.trim().startsWith("http") && !isLoadingSubUrl,
                        onClick = {
                            val url = subtitleUrlInput.trim()
                            isLoadingSubUrl = true
                            subtitleLoadError = null
                            scope.launch {
                                val text = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                                            connectTimeout = 5000
                                            readTimeout = 5000
                                        }
                                        try {
                                            if (conn.responseCode in 200..299) {
                                                conn.inputStream.bufferedReader().use { it.readText() }
                                            } else ""
                                        } finally {
                                            conn.disconnect()
                                        }
                                    }.getOrDefault("")
                                }
                                isLoadingSubUrl = false
                                val parsed = parseSubtitles(text)
                                if (parsed.isNotEmpty()) {
                                    externalSubtitles = parsed
                                    externalSubtitleName = url.substringAfterLast('/').substringBefore('?').ifBlank { "URL subtitle" }
                                    selectedSubtitleTrack = -2
                                    subtitleUrlInput = ""
                                    activeSheet = PlayerSheet.NONE
                                    trackSwitchFeedback = "Loaded ${parsed.size} subtitle cues"
                                } else {
                                    subtitleLoadError = "Could not parse .srt/.vtt cues from URL"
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

    // More options (Background Playback, Speed, Reset Pinch Zoom, External Player)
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
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                            val selected = abs(baseSpeed - spd) < 0.05f
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .clickable {
                                        baseSpeed = spd
                                        applySpeed(spd)
                                    }
                            ) {
                                Text(
                                    text = "${if (spd % 1f == 0f) spd.toInt() else spd}x",
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        }
                    }
                    if (abs(pinchZoom - 1f) > 0.02f) {
                        TextButton(
                            onClick = {
                                pinchZoom = 1f
                                activeSheet = PlayerSheet.NONE
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reset pinch zoom (${String.format("%.1f", pinchZoom)}x)")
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

@Composable
private fun WavySeekbar(
    progress: Float,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val trackColor = Color.White.copy(alpha = 0.28f)
    val transition = rememberInfiniteTransition(label = "wavy_seek")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    var barWidthPx by remember { mutableFloatStateOf(1f) }

    Canvas(
        modifier = modifier
            .onSizeChanged { barWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onSeek((offset.x / barWidthPx).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onSeek((change.position.x / barWidthPx).coerceIn(0f, 1f))
                }
            }
    ) {
        val cy = size.height / 2f
        val thumbX = (size.width * progress).coerceIn(0f, size.width)
        val strokeW = 3.5.dp.toPx()

        // Remaining flat track
        drawLine(
            color = trackColor,
            start = Offset(thumbX, cy),
            end = Offset(size.width, cy),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )

        // Played wavy track (animated Material 3 sine wave while playing, flat when paused)
        if (thumbX > 1f) {
            val amp = if (isPlaying) 3.2.dp.toPx() else 0f
            val wavelength = 28.dp.toPx()
            val path = Path().apply {
                moveTo(0f, cy)
                var x = 0f
                val step = 4f
                while (x <= thumbX) {
                    val y = cy + amp * sin(((x / wavelength) * 2f * PI - phase).toFloat())
                    lineTo(x, y)
                    x += step
                }
                lineTo(thumbX, cy)
            }
            drawPath(
                path = path,
                color = activeColor,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }

        // Thumb circle
        drawCircle(
            color = activeColor,
            radius = 7.dp.toPx(),
            center = Offset(thumbX, cy)
        )
    }
}

@Composable
private fun VerticalGestureHud(
    label: String,
    percent: Int,
    fraction: Float,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Black.copy(alpha = 0.72f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "$percent%",
                color = Color.White,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
            )
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(92.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.25f)),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(fraction.coerceIn(0f, 1f))
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun PlayerBottomChip(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.14f),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, fontSize = 11.sp),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
        )
    }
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

private fun parseSubtitles(raw: String): List<SubtitleCue> {
    val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
    val blocks = normalized.split(Regex("""\n\n+"""))
    val timeRegex = Regex("""(\d{1,2}:)?(\d{2}):(\d{2})[.,](\d{3})\s*-->\s*(\d{1,2}:)?(\d{2}):(\d{2})[.,](\d{3})""")
    return buildList {
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val timeIdx = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeIdx < 0) continue
            val m = timeRegex.find(lines[timeIdx]) ?: continue
            val startMs = toMs(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
            val endMs = toMs(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
            val text = lines.drop(timeIdx + 1).joinToString("\n")
                .replace(Regex("""<[^>]+>"""), "")
                .trim()
            if (text.isNotEmpty() && endMs > startMs) {
                add(SubtitleCue(startMs, endMs, text))
            }
        }
    }
}

private fun toMs(hRaw: String, mRaw: String, sRaw: String, msRaw: String): Long {
    val h = hRaw.removeSuffix(":").toLongOrNull() ?: 0L
    val m = mRaw.toLongOrNull() ?: 0L
    val s = sRaw.toLongOrNull() ?: 0L
    val ms = msRaw.toLongOrNull() ?: 0L
    return (h * 3600L + m * 60L + s) * 1000L + ms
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

private fun isSubtitleMime(mime: String?): Boolean {
    val m = mime?.lowercase().orEmpty()
    if (m.isBlank()) return false
    return m.startsWith("text/") ||
        m.contains("subrip") ||
        m.contains("ssa") ||
        m.contains("ass") ||
        m.contains("vtt") ||
        m.contains("cea-608") ||
        m.contains("cea-708") ||
        m.contains("dvb") ||
        m.contains("pgs") ||
        m.contains("tx3g") ||
        m.contains("ttml") ||
        m.contains("subtitle")
}

private fun discoverPlayerTracks(player: MediaPlayer): Pair<List<VideoTrackOption>, List<VideoTrackOption>> {
    val discoveredAudio = mutableListOf<VideoTrackOption>()
    val discoveredSubs = mutableListOf<VideoTrackOption>()
    runCatching {
        val tracks = player.trackInfo
        tracks.forEachIndexed { idx, info ->
            val lang = info.language.orEmpty().ifBlank { "und" }
            val mime = runCatching { info.format?.getString(MediaFormat.KEY_MIME) }.getOrNull()
            when {
                info.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO ||
                    mime?.startsWith("audio/", ignoreCase = true) == true -> {
                    discoveredAudio.add(
                        VideoTrackOption(
                            index = idx,
                            label = "Audio ${discoveredAudio.size + 1} (${lang.uppercase()})",
                            language = lang
                        )
                    )
                }
                info.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT ||
                    info.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE ||
                    isSubtitleMime(mime) -> {
                    val mimeTag = mime?.substringAfter('/')?.uppercase()?.takeIf { it.isNotBlank() }
                    val suffix = if (mimeTag != null) " • $mimeTag" else ""
                    discoveredSubs.add(
                        VideoTrackOption(
                            index = idx,
                            label = "Subtitle ${discoveredSubs.size + 1} (${lang.uppercase()})$suffix",
                            language = lang
                        )
                    )
                }
            }
        }
    }
    return discoveredAudio to discoveredSubs
}

private fun scanContainerSubtitleTracks(
    context: Context,
    url: String,
    headers: Map<String, String>
): List<String> {
    val extractor = MediaExtractor()
    return try {
        val uri = Uri.parse(url)
        val isHttp = url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
        if (isHttp && headers.isNotEmpty()) {
            extractor.setDataSource(context, uri, headers)
        } else {
            extractor.setDataSource(context, uri, null)
        }
        val results = mutableListOf<String>()
        for (i in 0 until extractor.trackCount) {
            val fmt = runCatching { extractor.getTrackFormat(i) }.getOrNull() ?: continue
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (isSubtitleMime(mime)) {
                val lang = runCatching { fmt.getString(MediaFormat.KEY_LANGUAGE) }.getOrNull().orEmpty().ifBlank { "und" }
                val codec = mime.substringAfter('/').uppercase()
                results.add("Subtitle ${results.size + 1} (${lang.uppercase()} • $codec)")
            }
        }
        results
    } catch (_: Throwable) {
        emptyList()
    } finally {
        runCatching { extractor.release() }
    }
}


