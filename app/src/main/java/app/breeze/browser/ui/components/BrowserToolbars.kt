package app.breeze.browser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.breeze.browser.R
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.BrowserTab
import app.breeze.browser.data.SearchBarDisplayMode
import app.breeze.browser.data.SearchBarSwipeAction
import app.breeze.browser.data.SearchEngine
import app.breeze.browser.data.SecurityIconStatus
import app.breeze.browser.data.ToolbarCustomizationState
import app.breeze.browser.data.ToolbarIconId
import app.breeze.browser.data.ToolbarQuickShortcut
import kotlinx.coroutines.launch
import kotlin.math.abs

private val TOOLBAR_ICON_SIZE: Dp = 20.dp
private val TOOLBAR_HOME_ICON_SIZE: Dp = 21.dp
private val TOOLBAR_BUTTON_WIDTH: Dp = 44.dp
private val TOOLBAR_CIRCLE_SIZE: Dp = 38.dp
private val TOOLBAR_COMPACT_GAP: Dp = 0.dp
private val TOOLBAR_ROW_HEIGHT: Dp = 48.dp

data class TabMomentumSpec(
    val direction: Int, // -1 = previous tab, +1 = next tab, 0 = none
    val stepCount: Int
)

fun computeMomentumTabSteps(
    totalDragPx: Float,
    velocityXPxPerSec: Float,
    swipeThresholdPx: Float,
    densityPxPerDp: Float
): TabMomentumSpec {
    val safeDensity = densityPxPerDp.coerceAtLeast(1f)
    val velocityDpPerSec = abs(velocityXPxPerSec) / safeDensity
    val dragDp = abs(totalDragPx) / safeDensity
    val thresholdDp = (swipeThresholdPx / safeDensity).coerceAtLeast(24f)

    // Deadzone: reject accidental light taps or tiny jitters
    if (dragDp < thresholdDp * 0.45f && velocityDpPerSec < 450f) {
        return TabMomentumSpec(direction = 0, stepCount = 0)
    }

    val rawSignal = if (velocityDpPerSec >= 450f) velocityXPxPerSec else totalDragPx
    if (abs(rawSignal) < 1f) return TabMomentumSpec(direction = 0, stepCount = 0)
    // Dragging right (positive) navigates toward previous tabs (-1); dragging left navigates next (+1).
    val direction = if (rawSignal > 0f) -1 else 1

    val impulseScore = velocityDpPerSec + dragDp * 2.1f
    val steps = when {
        impulseScore < 720f -> 1
        impulseScore < 1150f -> 2
        impulseScore < 1650f -> 3
        impulseScore < 2200f -> 4
        impulseScore < 2800f -> 5
        impulseScore < 3500f -> 6
        else -> 7
    }
    return TabMomentumSpec(direction = direction, stepCount = steps)
}

fun resolveClampedTargetTabIndex(
    currentIndex: Int,
    direction: Int,
    steps: Int,
    tabCount: Int
): Int {
    if (tabCount <= 0) return -1
    if (tabCount == 1 || direction == 0 || steps <= 0) return currentIndex.coerceIn(0, tabCount - 1)
    return (currentIndex + direction * steps).coerceIn(0, tabCount - 1)
}

/**
 * Full single-row browser bar used in BOTH Top & Bottom Bar styles:
 * [Home circle] -> [Shield/Engine + Address Pill + Reload] -> [+ Primary circle] -> [Other icons] -> [Tab count] -> [3-dot]
 * When the Search Pill is tapped/focused, all side icons collapse smoothly and the pill
 * stretches full-width while swapping the Security Shield icon for the Search Engine icon.
 */
