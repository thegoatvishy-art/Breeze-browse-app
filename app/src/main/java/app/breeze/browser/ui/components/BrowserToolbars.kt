package app.breeze.browser.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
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
import app.breeze.browser.data.ToolbarCustomizationState
import kotlinx.coroutines.launch
import kotlin.math.abs

private val TOOLBAR_ICON_SIZE: Dp = 22.dp
private val TOOLBAR_HOME_ICON_SIZE: Dp = 26.dp
private val TOOLBAR_BUTTON_WIDTH: Dp = 48.dp
private val TOOLBAR_COMPACT_GAP: Dp = (-8).dp
private val TOOLBAR_ROW_HEIGHT: Dp = 52.dp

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
 * Full single-row browser bar used in BOTH:
 * - Top Bar Style:    [Engine] -> [Search bar] -> [Media grabber] -> [Home] -> [Tab count] -> [3-dot]
 * - Bottom Bar Style: [Engine] -> [Search bar] -> [Media grabber] -> [Home] -> [Tab count] -> [3-dot]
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
    modifier: Modifier = Modifier
) {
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
                val hasLeftIcons = toolbarCustomization.showBackForwardIcons ||
                    (isWide && toolbarCustomization.showReloadIcon)
                val hasRightOptionalIcons = toolbarCustomization.showDownloadIcon ||
                    toolbarCustomization.showSaveIcon ||
                    toolbarCustomization.showHistoryIcon ||
                    toolbarCustomization.showNewTabIcon ||
                    toolbarCustomization.showFavoriteIcon ||
                    (!isWide && toolbarCustomization.showReloadIcon)
                val maxOptionalStripWidth = if (isWide) 220.dp else 96.dp

                // Separated search bar pill + compact side icons row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .height(TOOLBAR_ROW_HEIGHT),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    // Left-side navigation controls (outside search pill; Reload sits here in landscape)
                    if (hasLeftIcons) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TOOLBAR_COMPACT_GAP)
                        ) {
                            if (toolbarCustomization.showBackForwardIcons) {
                                ToolbarPillIconButton(
                                    onClick = onBackClick,
                                    enabled = !isHome && canGoBack,
                                    width = TOOLBAR_BUTTON_WIDTH
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = if (!isHome && canGoBack) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                    )
                                }
                                ToolbarPillIconButton(
                                    onClick = onForwardClick,
                                    enabled = !isHome && canGoForward,
                                    width = TOOLBAR_BUTTON_WIDTH
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = "Forward",
                                        tint = if (!isHome && canGoForward) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                    )
                                }
                            }
                            if (isWide && toolbarCustomization.showReloadIcon) {
                                ToolbarPillIconButton(
                                    onClick = onReloadClick,
                                    enabled = !isHome,
                                    width = TOOLBAR_BUTTON_WIDTH
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Reload page",
                                        tint = if (!isHome) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                    )
                                }
                            }
                        }
                    }

                    // Standalone search bar pill (separated from side icons)
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = 2.dp,
                        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(min = 112.dp)
                            .fillMaxHeight()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 4.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SearchEngineSelectorButton(
                                selectedEngine = selectedEngine,
                                customSearchName = customSearchName,
                                onSelectEngine = onSelectEngine,
                                compactInPill = true
                            )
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
                                onFocusChanged = {},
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
                        }
                    }

                    // Right-side icons (outside search pill; always visible even while typing)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TOOLBAR_COMPACT_GAP)
                    ) {
                        if (hasRightOptionalIcons) {
                            Row(
                                modifier = Modifier
                                    .widthIn(max = maxOptionalStripWidth)
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(TOOLBAR_COMPACT_GAP)
                            ) {
                                if (!isWide && toolbarCustomization.showReloadIcon) {
                                    ToolbarPillIconButton(
                                        onClick = onReloadClick,
                                        enabled = !isHome,
                                        width = TOOLBAR_BUTTON_WIDTH
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Reload page",
                                            tint = if (!isHome) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                            modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                        )
                                    }
                                }
                                if (toolbarCustomization.showNewTabIcon) {
                                    ToolbarPillIconButton(
                                        onClick = onNewTabClick,
                                        width = TOOLBAR_BUTTON_WIDTH
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "New tab",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                        )
                                    }
                                }
                                if (toolbarCustomization.showFavoriteIcon) {
                                    ToolbarPillIconButton(
                                        onClick = onToggleFavoriteClick,
                                        enabled = !isHome,
                                        width = TOOLBAR_BUTTON_WIDTH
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
                                    ToolbarPillIconButton(
                                        onClick = onDownloadsClick,
                                        width = TOOLBAR_BUTTON_WIDTH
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
                                    ToolbarPillIconButton(
                                        onClick = onSavePageClick,
                                        enabled = !isHome,
                                        width = TOOLBAR_BUTTON_WIDTH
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
                                    ToolbarPillIconButton(
                                        onClick = onHistoryClick,
                                        width = TOOLBAR_BUTTON_WIDTH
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

                        // Media grabber icon with optional live badge count
                        Box(contentAlignment = Alignment.Center) {
                            ToolbarPillIconButton(
                                onClick = onMediaGrabberClick,
                                width = TOOLBAR_BUTTON_WIDTH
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
                                        .padding(top = 6.dp, end = 6.dp)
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

                        // Home icon (slightly larger without widening sibling gaps)
                        ToolbarPillIconButton(
                            onClick = onHomeClick,
                            width = TOOLBAR_BUTTON_WIDTH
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

                        // Tab count icon
                        TabCountButton(
                            count = tabCount,
                            isIncognito = isIncognito,
                            onClick = onTabCountClick,
                            compactInPill = true
                        )

                        // 3-dot menu icon
                        Box {
                            ToolbarPillIconButton(
                                onClick = onMenuClick,
                                width = TOOLBAR_BUTTON_WIDTH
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
 * [Search engine selector icon] -> [Search bar] -> [Media grabber icon]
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
    onSelectEngine: (SearchEngine) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onMediaGrabberClick: () -> Unit,
    onSwipePrevTab: () -> Unit = {},
    onSwipeNextTab: () -> Unit = {},
    onMomentumSwipeTab: ((direction: Int, steps: Int) -> Unit)? = null,
    onSwipeBack: () -> Unit = {},
    onSwipeForward: () -> Unit = {},
    onToolbarLongPress: () -> Unit = {},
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
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isWide = maxWidth >= 560.dp
                val hasLeftIcons = toolbarCustomization.showBackForwardIcons ||
                    (isWide && toolbarCustomization.showReloadIcon)
                val hasRightOptionalIcons = toolbarCustomization.showDownloadIcon ||
                    toolbarCustomization.showSaveIcon ||
                    toolbarCustomization.showHistoryIcon ||
                    toolbarCustomization.showNewTabIcon ||
                    toolbarCustomization.showFavoriteIcon ||
                    (!isWide && toolbarCustomization.showReloadIcon)
                val maxOptionalStripWidth = if (isWide) 240.dp else 112.dp

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .height(TOOLBAR_ROW_HEIGHT),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    if (hasLeftIcons) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TOOLBAR_COMPACT_GAP)
                        ) {
                            if (toolbarCustomization.showBackForwardIcons) {
                                ToolbarPillIconButton(
                                    onClick = onBackClick,
                                    enabled = !isHome && canGoBack,
                                    width = TOOLBAR_BUTTON_WIDTH
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = if (!isHome && canGoBack) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                    )
                                }
                                ToolbarPillIconButton(
                                    onClick = onForwardClick,
                                    enabled = !isHome && canGoForward,
                                    width = TOOLBAR_BUTTON_WIDTH
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = "Forward",
                                        tint = if (!isHome && canGoForward) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                    )
                                }
                            }
                            if (isWide && toolbarCustomization.showReloadIcon) {
                                ToolbarPillIconButton(
                                    onClick = onReloadClick,
                                    enabled = !isHome,
                                    width = TOOLBAR_BUTTON_WIDTH
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Reload page",
                                        tint = if (!isHome) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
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
                        shadowElevation = 2.dp,
                        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(min = 112.dp)
                            .fillMaxHeight()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 4.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SearchEngineSelectorButton(
                                selectedEngine = selectedEngine,
                                customSearchName = customSearchName,
                                onSelectEngine = onSelectEngine,
                                compactInPill = true
                            )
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
                                onFocusChanged = {},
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
                        }
                    }

                    // Separated right side icons (always visible even while typing)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TOOLBAR_COMPACT_GAP)
                    ) {
                        if (hasRightOptionalIcons) {
                            Row(
                                modifier = Modifier
                                    .widthIn(max = maxOptionalStripWidth)
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(TOOLBAR_COMPACT_GAP)
                            ) {
                                if (!isWide && toolbarCustomization.showReloadIcon) {
                                    ToolbarPillIconButton(
                                        onClick = onReloadClick,
                                        enabled = !isHome,
                                        width = TOOLBAR_BUTTON_WIDTH
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Reload page",
                                            tint = if (!isHome) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                            modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                        )
                                    }
                                }
                                if (toolbarCustomization.showNewTabIcon) {
                                    ToolbarPillIconButton(
                                        onClick = onNewTabClick,
                                        width = TOOLBAR_BUTTON_WIDTH
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "New tab",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(TOOLBAR_ICON_SIZE)
                                        )
                                    }
                                }
                                if (toolbarCustomization.showFavoriteIcon) {
                                    ToolbarPillIconButton(
                                        onClick = onToggleFavoriteClick,
                                        enabled = !isHome,
                                        width = TOOLBAR_BUTTON_WIDTH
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
                                    ToolbarPillIconButton(
                                        onClick = onDownloadsClick,
                                        width = TOOLBAR_BUTTON_WIDTH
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
                                    ToolbarPillIconButton(
                                        onClick = onSavePageClick,
                                        enabled = !isHome,
                                        width = TOOLBAR_BUTTON_WIDTH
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
                                    ToolbarPillIconButton(
                                        onClick = onHistoryClick,
                                        width = TOOLBAR_BUTTON_WIDTH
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

                        // Media grabber icon with optional live badge count
                        Box(contentAlignment = Alignment.Center) {
                            ToolbarPillIconButton(
                                onClick = onMediaGrabberClick,
                                width = TOOLBAR_BUTTON_WIDTH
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
                                        .padding(top = 6.dp, end = 6.dp)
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
                    IconButton(
                        onClick = onBackClick,
                        enabled = canGoBack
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
                    IconButton(
                        onClick = onForwardClick,
                        enabled = canGoForward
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
                    IconButton(onClick = onHomeClick) {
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
                        compactInPill = true
                    )

                    // 5. 3-dot menu
                    Box {
                        IconButton(onClick = onMenuClick) {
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
    onFocusChanged: (Boolean) -> Unit = {},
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
        color = if (embeddedInPill) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (embeddedInPill) 8.dp else 12.dp)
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
                // Single persistent BasicTextField prevents losing focus on tap.
                BasicTextField(
                    value = if (isFocused) fieldValue else TextFieldValue(""),
                    onValueChange = { if (isFocused) fieldValue = it },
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
                            if (query.isNotEmpty()) {
                                onSubmitQuery(query)
                                keyboardController?.hide()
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

            if (isFocused && fieldValue.text.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .clickable { fieldValue = TextFieldValue("") }
                )
            } else if (!isFocused && visualSwipeOffsetPx.value < -3f && dragFraction > 0.15f) {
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

@Composable
fun TabCountButton(
    count: Int,
    isIncognito: Boolean,
    onClick: () -> Unit,
    compactInPill: Boolean = false,
    modifier: Modifier = Modifier
) {
    val label = if (count > 99) ":D" else count.toString()
    val strokeColor = if (isIncognito) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val boxSize = TOOLBAR_ICON_SIZE

    Box(
        modifier = modifier
            .then(
                if (compactInPill) Modifier.width(TOOLBAR_BUTTON_WIDTH).fillMaxHeight()
                else Modifier.size(TOOLBAR_BUTTON_WIDTH)
            )
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(boxSize)
                .border(
                    width = 1.8.dp,
                    color = strokeColor,
                    shape = RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (count >= 10) 9.sp else 10.5.sp
                ),
                color = strokeColor,
                maxLines = 1
            )
        }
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
