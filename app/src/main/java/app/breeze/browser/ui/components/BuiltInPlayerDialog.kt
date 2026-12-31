package app.breeze.browser.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Lightweight built-in native VideoView/MediaPlayer stream player.
 * Zero ExoPlayer or third-party media library dependencies.
 */
@Composable
fun BuiltInPlayerDialog(
    title: String,
    url: String,
    autoPlay: Boolean = true,
    looping: Boolean = false,
    mutedByDefault: Boolean = false,
    showControls: Boolean = true,
    playbackSpeed: Float = 1.0f,
    keepScreenOn: Boolean = true,
    onDismiss: () -> Unit
) {
    var buffering by remember { mutableStateOf(true) }
    var isPrepared by remember { mutableStateOf(false) }
    var isStarted by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.systemBars.union(WindowInsets.displayCutout)
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxPlayerWidth = if (maxWidth >= 600.dp) 720.dp else 560.dp
            val maxPlayerHeight = (maxHeight - 16.dp).coerceAtLeast(220.dp)
            val videoHeight = (maxPlayerHeight - 72.dp).coerceIn(160.dp, 400.dp)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Black,
                modifier = Modifier
                    .widthIn(max = maxPlayerWidth)
                    .fillMaxWidth()
                    .heightIn(max = maxPlayerHeight)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = title.ifBlank { "Stream" },
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close player",
                                tint = Color.White
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(videoHeight)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                videoViewRef = this
                                this.keepScreenOn = keepScreenOn
                                if (showControls) {
                                    val controller = MediaController(ctx)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                }
                                setOnPreparedListener { mp ->
                                    buffering = false
                                    isPrepared = true
                                    mp.isLooping = looping
                                    val vol = if (mutedByDefault) 0f else 1f
                                    mp.setVolume(vol, vol)
                                    try {
                                        val clampedSpeed = playbackSpeed.coerceIn(0.5f, 2.5f)
                                        if (clampedSpeed != 1.0f) {
                                            mp.playbackParams = mp.playbackParams.setSpeed(clampedSpeed)
                                        }
                                    } catch (_: Exception) {
                                        // Some streams/devices reject dynamic playbackParams.
                                    }
                                    if (autoPlay) {
                                        mp.start()
                                        isStarted = true
                                    }
                                }
                                setOnErrorListener { _, _, _ ->
                                    buffering = false
                                    errorText = "Unable to stream this format in built-in player. Try Play (external)."
                                    true
                                }
                                setVideoURI(Uri.parse(url))
                            }
                        },
                        update = { view ->
                            view.keepScreenOn = keepScreenOn
                        },
                        onRelease = { view ->
                            videoViewRef = null
                            runCatching { view.setOnPreparedListener(null) }
                            runCatching { view.setOnErrorListener(null) }
                            runCatching { view.setOnCompletionListener(null) }
                            runCatching { view.stopPlayback() }
                            app.breeze.browser.data.CrashDiagnosticsLogger.logPlayerEvent("dialog_release")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                    )

                    if (buffering && errorText == null) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    } else if (isPrepared && !isStarted && errorText == null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                            onClick = {
                                videoViewRef?.start()
                                isStarted = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play video",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .padding(14.dp)
                                    .size(32.dp)
                            )
                        }
                    }

                    errorText?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
        }
    }
}

/**
 * Compact rounded popup opened from the Home Page "Video Player" shortcut.
 * Close button on the left, Settings icon on the right (opens Settings > General > Video Player Settings).
 */
@Composable
fun VideoPlayerLauncherDialog(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayUrl: (title: String, url: String) -> Unit
) {
    val context = LocalContext.current
    var urlInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val localVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val displayName = resolveVideoDisplayName(context, uri)
            app.breeze.browser.data.CrashDiagnosticsLogger.logPlayerEvent(
                "launcher_local_picked",
                "scheme=${uri.scheme.orEmpty()} name=${displayName.take(40)}"
            )
            onPlayUrl(displayName, uri.toString())
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.systemBars.union(WindowInsets.displayCutout)
                ),
            contentAlignment = Alignment.Center
        ) {
            val maxLauncherWidth = if (maxWidth >= 600.dp && maxHeight >= 500.dp) 400.dp else 380.dp
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .widthIn(max = maxLauncherWidth)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .heightIn(max = (maxHeight - 24.dp).coerceAtLeast(220.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header: Close on LEFT, Settings icon on RIGHT
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Video Player",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Video player settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = {
                            urlInput = it
                            validationError = null
                        },
                        label = { Text("Stream or video URL") },
                        placeholder = { Text("https://example.com/video.mp4") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        isError = validationError != null,
                        supportingText = validationError?.let { err -> { Text(err) } },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                if (clip.isNotBlank()) {
                                    urlInput = clip
                                    validationError = null
                                }
                            }
                        ) {
                            Text("Paste URL")
                        }
                        Button(
                            shape = CircleShape,
                            onClick = {
                                val trimmed = urlInput.trim()
                                if (trimmed.isBlank()) {
                                    validationError = "Enter a video URL"
                                } else {
                                    val normalized = if (
                                        trimmed.startsWith("http://", true) ||
                                        trimmed.startsWith("https://", true) ||
                                        trimmed.startsWith("content://", true) ||
                                        trimmed.startsWith("file://", true)
                                    ) trimmed else "https://$trimmed"
                                    val parsed = Uri.parse(normalized)
                                    val title = parsed.lastPathSegment
                                        ?.takeIf { it.isNotBlank() }
                                        ?: "Video stream"
                                    app.breeze.browser.data.CrashDiagnosticsLogger.logPlayerEvent(
                                        "launcher_url_submit",
                                        "scheme=${parsed.scheme.orEmpty()} host=${parsed.host.orEmpty()}"
                                    )
                                    onPlayUrl(title, normalized)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Play",
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                localVideoPicker.launch(arrayOf("video/*", "application/x-matroska", "video/x-matroska"))
                            }.onFailure { err ->
                                validationError = "Couldn't open file picker"
                                app.breeze.browser.data.CrashDiagnosticsLogger.logError(
                                    "VideoPlayer",
                                    "Local video picker failed",
                                    err
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = BreezeIcons.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Play Video From Local")
                    }
                }
            }
        }
    }
}

private fun resolveVideoDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        val name = cursor.getString(nameIdx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
    }
    return uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: "Local video"
}