@Composable
fun BreezeCombinedToolbar(
    currentUrl: String,
    currentTitle: String = "",
    isHome: Boolean,
    isLoading: Boolean,
    progress: Float,
    isIncognito: Boolean,
    tabCount: Int,
    selectedEngine: SearchEngine,
    customSearchName: String = "",
    searchBarDisplayMode: SearchBarDisplayMode = SearchBarDisplayMode.WEBSITE_LINK,
    enableTabSwipe: Boolean = true,
    swipeAction: SearchBarSwipeAction = SearchBarSwipeAction.SWITCH_TAB,
    focusRequestToken: Int,
    onFocusRequestHandled: () -> Unit = {},
    isAtBottom: Boolean,
    detectedMediaCount: Int = 0,
    isHttps: Boolean = true,
    isProtectionActive: Boolean = true,
    securityStatus: SecurityIconStatus = SecurityIconStatus.NEUTRAL,
    onSecurityIconClick: () -> Unit = {},
    onSearchFocusChanged: (Boolean) -> Unit = {},
    onSearchQueryChanged: (String) -> Unit = {},
    onSelectEngine: (SearchEngine) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onMediaGrabberClick: () -> Unit,
    onHomeClick: () -> Unit,
    onTabCountClick: () -> Unit,
    overflowMenuContent: @Composable (expanded: Boolean, onDismiss: () -> Unit) -> Unit,
    onMenuClick: () -> Unit,
    menuExpanded: Boolean,
    onMenuDismiss: () -> Unit,
    onSwipePrevTab: () -> Unit = {},
    onSwipeNextTab: () -> Unit = {},
    onMomentumSwipeTab: ((direction: Int, steps: Int) -> Unit)? = null,
    onSwipeBack: () -> Unit = {},
    onSwipeForward: () -> Unit = {},
    onToolbarLongPress: () -> Unit = {},
    assignedLongPressIcons: Set<ToolbarIconId> = emptySet(),
    onIconLongPress: (ToolbarIconId) -> Unit = {},
    toolbarCustomization: ToolbarCustomizationState = ToolbarCustomizationState(),
    canGoBack: Boolean = false,
    canGoForward: Boolean = false,
    onBackClick: () -> Unit = {},
    onForwardClick: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onSavePageClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onNewTabClick: () -> Unit = {},
    onReloadClick: () -> Unit = {},
    onToggleFavoriteClick: () -> Unit = {},
    isCurrentFavorite: Boolean = false,
    onOpenSearchOverlay: (() -> Unit)? = null,
    isSearchExpanded: Boolean = false,
    externalClearFocusToken: Int = 0,
    externalQueryOverride: String = "",
    externalQueryOverrideToken: Int = 0,
    onMicClick: () -> Unit = {},
    onIncognitoClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isSearchFocused by remember { mutableStateOf(false) }
    val effectiveExpanded = isSearchExpanded || isSearchFocused
    val rowSpacing by animateDpAsState(
        targetValue = if (effectiveExpanded) 0.dp else 2.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "toolbarRowSpacing"
    )
    val pillShadow by animateDpAsState(
        targetValue = if (effectiveExpanded) 3.dp else 1.5.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "toolbarPillShadow"
    )
    val pillBorderWidth by animateDpAsState(
        targetValue = if (effectiveExpanded) 1.dp else 0.6.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "toolbarPillBorderWidth"
    )
    val pillBorderColor by animateColorAsState(
        targetValue = if (effectiveExpanded) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        },
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "toolbarPillBorderColor"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (isAtBottom && isLoading) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            } else if (isAtBottom) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isWide = maxWidth >= 560.dp
                val hasRightOptionalIcons = toolbarCustomization.showDownloadIcon ||
                    toolbarCustomization.showSaveIcon ||
                    toolbarCustomization.showHistoryIcon ||
                    toolbarCustomization.showFavoriteIcon ||
                    toolbarCustomization.showMediaGrabberIcon
                val maxOptionalStripWidth = if (isWide) 220.dp else 92.dp

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 4.dp,
                            end = 4.dp,
                            top = if (isAtBottom) 2.dp else 1.dp,
                            bottom = 2.dp
                        )
                        .height(TOOLBAR_ROW_HEIGHT),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(rowSpacing)
                ) {
                    // Left group: Home circle (+ optional Back/Forward) — collapses smoothly while searching
                    AnimatedVisibility(
                        visible = !effectiveExpanded,
                        enter = fadeIn(tween(200)) + expandHorizontally(
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                            expandFrom = Alignment.Start
                        ),
                        exit = fadeOut(tween(130)) + shrinkHorizontally(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            shrinkTowards = Alignment.Start
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TOOLBAR_COMPACT_GAP)
                        ) {
                            ToolbarCircleButton(
                                onClick = onHomeClick,
                                onLongClick = if (ToolbarIconId.HOME in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.HOME) } } else null,
                                containerColor = if (isHome) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Home,
                                    contentDescription = "Home",
                                    tint = if (isHome) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(TOOLBAR_HOME_ICON_SIZE)
                                )
                            }
                            if (toolbarCustomization.showBackForwardIcons) {
                                ToolbarCircleButton(
                                    onClick = onBackClick,
                                    onLongClick = if (ToolbarIconId.BACK in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.BACK) } } else null,
                                    enabled = !isHome && canGoBack
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = if (!isHome && canGoBack) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                    )
                                }
                                ToolbarCircleButton(
                                    onClick = onForwardClick,
                                    onLongClick = if (ToolbarIconId.FORWARD in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.FORWARD) } } else null,
                                    enabled = !isHome && canGoForward
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = "Forward",
                                        tint = if (!isHome && canGoForward) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                    )
                                }
                            }
                        }
                    }

                    // Center Search Pill — stretches full width smoothly when expanded
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = pillShadow,
                        border = BorderStroke(
                            width = pillBorderWidth,
                            color = pillBorderColor
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(min = 104.dp)
                            .padding(horizontal = 2.dp, vertical = 3.dp)
                            .fillMaxHeight()
                            .testTag("toolbar_search_pill")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Security Shield (default/result state) <-> Search Engine Icon (searching state)
                            AnimatedContent(
                                targetState = effectiveExpanded,
                                transitionSpec = {
                                    (fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.72f)) togetherWith
                                        (fadeOut(tween(130)) + scaleOut(tween(130), targetScale = 0.72f))
                                },
                                label = "search_leading_icon"
                            ) { searching ->
                                if (searching) {
                                    SearchEngineSelectorButton(
                                        selectedEngine = selectedEngine,
                                        customSearchName = customSearchName,
                                        onSelectEngine = onSelectEngine,
                                        compactInPill = true
                                    )
                                } else {
                                    SecurityShieldIconButton(
                                        isHome = isHome,
                                        isHttps = isHttps,
                                        isProtectionActive = isProtectionActive,
                                        securityStatus = securityStatus,
                                        onClick = onSecurityIconClick,
                                        onLongClick = if (ToolbarIconId.SECURITY in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.SECURITY) } } else null
                                    )
                                }
                            }

                            AddressSearchPill(
                                currentUrl = currentUrl,
                                currentTitle = currentTitle,
                                isHome = isHome,
                                isIncognito = isIncognito,
                                searchBarDisplayMode = searchBarDisplayMode,
                                enableTabSwipe = enableTabSwipe,
                                swipeAction = swipeAction,
                                focusRequestToken = focusRequestToken,
                                onFocusRequestHandled = onFocusRequestHandled,
                                embeddedInPill = true,
                                useCompactHostDisplay = true,
                                externalClearFocusToken = externalClearFocusToken,
                                externalQueryOverride = externalQueryOverride,
                                externalQueryOverrideToken = externalQueryOverrideToken,
                                isSearchExpanded = effectiveExpanded,
                                onFocusChanged = { focused ->
                                    isSearchFocused = focused
                                    onSearchFocusChanged(focused)
                                },
                                onQueryChanged = onSearchQueryChanged,
                                onSubmitQuery = onSubmitQuery,
                                onSwipePrevTab = onSwipePrevTab,
                                onSwipeNextTab = onSwipeNextTab,
                                onMomentumSwipeTab = onMomentumSwipeTab,
                                onSwipeBack = onSwipeBack,
                                onSwipeForward = onSwipeForward,
                                onLongPress = onToolbarLongPress,
                                onOpenSearchOverlay = onOpenSearchOverlay,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )

                            // Collapsed state: Reload icon inside right edge on non-home pages
                            AnimatedVisibility(
                                visible = !effectiveExpanded && !isHome,
                                enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.75f),
                                exit = fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.75f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .toolbarIconClick(
                                            enabled = true,
                                            onClick = onReloadClick,
                                            onLongClick = if (ToolbarIconId.RELOAD in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.RELOAD) } } else null
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                        contentDescription = if (isLoading) "Stop loading" else "Reload page",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Expanded state: EXACTLY two icons inside right edge — Mic and Incognito
                            ExpandedSearchBarActions(
                                visible = effectiveExpanded,
                                isIncognito = isIncognito,
                                onMicClick = onMicClick,
                                onIncognitoClick = onIncognitoClick
                            )
                        }
                    }

                    // Right group: [+ primary circle], optional/media, [Tabs], [3-dot] — collapses smoothly while searching
                    AnimatedVisibility(
                        visible = !effectiveExpanded,
                        enter = fadeIn(tween(200)) + expandHorizontally(
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                            expandFrom = Alignment.End
                        ),
                        exit = fadeOut(tween(130)) + shrinkHorizontally(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            shrinkTowards = Alignment.End
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TOOLBAR_COMPACT_GAP)
                        ) {
                            // Highlighted primary "+" button (New Tab) controlled by Search Bar settings
                            if (toolbarCustomization.showNewTabIcon) {
                                ToolbarCircleButton(
                                    onClick = onNewTabClick,
                                    onLongClick = if (ToolbarIconId.NEW_TAB in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.NEW_TAB) } } else null,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    borderColor = Color.Transparent
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "New tab",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            if (hasRightOptionalIcons) {
                                Row(
                                    modifier = Modifier
                                        .widthIn(max = maxOptionalStripWidth)
                                        .horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(TOOLBAR_COMPACT_GAP)
                                ) {
                                    if (toolbarCustomization.showMediaGrabberIcon) {
                                        Box(contentAlignment = Alignment.Center) {
                                            ToolbarCircleButton(
                                                onClick = onMediaGrabberClick,
                                                onLongClick = if (ToolbarIconId.GRABBER in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.GRABBER) } } else null
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_media_grabber),
                                                    contentDescription = "Media grabber",
                                                    tint = if (detectedMediaCount > 0) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                                )
                                            }
                                            if (detectedMediaCount > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(top = 5.dp, end = 4.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary)
                                                        .padding(horizontal = 3.5.dp, vertical = 1.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = if (detectedMediaCount > 99) "99+" else "$detectedMediaCount",
                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                        fontSize = 7.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        lineHeight = 8.5.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (toolbarCustomization.showDownloadIcon) {
                                        ToolbarCircleButton(
                                            onClick = onDownloadsClick,
                                            onLongClick = if (ToolbarIconId.DOWNLOADS in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.DOWNLOADS) } } else null
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_download),
                                                contentDescription = "Downloads",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                            )
                                        }
                                    }
                                    if (toolbarCustomization.showFavoriteIcon) {
                                        ToolbarCircleButton(
                                            onClick = onToggleFavoriteClick,
                                            onLongClick = if (ToolbarIconId.FAVORITE in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.FAVORITE) } } else null,
                                            enabled = !isHome
                                        ) {
                                            Icon(
                                                imageVector = if (isCurrentFavorite) Icons.Rounded.Star else StarOutlineIcon,
                                                contentDescription = if (isCurrentFavorite) "Remove from favorites" else "Add to favorites",
                                                tint = when {
                                                    isHome -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                                    isCurrentFavorite -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                            )
                                        }
                                    }
                                    if (toolbarCustomization.showSaveIcon) {
                                        ToolbarCircleButton(
                                            onClick = onSavePageClick,
                                            onLongClick = if (ToolbarIconId.SAVE in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.SAVE) } } else null,
                                            enabled = !isHome
                                        ) {
                                            Icon(
                                                imageVector = BreezeIcons.SaveOffline,
                                                contentDescription = "Save page",
                                                tint = if (!isHome) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                                modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                            )
                                        }
                                    }
                                    if (toolbarCustomization.showHistoryIcon) {
                                        ToolbarCircleButton(
                                            onClick = onHistoryClick,
                                            onLongClick = if (ToolbarIconId.HISTORY in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.HISTORY) } } else null
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_history),
                                                contentDescription = "History",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                            )
                                        }
                                    }
                                }
                            }

                            // Tab count circle button
                            TabCountButton(
                                count = tabCount,
                                isIncognito = isIncognito,
                                onClick = onTabCountClick,
                                onLongClick = if (ToolbarIconId.TABS in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.TABS) } } else null,
                                compactInPill = true,
                                circleBackground = true
                            )

                            // 3-dot menu circle button
                            Box {
                                ToolbarCircleButton(
                                    onClick = onMenuClick,
                                    onLongClick = if (ToolbarIconId.MENU in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.MENU) } } else null
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "More options",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                    )
                                }
                                overflowMenuContent(menuExpanded, onMenuDismiss)
                            }
                        }
                    }
                }
            }

            if (!isAtBottom && isLoading) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            } else if (!isAtBottom) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            }
        }
    }
}

