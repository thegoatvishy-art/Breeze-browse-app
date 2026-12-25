package app.breeze.browser.ui.components

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioAttributes
import android.media.AudioManager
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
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
import app.breeze.browser.data.VideoPlaybackSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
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
    NONE, QUALITY, AUDIO, SUBTITLE, ZOOM, OPTIONS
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
            runCatching { mp.setDisplay(null) }
            runCatching { mp.stop() }
            runCatching { mp.reset() }
            runCatching { mp.release() }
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

    fun preparePlayer(holder: SurfaceHolder, targetUrl: String, seekToMs: Long) {
        releasePlayer()
        isBuffering = true
        isPrepared = false
        errorMessage = null
        audioTracks = emptyList()
        subtitleTracks = emptyList()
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
                if ((targetUrl.startsWith("http://", true) || targetUrl.startsWith("https://", true)) &&
                    session.headers.isNotEmpty()
                ) {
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
                            true
                        }
                        else -> false
                    }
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
                    isPrepared = true
                    preparedOnce = true
                    autoRetryUsed = false
                    isBuffering = false
                    durationMs = player.duration.toLong().coerceAtLeast(durationMs).coerceAtLeast(0L)
                    if (player.videoWidth > 0 && player.videoHeight > 0) {
                        videoWidth = player.videoWidth
                        videoHeight = player.videoHeight
                    }
                    // Discover embedded audio and subtitle tracks
                    val discoveredAudio = mutableListOf<VideoTrackOption>()
                    val discoveredSubs = mutableListOf<VideoTrackOption>()
                    runCatching {
                        val tracks = player.trackInfo
                        tracks.forEachIndexed { idx, info ->
                            val lang = info.language.orEmpty().ifBlank { "und" }
                            when (info.trackType) {
                                MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO -> {
                                    discoveredAudio.add(
                                        VideoTrackOption(
                                            index = idx,
                                            label = "Audio ${discoveredAudio.size + 1} (${lang.uppercase()})",
                                            language = lang
                                        )
                                    )
                                }
                                MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT,
                                MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE -> {
                                    discoveredSubs.add(
                                        VideoTrackOption(
                                            index = idx,
                                            label = "Subtitle ${discoveredSubs.size + 1} (${lang.uppercase()})",
                                            language = lang
                                        )
                                    )
                                }
                            }
                        }
                    }
                    audioTracks = discoveredAudio
                    subtitleTracks = discoveredSubs
                    if (discoveredAudio.isNotEmpty()) selectedAudioTrack = discoveredAudio.first().index

                    if (seekToMs > 0L) {
                        runCatching { player.seekTo(seekToMs, MediaPlayer.SEEK_CLOSEST_SYNC) }
                            .onFailure { runCatching { player.seekTo(seekToMs.toInt()) } }
                        currentPosMs = seekToMs
                    }
                    if (autoPlay) {
                        runCatching { player.start() }
                        isPlaying = true
                    }
                    if (abs(baseSpeed - 1.0f) > 0.05f) {
                        applySpeed(baseSpeed)
                    }
                }
                prepareAsync()
            }
        } catch (_: Exception) {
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
        runCatching { mp.seekTo(next.toInt()) }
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

    val activeSubtitleText = remember(currentPosMs, externalSubtitles, selectedSubtitleTrack) {
        if (selectedSubtitleTrack == -2 && externalSubtitles.isNotEmpty()) {
            externalSubtitles.firstOrNull { currentPosMs in it.startMs..it.endMs }?.text
        } else null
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
                                    pinchZoom = (pinchZoom * zoomChange).coerceIn(1f, 3f)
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
                    detectVerticalDragGestures(
                        onDragStart = { start -> dragStartX = start.x },
                        onVerticalDrag = { _, dragAmount ->
                            val delta = -dragAmount / containerHeightPx.toFloat().coerceAtLeast(1f) * 1.4f
                            if (dragStartX < containerWidthPx / 2f) {
                                val next = (currentBrightness + delta).coerceIn(0.02f, 1f)
                                currentBrightness = next
                                activity?.window?.let { w ->
                                    w.attributes = w.attributes.apply { screenBrightness = next }
                                }
                                brightnessHud = next
                            } else {
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
                                val nextVol = (curVol + delta).coerceIn(0f, 1f)
                                audioManager.setStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                    (nextVol * maxVol).toInt().coerceIn(0, maxVol),
                                    0
                                )
                                volumeHud = nextVol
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

        // Brightness HUD (left)
        brightnessHud?.let { level ->
            VerticalGestureHud(
                label = "Brightness",
                percent = (level * 100).toInt(),
                fraction = level,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 28.dp)
            )
        }

        // Volume HUD (right)
        volumeHud?.let { level ->
            VerticalGestureHud(
                label = "Volume",
                percent = (level * 100).toInt(),
                fraction = level,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 28.dp)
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
                // Top bar: Back, Title, Quality badge, PiP, Rotate, More Options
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
                    if (verifiedQualities.size > 1) {
                        val activeQualityLabel = verifiedQualities.firstOrNull { it.url == activeUrl }?.label ?: "Auto"
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { activeSheet = PlayerSheet.QUALITY }
                        ) {
                            Text(
                                text = activeQualityLabel,
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    IconButton(onClick = { activeSheet = PlayerSheet.OPTIONS }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Player options", tint = Color.White)
                    }
                }

                // Center controls: -10s | Play/Pause | +10s (hidden when error card is visible to prevent overlap)
                if (errorMessage == null) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(28.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.42f),
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .clickable { seekBy(-10_000L) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("-10", color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(66.dp)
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
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.42f),
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .clickable { seekBy(10_000L) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("+10", color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }

                // Bottom area: Wavy Seekbar + times + quick action chips (Lock, Audio, Sub, Quality, Zoom, PiP, Rotate)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                    runCatching { mediaPlayerRef?.seekTo(target.toInt()) }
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerBottomChip(label = "Lock", onClick = { isLocked = true })
                        PlayerBottomChip(label = "Audio", onClick = { activeSheet = PlayerSheet.AUDIO })
                        PlayerBottomChip(label = "Sub", onClick = { activeSheet = PlayerSheet.SUBTITLE })
                        PlayerBottomChip(label = "Quality", onClick = { activeSheet = PlayerSheet.QUALITY })
                        PlayerBottomChip(label = zoomMode.label, onClick = { activeSheet = PlayerSheet.ZOOM })
                        PlayerBottomChip(label = "PiP", onClick = { enterPip() })
                        PlayerBottomChip(label = if (isLandscapeLocked) "Port" else "Land", onClick = { toggleOrientation() })
                    }
                }
            }
        }
    }

    // Quality picker (verified variants only)
    if (activeSheet == PlayerSheet.QUALITY) {
        AlertDialog(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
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
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Audio Track") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (audioTracks.isEmpty()) {
                        Text(
                            "No alternate audio tracks detected in this stream.",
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
                                        runCatching { mediaPlayerRef?.selectTrack(track.index) }
                                        selectedAudioTrack = track.index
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
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Subtitles") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selectedSubtitleTrack == -1) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (selectedSubtitleTrack >= 0) runCatching { mediaPlayerRef?.deselectTrack(selectedSubtitleTrack) }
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
                    externalSubtitleName?.let { name ->
                        val selected = selectedSubtitleTrack == -2
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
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
                    TextButton(
                        onClick = {
                            subtitlePicker.launch(arrayOf("text/*", "application/x-subrip", "*/*"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Load .srt / .vtt file")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeSheet = PlayerSheet.NONE }) { Text("Close") } }
        )
    }

    // Zoom mode picker
    if (activeSheet == PlayerSheet.ZOOM) {
        AlertDialog(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Zoom & Aspect Ratio") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoZoomMode.entries.forEach { mode ->
                        val selected = zoomMode == mode
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    zoomMode = mode
                                    pinchZoom = 1f
                                    activeSheet = PlayerSheet.NONE
                                }
                        ) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(mode.label, modifier = Modifier.weight(1f))
                                if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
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
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Player Options") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    if (pinchZoom > 1.01f) {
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
