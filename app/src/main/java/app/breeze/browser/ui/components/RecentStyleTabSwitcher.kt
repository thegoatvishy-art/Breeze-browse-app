package app.breeze.browser.ui.components

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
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
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.breeze.browser.R
import app.breeze.browser.browser.TabPreviewCache
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.BrowserProfile
import app.breeze.browser.data.BrowserTab
import app.breeze.browser.data.TAB_GROUP_COLORS
import app.breeze.browser.data.TabGroup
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
    onDismiss: () -> Unit,
    onSelectTab: (Long) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onCloseTab: (Long) -> Unit,
    onClearAllTabs: () -> Unit,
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

    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { visibleTabs.size }
    )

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
            pagerState.animateScrollToPage(target)
        }
    }

    val canNavigatePrev = visibleTabs.isNotEmpty() && pagerState.currentPage > 0
    val canNavigateNext = visibleTabs.isNotEmpty() && pagerState.currentPage < visibleTabs.lastIndex

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.98f))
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
                        onClick = { navigateRelative(-1) },
                        enabled = canNavigatePrev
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
                        onClick = { navigateRelative(1) },
                        enabled = canNavigateNext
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

            // Center Carousel Area (or "Empty" state when cleared)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (visibleTabs.isEmpty()) {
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
                        key = { idx -> visibleTabs.getOrNull(idx)?.id ?: idx },
                        contentPadding = PaddingValues(horizontal = sidePad),
                        pageSpacing = 18.dp,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        val tab = visibleTabs.getOrNull(page) ?: return@HorizontalPager
                        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                            .let { abs(it).coerceIn(0f, 1f) }
                        val cardScale by animateFloatAsState(
                            targetValue = 1f - (pageOffset * 0.14f),
                            animationSpec = tween(durationMillis = 120),
                            label = "recent_tab_landscape_scale"
                        )
                        val tabGroup = groups.firstOrNull { it.id == tab.groupId }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = cardScale
                                    scaleY = cardScale
                                    alpha = 1f - (pageOffset * 0.25f)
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
                                onSelect = {
                                    onSelectTab(tab.id)
                                    onDismiss()
                                },
                                onClose = { onCloseTab(tab.id) },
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
                        key = { idx -> visibleTabs.getOrNull(idx)?.id ?: idx },
                        contentPadding = PaddingValues(horizontal = sidePad),
                        pageSpacing = 12.dp,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        val tab = visibleTabs.getOrNull(page) ?: return@HorizontalPager
                        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                            .let { abs(it).coerceIn(0f, 1f) }
                        val cardScale by animateFloatAsState(
                            targetValue = 1f - (pageOffset * 0.08f),
                            animationSpec = tween(durationMillis = 120),
                            label = "recent_tab_scale"
                        )
                        val tabGroup = groups.firstOrNull { it.id == tab.groupId }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = cardScale
                                    scaleY = cardScale
                                    alpha = 1f - (pageOffset * 0.28f)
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
                                onSelect = {
                                    onSelectTab(tab.id)
                                    onDismiss()
                                },
                                onClose = { onCloseTab(tab.id) },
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

            // Bottom floating bar:
            // - Center pill (Clear all | + | Incognito) is strictly centered horizontally, larger, and raised upward
            // - Side pills (Group & "N Tabs | Edit") are compact and share identical width and height
            val sidePillWidth = 116.dp
            val sidePillHeight = 36.dp
            val sidePillIconSize = 16.dp
            val sideBottomPadding = if (isLandscape) 4.dp else 10.dp
            val centerBottomPadding = if (isLandscape) 16.dp else 62.dp

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
            ) {
                // Bottom-left: Group pill (compact, matches width & height of Tabs | Edit pill)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = sideBottomPadding)
                        .width(sidePillWidth)
                        .height(48.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { showGroupsDialog = true }
                        ),
                    contentAlignment = Alignment.BottomCenter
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
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                        ) {
                            Icon(
                                imageVector = BreezeIcons.TabGroup,
                                contentDescription = "Tab groups",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(sidePillIconSize)
                            )
                            Text(
                                text = if (groups.isNotEmpty()) "Group (${groups.size})" else "Group",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Bottom-center: Clear all | + | Incognito pill (true horizontal center, raised upward, taller)
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = centerBottomPadding)
                        .height(48.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                        TextButton(
                            onClick = {
                                activeGroupFilterId = null
                                onClearAllTabs()
                            },
                            enabled = tabs.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Clear all",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = if (tabs.isNotEmpty()) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                }
                            )
                        }
                        VerticalDivider(
                            modifier = Modifier.height(22.dp),
                            thickness = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        IconButton(onClick = {
                            onNewTab(false)
                            onDismiss()
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "New tab",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        VerticalDivider(
                            modifier = Modifier.height(22.dp),
                            thickness = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        IconButton(onClick = {
                            onNewTab(true)
                            onDismiss()
                        }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_incognito),
                                contentDescription = "New incognito tab",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Bottom-right: Combined "N Tabs | Edit" pill (matches exact width & height of Group pill)
                val openTabsLabel = if (tabs.size == 1) "1 Tab" else "${tabs.size} Tabs"
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = sideBottomPadding)
                        .width(sidePillWidth)
                        .height(48.dp),
                    contentAlignment = Alignment.BottomCenter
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
                                    .padding(start = 10.dp, end = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = openTabsLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            VerticalDivider(
                                modifier = Modifier.height(18.dp),
                                thickness = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            Box(
                                modifier = Modifier
                                    .width(38.dp)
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
            onDeleteGroup = onDeleteGroup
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
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onAddToGroup: (String) -> Unit,
    onRequestNewGroup: () -> Unit,
    onSendToProfile: (BrowserProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 105.dp.toPx() }
    val dragOffsetY = remember(tab.id) { Animatable(0f) }
    var menuExpanded by remember(tab.id) { mutableStateOf(false) }

    val previewBitmap = remember(tab.id, previewVersion) {
        TabPreviewCache.get(tab.id)
    }

    val dragProgress = ((-dragOffsetY.value) / (dismissThresholdPx * 1.4f)).coerceIn(0f, 1f)
    val borderColor = when {
        group != null -> Color(group.colorHex).copy(alpha = 0.72f)
        isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (isActive || group != null) 1.5.dp else 0.75.dp, borderColor),
        shadowElevation = if (isActive) 10.dp else 4.dp,
        modifier = modifier
            .graphicsLayer {
                translationY = dragOffsetY.value
                alpha = (1f - dragProgress * 0.72f).coerceIn(0.25f, 1f)
                scaleX = 1f - (dragProgress * 0.05f)
                scaleY = 1f - (dragProgress * 0.05f)
            }
            .pointerInput(tab.id) {
                detectVerticalDragGestures(
                    onVerticalDrag = { change, dragAmount ->
                        val next = (dragOffsetY.value + dragAmount).coerceAtMost(0f)
                        if (next < 0f || dragOffsetY.value < 0f) {
                            change.consume()
                            scope.launch { dragOffsetY.snapTo(next) }
                        }
                    },
                    onDragEnd = {
                        scope.launch {
                            if (-dragOffsetY.value >= dismissThresholdPx) {
                                dragOffsetY.animateTo(-dismissThresholdPx * 4f, tween(180))
                                onClose()
                            } else {
                                dragOffsetY.animateTo(
                                    0f,
                                    spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffsetY.animateTo(0f, spring())
                        }
                    }
                )
            }
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onSelect)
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
                            overflow = TextOverflow.Ellipsis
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
                                    .clickable(onClick = onClose),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close tab",
                                    tint = MaterialTheme.colorScheme.onSurface,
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
                            Box(
                                modifier = Modifier
                                    .size(if (isLandscapeCard) 42.dp else 56.dp)
                                    .clip(RoundedCornerShape(if (isLandscapeCard) 14.dp else 18.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                if (tab.isIncognito) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_incognito),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(if (isLandscapeCard) 22.dp else 30.dp)
                                    )
                                } else {
                                    Text(
                                        text = "B",
                                        style = (if (isLandscapeCard) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium)
                                            .copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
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
    onDeleteGroup: (String) -> Unit
) {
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
