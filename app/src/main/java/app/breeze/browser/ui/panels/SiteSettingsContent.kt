package app.breeze.browser.ui.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.breeze.browser.browser.privacy.PermissionDecision
import app.breeze.browser.browser.privacy.PrivacySettingsConfig
import app.breeze.browser.browser.privacy.PrivacySupportStatus
import app.breeze.browser.browser.privacy.SiteEntrySummary
import app.breeze.browser.browser.privacy.SitePermissionRecord
import app.breeze.browser.browser.privacy.SitePermissionType
import app.breeze.browser.browser.privacy.SiteSecurityValidator
import app.breeze.browser.browser.privacy.SiteSettingsManager
import app.breeze.browser.browser.privacy.SiteSettingsPolicyConfig
import app.breeze.browser.browser.privacy.SiteSettingsSubSection
import app.breeze.browser.data.SiteConfig

/**
 * Compact, monochrome-icon Material 3 Site Settings, All Sites, and Site Details UI.
 * Strict layout hygiene: 1 title + 1 concise status subtitle + 1 trailing control per row.
 * Honest WebView support labels; zero fake cookie counts or unsupported Chrome-only toggles.
 */
internal fun LazyListScope.siteSettingsItems(
    activeSub: SiteSettingsSubSection?,
    selectedSiteHost: String?,
    searchQuery: String,
    allSites: List<SiteEntrySummary>,
    siteConfigs: Map<String, SiteConfig>,
    permissionRecords: List<SitePermissionRecord>,
    sitePolicy: SiteSettingsPolicyConfig,
    privacyConfig: PrivacySettingsConfig,
    globalJsEnabled: Boolean,
    globalDesktopMode: Boolean,
    adBlockEnabled: Boolean,
    incognitoTabCount: Int,
    onSelectSub: (SiteSettingsSubSection) -> Unit,
    onSelectSiteHost: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onUpdatePolicy: (SiteSettingsPolicyConfig) -> Unit,
    onUpdatePrivacyConfig: (PrivacySettingsConfig) -> Unit,
    onToggleGlobalJs: (Boolean) -> Unit,
    onToggleGlobalDesktop: (Boolean) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onUpdateSiteConfig: (String, (SiteConfig) -> SiteConfig) -> Unit,
    onSetSitePermission: (host: String, type: SitePermissionType, decision: PermissionDecision) -> Unit,
    onResetSitePermissions: (String) -> Unit,
    onResetAllSitePermissions: () -> Unit,
    onClearSiteData: (String) -> Unit,
    onDeleteSiteCookiesBestEffort: (String) -> Unit,
    onResetSiteSettings: (String) -> Unit,
    onOpenSiteUrl: (String) -> Unit,
    onClearBrowsingData: () -> Unit,
    onEndPrivateSession: () -> Unit,
    installedAppsCount: Int = 0,
    onOpenInstalledApps: () -> Unit = {}
) {
    // 1. Site Details sub-screen
    if (selectedSiteHost != null) {
        val norm = SiteSecurityValidator.normalizeAndValidateHost(selectedSiteHost)
        val entry = allSites.firstOrNull { it.host == norm }
        val cfg = siteConfigs[norm] ?: SiteConfig(host = norm)
        val hostPerms = permissionRecords.filter {
            SiteSecurityValidator.normalizeAndValidateHost(it.host) == norm
        }

        item {
            SiteDetailsHeaderCard(
                host = norm,
                entry = entry,
                onOpenSite = { onOpenSiteUrl(SiteSecurityValidator.originForHost(norm)) }
            )
        }
        item {
            SiteGroupCard(title = "Site Overrides") {
                SiteSwitchRow(
                    title = "JavaScript",
                    subtitle = if (cfg.javascriptEnabled == null) "Using default (${if (globalJsEnabled) "Allowed" else "Blocked"})" else "Custom override",
                    checked = cfg.javascriptEnabled ?: globalJsEnabled,
                    showDivider = true,
                    onCheckedChange = { v -> onUpdateSiteConfig(norm) { it.copy(javascriptEnabled = v) } }
                )
                SiteSwitchRow(
                    title = "Third-party cookies",
                    subtitle = if (cfg.thirdPartyCookiesAllowed == null) "Following Privacy preset" else "Custom override",
                    checked = cfg.thirdPartyCookiesAllowed ?: !privacyConfig.blockThirdPartyCookies,
                    showDivider = true,
                    onCheckedChange = { v -> onUpdateSiteConfig(norm) { it.copy(thirdPartyCookiesAllowed = v) } }
                )
                SiteSwitchRow(
                    title = "Pop-ups & redirects",
                    subtitle = if (cfg.popupsAllowed == null) "Using default (${if (sitePolicy.popupsAllowedDefault) "Allowed" else "Blocked"})" else "Custom override",
                    checked = cfg.popupsAllowed ?: sitePolicy.popupsAllowedDefault,
                    showDivider = true,
                    onCheckedChange = { v -> onUpdateSiteConfig(norm) { it.copy(popupsAllowed = v) } }
                )
                SiteSwitchRow(
                    title = "Sound",
                    subtitle = if (cfg.soundAllowed == null) "Using default (${if (sitePolicy.soundAllowedDefault) "Allowed" else "Muted"})" else "Custom override",
                    checked = cfg.soundAllowed ?: sitePolicy.soundAllowedDefault,
                    showDivider = true,
                    onCheckedChange = { v -> onUpdateSiteConfig(norm) { it.copy(soundAllowed = v) } }
                )
                SiteSwitchRow(
                    title = "Automatic downloads",
                    subtitle = if (cfg.autoDownloadsAllowed == null) "Using default" else "Custom override",
                    checked = cfg.autoDownloadsAllowed ?: false,
                    showDivider = true,
                    onCheckedChange = { v -> onUpdateSiteConfig(norm) { it.copy(autoDownloadsAllowed = v) } }
                )
                SiteSwitchRow(
                    title = "Intrusive ads blocking",
                    subtitle = "Linked to Breeze Ad Blocker",
                    checked = cfg.adBlockEnabled ?: adBlockEnabled,
                    showDivider = true,
                    onCheckedChange = { v -> onUpdateSiteConfig(norm) { it.copy(adBlockEnabled = v) } }
                )
                SiteSwitchRow(
                    title = "Desktop site",
                    subtitle = if (cfg.desktopSite == null) "Using global default" else "Custom override",
                    checked = cfg.desktopSite ?: globalDesktopMode,
                    showDivider = false,
                    onCheckedChange = { v -> onUpdateSiteConfig(norm) { it.copy(desktopSite = v) } }
                )
            }
        }
        item {
            SiteGroupCard(title = "Permissions") {
                val editableTypes = listOf(
                    SitePermissionType.LOCATION,
                    SitePermissionType.CAMERA,
                    SitePermissionType.MICROPHONE,
                    SitePermissionType.NOTIFICATIONS,
                    SitePermissionType.PROTECTED_CONTENT,
                    SitePermissionType.EXTERNAL_APPS
                )
                editableTypes.forEachIndexed { idx, type ->
                    val currentDecision = hostPerms.firstOrNull { it.permission == type }?.decision
                        ?: sitePolicy.defaultFor(type)
                    SiteCycleRow(
                        title = type.title,
                        valueLabel = currentDecision.label,
                        subtitle = if (type.supportStatus == PrivacySupportStatus.PARTIAL) "Partial WebView support" else "Tap to cycle",
                        showDivider = idx < editableTypes.lastIndex,
                        onClick = {
                            val entries = PermissionDecision.entries
                            val next = entries[(currentDecision.ordinal + 1) % entries.size]
                            onSetSitePermission(norm, type, next)
                        }
                    )
                }
            }
        }
        item {
            SiteDetailsDestructiveGroup(
                host = norm,
                onClearSiteData = { onClearSiteData(norm) },
                onDeleteCookies = { onDeleteSiteCookiesBestEffort(norm) },
                onResetPermissions = { onResetSitePermissions(norm) },
                onResetSettings = { onResetSiteSettings(norm) }
            )
        }
        return
    }

    // 2. Category sub-screens or top-level Site Settings
    when (activeSub) {
        null -> {
            item {
                SiteGroupCard(title = "Site Settings") {
                    SiteNavRow(
                        title = SiteSettingsSubSection.ALL_SITES.title,
                        subtitle = "${allSites.size} site${if (allSites.size == 1) "" else "s"} · Search, data & overrides",
                        showDivider = true,
                        onClick = { onSelectSub(SiteSettingsSubSection.ALL_SITES) }
                    )
                    SiteNavRow(
                        title = SiteSettingsSubSection.CONTENT_SETTINGS.title,
                        subtitle = "3P cookies, JS, pop-ups, sound & ads",
                        showDivider = true,
                        onClick = { onSelectSub(SiteSettingsSubSection.CONTENT_SETTINGS) }
                    )
                    SiteNavRow(
                        title = SiteSettingsSubSection.PERMISSIONS.title,
                        subtitle = "${permissionRecords.size} custom site rule${if (permissionRecords.size == 1) "" else "s"}",
                        showDivider = true,
                        onClick = { onSelectSub(SiteSettingsSubSection.PERMISSIONS) }
                    )
                    SiteNavRow(
                        title = SiteSettingsSubSection.BEHAVIOR_CLEANUP.title,
                        subtitle = if (sitePolicy.clearOnExitEnabled && sitePolicy.clearOnExit.anySelected) "Clear on Exit active" else "Desktop site & auto-cleanup",
                        showDivider = true,
                        onClick = { onSelectSub(SiteSettingsSubSection.BEHAVIOR_CLEANUP) }
                    )
                    SiteNavRow(
                        title = "Installed web apps",
                        subtitle = if (installedAppsCount == 0) {
                            "No web apps installed"
                        } else {
                            "$installedAppsCount installed · Icons, permissions & data"
                        },
                        showDivider = false,
                        onClick = onOpenInstalledApps
                    )
                }
            }
            item {
                val isolated = remember { SiteSettingsManager.isPrivateProfileIsolationSupported() }
                SiteGroupCard(title = "Private Browsing") {
                    SiteStatusRow(
                        title = "Session isolation",
                        subtitle = if (isolated) {
                            "Isolated WebView profile active (MULTI_PROFILE)"
                        } else {
                            "Fallback mode: this WebView shares cookies with normal tabs"
                        },
                        status = if (isolated) PrivacySupportStatus.ACTIVE else PrivacySupportStatus.PARTIAL,
                        showDivider = incognitoTabCount > 0
                    )
                    if (incognitoTabCount > 0) {
                        SiteActionRow(
                            title = "End private session ($incognitoTabCount tab${if (incognitoTabCount == 1) "" else "s"})",
                            subtitle = if (isolated) "Close tabs & wipe isolated private data" else "Close all private tabs now",
                            isDestructive = true,
                            showDivider = false,
                            onClick = onEndPrivateSession
                        )
                    }
                }
            }
        }

        SiteSettingsSubSection.ALL_SITES -> {
            val filtered = allSites.filter {
                val q = searchQuery.trim().lowercase()
                q.isEmpty() || it.host.contains(q)
            }
            item {
                SiteSearchBar(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange
                )
            }
            item {
                SiteGroupCard(title = "Stored & Visited Sites (${filtered.size})") {
                    if (filtered.isEmpty()) {
                        Text(
                            text = if (searchQuery.isBlank()) "No sites recorded yet." else "No matching domains.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        filtered.forEachIndexed { idx, site ->
                            AllSitesRow(
                                entry = site,
                                showDivider = idx < filtered.lastIndex,
                                onClick = { onSelectSiteHost(site.host) },
                                onQuickDelete = { onClearSiteData(site.host) }
                            )
                        }
                    }
                }
            }
            item {
                SiteGroupCard(title = "Global Cleanup") {
                    SiteActionRow(
                        title = "Delete browsing data",
                        subtitle = "History, cache, cookies, storage & permissions",
                        isDestructive = true,
                        showDivider = false,
                        onClick = onClearBrowsingData
                    )
                }
            }
        }

        SiteSettingsSubSection.CONTENT_SETTINGS -> {
            item {
                SiteGroupCard(title = "Content Controls") {
                    SiteSwitchRow(
                        title = "Block third-party cookies",
                        subtitle = "Enforced via CookieManager (always on in private tabs)",
                        checked = privacyConfig.blockThirdPartyCookies,
                        showDivider = true,
                        onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(blockThirdPartyCookies = it)) }
                    )
                    SiteSwitchRow(
                        title = "JavaScript",
                        subtitle = "Allow websites to run scripts",
                        checked = globalJsEnabled,
                        showDivider = true,
                        onCheckedChange = onToggleGlobalJs
                    )
                    SiteSwitchRow(
                        title = "Pop-ups and redirects",
                        subtitle = if (sitePolicy.popupsAllowedDefault) "Sites may open pop-ups" else "Blocked by default",
                        checked = sitePolicy.popupsAllowedDefault,
                        showDivider = true,
                        onCheckedChange = { onUpdatePolicy(sitePolicy.copy(popupsAllowedDefault = it)) }
                    )
                    SiteSwitchRow(
                        title = "Sound",
                        subtitle = if (sitePolicy.soundAllowedDefault) "Sites may play audio" else "Muted by default",
                        checked = sitePolicy.soundAllowedDefault,
                        showDivider = true,
                        onCheckedChange = { onUpdatePolicy(sitePolicy.copy(soundAllowedDefault = it)) }
                    )
                    SiteSwitchRow(
                        title = "Intrusive ads blocking",
                        subtitle = "Integrated with Breeze Ad Blocker engine",
                        checked = adBlockEnabled,
                        showDivider = false,
                        onCheckedChange = onToggleAdBlock
                    )
                }
            }
        }

        SiteSettingsSubSection.PERMISSIONS -> {
            item {
                SiteGroupCard(title = "Supported Permissions") {
                    SitePermissionType.entries.forEachIndexed { idx, type ->
                        val decision = sitePolicy.defaultFor(type)
                        val supportNote = if (type.supportStatus == PrivacySupportStatus.PARTIAL) " · Partial" else ""
                        SiteCycleRow(
                            title = type.title,
                            valueLabel = decision.label,
                            subtitle = "${type.subtitle}$supportNote",
                            showDivider = idx < SitePermissionType.entries.lastIndex,
                            onClick = {
                                val entries = PermissionDecision.entries
                                val next = entries[(decision.ordinal + 1) % entries.size]
                                onUpdatePolicy(sitePolicy.withDefault(type, next))
                            }
                        )
                    }
                }
            }
            item {
                SiteGroupCard(title = "Reset") {
                    SiteActionRow(
                        title = "Reset all site permissions",
                        subtitle = "Clears ${permissionRecords.size} saved site rules (OS permissions unchanged)",
                        isDestructive = true,
                        showDivider = false,
                        onClick = onResetAllSitePermissions
                    )
                }
            }
        }

        SiteSettingsSubSection.BEHAVIOR_CLEANUP -> {
            item {
                SiteGroupCard(title = "Behavior & Security") {
                    SiteSwitchRow(
                        title = "Desktop site (global)",
                        subtitle = "Request desktop user-agent by default",
                        checked = globalDesktopMode,
                        showDivider = true,
                        onCheckedChange = onToggleGlobalDesktop
                    )
                    SiteSwitchRow(
                        title = "Warn on suspicious downloads",
                        subtitle = "Flags APK/executable, double extensions & mismatches",
                        checked = sitePolicy.warnSuspiciousDownloads,
                        showDivider = true,
                        onCheckedChange = { onUpdatePolicy(sitePolicy.copy(warnSuspiciousDownloads = it)) }
                    )
                    SiteSwitchRow(
                        title = "Auto-remove unused permissions",
                        subtitle = "Prunes inactive site rules after ${sitePolicy.unusedPermissionDays} days",
                        checked = sitePolicy.autoRemoveUnusedPermissions,
                        showDivider = false,
                        onCheckedChange = { onUpdatePolicy(sitePolicy.copy(autoRemoveUnusedPermissions = it)) }
                    )
                    if (sitePolicy.autoRemoveUnusedPermissions) {
                        val dayOptions = listOf(30, 60, 90)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            dayOptions.forEach { days ->
                                val selected = sitePolicy.unusedPermissionDays == days
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { onUpdatePolicy(sitePolicy.copy(unusedPermissionDays = days)) }
                                ) {
                                    Text(
                                        text = "$days days",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item {
                val coe = sitePolicy.clearOnExit
                SiteGroupCard(title = "Clear on Exit (best-effort)") {
                    SiteSwitchRow(
                        title = "Enable Clear on Exit",
                        subtitle = if (sitePolicy.clearOnExitEnabled) "Clears selected data when closing Breeze" else "Disabled",
                        checked = sitePolicy.clearOnExitEnabled,
                        showDivider = true,
                        onCheckedChange = { onUpdatePolicy(sitePolicy.copy(clearOnExitEnabled = it)) }
                    )
                    SiteSwitchRow(
                        title = "History",
                        subtitle = "Clear history when closing Breeze",
                        checked = coe.history,
                        showDivider = true,
                        onCheckedChange = { onUpdatePolicy(sitePolicy.copy(clearOnExit = coe.copy(history = it))) }
                    )
                    SiteSwitchRow(
                        title = "Open tabs",
                        subtitle = "Close open tabs when exiting Breeze",
                        checked = coe.openTabs,
                        showDivider = true,
                        onCheckedChange = { onUpdatePolicy(sitePolicy.copy(clearOnExit = coe.copy(openTabs = it))) }
                    )
                    SiteSwitchRow(
                        title = "Cache",
                        subtitle = "Clear cached images and files",
                        checked = coe.cache,
                        showDivider = true,
                        onCheckedChange = { onUpdatePolicy(sitePolicy.copy(clearOnExit = coe.copy(cache = it))) }
                    )
                    SiteSwitchRow(
                        title = "Cookies",
                        subtitle = "Wipe cookies globally on exit",
                        checked = coe.cookies,
                        showDivider = true,
                        onCheckedChange = { onUpdatePolicy(sitePolicy.copy(clearOnExit = coe.copy(cookies = it))) }
                    )
                    SiteSwitchRow(
                        title = "Site storage",
                        subtitle = "Clear WebStorage and form inputs",
                        checked = coe.storage,
                        showDivider = true,
                        onCheckedChange = { onUpdatePolicy(sitePolicy.copy(clearOnExit = coe.copy(storage = it))) }
                    )
                    SiteSwitchRow(
                        title = "Site permissions",
                        subtitle = "Reset saved Breeze site rules on exit",
                        checked = coe.permissions,
                        showDivider = false,
                        onCheckedChange = { onUpdatePolicy(sitePolicy.copy(clearOnExit = coe.copy(permissions = it))) }
                    )
                }
            }
            item {
                SiteGroupCard(title = "Not Exposed (WebView Limits)") {
                    SiteSecurityValidator.unsupportedChromeOnlyControls.forEachIndexed { idx, label ->
                        SiteStatusRow(
                            title = label,
                            subtitle = "Unavailable in Android System WebView",
                            status = PrivacySupportStatus.UNAVAILABLE,
                            showDivider = idx < SiteSecurityValidator.unsupportedChromeOnlyControls.lastIndex
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SiteDetailsHeaderCard(
    host: String,
    entry: SiteEntrySummary?,
    onOpenSite: () -> Unit
) {
    val storageLabel = when {
        entry == null -> "No stored data detected"
        entry.hasStorageOrigin && entry.storageUsageBytes > 0L ->
            "Storage: ${SiteSettingsManager.formatStorageBytes(entry.storageUsageBytes)}"
        entry.hasStorageOrigin -> "Storage origin present (0 B reported)"
        else -> "No WebStorage origin"
    }
    val cookieLabel = when {
        entry?.hasCookieHeader == true -> "Cookies present (count unavailable in WebView)"
        else -> "No visible cookies (HttpOnly cannot be listed)"
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SiteLetterAvatar(host = host)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(host, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(storageLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(cookieLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onOpenSite) { Text("Open") }
        }
    }
}

@Composable
private fun SiteDetailsDestructiveGroup(
    host: String,
    onClearSiteData: () -> Unit,
    onDeleteCookies: () -> Unit,
    onResetPermissions: () -> Unit,
    onResetSettings: () -> Unit
) {
    var confirmAction by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }

    SiteGroupCard(title = "Scoped Actions") {
        SiteActionRow(
            title = "Clear site data",
            subtitle = "Deletes WebStorage & expires visible cookies",
            isDestructive = true,
            showDivider = true,
            onClick = { confirmAction = Triple("Clear site data?", "Clear WebStorage and expire visible cookies for $host. Hidden HttpOnly cookies require a global wipe.", onClearSiteData) }
        )
        SiteActionRow(
            title = "Delete cookies (best-effort)",
            subtitle = "WebView cannot enumerate HttpOnly cookies",
            isDestructive = false,
            showDivider = true,
            onClick = { confirmAction = Triple("Delete visible cookies?", "Attempt to expire visible cookies for $host.", onDeleteCookies) }
        )
        SiteActionRow(
            title = "Reset site permissions",
            subtitle = "Restore default Ask/Block rules for $host",
            isDestructive = false,
            showDivider = true,
            onClick = { confirmAction = Triple("Reset permissions?", "Reset Breeze site permissions for $host.", onResetPermissions) }
        )
        SiteActionRow(
            title = "Reset site settings",
            subtitle = "Remove JS, cookie, pop-up, sound & desktop overrides",
            isDestructive = false,
            showDivider = false,
            onClick = { confirmAction = Triple("Reset settings?", "Clear all custom overrides for $host.", onResetSettings) }
        )
    }

    confirmAction?.let { (title, body, action) ->
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(title) },
            text = { Text(body, style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                Button(
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    onClick = { action(); confirmAction = null }
                ) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { confirmAction = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AllSitesRow(
    entry: SiteEntrySummary,
    showDivider: Boolean,
    onClick: () -> Unit,
    onQuickDelete: () -> Unit
) {
    val parts = buildList {
        if (entry.hasStorageOrigin && entry.storageUsageBytes > 0L) add(SiteSettingsManager.formatStorageBytes(entry.storageUsageBytes))
        else if (entry.hasStorageOrigin) add("Storage")
        if (entry.hasCookieHeader) add("Cookies")
        if (entry.permissions.isNotEmpty()) add("${entry.permissions.size} perm")
        if (entry.hasOverrides) add("Custom")
    }
    val summary = if (parts.isEmpty()) "No stored data reported" else parts.joinToString(" · ")
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SiteLetterAvatar(host = entry.host)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.host, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onQuickDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "Clear site data for ${entry.host}", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
        if (showDivider) {
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun SiteLetterAvatar(host: String) {
    val letter = host.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SiteSearchBar(query: String, onQueryChange: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text("Search domains...", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SiteGroupCard(title: String, content: @Composable () -> Unit) {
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
private fun SiteNavRow(title: String, subtitle: String, showDivider: Boolean, onClick: () -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        if (showDivider) HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun SiteSwitchRow(title: String, subtitle: String, checked: Boolean, showDivider: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
        if (showDivider) HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun SiteCycleRow(title: String, valueLabel: String, subtitle: String, showDivider: Boolean, onClick: () -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
        if (showDivider) HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun SiteActionRow(title: String, subtitle: String, isDestructive: Boolean, showDivider: Boolean, onClick: () -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (showDivider) HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun SiteStatusRow(title: String, subtitle: String, status: PrivacySupportStatus, showDivider: Boolean) {
    val (bg, fg) = when (status) {
        PrivacySupportStatus.ACTIVE -> Color(0xFF14532D).copy(alpha = 0.45f) to Color(0xFF4ADE80)
        PrivacySupportStatus.PARTIAL -> Color(0xFF713F12).copy(alpha = 0.45f) to Color(0xFFFBBF24)
        PrivacySupportStatus.UNAVAILABLE -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(shape = CircleShape, color = bg) {
                Text(
                    text = status.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = fg,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        if (showDivider) HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
    }
}
