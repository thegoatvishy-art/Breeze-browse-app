package app.breeze.browser.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.breeze.browser.R
import app.breeze.browser.data.DownloadCategory
import app.breeze.browser.data.DownloadSettingsState
import app.breeze.browser.data.GrabberCategory
import app.breeze.browser.data.GrabberSortOrder
import app.breeze.browser.data.MediaItem
import app.breeze.browser.data.MediaPreviewLoader
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Rounded Media Grabber popup UI:
 * - Top row: Close (left) | "Media Grabber" | Settings gear (right -> jumps to Grabber settings)
 * - URL bar row: rounded Clipboard paste button | pill URL search bar | Search icon button
 * - Filter chips: All, Video, Audio, Images, File, Documents + "Sort by" control (Quality / Size)
 * - Item rows: colorful badge, name, size, extension suffix (.mkv, .mp3, .mp4, .m3u8, etc.)
 *   + 3-dot menu with EXACT 3 options: Stream (built-in player), Download (opens NewDownloadDialog), Play (external)
 */
@Composable
fun MediaGrabberSheet(
    items: List<MediaItem>,
    isScanning: Boolean,
    settings: DownloadSettingsState,
    initialUrl: String,
    requestHeaders: Map<String, String> = emptyMap(),
    profileId: String = "personal",
    isIncognito: Boolean = false,
    onDismiss: () -> Unit,
    onOpenGrabberSettings: () -> Unit,
    onScanUrl: (String) -> Unit,
    onStreamItem: (MediaItem) -> Unit,
    onDownloadItem: (MediaItem) -> Unit,
    onPlayExternalItem: (MediaItem) -> Unit
) {
    val context = LocalContext.current
    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var selectedCategory by remember { mutableStateOf(GrabberCategory.ALL) }
    var sortOrder by remember(settings.grabberSortOrder) { mutableStateOf(settings.grabberSortOrder) }
    var showSortMenu by remember { mutableStateOf(false) }

    val visibleCategories = remember(
        settings.grabberDisableImages,
        settings.grabberDisableAudio,
        settings.grabberDisableFiles,
        settings.grabberDisableDocuments
    ) {
        GrabberCategory.entries.filter { cat ->
            when (cat) {
                GrabberCategory.IMAGES -> !settings.grabberDisableImages
                GrabberCategory.AUDIO -> !settings.grabberDisableAudio
                GrabberCategory.FILE -> !settings.grabberDisableFiles
                GrabberCategory.DOCUMENTS -> !settings.grabberDisableDocuments && !settings.grabberDisableFiles
                else -> true
            }
        }
    }

    if (selectedCategory !in visibleCategories) {
        selectedCategory = GrabberCategory.ALL
    }

    val visibleItems = remember(items, selectedCategory, sortOrder) {
        val filtered = if (selectedCategory == GrabberCategory.ALL) {
            items
        } else {
            items.filter { it.category == selectedCategory }
        }
        when (sortOrder) {
            GrabberSortOrder.QUALITY -> filtered.sortedByDescending { it.qualityRank }
            GrabberSortOrder.SIZE -> filtered.sortedByDescending { it.sizeBytes }
        }
    }

    fun pasteClipboardAndKeep() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val pasted = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        if (pasted.isNotEmpty()) {
            urlInput = pasted
        }
    }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val animProgress = remember { Animatable(0f) }
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.84f,
                stiffness = Spring.StiffnessMedium
            )
        )
    }

    fun dismissAnimated(after: () -> Unit = onDismiss) {
        if (isDismissing) return
        isDismissing = true
        scope.launch {
            animProgress.animateTo(0f, tween(durationMillis = 160, easing = FastOutSlowInEasing))
            after()
        }
    }

    Dialog(
        onDismissRequest = { dismissAnimated(onDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val travelPx = with(density) { 18.dp.toPx() }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.systemBars
                        .union(WindowInsets.displayCutout)
                        .union(WindowInsets.ime)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            val isDesktop = maxWidth >= 600.dp && maxHeight >= 500.dp
            val isLandscape = maxWidth > maxHeight && !isDesktop
            val maxDialogWidth = if (isLandscape) 380.dp else 440.dp
            val maxDialogHeight = when {
                isDesktop -> (maxHeight - 32.dp).coerceIn(280.dp, 640.dp)
                isLandscape -> (maxHeight - 16.dp).coerceIn(220.dp, 440.dp)
                else -> (maxHeight - 24.dp).coerceIn(240.dp, 640.dp)
            }
        Surface(
            shape = RoundedCornerShape(if (isLandscape) 22.dp else 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .widthIn(max = maxDialogWidth)
                .fillMaxWidth()
                .heightIn(max = maxDialogHeight)
                .graphicsLayer {
                    val p = animProgress.value
                    val s = 0.90f + (0.10f * p)
                    scaleX = s
                    scaleY = s
                    alpha = p.coerceIn(0f, 1f)
                    translationY = (1f - p) * travelPx
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Top row: Close (left) | Title | Settings (right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { dismissAnimated(onDismiss) },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close grabber",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Media Grabber",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "${visibleItems.size} item${if (visibleItems.size == 1) "" else "s"} detected",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onOpenGrabberSettings,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Grabber settings",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // URL paste & scan row: Clipboard icon | pill URL search bar | Search icon
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable { pasteClipboardAndKeep() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = "Paste URL from clipboard",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Search
                                ),
                                keyboardActions = KeyboardActions(
                                    onSearch = { if (urlInput.isNotBlank()) onScanUrl(urlInput.trim()) }
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    if (urlInput.isEmpty()) {
                                        Text(
                                            text = "Paste website URL to scan...",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    inner()
                                }
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable { if (urlInput.isNotBlank()) onScanUrl(urlInput.trim()) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Scan URL",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Category filter chips + Sort by control on the right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(end = 4.dp)
                    ) {
                        items(visibleCategories) { cat ->
                            val selected = cat == selectedCategory
                            val count = if (cat == GrabberCategory.ALL) items.size else items.count { it.category == cat }
                            FilterChip(
                                selected = selected,
                                onClick = { selectedCategory = cat },
                                label = { Text("${cat.label} ($count)", maxLines = 1) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }

                    Box {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showSortMenu = true }
                        ) {
                            Text(
                                text = "Sort: ${sortOrder.label}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                maxLines = 1
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            GrabberSortOrder.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text("Sort by ${opt.label}") },
                                    onClick = {
                                        sortOrder = opt
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Grabbed media items list
                if (isScanning && visibleItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (visibleItems.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No matching media detected. Open a webpage with media or paste a URL above and tap Search.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isLandscape) {
                                    Modifier.weight(1f, fill = false).heightIn(max = 180.dp)
                                } else {
                                    Modifier.heightIn(max = 360.dp)
                                }
                            )
                    ) {
                        items(visibleItems, key = { it.url }) { media ->
                            GrabberItemRow(
                                item = media,
                                requestHeaders = requestHeaders,
                                onStream = { onStreamItem(media) },
                                onDownload = { onDownloadItem(media) },
                                onPlayExternal = { onPlayExternalItem(media) },
                                profileId = profileId,
                                isIncognito = isIncognito
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun GrabberItemRow(
    item: MediaItem,
    requestHeaders: Map<String, String>,
    onStream: () -> Unit,
    onDownload: () -> Unit,
    onPlayExternal: () -> Unit,
    profileId: String = "personal",
    isIncognito: Boolean = false
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val catColor = when (item.category) {
        GrabberCategory.VIDEO -> Color(DownloadCategory.VIDEO.accentHex)
        GrabberCategory.AUDIO -> Color(DownloadCategory.AUDIO.accentHex)
        GrabberCategory.IMAGES -> Color(DownloadCategory.IMAGE.accentHex)
        GrabberCategory.DOCUMENTS -> Color(DownloadCategory.DOC.accentHex)
        else -> Color(DownloadCategory.ARCHIVE.accentHex)
    }
    val extText = item.extension.ifBlank {
        when (item.category) {
            GrabberCategory.IMAGES -> "img"
            GrabberCategory.VIDEO -> "video"
            GrabberCategory.AUDIO -> "audio"
            GrabberCategory.DOCUMENTS -> "doc"
            else -> ".file"
        }
    }
    val sizeText = if (item.sizeBytes > 0L) formatGrabberSize(item.sizeBytes) else "Size unknown"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onDownload)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isImagePreview = MediaPreviewLoader.isRasterImageMedia(item)
            val previewBitmap by produceState<Bitmap?>(
                initialValue = if (isImagePreview) MediaPreviewLoader.getCached(item.url, profileId, isIncognito) else null,
                item.url,
                isImagePreview,
                requestHeaders,
                profileId,
                isIncognito
            ) {
                if (!isImagePreview) {
                    value = null
                    return@produceState
                }
                val cached = MediaPreviewLoader.getCached(item.url, profileId, isIncognito)
                if (cached != null) {
                    value = cached
                    return@produceState
                }
                value = MediaPreviewLoader.loadPreview(item.url, requestHeaders, profileId, isIncognito)
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(catColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (isImagePreview && bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (item.category == GrabberCategory.IMAGES && item.extension.isBlank()) {
                    Icon(
                        imageVector = BreezeIcons.ImageFile,
                        contentDescription = item.label,
                        tint = catColor,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Text(
                        text = extText.removePrefix(".").uppercase(Locale.ROOT).take(4),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        color = catColor,
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$sizeText · $extText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Compact 3-dot menu with EXACT 3 options: Stream, Download, Play
            Box {
                IconButton(
                    onClick = { menuExpanded = true }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Media options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    DropdownMenuItem(
                        text = { Text("Stream") },
                        leadingIcon = {
                            Icon(
                                imageVector = BreezeIcons.Play,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onStream()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Download") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_download),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDownload()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Play") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_open_in_new),
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onPlayExternal()
                        }
                    )
                }
            }
        }
    }
}

private fun formatGrabberSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown"
    val mb = bytes / (1024.0 * 1024.0)
    return when {
        mb >= 1024.0 -> String.format(Locale.US, "%.2f GB", mb / 1024.0)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> "${maxOf(1L, bytes / 1024L)} KB"
    }
}
