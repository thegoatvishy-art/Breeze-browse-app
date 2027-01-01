package app.breeze.browser.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.breeze.browser.R
import app.breeze.browser.browser.MultiPartDownloader
import app.breeze.browser.data.CrashDiagnosticsLogger
import app.breeze.browser.data.DownloadSettingsState
import app.breeze.browser.data.NewDownloadDraft
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private val QUICK_PATHS = listOf(
    "/storage/emulated/0/Download",
    "/storage/emulated/0/Download/Breeze",
    "/storage/emulated/0/Download/Videos",
    "/storage/emulated/0/Movies/Breeze"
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
    val animProgress = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.84f,
                stiffness = Spring.StiffnessMedium
            )
        )
    }

    fun dismissAnimated() {
        if (isClosing) return
        isClosing = true
        scope.launch {
            animProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
            )
            onDismiss()
        }
    }

    val initialNameSplit = remember(draft) {
        MultiPartDownloader.splitFileNameAndExt(
            rawName = draft?.fileName.orEmpty(),
            url = draft?.url.orEmpty(),
            mimeType = draft?.mimeType.orEmpty()
        )
    }
    val initialExplicitUrlExt = remember(draft) {
        MultiPartDownloader.extractExt(draft?.url.orEmpty())
    }
    var url by remember(draft) { mutableStateOf(draft?.url.orEmpty()) }
    var fileName by remember(draft) {
        val base = initialNameSplit.first
        mutableStateOf(
            if (base.equals("downloadfile", true)) "download" else base
        )
    }
    var fileExt by remember(draft) {
        val rawExt = draft?.fileExt?.removePrefix(".")?.trim()?.lowercase(Locale.ROOT)
            ?.ifBlank { initialNameSplit.second }
            ?: initialNameSplit.second
        val cleaned = if (
            MultiPartDownloader.isAmbiguousExtension(rawExt) &&
            initialExplicitUrlExt.isNotBlank() &&
            !MultiPartDownloader.isAmbiguousExtension(initialExplicitUrlExt)
        ) {
            initialExplicitUrlExt
        } else if (rawExt == "bin" && initialExplicitUrlExt != "bin") {
            ""
        } else {
            rawExt
        }
        mutableStateOf(cleaned)
    }
    var mimeType by remember(draft) { mutableStateOf(draft?.mimeType.orEmpty()) }
    var estBytes by remember(draft) { mutableLongStateOf(draft?.estBytes ?: 0L) }
    var userEditedName by remember(draft) { mutableStateOf(false) }
    var userEditedExt by remember(draft) { mutableStateOf(false) }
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

    var isLaunchingFolderPicker by remember { mutableStateOf(false) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        isLaunchingFolderPicker = false
        if (treeUri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }.onFailure { err ->
                CrashDiagnosticsLogger.logError("DownloadStorage", "takePersistableUriPermission failed for $treeUri", err)
            }
            val resolved = runCatching { resolveTreeUriToPath(treeUri) }
                .onFailure { err ->
                    CrashDiagnosticsLogger.logError("DownloadStorage", "resolveTreeUriToPath failed for $treeUri", err)
                }
                .getOrNull()
            if (!resolved.isNullOrBlank()) {
                storagePath = resolved
            } else {
                showPathMenu = true
            }
        }
    }

    fun launchFolderPicker() {
        if (isLaunchingFolderPicker) return
        val hostActivity = ProfileAuthHelper.findActivity(context)
        if (hostActivity == null || hostActivity.isFinishing || hostActivity.isDestroyed) {
            CrashDiagnosticsLogger.logError("DownloadStorage", "Folder picker skipped: host Activity unavailable")
            showPathMenu = true
            return
        }
        isLaunchingFolderPicker = true
        runCatching {
            folderPickerLauncher.launch(null)
        }.onFailure { err ->
            isLaunchingFolderPicker = false
            CrashDiagnosticsLogger.logError("DownloadStorage", "OpenDocumentTree launch failed in NewDownloadDialog", err)
            Toast.makeText(context, "System folder picker unavailable — choose a quick folder", Toast.LENGTH_SHORT).show()
            showPathMenu = true
        }
    }

    suspend fun runProbeAndApply(targetUrl: String, overwriteUserEdits: Boolean) {
        isFetching = true
        statusBadge = "Fetching..."
        val res = MultiPartDownloader.probeLink(
            rawUrl = targetUrl,
            userAgent = draft?.userAgent,
            referer = draft?.referer,
            cookies = draft?.cookies,
            profileId = draft?.profileId ?: "personal",
            isIncognito = draft?.isIncognito ?: false
        )
        isFetching = false
        isFetched = true
        val effectiveMime = res.mimeType.ifBlank { mimeType }
        val (splitBase, splitExt) = MultiPartDownloader.splitFileNameAndExt(
            rawName = res.fileName,
            url = res.url.ifBlank { targetUrl },
            mimeType = effectiveMime
        )
        val isGenericCurrent = fileName.isBlank() ||
            fileName.equals("download", true) ||
            fileName.equals("downloadfile", true) ||
            fileName.equals("media", true)
        if ((overwriteUserEdits || !userEditedName) &&
            splitBase.isNotBlank() &&
            (isGenericCurrent || res.ok)
        ) {
            fileName = splitBase
        }
        val resolvedExt = res.extension.removePrefix(".").trim().lowercase(Locale.ROOT)
            .ifBlank { splitExt }
        if ((overwriteUserEdits || !userEditedExt) && resolvedExt.isNotBlank()) {
            val currentAmbiguous = fileExt.isBlank() || MultiPartDownloader.isAmbiguousExtension(fileExt)
            val resolvedAmbiguous = MultiPartDownloader.isAmbiguousExtension(resolvedExt)
            if (!resolvedAmbiguous || currentAmbiguous) {
                fileExt = resolvedExt
            }
        }
        if (res.mimeType.isNotBlank()) mimeType = res.mimeType
        if (res.contentLength > 0L) estBytes = res.contentLength
        statusBadge = when {
            !res.ok -> res.error.ifBlank { "Ready" }
            res.supportsRange -> "Range OK"
            else -> "Ready"
        }
    }

    fun pasteFromClipboard() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) {
            url = text
            isFetched = false
            userEditedName = false
            userEditedExt = false
            fileName = ""
            fileExt = ""
            mimeType = ""
            estBytes = 0L
            statusBadge = "Link ready"
            val (splitBase, splitExt) = MultiPartDownloader.splitFileNameAndExt(
                rawName = "",
                url = text,
                mimeType = ""
            )
            if (splitExt.isNotBlank()) fileExt = splitExt
            if (splitBase.isNotBlank() && splitBase != "download") {
                fileName = splitBase
            }
            if (text.startsWith("http://", true) || text.startsWith("https://", true)) {
                scope.launch {
                    runProbeAndApply(text, overwriteUserEdits = false)
                }
            }
        }
    }

    val openedFromWebsite = remember(draft) { !draft?.url.isNullOrBlank() }
    val isCopyLinkMode = openedFromWebsite && url.isNotBlank()
    var linkCopiedFeedback by remember(draft) { mutableStateOf(false) }

    LaunchedEffect(linkCopiedFeedback) {
        if (linkCopiedFeedback) {
            delay(1_500L)
            linkCopiedFeedback = false
        }
    }

    fun copyLinkToClipboard() {
        val activeUrl = url.trim()
        if (activeUrl.isEmpty()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("Download link", activeUrl))
        linkCopiedFeedback = true
        Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
    }

    fun performFetch() {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            pasteFromClipboard()
            return
        }
        scope.launch {
            runProbeAndApply(trimmed, overwriteUserEdits = true)
        }
    }

    LaunchedEffect(draft) {
        val target = draft?.url?.trim().orEmpty()
        if (target.startsWith("http://", true) || target.startsWith("https://", true)) {
            val needsMetadataProbe = estBytes <= 0L ||
                fileName.isBlank() ||
                fileName.equals("download", true) ||
                fileName.equals("downloadfile", true) ||
                fileName.equals("media", true) ||
                fileExt.isBlank() ||
                MultiPartDownloader.isAmbiguousExtension(fileExt)
            if (needsMetadataProbe) {
                runProbeAndApply(target, overwriteUserEdits = false)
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

    fun cleanExtForSubmit(nameValue: String, urlValue: String): String {
        val manual = fileExt.trim().removePrefix(".").lowercase(Locale.ROOT)
        val detected = MultiPartDownloader.splitFileNameAndExt(nameValue, urlValue, mimeType).second
        if (manual.isNotBlank()) {
            if (!userEditedExt &&
                MultiPartDownloader.isAmbiguousExtension(manual) &&
                detected.isNotBlank() &&
                !MultiPartDownloader.isAmbiguousExtension(detected)
            ) {
                return detected
            }
            return manual
        }
        return detected
    }

    fun cleanBaseNameForSubmit(nameValue: String, urlValue: String): String {
        val trimmedName = nameValue.trim()
        if (trimmedName.isBlank()) {
            return MultiPartDownloader.splitFileNameAndExt("", urlValue, mimeType).first.ifBlank { "download" }
        }
        val cleanExt = fileExt.trim().removePrefix(".").lowercase(Locale.ROOT)
        return if (cleanExt.isNotBlank() && trimmedName.lowercase(Locale.ROOT).endsWith(".$cleanExt")) {
            trimmedName.dropLast(cleanExt.length + 1).ifBlank { trimmedName }
        } else {
            trimmedName
        }
    }

    val onScheduleClick: () -> Unit = {
        val trimmed = url.trim()
        if (trimmed.isNotEmpty()) {
            val finalName = cleanBaseNameForSubmit(fileName, trimmed)
            onSubmit(
                trimmed,
                finalName,
                cleanExtForSubmit(fileName, trimmed),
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
    }

    val onPlayClick: () -> Unit = {
        val trimmed = url.trim()
        if (trimmed.isNotEmpty()) {
            onPlayOnline(trimmed, fileName.ifBlank { "Stream" })
        }
    }

    val onAddClick: () -> Unit = {
        val trimmed = url.trim()
        if (trimmed.isNotEmpty()) {
            val finalName = cleanBaseNameForSubmit(fileName, trimmed)
            onSubmit(
                trimmed,
                finalName,
                cleanExtForSubmit(fileName, trimmed),
                mimeType,
                estBytes,
                storagePath,
                parts,
                retryLimit,
                speedLimitKBps,
                null,
                false
            )
        }
    }

    val onPrimaryClick: () -> Unit = {
        if (isFetched && url.isNotBlank()) {
            val trimmed = url.trim()
            val finalName = cleanBaseNameForSubmit(fileName, trimmed)
            onSubmit(
                trimmed,
                finalName,
                cleanExtForSubmit(fileName, trimmed),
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
    }

    val primaryButtonLabel = when {
        isFetching -> "..."
        isFetched && url.isNotBlank() -> "Start"
        else -> "Fetch"
    }

    BackHandler(enabled = !showClockPicker) {
        dismissAnimated()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(50f)
            .background(Color.Black.copy(alpha = 0.42f * animProgress.value.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = { dismissAnimated() }
            )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.systemBars
                        .union(WindowInsets.displayCutout)
                        .union(WindowInsets.ime)
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            val isLandscape = maxWidth > maxHeight
            if (isLandscape) {
                val maxDialogHeight = (maxHeight * 0.90f).coerceIn(210.dp, 440.dp)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .widthIn(max = 312.dp)
                        .fillMaxWidth()
                        .heightIn(max = maxDialogHeight)
                        .graphicsLayer {
                            val p = animProgress.value.coerceIn(0f, 1f)
                            alpha = p
                            val s = 0.90f + 0.10f * p
                            scaleX = s
                            scaleY = s
                            translationY = (1f - p) * 24f
                        }
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Pinned compact header row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_open_in_new),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "New Download",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "Est. size: $estSizeLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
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
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    maxLines = 1
                                )
                            }
                        }

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        )

                        // Scrollable middle form — pinned header & action buttons stay visible at all times
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                UpperLabel("DOWNLOAD LINK")
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 4.dp, end = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                                .testTag("download_link_action_button")
                                                .clickable {
                                                    if (isCopyLinkMode) copyLinkToClipboard() else pasteFromClipboard()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            AnimatedContent(
                                                targetState = when {
                                                    isCopyLinkMode && linkCopiedFeedback -> "copied"
                                                    isCopyLinkMode -> "copy"
                                                    else -> "paste"
                                                },
                                                transitionSpec = {
                                                    fadeIn(tween(150)) togetherWith fadeOut(tween(120))
                                                },
                                                label = "link_action_icon_landscape"
                                            ) { mode ->
                                                when (mode) {
                                                    "copied" -> Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = "Link copied",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    "copy" -> Icon(
                                                        painter = painterResource(R.drawable.ic_copy),
                                                        contentDescription = "Copy download link",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    else -> Icon(
                                                        painter = painterResource(R.drawable.ic_paste),
                                                        contentDescription = "Paste link from clipboard",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(7.dp))
                                        BasicTextField(
                                            value = url,
                                            onValueChange = { next ->
                                                val changed = next.trim() != url.trim()
                                                url = next
                                                if (changed) isFetched = false
                                                val (sb, se) = MultiPartDownloader.splitFileNameAndExt("", next, if (changed) "" else mimeType)
                                                if (!userEditedExt && se.isNotBlank() && (!MultiPartDownloader.isAmbiguousExtension(se) || fileExt.isBlank())) {
                                                    fileExt = se
                                                }
                                                if (sb.isNotBlank() && sb != "download" && !userEditedName && (fileName.isBlank() || changed)) {
                                                    fileName = sb
                                                }
                                            },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = 12.5.sp
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            modifier = Modifier.weight(1f),
                                            decorationBox = { inner ->
                                                if (url.isEmpty()) {
                                                    Text(
                                                        text = "Paste link or tap Fetch...",
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontSize = 12.5.sp,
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

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    UpperLabel("FILE NAME")
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(34.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            BasicTextField(
                                                value = fileName,
                                                onValueChange = {
                                                    userEditedName = true
                                                    fileName = it
                                                },
                                                singleLine = true,
                                                textStyle = TextStyle(
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontSize = 12.5.sp
                                                ),
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                modifier = Modifier.fillMaxWidth(),
                                                decorationBox = { inner ->
                                                    if (fileName.isEmpty()) {
                                                        Text(
                                                            text = "Auto-filled on fetch",
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            fontSize = 12.5.sp,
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
                                    modifier = Modifier.width(92.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    UpperLabel("EXTENSION")
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(34.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = ".",
                                                style = TextStyle(
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            BasicTextField(
                                                value = fileExt,
                                                onValueChange = { next ->
                                                    userEditedExt = true
                                                    fileExt = next.removePrefix(".").trim().take(10)
                                                },
                                                singleLine = true,
                                                textStyle = TextStyle(
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                modifier = Modifier.weight(1f),
                                                decorationBox = { inner ->
                                                    if (fileExt.isEmpty()) {
                                                        Text(
                                                            text = "mp4",
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                            fontSize = 12.sp,
                                                            maxLines = 1
                                                        )
                                                    }
                                                    inner()
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                UpperLabel("STORAGE PATH")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            BasicTextField(
                                                value = storagePath,
                                                onValueChange = { storagePath = it },
                                                singleLine = true,
                                                textStyle = TextStyle(
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontSize = 12.sp
                                                ),
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                    Box {
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                                .clickable {
                                                    launchFolderPicker()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = BreezeIcons.Folder,
                                                contentDescription = "Select folder",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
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

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    ParamPill(
                                        label = "PARTS",
                                        value = "$parts",
                                        showChevron = true,
                                        onClick = { showPartsMenu = true },
                                        modifier = Modifier.height(34.dp)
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
                                        onClick = { showRetryMenu = true },
                                        modifier = Modifier.height(34.dp)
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
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    ParamPill(
                                        label = "SPEED",
                                        value = speedLabel(speedLimitKBps),
                                        showChevron = true,
                                        onClick = { showSpeedMenu = true },
                                        modifier = Modifier.height(34.dp)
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
                                    modifier = Modifier.weight(1f).height(34.dp)
                                )
                            }
                        }

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        )

                        // Pinned compact 2-row action bar matching Vertical style
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onScheduleClick,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp)
                                ) {
                                    Icon(
                                        imageVector = BreezeIcons.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Schedule", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                }

                                FilledTonalButton(
                                    onClick = onPlayClick,
                                    enabled = url.isNotBlank(),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp)
                                ) {
                                    Icon(
                                        imageVector = BreezeIcons.Play,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Play Online", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { dismissAnimated() },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp)
                                ) {
                                    Text("Cancel", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                }

                                FilledTonalButton(
                                    onClick = onAddClick,
                                    enabled = url.isNotBlank(),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp)
                                ) {
                                    Text("Add", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                }

                                Button(
                                    onClick = onPrimaryClick,
                                    enabled = !isFetching,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier.weight(1.15f).height(34.dp)
                                ) {
                                    Text(
                                        text = primaryButtonLabel,
                                        maxLines = 1,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Vertical / Portrait layout — safely bounded within system bars and IME.
                val maxDialogHeight = (maxHeight - 16.dp).coerceAtLeast(220.dp)
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .heightIn(max = maxDialogHeight)
                        .graphicsLayer {
                            val p = animProgress.value.coerceIn(0f, 1f)
                            alpha = p
                            val s = 0.90f + 0.10f * p
                            scaleX = s
                            scaleY = s
                            translationY = (1f - p) * 28f
                        }
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = {}
                        )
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
                                .padding(start = 0.dp, end = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                    .testTag("download_link_action_button")
                                    .clickable {
                                        if (isCopyLinkMode) copyLinkToClipboard() else pasteFromClipboard()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedContent(
                                    targetState = when {
                                        isCopyLinkMode && linkCopiedFeedback -> "copied"
                                        isCopyLinkMode -> "copy"
                                        else -> "paste"
                                    },
                                    transitionSpec = {
                                        fadeIn(tween(150)) togetherWith fadeOut(tween(120))
                                    },
                                    label = "link_action_icon_portrait"
                                ) { mode ->
                                    when (mode) {
                                        "copied" -> Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Link copied",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        "copy" -> Icon(
                                            painter = painterResource(R.drawable.ic_copy),
                                            contentDescription = "Copy download link",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        else -> Icon(
                                            painter = painterResource(R.drawable.ic_paste),
                                            contentDescription = "Paste link from clipboard",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            BasicTextField(
                                value = url,
                                onValueChange = { next ->
                                    val changed = next.trim() != url.trim()
                                    url = next
                                    if (changed) isFetched = false
                                    val (sb, se) = MultiPartDownloader.splitFileNameAndExt("", next, if (changed) "" else mimeType)
                                    if (!userEditedExt && se.isNotBlank() && (!MultiPartDownloader.isAmbiguousExtension(se) || fileExt.isBlank())) {
                                        fileExt = se
                                    }
                                    if (sb.isNotBlank() && sb != "download" && !userEditedName && (fileName.isBlank() || changed)) {
                                        fileName = sb
                                    }
                                },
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
                                    onValueChange = {
                                        userEditedName = true
                                        fileName = it
                                    },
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
                        UpperLabel("EXTENSION")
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
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ".",
                                    style = TextStyle(
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                BasicTextField(
                                    value = fileExt,
                                    onValueChange = { next ->
                                        userEditedExt = true
                                        fileExt = next.removePrefix(".").trim().take(10)
                                    },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { inner ->
                                        if (fileExt.isEmpty()) {
                                            Text(
                                                text = "mp4",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                fontSize = 13.5.sp,
                                                maxLines = 1
                                            )
                                        }
                                        inner()
                                    }
                                )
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
                                    .minimumInteractiveComponentSize()
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                    .clickable {
                                        launchFolderPicker()
                                    },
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
                        onClick = { onScheduleClick() },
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
                        onClick = { onPlayClick() },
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
                        onClick = { dismissAnimated() },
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
                        onClick = { onAddClick() },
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
                        onClick = { onPrimaryClick() },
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
            .minimumInteractiveComponentSize()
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

internal fun resolveTreeUriToPath(treeUri: Uri): String {
    val authority = treeUri.authority.orEmpty()
    val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
    if (authority.equals("com.android.providers.downloads.documents", ignoreCase = true)) {
        if (docId.isNullOrBlank() || docId.equals("downloads", ignoreCase = true) || docId.startsWith("msd:", ignoreCase = true)) {
            return "/storage/emulated/0/Download"
        }
        if (docId.startsWith("raw:", ignoreCase = true)) {
            return docId.substring(4).ifBlank { "/storage/emulated/0/Download" }
        }
        return "/storage/emulated/0/Download"
    }
    if (!docId.isNullOrBlank()) {
        if (docId.startsWith("raw:", ignoreCase = true)) {
            return docId.substring(4).ifBlank { "/storage/emulated/0/Download" }
        }
        val parts = docId.split(":", limit = 2)
        val volume = parts.firstOrNull().orEmpty()
        val rel = parts.getOrNull(1).orEmpty().trimStart('/')
        return when {
            volume.equals("primary", ignoreCase = true) -> {
                if (rel.isBlank()) "/storage/emulated/0" else "/storage/emulated/0/$rel"
            }
            volume.isNotBlank() && rel.isNotBlank() -> "/storage/$volume/$rel"
            volume.isNotBlank() -> "/storage/$volume"
            else -> docId
        }
    }
    return treeUri.path?.substringAfter("tree/", missingDelimiterValue = treeUri.toString())
        ?.replace(":", "/")
        ?.ifBlank { treeUri.toString() }
        ?: treeUri.toString()
}