/**
 * Top bar for "Both (Top + Bottom Split)" style:
 * [Home circle] -> [Shield/Engine + Address Pill + Reload] -> [+ Primary circle] -> [Media grabber]
 */
@Composable
fun BreezeSplitTopToolbar(
    currentUrl: String,
    currentTitle: String = "",
    isHome: Boolean,
    isLoading: Boolean,
    progress: Float,
    isIncognito: Boolean,
    selectedEngine: SearchEngine,
    customSearchName: String = "",
    searchBarDisplayMode: SearchBarDisplayMode = SearchBarDisplayMode.WEBSITE_LINK,
    enableTabSwipe: Boolean = true,
    swipeAction: SearchBarSwipeAction = SearchBarSwipeAction.SWITCH_TAB,
    focusRequestToken: Int,
    onFocusRequestHandled: () -> Unit = {},
    detectedMediaCount: Int = 0,
    isHttps: Boolean = true,
    isProtectionActive: Boolean = true,
    securityStatus: SecurityIconStatus = SecurityIconStatus.NEUTRAL,
    onSecurityIconClick: () -> Unit = {},
    onSearchFocusChanged: (Boolean) -> Unit = {},
    onSearchQueryChanged: (String) -> Unit = {},
    onSelectEngine: (SearchEngine) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onMediaGrabberClick: () -> Unit,
    onHomeClick: () -> Unit = {},
    onSwipePrevTab: () -> Unit = {},
    onSwipeNextTab: () -> Unit = {},
    onMomentumSwipeTab: ((direction: Int, steps: Int) -> Unit)? = null,
    onSwipeBack: () -> Unit = {},
    onSwipeForward: () -> Unit = {},
    onToolbarLongPress: () -> Unit = {},
    assignedLongPressIcons: Set<ToolbarIconId> = emptySet(),
    onIconLongPress: (ToolbarIconId) -> Unit = {},
    toolbarCustomization: ToolbarCustomizationState = ToolbarCustomizationState(),
    canGoBack: Boolean = false,
    canGoForward: Boolean = false,
    onBackClick: () -> Unit = {},
    onForwardClick: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onSavePageClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onNewTabClick: () -> Unit = {},
    onReloadClick: () -> Unit = {},
    onToggleFavoriteClick: () -> Unit = {},
    isCurrentFavorite: Boolean = false,
    onOpenSearchOverlay: (() -> Unit)? = null,
    isSearchExpanded: Boolean = false,
    externalClearFocusToken: Int = 0,
    externalQueryOverride: String = "",
    externalQueryOverrideToken: Int = 0,
    onMicClick: () -> Unit = {},
    onIncognitoClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isSearchFocused by remember { mutableStateOf(false) }
    val effectiveExpanded = isSearchExpanded || isSearchFocused
    val rowSpacing by animateDpAsState(
        targetValue = if (effectiveExpanded) 0.dp else 2.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "splitRowSpacing"
    )
    val pillShadow by animateDpAsState(
        targetValue = if (effectiveExpanded) 3.dp else 1.5.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "splitPillShadow"
    )
    val pillBorderWidth by animateDpAsState(
        targetValue = if (effectiveExpanded) 1.dp else 0.6.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "splitPillBorderWidth"
    )
    val pillBorderColor by animateColorAsState(
        targetValue = if (effectiveExpanded) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        },
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "splitPillBorderColor"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isWide = maxWidth >= 560.dp
                val hasRightOptionalIcons = toolbarCustomization.showDownloadIcon ||
                    toolbarCustomization.showSaveIcon ||
                    toolbarCustomization.showHistoryIcon ||
                    toolbarCustomization.showFavoriteIcon
                val maxOptionalStripWidth = if (isWide) 240.dp else 112.dp

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 1.dp, bottom = 2.dp)
                        .height(TOOLBAR_ROW_HEIGHT),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(rowSpacing)
                ) {
                    AnimatedVisibility(
                        visible = !effectiveExpanded,
                        enter = fadeIn(tween(200)) + expandHorizontally(
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                            expandFrom = Alignment.Start
                        ),
                        exit = fadeOut(tween(130)) + shrinkHorizontally(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            shrinkTowards = Alignment.Start
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TOOLBAR_COMPACT_GAP)
                        ) {
                            ToolbarCircleButton(
                                onClick = onHomeClick,
                                onLongClick = if (ToolbarIconId.HOME in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.HOME) } } else null,
                                containerColor = if (isHome) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Home,
                                    contentDescription = "Home",
                                    tint = if (isHome) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(TOOLBAR_HOME_ICON_SIZE)
                                )
                            }
                            if (toolbarCustomization.showBackForwardIcons) {
                                ToolbarCircleButton(
                                    onClick = onBackClick,
                                    onLongClick = if (ToolbarIconId.BACK in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.BACK) } } else null,
                                    enabled = !isHome && canGoBack
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = if (!isHome && canGoBack) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                    )
                                }
                                ToolbarCircleButton(
                                    onClick = onForwardClick,
                                    onLongClick = if (ToolbarIconId.FORWARD in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.FORWARD) } } else null,
                                    enabled = !isHome && canGoForward
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = "Forward",
                                        tint = if (!isHome && canGoForward) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                    )
                                }
                            }
                        }
                    }

                    // Standalone search bar pill
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = pillShadow,
                        border = BorderStroke(
                            width = pillBorderWidth,
                            color = pillBorderColor
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(min = 104.dp)
                            .padding(horizontal = 2.dp, vertical = 3.dp)
                            .fillMaxHeight()
                            .testTag("split_toolbar_search_pill")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AnimatedContent(
                                targetState = effectiveExpanded,
                                transitionSpec = {
                                    (fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.72f)) togetherWith
                                        (fadeOut(tween(130)) + scaleOut(tween(130), targetScale = 0.72f))
                                },
                                label = "split_search_leading_icon"
                            ) { searching ->
                                if (searching) {
                                    SearchEngineSelectorButton(
                                        selectedEngine = selectedEngine,
                                        customSearchName = customSearchName,
                                        onSelectEngine = onSelectEngine,
                                        compactInPill = true
                                    )
                                } else {
                                    SecurityShieldIconButton(
                                        isHome = isHome,
                                        isHttps = isHttps,
                                        isProtectionActive = isProtectionActive,
                                        securityStatus = securityStatus,
                                        onClick = onSecurityIconClick,
                                        onLongClick = if (ToolbarIconId.SECURITY in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.SECURITY) } } else null
                                    )
                                }
                            }
                            AddressSearchPill(
                                currentUrl = currentUrl,
                                currentTitle = currentTitle,
                                isHome = isHome,
                                isIncognito = isIncognito,
                                searchBarDisplayMode = searchBarDisplayMode,
                                enableTabSwipe = enableTabSwipe,
                                swipeAction = swipeAction,
                                focusRequestToken = focusRequestToken,
                                onFocusRequestHandled = onFocusRequestHandled,
                                embeddedInPill = true,
                                useCompactHostDisplay = true,
                                externalClearFocusToken = externalClearFocusToken,
                                externalQueryOverride = externalQueryOverride,
                                externalQueryOverrideToken = externalQueryOverrideToken,
                                isSearchExpanded = effectiveExpanded,
                                onFocusChanged = { focused ->
                                    isSearchFocused = focused
                                    onSearchFocusChanged(focused)
                                },
                                onQueryChanged = onSearchQueryChanged,
                                onSubmitQuery = onSubmitQuery,
                                onSwipePrevTab = onSwipePrevTab,
                                onSwipeNextTab = onSwipeNextTab,
                                onMomentumSwipeTab = onMomentumSwipeTab,
                                onSwipeBack = onSwipeBack,
                                onSwipeForward = onSwipeForward,
                                onLongPress = onToolbarLongPress,
                                onOpenSearchOverlay = onOpenSearchOverlay,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                            AnimatedVisibility(
                                visible = !effectiveExpanded && !isHome,
                                enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.75f),
                                exit = fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.75f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .toolbarIconClick(
                                            enabled = true,
                                            onClick = onReloadClick,
                                            onLongClick = if (ToolbarIconId.RELOAD in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.RELOAD) } } else null
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                        contentDescription = if (isLoading) "Stop loading" else "Reload page",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            ExpandedSearchBarActions(
                                visible = effectiveExpanded,
                                isIncognito = isIncognito,
                                onMicClick = onMicClick,
                                onIncognitoClick = onIncognitoClick
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = !effectiveExpanded,
                        enter = fadeIn(tween(200)) + expandHorizontally(
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                            expandFrom = Alignment.End
                        ),
                        exit = fadeOut(tween(130)) + shrinkHorizontally(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            shrinkTowards = Alignment.End
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TOOLBAR_COMPACT_GAP)
                        ) {
                            if (toolbarCustomization.showNewTabIcon) {
                                ToolbarCircleButton(
                                    onClick = onNewTabClick,
                                    onLongClick = if (ToolbarIconId.NEW_TAB in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.NEW_TAB) } } else null,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    borderColor = Color.Transparent
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "New tab",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (hasRightOptionalIcons) {
                                Row(
                                    modifier = Modifier
                                        .widthIn(max = maxOptionalStripWidth)
                                        .horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(TOOLBAR_COMPACT_GAP)
                                ) {
                                    if (toolbarCustomization.showFavoriteIcon) {
                                        ToolbarCircleButton(
                                            onClick = onToggleFavoriteClick,
                                            onLongClick = if (ToolbarIconId.FAVORITE in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.FAVORITE) } } else null,
                                            enabled = !isHome
                                        ) {
                                            Icon(
                                                imageVector = if (isCurrentFavorite) Icons.Rounded.Star else StarOutlineIcon,
                                                contentDescription = if (isCurrentFavorite) "Remove from favorites" else "Add to favorites",
                                                tint = when {
                                                    isHome -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                                    isCurrentFavorite -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                            )
                                        }
                                    }
                                    if (toolbarCustomization.showDownloadIcon) {
                                        ToolbarCircleButton(
                                            onClick = onDownloadsClick,
                                            onLongClick = if (ToolbarIconId.DOWNLOADS in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.DOWNLOADS) } } else null
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_download),
                                                contentDescription = "Downloads",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                            )
                                        }
                                    }
                                    if (toolbarCustomization.showSaveIcon) {
                                        ToolbarCircleButton(
                                            onClick = onSavePageClick,
                                            onLongClick = if (ToolbarIconId.SAVE in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.SAVE) } } else null,
                                            enabled = !isHome
                                        ) {
                                            Icon(
                                                imageVector = BreezeIcons.SaveOffline,
                                                contentDescription = "Save page",
                                                tint = if (!isHome) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                                modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                            )
                                        }
                                    }
                                    if (toolbarCustomization.showHistoryIcon) {
                                        ToolbarCircleButton(
                                            onClick = onHistoryClick,
                                            onLongClick = if (ToolbarIconId.HISTORY in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.HISTORY) } } else null
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_history),
                                                contentDescription = "History",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                            )
                                        }
                                    }
                                }
                            }

                            // Media grabber icon controlled by Search Bar settings (with live badge count)
                            if (toolbarCustomization.showMediaGrabberIcon) {
                                Box(contentAlignment = Alignment.Center) {
                                    ToolbarCircleButton(
                                        onClick = onMediaGrabberClick,
                                        onLongClick = if (ToolbarIconId.GRABBER in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.GRABBER) } } else null
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_media_grabber),
                                            contentDescription = "Media grabber",
                                            tint = if (detectedMediaCount > 0) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                        )
                                    }
                                    if (detectedMediaCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 5.dp, end = 4.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                                .padding(horizontal = 3.5.dp, vertical = 1.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (detectedMediaCount > 99) "99+" else "$detectedMediaCount",
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                fontSize = 7.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                lineHeight = 8.5.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            } else {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            }
        }
    }
}

