package app.breeze.browser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.breeze.browser.browser.privacy.PerSiteDashboardBuilder
import app.breeze.browser.browser.privacy.PrivacySettingsConfig
import app.breeze.browser.browser.privacy.PrivacyStatsSnapshot
import app.breeze.browser.browser.privacy.PrivacySupportStatus
import app.breeze.browser.browser.privacy.SitePermissionRecord
import app.breeze.browser.browser.privacy.SiteSettingsPolicyConfig
import app.breeze.browser.data.SiteConfig

/**
 * Compact, honest Per-Site Privacy & Security Dashboard dialog.
 * Adapts cleanly across Portrait and Landscape viewports.
 * Follows strict layout rule: 1 title + 1 status subtitle + 1 trailing badge per row.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PerSitePrivacyDashboardDialog(
    isHome: Boolean,
    pageUrl: String,
    host: String,
    displayHost: String,
    isHttps: Boolean,
    isIncognito: Boolean,
    profileLabel: String,
    adBlockGlobalEnabled: Boolean,
    adBlockTemporarilyPausedHere: Boolean,
    sessionAdsBlockedCount: Long,
    privacyConfig: PrivacySettingsConfig,
    privacyStats: PrivacyStatsSnapshot,
    siteConfig: SiteConfig?,
    sitePolicy: SiteSettingsPolicyConfig,
    sitePermissions: List<SitePermissionRecord>,
    globalJsEnabled: Boolean,
    onDismiss: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSiteSettings: () -> Unit,
    onOpenCookiesData: () -> Unit,
    onClearSiteData: () -> Unit,
    onResetSitePermissions: () -> Unit
) {
    var showSecurityDetails by remember { mutableStateOf(false) }

    val snapshot = PerSiteDashboardBuilder.build(
        isHome = isHome,
        host = host,
        isHttps = isHttps,
        isIncognito = isIncognito,
        adBlockGlobalEnabled = adBlockGlobalEnabled,
        adBlockTemporarilyPausedHere = adBlockTemporarilyPausedHere,
        sessionAdsBlockedCount = sessionAdsBlockedCount,
        privacyConfig = privacyConfig,
        privacyStats = privacyStats,
        siteConfig = siteConfig,
        sitePolicy = sitePolicy,
        sitePermissions = sitePermissions
    )
    val jsEnabledHere = siteConfig?.javascriptEnabled ?: globalJsEnabled

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 540.dp),
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isHome || isHttps) Icons.Rounded.Lock else Icons.Rounded.Warning,
                    contentDescription = if (isHttps) "HTTPS secure" else "Connection status",
                    tint = when {
                        isHome -> MaterialTheme.colorScheme.primary
                        isHttps -> Color(0xFF4ADE80)
                        else -> Color(0xFFFBBF24)
                    },
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHome) "Breeze Browser" else displayHost.ifBlank { "Site Dashboard" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isHome && isIncognito -> "Private tab · $profileLabel"
                            isHome -> "Home · $profileLabel profile"
                            isIncognito -> "HTTPS: ${if (isHttps) "Encrypted" else "Not encrypted"} · Private tab"
                            isHttps -> "Encrypted HTTPS · ${privacyConfig.preset.title} preset"
                            else -> "Unencrypted HTTP · ${privacyConfig.preset.title} preset"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column {
                        SiteDashboardRow(
                            title = "Ads blocked",
                            subtitle = snapshot.adsSubtitle,
                            status = snapshot.adsSupport,
                            showDivider = true
                        )
                        SiteDashboardRow(
                            title = "Trackers & params",
                            subtitle = snapshot.trackersSubtitle,
                            status = snapshot.trackersSupport,
                            showDivider = true
                        )
                        SiteDashboardRow(
                            title = "Connection & cert",
                            subtitle = snapshot.connectionSubtitle,
                            status = snapshot.connectionSupport,
                            showDivider = true
                        )
                        SiteDashboardRow(
                            title = "Cookies & popups",
                            subtitle = snapshot.cookiesAndRedirectsSubtitle,
                            status = snapshot.cookiesAndRedirectsSupport,
                            showDivider = true
                        )
                        SiteDashboardRow(
                            title = "Fingerprinting",
                            subtitle = snapshot.fingerprintingSubtitle,
                            status = snapshot.fingerprintingSupport,
                            showDivider = !isHome
                        )
                        if (!isHome) {
                            SiteDashboardRow(
                                title = "Permissions",
                                subtitle = snapshot.permissionsSubtitle,
                                status = snapshot.permissionsSupport,
                                showDivider = false
                            )
                        }
                    }
                }

                if (showSecurityDetails && !isHome) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Security info",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Origin: ${if (host.isNotBlank()) (if (isHttps) "https://$host" else "http://$host") else "Unknown"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "JavaScript: ${if (jsEnabledHere) "Allowed" else "Blocked"} · Safe Browsing: ${if (privacyConfig.safeBrowsingEnabled) "On" else "Off"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Referrer policy: ${privacyConfig.referrerPolicy.label} · Mixed content: ${if (privacyConfig.mixedContentPolicy.name == "BLOCK_ALL") "Blocked" else "Compat"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = pageUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (!isHome) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DashboardChipButton("Permissions", onClick = onOpenPermissions)
                        DashboardChipButton("Site settings", onClick = onOpenSiteSettings)
                        DashboardChipButton("Cookies & data", onClick = onOpenCookiesData)
                        DashboardChipButton("Clear site data", onClick = onClearSiteData)
                        DashboardChipButton("Reset permissions", onClick = onResetSitePermissions)
                        DashboardChipButton(
                            label = if (showSecurityDetails) "Hide security" else "Security info",
                            onClick = { showSecurityDetails = !showSecurityDetails }
                        )
                    }
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DashboardChipButton("Permissions", onClick = onOpenPermissions)
                        DashboardChipButton("Site settings", onClick = onOpenSiteSettings)
                        DashboardChipButton("Cookies & data", onClick = onOpenCookiesData)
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
private fun SiteDashboardRow(
    title: String,
    subtitle: String,
    status: PrivacySupportStatus,
    showDivider: Boolean
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            val (bg, fg) = when (status) {
                PrivacySupportStatus.ACTIVE -> Color(0xFF14532D).copy(alpha = 0.45f) to Color(0xFF4ADE80)
                PrivacySupportStatus.PARTIAL -> Color(0xFF713F12).copy(alpha = 0.45f) to Color(0xFFFBBF24)
                PrivacySupportStatus.UNAVAILABLE -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
            }
            Surface(shape = CircleShape, color = bg) {
                Text(
                    text = status.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = fg,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                modifier = Modifier.padding(horizontal = 14.dp)
            )
        }
    }
}

@Composable
private fun DashboardChipButton(
    label: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = CircleShape,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        contentPadding = ButtonDefaults.TextButtonContentPadding,
        modifier = Modifier.height(48.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}
