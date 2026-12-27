package app.breeze.browser.ui.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import app.breeze.browser.browser.privacy.GlobalPrivacyDashboardSummary
import app.breeze.browser.browser.privacy.MixedContentPolicy
import app.breeze.browser.browser.privacy.PrivacyCapabilityMatrix
import app.breeze.browser.browser.privacy.PrivacyPreset
import app.breeze.browser.browser.privacy.PrivacySettingsConfig
import app.breeze.browser.browser.privacy.PrivacyStatsSnapshot
import app.breeze.browser.browser.privacy.PrivacySubSection
import app.breeze.browser.browser.privacy.PrivacySupportStatus
import app.breeze.browser.browser.privacy.ReferrerPolicyMode
import app.breeze.browser.browser.privacy.SitePrivacyOverride
import app.breeze.browser.browser.privacy.WebViewPrivacyManager
import app.breeze.browser.browser.security.VaultStatus
import app.breeze.browser.data.ExtraSettingsState
import app.breeze.browser.data.SiteConfig

/**
 * Compact, categorized Material 3 Privacy & Security UI.
 * Strict layout hygiene: 1 title + 1 concise status subtitle + 1 trailing control per row.
 * Never duplicates Ad-Blocker "Ads blocked" totals.
 */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.privacySettingsItems(
    activeSub: PrivacySubSection?,
    onSelectSub: (PrivacySubSection) -> Unit,
    privacyConfig: PrivacySettingsConfig,
    privacyStats: PrivacyStatsSnapshot,
    httpsOnlyMode: Boolean,
    globalJsEnabled: Boolean,
    incognitoTabCount: Int,
    vaultStatus: VaultStatus,
    lastCleanupAtMs: Long,
    currentSiteHost: String,
    currentSiteConfig: SiteConfig?,
    extraSettings: ExtraSettingsState,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onToggleGlobalJs: (Boolean) -> Unit,
    onSetSiteJs: (String, Boolean) -> Unit,
    onUpdatePrivacyConfig: (PrivacySettingsConfig) -> Unit,
    onResetPrivacyStats: () -> Unit,
    onUpdateExtraSettings: (ExtraSettingsState) -> Unit,
    onOpenPasswordsSection: () -> Unit,
    onOpenSiteSettingsSection: () -> Unit,
    onClearBrowsingData: () -> Unit,
    onShowAddExceptionDialog: () -> Unit
) {
    when (activeSub) {
        null -> {
            val dashboard = GlobalPrivacyDashboardSummary.build(
                config = privacyConfig,
                stats = privacyStats,
                httpsOnlyMode = httpsOnlyMode,
                incognitoTabCount = incognitoTabCount,
                appLockEnabled = extraSettings.appLockEnabled,
                vaultStatus = vaultStatus,
                lastCleanupAtMs = lastCleanupAtMs
            )
            item {
                PrivacySummaryStrip(
                    dashboard = dashboard,
                    onResetStats = onResetPrivacyStats,
                    onOpenPreset = { onSelectSub(PrivacySubSection.PRIVACY_LEVEL) }
                )
            }
            item {
                PrivacyCardGroup(title = "Categories") {
                    val items = listOf(
                        PrivacySubSection.PRIVACY_LEVEL to "${privacyConfig.preset.title} preset",
                        PrivacySubSection.TRACKING_PROTECTION to if (privacyConfig.urlCleanerEnabled) "Cleaner active · ${privacyStats.paramsRemoved} cleaned" else "Cleaner paused",
                        PrivacySubSection.FINGERPRINTING_NETWORK to if (httpsOnlyMode) "HTTPS-Only" else "HTTP allowed",
                        PrivacySubSection.CONNECTIONS_DATA to if (privacyConfig.blockThirdPartyCookies) "3P cookies blocked" else "Standard cookies"
                    )
                    items.forEachIndexed { idx, (sub, statusText) ->
                        PrivacyCompactNavRow(
                            title = sub.title,
                            subtitle = "${sub.subtitle} · $statusText",
                            showDivider = idx < items.lastIndex,
                            onClick = { onSelectSub(sub) }
                        )
                    }
                }
            }
            item {
                PrivacyCardGroup(title = "Quick Actions") {
                    PrivacyCompactNavRow(
                        title = "Site settings & permissions",
                        subtitle = "Manage per-site data, cookies, popups & permissions",
                        showDivider = true,
                        onClick = onOpenSiteSettingsSection
                    )
                    PrivacyCompactNavRow(
                        title = "Clear browsing data",
                        subtitle = "Last cleanup: ${dashboard.lastCleanupLabel}",
                        showDivider = false,
                        onClick = onClearBrowsingData
                    )
                }
            }
        }

        PrivacySubSection.PRIVACY_LEVEL -> {
            item {
                PrivacyCardGroup(title = "Preset") {
                    PrivacyPreset.entries.forEachIndexed { idx, preset ->
                        val selected = privacyConfig.preset == preset
                        PrivacyCompactRadioRow(
                            title = preset.title,
                            subtitle = preset.subtitle,
                            selected = selected,
                            showDivider = idx < PrivacyPreset.entries.lastIndex,
                            onClick = { onUpdatePrivacyConfig(privacyConfig.withPreset(preset)) }
                        )
                    }
                }
            }
            if (currentSiteHost.isNotBlank()) {
                val normHost = privacyConfig.normalizeHostKey(currentSiteHost)
                val siteOv = privacyConfig.perSiteOverrides[normHost]
                item {
                    PrivacyCardGroup(title = "This Site ($normHost)") {
                        PrivacyCompactSwitchRow(
                            title = "Allow HTTP on this site",
                            subtitle = if (siteOv?.allowHttp == true) "HTTPS-Only skipped here" else "Upgrades to HTTPS",
                            checked = siteOv?.allowHttp == true,
                            showDivider = true,
                            onCheckedChange = { allow ->
                                val nextOv = (siteOv ?: SitePrivacyOverride(normHost)).copy(allowHttp = allow)
                                onUpdatePrivacyConfig(
                                    privacyConfig.copy(perSiteOverrides = privacyConfig.perSiteOverrides + (normHost to nextOv))
                                )
                            }
                        )
                        PrivacyCompactSwitchRow(
                            title = "Skip URL cleaner here",
                            subtitle = if (siteOv?.urlCleanerDisabled == true) "Tracking params kept" else "Tracking params cleaned",
                            checked = siteOv?.urlCleanerDisabled == true,
                            showDivider = true,
                            onCheckedChange = { skip ->
                                val nextOv = (siteOv ?: SitePrivacyOverride(normHost)).copy(urlCleanerDisabled = skip)
                                onUpdatePrivacyConfig(
                                    privacyConfig.copy(perSiteOverrides = privacyConfig.perSiteOverrides + (normHost to nextOv))
                                )
                            }
                        )
                        PrivacyCompactSwitchRow(
                            title = "Allow third-party cookies",
                            subtitle = if (siteOv?.allowThirdPartyCookies == true) "Overrides Strict/Maximum" else "Follows global preset",
                            checked = siteOv?.allowThirdPartyCookies == true,
                            showDivider = false,
                            onCheckedChange = { allow ->
                                val nextOv = (siteOv ?: SitePrivacyOverride(normHost)).copy(allowThirdPartyCookies = allow)
                                onUpdatePrivacyConfig(
                                    privacyConfig.copy(perSiteOverrides = privacyConfig.perSiteOverrides + (normHost to nextOv))
                                )
                            }
                        )
                    }
                }
            }
        }

        PrivacySubSection.TRACKING_PROTECTION -> {
            item {
                PrivacyCardGroup(title = "Tracker & Parameter Controls") {
                    PrivacyCompactStatusRow(
                        title = "Third-party trackers",
                        subtitle = "Blocked via Ad Blocker engine · ${privacyStats.trackersBlockedRef} tracked",
                        status = PrivacySupportStatus.ACTIVE,
                        showDivider = true
                    )
                    PrivacyCompactSwitchRow(
                        title = "URL tracking cleaner",
                        subtitle = "Strips utm_*, fbclid, gclid; keeps auth & payment params",
                        checked = privacyConfig.urlCleanerEnabled,
                        showDivider = true,
                        onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(urlCleanerEnabled = it)) }
                    )
                    PrivacyCompactSwitchRow(
                        title = "Global Privacy Control (GPC)",
                        subtitle = "Sends Sec-GPC: 1 on main requests (not guaranteed)",
                        checked = privacyConfig.sendGpcSignal,
                        showDivider = true,
                        onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(sendGpcSignal = it)) }
                    )
                    PrivacyCompactSwitchRow(
                        title = "Do Not Track (DNT)",
                        subtitle = "Sends DNT: 1 header on main requests (voluntary)",
                        checked = privacyConfig.sendDntSignal,
                        showDivider = false,
                        onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(sendDntSignal = it)) }
                    )
                }
            }
            item {
                val exceptions = privacyConfig.urlCleanerExceptions.sorted()
                PrivacyCardGroup(title = "URL Cleaner Exceptions (${exceptions.size})") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onShowAddExceptionDialog)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Add exception site", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Skip parameter stripping on a domain",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add exception",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    exceptions.forEachIndexed { idx, host ->
                        if (idx == 0) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = host,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = {
                                    onUpdatePrivacyConfig(
                                        privacyConfig.copy(urlCleanerExceptions = privacyConfig.urlCleanerExceptions - host)
                                    )
                                }
                            ) {
                                Icon(Icons.Rounded.Delete, "Remove exception", modifier = Modifier.size(18.dp))
                            }
                        }
                        if (idx < exceptions.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }

        PrivacySubSection.FINGERPRINTING_NETWORK -> {
            item {
                val context = LocalContext.current
                PrivacyCardGroup(title = "Network & Transport") {
                    PrivacyCompactSwitchRow(
                        title = "HTTPS-Only Mode",
                        subtitle = "Upgrades HTTP to HTTPS (skips localhost/LAN)",
                        checked = httpsOnlyMode,
                        showDivider = true,
                        onCheckedChange = onToggleHttpsOnly
                    )
                    PrivacyCompactSwitchRow(
                        title = "Block mixed content",
                        subtitle = "Sets MIXED_CONTENT_NEVER_ALLOW",
                        checked = privacyConfig.mixedContentPolicy == MixedContentPolicy.BLOCK_ALL,
                        showDivider = true,
                        onCheckedChange = { block ->
                            onUpdatePrivacyConfig(
                                privacyConfig.copy(
                                    mixedContentPolicy = if (block) MixedContentPolicy.BLOCK_ALL else MixedContentPolicy.COMPATIBILITY_ONLY
                                )
                            )
                        }
                    )
                    PrivacyCompactNavRow(
                        title = "Referrer policy",
                        subtitle = "${privacyConfig.referrerPolicy.label} (Partial · meta policy)",
                        showDivider = true,
                        onClick = {
                            val entries = ReferrerPolicyMode.entries
                            val next = entries[(privacyConfig.referrerPolicy.ordinal + 1) % entries.size]
                            onUpdatePrivacyConfig(privacyConfig.copy(referrerPolicy = next))
                        }
                    )
                    PrivacyCompactSwitchRow(
                        title = "Safe Browsing",
                        subtitle = "Uses AndroidX WebKit Safe Browsing when available",
                        checked = privacyConfig.safeBrowsingEnabled,
                        showDivider = true,
                        onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(safeBrowsingEnabled = it)) }
                    )
                    PrivacyCompactStatusRow(
                        title = "Strict SSL errors",
                        subtitle = "Always blocked with warning · never bypassed",
                        status = PrivacySupportStatus.ACTIVE,
                        showDivider = true
                    )
                    PrivacyCompactNavRow(
                        title = "DNS-over-HTTPS (DoH)",
                        subtitle = "Unavailable in WebView · open Android Private DNS",
                        showDivider = false,
                        onClick = { WebViewPrivacyManager.openSystemPrivateDnsSettings(context) }
                    )
                }
            }
            item {
                PrivacyCardGroup(title = "WebView Capability Matrix") {
                    val matrix = PrivacyCapabilityMatrix.items
                    matrix.forEachIndexed { idx, cap ->
                        PrivacyCompactStatusRow(
                            title = cap.title,
                            subtitle = cap.detail,
                            status = cap.status,
                            showDivider = idx < matrix.lastIndex
                        )
                    }
                }
            }
        }

        PrivacySubSection.CONNECTIONS_DATA -> {
            item {
                PrivacyCardGroup(title = "Cookies & Permissions") {
                    PrivacyCompactSwitchRow(
                        title = "Block third-party cookies",
                        subtitle = "Always blocked inside Incognito tabs",
                        checked = privacyConfig.blockThirdPartyCookies,
                        showDivider = true,
                        onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(blockThirdPartyCookies = it)) }
                    )
                    PrivacyCompactSwitchRow(
                        title = "Block site hardware requests",
                        subtitle = "Denies Camera, Mic & Location cleanly",
                        checked = privacyConfig.blockWebViewPermissions,
                        showDivider = true,
                        onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(blockWebViewPermissions = it)) }
                    )
                    PrivacyCompactSwitchRow(
                        title = "JavaScript (global)",
                        subtitle = "Allow websites to run JavaScript",
                        checked = globalJsEnabled,
                        showDivider = currentSiteHost.isNotBlank(),
                        onCheckedChange = onToggleGlobalJs
                    )
                    if (currentSiteHost.isNotBlank()) {
                        PrivacyCompactSwitchRow(
                            title = "JavaScript on $currentSiteHost",
                            subtitle = "Per-site override",
                            checked = currentSiteConfig?.javascriptEnabled ?: globalJsEnabled,
                            showDivider = false,
                            onCheckedChange = { onSetSiteJs(currentSiteHost, it) }
                        )
                    }
                }
            }
            item {
                PrivacyCardGroup(title = "Security") {
                    PrivacyCompactSwitchRow(
                        title = "App lock",
                        subtitle = "Require PIN or biometric on launch",
                        checked = extraSettings.appLockEnabled,
                        showDivider = true,
                        onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(appLockEnabled = it)) }
                    )
                    PrivacyCompactNavRow(
                        title = "Clear browsing data",
                        subtitle = "Last cleanup: ${GlobalPrivacyDashboardSummary.formatCleanupTime(lastCleanupAtMs)}",
                        showDivider = false,
                        onClick = onClearBrowsingData
                    )
                }
            }
            item {
                PrivacyCardGroup(title = "Data Protection") {
                    PrivacyCompactStatusRow(
                        title = "Search suggestions",
                        subtitle = "Bookmarks & recent history stay local; searches go only to your chosen engine",
                        status = PrivacySupportStatus.ACTIVE,
                        showDivider = true
                    )
                    PrivacyCompactStatusRow(
                        title = "External app launch guard",
                        subtitle = "Blocks unsafe schemes and asks before opening external apps",
                        status = PrivacySupportStatus.ACTIVE,
                        showDivider = true
                    )
                    PrivacyCompactStatusRow(
                        title = "Clipboard protection",
                        subtitle = "Copied passwords marked sensitive on Android 13+; WebView cannot block OS reads",
                        status = PrivacySupportStatus.PARTIAL,
                        showDivider = true
                    )
                    PrivacyCompactStatusRow(
                        title = "Analytics & telemetry",
                        subtitle = "Zero hidden background tracking or usage uploads",
                        status = PrivacySupportStatus.ACTIVE,
                        showDivider = false
                    )
                }
            }
        }
    }
}