private val StarOutlineIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "StarOutline",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(androidx.compose.ui.graphics.Color.Black)
        ) {
            moveTo(22f, 9.24f)
            lineToRelative(-7.19f, -0.62f)
            lineTo(12f, 2f)
            lineTo(9.19f, 8.63f)
            lineTo(2f, 9.24f)
            lineToRelative(5.46f, 4.73f)
            lineTo(5.82f, 21f)
            lineTo(12f, 17.27f)
            lineTo(18.18f, 21f)
            lineToRelative(-1.63f, -7.03f)
            lineTo(22f, 9.24f)
            close()
            moveTo(12f, 15.4f)
            lineToRelative(-3.76f, 2.27f)
            lineToRelative(1f, -4.28f)
            lineToRelative(-3.32f, -2.88f)
            lineToRelative(4.38f, -0.38f)
            lineTo(12f, 6.1f)
            lineToRelative(1.71f, 4.04f)
            lineToRelative(4.38f, 0.38f)
            lineToRelative(-3.32f, 2.88f)
            lineToRelative(1f, 4.28f)
            lineTo(12f, 15.4f)
            close()
        }
    }.build()
}

/**
 * Bottom bar for "Both (Top + Bottom Split)" style:
 * [Previous page ←] [Next page →] [Home] [Tab count] [3-dot menu]
 */
