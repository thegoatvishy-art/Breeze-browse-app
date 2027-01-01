package app.breeze.browser.ui.panels

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.breeze.browser.browser.privacy.BlockedDomainSummary
import app.breeze.browser.browser.privacy.BlockedRequestCategory
import app.breeze.browser.browser.privacy.BlockedRequestEntry
import app.breeze.browser.browser.privacy.GlobalPrivacyDashboardSummary
import app.breeze.browser.browser.privacy.MixedContentPolicy
import app.breeze.browser.browser.privacy.PermissionDecision
import app.breeze.browser.browser.privacy.PrivacyCapabilityMatrix
import app.breeze.browser.browser.privacy.PrivacyDashboardMetrics
import app.breeze.browser.browser.privacy.PrivacyPreset
import app.breeze.browser.browser.privacy.PrivacySettingsConfig
import app.breeze.browser.browser.privacy.PrivacyStatsSnapshot
import app.breeze.browser.browser.privacy.PrivacySubSection
import app.breeze.browser.browser.privacy.PrivacySupportStatus
import app.breeze.browser.browser.privacy.ReferrerPolicyMode
import app.breeze.browser.browser.privacy.SitePermissionType
import app.breeze.browser.browser.privacy.SitePrivacyOverride
import app.breeze.browser.browser.privacy.SiteSettingsPolicyConfig
import app.breeze.browser.browser.privacy.WebViewPrivacyManager
import app.breeze.browser.browser.security.VaultStatus
import app.breeze.browser.data.ExtraSettingsState
import app.breeze.browser.data.SiteConfig
import app.breeze.browser.ui.components.BreezeIcons

/**
 * Redesigned Material 3 / Material You Privacy & Security UI.
 * Minimal, compact, responsive across mobile and wide laptop/tablet screens.
 * Strictly surfaces real recorded blocking stats and honest WebView capabilities.
 */
