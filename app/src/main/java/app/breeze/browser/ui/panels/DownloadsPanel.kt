package app.breeze.browser.ui.panels

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.breeze.browser.R
import app.breeze.browser.browser.DownloadNotificationManager
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.DownloadCategory
import app.breeze.browser.data.DownloadItem
import app.breeze.browser.data.DownloadSettingsState
import app.breeze.browser.data.DownloadsViewMode
import app.breeze.browser.data.ResumeSupportState
import app.breeze.browser.ui.components.AnalogClockTimeDialog
import app.breeze.browser.ui.components.BreezeIcons
import app.breeze.browser.ui.components.formatTime12h
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.sin

/**
 * Complete Via-inspired Material 3 Downloads Manager:
 * - Swipeable HorizontalPager: Downloads | Scheduled | Library
 * - Network Status card (live speed, active, queued, remaining, parallel parts)
 * - Colorful category filter chips showing live counts AND total sizes
 * - List / Grid view toggle
 * - Multi-part progress bars with single-stream fallback indicator
 * - Long-press multi-select with floating pill bottom action bar
 * - Pause/Resume pill button directly below download items + 3-dot item menu (Copy link, Share, Properties, Cancel)
 * - '+' button opens the recreated round-and-pill NewDownloadDialog
 * - Gear icon jumps straight to Download Settings
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsPanel(
    downloads: List<DownloadItem>,
    downloadSettings: DownloadSettingsState,
    viewMode: DownloadsViewMode,
    onToggleViewMode: (DownloadsViewMode) -> Unit,
    onOpenNewDownloadDialog: () -> Unit,
    onOpenDownloadSettings: () -> Unit,
    onPauseDownload: (DownloadItem) -> Unit,
    onResumeDownload: (DownloadItem) -> Unit,
    onCancelDownload: (DownloadItem) -> Unit,
    onCopyLink: (DownloadItem) -> Unit = {},
    onShareDownload: (DownloadItem) -> Unit = {},
    onUpdateSchedule: (Long, String) -> Unit,
    onStartScheduledNow: (DownloadItem) -> Unit,
    onOpenItem: (DownloadItem) -> Unit,
    onDeleteItems: (List<Long>) -> Unit,
    onUpdateDownloadUrl: (Long, String) -> Unit = { _, _ -> },
    onRefreshLinkFromBrowser: (DownloadItem) -> Unit = {},
    onChangeDownloadParts: (Long, Int) -> Unit = { _, _ -> },
    onPauseAll: () -> Unit = {},
    onResumeAll: () -> Unit = {},
    initialTabIndex: Int = 0,
    initialTabToken: Int = 0,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeInitialTab = initialTabIndex.coerceIn(0, 2)
    val pagerState = rememberPagerState(initialPage = safeInitialTab, pageCount = { 3 })
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(safeInitialTab) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialTabToken) {
        if (initialTabToken > 0) {
            val target = initialTabIndex.coerceIn(0, 2)
            selectedTabIndex = target
            if (pagerState.currentPage != target) {
                pagerState.scrollToPage(target)
            }
        }
    }

    var selectedCategory by remember { mutableStateOf(DownloadCategory.ALL) }
    var selectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var schedulingItem by remember { mutableStateOf<DownloadItem?>(null) }
    var propertiesItem by remember { mutableStateOf<DownloadItem?>(null) }
    var updateLinkItem by remember { mutableStateOf<DownloadItem?>(null) }
    var changePartsItem by remember { mutableStateOf<DownloadItem?>(null) }

    val activeItems = downloads.filter { it.isActiveTabEntry }
    val scheduledItems = downloads.filter { it.isScheduled }
    val libraryItems = downloads.filter { it.isCompleted }

    val runningCount = activeItems.count { it.status == DownloadItem.STATUS_DOWNLOADING }
    val queuedCount = activeItems.count { it.status == DownloadItem.STATUS_QUEUED || it.status == DownloadItem.STATUS_PAUSED }
    val liveSpeedBps = activeItems.sumOf { if (it.status == DownloadItem.STATUS_DOWNLOADING) it.speedBytesPerSec else 0L }
    val remainingBytes = activeItems.sumOf { maxOf(0L, it.totalBytes - it.downloadedBytes) }

    fun currentPageItems(): List<DownloadItem> = when (selectedTabIndex) {
        0 -> activeItems
        1 -> scheduledItems
        else -> if (selectedCategory == DownloadCategory.ALL) {
            libraryItems
        } else {
            libraryItems.filter { it.category == selectedCategory }
        }
    }

    fun exitSelectMode() {
        selectMode = false
        selectedIds = emptySet()
    }

    fun toggleSelected(id: Long) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    fun enterSelectWith(id: Long) {
        selectMode = true
        selectedIds = selectedIds + id
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscapeSplit = maxWidth >= 600.dp && maxWidth > maxHeight

        if (isLandscapeSplit) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                // Left navigation rail / sidebar matching Breeze landscape split style
                Column(
                    modifier = Modifier
                        .weight(0.32f)
                        .widthIn(min = 240.dp, max = 310.dp)
                        .fillMaxHeight()
                        .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { if (selectMode) exitSelectMode() else onBack() }
                        ) {
                            Icon(
                                imageVector = if (selectMode) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (selectMode) "Cancel selection" else "Back"
                            )
                        }
                        if (!selectMode) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_download),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = if (selectMode) "${selectedIds.size} selected" else "Downloads",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    val navTabs = listOf(
                        Triple("Downloads", activeItems.size, 0),
                        Triple("Scheduled", scheduledItems.size, 1),
                        Triple("Library", libraryItems.size, 2)
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        navTabs.forEach { (title, count, idx) ->
                            val active = selectedTabIndex == idx
                            Surface(
                                shape = CircleShape,
                                color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        selectedTabIndex = idx
                                        if (selectMode) exitSelectMode()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        val iconTint = if (active) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        when (idx) {
                                            0 -> Icon(
                                                painter = painterResource(R.drawable.ic_download),
                                                contentDescription = null,
                                                tint = iconTint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            1 -> Icon(
                                                imageVector = BreezeIcons.Schedule,
                                                contentDescription = null,
                                                tint = iconTint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            else -> Icon(
                                                imageVector = BreezeIcons.SaveOffline,
                                                contentDescription = null,
                                                tint = iconTint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = if (active) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = if (active) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        }
                                    ) {
                                        Text(
                                            text = "$count",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (active) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onOpenNewDownloadDialog)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "New download",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 2.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .clickable {
                                            onToggleViewMode(
                                                if (viewMode == DownloadsViewMode.LIST) DownloadsViewMode.GRID
                                                else DownloadsViewMode.LIST
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (viewMode == DownloadsViewMode.LIST) {
                                            BreezeIcons.GridView
                                        } else {
                                            BreezeIcons.ListView
                                        },
                                        contentDescription = "Toggle list or grid",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onOpenDownloadSettings),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = "Download settings",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                VerticalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                // Right content pane
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    AnimatedContent(
                        targetState = selectedTabIndex,
                        transitionSpec = {
                            fadeIn(tween(190, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(130, easing = FastOutSlowInEasing))
                        },
                        label = "DownloadsLandscapeTab"
                    ) { page ->
                        when (page) {
                            0 -> ActiveDownloadsTab(
                                items = activeItems,
                                downloadSettings = downloadSettings,
                                runningCount = runningCount,
                                queuedCount = queuedCount,
                                liveSpeedBps = liveSpeedBps,
                                remainingBytes = remainingBytes,
                                viewMode = viewMode,
                                selectMode = selectMode,
                                selectedIds = selectedIds,
                                onToggleSelect = ::toggleSelected,
                                onLongPressSelect = ::enterSelectWith,
                                onPause = onPauseDownload,
                                onResume = onResumeDownload,
                                onCancel = onCancelDownload,
                                onCopyLink = onCopyLink,
                                onShare = onShareDownload,
                                onProperties = { propertiesItem = it },
                                onSchedule = { schedulingItem = it },
                                onDelete = { onDeleteItems(listOf(it.id)) },
                                onUpdateLink = { updateLinkItem = it },
                                onRefreshLink = onRefreshLinkFromBrowser,
                                onChangeParts = { changePartsItem = it }
                            )
                            1 -> ScheduledDownloadsTab(
                                items = scheduledItems,
                                selectMode = selectMode,
                                selectedIds = selectedIds,
                                onToggleSelect = ::toggleSelected,
                                onLongPressSelect = ::enterSelectWith,
                                onChangeTime = { schedulingItem = it },
                                onStartNow = onStartScheduledNow,
                                onPause = onPauseDownload,
                                onCopyLink = onCopyLink,
                                onShare = onShareDownload,
                                onProperties = { propertiesItem = it },
                                onCancel = onCancelDownload,
                                onDelete = { onDeleteItems(listOf(it.id)) }
                            )
                            else -> LibraryDownloadsTab(
                                allCompleted = libraryItems,
                                selectedCategory = selectedCategory,
                                onSelectCategory = { selectedCategory = it },
                                viewMode = viewMode,
                                selectMode = selectMode,
                                selectedIds = selectedIds,
                                onToggleSelect = ::toggleSelected,
                                onLongPressSelect = ::enterSelectWith,
                                onOpenItem = onOpenItem,
                                onCopyLink = onCopyLink,
                                onShare = onShareDownload,
                                onProperties = { propertiesItem = it },
                                onCancel = onCancelDownload,
                                onDelete = { onDeleteItems(listOf(it.id)) }
                            )
                        }
                    }

                    // Dynamic Pause All / Resume All floating pill (landscape)
                    if (!selectMode && selectedTabIndex == 0 && activeItems.isNotEmpty()) {
                        val hasRunning = activeItems.any { it.isRunning }
                        PauseResumeAllPill(
                            hasRunning = hasRunning,
                            onClick = { if (hasRunning) onPauseAll() else onResumeAll() },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 20.dp, bottom = 18.dp)
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = selectMode,
                        enter = slideInVertically(tween(200)) { it } + fadeIn(tween(180)),
                        exit = slideOutVertically(tween(160)) { it } + fadeOut(tween(140)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 24.dp, vertical = 14.dp)
                    ) {
                        val visible = currentPageItems()
                        val visibleIds = visible.map { it.id }
                        val allSelected = visibleIds.isNotEmpty() && selectedIds.containsAll(visibleIds)

                        Surface(
                            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DownloadsPillAction(
                                    icon = BreezeIcons.Checklist,
                                    label = if (allSelected) "None" else "All",
                                    enabled = visible.isNotEmpty(),
                                    onClick = {
                                        selectedIds = if (allSelected) emptySet() else visibleIds.toSet()
                                    }
                                )
                                if (selectedTabIndex == 0) {
                                    DownloadsPillAction(
                                        icon = BreezeIcons.Pause,
                                        label = "Pause",
                                        enabled = selectedIds.isNotEmpty(),
                                        onClick = {
                                            activeItems.filter { it.id in selectedIds }.forEach(onPauseDownload)
                                            exitSelectMode()
                                        }
                                    )
                                    DownloadsPillAction(
                                        icon = BreezeIcons.Play,
                                        label = "Resume",
                                        enabled = selectedIds.isNotEmpty(),
                                        onClick = {
                                            activeItems.filter { it.id in selectedIds }.forEach(onResumeDownload)
                                            exitSelectMode()
                                        }
                                    )
                                }
                                if (selectedTabIndex == 1) {
                                    DownloadsPillAction(
                                        icon = BreezeIcons.Play,
                                        label = "Start now",
                                        enabled = selectedIds.isNotEmpty(),
                                        onClick = {
                                            scheduledItems.filter { it.id in selectedIds }.forEach(onStartScheduledNow)
                                            exitSelectMode()
                                        }
                                    )
                                }
                                DownloadsPillAction(
                                    icon = Icons.Rounded.Delete,
                                    label = "Delete",
                                    enabled = selectedIds.isNotEmpty(),
                                    isDestructive = true,
                                    onClick = {
                                        if (selectedIds.isNotEmpty()) {
                                            onDeleteItems(selectedIds.toList())
                                            exitSelectMode()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LaunchedEffect(Unit) {
                if (pagerState.currentPage != selectedTabIndex) {
                    pagerState.scrollToPage(selectedTabIndex)
                }
            }
            LaunchedEffect(pagerState.currentPage) {
                selectedTabIndex = pagerState.currentPage
            }
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!selectMode) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_download),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (selectMode) "${selectedIds.size} selected" else "Downloads",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { if (selectMode) exitSelectMode() else onBack() }
                        ) {
                            Icon(
                                imageVector = if (selectMode) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (selectMode) "Cancel selection" else "Back"
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onOpenNewDownloadDialog,
                            modifier = Modifier.testTag("downloads_add_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "New download",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                onToggleViewMode(
                                    if (viewMode == DownloadsViewMode.LIST) DownloadsViewMode.GRID else DownloadsViewMode.LIST
                                )
                            }
                        ) {
                            Icon(
                                imageVector = if (viewMode == DownloadsViewMode.LIST) BreezeIcons.GridView else BreezeIcons.ListView,
                                contentDescription = "Toggle list or grid",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onOpenDownloadSettings
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Download settings",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )

                val tabMeta = listOf(
                    "Downloads" to activeItems.size,
                    "Scheduled" to scheduledItems.size,
                    "Library" to libraryItems.size
                )
                TabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    tabMeta.forEachIndexed { idx, (title, count) ->
                        val active = pagerState.currentPage == idx
                        Tab(
                            selected = active,
                            onClick = {
                                scope.launch { pagerState.animateScrollToPage(idx) }
                                if (selectMode) exitSelectMode()
                            },
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        maxLines = 1
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = if (active) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Text(
                                            text = "$count",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (active) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> ActiveDownloadsTab(
                        items = activeItems,
                        downloadSettings = downloadSettings,
                        runningCount = runningCount,
                        queuedCount = queuedCount,
                        liveSpeedBps = liveSpeedBps,
                        remainingBytes = remainingBytes,
                        viewMode = viewMode,
                        selectMode = selectMode,
                        selectedIds = selectedIds,
                        onToggleSelect = ::toggleSelected,
                        onLongPressSelect = ::enterSelectWith,
                        onPause = onPauseDownload,
                        onResume = onResumeDownload,
                        onCancel = onCancelDownload,
                        onCopyLink = onCopyLink,
                        onShare = onShareDownload,
                        onProperties = { propertiesItem = it },
                        onSchedule = { schedulingItem = it },
                        onDelete = { onDeleteItems(listOf(it.id)) },
                        onUpdateLink = { updateLinkItem = it },
                        onRefreshLink = onRefreshLinkFromBrowser,
                        onChangeParts = { changePartsItem = it }
                    )
                    1 -> ScheduledDownloadsTab(
                        items = scheduledItems,
                        selectMode = selectMode,
                        selectedIds = selectedIds,
                        onToggleSelect = ::toggleSelected,
                        onLongPressSelect = ::enterSelectWith,
                        onChangeTime = { schedulingItem = it },
                        onStartNow = onStartScheduledNow,
                        onPause = onPauseDownload,
                        onCopyLink = onCopyLink,
                        onShare = onShareDownload,
                        onProperties = { propertiesItem = it },
                        onCancel = onCancelDownload,
                        onDelete = { onDeleteItems(listOf(it.id)) }
                    )
                    else -> LibraryDownloadsTab(
                        allCompleted = libraryItems,
                        selectedCategory = selectedCategory,
                        onSelectCategory = { selectedCategory = it },
                        viewMode = viewMode,
                        selectMode = selectMode,
                        selectedIds = selectedIds,
                        onToggleSelect = ::toggleSelected,
                        onLongPressSelect = ::enterSelectWith,
                        onOpenItem = onOpenItem,
                        onCopyLink = onCopyLink,
                        onShare = onShareDownload,
                        onProperties = { propertiesItem = it },
                        onCancel = onCancelDownload,
                        onDelete = { onDeleteItems(listOf(it.id)) }
                    )
                }
            }

            // Dynamic Pause All / Resume All floating pill (portrait)
            if (!selectMode && pagerState.currentPage == 0 && activeItems.isNotEmpty()) {
                val hasRunning = activeItems.any { it.isRunning }
                PauseResumeAllPill(
                    hasRunning = hasRunning,
                    onClick = { if (hasRunning) onPauseAll() else onResumeAll() },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 18.dp)
                )
            }

            // Floating pill-style multi-select bottom action bar
            if (selectMode) {
                val visible = currentPageItems()
                val visibleIds = visible.map { it.id }
                val allSelected = visibleIds.isNotEmpty() && selectedIds.containsAll(visibleIds)

                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DownloadsPillAction(
                            icon = BreezeIcons.Checklist,
                            label = if (allSelected) "None" else "All",
                            enabled = visible.isNotEmpty(),
                            onClick = {
                                selectedIds = if (allSelected) emptySet() else visibleIds.toSet()
                            }
                        )
                        if (pagerState.currentPage == 0) {
                            DownloadsPillAction(
                                icon = BreezeIcons.Pause,
                                label = "Pause",
                                enabled = selectedIds.isNotEmpty(),
                                onClick = {
                                    activeItems.filter { it.id in selectedIds }.forEach(onPauseDownload)
                                    exitSelectMode()
                                }
                            )
                            DownloadsPillAction(
                                icon = BreezeIcons.Play,
                                label = "Resume",
                                enabled = selectedIds.isNotEmpty(),
                                onClick = {
                                    activeItems.filter { it.id in selectedIds }.forEach(onResumeDownload)
                                    exitSelectMode()
                                }
                            )
                        }
                        if (pagerState.currentPage == 1) {
                            DownloadsPillAction(
                                icon = BreezeIcons.Play,
                                label = "Start now",
                                enabled = selectedIds.isNotEmpty(),
                                onClick = {
                                    scheduledItems.filter { it.id in selectedIds }.forEach(onStartScheduledNow)
                                    exitSelectMode()
                                }
                            )
                        }
                        DownloadsPillAction(
                            icon = Icons.Rounded.Delete,
                            label = "Delete",
                            enabled = selectedIds.isNotEmpty(),
                            isDestructive = true,
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    onDeleteItems(selectedIds.toList())
                                    exitSelectMode()
                                }
                            }
                        )
                    }
                }
            }
        }
            }
        }
    }

    schedulingItem?.let { item ->
        AnalogClockTimeDialog(
            initialHHMM = item.scheduleTime.ifBlank { downloadSettings.defaultScheduleHHMM },
            title = "Schedule \"${item.displayName}\"",
            onDismiss = { schedulingItem = null },
            onConfirm = { hhmm ->
                onUpdateSchedule(item.id, hhmm)
                schedulingItem = null
                scope.launch { pagerState.animateScrollToPage(1) }
            }
        )
    }

    propertiesItem?.let { item ->
        AlertDialog(
            onDismissRequest = { propertiesItem = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Download properties",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PropertyRow("Name", item.displayName)
                    PropertyRow("Status", item.status)
                    PropertyRow(
                        "Size",
                        if (item.totalBytes > 0L) "${fmtBytes(item.downloadedBytes)} / ${fmtBytes(item.totalBytes)}"
                        else fmtBytes(item.downloadedBytes)
                    )
                    PropertyRow(
                        "Resume",
                        item.effectiveResumeState.label
                    )
                    PropertyRow(
                        "Parts",
                        when {
                            item.activeParts > 1 -> "${item.activeParts} active parts (configured ${item.customParts})"
                            item.effectiveResumeState == ResumeSupportState.SUPPORTED -> "${item.customParts} parallel parts"
                            else -> "Single stream"
                        }
                    )
                    if (item.etag.isNotBlank()) {
                        PropertyRow("ETag", item.etag)
                    }
                    if (item.lastError.isNotBlank()) {
                        PropertyRow("Last Error", item.lastError)
                    }
                    PropertyRow("Type", item.fileExt.ifBlank { item.category.label } + if (item.mimeType.isNotBlank()) " (${item.mimeType})" else "")
                    PropertyRow("Path", item.tempFilePath.ifBlank { item.filePath })
                    PropertyRow("URL", item.url)
                    PropertyRow("Created", UrlUtils.formatRelativeTime(item.createdAt))
                }
            },
            confirmButton = {
                TextButton(onClick = { propertiesItem = null }) { Text("Close") }
            }
        )
    }

    updateLinkItem?.let { item ->
        var newUrlText by remember(item.id) { mutableStateOf(item.url) }
        AlertDialog(
            onDismissRequest = { updateLinkItem = null },
            modifier = Modifier.widthIn(max = 420.dp),
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Update Existing Link",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Replace an expired or broken URL for \"${item.displayName}\". The new link will be checked for compatibility first — downloaded progress (${fmtBytes(item.downloadedBytes)}) stays protected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = newUrlText,
                        onValueChange = { newUrlText = it },
                        label = { Text("New download URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { updateLinkItem = null }) { Text("Cancel") }
            },
            confirmButton = {
                TextButton(
                    enabled = newUrlText.trim().startsWith("http"),
                    onClick = {
                        onUpdateDownloadUrl(item.id, newUrlText.trim())
                        updateLinkItem = null
                    }
                ) {
                    Text("Update & Resume")
                }
            }
        )
    }

    changePartsItem?.let { item ->
        var targetParts by remember(item.id) { mutableIntStateOf(item.customParts.coerceIn(1, 32)) }
        AlertDialog(
            onDismissRequest = { changePartsItem = null },
            modifier = Modifier.widthIn(max = 380.dp),
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Change Downloading Parts",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val canSplit = item.effectiveResumeState != ResumeSupportState.UNSUPPORTED
                    ResumeSupportBadge(resumeState = item.effectiveResumeState)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        androidx.compose.material3.FilledTonalIconButton(
                            onClick = { if (targetParts > 1) targetParts-- },
                            enabled = targetParts > 1
                        ) {
                            Text("-", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        }
                        Text(
                            text = "$targetParts ${if (targetParts == 1) "part" else "parts"}",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        androidx.compose.material3.FilledTonalIconButton(
                            onClick = { if (targetParts < 32) targetParts++ },
                            enabled = targetParts < 32 && canSplit
                        ) {
                            Text("+", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                    if (!canSplit) {
                        Text(
                            text = "This server does not support HTTP Range requests, so multi-part splitting is unavailable.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (item.effectiveResumeState == ResumeSupportState.UNKNOWN) {
                        Text(
                            text = "Server resume support has not been verified yet. Parts will apply if Range requests are accepted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "All downloaded bytes stay intact when increasing or decreasing parts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { changePartsItem = null }) { Text("Cancel") }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onChangeDownloadParts(item.id, targetParts)
                        changePartsItem = null
                    }
                ) {
                    Text("Apply")
                }
            }
        )
    }
}

@Composable
private fun ActiveDownloadsTab(
    items: List<DownloadItem>,
    downloadSettings: DownloadSettingsState,
    runningCount: Int,
    queuedCount: Int,
    liveSpeedBps: Long,
    remainingBytes: Long,
    viewMode: DownloadsViewMode,
    selectMode: Boolean,
    selectedIds: Set<Long>,
    onToggleSelect: (Long) -> Unit,
    onLongPressSelect: (Long) -> Unit,
    onPause: (DownloadItem) -> Unit,
    onResume: (DownloadItem) -> Unit,
    onCancel: (DownloadItem) -> Unit,
    onCopyLink: (DownloadItem) -> Unit,
    onShare: (DownloadItem) -> Unit,
    onProperties: (DownloadItem) -> Unit,
    onSchedule: (DownloadItem) -> Unit,
    onDelete: (DownloadItem) -> Unit,
    onUpdateLink: (DownloadItem) -> Unit,
    onRefreshLink: (DownloadItem) -> Unit,
    onChangeParts: (DownloadItem) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Network Status Card (live speed + active/queued/remaining + parallel parts)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "NETWORK STATUS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${downloadSettings.parallelParts} parallel parts",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = "LIVE SPEED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = fmtSpeed(liveSpeedBps),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (downloadSettings.wifiOnly) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "Wi-Fi only",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricPill("Active", "$runningCount")
                            MetricPill("Queued", "$queuedCount")
                            MetricPill("Remaining", fmtBytes(remainingBytes))
                        }
                    }
                }
            }
        }

        if (items.isEmpty()) {
            item {
                EmptyDownloadsState(
                    title = "No active downloads.",
                    subtitle = "Tap + above to add a download link or use the Media Grabber."
                )
            }
        } else if (viewMode == DownloadsViewMode.GRID) {
            itemsIndexed(items.chunked(2), key = { i, r -> "act_g_${i}_${r.first().id}" }) { _, row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { item ->
                        ActiveDownloadCard(
                            item = item,
                            showSpeedAndEta = downloadSettings.showLiveSpeedAndEta,
                            compact = true,
                            selectMode = selectMode,
                            isSelected = item.id in selectedIds,
                            onToggleSelect = { onToggleSelect(item.id) },
                            onLongPress = { onLongPressSelect(item.id) },
                            onPause = { onPause(item) },
                            onResume = { onResume(item) },
                            onCancel = { onCancel(item) },
                            onCopyLink = { onCopyLink(item) },
                            onShare = { onShare(item) },
                            onProperties = { onProperties(item) },
                            onSchedule = { onSchedule(item) },
                            onDelete = { onDelete(item) },
                            onUpdateLink = { onUpdateLink(item) },
                            onRefreshLink = { onRefreshLink(item) },
                            onChangeParts = { onChangeParts(item) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        } else {
            items(items, key = { it.id }) { item ->
                ActiveDownloadCard(
                    item = item,
                    showSpeedAndEta = downloadSettings.showLiveSpeedAndEta,
                    compact = false,
                    selectMode = selectMode,
                    isSelected = item.id in selectedIds,
                    onToggleSelect = { onToggleSelect(item.id) },
                    onLongPress = { onLongPressSelect(item.id) },
                    onPause = { onPause(item) },
                    onResume = { onResume(item) },
                    onCancel = { onCancel(item) },
                    onCopyLink = { onCopyLink(item) },
                    onShare = { onShare(item) },
                    onProperties = { onProperties(item) },
                    onSchedule = { onSchedule(item) },
                    onDelete = { onDelete(item) },
                    onUpdateLink = { onUpdateLink(item) },
                    onRefreshLink = { onRefreshLink(item) },
                    onChangeParts = { onChangeParts(item) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActiveDownloadCard(
    item: DownloadItem,
    showSpeedAndEta: Boolean,
    compact: Boolean,
    selectMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onLongPress: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onCopyLink: () -> Unit,
    onShare: () -> Unit,
    onProperties: () -> Unit,
    onSchedule: () -> Unit,
    onDelete: () -> Unit,
    onUpdateLink: () -> Unit,
    onRefreshLink: () -> Unit,
    onChangeParts: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ratio = if (item.totalBytes > 0L) {
        (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val parts = remember(item.id, item.customParts, item.partsProgress, ratio) {
        buildPartsProgress(item, ratio)
    }
    val accent = Color(item.category.accentHex)
    val eta = if (showSpeedAndEta && item.speedBytesPerSec > 0L && item.totalBytes > item.downloadedBytes) {
        " · ETA ${fmtEta(item.totalBytes - item.downloadedBytes, item.speedBytesPerSec)}"
    } else ""

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = { if (selectMode) onToggleSelect() },
                onLongClick = onLongPress
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectMode) {
                    DownloadCheckDot(isSelected)
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    ColorfulCategoryBadge(item.category, size = if (compact) 34.dp else 42.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (item.totalBytes > 0L) {
                            "${item.status} · ${fmtBytes(item.downloadedBytes)} / ${fmtBytes(item.totalBytes)}$eta"
                        } else {
                            "${item.status} · ${UrlUtils.displayHost(item.url)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!selectMode) {
                    DownloadItemMoreMenu(
                        onCopyLink = onCopyLink,
                        onShare = onShare,
                        onProperties = onProperties,
                        onCancel = onCancel,
                        onUpdateLink = onUpdateLink,
                        onRefreshLink = onRefreshLink,
                        onDelete = onDelete,
                        onChangeParts = onChangeParts
                    )
                }
            }

            // Per-part colorful progress bars (single bar when server ignores Range)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                parts.forEach { partFraction ->
                    LinearProgressIndicator(
                        progress = { partFraction.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(CircleShape),
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }
            }

            val displayedParts = if (item.activeParts > 0) item.activeParts else parts.size
            val streamLabel = if (item.effectiveResumeState == ResumeSupportState.UNSUPPORTED || displayedParts <= 1) {
                "Single stream"
            } else {
                "$displayedParts parts"
            }
            val speedText = if (showSpeedAndEta && item.speedBytesPerSec > 0L) {
                " · ${fmtSpeed(item.speedBytesPerSec)}"
            } else ""
            Text(
                text = "$streamLabel · ${(ratio * 100).toInt()}%$speedText",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.status == DownloadItem.STATUS_FAILED && item.lastError.isNotBlank()) {
                Text(
                    text = item.lastError,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Pause/Resume pill + Resume Supported/Not Supported badge (equal height & pill styling)
            if (!selectMode) {
                val actionPillHeight = 30.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (compact) Arrangement.spacedBy(6.dp) else Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = (if (compact) Modifier.weight(1f) else Modifier)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(onClick = if (item.isRunning) onPause else onResume),
                        contentAlignment = if (compact) Alignment.Center else Alignment.CenterStart
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(0.75.dp, accent.copy(alpha = 0.38f)),
                            modifier = (if (compact) Modifier.fillMaxWidth() else Modifier)
                                .height(actionPillHeight)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = if (compact) 8.dp else 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (item.isRunning) BreezeIcons.Pause else BreezeIcons.Play,
                                    contentDescription = if (item.isRunning) "Pause" else "Resume",
                                    modifier = Modifier.size(14.dp),
                                    tint = accent
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (item.isRunning) "Pause" else "Resume",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    ),
                                    color = accent,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    ResumeSupportBadge(
                        resumeState = item.effectiveResumeState,
                        compact = compact,
                        pillHeight = actionPillHeight,
                        modifier = if (compact) Modifier.weight(1f) else Modifier
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScheduledDownloadsTab(
    items: List<DownloadItem>,
    selectMode: Boolean,
    selectedIds: Set<Long>,
    onToggleSelect: (Long) -> Unit,
    onLongPressSelect: (Long) -> Unit,
    onChangeTime: (DownloadItem) -> Unit,
    onStartNow: (DownloadItem) -> Unit,
    onPause: (DownloadItem) -> Unit,
    onCopyLink: (DownloadItem) -> Unit,
    onShare: (DownloadItem) -> Unit,
    onProperties: (DownloadItem) -> Unit,
    onCancel: (DownloadItem) -> Unit,
    onDelete: (DownloadItem) -> Unit
) {
    if (items.isEmpty()) {
        EmptyDownloadsState(
            title = "No scheduled downloads.",
            subtitle = "Use the circular AM/PM clock picker in New Download or Media Grabber."
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items, key = { it.id }) { item ->
            val timeLabel = formatTime12h(item.scheduleTime.ifBlank { "02:00" })
            val isSelected = item.id in selectedIds
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.surfaceContainer,
                border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .combinedClickable(
                        onClick = { if (selectMode) onToggleSelect(item.id) else onChangeTime(item) },
                        onLongClick = { onLongPressSelect(item.id) }
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectMode) {
                            DownloadCheckDot(isSelected)
                            Spacer(modifier = Modifier.width(10.dp))
                        } else {
                            ColorfulCategoryBadge(item.category, size = 40.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.displayName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = BreezeIcons.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "$timeLabel · ${UrlUtils.displayHost(item.url)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (!selectMode) {
                            DownloadItemMoreMenu(
                                onCopyLink = { onCopyLink(item) },
                                onShare = { onShare(item) },
                                onProperties = { onProperties(item) },
                                onCancel = { onCancel(item) }
                            )
                        }
                    }
                    if (!selectMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { if (item.isRunning) onPause(item) else onStartNow(item) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (item.isRunning) BreezeIcons.Pause else BreezeIcons.Play,
                                        contentDescription = if (item.isRunning) "Pause" else "Resume",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (item.isRunning) "Pause" else "Resume now",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            IconButton(onClick = { onDelete(item) }, modifier = Modifier.size(28.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Remove",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryDownloadsTab(
    allCompleted: List<DownloadItem>,
    selectedCategory: DownloadCategory,
    onSelectCategory: (DownloadCategory) -> Unit,
    viewMode: DownloadsViewMode,
    selectMode: Boolean,
    selectedIds: Set<Long>,
    onToggleSelect: (Long) -> Unit,
    onLongPressSelect: (Long) -> Unit,
    onOpenItem: (DownloadItem) -> Unit,
    onCopyLink: (DownloadItem) -> Unit,
    onShare: (DownloadItem) -> Unit,
    onProperties: (DownloadItem) -> Unit,
    onCancel: (DownloadItem) -> Unit,
    onDelete: (DownloadItem) -> Unit
) {
    val filtered = if (selectedCategory == DownloadCategory.ALL) allCompleted
    else allCompleted.filter { it.category == selectedCategory }
    val totalBytes = filtered.sumOf { maxOf(it.totalBytes, it.downloadedBytes) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Category filter chips with live counts & sizes
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(DownloadCategory.entries) { cat ->
                val matching = if (cat == DownloadCategory.ALL) allCompleted else allCompleted.filter { it.category == cat }
                val catBytes = matching.sumOf { maxOf(it.totalBytes, it.downloadedBytes) }
                val selected = cat == selectedCategory
                val accent = Color(cat.accentHex)
                FilterChip(
                    selected = selected,
                    onClick = { onSelectCategory(cat) },
                    label = {
                        Text(
                            if (catBytes > 0L) "${cat.label} (${matching.size} · ${fmtBytes(catBytes)})"
                            else "${cat.label} (${matching.size})"
                        )
                    },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.22f),
                        selectedLabelColor = accent
                    )
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${filtered.size} file${if (filtered.size == 1) "" else "s"}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = fmtBytes(totalBytes),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (filtered.isEmpty()) {
            EmptyDownloadsState(
                title = "No files in ${selectedCategory.label}.",
                subtitle = "Completed downloads appear here automatically."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(if (viewMode == DownloadsViewMode.GRID) 10.dp else 4.dp)
            ) {
                if (viewMode == DownloadsViewMode.GRID) {
                    itemsIndexed(filtered.chunked(2), key = { i, r -> "lib_g_${i}_${r.first().id}" }) { _, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            row.forEach { item ->
                                val isSelected = item.id in selectedIds
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.surfaceContainer,
                                    border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .combinedClickable(
                                            onClick = { if (selectMode) onToggleSelect(item.id) else onOpenItem(item) },
                                            onLongClick = { onLongPressSelect(item.id) }
                                        )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (selectMode) DownloadCheckDot(isSelected)
                                            else ColorfulCategoryBadge(item.category, size = 38.dp)
                                            if (!selectMode) {
                                                DownloadItemMoreMenu(
                                                    onCopyLink = { onCopyLink(item) },
                                                    onShare = { onShare(item) },
                                                    onProperties = { onProperties(item) },
                                                    onCancel = { onCancel(item) }
                                                )
                                            }
                                        }
                                        Text(
                                            text = item.displayName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.fileExt.ifBlank { item.category.shortLabel }} · ${fmtBytes(maxOf(item.totalBytes, item.downloadedBytes))}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                } else {
                    itemsIndexed(filtered, key = { _, item -> item.id }) { index, item ->
                        val shape = panelRowShape(index, filtered.size)
                        val isSelected = item.id in selectedIds
                        val accent = Color(item.category.accentHex)
                        Surface(
                            shape = shape,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .combinedClickable(
                                    onClick = { if (selectMode) onToggleSelect(item.id) else onOpenItem(item) },
                                    onLongClick = { onLongPressSelect(item.id) }
                                )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selectMode) {
                                        DownloadCheckDot(isSelected)
                                        Spacer(modifier = Modifier.width(12.dp))
                                    } else {
                                        ColorfulCategoryBadge(item.category, size = 40.dp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.displayName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${fmtBytes(maxOf(item.totalBytes, item.downloadedBytes))} · ${UrlUtils.displayHost(item.url)} · ${UrlUtils.formatRelativeTime(item.createdAt)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!selectMode) {
                                        IconButton(onClick = { onDelete(item) }, modifier = Modifier.size(48.dp)) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Remove download",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        DownloadItemMoreMenu(
                                            onCopyLink = { onCopyLink(item) },
                                            onShare = { onShare(item) },
                                            onProperties = { onProperties(item) },
                                            onCancel = { onCancel(item) }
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

@Composable
private fun ResumeSupportBadge(
    resumeState: ResumeSupportState,
    compact: Boolean = false,
    pillHeight: androidx.compose.ui.unit.Dp = 30.dp,
    modifier: Modifier = Modifier
) {
    val badgeColor = when (resumeState) {
        ResumeSupportState.SUPPORTED -> Color(0xFF16A34A)
        ResumeSupportState.UNSUPPORTED -> Color(0xFFDC2626)
        ResumeSupportState.UNKNOWN -> Color(0xFFD97706)
    }
    Surface(
        shape = CircleShape,
        color = badgeColor.copy(alpha = 0.14f),
        border = BorderStroke(0.75.dp, badgeColor.copy(alpha = 0.45f)),
        modifier = modifier.height(pillHeight)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = if (compact) 8.dp else 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (compact) resumeState.compactLabel else resumeState.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = badgeColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PauseResumeAllPill(
    hasRunning: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        shadowElevation = 6.dp,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (hasRunning) BreezeIcons.Pause else BreezeIcons.Play,
                contentDescription = if (hasRunning) "Pause All" else "Resume All",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (hasRunning) "Pause All" else "Resume All",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun DownloadItemMoreMenu(
    onCopyLink: () -> Unit,
    onShare: () -> Unit,
    onProperties: () -> Unit,
    onCancel: () -> Unit,
    onUpdateLink: (() -> Unit)? = null,
    onRefreshLink: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onChangeParts: (() -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(30.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "More options",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            if (onUpdateLink != null) {
                DropdownMenuItem(
                    text = { Text("Update Existing Link") },
                    onClick = {
                        expanded = false
                        onUpdateLink()
                    }
                )
            }
            if (onRefreshLink != null) {
                DropdownMenuItem(
                    text = { Text("Refresh Link from Browser") },
                    onClick = {
                        expanded = false
                        onRefreshLink()
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("Share") },
                onClick = {
                    expanded = false
                    onShare()
                }
            )
            DropdownMenuItem(
                text = { Text("Copy Link") },
                onClick = {
                    expanded = false
                    onCopyLink()
                }
            )
            if (onChangeParts != null) {
                DropdownMenuItem(
                    text = { Text("Change Downloading Parts") },
                    onClick = {
                        expanded = false
                        onChangeParts()
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("Properties") },
                onClick = {
                    expanded = false
                    onProperties()
                }
            )
            if (onDelete != null) {
                DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        expanded = false
                        onDelete()
                    }
                )
            } else {
                DropdownMenuItem(
                    text = { Text("Cancel", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        expanded = false
                        onCancel()
                    }
                )
            }
        }
    }
}

@Composable
private fun PropertyRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ColorfulCategoryBadge(category: DownloadCategory, size: androidx.compose.ui.unit.Dp) {
    val accent = Color(category.accentHex)
    val icon = when (category) {
        DownloadCategory.VIDEO -> BreezeIcons.Video
        DownloadCategory.AUDIO -> BreezeIcons.Audio
        DownloadCategory.APP -> BreezeIcons.AppFile
        DownloadCategory.ARCHIVE -> BreezeIcons.Archive
        DownloadCategory.IMAGE -> BreezeIcons.ImageFile
        else -> BreezeIcons.DocFile
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = category.label,
            tint = accent,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}

@Composable
private fun DownloadCheckDot(isSelected: Boolean) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHighest
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun DownloadsPillAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        isDestructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
            color = tint
        )
    }
}

@Composable
private fun EmptyDownloadsState(title: String, subtitle: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_download),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(36.dp)
            )
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun buildPartsProgress(item: DownloadItem, ratio: Float): List<Float> {
    if (item.effectiveResumeState == ResumeSupportState.UNSUPPORTED) return listOf(ratio)
    val count = (if (item.activeParts > 0) item.activeParts else item.customParts).coerceIn(1, 32)
    if (item.partsProgress.isNotEmpty()) {
        return item.partsProgress.take(32)
    }
    if (ratio <= 0f) return List(count) { 0f }
    if (ratio >= 1f) return List(count) { 1f }
    return List(count) { ratio.coerceIn(0f, 1f) }
}

private fun fmtBytes(bytes: Long): String = DownloadNotificationManager.fmtBytes(bytes)

private fun fmtSpeed(bytesPerSec: Long): String = DownloadNotificationManager.fmtSpeed(bytesPerSec)

private fun fmtEta(remainingBytes: Long, speedBps: Long): String = DownloadNotificationManager.fmtEta(remainingBytes, speedBps)
