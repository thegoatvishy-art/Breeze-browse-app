package app.breeze.browser.ui.webapp

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import app.breeze.browser.ui.components.BreezeIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.breeze.browser.browser.privacy.PermissionDecision
import app.breeze.browser.browser.privacy.SitePermissionType
import app.breeze.browser.browser.privacy.SiteSettingsManager
import app.breeze.browser.webapp.InstalledWebApp
import app.breeze.browser.webapp.WebAppAndroidManager
import app.breeze.browser.webapp.WebAppManifestInspector
import app.breeze.browser.webapp.WebAppStore
import kotlinx.coroutines.launch

/**
 * Dedicated Installed Web Apps Manager & per-app App Details view:
 * - List all installed web apps with real icons, names, origins, and Launch / Edit / Uninstall.
 * - Manage individual app:
 *   1. Refresh Website Icon & Name (preserving custom values unless reset)
 *   2. Per-app Website Permissions (reusing SitePermissionType & PermissionDecision)
 *   3. Measured Storage Usage, Clear Cache, Clear App Data
 *   4. Uninstall with confirmation dialog
 */
@Composable
fun InstalledAppsManagerSheet(
    apps: List<InstalledWebApp>,
    initialDetailAppId: String? = null,
    activeWebViewForApp: (String) -> android.webkit.WebView? = { null },
    onAppsChanged: (List<InstalledWebApp>) -> Unit,
    onLaunchApp: (InstalledWebApp) -> Unit,
    onEditApp: (InstalledWebApp) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var detailAppId by remember(initialDetailAppId) { mutableStateOf(initialDetailAppId) }
    var pendingUninstall by remember { mutableStateOf<InstalledWebApp?>(null) }

    val detailApp = remember(apps, detailAppId) {
        detailAppId?.let { id -> apps.firstOrNull { it.id == id } }
    }

    BackHandler(onBack = {
        if (detailApp != null && initialDetailAppId == null) {
            detailAppId = null
        } else {
            onDismiss()
        }
    })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(47f)
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.systemBars
                        .union(WindowInsets.displayCutout)
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("installed_apps_manager_sheet")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = if (detailApp != null) 4.dp else 20.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (detailApp != null) {
                            IconButton(
                                onClick = {
                                    if (initialDetailAppId != null) onDismiss() else detailAppId = null
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = detailApp?.effectiveName ?: "Installed web apps",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = detailApp?.originHost ?: "${apps.size} app${if (apps.size == 1) "" else "s"} installed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )

                    if (detailApp == null) {
                        if (apps.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = BreezeIcons.GridView,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "No web apps installed yet",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Open any website and tap Install as app in the menu to add a customizable shortcut.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(apps, key = { it.id }) { app ->
                                    InstalledAppRow(
                                        app = app,
                                        onLaunch = { onLaunchApp(app) },
                                        onEdit = { onEditApp(app) },
                                        onOpenDetails = { detailAppId = app.id },
                                        onUninstall = { pendingUninstall = app }
                                    )
                                }
                            }
                        }
                    } else {
                        InstalledAppDetailContent(
                            app = detailApp,
                            activeWebView = activeWebViewForApp(detailApp.id),
                            onUpdated = { updated ->
                                val list = WebAppStore.upsert(context, updated)
                                onAppsChanged(list)
                            },
                            onEditCustomization = { onEditApp(detailApp) },
                            onRequestUninstall = { pendingUninstall = detailApp },
                            onShowMessage = onShowMessage,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                        )
                    }
                }
            }
        }
    }

    pendingUninstall?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingUninstall = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Uninstall ${target.effectiveName}?") },
            text = {
                Text(
                    if (target.isolatedData && WebAppAndroidManager.isIsolatedStorageSupported()) {
                        "This removes the app from Breeze, disables its Home Screen shortcut, and deletes its isolated cookies, storage, cache, and history without affecting your browser."
                    } else {
                        "This removes the app from Breeze, disables its Home Screen shortcut, and clears its saved settings and origin storage."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingUninstall = null
                        WebAppAndroidManager.uninstallApp(
                            context = context,
                            app = target,
                            activeWebView = activeWebViewForApp(target.id)
                        ) { remaining, message ->
                            onAppsChanged(remaining)
                            if (detailAppId == target.id) {
                                if (initialDetailAppId != null) onDismiss() else detailAppId = null
                            }
                            onShowMessage(message)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = CircleShape,
                    modifier = Modifier.testTag("webapp_confirm_uninstall_button")
                ) {
                    Text("Uninstall")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUninstall = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun InstalledAppRow(
    app: InstalledWebApp,
    onLaunch: () -> Unit,
    onEdit: () -> Unit,
    onOpenDetails: () -> Unit,
    onUninstall: () -> Unit
) {
    var iconBmp by remember(app.iconPath, app.detectedIconPath, app.effectiveName, app.themeColorHex) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(app.iconPath, app.detectedIconPath, app.effectiveName) {
        iconBmp = WebAppManifestInspector.loadPreviewBitmap(app.iconPath ?: app.detectedIconPath, reqPx = 128)
            ?: WebAppManifestInspector.generateFallbackIconBitmap(app.effectiveName, app.themeColorHex, 128)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenDetails)
            .testTag("installed_app_row_${app.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(42.dp)
            ) {
                iconBmp?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = app.effectiveName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = app.effectiveName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val badges = buildList {
                    if (app.standalone) add("Standalone")
                    if (app.isolatedData) add("Isolated")
                    if (app.fullScreen) add("Full screen")
                }.joinToString(" · ")
                Text(
                    text = if (badges.isNotEmpty()) "${app.originHost} · $badges" else app.originHost,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onLaunch) {
                Icon(
                    imageVector = BreezeIcons.ExitApp,
                    contentDescription = "Launch ${app.effectiveName}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit ${app.effectiveName}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onUninstall) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Uninstall ${app.effectiveName}",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun InstalledAppDetailContent(
    app: InstalledWebApp,
    activeWebView: android.webkit.WebView?,
    onUpdated: (InstalledWebApp) -> Unit,
    onEditCustomization: () -> Unit,
    onRequestUninstall: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var storageBytes by remember(app.id) { mutableLongStateOf(0L) }
    var storageLoading by remember(app.id) { mutableStateOf(true) }
    var isTrulyIsolated by remember(app.id) { mutableStateOf(app.isolatedData && WebAppAndroidManager.isIsolatedStorageSupported()) }
    var refreshingMetadata by remember(app.id) { mutableStateOf(false) }
    var confirmClearData by remember { mutableStateOf(false) }

    fun reloadStorage() {
        storageLoading = true
        WebAppAndroidManager.measureAppStorage(context, app) { bytes, isolated ->
            storageBytes = bytes
            isTrulyIsolated = isolated
            storageLoading = false
        }
    }

    LaunchedEffect(app.id, app.isolatedData) { reloadStorage() }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick action row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onEditCustomization,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.Settings, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Customize", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    if (refreshingMetadata) return@OutlinedButton
                    refreshingMetadata = true
                    scope.launch {
                        val refreshed = WebAppManifestInspector.inspectForInstall(
                            context = context,
                            webView = activeWebView,
                            pageUrl = app.startUrl.ifBlank { app.url },
                            fallbackTitle = app.detectedName,
                            existingApp = app
                        )
                        // Preserve custom name & custom icon unless user explicitly resets them.
                        val updated = app.copy(
                            detectedName = refreshed.detectedName,
                            name = app.customName?.takeIf { it.isNotBlank() } ?: refreshed.detectedName,
                            detectedIconPath = refreshed.detectedIconPath ?: app.detectedIconPath,
                            detectedIconUrl = refreshed.detectedIconUrl ?: app.detectedIconUrl,
                            iconPath = if (app.customIconSelected) app.iconPath else (refreshed.detectedIconPath ?: app.iconPath),
                            candidateIconUrls = refreshed.candidateIconUrls.ifEmpty { app.candidateIconUrls },
                            manifestUrl = refreshed.manifestUrl ?: app.manifestUrl,
                            themeColorHex = refreshed.themeColorHex ?: app.themeColorHex,
                            updatedAtMs = System.currentTimeMillis()
                        )
                        onUpdated(updated)
                        WebAppAndroidManager.pinOrUpdateShortcut(context, updated, updateOnlyIfPinned = true)
                        refreshingMetadata = false
                        onShowMessage(
                            if (app.customName != null || app.customIconSelected) {
                                "Website metadata refreshed (kept your custom overrides)"
                            } else {
                                "Updated icon & name from website"
                            }
                        )
                    }
                },
                enabled = !refreshingMetadata,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("webapp_refresh_metadata_button")
            ) {
                if (refreshingMetadata) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text("Refresh info", maxLines = 1)
            }
        }

        // Storage & Data section
        Text(
            text = "STORAGE & DATA",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isTrulyIsolated) "Isolated app storage" else "Origin storage",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isTrulyIsolated) {
                                "Separate cookies, LocalStorage, IndexedDB, cache & history"
                            } else if (app.isolatedData) {
                                "Multi-Profile unsupported on this WebView build"
                            } else {
                                "Shares browsing storage with main browser"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (storageLoading) "Checking…" else SiteSettingsManager.formatStorageBytes(storageBytes),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val msg = WebAppAndroidManager.clearAppCache(context, app, activeWebView)
                            onShowMessage(msg)
                            reloadStorage()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("webapp_clear_cache_button")
                    ) {
                        Text("Clear cache", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { confirmClearData = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("webapp_clear_data_button")
                    ) {
                        Text("Clear data", color = MaterialTheme.colorScheme.error, maxLines = 1)
                    }
                }
            }
        }

        // Per-App Permissions section
        Text(
            text = "PER-APP PERMISSIONS",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val managedPermissions = remember {
                    listOf(
                        SitePermissionType.LOCATION,
                        SitePermissionType.CAMERA,
                        SitePermissionType.MICROPHONE,
                        SitePermissionType.AUTO_DOWNLOADS,
                        SitePermissionType.EXTERNAL_APPS
                    )
                }
                managedPermissions.forEachIndexed { idx, perm ->
                    val current = app.perAppPermissions[perm.id]
                        ?.let { name -> runCatching { PermissionDecision.valueOf(name) }.getOrNull() }
                        ?: perm.defaultDecision
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = perm.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PermissionDecision.entries.forEach { decision ->
                                FilterChip(
                                    selected = current == decision,
                                    onClick = {
                                        val nextPerms = app.perAppPermissions.toMutableMap().apply {
                                            put(perm.id, decision.name)
                                        }
                                        onUpdated(app.copy(perAppPermissions = nextPerms, updatedAtMs = System.currentTimeMillis()))
                                    },
                                    label = { Text(decision.label, maxLines = 1) }
                                )
                            }
                        }
                    }
                    if (idx < managedPermissions.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }
                }
            }
        }

        // Uninstall button
        OutlinedButton(
            onClick = onRequestUninstall,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("webapp_uninstall_button")
        ) {
            Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Uninstall app", color = MaterialTheme.colorScheme.error)
        }
    }

    if (confirmClearData) {
        AlertDialog(
            onDismissRequest = { confirmClearData = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Clear data for ${app.effectiveName}?") },
            text = {
                Text(
                    if (isTrulyIsolated) {
                        "This clears cookies, storage, cache, and history for this app only. Other apps and normal browser data stay untouched."
                    } else {
                        "This clears saved origin storage and visible cookies for ${app.originHost} only. Other sites stay untouched."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearData = false
                        WebAppAndroidManager.clearAppData(context, app, activeWebView) { msg ->
                            onShowMessage(msg)
                            reloadStorage()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = CircleShape
                ) {
                    Text("Clear data")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearData = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