internal fun LazyListScope.privacySettingsItems(
    activeSub: PrivacySubSection?,
    onSelectSub: (PrivacySubSection) -> Unit,
    privacyConfig: PrivacySettingsConfig,
    privacyStats: PrivacyStatsSnapshot,
    httpsOnlyMode: Boolean,
    globalJsEnabled: Boolean,
    adBlockEnabled: Boolean = true,
    sitePolicy: SiteSettingsPolicyConfig = SiteSettingsPolicyConfig(),
    onUpdateSitePolicy: (SiteSettingsPolicyConfig) -> Unit = {},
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
            item(key = "privacy_overview_root") {
                PrivacyOverviewContent(
                    privacyConfig = privacyConfig,
                    privacyStats = privacyStats,
                    httpsOnlyMode = httpsOnlyMode,
                    globalJsEnabled = globalJsEnabled,
                    adBlockEnabled = adBlockEnabled,
                    sitePolicy = sitePolicy,
                    onUpdateSitePolicy = onUpdateSitePolicy,
                    lastCleanupAtMs = lastCleanupAtMs,
                    currentSiteHost = currentSiteHost,
                    currentSiteConfig = currentSiteConfig,
                    extraSettings = extraSettings,
                    onOpenDashboard = { onSelectSub(PrivacySubSection.PRIVACY_DASHBOARD) },
                    onOpenCompatibility = { onSelectSub(PrivacySubSection.WEBVIEW_COMPATIBILITY) },
                    onOpenSiteSettings = onOpenSiteSettingsSection,
                    onClearBrowsingData = onClearBrowsingData,
                    onToggleHttpsOnly = onToggleHttpsOnly,
                    onToggleGlobalJs = onToggleGlobalJs,
                    onUpdatePrivacyConfig = onUpdatePrivacyConfig,
                    onUpdateExtraSettings = onUpdateExtraSettings
                )
            }
        }

        PrivacySubSection.PRIVACY_DASHBOARD -> {
            item(key = "privacy_dashboard_page") {
                PrivacyDashboardPage(
                    privacyConfig = privacyConfig,
                    privacyStats = privacyStats,
                    httpsOnlyMode = httpsOnlyMode,
                    adBlockEnabled = adBlockEnabled,
                    onResetStats = onResetPrivacyStats,
                    onOpenPrivacyLevel = { onSelectSub(PrivacySubSection.PRIVACY_LEVEL) }
                )
            }
        }

        PrivacySubSection.PRIVACY_LEVEL -> {
            item(key = "privacy_level_page") {
                PrivacyResponsiveContainer {
                    PrivacyCardGroup(title = "Privacy Level") {
                        PrivacyPreset.entries.forEachIndexed { idx, preset ->
                            val selected = privacyConfig.preset == preset
                            PrivacyCompactRadioRow(
                                title = preset.title,
                                subtitle = preset.shortSummary(),
                                selected = selected,
                                showDivider = idx < PrivacyPreset.entries.lastIndex,
                                testTag = "privacy_preset_${preset.name.lowercase()}",
                                onClick = { onUpdatePrivacyConfig(privacyConfig.withPreset(preset)) }
                            )
                        }
                    }
                    if (currentSiteHost.isNotBlank()) {
                        val normHost = privacyConfig.normalizeHostKey(currentSiteHost)
                        val siteOv = privacyConfig.perSiteOverrides[normHost]
                        PrivacyCardGroup(title = "This Site · $normHost") {
                            PrivacyCompactSwitchRow(
                                title = "Allow HTTP",
                                subtitle = if (siteOv?.allowHttp == true) "HTTPS-Only skipped" else "Upgrades to HTTPS",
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
                                title = "Skip URL cleaner",
                                subtitle = if (siteOv?.urlCleanerDisabled == true) "Params kept" else "Params stripped",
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
                                title = "Allow 3rd-party cookies",
                                subtitle = if (siteOv?.allowThirdPartyCookies == true) "Overrides preset" else "Follows preset",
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
        }

        PrivacySubSection.FINGERPRINTING_NETWORK,
        PrivacySubSection.TRACKING_PROTECTION,
        PrivacySubSection.CONNECTIONS_DATA -> {
            item(key = "privacy_network_page_${activeSub.name}") {
                PrivacyResponsiveContainer {
                    PrivacyControlsSections(
                        privacyConfig = privacyConfig,
                        httpsOnlyMode = httpsOnlyMode,
                        globalJsEnabled = globalJsEnabled,
                        sitePolicy = sitePolicy,
                        extraSettings = extraSettings,
                        onToggleHttpsOnly = onToggleHttpsOnly,
                        onToggleGlobalJs = onToggleGlobalJs,
                        onUpdatePrivacyConfig = onUpdatePrivacyConfig,
                        onUpdateSitePolicy = onUpdateSitePolicy,
                        onUpdateExtraSettings = onUpdateExtraSettings
                    )
                    if (currentSiteHost.isNotBlank()) {
                        PrivacyCardGroup(title = "Current Site · $currentSiteHost") {
                            PrivacyCompactSwitchRow(
                                title = "JavaScript",
                                subtitle = "Per-site override",
                                checked = currentSiteConfig?.javascriptEnabled ?: globalJsEnabled,
                                showDivider = false,
                                onCheckedChange = { onSetSiteJs(currentSiteHost, it) }
                            )
                        }
                    }
                    PrivacyCardGroup(title = "Tracking & Exceptions") {
                        PrivacyCompactSwitchRow(
                            title = "URL tracking cleaner",
                            subtitle = "${privacyStats.paramsRemoved} params removed",
                            checked = privacyConfig.urlCleanerEnabled,
                            showDivider = true,
                            onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(urlCleanerEnabled = it)) }
                        )
                        PrivacyCompactSwitchRow(
                            title = "Global Privacy Control (GPC)",
                            subtitle = "Sends Sec-GPC: 1 header",
                            checked = privacyConfig.sendGpcSignal,
                            showDivider = true,
                            onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(sendGpcSignal = it)) }
                        )
                        PrivacyCompactSwitchRow(
                            title = "Do Not Track (DNT)",
                            subtitle = "Sends DNT: 1 header",
                            checked = privacyConfig.sendDntSignal,
                            showDivider = true,
                            onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(sendDntSignal = it)) }
                        )
                        PrivacyCompactNavRow(
                            title = "URL cleaner exceptions",
                            subtitle = "${privacyConfig.urlCleanerExceptions.size} domains",
                            showDivider = false,
                            onClick = onShowAddExceptionDialog
                        )
                    }
                }
            }
        }

        PrivacySubSection.WEBVIEW_COMPATIBILITY -> {
            item(key = "privacy_compat_page") {
                PrivacyCompatibilityPage(
                    privacyConfig = privacyConfig,
                    privacyStats = privacyStats,
                    onUpdatePrivacyConfig = onUpdatePrivacyConfig,
                    onShowAddExceptionDialog = onShowAddExceptionDialog
                )
            }
        }
    }
}

