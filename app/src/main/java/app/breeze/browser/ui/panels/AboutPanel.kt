package app.breeze.browser.ui.panels

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import app.breeze.browser.R
import app.breeze.browser.data.AppUpdateInfo
import app.breeze.browser.data.AppUpdateManager
import app.breeze.browser.data.AppUpdater
import app.breeze.browser.data.BREEZE_BUY_ME_COFFEE_URL
import app.breeze.browser.data.BREEZE_GITHUB_PROFILE_URL
import app.breeze.browser.data.BREEZE_REPO_HTML_URL
import app.breeze.browser.data.BREEZE_TELEGRAM_URL
import app.breeze.browser.data.BREEZE_UPI_ID
import app.breeze.browser.data.CrashDiagnosticsLogger
import app.breeze.browser.data.UpdateDownloadState
import app.breeze.browser.ui.components.BreezeIcons
import app.breeze.browser.ui.components.BreezeLogoMark
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutPanel(
    onOpenUrl: (String) -> Unit,
    onBack: () -> Unit,
    initialUpdateInfo: AppUpdateInfo? = null,
    onUpdateInfoFound: (AppUpdateInfo) -> Unit = {},
    showBackButton: Boolean = true,
    scrollToDonateToken: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var highlightDonate by remember { mutableStateOf(false) }
    LaunchedEffect(scrollToDonateToken) {
        if (scrollToDonateToken > 0) {
            listState.animateScrollToItem(2)
            highlightDonate = true
            delay(1600L)
            highlightDonate = false
        }
    }
    val packageName = context.packageName
    val versionName = remember(context) { AppUpdater.currentVersionName(context) }

    var showLicensesDialog by remember { mutableStateOf(false) }
    val updateState by AppUpdateManager.state.collectAsState()
    val availableUpdate = updateState.availableUpdate ?: initialUpdateInfo
    val isChecking = updateState.isCheckingManual
    val statusMessage = updateState.manualStatusMessage
    val isCheckError = updateState.manualCheckError

    val lifecycleOwner = LocalLifecycleOwner.current
    var crashLogsEnabled by remember(context) { mutableStateOf(CrashDiagnosticsLogger.isEnabled(context)) }
    var storageInfo by remember(context) { mutableStateOf(CrashDiagnosticsLogger.storageInfo(context)) }
    var showCrashLogsDialog by remember { mutableStateOf(false) }
    var crashLogsPreviewText by remember { mutableStateOf("") }

    fun refreshCrashLogsState() {
        crashLogsEnabled = CrashDiagnosticsLogger.isEnabled(context)
        storageInfo = CrashDiagnosticsLogger.storageInfo(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshCrashLogsState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val saveLogsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val content = CrashDiagnosticsLogger.readFullReport(context)
                    .ifBlank { "No diagnostic logs recorded yet." }
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("Output stream unavailable")
            }.onSuccess {
                Toast.makeText(context, "Diagnostic logs saved", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                CrashDiagnosticsLogger.logError("Diagnostics", "Failed saving logs via SAF", err)
                Toast.makeText(context, "Couldn't save log file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun copyCrashLogs() {
        val text = CrashDiagnosticsLogger.readFullReport(context)
            .ifBlank { "No crashes or video player errors recorded yet." }
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Breeze Diagnostic Logs", text))
            Toast.makeText(context, "Diagnostic logs copied", Toast.LENGTH_SHORT).show()
        }
    }

    fun exportCrashLogs() {
        val file = CrashDiagnosticsLogger.ensureShareableLogFile(context)
        if (file == null) {
            Toast.makeText(context, "Unable to prepare log file", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Breeze Browser Diagnostic Logs")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Share diagnostic logs").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure { err ->
            CrashDiagnosticsLogger.logError("Diagnostics", "Failed sharing diagnostic log file", err)
            Toast.makeText(context, "No app available to share logs", Toast.LENGTH_SHORT).show()
        }
    }

    fun checkForUpdates() {
        AppUpdateManager.checkForUpdates(context, isManual = true)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("About Breeze Browser") },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Hero identity card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BreezeLogoMark(
                            size = 76.dp,
                            isIncognito = false,
                            animated = true,
                            withBadge = true,
                            badgeShape = CircleShape,
                            badgeElevation = 6.dp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Breeze Browser",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Version $versionName · $packageName",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Lightweight native Android browser built with Kotlin, Jetpack Compose, Material 3, and Android System WebView.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Updates section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("Updates")
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = BreezeIcons.Update,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "In-app updates",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            text = "Parallel download & quick install",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (isChecking) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    FilledTonalButton(
                                        onClick = { checkForUpdates() },
                                        shape = CircleShape
                                    ) {
                                        Text("Check")
                                    }
                                }
                            }

                            availableUpdate?.let { info ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "New version available: v${info.latestVersion}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = "Current: v${info.currentVersion}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                        Text(
                                            text = info.releaseNotes.take(180),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            val dlState = updateState.downloadState
                                            val btnLabel = when (dlState) {
                                                is UpdateDownloadState.Downloading -> {
                                                    val pct = dlState.progress.percent?.let { " $it%" } ?: "…"
                                                    "Downloading$pct"
                                                }
                                                is UpdateDownloadState.Verifying -> "Verifying…"
                                                is UpdateDownloadState.ReadyToInstall -> "Install"
                                                is UpdateDownloadState.NeedsInstallPermission -> "Install"
                                                else -> "Update"
                                            }
                                            Button(
                                                onClick = {
                                                    when (dlState) {
                                                        is UpdateDownloadState.ReadyToInstall,
                                                        is UpdateDownloadState.NeedsInstallPermission -> {
                                                            AppUpdateManager.installDownloadedApk(context)
                                                        }
                                                        is UpdateDownloadState.Downloading,
                                                        is UpdateDownloadState.Verifying -> Unit
                                                        else -> {
                                                            onUpdateInfoFound(info)
                                                            AppUpdateManager.openUpdateSheet()
                                                        }
                                                    }
                                                },
                                                enabled = dlState !is UpdateDownloadState.Downloading && dlState !is UpdateDownloadState.Verifying,
                                                shape = CircleShape
                                            ) {
                                                Text(btnLabel)
                                            }
                                            OutlinedButton(
                                                onClick = { onOpenUrl(info.releaseUrl) },
                                                shape = CircleShape
                                            ) {
                                                Text("Release Page")
                                            }
                                        }
                                    }
                                }
                            }

                            statusMessage?.let { msg ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isCheckError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    if (isCheckError && !isChecking) {
                                        TextButton(onClick = { checkForUpdates() }) {
                                            Text("Retry")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Donate section (distinct highlighted Material 3 card)
            item {
                val donateContainerColor = androidx.compose.ui.graphics.lerp(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.surfaceContainerHigh,
                    0.54f
                )
                val donateBorderColor by animateColorAsState(
                    targetValue = if (highlightDonate) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
                    },
                    animationSpec = tween(350),
                    label = "donate_highlight_border"
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SectionLabel("Donate")
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Text(
                                text = "SUPPORT BREEZE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = donateContainerColor,
                        tonalElevation = 4.dp,
                        shadowElevation = 3.dp,
                        border = BorderStroke(if (highlightDonate) 1.75.dp else 1.25.dp, donateBorderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AboutRow(
                                icon = Icons.Rounded.Favorite,
                                title = "Buy Me a Coffee",
                                subtitle = "buymeacoffee.com/thegoatvishy",
                                onClick = { onOpenUrl(BREEZE_BUY_ME_COFFEE_URL) }
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "UPI (India)",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            text = BREEZE_UPI_ID,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            if (cm != null) {
                                                cm.setPrimaryClip(ClipData.newPlainText("UPI ID", BREEZE_UPI_ID))
                                                Toast.makeText(context, "UPI ID copied", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        shape = CircleShape,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_copy),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Copy")
                                    }
                                    Button(
                                        onClick = {
                                            val upiUri = Uri.parse(
                                                "upi://pay?pa=$BREEZE_UPI_ID&pn=Breeze%20Browser&cu=INR"
                                            )
                                            val intent = Intent(Intent.ACTION_VIEW, upiUri).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            try {
                                                context.startActivity(intent)
                                            } catch (_: Exception) {
                                                Toast.makeText(context, "No UPI app found on this device", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        shape = CircleShape,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Pay via App")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Connect & Other Projects section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("Connect & Projects")
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AboutRow(
                                icon = Icons.Rounded.Share,
                                title = "Connect on Telegram",
                                subtitle = "t.me/Breeze_browser",
                                onClick = { onOpenUrl(BREEZE_TELEGRAM_URL) }
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            AboutRow(
                                icon = Icons.Rounded.Info,
                                title = "Check Out Other Projects",
                                subtitle = "github.com/thegoatvishy-art",
                                onClick = { onOpenUrl(BREEZE_GITHUB_PROFILE_URL) }
                            )
                        }
                    }
                }
            }

            // App info & open-source licenses
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("Information")
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AboutRow(
                                title = "Open-source licenses",
                                subtitle = "AndroidX, Jetpack Compose, Material 3, Kotlin",
                                onClick = { showLicensesDialog = true }
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            AboutRow(
                                title = "Source repository",
                                subtitle = "github.com/thegoatvishy-art/Breeze-browse-app",
                                onClick = { onOpenUrl(BREEZE_REPO_HTML_URL) }
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            AboutRow(
                                title = "Package ID",
                                subtitle = "app.breeze.browser",
                                onClick = {}
                            )
                        }
                    }
                }
            }
            // App crashing logs section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("App crashing logs")
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Record crash & error logs",
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    val sizeKb = (storageInfo.totalBytes / 1024L).coerceAtLeast(if (storageInfo.totalBytes > 0L) 1L else 0L)
                                    Text(
                                        text = when {
                                            !crashLogsEnabled -> "Recording paused · Stored privately on device"
                                            else -> "Active · ${storageInfo.crashEventCount} crashes/errors · ${sizeKb} KB"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = crashLogsEnabled,
                                    onCheckedChange = { enabled ->
                                        crashLogsEnabled = enabled
                                        CrashDiagnosticsLogger.setEnabled(context, enabled)
                                        refreshCrashLogsState()
                                    }
                                )
                            }
                            Text(
                                text = "Only app crashes, freezes, and video player errors are saved privately on device. Your browsing history and visited websites are never logged.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        refreshCrashLogsState()
                                        crashLogsPreviewText = CrashDiagnosticsLogger.readFullReport(context)
                                            .ifBlank { "No crashes or video player errors recorded yet." }
                                        showCrashLogsDialog = true
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("View")
                                }
                                OutlinedButton(
                                    onClick = { copyCrashLogs() },
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Copy")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { exportCrashLogs() },
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Share .txt")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        runCatching {
                                            saveLogsLauncher.launch("breeze_diagnostic_logs.txt")
                                        }.onFailure { err ->
                                            CrashDiagnosticsLogger.logError("Diagnostics", "Save .txt picker failed", err)
                                            Toast.makeText(context, "Couldn't open file saver", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Save .txt")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        CrashDiagnosticsLogger.clear(context)
                                        refreshCrashLogsState()
                                        crashLogsPreviewText = ""
                                        Toast.makeText(context, "Crash logs cleared", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Clear")
                                }
                            }
                            if (CrashDiagnosticsLogger.isDebugBuild(context)) {
                                OutlinedButton(
                                    onClick = {
                                        val recorded = CrashDiagnosticsLogger.recordControlledTestException(context)
                                        refreshCrashLogsState()
                                        Toast.makeText(
                                            context,
                                            if (recorded) "Test diagnostic exception recorded" else "Enable crash logging first",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Test Crash Log (Debug)")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCrashLogsDialog) {
        AlertDialog(
            onDismissRequest = { showCrashLogsDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Diagnostic & crash logs") },
            text = {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 360.dp)
                ) {
                    Text(
                        text = crashLogsPreviewText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp)
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { exportCrashLogs() }) {
                    Text("Share .txt")
                }
            },
            confirmButton = {
                TextButton(onClick = { copyCrashLogs() }) {
                    Text("Copy")
                }
            }
        )
    }


    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Open-source licenses") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { LicenseEntry("AndroidX Core / Activity / Lifecycle", "Apache License 2.0") }
                    item { LicenseEntry("Jetpack Compose Foundation / UI / Graphics", "Apache License 2.0") }
                    item { LicenseEntry("Material 3 & Window Size Class", "Apache License 2.0") }
                    item { LicenseEntry("Material Icons Core", "Apache License 2.0") }
                    item { LicenseEntry("Kotlin Standard Library & Coroutines", "Apache License 2.0") }
                    item { LicenseEntry("Filter domain list", "Inspired by EasyList / Breeze Browser reference repo") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp)
    )
}

@Composable
private fun AboutRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    icon: ImageVector = Icons.Rounded.Info
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LicenseEntry(name: String, license: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
        )
        Text(
            text = license,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
