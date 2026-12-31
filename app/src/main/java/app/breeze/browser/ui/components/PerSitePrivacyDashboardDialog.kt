package app.breeze.browser.ui.components

import android.net.http.SslCertificate
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.breeze.browser.browser.privacy.AdaptiveWindowMode
import app.breeze.browser.browser.privacy.CertificateOverviewInfo
import app.breeze.browser.browser.privacy.CertificateValidityStatus
import app.breeze.browser.browser.privacy.MixedContentPolicy
import app.breeze.browser.browser.privacy.PerSiteDashboardBuilder
import app.breeze.browser.browser.privacy.PrivacySettingsConfig
import app.breeze.browser.browser.privacy.PrivacyStatsSnapshot
import app.breeze.browser.browser.privacy.SitePermissionRecord
import app.breeze.browser.browser.privacy.SiteSettingsManager
import app.breeze.browser.browser.privacy.TabSecurityTelemetry
import app.breeze.browser.browser.privacy.resolveSecurityWindowLayout
import app.breeze.browser.data.SiteConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Responsive, browser-native Current Website Security & Management Overview.
 * Adapts automatically across Portrait Phone, Landscape Phone, and Laptop/Desktop windows
 * using container dimensions and safe window insets so content never clips or stretches.
 */
@Composable
fun PerSitePrivacyDashboardDialog(
    isHome: Boolean,
    host: String,
    displayHost: String,
    isHttps: Boolean,
    isIncognito: Boolean,
    profileLabel: String,
    siteTrackersBlocked: Long = 0L,
    sslCertificate: SslCertificate? = null,
    securityTelemetry: TabSecurityTelemetry = TabSecurityTelemetry(),
    storageLoading: Boolean = false,
    hasStorageOrigin: Boolean = false,
    storageBytes: Long = 0L,
    cookieCount: Int = 0,
    trackingProtectionEnabledHere: Boolean = true,
    nightModeEnabledHere: Boolean = false,
    privacyConfig: PrivacySettingsConfig,
    privacyStats: PrivacyStatsSnapshot,
    siteConfig: SiteConfig?,
    sitePermissions: List<SitePermissionRecord>,
    onDismiss: () -> Unit,
    onToggleTrackingProtection: (Boolean) -> Unit = {},
    onToggleNightMode: (Boolean) -> Unit = {},
    onOpenSiteSettings: () -> Unit,
    onClearSiteData: () -> Unit,
    onResetSitePermissions: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val okTone = if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
    val warnTone = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
    val errTone = MaterialTheme.colorScheme.error

    val certInfo = remember(sslCertificate, isHome, isHttps, host) {
        val issuedTo = sslCertificate?.issuedTo?.cName?.takeIf { it.isNotBlank() }
            ?: sslCertificate?.issuedTo?.oName?.takeIf { it.isNotBlank() }
        val issuedBy = sslCertificate?.issuedBy?.cName?.takeIf { it.isNotBlank() }
            ?: sslCertificate?.issuedBy?.oName?.takeIf { it.isNotBlank() }
        PerSiteDashboardBuilder.evaluateCertificateOverview(
            isHome = isHome,
            isHttps = isHttps,
            hasCertificate = sslCertificate != null,
            issuedTo = issuedTo,
            issuedBy = issuedBy,
            validNotBeforeMs = sslCertificate?.validNotBeforeDate?.time,
            validNotAfterMs = sslCertificate?.validNotAfterDate?.time
        )
    }

    val certExpiryText = remember(certInfo.validNotAfterMs, certInfo.validity) {
        val expMs = certInfo.validNotAfterMs ?: return@remember "Unavailable"
        val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(expMs))
        if (certInfo.validity == CertificateValidityStatus.EXPIRED) "Expired · $dateStr" else dateStr
    }

    val permissionsSummary = remember(isHome, sitePermissions) {
        PerSiteDashboardBuilder.summarizePermissionsCompact(isHome, sitePermissions)
    }

    val normHost = remember(host) { host.trim().lowercase(Locale.ROOT) }
    val sitePrivacyOverride = if (normHost.isNotEmpty()) privacyConfig.perSiteOverrides[normHost] else null
    val thirdPartyCookiesBlocked = isIncognito ||
        (siteConfig?.thirdPartyCookiesAllowed?.let { !it }
            ?: (sitePrivacyOverride?.allowThirdPartyCookies?.let { !it } ?: privacyConfig.blockThirdPartyCookies))
    val activeMixedContentPolicy = sitePrivacyOverride?.preset?.let {
        privacyConfig.withPreset(it).mixedContentPolicy
    } ?: privacyConfig.mixedContentPolicy

    val hasWarnings = !isHome && (
        !isHttps ||
            securityTelemetry.sslWarningCount > 0 ||
            securityTelemetry.mixedContentCount > 0 ||
            certInfo.validity == CertificateValidityStatus.EXPIRED ||
            certInfo.validity == CertificateValidityStatus.NOT_YET_VALID
        )

    val headerSubtitle = when {
        isHome && isIncognito -> "Built-in start page · Private ($profileLabel)"
        isHome -> "Built-in start page · $profileLabel"
        securityTelemetry.sslWarningCount > 0 -> "Security warning detected"
        certInfo.validity == CertificateValidityStatus.EXPIRED -> "Certificate expired"
        !isHttps -> "Connection is not secure (HTTP)"
        securityTelemetry.mixedContentCount > 0 -> "Mixed content detected"
        else -> "Connection is secure${if (isIncognito) " · Private" else ""}"
    }

    val storageSummaryText = when {
        isHome -> "0 B"
        storageLoading -> "Checking…"
        hasStorageOrigin -> SiteSettingsManager.formatStorageBytes(storageBytes)
        else -> "0 B"
    }

    val cookieSummaryText = when {
        isHome -> "None"
        cookieCount > 0 -> "$cookieCount visible (HttpOnly hidden)"
        else -> "None visible (HttpOnly hidden)"
    }

    val trackerCountText = when {
        isHome -> "${privacyStats.trackersBlockedRef} session"
        !trackingProtectionEnabledHere -> "Paused on this site"
        else -> "$siteTrackersBlocked on site · ${privacyStats.trackersBlockedRef} session"
    }

    val thirdPartyCookieText = when {
        isIncognito -> "Blocked (Private)"
        thirdPartyCookiesBlocked -> "Blocked"
        else -> "Allowed"
    }

    val animProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        animProgress.animateTo(1f, tween(durationMillis = 190, easing = FastOutSlowInEasing))
    }

    BackHandler(onBack = onDismiss)

    val scrimInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(45f)
            .background(Color.Black.copy(alpha = 0.44f * animProgress.value.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = scrimInteraction,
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
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            val layoutSpec = resolveSecurityWindowLayout(
                availableWidthDp = maxWidth.value,
                availableHeightDp = maxHeight.value
            )
            val compactRows = layoutSpec.mode == AdaptiveWindowMode.LANDSCAPE_COMPACT
            val sectionSpacing = if (compactRows) 8.dp else 10.dp

            Surface(
                modifier = Modifier
                    .widthIn(max = layoutSpec.cardMaxWidthDp.dp)
                    .fillMaxWidth()
                    .heightIn(max = layoutSpec.cardMaxHeightDp.dp)
                    .graphicsLayer {
                        val p = animProgress.value.coerceIn(0f, 1f)
                        alpha = p
                        val scale = 0.94f + 0.06f * p
                        scaleX = scale
                        scaleY = scale
                    }
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                        onClick = {}
                    )
                    .testTag("site_security_dialog"),
                shape = RoundedCornerShape(layoutSpec.cardCornerRadiusDp.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                shadowElevation = 12.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Pinned Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 16.dp,
                                end = 6.dp,
                                top = if (compactRows) 6.dp else 10.dp,
                                bottom = if (compactRows) 6.dp else 8.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val badgeBg = when {
                            isHome -> MaterialTheme.colorScheme.primaryContainer
                            securityTelemetry.sslWarningCount > 0 ||
                                certInfo.validity == CertificateValidityStatus.EXPIRED -> errTone.copy(alpha = 0.14f)
                            hasWarnings -> warnTone.copy(alpha = 0.16f)
                            else -> okTone.copy(alpha = 0.14f)
                        }
                        val badgeTint = when {
                            isHome -> MaterialTheme.colorScheme.primary
                            securityTelemetry.sslWarningCount > 0 ||
                                certInfo.validity == CertificateValidityStatus.EXPIRED -> errTone
                            hasWarnings -> warnTone
                            else -> okTone
                        }
                        Surface(
                            shape = CircleShape,
                            color = badgeBg,
                            modifier = Modifier.size(if (compactRows) 30.dp else 34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        isHome -> BreezeIcons.ShieldOutline
                                        hasWarnings -> Icons.Rounded.Warning
                                        trackingProtectionEnabledHere -> BreezeIcons.ShieldOutline
                                        else -> BreezeIcons.ShieldSlashOutline
                                    },
                                    contentDescription = headerSubtitle,
                                    tint = badgeTint,
                                    modifier = Modifier.size(if (compactRows) 16.dp else 18.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHome) "Breeze Browser" else displayHost.ifBlank { host.ifBlank { "Current Site" } },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = headerSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    isHome -> MaterialTheme.colorScheme.onSurfaceVariant
                                    securityTelemetry.sslWarningCount > 0 ||
                                        certInfo.validity == CertificateValidityStatus.EXPIRED -> errTone
                                    hasWarnings -> warnTone
                                    else -> okTone
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )

                    // Scrollable adaptive body (2 balanced columns in landscape/desktop, 1 column in portrait)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(
                                horizontal = if (layoutSpec.useTwoColumns) 16.dp else 14.dp,
                                vertical = if (compactRows) 10.dp else 12.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(sectionSpacing)
                    ) {
                        if (layoutSpec.useTwoColumns) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(sectionSpacing)
                                ) {
                                    SecurityOverviewSection(
                                        isHome = isHome,
                                        isHttps = isHttps,
                                        securityTelemetry = securityTelemetry,
                                        activeMixedContentPolicy = activeMixedContentPolicy,
                                        okTone = okTone,
                                        warnTone = warnTone,
                                        errTone = errTone,
                                        compact = compactRows
                                    )
                                    CertificateSection(
                                        isHome = isHome,
                                        isHttps = isHttps,
                                        certInfo = certInfo,
                                        certExpiryText = certExpiryText,
                                        okTone = okTone,
                                        warnTone = warnTone,
                                        errTone = errTone,
                                        compact = compactRows
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(sectionSpacing)
                                ) {
                                    SitePermissionsSection(
                                        permissionsSummary = permissionsSummary,
                                        compact = compactRows,
                                        onClick = {
                                            onDismiss()
                                            onOpenSiteSettings()
                                        }
                                    )
                                    CookiesAndSiteDataSection(
                                        isHome = isHome,
                                        storageSummaryText = storageSummaryText,
                                        cookieSummaryText = cookieSummaryText,
                                        compact = compactRows,
                                        onClearSiteData = onClearSiteData
                                    )
                                    TrackingAndPrivacySection(
                                        isHome = isHome,
                                        trackingProtectionEnabledHere = trackingProtectionEnabledHere,
                                        nightModeEnabledHere = nightModeEnabledHere,
                                        trackerCountText = trackerCountText,
                                        thirdPartyCookieText = thirdPartyCookieText,
                                        thirdPartyCookiesBlocked = thirdPartyCookiesBlocked,
                                        okTone = okTone,
                                        compact = compactRows,
                                        onToggleTrackingProtection = onToggleTrackingProtection,
                                        onToggleNightMode = onToggleNightMode
                                    )
                                    if (!isHome && !layoutSpec.pinFooterActions) {
                                        SectionLabel("QUICK ACTIONS")
                                        QuickActionsRow(
                                            compact = true,
                                            onClearSiteData = onClearSiteData,
                                            onResetSitePermissions = onResetSitePermissions
                                        )
                                    }
                                }
                            }
                        } else {
                            SecurityOverviewSection(
                                isHome = isHome,
                                isHttps = isHttps,
                                securityTelemetry = securityTelemetry,
                                activeMixedContentPolicy = activeMixedContentPolicy,
                                okTone = okTone,
                                warnTone = warnTone,
                                errTone = errTone,
                                compact = compactRows
                            )
                            CertificateSection(
                                isHome = isHome,
                                isHttps = isHttps,
                                certInfo = certInfo,
                                certExpiryText = certExpiryText,
                                okTone = okTone,
                                warnTone = warnTone,
                                errTone = errTone,
                                compact = compactRows
                            )
                            SitePermissionsSection(
                                permissionsSummary = permissionsSummary,
                                compact = compactRows,
                                onClick = {
                                    onDismiss()
                                    onOpenSiteSettings()
                                }
                            )
                            CookiesAndSiteDataSection(
                                isHome = isHome,
                                storageSummaryText = storageSummaryText,
                                cookieSummaryText = cookieSummaryText,
                                compact = compactRows,
                                onClearSiteData = onClearSiteData
                            )
                            TrackingAndPrivacySection(
                                isHome = isHome,
                                trackingProtectionEnabledHere = trackingProtectionEnabledHere,
                                nightModeEnabledHere = nightModeEnabledHere,
                                trackerCountText = trackerCountText,
                                thirdPartyCookieText = thirdPartyCookieText,
                                thirdPartyCookiesBlocked = thirdPartyCookiesBlocked,
                                okTone = okTone,
                                compact = compactRows,
                                onToggleTrackingProtection = onToggleTrackingProtection,
                                onToggleNightMode = onToggleNightMode
                            )
                            if (!isHome && !layoutSpec.pinFooterActions) {
                                Column(verticalArrangement = Arrangement.spacedBy(if (compactRows) 5.dp else 6.dp)) {
                                    SectionLabel("QUICK ACTIONS")
                                    QuickActionsRow(
                                        compact = compactRows,
                                        onClearSiteData = onClearSiteData,
                                        onResetSitePermissions = onResetSitePermissions
                                    )
                                }
                            }
                        }
                    }

                    // Pinned Quick Actions bar when height comfortably supports it (never scrolls off-screen)
                    if (!isHome && layoutSpec.pinFooterActions) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = if (layoutSpec.useTwoColumns) 16.dp else 14.dp,
                                    vertical = if (compactRows) 8.dp else 10.dp
                                )
                        ) {
                            QuickActionsRow(
                                compact = compactRows,
                                onClearSiteData = onClearSiteData,
                                onResetSitePermissions = onResetSitePermissions
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecurityOverviewSection(
    isHome: Boolean,
    isHttps: Boolean,
    securityTelemetry: TabSecurityTelemetry,
    activeMixedContentPolicy: MixedContentPolicy,
    okTone: Color,
    warnTone: Color,
    errTone: Color,
    compact: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)) {
        SectionLabel("SECURITY OVERVIEW")
        OverviewCard {
            OverviewKeyValueRow(
                label = "HTTPS",
                value = when {
                    isHome -> "Built-in page"
                    isHttps -> "Encrypted"
                    else -> "Not encrypted"
                },
                valueColor = when {
                    isHome -> MaterialTheme.colorScheme.onSurfaceVariant
                    isHttps -> okTone
                    else -> warnTone
                },
                showDivider = true,
                compact = compact
            )
            OverviewKeyValueRow(
                label = "Warnings",
                value = when {
                    securityTelemetry.sslWarningCount > 0 ->
                        "${securityTelemetry.sslWarningCount} blocked (${securityTelemetry.lastSslWarningReason.ifBlank { "SSL error" }})"
                    !isHome && !isHttps -> "Unencrypted HTTP"
                    else -> "None"
                },
                valueColor = when {
                    securityTelemetry.sslWarningCount > 0 -> errTone
                    !isHome && !isHttps -> warnTone
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                showDivider = true,
                compact = compact
            )
            OverviewKeyValueRow(
                label = "Mixed content",
                value = when {
                    isHome || !isHttps -> "Not applicable"
                    securityTelemetry.mixedContentCount > 0 && securityTelemetry.mixedContentBlockedCount > 0 ->
                        "${securityTelemetry.mixedContentCount} detected (${securityTelemetry.mixedContentBlockedCount} blocked)"
                    securityTelemetry.mixedContentCount > 0 ->
                        "${securityTelemetry.mixedContentCount} HTTP resource${if (securityTelemetry.mixedContentCount == 1) "" else "s"}"
                    else -> if (activeMixedContentPolicy == MixedContentPolicy.BLOCK_ALL) {
                        "None · Strict block"
                    } else {
                        "None detected"
                    }
                },
                valueColor = when {
                    !isHome && isHttps && securityTelemetry.mixedContentCount > 0 -> warnTone
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                showDivider = false,
                compact = compact
            )
        }
    }
}

@Composable
private fun CertificateSection(
    isHome: Boolean,
    isHttps: Boolean,
    certInfo: CertificateOverviewInfo,
    certExpiryText: String,
    okTone: Color,
    warnTone: Color,
    errTone: Color,
    compact: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)) {
        SectionLabel("CERTIFICATE")
        OverviewCard {
            if (!certInfo.available) {
                OverviewKeyValueRow(
                    label = "Status",
                    value = certInfo.validityLabel,
                    valueColor = if (!isHome && !isHttps) warnTone else MaterialTheme.colorScheme.onSurfaceVariant,
                    showDivider = false,
                    compact = compact
                )
            } else {
                val certColor = when (certInfo.validity) {
                    CertificateValidityStatus.VALID -> okTone
                    CertificateValidityStatus.EXPIRED -> errTone
                    CertificateValidityStatus.NOT_YET_VALID -> warnTone
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                OverviewKeyValueRow(
                    label = "Validity",
                    value = certInfo.validityLabel,
                    valueColor = certColor,
                    showDivider = true,
                    compact = compact
                )
                OverviewKeyValueRow(
                    label = "Domain",
                    value = certInfo.domain ?: "Unavailable",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    showDivider = true,
                    compact = compact
                )
                OverviewKeyValueRow(
                    label = "Issuer",
                    value = certInfo.issuer ?: "Unavailable",
                    valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    showDivider = true,
                    compact = compact
                )
                OverviewKeyValueRow(
                    label = "Expires",
                    value = certExpiryText,
                    valueColor = if (certInfo.validity == CertificateValidityStatus.EXPIRED) errTone else MaterialTheme.colorScheme.onSurfaceVariant,
                    showDivider = false,
                    compact = compact
                )
            }
        }
    }
}

@Composable
private fun SitePermissionsSection(
    permissionsSummary: String,
    compact: Boolean,
    onClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)) {
        SectionLabel("SITE PERMISSIONS")
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
                .testTag("security_permissions_summary_row")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Permissions & site controls",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = permissionsSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Open Site Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CookiesAndSiteDataSection(
    isHome: Boolean,
    storageSummaryText: String,
    cookieSummaryText: String,
    compact: Boolean,
    onClearSiteData: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)) {
        SectionLabel("COOKIES & SITE DATA")
        OverviewCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 14.dp,
                        end = if (isHome) 14.dp else 4.dp,
                        top = if (compact) 6.dp else 8.dp,
                        bottom = if (compact) 6.dp else 8.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Storage: $storageSummaryText",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Cookies: $cookieSummaryText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!isHome) {
                    IconButton(
                        onClick = onClearSiteData,
                        modifier = Modifier.testTag("security_inline_clear_data_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Clear site data",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackingAndPrivacySection(
    isHome: Boolean,
    trackingProtectionEnabledHere: Boolean,
    nightModeEnabledHere: Boolean,
    trackerCountText: String,
    thirdPartyCookieText: String,
    thirdPartyCookiesBlocked: Boolean,
    okTone: Color,
    compact: Boolean,
    onToggleTrackingProtection: (Boolean) -> Unit,
    onToggleNightMode: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)) {
        SectionLabel("TRACKING & PRIVACY")
        OverviewCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (compact) 4.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tracking protection",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (trackingProtectionEnabledHere) {
                            if (isHome) "Active globally" else "Active on this site"
                        } else {
                            if (isHome) "Paused globally" else "Off for this site"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = trackingProtectionEnabledHere,
                    onCheckedChange = onToggleTrackingProtection,
                    modifier = Modifier.testTag("tracking_protection_toggle")
                )
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                modifier = Modifier.padding(horizontal = 14.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (compact) 4.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Night mode",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (nightModeEnabledHere) {
                            if (isHome) "Dynamic Theme active globally" else "Dynamic Theme on for this site"
                        } else {
                            if (isHome) "Off globally" else "Off for this site"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = nightModeEnabledHere,
                    onCheckedChange = onToggleNightMode,
                    modifier = Modifier.testTag("site_night_mode_toggle")
                )
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                modifier = Modifier.padding(horizontal = 14.dp)
            )
            OverviewKeyValueRow(
                label = "Trackers blocked",
                value = trackerCountText,
                valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
                showDivider = true,
                compact = compact
            )
            OverviewKeyValueRow(
                label = "Third-party cookies",
                value = thirdPartyCookieText,
                valueColor = if (thirdPartyCookiesBlocked) okTone else MaterialTheme.colorScheme.onSurfaceVariant,
                showDivider = false,
                compact = compact
            )
        }
    }
}

@Composable
private fun QuickActionsRow(
    compact: Boolean,
    onClearSiteData: () -> Unit,
    onResetSitePermissions: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onClearSiteData,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = if (compact) 6.dp else 8.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("quick_clear_site_data_button")
        ) {
            Text(
                text = "Clear site data",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        OutlinedButton(
            onClick = onResetSitePermissions,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = if (compact) 6.dp else 8.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("quick_reset_permissions_button")
        ) {
            Text(
                text = "Reset permissions",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun OverviewCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun OverviewKeyValueRow(
    label: String,
    value: String,
    valueColor: Color,
    showDivider: Boolean,
    compact: Boolean
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = if (compact) 7.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = valueColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                modifier = Modifier.padding(horizontal = 14.dp)
            )
        }
    }
}
