package app.breeze.browser.ui.components

import android.content.res.Configuration
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.breeze.browser.R
import app.breeze.browser.data.BrowserProfile
import app.breeze.browser.data.SideWindowCustomizationState
import app.breeze.browser.data.SideWindowOption
import app.breeze.browser.data.SideWindowShortcutId
import app.breeze.browser.data.SideWindowShortcutLayout
import app.breeze.browser.data.ThemeMode

/**
 * Redesigned Side Window (Overflow Menu):
 * - Customizable top shortcuts grid (up to 8 slots, 4 layouts: Colored, Material, Pill, Squircle)
 * - Scrollable options list with all 19 individually toggleable SideWindowOption items
 * - Pinned bottom floating icons row: Settings, Edit (Side Window customization), Profile
 */
@Composable
fun ChromeStyleOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isHome: Boolean,
    isLoading: Boolean,
    canGoForward: Boolean,
    isBookmarked: Boolean,
    desktopMode: Boolean,
    isFullScreen: Boolean,
    isReaderModeActive: Boolean = false,
    builtInVideoPlayerEnabled: Boolean = true,
    dataSaverEnabled: Boolean,
    adBlockerEnabled: Boolean,
    isDarkTheme: Boolean,
    themeMode: ThemeMode = if (isDarkTheme) ThemeMode.DARK else ThemeMode.LIGHT,
    isPageTranslated: Boolean = false,
    isNightModeEnabled: Boolean = false,
    isSiteBlockedFromOpening: Boolean,
    isDataSaverDisabledForSite: Boolean,
    textZoomPercent: Int,
    activeProfile: BrowserProfile,
    blockedAdsCount: Long,
    customization: SideWindowCustomizationState,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownloadPage: () -> Unit,
    onPageInfo: () -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSavedPages: () -> Unit,
    onOptionClick: (SideWindowOption) -> Unit,
    onOptionLongClick: (SideWindowOption) -> Unit = {},
    onOpenSettings: () -> Unit,
    onEditSideWindow: () -> Unit,
    onOpenProfileSwitcher: () -> Unit,
    onExitGuest: (() -> Unit)? = null,
    anchorAtBottom: Boolean = false
) {
    val shortcuts = customization.topShortcuts.take(8)
    val (toggleOptions, actionOptions) = SideWindowOption.partitionVisibleOptions(customization.hiddenOptions)

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val density = LocalDensity.current
    val scrimInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }
    val progress = remember { Animatable(0f) }
    var keepInTree by remember { mutableStateOf(expanded) }
    var allowScrimDismiss by remember { mutableStateOf(false) }
    var openedAtMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(expanded) {
        if (expanded) {
            keepInTree = true
            allowScrimDismiss = false
            openedAtMs = SystemClock.elapsedRealtime()
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = 380f
                )
            )
            allowScrimDismiss = true
        } else {
            allowScrimDismiss = false
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
            )
            keepInTree = false
        }
    }

    BackHandler(enabled = expanded, onBack = onDismiss)

    if (!expanded && !keepInTree) return

    val heightFraction = customization.windowHeightPercent.coerceIn(0f, 1f)
    val bottomOffsetFraction = customization.bottomOffsetPercent.coerceIn(0f, 1f)
    // Anchor open/close strictly to the actual three-dot button corner (TopEnd for top bar, BottomEnd for bottom/split bar).
    val originY = if (anchorAtBottom) {
        (1f - bottomOffsetFraction * 0.35f).coerceIn(0.65f, 1f)
    } else {
        (bottomOffsetFraction * 0.35f).coerceIn(0f, 0.35f)
    }
    val slideShiftXPx = with(density) { 26.dp.toPx() }
    val slideShiftYPx = with(density) { (if (anchorAtBottom) 24.dp else -24.dp).toPx() }

    val animValue = progress.value.coerceIn(0f, 1.06f)
    val clampedAlpha = (animValue * 1.35f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.30f * animValue.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = {
                    val elapsed = SystemClock.elapsedRealtime() - openedAtMs
                    if (expanded && allowScrimDismiss && progress.value >= 0.7f && elapsed >= 350L) {
                        onDismiss()
                    }
                }
            )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
        ) {
            val edgePad = if (isLandscape) 6.dp else 8.dp
            val usableHeight = (maxHeight - edgePad * 2).coerceAtLeast(220.dp)
            val halfHeight = (usableHeight * 0.5f).coerceAtLeast(180.dp)
            val cardHeight = (halfHeight + (usableHeight - halfHeight) * heightFraction)
                .coerceIn(180.dp, usableHeight)
            val maxTravel = (usableHeight - cardHeight).coerceAtLeast(0.dp)
            val edgeOffset = edgePad + maxTravel * bottomOffsetFraction
            val cardWidth = minOf(316.dp, (maxWidth - 16.dp).coerceAtLeast(240.dp))

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 8.dp,
                        end = 8.dp,
                        top = if (anchorAtBottom) 0.dp else edgeOffset,
                        bottom = if (anchorAtBottom) edgeOffset else 0.dp
                    ),
                contentAlignment = if (anchorAtBottom) Alignment.BottomEnd else Alignment.TopEnd
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .graphicsLayer {
                            val s = 0.30f + (0.70f * animValue)
                            val inv = (1f - animValue).coerceIn(0f, 1f)
                            scaleX = s
                            scaleY = s
                            alpha = clampedAlpha
                            translationX = inv * slideShiftXPx
                            translationY = inv * slideShiftYPx
                            transformOrigin = TransformOrigin(0.94f, originY)
                        }
                        .width(cardWidth)
                        .height(cardHeight)
                        .clickable(
                            interactionSource = cardInteraction,
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                    // Header with active profile badge + close
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Menu · ${activeProfile.label}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close menu",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Options extend underneath the floating Profile, Settings, and Edit buttons
                    val menuSurfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 72.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (shortcuts.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    shortcuts.chunked(4).forEach { row ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            row.forEach { shortcut ->
                                                SideWindowShortcutTile(
                                                    shortcut = shortcut,
                                                    layout = customization.shortcutLayout,
                                                    isHome = isHome,
                                                    isLoading = isLoading,
                                                    canGoForward = canGoForward,
                                                    isBookmarked = isBookmarked,
                                                    onClick = {
                                                        onDismiss()
                                                        when (shortcut) {
                                                            SideWindowShortcutId.FORWARD -> onForward()
                                                            SideWindowShortcutId.RELOAD -> onReloadOrStop()
                                                            SideWindowShortcutId.BOOKMARK -> onToggleBookmark()
                                                            SideWindowShortcutId.DOWNLOAD -> onDownloadPage()
                                                            SideWindowShortcutId.SITE_INFO -> onPageInfo()
                                                            SideWindowShortcutId.NEW_TAB -> onNewTab()
                                                            SideWindowShortcutId.INCOGNITO -> onNewIncognitoTab()
                                                            SideWindowShortcutId.HISTORY -> onOpenHistory()
                                                            SideWindowShortcutId.SAVED_PAGES -> onOpenSavedPages()
                                                            SideWindowShortcutId.FIND -> onOptionClick(SideWindowOption.FIND_IN_PAGE)
                                                            SideWindowShortcutId.SHARE -> onOptionClick(SideWindowOption.SHARE)
                                                            SideWindowShortcutId.READER -> onOptionClick(SideWindowOption.READER_MODE)
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            repeat(4 - row.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }

                            @Composable
                            fun renderOptionRow(option: SideWindowOption) {
                                val enabled = when (option) {
                                    SideWindowOption.READER_MODE,
                                    SideWindowOption.TRANSLATE_PAGE,
                                    SideWindowOption.BLOCK_ELEMENTS,
                                    SideWindowOption.CREATE_FAVORITE,
                                    SideWindowOption.INSTALL_AS_APP,
                                    SideWindowOption.FIND_IN_PAGE,
                                    SideWindowOption.OPEN_IN_APP,
                                    SideWindowOption.BLOCK_SITE_OPENING,
                                    SideWindowOption.DISABLE_DATA_SAVER_SITE,
                                    SideWindowOption.SHARE -> !isHome
                                    else -> true
                                }
                                val isChecked = when (option) {
                                    SideWindowOption.FULL_SCREEN -> isFullScreen
                                    SideWindowOption.READER_MODE -> isReaderModeActive
                                    SideWindowOption.BUILT_IN_VIDEO_PLAYER -> builtInVideoPlayerEnabled
                                    SideWindowOption.DATA_SAVER -> dataSaverEnabled
                                    SideWindowOption.AD_BLOCKER -> adBlockerEnabled
                                    SideWindowOption.DESKTOP_MODE -> desktopMode
                                    SideWindowOption.DARK_LIGHT_MODE -> isDarkTheme
                                    SideWindowOption.NIGHT_MODE -> isNightModeEnabled
                                    SideWindowOption.BLOCK_SITE_OPENING -> isSiteBlockedFromOpening
                                    SideWindowOption.DISABLE_DATA_SAVER_SITE -> isDataSaverDisabledForSite
                                    SideWindowOption.TRANSLATE_PAGE -> isPageTranslated
                                    else -> false
                                }
                                val trailingBadge = when (option) {
                                    SideWindowOption.TEXT_SIZE -> "$textZoomPercent%"
                                    SideWindowOption.AD_BLOCKER -> if (blockedAdsCount > 0L) "$blockedAdsCount" else null
                                    SideWindowOption.DARK_LIGHT_MODE -> themeMode.shortBadgeLabel
                                    SideWindowOption.NIGHT_MODE -> if (isNightModeEnabled) "On" else null
                                    SideWindowOption.TRANSLATE_PAGE -> if (isPageTranslated) "On" else null
                                    else -> null
                                }
                                val supportsLongPressSettings = option == SideWindowOption.AD_BLOCKER ||
                                    option == SideWindowOption.DATA_SAVER ||
                                    option == SideWindowOption.TRANSLATE_PAGE

                                SideWindowOptionRow(
                                    option = option,
                                    enabled = enabled,
                                    isToggleOption = option.isToggleOption,
                                    isDarkTheme = isDarkTheme,
                                    checked = isChecked,
                                    trailingBadge = trailingBadge,
                                    onClick = {
                                        onDismiss()
                                        onOptionClick(option)
                                    },
                                    onLongClick = if (supportsLongPressSettings) {
                                        {
                                            onDismiss()
                                            onOptionLongClick(option)
                                        }
                                    } else null
                                )
                            }

                            toggleOptions.forEach { renderOptionRow(it) }

                            if (toggleOptions.isNotEmpty() && actionOptions.isNotEmpty()) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }

                            actionOptions.forEach { renderOptionRow(it) }
                        }

                        // Soft bottom gradient fade so floating buttons stay crisp while options scroll underneath
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(68.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            menuSurfaceColor.copy(alpha = 0f),
                                            menuSurfaceColor.copy(alpha = 0.72f),
                                            menuSurfaceColor.copy(alpha = 0.94f)
                                        )
                                    )
                                )
                        )

                        // Floating Profile DP button (bottom-left) and Settings + Edit pill (bottom-right)
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shadowElevation = 6.dp,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            onDismiss()
                                            onOpenProfileSwitcher()
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        ProfileAvatarBadge(
                                            profile = activeProfile,
                                            size = 44.dp,
                                            showLockBadge = false
                                        )
                                    }
                                }
                                if (activeProfile.isGuest && onExitGuest != null) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shadowElevation = 6.dp,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                onDismiss()
                                                onExitGuest()
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Exit Guest",
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Exit Guest",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shadowElevation = 6.dp,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            onDismiss()
                                            onOpenSettings()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Settings,
                                            contentDescription = "Settings",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    VerticalDivider(
                                        modifier = Modifier.height(22.dp),
                                        thickness = 0.75.dp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.22f)
                                    )
                                    IconButton(
                                        onClick = {
                                            onDismiss()
                                            onEditSideWindow()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit Side Window",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp)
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
}
}

