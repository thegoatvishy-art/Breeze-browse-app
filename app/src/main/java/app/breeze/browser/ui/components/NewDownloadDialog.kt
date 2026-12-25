package app.breeze.browser.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.breeze.browser.R
import app.breeze.browser.browser.MultiPartDownloader
import app.breeze.browser.data.DownloadSettingsState
import app.breeze.browser.data.NewDownloadDraft
import kotlinx.coroutines.launch
import java.util.Locale

private val QUICK_PATHS = listOf(
    "/storage/emulated/0/Download/Breeze",
    "/storage/emulated/0/Download/Videos",
    "/storage/emulated/0/Movies/Breeze",
    "/storage/emulated/0/Download"
)

private val PARTS_OPTIONS = listOf(1, 2, 4, 8, 16, 32)
private val RETRY_OPTIONS = listOf(0, 1, 3, 5, 10)
private val SPEED_OPTIONS = listOf(0, 512, 1024, 2048, 5120, 10240) // KB/s (0 = Max)

/**
 * Round-and-pill New Download popup window faithfully matching the reference design
 * while strictly adapting to Breeze Browser's Material 3 / Material You / AMOLED / White themes.
 */
@Composable
fun NewDownloadDialog(
    defaults: DownloadSettingsState,
    draft: NewDownloadDraft? = null,
    onDismiss: () -> Unit,
    onPlayOnline: (url: String, title: String) -> Unit,
    onSubmit: (
        url: String,
        fileName: String,
        fileExt: String,
        mimeType: String,
        estBytes: Long,
        storagePath: String,
        parts: Int,
        retryLimit: Int,
        speedLimitKBps: Int,
        scheduleHHMM: String?,
        startImmediately: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var url by remember(draft) { mutableStateOf(draft?.url.orEmpty()) }
    var fileName by remember(draft) { mutableStateOf(draft?.fileName.orEmpty()) }
    var fileExt by remember(draft) {
        mutableStateOf(
            draft?.fileExt?.removePrefix(".")?.uppercase(Locale.ROOT)
                ?: MultiPartDownloader.extractExt(draft?.fileName.orEmpty())
        )
    }
    var mimeType by remember(draft) { mutableStateOf(draft?.mimeType.orEmpty()) }
    var estBytes by remember(draft) { mutableLongStateOf(draft?.estBytes ?: 0L) }
    var storagePath by remember { mutableStateOf(defaults.downloadPath.ifBlank { QUICK_PATHS.first() }) }
    var parts by remember { mutableIntStateOf(defaults.parallelParts.coerceIn(1, 32)) }
    var retryLimit by remember { mutableIntStateOf(defaults.retryCount.coerceIn(0, 20)) }
    var speedLimitKBps by remember { mutableIntStateOf(defaults.speedLimitKBps.coerceAtLeast(0)) }
    var timerHHMM by remember { mutableStateOf(defaults.defaultScheduleHHMM.ifBlank { "02:00" }) }

    var isFetching by remember { mutableStateOf(false) }
    var isFetched by remember(draft) { mutableStateOf(!draft?.url.isNullOrBlank()) }
    var statusBadge by remember(draft) {
        mutableStateOf(
            when {
                draft?.url.isNullOrBlank() -> "No link"
                else -> "Ready"
            }
        )
    }

    var showClockPicker by remember { mutableStateOf(false) }
    var showPathMenu by remember { mutableStateOf(false) }
    var showPartsMenu by remember { mutableStateOf(false) }
    var showRetryMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }

    fun pasteFromClipboard() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) {
            url = text
            isFetched = false
            statusBadge = "Link ready"
            val ext = MultiPartDownloader.extractExt(text)
            if (ext.isNotBlank()) fileExt = ext
            if (fileName.isBlank()) {
                val g = MultiPartDownloader.guessFileName(text, null, "")
                if (g != "download") fileName = g
            }
        }
    }

    fun performFetch() {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            pasteFromClipboard()
            return
        }
        isFetching = true
        statusBadge = "Fetching..."
        scope.launch {
            val res = MultiPartDownloader.probeLink(
                rawUrl = trimmed,
                userAgent = draft?.userAgent,
                referer = draft?.referer
            )
            isFetching = false
            isFetched = true
            if (res.fileName.isNotBlank() && fileName.isBlank()) {
                fileName = res.fileName
            } else if (res.ok && res.fileName.isNotBlank()) {
                fileName = res.fileName
            }
            if (res.extension.isNotBlank()) fileExt = res.extension
            if (res.mimeType.isNotBlank()) mimeType = res.mimeType
            if (res.contentLength > 0L) estBytes = res.contentLength
            statusBadge = when {
                !res.ok -> res.error.ifBlank { "Check URL" }
                res.supportsRange -> "Range OK"
                else -> "Ready"
            }
        }
    }

    LaunchedEffect(url) {
        if (url.isBlank()) {
            statusBadge = "No link"
            isFetched = false
        }
    }

    val estSizeLabel = if (estBytes > 0L) formatEstSize(estBytes) else "—"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header row: circular icon badge + title + Est. size + status pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_open_in_new),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "New Download",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Est. size: $estSizeLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = statusBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (statusBadge == "Range OK" || statusBadge == "Ready") {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            maxLines = 1
                        )
                    }
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )

                // DOWNLOAD LINK
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    UpperLabel("DOWNLOAD LINK")
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                    .clickable { pasteFromClipboard() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_copy),
                                    contentDescription = "Paste from clipboard",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            BasicTextField(
                                value = url,
                                onValueChange = { url = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    if (url.isEmpty()) {
                                        Text(
                                            text = "Paste link or tap Fetch...",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    inner()
                                }
                            )
                        }
                    }
                }

                // FILE NAME | TYPE row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        UpperLabel("FILE NAME")
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                BasicTextField(
                                    value = fileName,
                                    onValueChange = { fileName = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                    decorationBox = { inner ->
                                        if (fileName.isEmpty()) {
                                            Text(
                                                text = "Auto-filled on fetch",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        inner()
                                    }
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.width(114.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        UpperLabel("TYPE")
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "EXT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                                ) {
                                    Text(
                                        text = fileExt.ifBlank { "—" },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // STORAGE PATH
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    UpperLabel("STORAGE PATH")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                BasicTextField(
                                    value = storagePath,
                                    onValueChange = { storagePath = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.sp
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Box {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                    .clickable { showPathMenu = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = BreezeIcons.Folder,
                                    contentDescription = "Select folder",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showPathMenu,
                                onDismissRequest = { showPathMenu = false },
                                shape = RoundedCornerShape(18.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                QUICK_PATHS.forEach { path ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = path,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        onClick = {
                                            storagePath = path
                                            showPathMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 2x2 Pill Parameter Grid: PARTS | RETRY / SPEED | TIMER
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ParamPill(
                            label = "PARTS",
                            value = "$parts",
                            showChevron = true,
                            onClick = { showPartsMenu = true }
                        )
                        DropdownMenu(
                            expanded = showPartsMenu,
                            onDismissRequest = { showPartsMenu = false },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            PARTS_OPTIONS.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("$p parallel part${if (p == 1) "" else "s"}") },
                                    onClick = {
                                        parts = p
                                        showPartsMenu = false
                                    }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        ParamPill(
                            label = "RETRY",
                            value = if (retryLimit == 0) "∞" else "${retryLimit}x",
                            showChevron = true,
                            onClick = { showRetryMenu = true }
                        )
                        DropdownMenu(
                            expanded = showRetryMenu,
                            onDismissRequest = { showRetryMenu = false },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            RETRY_OPTIONS.forEach { r ->
                                DropdownMenuItem(
                                    text = { Text(if (r == 0) "Unlimited (0)" else "${r}x retries") },
                                    onClick = {
                                        retryLimit = r
                                        showRetryMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ParamPill(
                            label = "SPEED",
                            value = speedLabel(speedLimitKBps),
                            showChevron = true,
                            onClick = { showSpeedMenu = true }
                        )
                        DropdownMenu(
                            expanded = showSpeedMenu,
                            onDismissRequest = { showSpeedMenu = false },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            SPEED_OPTIONS.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(speedLabel(s)) },
                                    onClick = {
                                        speedLimitKBps = s
                                        showSpeedMenu = false
                                    }
                                )
                            }
                        }
                    }

                    ParamPill(
                        label = "TIMER",
                        value = formatTime12h(timerHHMM),
                        highlightedValue = true,
                        showChevron = false,
                        onClick = { showClockPicker = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )

                // Action Row 1: Schedule | Play Online
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            val trimmed = url.trim()
                            if (trimmed.isNotEmpty()) {
                                val finalName = fileName.trim().ifBlank {
                                    MultiPartDownloader.guessFileName(trimmed, null, mimeType)
                                }
                                onSubmit(
                                    trimmed,
                                    finalName,
                                    fileExt,
                                    mimeType,
                                    estBytes,
                                    storagePath,
                                    parts,
                                    retryLimit,
                                    speedLimitKBps,
                                    timerHHMM,
                                    false
                                )
                            } else {
                                showClockPicker = true
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = BreezeIcons.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Schedule", maxLines = 1)
                    }

                    FilledTonalButton(
                        onClick = {
                            val trimmed = url.trim()
                            if (trimmed.isNotEmpty()) {
                                onPlayOnline(trimmed, fileName.ifBlank { "Stream" })
                            }
                        },
                        enabled = url.isNotBlank(),
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = BreezeIcons.Play,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play Online", maxLines = 1)
                    }
                }

                // Action Row 2: Cancel | Add | Fetch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text("Cancel", maxLines = 1)
                    }

                    FilledTonalButton(
                        onClick = {
                            val trimmed = url.trim()
                            if (trimmed.isNotEmpty()) {
                                val finalName = fileName.trim().ifBlank {
                                    MultiPartDownloader.guessFileName(trimmed, null, mimeType)
                                }
                                onSubmit(
                                    trimmed,
                                    finalName,
                                    fileExt,
                                    mimeType,
                                    estBytes,
                                    storagePath,
                                    parts,
                                    retryLimit,
                                    speedLimitKBps,
                                    null,
                                    true
                                )
                            }
                        },
                        enabled = url.isNotBlank(),
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text("Add", maxLines = 1)
                    }

                    Button(
                        onClick = {
                            if (isFetched && url.isNotBlank()) {
                                val trimmed = url.trim()
                                val finalName = fileName.trim().ifBlank {
                                    MultiPartDownloader.guessFileName(trimmed, null, mimeType)
                                }
                                onSubmit(
                                    trimmed,
                                    finalName,
                                    fileExt,
                                    mimeType,
                                    estBytes,
                                    storagePath,
                                    parts,
                                    retryLimit,
                                    speedLimitKBps,
                                    null,
                                    true
                                )
                            } else {
                                performFetch()
                            }
                        },
                        enabled = !isFetching,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1.15f)
                            .height(44.dp)
                    ) {
                        Text(
                            text = when {
                                isFetching -> "..."
                                isFetched && url.isNotBlank() -> "Start"
                                else -> "Fetch"
                            },
                            maxLines = 1,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showClockPicker) {
        AnalogClockTimeDialog(
            initialHHMM = timerHHMM,
            title = "Schedule download time",
            onDismiss = { showClockPicker = false },
            onConfirm = { hhmm ->
                timerHHMM = hhmm
                showClockPicker = false
            }
        )
    }
}

@Composable
private fun UpperLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp)
    )
}

@Composable
private fun ParamPill(
    label: String,
    value: String,
    showChevron: Boolean,
    onClick: () -> Unit,
    highlightedValue: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (highlightedValue) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = value,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            maxLines = 1
                        )
                    }
                } else {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
                if (showChevron) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

private fun speedLabel(kbps: Int): String = when {
    kbps <= 0 -> "Max"
    kbps >= 1024 -> "${kbps / 1024} MB/s"
    else -> "$kbps KB/s"
}

private fun formatEstSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val mb = bytes / (1024.0 * 1024.0)
    return when {
        mb >= 1024.0 -> String.format(Locale.US, "%.2f GB", mb / 1024.0)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> "${maxOf(1L, bytes / 1024L)} KB"
    }
}
