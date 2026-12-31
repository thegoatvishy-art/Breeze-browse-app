package app.breeze.browser.ui.webapp

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import app.breeze.browser.ui.components.BreezeIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.breeze.browser.webapp.InstalledWebApp
import app.breeze.browser.webapp.WebAppAndroidManager
import app.breeze.browser.webapp.WebAppDraft
import app.breeze.browser.webapp.WebAppManifestInspector
import app.breeze.browser.webapp.WebAppRules
import kotlinx.coroutines.launch

/**
 * Compact, Material 3 installation & edit customization sheet for Installed Web Apps (PWAs).
 * Reused identically for both new installations and editing an already-installed web app.
 */
@Composable
fun InstallWebAppSheet(
    draft: WebAppDraft,
    isLoadingMetadata: Boolean = false,
    installedAppsCount: Int = 0,
    onDismiss: () -> Unit,
    onConfirm: (WebAppDraft) -> Unit,
    onOpenManager: (() -> Unit)? = null,
    onOpenAppSettings: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var appName by remember(draft.pageUrl, draft.existingAppId, draft.detectedName) {
        mutableStateOf(draft.name)
    }
    var selectedIconPath by remember(draft.pageUrl, draft.existingAppId, draft.selectedIconPath) {
        mutableStateOf(draft.selectedIconPath)
    }
    var selectedIconUrl by remember(draft.pageUrl, draft.existingAppId, draft.selectedIconUrl) {
        mutableStateOf(draft.selectedIconUrl)
    }
    var customIconSelected by remember(draft.pageUrl, draft.existingAppId, draft.customIconSelected) {
        mutableStateOf(draft.customIconSelected)
    }
    var fullScreen by remember(draft.existingAppId, draft.fullScreen) { mutableStateOf(draft.fullScreen) }
    var standalone by remember(draft.existingAppId, draft.standalone) { mutableStateOf(draft.standalone) }
    var openExternalSeparately by remember(draft.existingAppId, draft.openExternalSeparately) {
        mutableStateOf(draft.openExternalSeparately)
    }
    var isolatedData by remember(draft.existingAppId, draft.isolatedData) { mutableStateOf(draft.isolatedData) }

    var showIconPicker by remember { mutableStateOf(false) }
    var pickingBusy by remember { mutableStateOf(false) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val multiProfileSupported = remember { WebAppAndroidManager.isIsolatedStorageSupported() }
    val appId = remember(draft.existingAppId, draft.startUrl) {
        draft.existingAppId ?: WebAppRules.stableAppId(draft.startUrl)
    }

    // Load active icon preview bitmap
    LaunchedEffect(selectedIconPath, appName, draft.themeColorHex) {
        val loaded = WebAppManifestInspector.loadPreviewBitmap(selectedIconPath, reqPx = 192)
        previewBitmap = loaded ?: WebAppManifestInspector.generateFallbackIconBitmap(
            name = appName.ifBlank { draft.originHost },
            themeColorHex = draft.themeColorHex,
            sizePx = 192
        )
    }

    // Zero-permission Android Photo Picker for custom icon selection
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickingBusy = true
            scope.launch {
                val savedPath = WebAppManifestInspector.saveCustomIconFromUri(context, appId, uri)
                if (savedPath != null) {
                    selectedIconPath = savedPath
                    selectedIconUrl = null
                    customIconSelected = true
                }
                pickingBusy = false
            }
        }
    }

    BackHandler(onBack = {
        if (showIconPicker) showIconPicker = false else onDismiss()
    })

    val isEditMode = draft.existingAppId != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(48f)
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
                        .union(WindowInsets.ime)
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
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("install_webapp_sheet")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isEditMode) "Edit installed app" else "Install as app",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildString {
                                    append(draft.originHost.ifBlank { draft.pageUrl })
                                    if (isLoadingMetadata) append(" · Detecting…")
                                    else if (draft.hasValidManifest) append(" · Web App")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("install_webapp_close_button")
                        ) {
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

                    // Body
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // App Icon preview + Edit button + App Name field
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                    modifier = Modifier.size(58.dp)
                                ) {
                                    if (pickingBusy || (isLoadingMetadata && previewBitmap == null)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(22.dp),
                                                strokeWidth = 2.dp
                                            )
                                        }
                                    } else if (previewBitmap != null) {
                                        Image(
                                            bitmap = previewBitmap!!.asImageBitmap(),
                                            contentDescription = "App icon preview",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(16.dp))
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showIconPicker = true
                                },
                                modifier = Modifier.testTag("install_webapp_edit_icon_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit app icon",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = appName,
                                onValueChange = { appName = it.take(WebAppRules.MAX_APP_NAME_LENGTH) },
                                label = { Text("App name") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("install_webapp_name_input")
                            )
                        }

                        if (draft.detectedName.isNotBlank() && appName.trim() != draft.detectedName.trim()) {
                            Text(
                                text = "Detected: ${draft.detectedName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        appName = draft.detectedName
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }

                        // Toggles container
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                WebAppOptionToggleRow(
                                    title = "Full Screen",
                                    description = "Hide the search bar and bottom bar when a shortcut is opened from the Home Screen.",
                                    checked = fullScreen,
                                    testTag = "webapp_toggle_fullscreen",
                                    onCheckedChange = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        fullScreen = it
                                    }
                                )
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                                WebAppOptionToggleRow(
                                    title = "Standalone App",
                                    description = "Show this shortcut as its own app in Recents, with its own name and icon.",
                                    checked = standalone,
                                    testTag = "webapp_toggle_standalone",
                                    onCheckedChange = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        standalone = it
                                    }
                                )
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                                WebAppOptionToggleRow(
                                    title = "Open Other Sites Separately",
                                    description = "Links to other websites open in a separate view you can close, so this app stays on its own site.",
                                    checked = openExternalSeparately,
                                    testTag = "webapp_toggle_external",
                                    onCheckedChange = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        openExternalSeparately = it
                                    }
                                )
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                                WebAppOptionToggleRow(
                                    title = "Isolation",
                                    description = "Keep this app's browsing data separate from your browser.",
                                    checked = isolatedData,
                                    testTag = "webapp_toggle_isolation",
                                    onCheckedChange = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isolatedData = it
                                    }
                                )
                                if (isolatedData && !multiProfileSupported) {
                                    Text(
                                        text = "Note: This Android WebView version does not support Multi-Profile storage; browsing history stays separate, but cookies and cache share the default WebView jar.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                                    )
                                }
                            }
                        }

                        // Link to permissions / storage / uninstall when editing an existing app
                        if (isEditMode && onOpenAppSettings != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenAppSettings() }
                                    .testTag("webapp_edit_manage_data_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Permissions, storage & uninstall",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )

                    // Footer actions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!isEditMode && onOpenManager != null && installedAppsCount > 0) {
                            TextButton(
                                onClick = onOpenManager,
                                modifier = Modifier.testTag("install_webapp_manage_button")
                            ) {
                                Text("Installed ($installedAppsCount)")
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("install_webapp_cancel_button")
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val finalName = WebAppRules.sanitizeAppName(
                                    raw = appName,
                                    fallbackHost = draft.originHost
                                )
                                onConfirm(
                                    draft.copy(
                                        name = finalName,
                                        selectedIconPath = selectedIconPath,
                                        selectedIconUrl = selectedIconUrl,
                                        customIconSelected = customIconSelected,
                                        fullScreen = fullScreen,
                                        standalone = standalone,
                                        openExternalSeparately = openExternalSeparately,
                                        isolatedData = isolatedData
                                    )
                                )
                            },
                            enabled = !pickingBusy,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("install_webapp_confirm_button")
                        ) {
                            Text(if (isEditMode) "Save" else "Install")
                        }
                    }
                }
            }
        }
    }

    // Compact Icon Picker dialog (website icons + Photo Picker + Reset to website icon)
    AnimatedVisibility(
        visible = showIconPicker,
        enter = fadeIn() + scaleIn(initialScale = 0.94f),
        exit = fadeOut() + scaleOut(targetScale = 0.94f)
    ) {
        IconPickerDialog(
            appId = appId,
            candidateIconUrls = draft.candidateIconUrls,
            detectedIconPath = draft.detectedIconPath,
            selectedIconUrl = selectedIconUrl,
            customIconSelected = customIconSelected,
            onDismiss = { showIconPicker = false },
            onSelectWebsiteIcon = { url, localPath ->
                selectedIconUrl = url
                selectedIconPath = localPath
                customIconSelected = true
                showIconPicker = false
            },
            onPickFromDevice = {
                showIconPicker = false
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onResetToWebsiteIcon = {
                selectedIconPath = draft.detectedIconPath
                selectedIconUrl = draft.detectedIconUrl
                customIconSelected = false
                showIconPicker = false
            }
        )
    }
}