@Composable
fun BreezeSplitBottomToolbar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    isHome: Boolean,
    isIncognito: Boolean,
    tabCount: Int,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onHomeClick: () -> Unit,
    onTabCountClick: () -> Unit,
    menuExpanded: Boolean,
    onMenuClick: () -> Unit,
    onMenuDismiss: () -> Unit,
    overflowMenuContent: @Composable (expanded: Boolean, onDismiss: () -> Unit) -> Unit,
    assignedLongPressIcons: Set<ToolbarIconId> = emptySet(),
    onIconLongPress: (ToolbarIconId) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 2.dp,
                border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .height(TOOLBAR_ROW_HEIGHT)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // 1. Previous page ←
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .toolbarIconClick(
                                enabled = canGoBack,
                                onClick = onBackClick,
                                onLongClick = if (ToolbarIconId.BACK in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.BACK) } } else null
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Previous page",
                            tint = if (canGoBack) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                        )
                    }

                    // 2. Next page →
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .toolbarIconClick(
                                enabled = canGoForward,
                                onClick = onForwardClick,
                                onLongClick = if (ToolbarIconId.FORWARD in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.FORWARD) } } else null
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Next page",
                            tint = if (canGoForward) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                        )
                    }

                    // 3. Home (slightly larger)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .toolbarIconClick(
                                enabled = true,
                                onClick = onHomeClick,
                                onLongClick = if (ToolbarIconId.HOME in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.HOME) } } else null
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = "Home",
                            tint = if (isHome) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.size(TOOLBAR_HOME_ICON_SIZE)
                        )
                    }

                    // 4. Tab count
                    TabCountButton(
                        count = tabCount,
                        isIncognito = isIncognito,
                        onClick = onTabCountClick,
                        onLongClick = if (ToolbarIconId.TABS in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.TABS) } } else null,
                        compactInPill = true
                    )

                    // 5. 3-dot menu
                    Box {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .toolbarIconClick(
                                    enabled = true,
                                    onClick = onMenuClick,
                                    onLongClick = if (ToolbarIconId.MENU in assignedLongPressIcons) { { onIconLongPress(ToolbarIconId.MENU) } } else null
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                            )
                        }
                        overflowMenuContent(menuExpanded, onMenuDismiss)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.toolbarIconClick(
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?
): Modifier {
    val haptic = LocalHapticFeedback.current
    return if (onLongClick != null) {
        this.combinedClickable(
            enabled = true,
            onClick = { if (enabled) onClick() },
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            }
        )
    } else {
        this.clickable(enabled = enabled, onClick = onClick)
    }
}

@Composable
private fun ToolbarCircleButton(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    width: Dp = TOOLBAR_BUTTON_WIDTH,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .clip(CircleShape)
            .toolbarIconClick(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = if (enabled) containerColor else containerColor.copy(alpha = 0.55f),
            border = if (borderColor != Color.Transparent) BorderStroke(0.5.dp, borderColor) else null,
            modifier = Modifier.size(TOOLBAR_CIRCLE_SIZE)
        ) {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
        }
    }
}