private fun shortcutTileShape(layout: SideWindowShortcutLayout): Shape = when (layout) {
    SideWindowShortcutLayout.COLORED,
    SideWindowShortcutLayout.PILL -> RoundedCornerShape(percent = 50)
    SideWindowShortcutLayout.SQUIRCLE -> RoundedCornerShape(14.dp)
    SideWindowShortcutLayout.MATERIAL -> CircleShape
}

private fun sideShortcutColor(id: SideWindowShortcutId): Color = when (id) {
    SideWindowShortcutId.FORWARD -> Color(0xFF4285F4)
    SideWindowShortcutId.RELOAD -> Color(0xFF26A69A)
    SideWindowShortcutId.BOOKMARK -> Color(0xFFF4B400)
    SideWindowShortcutId.DOWNLOAD -> Color(0xFF0F9D58)
    SideWindowShortcutId.SITE_INFO -> Color(0xFF5C6BC0)
    SideWindowShortcutId.NEW_TAB -> Color(0xFF29B6F6)
    SideWindowShortcutId.INCOGNITO -> Color(0xFFAB47BC)
    SideWindowShortcutId.HISTORY -> Color(0xFFEF6C00)
    SideWindowShortcutId.SAVED_PAGES -> Color(0xFF00897B)
    SideWindowShortcutId.FIND -> Color(0xFFEC407A)
    SideWindowShortcutId.SHARE -> Color(0xFF66BB6A)
    SideWindowShortcutId.READER -> Color(0xFF8D6E63)
}

