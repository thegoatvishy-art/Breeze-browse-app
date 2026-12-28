package app.breeze.browser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.breeze.browser.data.AppUpdateInfo
import app.breeze.browser.data.AppUpdater
import app.breeze.browser.data.UpdateDownloadState

/**
 * Compact bottom-sliding update prompt that adapts smoothly to portrait and landscape screens
 * and respects Breeze Browser's Material 3 theme and Night Mode.
 */
@Composable
fun UpdateBottomSheetOverlay(
    visible: Boolean,
    info: AppUpdateInfo?,
    onUpdateLater: () -> Unit,
    onUpdateNow: (AppUpdateInfo) -> Unit,
    onOpenReleasePage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (visible && info != null) {
        BackHandler { onUpdateLater() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Scrim backdrop
        AnimatedVisibility(
            visible = visible && info != null,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onUpdateLater
                    )
            )
        }

        // Bottom-slide sheet container
        AnimatedVisibility(
            visible = visible && info != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
            ) + fadeIn(tween(220)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            ) + fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            if (info != null) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    val isCompactHeight = maxHeight < 480.dp
                    val sheetMaxHeight = (maxHeight * if (isCompactHeight) 0.90f else 0.78f)
                        .coerceAtLeast(240.dp)
                    val notesMaxHeight = if (isCompactHeight) 96.dp else 170.dp

                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 6.dp,
                        shadowElevation = 14.dp,
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .fillMaxWidth()
                            .heightIn(max = sheetMaxHeight)
                            .testTag("update_bottom_sheet")
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Drag handle accent
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .width(36.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            )

                            // Header with Breeze branding + "Update Available" badge
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                BreezeLogoMark(
                                    size = if (isCompactHeight) 40.dp else 46.dp,
                                    isIncognito = false,
                                    animated = false,
                                    withBadge = true,
                                    badgeShape = CircleShape,
                                    badgeElevation = 3.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "UPDATE AVAILABLE",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                letterSpacing = 0.6.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "Breeze Browser",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (info.apkSizeBytes > 0L) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainer
                                    ) {
                                        Text(
                                            text = AppUpdater.formatBytes(info.apkSizeBytes),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            // Installed -> New version strip
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Current",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "v${info.currentVersion}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = "→",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "New version",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "v${info.latestVersion}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            // Release notes section
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "What's new",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    TextButton(
                                        onClick = { onOpenReleasePage(info.releaseUrl) },
                                        modifier = Modifier.testTag("update_go_to_release_button")
                                    ) {
                                        Text(
                                            text = "Go to Release Page",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = notesMaxHeight)
                                ) {
                                    Text(
                                        text = formatCleanReleaseNotes(info.releaseNotes),
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                            .padding(12.dp)
                                    )
                                }
                            }

                            if (info.apkDownloadUrl.isNullOrBlank()) {
                                Text(
                                    text = "Direct APK download isn't attached to this release. Open the release page to download manually.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            // Action row: Update Later & Update
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onUpdateLater,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("update_later_button")
                                ) {
                                    Text("Update Later", maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        if (info.apkDownloadUrl.isNullOrBlank()) {
                                            onOpenReleasePage(info.releaseUrl)
                                            onUpdateLater()
                                        } else {
                                            onUpdateNow(info)
                                        }
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("update_now_button")
                                ) {
                                    Text(
                                        text = if (info.apkDownloadUrl.isNullOrBlank()) "Release Page" else "Update",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Small circular floating indicator anchored at the bottom-left while an update downloads,
 * verifies, awaits permission, finishes, or fails. Tapping expands a compact status card
 * with Cancel / Retry / Install / Open Settings actions without blocking browsing.
 */
@Composable
fun FloatingUpdateProgressIndicator(
    downloadState: UpdateDownloadState,
    bottomClearance: Dp,
    onInstallClick: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onRetryClick: (AppUpdateInfo) -> Unit,
    onCancelOrDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember(downloadState::class) {
        mutableStateOf(
            downloadState is UpdateDownloadState.NeedsInstallPermission ||
                downloadState is UpdateDownloadState.Failed
        )
    }

    val visible = downloadState !is UpdateDownloadState.Idle
    Box(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(start = 14.dp, bottom = bottomClearance, end = 14.dp),
        contentAlignment = Alignment.BottomStart
    ) {
        Column(
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(
                visible = visible && expanded,
                enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.92f),
                exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.92f)
            ) {
                UpdateProgressStatusCard(
                    state = downloadState,
                    onInstallClick = {
                        expanded = false
                        onInstallClick()
                    },
                    onOpenPermissionSettings = onOpenPermissionSettings,
                    onRetryClick = { info ->
                        expanded = false
                        onRetryClick(info)
                    },
                    onCancelOrDismiss = {
                        expanded = false
                        onCancelOrDismiss()
                    },
                    onCollapse = { expanded = false }
                )
            }

            AnimatedVisibility(
                visible = visible,
                enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(tween(180)),
                exit = scaleOut(tween(160)) + fadeOut(tween(150))
            ) {
                val (badgeColor, contentColor, statusDesc) = when (downloadState) {
                    is UpdateDownloadState.Downloading -> Triple(
                        MaterialTheme.colorScheme.surfaceContainerHighest,
                        MaterialTheme.colorScheme.primary,
                        "Downloading update ${downloadState.progress.percent?.let { "$it%" } ?: ""}"
                    )
                    is UpdateDownloadState.Verifying -> Triple(
                        MaterialTheme.colorScheme.surfaceContainerHighest,
                        MaterialTheme.colorScheme.primary,
                        "Verifying update package"
                    )
                    is UpdateDownloadState.ReadyToInstall -> Triple(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.onPrimaryContainer,
                        "Update ready to install"
                    )
                    is UpdateDownloadState.NeedsInstallPermission -> Triple(
                        MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer,
                        "Permission needed to install update"
                    )
                    is UpdateDownloadState.Failed -> Triple(
                        MaterialTheme.colorScheme.errorContainer,
                        MaterialTheme.colorScheme.onErrorContainer,
                        "Update download failed"
                    )
                    UpdateDownloadState.Idle -> Triple(
                        MaterialTheme.colorScheme.surfaceContainerHighest,
                        MaterialTheme.colorScheme.primary,
                        ""
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = badgeColor,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .size(52.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .clickable { expanded = !expanded }
                        .semantics { contentDescription = statusDesc }
                        .testTag("floating_update_indicator")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        when (downloadState) {
                            is UpdateDownloadState.Downloading -> {
                                val targetFrac = downloadState.progress.fraction
                                if (targetFrac != null) {
                                    val animatedProgress by animateFloatAsState(
                                        targetValue = targetFrac,
                                        animationSpec = tween(durationMillis = 160),
                                        label = "update_progress_ring"
                                    )
                                    CircularProgressIndicator(
                                        progress = { animatedProgress },
                                        strokeWidth = 3.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Text(
                                        text = "${downloadState.progress.percent ?: 0}%",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        strokeWidth = 3.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            is UpdateDownloadState.Verifying -> {
                                CircularProgressIndicator(
                                    strokeWidth = 3.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            is UpdateDownloadState.ReadyToInstall -> {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Ready to install",
                                    tint = contentColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            is UpdateDownloadState.NeedsInstallPermission -> {
                                Icon(
                                    imageVector = BreezeIcons.Update,
                                    contentDescription = "Install permission required",
                                    tint = contentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            is UpdateDownloadState.Failed -> {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = "Update failed",
                                    tint = contentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            UpdateDownloadState.Idle -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateProgressStatusCard(
    state: UpdateDownloadState,
    onInstallClick: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onRetryClick: (AppUpdateInfo) -> Unit,
    onCancelOrDismiss: () -> Unit,
    onCollapse: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        modifier = Modifier
            .widthIn(min = 240.dp, max = 320.dp)
            .testTag("floating_update_status_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val title = when (state) {
                    is UpdateDownloadState.Downloading -> "Downloading v${state.info.latestVersion}"
                    is UpdateDownloadState.Verifying -> "Verifying v${state.info.latestVersion}…"
                    is UpdateDownloadState.ReadyToInstall -> "Ready to install v${state.info.latestVersion}"
                    is UpdateDownloadState.NeedsInstallPermission -> "Allow app installs"
                    is UpdateDownloadState.Failed -> "Update failed"
                    UpdateDownloadState.Idle -> ""
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Minimize status",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            when (state) {
                is UpdateDownloadState.Downloading -> {
                    val frac = state.progress.fraction
                    if (frac != null) {
                        LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val sizeText = if (state.progress.totalBytes > 0L) {
                            "${AppUpdater.formatBytes(state.progress.downloadedBytes)} / ${AppUpdater.formatBytes(state.progress.totalBytes)}"
                        } else {
                            AppUpdater.formatBytes(state.progress.downloadedBytes)
                        }
                        Text(
                            text = sizeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = AppUpdater.formatSpeed(state.progress.speedBytesPerSec),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedButton(
                        onClick = onCancelOrDismiss,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Cancel download")
                    }
                }
                is UpdateDownloadState.Verifying -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "Checking file integrity and signing certificate…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is UpdateDownloadState.ReadyToInstall -> {
                    Text(
                        text = "Download verified. Tap Install to open Android's installer. Your bookmarks, history, and settings stay intact.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onCancelOrDismiss,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Dismiss")
                        }
                        Button(
                            onClick = onInstallClick,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Install")
                        }
                    }
                }
                is UpdateDownloadState.NeedsInstallPermission -> {
                    Text(
                        text = "Enable 'Install unknown apps' for Breeze Browser in Settings, then return and tap Install.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onOpenPermissionSettings,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Settings", maxLines = 1)
                        }
                        Button(
                            onClick = onInstallClick,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Install", maxLines = 1)
                        }
                    }
                    TextButton(onClick = onCancelOrDismiss, modifier = Modifier.align(Alignment.End)) {
                        Text("Cancel")
                    }
                }
                is UpdateDownloadState.Failed -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onCancelOrDismiss,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Dismiss")
                        }
                        if (state.canRetry) {
                            FilledTonalButton(
                                onClick = { onRetryClick(state.info) },
                                shape = CircleShape,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry")
                            }
                        }
                    }
                }
                UpdateDownloadState.Idle -> Unit
            }
        }
    }
}

private fun formatCleanReleaseNotes(raw: String): String {
    return raw.lineSequence()
        .map { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("### ") -> trimmed.removePrefix("### ").trim()
                trimmed.startsWith("## ") -> trimmed.removePrefix("## ").trim()
                trimmed.startsWith("# ") -> trimmed.removePrefix("# ").trim()
                trimmed.startsWith("- ") -> "• ${trimmed.removePrefix("- ").replace("**", "").replace("`", "")}"
                trimmed.startsWith("* ") -> "• ${trimmed.removePrefix("* ").replace("**", "").replace("`", "")}"
                else -> trimmed.replace("**", "").replace("`", "")
            }
        }
        .joinToString("\n")
        .trim()
        .ifBlank { "Performance improvements and bug fixes." }
}