@Composable
internal fun AddUrlCleanerExceptionDialog(
    initialHost: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var input by remember { mutableStateOf(initialHost) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Add URL Cleaner Exception") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                label = { Text("Domain (e.g. example.com)") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                shape = CircleShape,
                onClick = {
                    val clean = input.trim().lowercase()
                        .removePrefix("https://")
                        .removePrefix("http://")
                        .substringBefore('/')
                        .removePrefix("www.")
                    if (clean.isNotEmpty()) onConfirm(clean)
                }
            ) { Text("Add") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrivacySummaryStrip(
    dashboard: GlobalPrivacyDashboardSummary,
    onResetStats: () -> Unit,
    onOpenPreset: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "PRIVACY DASHBOARD",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.clickable(onClick = onOpenPreset)
                    ) {
                        Text(
                            text = dashboard.preset.title,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
                TextButton(onClick = onResetStats) {
                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                dashboard.allTiles.forEach { tile ->
                    PrivacyStatPill(
                        label = tile.title,
                        value = tile.value,
                        support = tile.support
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivacyStatPill(label: String, value: String, support: PrivacySupportStatus) {
    val valueColor = when (support) {
        PrivacySupportStatus.ACTIVE -> MaterialTheme.colorScheme.onSurface
        PrivacySupportStatus.PARTIAL -> Color(0xFFFBBF24)
        PrivacySupportStatus.UNAVAILABLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(modifier = Modifier.padding(end = 4.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PrivacyCardGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        ) {
            Column { content() }
        }
    }
}

@Composable
private fun PrivacyCompactNavRow(
    title: String,
    subtitle: String,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun PrivacyCompactSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    showDivider: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun PrivacyCompactRadioRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            RadioButton(selected = selected, onClick = onClick)
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun PrivacyCompactStatusRow(
    title: String,
    subtitle: String,
    status: PrivacySupportStatus,
    showDivider: Boolean
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            PrivacySupportBadge(status)
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun PrivacySupportBadge(status: PrivacySupportStatus) {
    val (bg, fg) = when (status) {
        PrivacySupportStatus.ACTIVE -> Color(0xFF14532D).copy(alpha = 0.45f) to Color(0xFF4ADE80)
        PrivacySupportStatus.PARTIAL -> Color(0xFF713F12).copy(alpha = 0.45f) to Color(0xFFFBBF24)
        PrivacySupportStatus.UNAVAILABLE -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