@Composable
private fun SideWindowShortcutTile(
    shortcut: SideWindowShortcutId,
    layout: SideWindowShortcutLayout,
    isHome: Boolean,
    isLoading: Boolean,
    canGoForward: Boolean,
    isBookmarked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val enabled = when (shortcut) {
        SideWindowShortcutId.FORWARD -> canGoForward
        SideWindowShortcutId.RELOAD,
        SideWindowShortcutId.BOOKMARK,
        SideWindowShortcutId.FIND,
        SideWindowShortcutId.SHARE,
        SideWindowShortcutId.READER -> !isHome
        else -> true
    }
    val accent = sideShortcutColor(shortcut)
    val bgColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f)
        layout == SideWindowShortcutLayout.COLORED -> accent.copy(alpha = 0.22f)
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        shortcut == SideWindowShortcutId.BOOKMARK && isBookmarked -> MaterialTheme.colorScheme.primary
        layout == SideWindowShortcutLayout.COLORED -> accent
        else -> MaterialTheme.colorScheme.onSurface
    }
    val shape = shortcutTileShape(layout)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = shape,
            color = bgColor,
            border = if (layout == SideWindowShortcutLayout.COLORED && enabled) {
                BorderStroke(0.9.dp, accent.copy(alpha = 0.50f))
            } else null,
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
            when (shortcut) {
                SideWindowShortcutId.FORWARD -> Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = shortcut.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
                SideWindowShortcutId.RELOAD -> Icon(
                    imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                    contentDescription = shortcut.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
                SideWindowShortcutId.BOOKMARK -> Icon(
                    painter = painterResource(if (isBookmarked) R.drawable.ic_bookmark else R.drawable.ic_bookmark_border),
                    contentDescription = shortcut.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
                SideWindowShortcutId.DOWNLOAD -> Icon(
                    painter = painterResource(R.drawable.ic_download),
                    contentDescription = shortcut.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
                SideWindowShortcutId.SITE_INFO -> Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = shortcut.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
                SideWindowShortcutId.NEW_TAB -> Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = shortcut.label,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
                SideWindowShortcutId.INCOGNITO -> Icon(
                    painter = painterResource(R.drawable.ic_incognito),
                    contentDescription = shortcut.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
                SideWindowShortcutId.HISTORY -> Icon(
                    painter = painterResource(R.drawable.ic_history),
                    contentDescription = shortcut.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
                SideWindowShortcutId.SAVED_PAGES -> Icon(
                    imageVector = BreezeIcons.SaveOffline,
                    contentDescription = shortcut.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
                SideWindowShortcutId.FIND -> Icon(
                    painter = painterResource(R.drawable.ic_find),
                    contentDescription = shortcut.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
                SideWindowShortcutId.SHARE -> Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = shortcut.label,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
                SideWindowShortcutId.READER -> Icon(
                    imageVector = BreezeIcons.ReaderMode,
                    contentDescription = shortcut.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
            }
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = shortcut.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SideWindowOptionRow(
    option: SideWindowOption,
    enabled: Boolean,
    isToggleOption: Boolean = false,
    isDarkTheme: Boolean = false,
    checked: Boolean,
    trailingBadge: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    val tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val rowClickable = if (onLongClick != null) {
        Modifier.combinedClickable(
            enabled = true,
            onClick = { if (enabled) onClick() },
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            }
        )
    } else {
        Modifier.clickable(enabled = enabled, onClick = onClick)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(rowClickable)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SideWindowOptionIcon(
            option = option,
            tint = if (checked && enabled) MaterialTheme.colorScheme.primary else tint,
            isDarkTheme = isDarkTheme
        )
        Text(
            text = option.label,
            style = MaterialTheme.typography.bodyMedium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailingBadge != null) {
            Text(
                text = trailingBadge,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (isToggleOption) {
            RadioButton(
                selected = checked,
                onClick = null,
                enabled = enabled,
                colors = RadioButtonDefaults.colors(
                    selectedColor = MaterialTheme.colorScheme.primary,
                    unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    disabledSelectedColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
                    disabledUnselectedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
                )
            )
        } else if (checked) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Enabled",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SideWindowOptionIcon(
    option: SideWindowOption,
    tint: Color,
    isDarkTheme: Boolean = false
) {
    when (option) {
        SideWindowOption.READER_MODE -> Icon(BreezeIcons.ReaderMode, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.TRANSLATE_PAGE -> Icon(BreezeIcons.Translate, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.BLOCK_ELEMENTS -> Icon(BreezeIcons.Block, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.FULL_SCREEN -> Icon(BreezeIcons.Fullscreen, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.BUILT_IN_VIDEO_PLAYER -> Icon(BreezeIcons.Play, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.DATA_SAVER -> Icon(BreezeIcons.SaveOffline, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.AD_BLOCKER -> Icon(BreezeIcons.Shield, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.DESKTOP_MODE -> Icon(painterResource(R.drawable.ic_desktop), null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.CREATE_FAVORITE -> Icon(Icons.Rounded.Star, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.INSTALL_AS_APP -> Icon(Icons.Rounded.Add, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.FIND_IN_PAGE -> Icon(painterResource(R.drawable.ic_find), null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.DARK_LIGHT_MODE -> AnimatedContent(
            targetState = isDarkTheme,
            transitionSpec = {
                (fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.78f)) togetherWith
                    (fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.78f))
            },
            label = "menu_theme_icon"
        ) { dark ->
            Icon(
                imageVector = if (dark) BreezeIcons.DarkMode else BreezeIcons.LightMode,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        SideWindowOption.NIGHT_MODE -> Icon(BreezeIcons.DarkMode, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.EXIT -> Icon(BreezeIcons.ExitApp, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.OPEN_IN_APP -> Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.BLOCK_SITE_OPENING -> Icon(BreezeIcons.Block, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.DISABLE_DATA_SAVER_SITE -> Icon(BreezeIcons.Shield, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.SHARE -> Icon(Icons.Rounded.Share, null, tint = tint, modifier = Modifier.size(19.dp))
        SideWindowOption.BOOKMARKS -> Icon(painterResource(R.drawable.ic_bookmark_border), null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.TEXT_SIZE -> Icon(BreezeIcons.TextSize, null, tint = tint, modifier = Modifier.size(20.dp))
        SideWindowOption.ORIENTATION -> Icon(BreezeIcons.Rotate, null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun BottomFloatingMenuButton(
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            shadowElevation = 2.dp,
            modifier = Modifier.size(42.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                icon()
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
