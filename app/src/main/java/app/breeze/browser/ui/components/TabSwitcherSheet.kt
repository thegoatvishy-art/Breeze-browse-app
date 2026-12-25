package app.breeze.browser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.ArchivedTabEntry
import app.breeze.browser.data.ArchivedTabGroup
import app.breeze.browser.data.BrowserTab
import app.breeze.browser.data.TabGroup
import app.breeze.browser.data.TabViewMode
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Full-featured native Compose Tab Manager preserving the existing Tab count button slot.
 * Features:
 * - Grid (tall Chrome-style cards) / List toggle
 * - Pinned tabs strip (aligned 2-column)
 * - Tab Groups (create, rename, color dot, drag entire folder, swipe delete/archive, auto-remove empty)
 * - Individual tab drag-and-drop & swipe left (Delete) / right (Archive) with Undo
 * - Standalone Multi-Select button + floating bottom pill (All/None, Pin/Unpin, Group, Archive, Delete)
 * - Normal / Incognito switcher + dead-center '+' bottom dock
 * - 2-section Archive drawer (Archived Folders + Archived Tabs)
 */
@Composable
fun TabManagerOverlay(
    tabs: List<BrowserTab>,
    activeTabId: Long,
    groups: List<TabGroup>,
    archivedTabs: List<ArchivedTabEntry>,
    archivedGroups: List<ArchivedTabGroup>,
    viewMode: TabViewMode,
    isExpandedWidth: Boolean,
    snackbarHostState: SnackbarHostState,
    onDismiss: () -> Unit,
    onSelectTab: (Long) -> Unit,
    onNewTab: (incognito: Boolean) -> Unit,
    onToggleViewMode: (TabViewMode) -> Unit,
    onTogglePinTab: (Long) -> Unit,
    onSetTabsPinned: (List<Long>, Boolean) -> Unit,
    onCreateGroup: (name: String, colorHex: Long, incognito: Boolean, tabIds: List<Long>) -> Unit,
    onUpdateGroup: (groupId: String, name: String, colorHex: Long) -> Unit,
    onToggleGroupCollapsed: (String) -> Unit,
    onMoveTabsToGroup: (List<Long>, String?) -> Unit,
    onUngroupAll: (String) -> Unit,
    onReorderTabs: (fromId: Long, toId: Long) -> Unit,
    onReorderGroups: (fromId: String, toId: String) -> Unit,
    onDeleteTabWithUndo: (Long) -> Unit,
    onDeleteTabsBulkWithUndo: (List<Long>) -> Unit,
    onArchiveTabWithUndo: (Long) -> Unit,
    onArchiveTabsBulkWithUndo: (List<Long>) -> Unit,
    onDeleteGroupWithUndo: (String) -> Unit,
    onArchiveGroupWithUndo: (String) -> Unit,
    onRestoreArchivedTab: (String) -> Unit,
    onDeleteArchivedTab: (String) -> Unit,
    onRestoreArchivedGroup: (String) -> Unit,
    onDeleteArchivedGroup: (String) -> Unit,
    onClearAllArchive: () -> Unit
) {
    val activeTab = tabs.firstOrNull { it.id == activeTabId }
    var showingIncognito by remember { mutableStateOf(activeTab?.isIncognito ?: false) }
    var selectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }

    var showArchiveSheet by remember { mutableStateOf(false) }
    var menuTab by remember { mutableStateOf<BrowserTab?>(null) }
    var menuGroup by remember { mutableStateOf<TabGroup?>(null) }
    var editingGroup by remember { mutableStateOf<TabGroup?>(null) }
    var showGroupEditor by remember { mutableStateOf(false) }
    var pendingGroupTabIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var showGroupPicker by remember { mutableStateOf(false) }

    // Compute directly from SnapshotStateLists so reorders/updates are reflected immediately
    val modeTabs = tabs.filter { it.isIncognito == showingIncognito }
    val modeGroups = groups.filter { it.incognito == showingIncognito }
    val normalCount = tabs.count { !it.isIncognito }
    val incognitoCount = tabs.count { it.isIncognito }

    val pinnedTabs = modeTabs.filter { it.pinned }
    val validGroupIds = modeGroups.map { it.id }.toSet()
    val ungroupedTabs = modeTabs.filter { !it.pinned && (it.groupId == null || it.groupId !in validGroupIds) }
    val archiveTotal = archivedGroups.size + archivedTabs.size
    val gridColumns = if (isExpandedWidth) 3 else 2

    fun exitSelectMode() {
        selectMode = false
        selectedIds = emptySet()
    }

    fun toggleSelection(tabId: Long) {
        selectedIds = if (tabId in selectedIds) selectedIds - tabId else selectedIds + tabId
    }

    BackHandler {
        when {
            selectMode -> exitSelectMode()
            else -> onDismiss()
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Header: Normal/Incognito Switcher + Multi-Select + Grid/List + Close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Normal / Incognito pill switcher
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ModeSegmentButton(
                                label = "Tabs ($normalCount)",
                                selected = !showingIncognito,
                                isIncognito = false,
                                onClick = {
                                    showingIncognito = false
                                    exitSelectMode()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ModeSegmentButton(
                                label = "Incognito ($incognitoCount)",
                                selected = showingIncognito,
                                isIncognito = true,
                                onClick = {
                                    showingIncognito = true
                                    exitSelectMode()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Standalone Multi-Select button
                    IconButton(
                        onClick = {
                            if (selectMode) exitSelectMode() else selectMode = true
                        },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (selectMode) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    Color.Transparent
                                }
                            )
                    ) {
                        Icon(
                            imageVector = BreezeIcons.Checklist,
                            contentDescription = "Multi-select tabs",
                            tint = if (selectMode) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Grid / List toggle
                    IconButton(
                        onClick = {
                            onToggleViewMode(
                                if (viewMode == TabViewMode.GRID) TabViewMode.LIST else TabViewMode.GRID
                            )
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (viewMode == TabViewMode.GRID) {
                                BreezeIcons.ListView
                            } else {
                                BreezeIcons.GridView
                            },
                            contentDescription = "Toggle grid or list view",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close tab manager",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Scrollable Tab Manager Body
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Pinned Tabs Strip (aligned 2-column)
                    if (pinnedTabs.isNotEmpty()) {
                        item(key = "pinned_header") {
                            SectionCaption("PINNED (${pinnedTabs.size})")
                        }
                        itemsIndexed(
                            items = pinnedTabs.chunked(2),
                            key = { idx, row -> "pinned_row_${idx}_${row.first().id}" }
                        ) { _, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { tab ->
                                    PinnedTabChipCard(
                                        tab = tab,
                                        isActive = tab.id == activeTabId,
                                        selectMode = selectMode,
                                        isSelected = tab.id in selectedIds,
                                        onClick = {
                                            if (selectMode) toggleSelection(tab.id) else {
                                                onSelectTab(tab.id)
                                                onDismiss()
                                            }
                                        },
                                        onMenuClick = { menuTab = tab },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // 2. Tab Groups (draggable folder + swipe delete/archive)
                    if (modeGroups.isNotEmpty()) {
                        item(key = "groups_header") {
                            SectionCaption("GROUPS (${modeGroups.size})")
                        }
                        itemsIndexed(
                            items = modeGroups,
                            key = { _, g -> "group_${g.id}" }
                        ) { gIndex, group ->
                            val groupTabs = modeTabs.filter { !it.pinned && it.groupId == group.id }
                            TabGroupFolderCard(
                                group = group,
                                tabs = groupTabs,
                                activeTabId = activeTabId,
                                viewMode = viewMode,
                                gridColumns = gridColumns,
                                selectMode = selectMode,
                                selectedIds = selectedIds,
                                canMoveUp = gIndex > 0,
                                canMoveDown = gIndex < modeGroups.lastIndex,
                                onMoveGroupUp = {
                                    if (gIndex > 0) onReorderGroups(group.id, modeGroups[gIndex - 1].id)
                                },
                                onMoveGroupDown = {
                                    if (gIndex < modeGroups.lastIndex) onReorderGroups(group.id, modeGroups[gIndex + 1].id)
                                },
                                onToggleCollapse = { onToggleGroupCollapsed(group.id) },
                                onGroupMenu = { menuGroup = group },
                                onArchiveGroup = { onArchiveGroupWithUndo(group.id) },
                                onDeleteGroup = { onDeleteGroupWithUndo(group.id) },
                                onTabClick = { tab ->
                                    if (selectMode) toggleSelection(tab.id) else {
                                        onSelectTab(tab.id)
                                        onDismiss()
                                    }
                                },
                                onTabMenu = { menuTab = it },
                                onTabClose = { onDeleteTabWithUndo(it.id) },
                                onTabArchive = { onArchiveTabWithUndo(it.id) },
                                onReorderTabInGroup = { fromId, toId -> onReorderTabs(fromId, toId) }
                            )
                        }
                    }

                    // 3. Ungrouped Tabs
                    if (ungroupedTabs.isNotEmpty()) {
                        item(key = "ungrouped_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SectionCaption(
                                    if (showingIncognito) "INCOGNITO TABS (${ungroupedTabs.size})"
                                    else "TABS (${ungroupedTabs.size})"
                                )
                                if (!selectMode && ungroupedTabs.size >= 2) {
                                    Text(
                                        text = "Hold to drag · Swipe ← Delete · → Archive",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }

                        if (viewMode == TabViewMode.LIST) {
                            item(key = "ungrouped_list_drag") {
                                DraggableTabList(
                                    tabs = ungroupedTabs,
                                    activeTabId = activeTabId,
                                    selectMode = selectMode,
                                    selectedIds = selectedIds,
                                    dragEnabled = !selectMode && ungroupedTabs.size > 1,
                                    onReorder = onReorderTabs,
                                    onTabClick = { tab ->
                                        if (selectMode) toggleSelection(tab.id) else {
                                            onSelectTab(tab.id)
                                            onDismiss()
                                        }
                                    },
                                    onTabMenu = { menuTab = it },
                                    onTabClose = { onDeleteTabWithUndo(it.id) },
                                    onTabArchive = { onArchiveTabWithUndo(it.id) }
                                )
                            }
                        } else {
                            item(key = "ungrouped_grid_drag") {
                                DraggableTabGrid(
                                    tabs = ungroupedTabs,
                                    columns = gridColumns,
                                    activeTabId = activeTabId,
                                    selectMode = selectMode,
                                    selectedIds = selectedIds,
                                    dragEnabled = !selectMode && ungroupedTabs.size > 1,
                                    onReorder = onReorderTabs,
                                    onTabClick = { tab ->
                                        if (selectMode) toggleSelection(tab.id) else {
                                            onSelectTab(tab.id)
                                            onDismiss()
                                        }
                                    },
                                    onTabMenu = { menuTab = it },
                                    onTabClose = { onDeleteTabWithUndo(it.id) },
                                    onTabArchive = { onArchiveTabWithUndo(it.id) }
                                )
                            }
                        }
                    }

                    if (modeTabs.isEmpty()) {
                        item(key = "empty_mode") {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (showingIncognito) BreezeIcons.Incognito else Icons.Rounded.Home,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = if (showingIncognito) "No incognito tabs open" else "No tabs open",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Tap + below to open a new tab.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Snackbar host positioned above bottom dock
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 84.dp, start = 16.dp, end = 16.dp)
            )

            // Bottom Dock: Either Floating Multi-Select Pill OR Dead-Center '+' Dock
            if (selectMode) {
                val allVisibleIds = modeTabs.map { it.id }
                val allSelected = allVisibleIds.isNotEmpty() && selectedIds.containsAll(allVisibleIds)
                val selectedTabs = modeTabs.filter { it.id in selectedIds }
                val anyUnpinned = selectedTabs.any { !it.pinned }

                FloatingMultiSelectPill(
                    allSelected = allSelected,
                    hasSelection = selectedIds.isNotEmpty(),
                    pinLabel = if (anyUnpinned) "Pin" else "Unpin",
                    onToggleAll = {
                        selectedIds = if (allSelected) emptySet() else allVisibleIds.toSet()
                    },
                    onPinToggle = {
                        if (selectedIds.isNotEmpty()) {
                            onSetTabsPinned(selectedIds.toList(), anyUnpinned)
                            exitSelectMode()
                        }
                    },
                    onGroup = {
                        if (selectedIds.isNotEmpty()) {
                            pendingGroupTabIds = selectedIds.toList()
                            showGroupPicker = true
                        }
                    },
                    onArchive = {
                        if (selectedIds.isNotEmpty()) {
                            onArchiveTabsBulkWithUndo(selectedIds.toList())
                            exitSelectMode()
                        }
                    },
                    onDelete = {
                        if (selectedIds.isNotEmpty()) {
                            onDeleteTabsBulkWithUndo(selectedIds.toList())
                            exitSelectMode()
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                )
            } else {
                TabManagerBottomDock(
                    archiveCount = archiveTotal,
                    isIncognito = showingIncognito,
                    onOpenArchive = { showArchiveSheet = true },
                    onNewTab = {
                        onNewTab(showingIncognito)
                        onDismiss()
                    },
                    onNewGroup = {
                        editingGroup = null
                        pendingGroupTabIds = emptyList()
                        showGroupEditor = true
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                )
            }
        }
    }

    // Dialogs & Sheets
    menuTab?.let { target ->
        val groupName = groups.firstOrNull { it.id == target.groupId }?.name
        TabActionSheet(
            tab = target,
            groupName = groupName,
            onDismiss = { menuTab = null },
            onTogglePin = { onTogglePinTab(target.id) },
            onMoveToGroup = {
                pendingGroupTabIds = listOf(target.id)
                showGroupPicker = true
            },
            onArchive = { onArchiveTabWithUndo(target.id) },
            onCloseTab = { onDeleteTabWithUndo(target.id) }
        )
    }

    menuGroup?.let { group ->
        val count = modeTabs.count { !it.pinned && it.groupId == group.id }
        GroupActionSheet(
            group = group,
            tabCount = count,
            onDismiss = { menuGroup = null },
            onEdit = {
                editingGroup = group
                pendingGroupTabIds = emptyList()
                showGroupEditor = true
            },
            onToggleCollapse = { onToggleGroupCollapsed(group.id) },
            onUngroupAll = { onUngroupAll(group.id) },
            onArchiveGroup = { onArchiveGroupWithUndo(group.id) },
            onDeleteGroup = { onDeleteGroupWithUndo(group.id) }
        )
    }

    if (showGroupPicker) {
        GroupPickerSheet(
            groups = modeGroups,
            onDismiss = { showGroupPicker = false },
            onSelectGroup = { targetGroupId ->
                if (pendingGroupTabIds.isNotEmpty()) {
                    onMoveTabsToGroup(pendingGroupTabIds, targetGroupId)
                    exitSelectMode()
                }
                pendingGroupTabIds = emptyList()
            },
            onCreateNewGroup = {
                editingGroup = null
                showGroupEditor = true
            }
        )
    }

    if (showGroupEditor) {
        GroupEditorDialog(
            existing = editingGroup,
            onDismiss = {
                showGroupEditor = false
                editingGroup = null
            },
            onConfirm = { name, colorHex ->
                val target = editingGroup
                if (target == null) {
                    onCreateGroup(name, colorHex, showingIncognito, pendingGroupTabIds)
                    exitSelectMode()
                } else {
                    onUpdateGroup(target.id, name, colorHex)
                }
                showGroupEditor = false
                editingGroup = null
                pendingGroupTabIds = emptyList()
            }
        )
    }

    if (showArchiveSheet) {
        ArchiveDrawerSheet(
            archivedGroups = archivedGroups,
            archivedTabs = archivedTabs,
            onDismiss = { showArchiveSheet = false },
            onRestoreGroup = onRestoreArchivedGroup,
            onDeleteGroup = onDeleteArchivedGroup,
            onRestoreTab = onRestoreArchivedTab,
            onDeleteTab = onDeleteArchivedTab,
            onClearAll = onClearAllArchive
        )
    }
}

@Composable
private fun ModeSegmentButton(
    label: String,
    selected: Boolean,
    isIncognito: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = if (selected) {
            if (isIncognito) MaterialTheme.colorScheme.surfaceContainerHighest
            else MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        modifier = modifier
            .height(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isIncognito) {
                Icon(
                    imageVector = BreezeIcons.Incognito,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = if (selected) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) {
                    if (isIncognito) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectionCaption(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp)
    )
}

@Composable
private fun PinnedTabChipCard(
    tab: BrowserTab,
    isActive: Boolean,
    selectMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (isActive || isSelected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        },
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectMode) {
                SelectionCircle(isSelected = isSelected)
            } else {
                SiteAvatar(title = tab.title, url = tab.url.ifBlank { "breeze" }, size = 28.dp)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tab.title.ifBlank { "Pinned" },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (tab.isHome) "Home" else UrlUtils.displayHost(tab.url),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = BreezeIcons.Pin,
                contentDescription = "Pinned",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(14.dp)
                    .clickable(onClick = onMenuClick)
            )
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.size(26.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Pinned tab options",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabGroupFolderCard(
    group: TabGroup,
    tabs: List<BrowserTab>,
    activeTabId: Long,
    viewMode: TabViewMode,
    gridColumns: Int,
    selectMode: Boolean,
    selectedIds: Set<Long>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveGroupUp: () -> Unit,
    onMoveGroupDown: () -> Unit,
    onToggleCollapse: () -> Unit,
    onGroupMenu: () -> Unit,
    onArchiveGroup: () -> Unit,
    onDeleteGroup: () -> Unit,
    onTabClick: (BrowserTab) -> Unit,
    onTabMenu: (BrowserTab) -> Unit,
    onTabClose: (BrowserTab) -> Unit,
    onTabArchive: (BrowserTab) -> Unit,
    onReorderTabInGroup: (Long, Long) -> Unit
) {
    val groupColor = Color(group.colorHex)
    var dragDeltaY by remember { mutableFloatStateOf(0f) }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> {
                    onDeleteGroup()
                    true
                }
                SwipeToDismissBoxValue.StartToEnd -> {
                    onArchiveGroup()
                    true
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !selectMode,
        enableDismissFromEndToStart = !selectMode,
        backgroundContent = {
            SwipeRevealBackground(dismissState.targetValue)
        },
        modifier = Modifier
            .offset { IntOffset(0, dragDeltaY.roundToInt()) }
            .zIndex(if (dragDeltaY != 0f) 4f else 0f)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, groupColor.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Folder Header (supports long-press drag handle to reorder entire folder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onToggleCollapse)
                        .pointerInput(group.id, canMoveUp, canMoveDown) {
                            detectDragGesturesAfterLongPress(
                                onDragEnd = {
                                    if (dragDeltaY < -70f && canMoveUp) onMoveGroupUp()
                                    else if (dragDeltaY > 70f && canMoveDown) onMoveGroupDown()
                                    dragDeltaY = 0f
                                },
                                onDragCancel = { dragDeltaY = 0f }
                            ) { change, amount ->
                                change.consume()
                                dragDeltaY += amount.y
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = BreezeIcons.DragHandle,
                        contentDescription = "Hold to drag folder",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(groupColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = groupColor.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = tabs.size.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = groupColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Icon(
                        imageVector = if (group.collapsed) {
                            Icons.Rounded.KeyboardArrowDown
                        } else {
                            Icons.Rounded.KeyboardArrowUp
                        },
                        contentDescription = if (group.collapsed) "Expand" else "Collapse",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    IconButton(
                        onClick = onGroupMenu,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Group options",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!group.collapsed) {
                    if (viewMode == TabViewMode.LIST) {
                        DraggableTabList(
                            tabs = tabs,
                            activeTabId = activeTabId,
                            selectMode = selectMode,
                            selectedIds = selectedIds,
                            dragEnabled = !selectMode && tabs.size > 1,
                            onReorder = onReorderTabInGroup,
                            onTabClick = onTabClick,
                            onTabMenu = onTabMenu,
                            onTabClose = onTabClose,
                            onTabArchive = onTabArchive
                        )
                    } else {
                        DraggableTabGrid(
                            tabs = tabs,
                            columns = gridColumns,
                            activeTabId = activeTabId,
                            selectMode = selectMode,
                            selectedIds = selectedIds,
                            dragEnabled = !selectMode && tabs.size > 1,
                            onReorder = onReorderTabInGroup,
                            onTabClick = onTabClick,
                            onTabMenu = onTabMenu,
                            onTabClose = onTabClose,
                            onTabArchive = onTabArchive,
                            spacing = 8.dp
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableTabItem(
    tab: BrowserTab,
    enabled: Boolean,
    onSwipeDelete: () -> Unit,
    onSwipeArchive: () -> Unit,
    content: @Composable () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> {
                    onSwipeDelete()
                    true
                }
                SwipeToDismissBoxValue.StartToEnd -> {
                    onSwipeArchive()
                    true
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = enabled,
        enableDismissFromEndToStart = enabled,
        backgroundContent = {
            SwipeRevealBackground(dismissState.targetValue)
        }
    ) {
        content()
    }
}

@Composable
private fun SwipeRevealBackground(target: SwipeToDismissBoxValue) {
    val bg by animateColorAsState(
        targetValue = when (target) {
            SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
            SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primaryContainer
            SwipeToDismissBoxValue.Settled -> Color.Transparent
        },
        label = "swipeBg"
    )
    Row(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (target == SwipeToDismissBoxValue.StartToEnd) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = BreezeIcons.Archive,
                    contentDescription = "Archive",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Archive",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        } else {
            Spacer(modifier = Modifier.width(1.dp))
        }
        if (target == SwipeToDismissBoxValue.EndToStart) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Delete",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DraggableTabGrid(
    tabs: List<BrowserTab>,
    columns: Int,
    activeTabId: Long,
    selectMode: Boolean,
    selectedIds: Set<Long>,
    dragEnabled: Boolean,
    onReorder: (fromId: Long, toId: Long) -> Unit,
    onTabClick: (BrowserTab) -> Unit,
    onTabMenu: (BrowserTab) -> Unit,
    onTabClose: (BrowserTab) -> Unit,
    onTabArchive: (BrowserTab) -> Unit,
    spacing: Dp = 10.dp,
    cardHeight: Dp = 172.dp
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val latestTabs by rememberUpdatedState(tabs)
    val latestOnReorder by rememberUpdatedState(onReorder)

    var draggedId by remember { mutableStateOf<Long?>(null) }
    var dragPosX by remember { mutableFloatStateOf(0f) }
    var dragPosY by remember { mutableFloatStateOf(0f) }

    val rowCount = ceil(tabs.size.toFloat() / columns.coerceAtLeast(1)).toInt().coerceAtLeast(1)
    val totalHeight = cardHeight * rowCount + spacing * (rowCount - 1).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(totalHeight)
    ) {
        val cellWidth = (maxWidth - spacing * (columns - 1)) / columns.coerceAtLeast(1)
        val cellWidthPx = with(density) { cellWidth.toPx() }
        val cardHeightPx = with(density) { cardHeight.toPx() }
        val spacingPx = with(density) { spacing.toPx() }
        val strideXPx = (cellWidthPx + spacingPx).coerceAtLeast(1f)
        val strideYPx = (cardHeightPx + spacingPx).coerceAtLeast(1f)

        tabs.forEachIndexed { idx, tab ->
            key(tab.id) {
                val isDragging = draggedId == tab.id
                val slotCol = idx % columns
                val slotRow = idx / columns
                val slotOffset = IntOffset(
                    x = (slotCol * strideXPx).roundToInt(),
                    y = (slotRow * strideYPx).roundToInt()
                )
                val animatedOffset by animateIntOffsetAsState(
                    targetValue = slotOffset,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "tabGridSlotOffset"
                )
                val scale by animateFloatAsState(
                    targetValue = if (isDragging) 1.05f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "tabGridScale"
                )

                val displayOffset = if (isDragging) {
                    IntOffset(dragPosX.roundToInt(), dragPosY.roundToInt())
                } else {
                    animatedOffset
                }

                Box(
                    modifier = Modifier
                        .width(cellWidth)
                        .height(cardHeight)
                        .offset { displayOffset }
                        .zIndex(if (isDragging) 20f else 0f)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            shadowElevation = if (isDragging) 14.dp.toPx() else 0f
                            shape = RoundedCornerShape(18.dp)
                            clip = false
                        }
                        .then(
                            if (dragEnabled) {
                                Modifier.pointerInput(tab.id, columns, strideXPx, strideYPx) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            val curIdx = latestTabs.indexOfFirst { it.id == tab.id }
                                            if (curIdx >= 0) {
                                                dragPosX = (curIdx % columns) * strideXPx
                                                dragPosY = (curIdx / columns) * strideYPx
                                                draggedId = tab.id
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                        },
                                        onDragEnd = { draggedId = null },
                                        onDragCancel = { draggedId = null },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragPosX += dragAmount.x
                                            dragPosY += dragAmount.y
                                            val list = latestTabs
                                            if (list.size > 1) {
                                                val maxRows = ceil(list.size.toFloat() / columns).toInt().coerceAtLeast(1)
                                                val centerX = dragPosX + cellWidthPx * 0.5f
                                                val centerY = dragPosY + cardHeightPx * 0.5f
                                                val hoverCol = (centerX / strideXPx).toInt().coerceIn(0, columns - 1)
                                                val hoverRow = (centerY / strideYPx).toInt().coerceIn(0, maxRows - 1)
                                                val hoverIdx = (hoverRow * columns + hoverCol).coerceIn(0, list.lastIndex)
                                                val curIdx = list.indexOfFirst { it.id == tab.id }
                                                if (curIdx >= 0 && hoverIdx != curIdx) {
                                                    latestOnReorder(tab.id, list[hoverIdx].id)
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        }
                                    )
                                }
                            } else Modifier
                        )
                ) {
                    SwipeableTabItem(
                        tab = tab,
                        enabled = !selectMode && draggedId == null,
                        onSwipeDelete = { onTabClose(tab) },
                        onSwipeArchive = { onTabArchive(tab) }
                    ) {
                        TallTabGridCard(
                            tab = tab,
                            isActive = tab.id == activeTabId,
                            selectMode = selectMode,
                            isSelected = tab.id in selectedIds,
                            onClick = { onTabClick(tab) },
                            onMenuClick = { onTabMenu(tab) },
                            onCloseClick = { onTabClose(tab) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableTabList(
    tabs: List<BrowserTab>,
    activeTabId: Long,
    selectMode: Boolean,
    selectedIds: Set<Long>,
    dragEnabled: Boolean,
    onReorder: (fromId: Long, toId: Long) -> Unit,
    onTabClick: (BrowserTab) -> Unit,
    onTabMenu: (BrowserTab) -> Unit,
    onTabClose: (BrowserTab) -> Unit,
    onTabArchive: (BrowserTab) -> Unit,
    spacing: Dp = 8.dp,
    rowHeight: Dp = 64.dp
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val latestTabs by rememberUpdatedState(tabs)
    val latestOnReorder by rememberUpdatedState(onReorder)

    var draggedId by remember { mutableStateOf<Long?>(null) }
    var dragPosY by remember { mutableFloatStateOf(0f) }

    val rowHeightPx = with(density) { rowHeight.toPx() }
    val spacingPx = with(density) { spacing.toPx() }
    val strideYPx = (rowHeightPx + spacingPx).coerceAtLeast(1f)
    val totalHeight = rowHeight * tabs.size + spacing * (tabs.size - 1).coerceAtLeast(0)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(totalHeight)
    ) {
        tabs.forEachIndexed { idx, tab ->
            key(tab.id) {
                val isDragging = draggedId == tab.id
                val slotOffset = IntOffset(0, (idx * strideYPx).roundToInt())
                val animatedOffset by animateIntOffsetAsState(
                    targetValue = slotOffset,
                    animationSpec = spring(
                        dampingRatio = 0.8f,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "tabListSlotOffset"
                )
                val scale by animateFloatAsState(
                    targetValue = if (isDragging) 1.03f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "tabListScale"
                )

                val displayOffset = if (isDragging) {
                    IntOffset(0, dragPosY.roundToInt())
                } else {
                    animatedOffset
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .offset { displayOffset }
                        .zIndex(if (isDragging) 20f else 0f)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            shadowElevation = if (isDragging) 12.dp.toPx() else 0f
                        }
                        .then(
                            if (dragEnabled) {
                                Modifier.pointerInput(tab.id, strideYPx) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            val curIdx = latestTabs.indexOfFirst { it.id == tab.id }
                                            if (curIdx >= 0) {
                                                dragPosY = curIdx * strideYPx
                                                draggedId = tab.id
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                        },
                                        onDragEnd = { draggedId = null },
                                        onDragCancel = { draggedId = null },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragPosY += dragAmount.y
                                            val list = latestTabs
                                            if (list.size > 1) {
                                                val centerY = dragPosY + rowHeightPx * 0.5f
                                                val hoverIdx = (centerY / strideYPx).toInt().coerceIn(0, list.lastIndex)
                                                val curIdx = list.indexOfFirst { it.id == tab.id }
                                                if (curIdx >= 0 && hoverIdx != curIdx) {
                                                    latestOnReorder(tab.id, list[hoverIdx].id)
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        }
                                    )
                                }
                            } else Modifier
                        )
                ) {
                    SwipeableTabItem(
                        tab = tab,
                        enabled = !selectMode && draggedId == null,
                        onSwipeDelete = { onTabClose(tab) },
                        onSwipeArchive = { onTabArchive(tab) }
                    ) {
                        TabListRowCard(
                            tab = tab,
                            isActive = tab.id == activeTabId,
                            selectMode = selectMode,
                            isSelected = tab.id in selectedIds,
                            onClick = { onTabClick(tab) },
                            onMenuClick = { onTabMenu(tab) },
                            onCloseClick = { onTabClose(tab) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tall Chrome-style tab card for Grid view.
 */
@Composable
private fun TallTabGridCard(
    tab: BrowserTab,
    isActive: Boolean,
    selectMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    onCloseClick: () -> Unit
) {
    val hostLabel = when {
        tab.isHome && tab.isIncognito -> "breeze://incognito"
        tab.isHome -> "breeze://home"
        else -> UrlUtils.displayHost(tab.url)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = if (isActive || isSelected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(172.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Card top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectMode) {
                    SelectionCircle(isSelected = isSelected)
                } else if (tab.isIncognito) {
                    Icon(
                        imageVector = BreezeIcons.Incognito,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    SiteAvatar(
                        title = tab.title,
                        url = tab.url.ifBlank { "breeze" },
                        size = 18.dp
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tab.title.ifBlank { if (tab.isIncognito) "Incognito" else "New tab" },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!selectMode) {
                    IconButton(
                        onClick = onCloseClick,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close tab",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Tall preview body
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(10.dp)
            ) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SiteAvatar(
                        title = tab.title,
                        url = tab.url.ifBlank { "breeze" },
                        size = 40.dp,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Text(
                        text = hostLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!selectMode) {
                    IconButton(
                        onClick = onMenuClick,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(26.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Tab options",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabListRowCard(
    tab: BrowserTab,
    isActive: Boolean,
    selectMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    onCloseClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (isActive || isSelected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectMode) {
                SelectionCircle(isSelected = isSelected)
            } else if (tab.isIncognito) {
                Icon(
                    imageVector = BreezeIcons.Incognito,
                    contentDescription = "Incognito",
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            } else {
                SiteAvatar(
                    title = tab.title,
                    url = tab.url.ifBlank { "breeze" },
                    size = 34.dp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tab.title.ifBlank { if (tab.isIncognito) "Incognito" else "New tab" },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (tab.isHome) {
                        if (tab.isIncognito) "breeze://incognito" else "breeze://home"
                    } else {
                        UrlUtils.displayHost(tab.url)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!selectMode) {
                IconButton(
                    onClick = onMenuClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Tab options",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onCloseClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close tab",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionCircle(isSelected: Boolean) {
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

/**
 * Bottom dock with dead-center '+' FAB.
 */
@Composable
private fun TabManagerBottomDock(
    archiveCount: Int,
    isIncognito: Boolean,
    onOpenArchive: () -> Unit,
    onNewTab: () -> Unit,
    onNewGroup: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Left: Archive drawer trigger
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .height(42.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenArchive)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = BreezeIcons.Archive,
                        contentDescription = "Open archive",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (archiveCount > 0) "Archive ($archiveCount)" else "Archive",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Dead-center '+' New Tab button
            FloatingActionButton(
                onClick = onNewTab,
                shape = CircleShape,
                containerColor = if (isIncognito) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.primary
                },
                contentColor = if (isIncognito) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onPrimary
                },
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(54.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = if (isIncognito) "New incognito tab" else "New tab",
                    modifier = Modifier.size(28.dp)
                )
            }

            // Right: New Group trigger
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(42.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onNewGroup)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = BreezeIcons.Folder,
                        contentDescription = "New group",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Group",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

/**
 * Floating bottom multi-select action pill:
 * All/None | Pin/Unpin | Group | Archive | Delete
 */
@Composable
private fun FloatingMultiSelectPill(
    allSelected: Boolean,
    hasSelection: Boolean,
    pinLabel: String,
    onToggleAll: () -> Unit,
    onPinToggle: () -> Unit,
    onGroup: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PillActionItem(
                icon = BreezeIcons.Checklist,
                label = if (allSelected) "None" else "All",
                enabled = true,
                onClick = onToggleAll
            )
            PillActionItem(
                icon = BreezeIcons.Pin,
                label = pinLabel,
                enabled = hasSelection,
                onClick = onPinToggle
            )
            PillActionItem(
                icon = BreezeIcons.Folder,
                label = "Group",
                enabled = hasSelection,
                onClick = onGroup
            )
            PillActionItem(
                icon = BreezeIcons.Archive,
                label = "Archive",
                enabled = hasSelection,
                onClick = onArchive
            )
            PillActionItem(
                icon = Icons.Rounded.Delete,
                label = "Delete",
                enabled = hasSelection,
                isDestructive = true,
                onClick = onDelete
            )
        }
    }
}

@Composable
private fun PillActionItem(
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
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
            color = tint,
            maxLines = 1
        )
    }
}
