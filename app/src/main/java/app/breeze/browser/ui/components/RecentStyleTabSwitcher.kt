package app.breeze.browser.ui.components

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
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
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import android.widget.Toast
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.breeze.browser.R
import app.breeze.browser.browser.TabPreviewCache
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.BreezeSoundEffects
import app.breeze.browser.data.BreezeSoundEvent
import app.breeze.browser.data.BrowserProfile
import app.breeze.browser.data.BrowserTab
import app.breeze.browser.data.TAB_GROUP_COLORS
import app.breeze.browser.data.TabGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Recent Style UI tab switcher:
 * - Top bar: `<` arrow (left), Profile avatars pill + `+` (center), `>` arrow (right)
 * - Center: Full preview cards with swipe-up to close; vertical cards in landscape/desktop mode
 * - Per-tab top-right pill: Close (`X`) + 3-dot (`⋮`) menu (Add to Group, Add to New Group, Send to profile)
 * - Bottom bar: Group pill (left), `Clear all | + | Incognito` pill (center), Edit icon (right -> Tabs Settings)
 * - Empty state displays "Empty" after Clear All Tabs
 */
@Composable
fun RecentStyleTabSwitcher(
    tabs: List<BrowserTab>,
    activeTabId: Long,
    groups: List<TabGroup>,
    profiles: List<BrowserProfile>,
    activeProfile: BrowserProfile,
    isIncognito: Boolean = false,
    showClearAllInPill: Boolean = true,
    sidePillIconsOnly: Boolean = false,
    onDismiss: () -> Unit,
    onSelectTab: (Long) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onCloseTab: (Long) -> Unit,
    onClearAllTabs: () -> Unit,
    onToggleTabLock: (Long) -> Unit = {},
    onCreateGroup: (name: String, colorHex: Long, incognito: Boolean, tabIds: List<Long>) -> Unit,
    onAddTabToGroup: (tabId: Long, groupId: String) -> Unit,
    onDeleteGroup: (groupId: String) -> Unit,
    onSwitchProfile: (BrowserProfile) -> Unit,
    onCreateProfile: () -> Unit,
    onSendTabToProfile: (tab: BrowserTab, targetProfile: BrowserProfile) -> Unit,
    onOpenTabsSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var activeGroupFilterId by remember { mutableStateOf<String?>(null) }
    var showGroupsDialog by remember { mutableStateOf(false) }
    var createGroupForTab by remember { mutableStateOf<BrowserTab?>(null) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }

    // Keep group filter valid if group gets deleted/empty
    val activeGroupFilter = remember(activeGroupFilterId, groups) {
        groups.firstOrNull { it.id == activeGroupFilterId }
    }
    LaunchedEffect(activeGroupFilterId, groups.size) {
        if (activeGroupFilterId != null && groups.none { it.id == activeGroupFilterId }) {
            activeGroupFilterId = null
        }
    }

    val visibleTabs = remember(tabs, activeGroupFilter) {
        if (activeGroupFilter == null) tabs else tabs.filter { it.groupId == activeGroupFilter.id }
    }

    val previewVersion = TabPreviewCache.version

    val initialIndex = remember(visibleTabs.size, activeTabId) {
        visibleTabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
    }

    val closingTabIds = remember { mutableStateListOf<Long>() }
    val staggeredFlyUpTabIds = remember { mutableStateListOf<Long>() }
    var isClearingAll by remember { mutableStateOf(false) }
    val pendingPostCloseTabId = remember { mutableStateOf<Long?>(null) }

    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { visibleTabs.size }
    )
    val tabIdsKey = remember(visibleTabs) { visibleTabs.map { it.id } }

    var lastObservedPage by remember { mutableIntStateOf(pagerState.currentPage) }
    var suppressNextSwipeSound by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage) {
        val page = pagerState.currentPage
        if (page != lastObservedPage) {
            if (!suppressNextSwipeSound && closingTabIds.isEmpty()) {
                BreezeSoundEffects.play(context, BreezeSoundEvent.TAB_SWIPE)
            }
            suppressNextSwipeSound = false
            lastObservedPage = page
        }
    }

    LaunchedEffect(tabIdsKey) {
        val targetTabId = pendingPostCloseTabId.value ?: return@LaunchedEffect
        val targetIndex = visibleTabs.indexOfFirst { it.id == targetTabId }
        if (targetIndex >= 0 && targetIndex != pagerState.currentPage) {
            suppressNextSwipeSound = true
            pagerState.requestScrollToPage(targetIndex)
        } else if (visibleTabs.isNotEmpty() && pagerState.currentPage > visibleTabs.lastIndex) {
            suppressNextSwipeSound = true
            pagerState.requestScrollToPage(visibleTabs.lastIndex)
        }
        pendingPostCloseTabId.value = null
    }

    BackHandler(onBack = {
        if (activeGroupFilterId != null) {
            activeGroupFilterId = null
        } else {
            onDismiss()
        }
    })

    // Sync arrow navigation across portrait and landscape pagers
    fun navigateRelative(delta: Int) {
        if (visibleTabs.isEmpty()) return
        scope.launch {
            val target = (pagerState.currentPage + delta)
                .coerceIn(0, visibleTabs.lastIndex)
            pagerState.animateScrollToPage(
                page = target,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    fun showLockedMessage() {
        Toast.makeText(context, "Locked", Toast.LENGTH_SHORT).show()
    }

    fun triggerClearAllAnimated() {
        if (isClearingAll) return
        val unlockedIds = tabs.filterNot { it.isLocked }.map { it.id }
        if (unlockedIds.isEmpty()) {
            if (tabs.isNotEmpty()) showLockedMessage()
            return
        }
        isClearingAll = true
        activeGroupFilterId = null
        suppressNextSwipeSound = true
        BreezeSoundEffects.play(context, BreezeSoundEvent.TAB_CLOSE)
        scope.launch {
            try {
                // Animate unlocked tabs flying upward one-by-one with smooth stagger.
                unlockedIds.forEachIndexed { idx, id ->
                    if (id !in staggeredFlyUpTabIds) {
                        staggeredFlyUpTabIds.add(id)
                    }
                    if (id !in closingTabIds) {
                        closingTabIds.add(id)
                    }
                    if (idx < unlockedIds.lastIndex) {
                        delay(70L)
                    }
                }
                delay(280L)
                onClearAllTabs()
            } finally {
                staggeredFlyUpTabIds.clear()
                closingTabIds.clear()
                isClearingAll = false
            }
        }
    }

    fun closeTabWithTransition(tabId: Long, closingIndex: Int, runFlyUp: suspend () -> Unit) {
        if (isClearingAll || tabId in closingTabIds) return
        val target = tabs.firstOrNull { it.id == tabId }
        if (target?.isLocked == true) {
            showLockedMessage()
            return
        }
        closingTabIds.add(tabId)
        suppressNextSwipeSound = true
        BreezeSoundEffects.play(context, BreezeSoundEvent.TAB_CLOSE)
        val snapshot = visibleTabs.toList()
        val hasNext = closingIndex in 0 until snapshot.lastIndex
        val neighborTab = when {
            snapshot.size <= 1 -> null
            hasNext -> snapshot.getOrNull(closingIndex + 1)
            else -> snapshot.getOrNull(closingIndex - 1)
        }
        val neighborIdx = if (neighborTab != null) snapshot.indexOfFirst { it.id == neighborTab.id } else -1
        pendingPostCloseTabId.value = neighborTab?.id

        scope.launch {
            try {
                val flyJob = async {
                    try {
                        runFlyUp()
                    } catch (_: CancellationException) {
                    }
                }
                val slideJob = async {
                    if (neighborIdx >= 0 && neighborIdx in 0..snapshot.lastIndex) {
                        delay(40)
                        try {
                            pagerState.animateScrollToPage(
                                page = neighborIdx,
                                animationSpec = tween(
                                    durationMillis = 240,
                                    easing = FastOutSlowInEasing
                                )
                            )
                        } catch (_: CancellationException) {
                        }
                    }
                }
                awaitAll(flyJob, slideJob)
            } finally {
                onCloseTab(tabId)
                if (neighborTab != null && hasNext) {
                    pagerState.requestScrollToPage(closingIndex.coerceAtLeast(0))
                }
                closingTabIds.remove(tabId)
            }
        }
    }

    val canNavigatePrev = visibleTabs.isNotEmpty() && pagerState.currentPage > 0
    val canNavigateNext = visibleTabs.isNotEmpty() && pagerState.currentPage < visibleTabs.lastIndex
    val rootBlockerInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = rootBlockerInteraction,
                indication = null,
                onClick = {}
            )
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: < arrow (left), Profile switcher pill (center), > arrow (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = if (isLandscape) 6.dp else 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = { if (canNavigatePrev) navigateRelative(-1) },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Previous tab",
                            tint = if (canNavigatePrev) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            }
                        )
                    }
                }

                // Floating profile avatars pill
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        profiles.take(5).forEach { profile ->
                            val isActive = profile.id == activeProfile.id
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (isActive) {
                                            Modifier.border(
                                                width = 2.dp,
                                                color = Color(profile.accentHex),
                                                shape = CircleShape
                                            )
                                        } else Modifier
                                    )
                                    .clickable {
                                        if (!isActive) onSwitchProfile(profile)
                                    }
                                    .padding(if (isActive) 2.dp else 0.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                ProfileAvatarBadge(
                                    profile = profile,
                                    size = if (isActive) 30.dp else 32.dp,
                                    showLockBadge = profile.isLocked
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .clickable(onClick = onCreateProfile),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Create profile",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = { if (canNavigateNext) navigateRelative(1) },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next tab",
                            tint = if (canNavigateNext) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            }
                        )
                    }
                }
            }

            // Active group filter badge (shown only when user selected a group from Group popup)
            if (activeGroupFilter != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(activeGroupFilter.colorHex).copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, Color(activeGroupFilter.colorHex).copy(alpha = 0.65f)),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { activeGroupFilterId = null }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(activeGroupFilter.colorHex))
                            )
                            Text(
                                text = "${activeGroupFilter.name} (${visibleTabs.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Show all tabs",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Center Carousel Area (clipped so swiping cards up never paints over the top bar or status bar)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                val density = LocalDensity.current
                val arcDropPx = with(density) { 10.dp.toPx() }
                AnimatedContent(
                    targetState = visibleTabs.isEmpty(),
                    transitionSpec = {
                        (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                            scaleIn(initialScale = 0.94f, animationSpec = tween(220))) togetherWith
                            fadeOut(tween(150))
                    },
                    label = "tab_carousel_empty_transition",
                    modifier = Modifier.fillMaxSize()
                ) { isEmptyState ->
                if (isEmptyState) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            text = "Empty",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (activeGroupFilter != null) {
                                "No tabs in ${activeGroupFilter.name}"
                            } else {
                                "All tabs have been cleared"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center
                        )
                        Button(onClick = { onNewTab(false) }) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New tab")
                        }
                    }
                    }
                } else if (isLandscape) {
                    // Landscape / Desktop mode: wide rectangular landscape tabs with slightly larger center card and peeking side tabs
                    val maxAllowedHeight = (maxHeight - 8.dp).coerceAtLeast(136.dp)
                    val maxAllowedWidth = (maxWidth * 0.62f).coerceAtLeast(240.dp)
                    val targetAspect = 1.78f
                    val heightFromWidth = maxAllowedWidth / targetAspect
                    val cardHeight = minOf(maxAllowedHeight, heightFromWidth).coerceAtLeast(136.dp)
                    val cardWidth = minOf(
                        maxAllowedWidth,
                        cardHeight * 1.85f
                    ).coerceAtLeast((cardHeight * 1.48f).coerceAtMost((maxWidth - 96.dp).coerceAtLeast(220.dp)))
                    val sidePad = ((maxWidth - cardWidth) / 2f).coerceAtLeast(24.dp)
                    HorizontalPager(
                        state = pagerState,
                        key = { idx -> visibleTabs.getOrNull(idx)?.id ?: -idx - 1 },
                        contentPadding = PaddingValues(horizontal = sidePad),
                        pageSpacing = 18.dp,
                        flingBehavior = PagerDefaults.flingBehavior(
                            state = pagerState,
                            pagerSnapDistance = PagerSnapDistance.atMost(5)
                        ),
                        userScrollEnabled = closingTabIds.isEmpty(),
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                    ) { page ->
                        val tab = visibleTabs.getOrNull(page) ?: return@HorizontalPager
                        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                            .let { abs(it).coerceIn(0f, 1.5f) }
                        val cardScale = 1f - (pageOffset * 0.12f)
                        val tabGroup = groups.firstOrNull { it.id == tab.groupId }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = cardScale
                                    scaleY = cardScale
                                    alpha = (1f - (pageOffset * 0.25f)).coerceIn(0.45f, 1f)
                                    translationY = pageOffset * arcDropPx
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            RecentStyleTabCard(
                                tab = tab,
                                isActive = tab.id == activeTabId,
                                group = tabGroup,
                                groups = groups,
                                otherProfiles = profiles.filter { it.id != activeProfile.id },
                                previewVersion = previewVersion,
                                isLandscapeCard = true,
                                isClosingExternal = tab.id in closingTabIds,
                                triggerExternalFlyUp = tab.id in staggeredFlyUpTabIds,
                                onLockedCloseAttempt = { showLockedMessage() },
                                onToggleLock = { onToggleTabLock(tab.id) },
                                onClearAllUnlocked = { triggerClearAllAnimated() },
                                hasUnlockedTabs = tabs.any { !it.isLocked },
                                onSelect = {
                                    onSelectTab(tab.id)
                                    onDismiss()
                                },
                                onAnimateOutThenClose = { runFlyUp ->
                                    closeTabWithTransition(tab.id, page, runFlyUp)
                                },
                                onAddToGroup = { gid -> onAddTabToGroup(tab.id, gid) },
                                onRequestNewGroup = {
                                    createGroupForTab = tab
                                    showCreateGroupDialog = true
                                },
                                onSendToProfile = { targetProfile ->
                                    onSendTabToProfile(tab, targetProfile)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(cardHeight)
                            )
                        }
                    }
                } else {
                    // Portrait mode: large centered hero card with peeking left/right previews
                    val sidePad = (maxWidth * 0.11f).coerceIn(36.dp, 72.dp)
                    val cardHeight = (maxHeight - 24.dp).coerceAtLeast(280.dp)
                    HorizontalPager(
                        state = pagerState,
                        key = { idx -> visibleTabs.getOrNull(idx)?.id ?: -idx - 1 },
                        contentPadding = PaddingValues(horizontal = sidePad),
                        pageSpacing = 12.dp,
                        flingBehavior = PagerDefaults.flingBehavior(
                            state = pagerState,
                            pagerSnapDistance = PagerSnapDistance.atMost(5)
                        ),
                        userScrollEnabled = closingTabIds.isEmpty(),
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                    ) { page ->
                        val tab = visibleTabs.getOrNull(page) ?: return@HorizontalPager
                        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                            .let { abs(it).coerceIn(0f, 1.5f) }
                        val cardScale = 1f - (pageOffset * 0.085f)
                        val tabGroup = groups.firstOrNull { it.id == tab.groupId }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = cardScale
                                    scaleY = cardScale
                                    alpha = (1f - (pageOffset * 0.28f)).coerceIn(0.45f, 1f)
                                    translationY = pageOffset * arcDropPx
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            RecentStyleTabCard(
                                tab = tab,
                                isActive = tab.id == activeTabId,
                                group = tabGroup,
                                groups = groups,
                                otherProfiles = profiles.filter { it.id != activeProfile.id },
                                previewVersion = previewVersion,
                                isLandscapeCard = false,
                                isClosingExternal = tab.id in closingTabIds,
                                triggerExternalFlyUp = tab.id in staggeredFlyUpTabIds,
                                onLockedCloseAttempt = { showLockedMessage() },
                                onToggleLock = { onToggleTabLock(tab.id) },
                                onClearAllUnlocked = { triggerClearAllAnimated() },
                                hasUnlockedTabs = tabs.any { !it.isLocked },
                                onSelect = {
                                    onSelectTab(tab.id)
                                    onDismiss()
                                },
                                onAnimateOutThenClose = { runFlyUp ->
                                    closeTabWithTransition(tab.id, page, runFlyUp)
                                },
                                onAddToGroup = { gid -> onAddTabToGroup(tab.id, gid) },
                                onRequestNewGroup = {
                                    createGroupForTab = tab
                                    showCreateGroupDialog = true
                                },
                                onSendToProfile = { targetProfile ->
                                    onSendTabToProfile(tab, targetProfile)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(cardHeight)
                            )
                        }
                    }
                }
                }
            }

            // Bottom floating bar:
            // - Center pill (Clear all | + | Incognito) is strictly centered horizontally and preserved untouched
            // - Side pills (Group & "N Tabs | Edit") are compact, identical in width & height, and aligned in one row
            val sidePillWidth by animateDpAsState(
                targetValue = if (sidePillIconsOnly) 68.dp else 94.dp,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "sidePillWidth"
            )
            val sidePillHeight = 36.dp
            val sidePillIconSize = 15.dp
            val sideBottomPadding = if (isLandscape) 16.dp else 10.dp
            val centerBottomPadding = if (isLandscape) 16.dp else 64.dp

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
            ) {
                // Single aligned row for both bottom-left Group pill and bottom-right Tabs | Edit pill
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = sideBottomPadding)
                        .height(48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Bottom-left: Combined "Close (X) | Group" pill (matches exact width & height of Tabs | Edit pill)
                    Box(
                        modifier = Modifier
                            .width(sidePillWidth)
                            .height(sidePillHeight.coerceAtLeast(48.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                            shadowElevation = 5.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(sidePillHeight)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(30.dp)
                                        .fillMaxHeight()
                                        .clickable(onClick = onDismiss),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Close tab switcher",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(sidePillIconSize)
                                    )
                                }
                                VerticalDivider(
                                    modifier = Modifier.height(16.dp),
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable { showGroupsDialog = true }
                                        .padding(horizontal = if (sidePillIconsOnly) 2.dp else 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(if (sidePillIconsOnly) 0.dp else 3.dp, Alignment.CenterHorizontally)
                                    ) {
                                        Icon(
                                            imageVector = BreezeIcons.TabGroup,
                                            contentDescription = "Tab groups",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(if (sidePillIconsOnly) 15.dp else 13.dp)
                                        )
                                        AnimatedVisibility(
                                            visible = !sidePillIconsOnly,
                                            enter = fadeIn(tween(150)) + expandHorizontally(),
                                            exit = fadeOut(tween(120)) + shrinkHorizontally()
                                        ) {
                                            Text(
                                                text = "Group",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom-right: Combined "N Tabs | Edit" pill (or compact TabCountBadgeGlyph | Edit when Icons Only is ON)
                    val openTabsLabel = if (tabs.size == 1) "1 Tab" else "${tabs.size} Tabs"
                    val compactBadgeLabel = if (tabs.size > 99) ":D" else tabs.size.toString()
                    Box(
                        modifier = Modifier
                            .width(sidePillWidth)
                            .height(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                            shadowElevation = 5.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(sidePillHeight)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable {
                                            if (activeGroupFilterId != null) {
                                                activeGroupFilterId = null
                                            } else {
                                                onDismiss()
                                            }
                                        }
                                        .padding(start = if (sidePillIconsOnly) 4.dp else 8.dp, end = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (sidePillIconsOnly) {
                                        TabCountBadgeGlyph(
                                            label = compactBadgeLabel,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            isTwoDigits = tabs.size >= 10,
                                            boxSize = 16.dp
                                        )
                                    } else {
                                        Text(
                                            text = openTabsLabel,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                VerticalDivider(
                                    modifier = Modifier.height(16.dp),
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                Box(
                                    modifier = Modifier
                                        .width(32.dp)
                                        .fillMaxHeight()
                                        .clickable(onClick = onOpenTabsSettings),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Tab settings",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(sidePillIconSize)
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom-center: Clean floating pill matching left/right side pills, compact length, with tap feedback
                val colorScheme = MaterialTheme.colorScheme
                val haptics = LocalHapticFeedback.current
                var centerActionInFlight by remember { mutableStateOf(false) }

                val clearAllInteraction = remember { MutableInteractionSource() }
                val clearAllPressed by clearAllInteraction.collectIsPressedAsState()
                val clearAllScale by animateFloatAsState(
                    targetValue = if (clearAllPressed) 0.92f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "clear_all_scale"
                )
                val clearAllBg by animateColorAsState(
                    targetValue = if (clearAllPressed) {
                        colorScheme.errorContainer.copy(alpha = 0.7f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 100),
                    label = "clear_all_bg"
                )
                val clearAllTextTint by animateColorAsState(
                    targetValue = if (clearAllPressed) colorScheme.onErrorContainer else colorScheme.onSurface,
                    animationSpec = tween(durationMillis = 100),
                    label = "clear_all_tint"
                )

                val newTabInteraction = remember { MutableInteractionSource() }
                val newTabPressed by newTabInteraction.collectIsPressedAsState()
                val newTabTapScale = remember { Animatable(1f) }
                val newTabRotation = remember { Animatable(0f) }
                var newTabFlashActive by remember { mutableStateOf(false) }
                val newTabBg by animateColorAsState(
                    targetValue = if (newTabPressed || newTabFlashActive) {
                        colorScheme.primaryContainer.copy(alpha = 0.85f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
                    label = "new_tab_btn_bg"
                )
                val newTabIconTint by animateColorAsState(
                    targetValue = if (newTabPressed || newTabFlashActive) {
                        colorScheme.onPrimaryContainer
                    } else {
                        colorScheme.onSurface
                    },
                    animationSpec = tween(durationMillis = 100),
                    label = "new_tab_btn_tint"
                )
                val newTabPressScale by animateFloatAsState(
                    targetValue = if (newTabPressed) 0.86f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "new_tab_press_scale"
                )

                val incognitoInteraction = remember { MutableInteractionSource() }
                val incognitoPressed by incognitoInteraction.collectIsPressedAsState()
                val incognitoTapScale = remember { Animatable(1f) }
                val incognitoTilt = remember { Animatable(0f) }
                var incognitoFlashActive by remember { mutableStateOf(false) }
                val incognitoBg by animateColorAsState(
                    targetValue = when {
                        incognitoPressed || incognitoFlashActive -> colorScheme.primaryContainer.copy(alpha = 0.85f)
                        isIncognito -> colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        else -> Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
                    label = "incog_tab_btn_bg"
                )
                val incognitoIconTint by animateColorAsState(
                    targetValue = when {
                        incognitoPressed || incognitoFlashActive -> colorScheme.onPrimaryContainer
                        isIncognito -> colorScheme.onSecondaryContainer
                        else -> colorScheme.onSurface
                    },
                    animationSpec = tween(durationMillis = 100),
                    label = "incog_tab_btn_tint"
                )
                val incognitoPressScale by animateFloatAsState(
                    targetValue = if (incognitoPressed) 0.86f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "incog_press_scale"
                )

                val centerPillHeight = sidePillHeight
                val dividerColor = colorScheme.outlineVariant

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = (centerBottomPadding - 6.dp).coerceAtLeast(0.dp))
                        .height(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHigh,
                        border = BorderStroke(0.5.dp, colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        shadowElevation = 5.dp,
                        modifier = Modifier
                            .height(centerPillHeight)
                            .testTag("tab_ui_center_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            AnimatedVisibility(
                                visible = showClearAllInPill,
                                enter = fadeIn(tween(180)) + expandHorizontally(
                                    animationSpec = tween(210, easing = FastOutSlowInEasing)
                                ),
                                exit = fadeOut(tween(130)) + shrinkHorizontally(
                                    animationSpec = tween(170, easing = FastOutSlowInEasing)
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxHeight()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .background(clearAllBg)
                                            .clickable(
                                                interactionSource = clearAllInteraction,
                                                indication = ripple(bounded = true),
                                                onClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    triggerClearAllAnimated()
                                                }
                                            )
                                            .padding(horizontal = 13.dp)
                                            .testTag("tab_ui_clear_all_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Clear all",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = clearAllTextTint,
                                            maxLines = 1,
                                            modifier = Modifier.graphicsLayer {
                                                scaleX = clearAllScale
                                                scaleY = clearAllScale
                                            }
                                        )
                                    }
                                    VerticalDivider(
                                        modifier = Modifier.height(16.dp),
                                        thickness = 0.75.dp,
                                        color = dividerColor
                                    )
                                }
                            }

                            // "+" New Tab action matching side pills with subtle spin/pop tap feedback
                            Box(
                                modifier = Modifier
                                    .width(if (showClearAllInPill) 40.dp else 46.dp)
                                    .fillMaxHeight()
                                    .background(newTabBg)
                                    .clickable(
                                        interactionSource = newTabInteraction,
                                        indication = ripple(bounded = true),
                                        onClick = {
                                            if (centerActionInFlight) return@clickable
                                            centerActionInFlight = true
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            newTabFlashActive = true
                                            scope.launch {
                                                val rotJob = launch {
                                                    newTabRotation.snapTo(0f)
                                                    newTabRotation.animateTo(
                                                        90f,
                                                        animationSpec = spring(
                                                            dampingRatio = 0.62f,
                                                            stiffness = Spring.StiffnessMedium
                                                        )
                                                    )
                                                }
                                                val popJob = launch {
                                                    newTabTapScale.snapTo(0.84f)
                                                    newTabTapScale.animateTo(
                                                        1.14f,
                                                        animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing)
                                                    )
                                                    newTabTapScale.animateTo(
                                                        1f,
                                                        animationSpec = spring(
                                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                                            stiffness = Spring.StiffnessMedium
                                                        )
                                                    )
                                                }
                                                delay(165L)
                                                rotJob.cancel()
                                                popJob.cancel()
                                                onNewTab(false)
                                                onDismiss()
                                            }
                                        }
                                    )
                                    .testTag("tab_ui_new_tab_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "New tab",
                                    tint = newTabIconTint,
                                    modifier = Modifier
                                        .size(19.dp)
                                        .graphicsLayer {
                                            val s = newTabPressScale * newTabTapScale.value
                                            scaleX = s
                                            scaleY = s
                                            rotationZ = newTabRotation.value
                                        }
                                )
                            }

                            VerticalDivider(
                                modifier = Modifier.height(16.dp),
                                thickness = 0.75.dp,
                                color = dividerColor
                            )

                            // Incognito action matching side pills with subtle tilt/pop tap feedback
                            Box(
                                modifier = Modifier
                                    .width(if (showClearAllInPill) 40.dp else 46.dp)
                                    .fillMaxHeight()
                                    .background(incognitoBg)
                                    .clickable(
                                        interactionSource = incognitoInteraction,
                                        indication = ripple(bounded = true),
                                        onClick = {
                                            if (centerActionInFlight) return@clickable
                                            centerActionInFlight = true
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            incognitoFlashActive = true
                                            scope.launch {
                                                val tiltJob = launch {
                                                    incognitoTilt.snapTo(0f)
                                                    incognitoTilt.animateTo(
                                                        -12f,
                                                        animationSpec = tween(durationMillis = 75, easing = FastOutSlowInEasing)
                                                    )
                                                    incognitoTilt.animateTo(
                                                        0f,
                                                        animationSpec = spring(
                                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                                            stiffness = Spring.StiffnessMedium
                                                        )
                                                    )
                                                }
                                                val popJob = launch {
                                                    incognitoTapScale.snapTo(0.84f)
                                                    incognitoTapScale.animateTo(
                                                        1.14f,
                                                        animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing)
                                                    )
                                                    incognitoTapScale.animateTo(
                                                        1f,
                                                        animationSpec = spring(
                                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                                            stiffness = Spring.StiffnessMedium
                                                        )
                                                    )
                                                }
                                                delay(165L)
                                                tiltJob.cancel()
                                                popJob.cancel()
                                                onNewTab(true)
                                                onDismiss()
                                            }
                                        }
                                    )
                                    .testTag("tab_ui_incognito_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_incognito),
                                    contentDescription = "New incognito tab",
                                    tint = incognitoIconTint,
                                    modifier = Modifier
                                        .size(17.dp)
                                        .graphicsLayer {
                                            val s = incognitoPressScale * incognitoTapScale.value
                                            scaleX = s
                                            scaleY = s
                                            rotationZ = incognitoTilt.value
                                        }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Group Popup Dialog (Create New Group + Your Tab Groups)
    if (showGroupsDialog) {
        RecentGroupsPopupDialog(
            groups = groups,
            tabs = tabs,
            activeGroupFilterId = activeGroupFilterId,
            onDismiss = { showGroupsDialog = false },
            onSelectGroup = { gid ->
                activeGroupFilterId = if (activeGroupFilterId == gid) null else gid
                showGroupsDialog = false
            },
            onCreateGroupClick = {
                showGroupsDialog = false
                createGroupForTab = null
                showCreateGroupDialog = true
            },
            onDeleteGroup = onDeleteGroup,
            onClearAllUnlockedTabs = {
                showGroupsDialog = false
                triggerClearAllAnimated()
            }
        )
    }

    // Create New Group Dialog (with color picker)
    if (showCreateGroupDialog) {
        CreateRecentGroupDialog(
            targetTab = createGroupForTab,
            onDismiss = {
                showCreateGroupDialog = false
                createGroupForTab = null
            },
            onConfirm = { name, colorHex ->
                val targetTab = createGroupForTab
                onCreateGroup(
                    name,
                    colorHex,
                    targetTab?.isIncognito ?: false,
                    if (targetTab != null) listOf(targetTab.id) else emptyList()
                )
                showCreateGroupDialog = false
                createGroupForTab = null
            }
        )
    }
}

@Composable
private fun RecentStyleTabCard(
    tab: BrowserTab,
    isActive: Boolean,
    group: TabGroup?,
    groups: List<TabGroup>,
    otherProfiles: List<BrowserProfile>,
    previewVersion: Int,
    isLandscapeCard: Boolean,
    isClosingExternal: Boolean = false,
    triggerExternalFlyUp: Boolean = false,
    onLockedCloseAttempt: () -> Unit = {},
    onToggleLock: () -> Unit = {},
    onClearAllUnlocked: () -> Unit = {},
    hasUnlockedTabs: Boolean = false,
    onSelect: () -> Unit,
    onAnimateOutThenClose: (runFlyUp: suspend () -> Unit) -> Unit,
    onAddToGroup: (String) -> Unit,
    onRequestNewGroup: () -> Unit,
    onSendToProfile: (BrowserProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 80.dp.toPx() }
    val flickVelocityThresholdPx = with(density) { 620.dp.toPx() }
    val flyOutTargetPx = with(density) { -760.dp.toPx() }
    val dragOffsetY = remember(tab.id) { Animatable(0f) }
    var isClosingLocal by remember(tab.id) { mutableStateOf(false) }
    val isClosing = isClosingLocal || isClosingExternal
    var menuExpanded by remember(tab.id) { mutableStateOf(false) }

    LaunchedEffect(triggerExternalFlyUp) {
        if (triggerExternalFlyUp && !tab.isLocked) {
            isClosingLocal = true
            dragOffsetY.animateTo(
                targetValue = flyOutTargetPx,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            )
        }
    }

    val previewBitmap = remember(tab.id, previewVersion) {
        TabPreviewCache.get(tab.id)
    }

    val dragProgress = ((-dragOffsetY.value) / (dismissThresholdPx * 1.4f)).coerceIn(0f, 1f)
    val flyProgress = ((-dragOffsetY.value) / (-flyOutTargetPx)).coerceIn(0f, 1f)
    val borderColor = when {
        tab.isLocked -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.78f)
        group != null -> Color(group.colorHex).copy(alpha = 0.72f)
        isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }

    fun bounceBack() {
        scope.launch {
            dragOffsetY.animateTo(
                0f,
                spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    fun triggerFlyUpClose() {
        if (tab.isLocked) {
            onLockedCloseAttempt()
            bounceBack()
            return
        }
        if (isClosing) return
        isClosingLocal = true
        onAnimateOutThenClose {
            dragOffsetY.animateTo(
                targetValue = flyOutTargetPx,
                animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing)
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (isActive || group != null || tab.isLocked) 1.5.dp else 0.75.dp, borderColor),
        shadowElevation = if (isActive) 10.dp else 4.dp,
        modifier = modifier
            .graphicsLayer {
                translationY = dragOffsetY.value
                alpha = if (isClosing) (1f - flyProgress * 1.15f).coerceIn(0f, 1f) else (1f - dragProgress * 0.55f).coerceIn(0.35f, 1f)
                val s = if (isClosing) 1f - (flyProgress * 0.14f) else 1f - (dragProgress * 0.05f)
                scaleX = s
                scaleY = s
            }
            .pointerInput(tab.id, tab.isLocked) {
                val velocityTracker = VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = { velocityTracker.resetTracking() },
                    onVerticalDrag = { change, dragAmount ->
                        if (isClosing) return@detectVerticalDragGestures
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val maxPull = if (tab.isLocked) 0.35f else 1f
                        val next = (dragOffsetY.value + dragAmount * maxPull).coerceAtMost(0f)
                        if (next < 0f || dragOffsetY.value < 0f) {
                            change.consume()
                            scope.launch { dragOffsetY.snapTo(next) }
                        }
                    },
                    onDragEnd = {
                        if (isClosing) return@detectVerticalDragGestures
                        val vy = velocityTracker.calculateVelocity().y
                        val wantsClose = -dragOffsetY.value >= dismissThresholdPx ||
                            (vy <= -flickVelocityThresholdPx && dragOffsetY.value < -12f)
                        if (wantsClose) {
                            triggerFlyUpClose()
                        } else {
                            if (tab.isLocked && -dragOffsetY.value >= dismissThresholdPx * 0.32f) {
                                onLockedCloseAttempt()
                            }
                            bounceBack()
                        }
                    },
                    onDragCancel = {
                        if (isClosing) return@detectVerticalDragGestures
                        bounceBack()
                    }
                )
            }
            .clip(RoundedCornerShape(24.dp))
            .clickable(enabled = !isClosing, onClick = onSelect)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Card header: site icon + title/host + ONE pill containing Close + 3-dot menu
            val headerIconSize = if (isLandscapeCard) 24.dp else 30.dp
            val actionPillHeight = if (isLandscapeCard) 28.dp else 34.dp
            val actionCellWidth = if (isLandscapeCard) 30.dp else 34.dp
            val actionIconSize = if (isLandscapeCard) 15.dp else 18.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(
                        start = if (isLandscapeCard) 10.dp else 12.dp,
                        end = if (isLandscapeCard) 8.dp else 10.dp,
                        top = if (isLandscapeCard) 5.dp else 10.dp,
                        bottom = if (isLandscapeCard) 5.dp else 10.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (tab.isIncognito) {
                    Box(
                        modifier = Modifier
                            .size(headerIconSize)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_incognito),
                            contentDescription = "Incognito",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(if (isLandscapeCard) 14.dp else 16.dp)
                        )
                    }
                } else {
                    SiteAvatar(
                        title = tab.title,
                        url = tab.url.ifBlank { "breeze" },
                        size = headerIconSize,
                        showFavicon = !tab.isHome
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (group != null) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(group.colorHex))
                            )
                        }
                        Text(
                            text = if (tab.isHome) {
                                if (tab.isIncognito) "Incognito" else "Home"
                            } else {
                                tab.title.ifBlank { UrlUtils.displayHost(tab.url) }
                            },
                            style = if (isLandscapeCard) {
                                MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            } else {
                                MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            },
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    if (!isLandscapeCard) {
                        Text(
                            text = if (tab.isHome) "Breeze New Tab" else UrlUtils.displayHost(tab.url),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Single pill-shaped layout combining 3-dot menu and Close (X)
                Box {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.height(actionPillHeight)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = actionCellWidth, height = actionPillHeight)
                                    .clickable { menuExpanded = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Tab options",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(actionIconSize)
                                )
                            }
                            VerticalDivider(
                                modifier = Modifier.height(if (isLandscapeCard) 15.dp else 18.dp),
                                thickness = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            )
                            Box(
                                modifier = Modifier
                                    .size(width = actionCellWidth, height = actionPillHeight)
                                    .clickable { triggerFlyUpClose() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (tab.isLocked) Icons.Rounded.Lock else Icons.Rounded.Close,
                                    contentDescription = if (tab.isLocked) "Tab locked" else "Close tab",
                                    tint = if (tab.isLocked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(if (isLandscapeCard) 14.dp else 17.dp)
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        // 0. Lock / Unlock tab + Clear all unlocked tabs
                        DropdownMenuItem(
                            text = { Text(if (tab.isLocked) "Unlock" else "Lock") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (tab.isLocked) BreezeIcons.LockOpen else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = if (tab.isLocked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleLock()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear all unlocked tabs") },
                            enabled = hasUnlockedTabs,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onClearAllUnlocked()
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        // 1. Add this to Group (already created)
                        Text(
                            text = "Add this to Group",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                        if (groups.isEmpty()) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "No groups yet",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                enabled = false,
                                onClick = {}
                            )
                        } else {
                            groups.forEach { g ->
                                val alreadyInGroup = tab.groupId == g.id
                                DropdownMenuItem(
                                    text = { Text(g.name) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(g.colorHex))
                                        )
                                    },
                                    trailingIcon = if (alreadyInGroup) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Current group",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        menuExpanded = false
                                        onAddToGroup(g.id)
                                    }
                                )
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        // 2. Add this to New Group
                        DropdownMenuItem(
                            text = { Text("Add this to New Group") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRequestNewGroup()
                            }
                        )

                        // 3. Send this tab to another profile
                        if (otherProfiles.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = "Send this tab to profile",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                            otherProfiles.forEach { target ->
                                DropdownMenuItem(
                                    text = { Text(target.label) },
                                    leadingIcon = {
                                        ProfileAvatarBadge(
                                            profile = target,
                                            size = 24.dp,
                                            showLockBadge = target.isLocked
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onSendToProfile(target)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Website preview body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                if (previewBitmap != null && !tab.isHome) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "${tab.title} preview",
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (isLandscapeCard && !tab.isHome) {
                    // Horizontal fallback layout tailored for wide landscape tab cards
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)
                    ) {
                        SiteAvatar(
                            title = tab.title,
                            url = tab.url,
                            size = 48.dp,
                            showFavicon = true
                        )
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = tab.title.ifBlank { UrlUtils.displayHost(tab.url) },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = UrlUtils.displayHost(tab.url),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    // Clean live-themed fallback preview (never fake stock images)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(if (isLandscapeCard) 12.dp else 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (tab.isHome) {
                            BreezeLogoMark(
                                size = if (isLandscapeCard) 46.dp else 60.dp,
                                isIncognito = tab.isIncognito,
                                animated = false,
                                withBadge = true,
                                badgeShape = CircleShape,
                                badgeElevation = 2.dp
                            )
                            Spacer(modifier = Modifier.height(if (isLandscapeCard) 6.dp else 12.dp))
                            Text(
                                text = if (tab.isIncognito) "Incognito" else "Breeze",
                                style = (if (isLandscapeCard) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                                    .copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(if (isLandscapeCard) 6.dp else 6.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth(if (isLandscapeCard) 0.62f else 0.85f)
                                    .height(if (isLandscapeCard) 30.dp else 34.dp)
                            ) {
                                Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 14.dp)) {
                                    Text(
                                        text = "Search or type URL",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            SiteAvatar(
                                title = tab.title,
                                url = tab.url,
                                size = 56.dp,
                                showFavicon = true
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = tab.title.ifBlank { UrlUtils.displayHost(tab.url) },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = UrlUtils.displayHost(tab.url),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Subtle bottom swipe-up hint pill when actively dragging upward
                if (dragProgress > 0.1f) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                            .alpha(dragProgress.coerceIn(0f, 1f))
                    ) {
                        Text(
                            text = if (-dragOffsetY.value >= dismissThresholdPx) "Release to close" else "Swipe up to close",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentGroupsPopupDialog(
    groups: List<TabGroup>,
    tabs: List<BrowserTab>,
    activeGroupFilterId: String?,
    onDismiss: () -> Unit,
    onSelectGroup: (String) -> Unit,
    onCreateGroupClick: () -> Unit,
    onDeleteGroup: (String) -> Unit,
    onClearAllUnlockedTabs: () -> Unit = {}
) {
    val unlockedCount = remember(tabs) { tabs.count { !it.isLocked } }
    val lockedCount = remember(tabs) { tabs.count { it.isLocked } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tab Groups") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onCreateGroupClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Create New Group")
                }

                if (tabs.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onClearAllUnlockedTabs,
                        enabled = unlockedCount > 0,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (lockedCount > 0) "Clear $unlockedCount unlocked (keep $lockedCount locked)"
                            else "Clear all tabs ($unlockedCount)"
                        )
                    }
                }

                Text(
                    text = "Your Tab Groups",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (groups.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No groups yet. Tap Create New Group to organize your tabs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(groups, key = { it.id }) { g ->
                            val count = tabs.count { it.groupId == g.id }
                            val selected = g.id == activeGroupFilterId
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) {
                                    Color(g.colorHex).copy(alpha = 0.22f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                border = if (selected) BorderStroke(1.dp, Color(g.colorHex)) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectGroup(g.id) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color(g.colorHex))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = g.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (count == 1) "1 tab" else "$count tabs",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeleteGroup(g.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Delete group",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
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
private fun CreateRecentGroupDialog(
    targetTab: BrowserTab?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, colorHex: Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedColorHex by remember { mutableLongStateOf(TAB_GROUP_COLORS.first().hex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (targetTab != null) "Add to New Group" else "Create New Group")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    label = { Text("Group name") },
                    placeholder = { Text("e.g. Research, Shopping, Reading") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Choose color",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TAB_GROUP_COLORS.forEach { colorOption ->
                        val isSelected = selectedColorHex == colorOption.hex
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(colorOption.hex))
                                .then(
                                    if (isSelected) {
                                        Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else Modifier
                                )
                                .clickable { selectedColorHex = colorOption.hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = colorOption.name,
                                    tint = Color.Black.copy(alpha = 0.78f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalName = name.trim().ifBlank { "Group" }
                    onConfirm(finalName, selectedColorHex)
                }
            ) { Text("Create") }
        }
    )
}