@Composable
private fun PrivacyResponsiveContainer(
    maxWidth: Dp = 680.dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = maxWidth),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun PrivacyOverviewContent(
    privacyConfig: PrivacySettingsConfig,
    privacyStats: PrivacyStatsSnapshot,
    httpsOnlyMode: Boolean,
    globalJsEnabled: Boolean,
    adBlockEnabled: Boolean,
    sitePolicy: SiteSettingsPolicyConfig,
    onUpdateSitePolicy: (SiteSettingsPolicyConfig) -> Unit,
    lastCleanupAtMs: Long,
    currentSiteHost: String,
    currentSiteConfig: SiteConfig?,
    extraSettings: ExtraSettingsState,
    onOpenDashboard: () -> Unit,
    onOpenCompatibility: () -> Unit,
    onOpenSiteSettings: () -> Unit,
    onClearBrowsingData: () -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onToggleGlobalJs: (Boolean) -> Unit,
    onUpdatePrivacyConfig: (PrivacySettingsConfig) -> Unit,
    onUpdateExtraSettings: (ExtraSettingsState) -> Unit
) {
    val metrics = remember(privacyConfig, privacyStats, httpsOnlyMode, adBlockEnabled) {
        WebViewPrivacyManager.readDashboardMetrics(
            config = privacyConfig,
            httpsOnlyMode = httpsOnlyMode,
            adBlockEnabled = adBlockEnabled
        )
    }
    var privacyLevelExpanded by remember { mutableStateOf(false) }

    PrivacyResponsiveContainer {
        // 1. Top Privacy Dashboard Entry Card
        PrivacyDashboardEntryCard(
            metrics = metrics,
            preset = privacyConfig.preset,
            onClick = onOpenDashboard
        )

        // 2. Privacy Level — expands inline to reveal all 3 selectable presets
        PrivacyCardGroup(title = null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable { privacyLevelExpanded = !privacyLevelExpanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("privacy_level_header"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = BreezeIcons.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Privacy Level",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = privacyConfig.preset.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Icon(
                    imageVector = if (privacyLevelExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (privacyLevelExpanded) "Collapse privacy levels" else "Expand privacy levels",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
            AnimatedVisibility(
                visible = privacyLevelExpanded,
                enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    PrivacyPreset.entries.forEachIndexed { idx, preset ->
                        PrivacyCompactDivider()
                        val selected = privacyConfig.preset == preset
                        PrivacyCompactRadioRow(
                            title = preset.title,
                            subtitle = preset.shortSummary(),
                            selected = selected,
                            showDivider = false,
                            testTag = "privacy_preset_${preset.name.lowercase()}",
                            onClick = { onUpdatePrivacyConfig(privacyConfig.withPreset(preset)) }
                        )
                    }
                }
            }
        }

        // 3. Fingerprinting & Network sections (compact, minimal M3 controls)
        PrivacyControlsSections(
            privacyConfig = privacyConfig,
            httpsOnlyMode = httpsOnlyMode,
            globalJsEnabled = globalJsEnabled,
            sitePolicy = sitePolicy,
            extraSettings = extraSettings,
            onToggleHttpsOnly = onToggleHttpsOnly,
            onToggleGlobalJs = onToggleGlobalJs,
            onUpdatePrivacyConfig = onUpdatePrivacyConfig,
            onUpdateSitePolicy = onUpdateSitePolicy,
            onUpdateExtraSettings = onUpdateExtraSettings
        )

        // 4. WebView Compatibility + quick links
        PrivacyCardGroup(title = "Compatibility & Tools") {
            PrivacyCompactNavRow(
                title = "WebView Compatibility",
                subtitle = "Supported controls & limits",
                showDivider = true,
                testTag = "open_webview_compatibility",
                onClick = onOpenCompatibility
            )
            PrivacyCompactNavRow(
                title = "Site Settings",
                subtitle = if (currentSiteHost.isNotBlank()) "Current: $currentSiteHost" else "Permissions & stored sites",
                showDivider = true,
                onClick = onOpenSiteSettings
            )
            PrivacyCompactNavRow(
                title = "Clear Browsing Data",
                subtitle = "Last: ${GlobalPrivacyDashboardSummary.formatCleanupTime(lastCleanupAtMs)}",
                showDivider = false,
                onClick = onClearBrowsingData
            )
        }
    }
}

@Composable
private fun PrivacyControlsSections(
    privacyConfig: PrivacySettingsConfig,
    httpsOnlyMode: Boolean,
    globalJsEnabled: Boolean,
    sitePolicy: SiteSettingsPolicyConfig,
    extraSettings: ExtraSettingsState,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onToggleGlobalJs: (Boolean) -> Unit,
    onUpdatePrivacyConfig: (PrivacySettingsConfig) -> Unit,
    onUpdateSitePolicy: (SiteSettingsPolicyConfig) -> Unit,
    onUpdateExtraSettings: (ExtraSettingsState) -> Unit
) {
    var showReferrerDialog by remember { mutableStateOf(false) }

    if (showReferrerDialog) {
        ReferrerPolicyDialog(
            selected = privacyConfig.referrerPolicy,
            onDismiss = { showReferrerDialog = false },
            onSelect = { mode ->
                onUpdatePrivacyConfig(privacyConfig.copy(referrerPolicy = mode))
                showReferrerDialog = false
            }
        )
    }

    // Privacy & Protection
    PrivacyCardGroup(title = "Privacy & Protection") {
        PrivacyCompactSwitchRow(
            title = "Block Third-Party Cookies",
            subtitle = "Always blocked in Incognito",
            checked = privacyConfig.blockThirdPartyCookies,
            showDivider = true,
            testTag = "toggle_block_3p_cookies",
            onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(blockThirdPartyCookies = it)) }
        )
        PrivacyCompactSwitchRow(
            title = "JavaScript",
            subtitle = "Allow websites to run scripts",
            checked = globalJsEnabled,
            showDivider = true,
            testTag = "toggle_javascript",
            onCheckedChange = onToggleGlobalJs
        )
        PrivacyCompactSwitchRow(
            title = "HTTPS-Only Mode",
            subtitle = "Upgrades HTTP when supported",
            checked = httpsOnlyMode,
            showDivider = true,
            testTag = "toggle_https_only",
            onCheckedChange = onToggleHttpsOnly
        )
        PrivacyCompactSwitchRow(
            title = "Safe Browsing",
            subtitle = if (WebViewPrivacyManager.isSafeBrowsingSupported()) "WebView threat checks" else "Limited on this WebView",
            checked = privacyConfig.safeBrowsingEnabled,
            showDivider = false,
            testTag = "toggle_safe_browsing",
            onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(safeBrowsingEnabled = it)) }
        )
    }

    // Private Input & Suggestions
    PrivacyCardGroup(title = "Private Input & Suggestions") {
        PrivacyCompactSwitchRow(
            title = "Incognito Keyboard Privacy",
            subtitle = "Requests no learning in Incognito",
            checked = extraSettings.incognitoKeyboardPrivacy,
            showDivider = true,
            testTag = "toggle_incognito_keyboard",
            onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(incognitoKeyboardPrivacy = it)) }
        )
        PrivacyCompactSwitchRow(
            title = "Search Suggestions",
            subtitle = "Live query suggestions",
            checked = extraSettings.searchSuggestionsEnabled,
            showDivider = true,
            testTag = "toggle_search_suggestions",
            onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(searchSuggestionsEnabled = it)) }
        )
        PrivacyCompactSwitchRow(
            title = "Recent History Suggestions",
            subtitle = "Show recent sites in search",
            checked = extraSettings.recentHistorySuggestionsEnabled,
            showDivider = false,
            testTag = "toggle_history_suggestions",
            onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(recentHistorySuggestionsEnabled = it)) }
        )
    }

    // External App Handling
    val externalPolicy = sitePolicy.defaultFor(SitePermissionType.EXTERNAL_APPS)
    PrivacyCardGroup(title = "External App Handling") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "External App Requests",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            ExternalAppPolicySelector(
                selected = externalPolicy,
                onSelect = { decision ->
                    onUpdateSitePolicy(sitePolicy.withDefault(SitePermissionType.EXTERNAL_APPS, decision))
                }
            )
        }
    }

    // Referrer Policy & App Security
    PrivacyCardGroup(title = "Referrer & App Security") {
        PrivacyCompactNavRow(
            title = "Referrer Policy",
            subtitle = privacyConfig.referrerPolicy.label,
            showDivider = true,
            testTag = "open_referrer_policy_dialog",
            onClick = { showReferrerDialog = true }
        )
        PrivacyCompactSwitchRow(
            title = "App Lock",
            subtitle = "Require device lock on launch",
            checked = extraSettings.appLockEnabled,
            showDivider = false,
            testTag = "toggle_app_lock",
            onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(appLockEnabled = it)) }
        )
    }

    // Clear Data on Exit
    val coe = sitePolicy.clearOnExit
    PrivacyCardGroup(title = "Clear Data on Exit") {
        PrivacyCompactSwitchRow(
            title = "Clear Selected Data on Exit",
            subtitle = if (sitePolicy.clearOnExitEnabled) "Runs when closing app" else "Disabled",
            checked = sitePolicy.clearOnExitEnabled,
            showDivider = false,
            testTag = "toggle_clear_on_exit",
            onCheckedChange = { enabled ->
                onUpdateSitePolicy(sitePolicy.copy(clearOnExitEnabled = enabled))
            }
        )
        AnimatedVisibility(
            visible = sitePolicy.clearOnExitEnabled,
            enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                PrivacyCompactDivider()
                ClearOnExitCheckboxRow(
                    label = "Browser History",
                    checked = coe.history,
                    testTag = "coe_history",
                    onCheckedChange = {
                        onUpdateSitePolicy(sitePolicy.copy(clearOnExit = coe.copy(history = it)))
                    }
                )
                PrivacyCompactDivider()
                ClearOnExitCheckboxRow(
                    label = "Open Tabs",
                    checked = coe.openTabs,
                    testTag = "coe_open_tabs",
                    onCheckedChange = {
                        onUpdateSitePolicy(sitePolicy.copy(clearOnExit = coe.copy(openTabs = it)))
                    }
                )
                PrivacyCompactDivider()
                ClearOnExitCheckboxRow(
                    label = "Cache",
                    checked = coe.cache,
                    testTag = "coe_cache",
                    onCheckedChange = {
                        onUpdateSitePolicy(sitePolicy.copy(clearOnExit = coe.copy(cache = it)))
                    }
                )
                PrivacyCompactDivider()
                ClearOnExitCheckboxRow(
                    label = "Cookies & Site Data",
                    checked = coe.cookies && coe.storage,
                    testTag = "coe_cookies_site_data",
                    onCheckedChange = { checked ->
                        onUpdateSitePolicy(
                            sitePolicy.copy(
                                clearOnExit = coe.copy(cookies = checked, storage = checked)
                            )
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun ExternalAppPolicySelector(
    selected: PermissionDecision,
    onSelect: (PermissionDecision) -> Unit
) {
    val options = listOf(
        PermissionDecision.ASK to "Ask",
        PermissionDecision.BLOCK to "Deny",
        PermissionDecision.ALLOW to "Allow"
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (decision, label) ->
                val isSelected = selected == decision
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    animationSpec = tween(180),
                    label = "ext_app_bg"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(180),
                    label = "ext_app_fg"
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bgColor,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.RadioButton) { onSelect(decision) }
                        .testTag("ext_app_${label.lowercase()}")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = fgColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = fgColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClearOnExitCheckboxRow(
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(start = 12.dp, end = 16.dp, top = 2.dp, bottom = 2.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ReferrerPolicyDialog(
    selected: ReferrerPolicyMode,
    onDismiss: () -> Unit,
    onSelect: (ReferrerPolicyMode) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Referrer Policy") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ReferrerPolicyMode.entries.forEach { mode ->
                    val isSelected = mode == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(mode) }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("referrer_option_${mode.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelect(mode) }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = mode.metaValue,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun PrivacyDashboardEntryCard(
    metrics: PrivacyDashboardMetrics,
    preset: PrivacyPreset,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("open_privacy_dashboard")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedPrivacyRing(
                progress = metrics.protectionScore,
                size = 54.dp,
                strokeWidth = 6.dp,
                label = "${(metrics.protectionScore * 100).toInt()}%",
                compact = true
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Privacy Dashboard",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${metrics.totalBlocked} blocked · ${preset.title}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open Privacy Dashboard",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun PrivacyDashboardPage(
    privacyConfig: PrivacySettingsConfig,
    privacyStats: PrivacyStatsSnapshot,
    httpsOnlyMode: Boolean,
    adBlockEnabled: Boolean,
    onResetStats: () -> Unit,
    onOpenPrivacyLevel: () -> Unit
) {
    val metrics = remember(privacyConfig, privacyStats, httpsOnlyMode, adBlockEnabled) {
        WebViewPrivacyManager.readDashboardMetrics(
            config = privacyConfig,
            httpsOnlyMode = httpsOnlyMode,
            adBlockEnabled = adBlockEnabled
        )
    }
    var animateIn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { animateIn = true }

    PrivacyResponsiveContainer(maxWidth = 760.dp) {
        // 1. Four compact statistic tiles in ONE horizontal row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("privacy_dashboard_stats_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DashboardStatTile(
                label = "Popups &\nRedirects",
                count = metrics.popupsRedirectsBlocked,
                accentColor = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
            DashboardStatTile(
                label = "Trackers\nBlocked",
                count = metrics.trackersBlocked,
                accentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            DashboardStatTile(
                label = "Threats\nBlocked",
                count = metrics.threatsBlocked,
                accentColor = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f)
            )
            DashboardStatTile(
                label = "Ads\nBlocked",
                count = metrics.adsBlocked,
                accentColor = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
        }

        // 2. Prominent animated privacy progress indicator
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp)
            ) {
                val wide = maxWidth >= 460.dp
                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        AnimatedPrivacyRing(
                            progress = if (animateIn) metrics.protectionScore else 0f,
                            size = 132.dp,
                            strokeWidth = 12.dp,
                            label = "${(metrics.protectionScore * 100).toInt()}%",
                            compact = false
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = metrics.protectionStatusLabel,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${privacyConfig.preset.title} level · ${metrics.totalBlocked} total blocked",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenPrivacyLevel,
                                    shape = CircleShape,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Adjust Level")
                                }
                                TextButton(
                                    onClick = onResetStats,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("reset_privacy_stats_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Reset")
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AnimatedPrivacyRing(
                            progress = if (animateIn) metrics.protectionScore else 0f,
                            size = 138.dp,
                            strokeWidth = 12.dp,
                            label = "${(metrics.protectionScore * 100).toInt()}%",
                            compact = false
                        )
                        Text(
                            text = metrics.protectionStatusLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${privacyConfig.preset.title} level · ${metrics.totalBlocked} total blocked",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onOpenPrivacyLevel,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Adjust Level")
                            }
                            TextButton(
                                onClick = onResetStats,
                                shape = CircleShape,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("reset_privacy_stats_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                    }
                }
            }
        }

        // 3. Single neatly organized card: Recent Blocked Requests & Top Blocked Domains
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("privacy_dashboard_activity_card")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Recent Blocked Requests
                Text(
                    text = "Recent Blocked Requests",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                )
                if (metrics.recentBlockedRequests.isEmpty()) {
                    Text(
                        text = "No blocked requests recorded yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                } else {
                    metrics.recentBlockedRequests.take(8).forEachIndexed { idx, entry ->
                        RecentBlockedRow(entry = entry)
                        if (idx < minOf(metrics.recentBlockedRequests.size, 8) - 1) {
                            PrivacyCompactDivider()
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    modifier = Modifier.padding(vertical = 8.dp)
                )

                // Top Blocked Domains
                Text(
                    text = "Top Blocked Domains",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp)
                )
                if (metrics.topBlockedDomains.isEmpty()) {
                    Text(
                        text = "No blocked domains recorded yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp)
                    )
                } else {
                    val maxCount = metrics.topBlockedDomains.maxOf { it.count }.coerceAtLeast(1L)
                    metrics.topBlockedDomains.take(8).forEachIndexed { idx, stat ->
                        TopBlockedDomainRow(
                            stat = stat,
                            fraction = (stat.count.toFloat() / maxCount.toFloat()).coerceIn(0.06f, 1f)
                        )
                        if (idx < minOf(metrics.topBlockedDomains.size, 8) - 1) {
                            PrivacyCompactDivider()
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun DashboardStatTile(
    label: String,
    count: Long,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = formatCompactCount(count),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accentColor,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AnimatedPrivacyRing(
    progress: Float,
    size: Dp,
    strokeWidth: Dp,
    label: String,
    compact: Boolean
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "privacy_ring_progress"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val activeColor = when {
        progress >= 0.75f -> MaterialTheme.colorScheme.primary
        progress >= 0.45f -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }
    Box(
        modifier = Modifier
            .size(size)
            .semantics { contentDescription = "Protection score $label" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animatedProgress > 0f) {
                drawArc(
                    color = activeColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = label,
            style = if (compact) {
                MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            } else {
                MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            },
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun RecentBlockedRow(entry: BlockedRequestEntry) {
    val badgeColor = categoryTint(entry.category)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(badgeColor)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.domain,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${entry.category.label} · ${GlobalPrivacyDashboardSummary.formatCleanupTime(entry.timestampMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TopBlockedDomainRow(
    stat: BlockedDomainSummary,
    fraction: Float
) {
    val barColor = categoryTint(stat.primaryCategory)
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "domain_bar"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stat.domain,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stat.count.toString(),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = barColor
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun categoryTint(category: BlockedRequestCategory): Color = when (category) {
    BlockedRequestCategory.POPUP_REDIRECT -> MaterialTheme.colorScheme.tertiary
    BlockedRequestCategory.TRACKER -> MaterialTheme.colorScheme.primary
    BlockedRequestCategory.THREAT -> MaterialTheme.colorScheme.error
    BlockedRequestCategory.AD -> MaterialTheme.colorScheme.secondary
}

@Composable
private fun PrivacyCompatibilityPage(
    privacyConfig: PrivacySettingsConfig,
    privacyStats: PrivacyStatsSnapshot,
    onUpdatePrivacyConfig: (PrivacySettingsConfig) -> Unit,
    onShowAddExceptionDialog: () -> Unit
) {
    val context = LocalContext.current
    val docStartSupported = remember { WebViewPrivacyManager.isDocumentStartScriptSupported() }
    val safeBrowsingSupported = remember { WebViewPrivacyManager.isSafeBrowsingSupported() }

    PrivacyResponsiveContainer {
        PrivacyCardGroup(title = "Supported Controls") {
            PrivacyCompactSwitchRow(
                title = "Block mixed content",
                subtitle = "Blocks insecure subresources on HTTPS",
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
            PrivacyCompactSwitchRow(
                title = "URL tracking cleaner",
                subtitle = "${privacyStats.paramsRemoved} params cleaned",
                checked = privacyConfig.urlCleanerEnabled,
                showDivider = true,
                onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(urlCleanerEnabled = it)) }
            )
            PrivacyCompactSwitchRow(
                title = "Global Privacy Control (GPC)",
                subtitle = "Sends Sec-GPC: 1 header",
                checked = privacyConfig.sendGpcSignal,
                showDivider = true,
                onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(sendGpcSignal = it)) }
            )
            PrivacyCompactSwitchRow(
                title = "Do Not Track (DNT)",
                subtitle = "Sends DNT: 1 header",
                checked = privacyConfig.sendDntSignal,
                showDivider = true,
                onCheckedChange = { onUpdatePrivacyConfig(privacyConfig.copy(sendDntSignal = it)) }
            )
            PrivacyCompactNavRow(
                title = "Android Private DNS",
                subtitle = "System DoH / DoT settings",
                showDivider = false,
                onClick = { WebViewPrivacyManager.openSystemPrivateDnsSettings(context) }
            )
        }

        // URL cleaner exceptions
        val exceptions = privacyConfig.urlCleanerExceptions.sorted()
        PrivacyCardGroup(title = "URL Cleaner Exceptions (${exceptions.size})") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onShowAddExceptionDialog)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Add exception domain",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add exception",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            exceptions.forEach { host ->
                PrivacyCompactDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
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
            }
        }

        // Honest runtime engine status
        PrivacyCardGroup(title = "WebView Engine Status") {
            PrivacyCompactStatusRow(
                title = "Document-start referrer policy",
                subtitle = if (docStartSupported) "Applied before early subresources" else "Fallback after page load",
                status = if (docStartSupported) PrivacySupportStatus.ACTIVE else PrivacySupportStatus.PARTIAL,
                showDivider = true
            )
            PrivacyCompactStatusRow(
                title = "Safe Browsing API",
                subtitle = if (safeBrowsingSupported) "Supported by WebView provider" else "Unavailable on this device",
                status = if (safeBrowsingSupported) PrivacySupportStatus.ACTIVE else PrivacySupportStatus.UNAVAILABLE,
                showDivider = true
            )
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

private fun PrivacyPreset.shortSummary(): String = when (this) {
    PrivacyPreset.BALANCED -> "Broad site compatibility"
    PrivacyPreset.STRICT -> "Blocks 3P cookies & mixed content"
    PrivacyPreset.MAXIMUM -> "Strictest WebView protections"
}

private fun formatCompactCount(value: Long): String = when {
    value >= 1_000_000L -> String.format(java.util.Locale.ROOT, "%.1fM", value / 1_000_000.0)
    value >= 10_000L -> String.format(java.util.Locale.ROOT, "%.1fk", value / 1_000.0)
    else -> value.toString()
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

@Composable
private fun PrivacyCardGroup(
    title: String?,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun PrivacyCompactDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun PrivacyCompactNavRow(
    title: String,
    subtitle: String,
    showDivider: Boolean,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
    if (showDivider) PrivacyCompactDivider()
}

@Composable
private fun PrivacyCompactSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    showDivider: Boolean,
    testTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
    if (showDivider) PrivacyCompactDivider()
}

@Composable
private fun PrivacyCompactRadioRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    showDivider: Boolean,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
    if (showDivider) PrivacyCompactDivider()
}

@Composable
private fun PrivacyCompactStatusRow(
    title: String,
    subtitle: String,
    status: PrivacySupportStatus,
    showDivider: Boolean
) {
    val bgColor = when (status) {
        PrivacySupportStatus.ACTIVE -> MaterialTheme.colorScheme.primaryContainer
        PrivacySupportStatus.PARTIAL -> MaterialTheme.colorScheme.secondaryContainer
        PrivacySupportStatus.UNAVAILABLE -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val fgColor = when (status) {
        PrivacySupportStatus.ACTIVE -> MaterialTheme.colorScheme.onPrimaryContainer
        PrivacySupportStatus.PARTIAL -> MaterialTheme.colorScheme.onSecondaryContainer
        PrivacySupportStatus.UNAVAILABLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            shape = CircleShape,
            color = bgColor
        ) {
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = fgColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
    if (showDivider) PrivacyCompactDivider()
}