@Composable
private fun SecurityShieldIconButton(
    isHome: Boolean,
    isHttps: Boolean,
    isProtectionActive: Boolean,
    securityStatus: SecurityIconStatus = SecurityIconStatus.NEUTRAL,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val showSlash = !isHome && (!isProtectionActive || !isHttps)
    val iconTint = when (securityStatus) {
        SecurityIconStatus.SECURE -> Color(0xFF22C55E)   // Green: secure HTTPS connection
        SecurityIconStatus.WARNING -> Color(0xFFF59E0B)  // Orange: warning / mixed content / paused protection
        SecurityIconStatus.INSECURE -> Color(0xFFEF4444) // Red: insecure HTTP or SSL/certificate error
        SecurityIconStatus.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .toolbarIconClick(
                enabled = true,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (showSlash) BreezeIcons.ShieldSlashOutline else BreezeIcons.ShieldOutline,
            contentDescription = "Site security and tracking protection",
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ToolbarPillIconButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    width: Dp = TOOLBAR_BUTTON_WIDTH,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun SearchEngineIcon(
    engine: SearchEngine,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    val iconRes = when (engine) {
        SearchEngine.GOOGLE -> R.drawable.ic_se_google
        SearchEngine.BING -> R.drawable.ic_se_bing
        SearchEngine.BRAVE, SearchEngine.BRAVE_SEARCH -> R.drawable.ic_se_brave
        SearchEngine.STARTPAGE -> R.drawable.ic_se_startpage
        SearchEngine.DUCKDUCKGO -> R.drawable.ic_se_duckduckgo
        SearchEngine.SEARXNG -> R.drawable.ic_se_searxng
        SearchEngine.MOJEEK -> R.drawable.ic_se_mojeek
        SearchEngine.YACY -> R.drawable.ic_se_yacy
        SearchEngine.METAGER -> R.drawable.ic_se_metager
        SearchEngine.QWANT -> R.drawable.ic_se_qwant
        SearchEngine.KAGI -> R.drawable.ic_se_kagi
        SearchEngine.SWISSCOWS -> R.drawable.ic_se_swisscows
        SearchEngine.ECOSIA -> R.drawable.ic_se_ecosia
        SearchEngine.CUSTOM -> null
    }
    if (iconRes != null) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = engine.label,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
        )
    } else {
        Icon(
            painter = painterResource(R.drawable.ic_globe),
            contentDescription = engine.label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = modifier.size(size)
        )
    }
}

@Composable
fun SearchEngineSelectorButton(
    selectedEngine: SearchEngine,
    customSearchName: String = "",
    onSelectEngine: (SearchEngine) -> Unit,
    compactInPill: Boolean = false,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val buttonSize = if (compactInPill) 34.dp else 36.dp
    val iconSize = TOOLBAR_ICON_SIZE

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(buttonSize)
                .clip(CircleShape)
                .background(
                    if (compactInPill) {
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                )
                .clickable { expanded = true },
            contentAlignment = Alignment.Center
        ) {
            SearchEngineIcon(engine = selectedEngine, size = iconSize)
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.heightIn(max = 360.dp)
        ) {
            Text(
                text = "Search engine",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            SearchEngine.entries.forEach { engine ->
                val isSelected = engine == selectedEngine
                val displayLabel = if (engine == SearchEngine.CUSTOM && customSearchName.isNotBlank()) {
                    customSearchName
                } else {
                    engine.label
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = displayLabel,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            SearchEngineIcon(engine = engine, size = 20.dp)
                        }
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else null,
                    onClick = {
                        onSelectEngine(engine)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AddressSearchPill(
    currentUrl: String,
    currentTitle: String = "",
    isHome: Boolean,
    isIncognito: Boolean,
    searchBarDisplayMode: SearchBarDisplayMode = SearchBarDisplayMode.WEBSITE_LINK,
    enableTabSwipe: Boolean = true,
    swipeAction: SearchBarSwipeAction = SearchBarSwipeAction.SWITCH_TAB,
    focusRequestToken: Int,
    onFocusRequestHandled: () -> Unit = {},
    embeddedInPill: Boolean = false,
    useCompactHostDisplay: Boolean = false,
    externalClearFocusToken: Int = 0,
    externalQueryOverride: String = "",
    externalQueryOverrideToken: Int = 0,
    isSearchExpanded: Boolean = false,
    onFocusChanged: (Boolean) -> Unit = {},
    onQueryChanged: (String) -> Unit = {},
    onSubmitQuery: (String) -> Unit,
    onSwipePrevTab: () -> Unit = {},
    onSwipeNextTab: () -> Unit = {},
    onMomentumSwipeTab: ((direction: Int, steps: Int) -> Unit)? = null,
    onSwipeBack: () -> Unit = {},
    onSwipeForward: () -> Unit = {},
    onLongPress: () -> Unit = {},
    onOpenSearchOverlay: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var isFocused by remember { mutableStateOf(false) }
    var fieldValue by remember(currentUrl, isHome) {
        mutableStateOf(TextFieldValue(if (isHome) "" else currentUrl))
    }
    var dragAccumulated by remember { mutableFloatStateOf(0f) }
    val visualSwipeOffsetPx = remember { Animatable(0f) }
    val swipeThresholdPx = with(density) { 56.dp.toPx() }
    val maxVisualShiftPx = with(density) { 16.dp.toPx() }

    BackHandler(enabled = isFocused || isSearchExpanded) {
        keyboardController?.hide()
        focusManager.clearFocus()
        onFocusChanged(false)
    }

    LaunchedEffect(externalClearFocusToken) {
        if (externalClearFocusToken > 0) {
            keyboardController?.hide()
            focusManager.clearFocus()
            isFocused = false
            val resetText = if (isHome) "" else currentUrl
            fieldValue = TextFieldValue(resetText)
        }
    }

    LaunchedEffect(externalQueryOverrideToken) {
        if (externalQueryOverrideToken > 0) {
            fieldValue = TextFieldValue(
                text = externalQueryOverride,
                selection = TextRange(externalQueryOverride.length)
            )
            onQueryChanged(externalQueryOverride)
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    LaunchedEffect(focusRequestToken) {
        if (focusRequestToken > 0) {
            if (onOpenSearchOverlay != null) {
                onOpenSearchOverlay()
            } else {
                val full = if (isHome) "" else currentUrl
                fieldValue = TextFieldValue(
                    text = full,
                    selection = TextRange(0, full.length)
                )
                onQueryChanged(full)
                runCatching { focusRequester.requestFocus() }
                keyboardController?.show()
            }
            onFocusRequestHandled()
        }
    }

    val displayText = if (isHome) {
        if (isIncognito) "Search privately" else "Search or type URL"
    } else if (searchBarDisplayMode == SearchBarDisplayMode.WEBSITE_NAME) {
        currentTitle.ifBlank { UrlUtils.displayHost(currentUrl) }
    } else if (useCompactHostDisplay) {
        UrlUtils.displayHost(currentUrl).ifBlank { currentUrl }
    } else {
        currentUrl.ifBlank { UrlUtils.displayHost(currentUrl) }
    }

    val dragFraction = (abs(visualSwipeOffsetPx.value) / maxVisualShiftPx).coerceIn(0f, 1f)

    Surface(
        modifier = modifier
            .then(if (embeddedInPill) Modifier else Modifier.height(40.dp))
            .clip(CircleShape)
            .pointerInput(isFocused, enableTabSwipe, swipeAction) {
                if (!isFocused && enableTabSwipe) {
                    val velocityTracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragAccumulated = 0f
                            velocityTracker.resetTracking()
                        },
                        onDragEnd = {
                            val totalDrag = dragAccumulated
                            dragAccumulated = 0f
                            val velocityX = velocityTracker.calculateVelocity().x
                            scope.launch {
                                visualSwipeOffsetPx.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                                )
                            }
                            when (swipeAction) {
                                SearchBarSwipeAction.SWITCH_TAB -> {
                                    val momentum = computeMomentumTabSteps(
                                        totalDragPx = totalDrag,
                                        velocityXPxPerSec = velocityX,
                                        swipeThresholdPx = swipeThresholdPx,
                                        densityPxPerDp = density.density
                                    )
                                    if (momentum.direction != 0 && momentum.stepCount > 0) {
                                        val cb = onMomentumSwipeTab
                                        if (cb != null) {
                                            cb(momentum.direction, momentum.stepCount)
                                        } else if (momentum.direction < 0) {
                                            onSwipePrevTab()
                                        } else {
                                            onSwipeNextTab()
                                        }
                                    }
                                }
                                SearchBarSwipeAction.BACK_FORWARD -> {
                                    if (totalDrag > swipeThresholdPx) onSwipeBack()
                                    else if (totalDrag < -swipeThresholdPx) onSwipeForward()
                                }
                            }
                        },
                        onDragCancel = {
                            dragAccumulated = 0f
                            velocityTracker.resetTracking()
                            scope.launch {
                                visualSwipeOffsetPx.animateTo(0f, spring(dampingRatio = 0.75f))
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            dragAccumulated += dragAmount
                            val damped = (dragAccumulated * 0.28f).coerceIn(-maxVisualShiftPx, maxVisualShiftPx)
                            scope.launch { visualSwipeOffsetPx.snapTo(damped) }
                        }
                    )
                }
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (onOpenSearchOverlay != null) {
                        onOpenSearchOverlay()
                    } else {
                        runCatching { focusRequester.requestFocus() }
                        keyboardController?.show()
                    }
                },
                onLongClick = onLongPress
            ),
        shape = CircleShape,
        color = if (embeddedInPill) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (embeddedInPill) 4.dp else 12.dp)
                .graphicsLayer {
                    translationX = visualSwipeOffsetPx.value
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isFocused && visualSwipeOffsetPx.value > 3f && dragFraction > 0.15f) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = dragFraction),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            } else if (!embeddedInPill && !isFocused && isHome) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (onOpenSearchOverlay != null) {
                    Text(
                        text = displayText,
                        color = if (isHome) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = if (embeddedInPill) 13.5.sp else 14.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    // Single persistent BasicTextField prevents losing focus on tap.
                    IncognitoKeyboardPrivacyScope(enabled = isIncognito && LocalIncognitoKeyboardPrivacy.current) {
                        BasicTextField(
                            value = if (isFocused) fieldValue else TextFieldValue(""),
                            onValueChange = {
                                if (isFocused) {
                                    fieldValue = it
                                    onQueryChanged(it.text)
                                }
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    val query = fieldValue.text.trim()
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    if (query.isNotEmpty()) {
                                        onSubmitQuery(query)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { state ->
                                    val nowFocused = state.isFocused
                                    if (nowFocused && !isFocused) {
                                        val full = if (isHome) "" else currentUrl
                                        fieldValue = TextFieldValue(
                                            text = full,
                                            selection = TextRange(0, full.length)
                                        )
                                        onQueryChanged(full)
                                    } else if (!nowFocused && isFocused) {
                                        onQueryChanged("")
                                    }
                                    isFocused = nowFocused
                                    onFocusChanged(nowFocused)
                                },
                            decorationBox = { inner ->
                                if (!isFocused) {
                                    Text(
                                        text = displayText,
                                        color = if (isHome) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = if (embeddedInPill) 13.5.sp else 14.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else if (fieldValue.text.isEmpty()) {
                                    Text(
                                        text = if (isIncognito) "Search privately" else "Search or type URL",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = if (embeddedInPill) 13.5.sp else 14.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isFocused) inner()
                            }
                        )
                    }
                }
            }

            if (!isFocused && visualSwipeOffsetPx.value < -3f && dragFraction > 0.15f) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = dragFraction),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ExpandedSearchBarActions(
    visible: Boolean,
    isIncognito: Boolean,
    onMicClick: () -> Unit,
    onIncognitoClick: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200, delayMillis = 40)) +
            scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.72f) +
            expandHorizontally(
                animationSpec = tween(230, easing = FastOutSlowInEasing),
                expandFrom = Alignment.End
            ),
        exit = fadeOut(tween(110)) +
            scaleOut(tween(150, easing = FastOutSlowInEasing), targetScale = 0.72f) +
            shrinkHorizontally(
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.End
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            modifier = Modifier.testTag("expanded_search_bar_actions")
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMicClick)
                    .testTag("expanded_search_mic_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = BreezeIcons.Mic,
                    contentDescription = "Voice search",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            val incogContainerColor by animateColorAsState(
                targetValue = if (isIncognito) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    Color.Transparent
                },
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "search_incog_bg"
            )
            val incogBorderColor by animateColorAsState(
                targetValue = if (isIncognito) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                } else {
                    Color.Transparent
                },
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "search_incog_border"
            )
            val incogIconTint by animateColorAsState(
                targetValue = if (isIncognito) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "search_incog_tint"
            )
            val incogScale = remember { Animatable(1f) }
            var sawFirstIncogValue by remember { mutableStateOf(false) }
            LaunchedEffect(isIncognito) {
                if (!sawFirstIncogValue) {
                    sawFirstIncogValue = true
                } else {
                    incogScale.snapTo(0.8f)
                    incogScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .graphicsLayer {
                        scaleX = incogScale.value
                        scaleY = incogScale.value
                    }
                    .clip(CircleShape)
                    .background(incogContainerColor, CircleShape)
                    .border(
                        width = if (isIncognito) 1.dp else 0.dp,
                        color = incogBorderColor,
                        shape = CircleShape
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, radius = 18.dp),
                        onClick = onIncognitoClick
                    )
                    .semantics {
                        selected = isIncognito
                        stateDescription = if (isIncognito) "Incognito active" else "Normal browsing"
                    }
                    .testTag("expanded_search_incognito_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_incognito),
                    contentDescription = if (isIncognito) "Exit incognito mode" else "Switch to incognito mode",
                    tint = incogIconTint,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
fun BrowserTabBar(
    tabs: List<BrowserTab>,
    activeTabId: Long,
    onSelectTab: (Long) -> Unit,
    onCloseTab: (Long) -> Unit,
    onNewTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(tabs, key = { it.id }) { tab ->
                    val isActive = tab.id == activeTabId
                    Surface(
                        shape = CircleShape,
                        color = if (isActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = if (isActive) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        } else null,
                        modifier = Modifier
                            .height(30.dp)
                            .widthIn(min = 84.dp, max = 160.dp)
                            .clip(CircleShape)
                            .clickable { onSelectTab(tab.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = tab.title.ifBlank {
                                    if (tab.isHome) "Home" else UrlUtils.displayHost(tab.url)
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(
                                onClick = { onCloseTab(tab.id) },
                                modifier = Modifier.size(20.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close tab",
                                    tint = if (isActive) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
                item {
                    IconButton(
                        onClick = onNewTab,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New tab",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TabCountButton(
    count: Int,
    isIncognito: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    compactInPill: Boolean = false,
    circleBackground: Boolean = false,
    modifier: Modifier = Modifier
) {
    val label = if (count > 99) ":D" else count.toString()
    val strokeColor = if (isIncognito) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.86f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tabPillScale"
    )
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .then(
                if (compactInPill) Modifier.width(TOOLBAR_BUTTON_WIDTH).fillMaxHeight()
                else Modifier.size(TOOLBAR_BUTTON_WIDTH)
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true),
                        onClick = onClick,
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongClick()
                        }
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true),
                        onClick = onClick
                    )
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (circleBackground) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier.size(TOOLBAR_CIRCLE_SIZE)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    TabCountBadgeGlyph(label = label, tint = strokeColor, isTwoDigits = count >= 10)
                }
            }
        } else {
            TabCountBadgeGlyph(label = label, tint = strokeColor, isTwoDigits = count >= 10)
        }
    }
}

@Composable
fun TabCountBadgeGlyph(
    label: String,
    tint: Color,
    isTwoDigits: Boolean = false,
    boxSize: Dp = 18.dp
) {
    Box(
        modifier = Modifier
            .size(boxSize)
            .border(
                width = 1.6.dp,
                color = tint,
                shape = RoundedCornerShape(5.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = if (isTwoDigits) 8.5.sp else 10.sp
            ),
            color = tint,
            maxLines = 1
        )
    }
}

/**
 * Renders the exact same icon asset used in the browser toolbars so Settings → Gestures
 * displays authentic icon-only buttons with zero visual drift.
 */
@Composable
fun ToolbarIconPreviewGlyph(
    iconId: ToolbarIconId,
    tint: Color,
    size: Dp = TOOLBAR_ICON_SIZE
) {
    when (iconId) {
        ToolbarIconId.HOME -> Icon(
            imageVector = Icons.Rounded.Home,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarIconId.GRABBER -> Icon(
            painter = painterResource(R.drawable.ic_media_grabber),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarIconId.DOWNLOADS -> Icon(
            painter = painterResource(R.drawable.ic_download),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarIconId.TABS -> TabCountBadgeGlyph(
            label = "1",
            tint = tint,
            boxSize = (size - 2.dp).coerceAtLeast(14.dp)
        )
        ToolbarIconId.NEW_TAB -> Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarIconId.MENU -> Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarIconId.SAVE -> Icon(
            imageVector = BreezeIcons.SaveOffline,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarIconId.FAVORITE -> Icon(
            imageVector = StarOutlineIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarIconId.HISTORY -> Icon(
            painter = painterResource(R.drawable.ic_history),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarIconId.RELOAD -> Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarIconId.SECURITY -> Icon(
            imageVector = BreezeIcons.ShieldOutline,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarIconId.BACK -> Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarIconId.FORWARD -> Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}

@Composable
fun ToolbarQuickShortcutIcon(
    shortcut: ToolbarQuickShortcut,
    tint: Color,
    size: Dp = 20.dp
) {
    when (shortcut) {
        ToolbarQuickShortcut.RELOAD_TAB -> Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarQuickShortcut.NEW_INCOGNITO_TAB -> Icon(
            imageVector = BreezeIcons.Incognito,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarQuickShortcut.NEW_TAB -> Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarQuickShortcut.OPEN_SETTINGS -> Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarQuickShortcut.NIGHT_MODE -> Icon(
            imageVector = BreezeIcons.DarkMode,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarQuickShortcut.COPY_CURRENT_LINK -> Icon(
            painter = painterResource(R.drawable.ic_copy),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarQuickShortcut.TRANSLATE_PAGE -> Icon(
            imageVector = BreezeIcons.Translate,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarQuickShortcut.BLOCK_ELEMENTS -> Icon(
            imageVector = BreezeIcons.Block,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarQuickShortcut.GRABBER -> Icon(
            painter = painterResource(R.drawable.ic_media_grabber),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        ToolbarQuickShortcut.NONE -> Icon(
            imageVector = BreezeIcons.VisibilityOff,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}

/**
 * Floating bottom-center Search Engine switcher pill displayed only on
 * Search Engine Results Pages (SERP). Tapping any icon re-runs the current
 * query in that engine immediately.
 */
@Composable
fun SearchEnginePillBar(
    engines: List<SearchEngine>,
    activeEngine: SearchEngine,
    customSearchName: String = "",
    onSelectEngine: (SearchEngine) -> Unit,
    modifier: Modifier = Modifier
) {
    if (engines.isEmpty()) return
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shadowElevation = 8.dp,
        modifier = modifier.height(44.dp)
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            engines.forEach { engine ->
                val isSelected = UrlUtils.isSameSearchProvider(engine, activeEngine)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                androidx.compose.ui.graphics.Color.Transparent
                            }
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    width = 1.25.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                    shape = CircleShape
                                )
                            } else Modifier
                        )
                        .clickable { onSelectEngine(engine) },
                    contentAlignment = Alignment.Center
                ) {
                    SearchEngineIcon(
                        engine = engine,
                        size = TOOLBAR_ICON_SIZE
                    )
                }
            }
        }
    }
}