@Composable
private fun WebAppOptionToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun IconPickerDialog(
    appId: String,
    candidateIconUrls: List<String>,
    detectedIconPath: String?,
    selectedIconUrl: String?,
    customIconSelected: Boolean,
    onDismiss: () -> Unit,
    onSelectWebsiteIcon: (url: String, localPath: String) -> Unit,
    onPickFromDevice: () -> Unit,
    onResetToWebsiteIcon: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloadedPaths = remember { mutableStateMapOf<String, String>() }
    val thumbnails = remember { mutableStateMapOf<String, Bitmap>() }
    var loadingUrl by remember { mutableStateOf<String?>(null) }

    val uniqueCandidates = remember(candidateIconUrls) {
        candidateIconUrls
            .filter { !it.endsWith(".svg", ignoreCase = true) }
            .distinct()
            .take(8)
    }

    LaunchedEffect(uniqueCandidates) {
        uniqueCandidates.forEach { url ->
            if (!downloadedPaths.containsKey(url)) {
                val path = WebAppManifestInspector.downloadCandidateIcon(context, appId, url)
                if (path != null) {
                    downloadedPaths[url] = path
                    WebAppManifestInspector.loadPreviewBitmap(path, reqPx = 128)?.let { bmp ->
                        thumbnails[url] = bmp
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Choose app icon") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (uniqueCandidates.isNotEmpty()) {
                    Text(
                        text = "Website icons",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(uniqueCandidates, key = { it }) { url ->
                            val bmp = thumbnails[url]
                            val path = downloadedPaths[url]
                            val isSelected = selectedIconUrl == url
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    if (isSelected) 2.dp else 0.75.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = path != null && loadingUrl == null) {
                                        if (path != null) {
                                            onSelectWebsiteIcon(url, path)
                                        } else {
                                            loadingUrl = url
                                            scope.launch {
                                                val dl = WebAppManifestInspector.downloadCandidateIcon(context, appId, url)
                                                loadingUrl = null
                                                if (dl != null) onSelectWebsiteIcon(url, dl)
                                            }
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Website icon option",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(2.dp)
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onPickFromDevice,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("webapp_pick_device_icon_button")
                ) {
                    Icon(
                        imageVector = BreezeIcons.ImageFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Choose image from device")
                }

                if (customIconSelected || detectedIconPath != null) {
                    TextButton(
                        onClick = onResetToWebsiteIcon,
                        enabled = customIconSelected,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("webapp_reset_icon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset to website icon")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}
