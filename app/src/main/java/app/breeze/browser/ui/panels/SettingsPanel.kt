package app.breeze.browser.ui.panels

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.breeze.browser.R
import app.breeze.browser.data.BackupCategory
import app.breeze.browser.data.BlockedElementRule
import app.breeze.browser.data.BrowserProfile
import app.breeze.browser.data.BrowserShortcutAction
import app.breeze.browser.data.ContextMenuOption
import app.breeze.browser.data.CustomizationSubSection
import app.breeze.browser.data.DownloadSettingsState
import app.breeze.browser.data.DuplicatePolicy
import app.breeze.browser.data.ExtraSettingsState
import app.breeze.browser.data.FavoriteIconStyle
import app.breeze.browser.data.GrabberSortOrder
import app.breeze.browser.data.HomeCustomizationState
import app.breeze.browser.data.HomeShortcutId
import app.breeze.browser.data.MaterialColorPalette
import app.breeze.browser.data.SavedCredential
import app.breeze.browser.data.SearchBarDisplayMode
import app.breeze.browser.data.SearchEngine
import app.breeze.browser.data.SettingsSection
import app.breeze.browser.data.SideWindowCustomizationState
import app.breeze.browser.data.SideWindowOption
import app.breeze.browser.data.SideWindowShortcutId
import app.breeze.browser.data.SideWindowShortcutLayout
import app.breeze.browser.data.SiteConfig
import app.breeze.browser.data.TabSwitcherStyle
import app.breeze.browser.ui.components.ProfileAuthHelper
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import app.breeze.browser.data.TOOLBAR_LONG_PRESS_OPTIONS
import app.breeze.browser.data.TRANSLATE_LANGUAGES
import app.breeze.browser.data.ThemeMode
import app.breeze.browser.data.TileLayoutStyle
import app.breeze.browser.data.ToolbarCustomizationState
import app.breeze.browser.data.ToolbarStyle
import app.breeze.browser.data.UserAgentMode
import app.breeze.browser.data.UserScriptEntry
import app.breeze.browser.data.defaultKeyboardShortcuts
import app.breeze.browser.ui.components.AnalogClockTimeDialog
import app.breeze.browser.ui.components.BreezeIcons
import app.breeze.browser.browser.ProfileWebViewManager
import app.breeze.browser.ui.components.ProfileAvatarBadge
import app.breeze.browser.ui.components.SearchEngineIcon
import app.breeze.browser.ui.components.formatTime12h

/**
 * Exact 14-item Settings structure with a bottom floating pill-style search bar
 * (with round search icon button) and direct deep-linking to Downloads / Grabber / Customizations.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPanel(
    initialSection: SettingsSection? = null,
    initialCustomizationSub: CustomizationSubSection? = null,
    scrollToGrabber: Boolean = false,
    scrollToVideoPlayer: Boolean = false,
    profiles: List<BrowserProfile>,
    activeProfile: BrowserProfile,
    toolbarStyle: ToolbarStyle,
    searchEngine: SearchEngine,
    themeMode: ThemeMode,
    useDynamicColor: Boolean,
    colorPalette: MaterialColorPalette,
    forceDarkWeb: Boolean,
    textZoomPercent: Int,
    globalDesktopMode: Boolean,
    httpsOnlyMode: Boolean,
    globalJsEnabled: Boolean,
    adBlockEnabled: Boolean,
    blockedAdsCount: Long,
    customFilterDomains: List<String>,
    currentSiteHost: String,
    currentSiteConfig: SiteConfig?,
    elementRules: List<BlockedElementRule>,
    downloadSettings: DownloadSettingsState,
    extraSettings: ExtraSettingsState,
    homeCustomization: HomeCustomizationState = HomeCustomizationState(),
    hiddenContextOptions: Set<ContextMenuOption> = emptySet(),
    sideWindowCustomization: SideWindowCustomizationState = SideWindowCustomizationState(),
    toolbarCustomization: ToolbarCustomizationState = ToolbarCustomizationState(),
    tabSwitcherStyle: TabSwitcherStyle = TabSwitcherStyle.CLASSIC,
    credentials: List<SavedCredential>,
    userScripts: List<UserScriptEntry>,
    isMeteredNetwork: Boolean = false,
    onExportBackupJson: (Set<BackupCategory>, (String) -> Unit) -> Unit,
    onInspectBackupCategories: (String) -> Set<BackupCategory>?,
    onImportBackupJson: (String, Set<BackupCategory>) -> Boolean,
    onSelectProfile: (BrowserProfile) -> Unit,
    onCreateProfile: () -> Unit,
    onEditProfile: (BrowserProfile) -> Unit,
    onToggleProfileLock: (BrowserProfile, Boolean) -> Unit,
    onDeleteProfile: (BrowserProfile) -> Unit,
    onSelectToolbarStyle: (ToolbarStyle) -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onSelectColorPalette: (MaterialColorPalette) -> Unit,
    onToggleForceDarkWeb: (Boolean) -> Unit,
    onOpenTextSize: () -> Unit,
    onToggleGlobalDesktopMode: (Boolean) -> Unit,
    onOpenSavedPages: () -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onToggleGlobalJs: (Boolean) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onAddCustomFilter: (String) -> Unit,
    onRemoveCustomFilter: (String) -> Unit,
    onSetSiteJs: (String, Boolean) -> Unit,
    onSetSiteAdBlock: (String, Boolean) -> Unit,
    onOpenElementPicker: () -> Unit,
    onAddElementRule: (host: String, selector: String) -> Unit = { _, _ -> },
    onRemoveElementRule: (String) -> Unit,
    onUpdateDownloadSettings: (DownloadSettingsState) -> Unit,
    onUpdateExtraSettings: (ExtraSettingsState) -> Unit,
    onUpdateHomeCustomization: (HomeCustomizationState) -> Unit = {},
    onUpdateHiddenContextOptions: (Set<ContextMenuOption>) -> Unit = {},
    onUpdateSideWindowCustomization: (SideWindowCustomizationState) -> Unit = {},
    onUpdateToolbarCustomization: (ToolbarCustomizationState) -> Unit = {},
    onSelectTabSwitcherStyle: (TabSwitcherStyle) -> Unit = {},
    onAddCredential: (host: String, username: String, password: String) -> Unit,
    onUpdateCredential: (id: String, host: String, username: String, password: String) -> Unit = { _, _, _, _ -> },
    onDeleteCredential: (String) -> Unit,
    onAddUserScript: (name: String, pattern: String, code: String) -> Unit,
    onToggleUserScript: (String) -> Unit,
    onDeleteUserScript: (String) -> Unit,
    onClearBrowsingData: () -> Unit,
    onOpenAbout: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }
    var searchQuery by remember { mutableStateOf("") }

    val listSections = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        SettingsSection.entries.filter { sec ->
            q.isEmpty() ||
                sec.title.lowercase().contains(q) ||
                sec.subtitle.lowercase().contains(q)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isDualPane = maxWidth >= 600.dp

        if (isDualPane) {
            val selectedSection = (activeSection?.takeIf { it != SettingsSection.ABOUT })
                ?: initialSection?.takeIf { it != SettingsSection.ABOUT }
                ?: SettingsSection.PROFILES

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                // Left pane: Main Settings list + docked search bar
                Scaffold(
                    modifier = Modifier
                        .weight(0.38f)
                        .widthIn(min = 250.dp, max = 360.dp)
                        .fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = "Settings",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            },
                            navigationIcon = {
                                IconButton(onClick = onBack) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back"
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                ) { leftPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = leftPadding.calculateTopPadding())
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        listSections.forEachIndexed { idx, section ->
                                            val isSelected = section == selectedSection
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(
                                                        if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                                        else Color.Transparent
                                                    )
                                                    .clickable {
                                                        if (section == SettingsSection.ABOUT) {
                                                            onOpenAbout()
                                                        } else {
                                                            activeSection = section
                                                        }
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (section == SettingsSection.PROFILES) {
                                                    ProfileAvatarBadge(
                                                        profile = activeProfile,
                                                        size = 34.dp,
                                                        showLockBadge = true
                                                    )
                                                } else {
                                                    SectionIconBadge(section)
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = section.title,
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                                        ),
                                                        color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                                                        else MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = if (section == SettingsSection.PROFILES) {
                                                            "${activeProfile.label} · ${section.subtitle}"
                                                        } else {
                                                            section.subtitle
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (isSelected) {
                                                            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            if (idx < listSections.lastIndex && !isSelected) {
                                                HorizontalDivider(
                                                    thickness = 0.5.dp,
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                                    modifier = Modifier.padding(start = 60.dp, end = 14.dp)
                                                )
                                            }
                                        }
                                        if (listSections.isEmpty()) {
                                            Text(
                                                text = "No matching settings for \"$searchQuery\".",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Docked search bar inside left pane so list rows are never occluded
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .height(46.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 14.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { inner ->
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "Search settings...",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 14.sp
                                            )
                                        }
                                        inner()
                                    }
                                )
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear search",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Search settings",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp)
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

                // Right pane: Inner settings for the selected option
                Box(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight()
                ) {
                    SettingsSubScreen(
                        section = selectedSection,
                        initialCustomizationSub = if (selectedSection == SettingsSection.CUSTOMIZATION) initialCustomizationSub else null,
                        showBackButton = false,
                        scrollToGrabber = scrollToGrabber && selectedSection == SettingsSection.DOWNLOADS,
                        scrollToVideoPlayer = scrollToVideoPlayer && selectedSection == SettingsSection.GENERAL,
                        profiles = profiles,
                        activeProfile = activeProfile,
                        toolbarStyle = toolbarStyle,
                        searchEngine = searchEngine,
                        themeMode = themeMode,
                        useDynamicColor = useDynamicColor,
                        colorPalette = colorPalette,
                        forceDarkWeb = forceDarkWeb,
                        textZoomPercent = textZoomPercent,
                        globalDesktopMode = globalDesktopMode,
                        httpsOnlyMode = httpsOnlyMode,
                        globalJsEnabled = globalJsEnabled,
                        adBlockEnabled = adBlockEnabled,
                        blockedAdsCount = blockedAdsCount,
                        customFilterDomains = customFilterDomains,
                        currentSiteHost = currentSiteHost,
                        currentSiteConfig = currentSiteConfig,
                        elementRules = elementRules,
                        downloadSettings = downloadSettings,
                        extraSettings = extraSettings,
                        homeCustomization = homeCustomization,
                        hiddenContextOptions = hiddenContextOptions,
                        sideWindowCustomization = sideWindowCustomization,
                        toolbarCustomization = toolbarCustomization,
                        tabSwitcherStyle = tabSwitcherStyle,
                        credentials = credentials,
                        userScripts = userScripts,
                        isMeteredNetwork = isMeteredNetwork,
                        onExportBackupJson = onExportBackupJson,
                        onInspectBackupCategories = onInspectBackupCategories,
                        onImportBackupJson = onImportBackupJson,
                        onSelectProfile = onSelectProfile,
                        onCreateProfile = onCreateProfile,
                        onEditProfile = onEditProfile,
                        onToggleProfileLock = onToggleProfileLock,
                        onDeleteProfile = onDeleteProfile,
                        onSelectToolbarStyle = onSelectToolbarStyle,
                        onSelectSearchEngine = onSelectSearchEngine,
                        onSelectThemeMode = onSelectThemeMode,
                        onToggleDynamicColor = onToggleDynamicColor,
                        onSelectColorPalette = onSelectColorPalette,
                        onToggleForceDarkWeb = onToggleForceDarkWeb,
                        onOpenTextSize = onOpenTextSize,
                        onToggleGlobalDesktopMode = onToggleGlobalDesktopMode,
                        onOpenSavedPages = onOpenSavedPages,
                        onToggleHttpsOnly = onToggleHttpsOnly,
                        onToggleGlobalJs = onToggleGlobalJs,
                        onToggleAdBlock = onToggleAdBlock,
                        onAddCustomFilter = onAddCustomFilter,
                        onRemoveCustomFilter = onRemoveCustomFilter,
                        onSetSiteJs = onSetSiteJs,
                        onSetSiteAdBlock = onSetSiteAdBlock,
                        onOpenElementPicker = onOpenElementPicker,
                        onAddElementRule = onAddElementRule,
                        onRemoveElementRule = onRemoveElementRule,
                        onUpdateDownloadSettings = onUpdateDownloadSettings,
                        onUpdateExtraSettings = onUpdateExtraSettings,
                        onUpdateHomeCustomization = onUpdateHomeCustomization,
                        onUpdateHiddenContextOptions = onUpdateHiddenContextOptions,
                        onUpdateSideWindowCustomization = onUpdateSideWindowCustomization,
                        onUpdateToolbarCustomization = onUpdateToolbarCustomization,
                        onSelectTabSwitcherStyle = onSelectTabSwitcherStyle,
                        onAddCredential = onAddCredential,
                        onUpdateCredential = onUpdateCredential,
                        onDeleteCredential = onDeleteCredential,
                        onAddUserScript = onAddUserScript,
                        onToggleUserScript = onToggleUserScript,
                        onDeleteUserScript = onDeleteUserScript,
                        onClearBrowsingData = onClearBrowsingData,
                        onBack = onBack
                    )
                }
            }
            return@BoxWithConstraints
        }

        BackHandler(enabled = activeSection != null) {
            activeSection = null
        }

        if (activeSection != null) {
            SettingsSubScreen(
                section = activeSection!!,
                initialCustomizationSub = if (activeSection == SettingsSection.CUSTOMIZATION) initialCustomizationSub else null,
                showBackButton = true,
                scrollToGrabber = scrollToGrabber && activeSection == SettingsSection.DOWNLOADS,
                scrollToVideoPlayer = scrollToVideoPlayer && activeSection == SettingsSection.GENERAL,
                profiles = profiles,
                activeProfile = activeProfile,
                toolbarStyle = toolbarStyle,
                searchEngine = searchEngine,
                themeMode = themeMode,
                useDynamicColor = useDynamicColor,
                colorPalette = colorPalette,
                forceDarkWeb = forceDarkWeb,
                textZoomPercent = textZoomPercent,
                globalDesktopMode = globalDesktopMode,
                httpsOnlyMode = httpsOnlyMode,
                globalJsEnabled = globalJsEnabled,
                adBlockEnabled = adBlockEnabled,
                blockedAdsCount = blockedAdsCount,
                customFilterDomains = customFilterDomains,
                currentSiteHost = currentSiteHost,
                currentSiteConfig = currentSiteConfig,
                elementRules = elementRules,
                downloadSettings = downloadSettings,
                extraSettings = extraSettings,
                homeCustomization = homeCustomization,
                hiddenContextOptions = hiddenContextOptions,
                sideWindowCustomization = sideWindowCustomization,
                toolbarCustomization = toolbarCustomization,
                tabSwitcherStyle = tabSwitcherStyle,
                credentials = credentials,
                userScripts = userScripts,
                isMeteredNetwork = isMeteredNetwork,
                onExportBackupJson = onExportBackupJson,
                onInspectBackupCategories = onInspectBackupCategories,
                onImportBackupJson = onImportBackupJson,
                onSelectProfile = onSelectProfile,
                onCreateProfile = onCreateProfile,
                onEditProfile = onEditProfile,
                onToggleProfileLock = onToggleProfileLock,
                onDeleteProfile = onDeleteProfile,
                onSelectToolbarStyle = onSelectToolbarStyle,
                onSelectSearchEngine = onSelectSearchEngine,
                onSelectThemeMode = onSelectThemeMode,
                onToggleDynamicColor = onToggleDynamicColor,
                onSelectColorPalette = onSelectColorPalette,
                onToggleForceDarkWeb = onToggleForceDarkWeb,
                onOpenTextSize = onOpenTextSize,
                onToggleGlobalDesktopMode = onToggleGlobalDesktopMode,
                onOpenSavedPages = onOpenSavedPages,
                onToggleHttpsOnly = onToggleHttpsOnly,
                onToggleGlobalJs = onToggleGlobalJs,
                onToggleAdBlock = onToggleAdBlock,
                onAddCustomFilter = onAddCustomFilter,
                onRemoveCustomFilter = onRemoveCustomFilter,
                onSetSiteJs = onSetSiteJs,
                onSetSiteAdBlock = onSetSiteAdBlock,
                onOpenElementPicker = onOpenElementPicker,
                onAddElementRule = onAddElementRule,
                onRemoveElementRule = onRemoveElementRule,
                onUpdateDownloadSettings = onUpdateDownloadSettings,
                onUpdateExtraSettings = onUpdateExtraSettings,
                onUpdateHomeCustomization = onUpdateHomeCustomization,
                onUpdateHiddenContextOptions = onUpdateHiddenContextOptions,
                onUpdateSideWindowCustomization = onUpdateSideWindowCustomization,
                onUpdateToolbarCustomization = onUpdateToolbarCustomization,
                onSelectTabSwitcherStyle = onSelectTabSwitcherStyle,
                onAddCredential = onAddCredential,
                onUpdateCredential = onUpdateCredential,
                onDeleteCredential = onDeleteCredential,
                onAddUserScript = onAddUserScript,
                onToggleUserScript = onToggleUserScript,
                onDeleteUserScript = onDeleteUserScript,
                onClearBrowsingData = onClearBrowsingData,
                onBack = {
                    if (initialSection != null) onBack() else activeSection = null
                }
            )
            return@BoxWithConstraints
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Search settings",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Grouped settings list starting with Profiles -> General -> ...
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            listSections.forEachIndexed { idx, section ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (section == SettingsSection.ABOUT) {
                                                onOpenAbout()
                                            } else {
                                                activeSection = section
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (section == SettingsSection.PROFILES) {
                                        ProfileAvatarBadge(
                                            profile = activeProfile,
                                            size = 36.dp,
                                            showLockBadge = true
                                        )
                                    } else {
                                        SectionIconBadge(section)
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = section.title,
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                                        )
                                        Text(
                                            text = if (section == SettingsSection.PROFILES) {
                                                "${activeProfile.label} · ${section.subtitle}"
                                            } else {
                                                section.subtitle
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (idx < listSections.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.padding(start = 66.dp, end = 16.dp)
                                    )
                                }
                            }
                            if (listSections.isEmpty()) {
                                Text(
                                    text = "No matching settings for \"$searchQuery\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Bottom floating pill search bar with round search icon
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .height(52.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 18.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search settings...",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 15.sp
                                )
                            }
                            inner()
                        }
                    )
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search settings",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun SectionIconBadge(section: SettingsSection) {
    val color = when (section) {
        SettingsSection.GENERAL -> Color(0xFF60A5FA)
        SettingsSection.SEARCH -> Color(0xFF38BDF8)
        SettingsSection.CUSTOMIZATION -> Color(0xFFC084FC)
        SettingsSection.AD_BLOCKING -> Color(0xFFEF4444)
        SettingsSection.PASSWORDS -> Color(0xFFF59E0B)
        SettingsSection.DOWNLOADS -> Color(0xFF22C55E)
        SettingsSection.PRIVACY -> Color(0xFF14B8A6)
        SettingsSection.BACKUP -> Color(0xFF6366F1)
        SettingsSection.DATA_SAVER -> Color(0xFF10B981)
        SettingsSection.GESTURES -> Color(0xFFF472B6)
        SettingsSection.ADVANCED -> Color(0xFFFB923C)
        else -> Color(0xFF94A3B8)
    }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        when (section) {
            SettingsSection.GENERAL -> Icon(Icons.Rounded.Settings, null, tint = color, modifier = Modifier.size(19.dp))
            SettingsSection.SEARCH -> Icon(Icons.Rounded.Search, null, tint = color, modifier = Modifier.size(19.dp))
            SettingsSection.CUSTOMIZATION -> Icon(BreezeIcons.Palette, null, tint = color, modifier = Modifier.size(19.dp))
            SettingsSection.AD_BLOCKING -> Icon(BreezeIcons.Block, null, tint = color, modifier = Modifier.size(19.dp))
            SettingsSection.PASSWORDS -> Icon(Icons.Rounded.Lock, null, tint = color, modifier = Modifier.size(19.dp))
            SettingsSection.DOWNLOADS -> Icon(painterResource(R.drawable.ic_download), null, tint = color, modifier = Modifier.size(19.dp))
            SettingsSection.PRIVACY -> Icon(BreezeIcons.Shield, null, tint = color, modifier = Modifier.size(19.dp))
            SettingsSection.BACKUP -> Icon(BreezeIcons.Archive, null, tint = color, modifier = Modifier.size(19.dp))
            SettingsSection.DATA_SAVER -> Icon(BreezeIcons.TextSize, null, tint = color, modifier = Modifier.size(19.dp))
            SettingsSection.GESTURES -> Icon(BreezeIcons.DragHandle, null, tint = color, modifier = Modifier.size(19.dp))
            SettingsSection.ADVANCED -> Icon(BreezeIcons.Code, null, tint = color, modifier = Modifier.size(19.dp))
            else -> Icon(Icons.Rounded.Info, null, tint = color, modifier = Modifier.size(19.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun SettingsSubScreen(
    section: SettingsSection,
    initialCustomizationSub: CustomizationSubSection? = null,
    showBackButton: Boolean = true,
    scrollToGrabber: Boolean,
    scrollToVideoPlayer: Boolean,
    profiles: List<BrowserProfile>,
    activeProfile: BrowserProfile,
    toolbarStyle: ToolbarStyle,
    searchEngine: SearchEngine,
    themeMode: ThemeMode,
    useDynamicColor: Boolean,
    colorPalette: MaterialColorPalette,
    forceDarkWeb: Boolean,
    textZoomPercent: Int,
    globalDesktopMode: Boolean,
    httpsOnlyMode: Boolean,
    globalJsEnabled: Boolean,
    adBlockEnabled: Boolean,
    blockedAdsCount: Long,
    customFilterDomains: List<String>,
    currentSiteHost: String,
    currentSiteConfig: SiteConfig?,
    elementRules: List<BlockedElementRule>,
    downloadSettings: DownloadSettingsState,
    extraSettings: ExtraSettingsState,
    homeCustomization: HomeCustomizationState,
    hiddenContextOptions: Set<ContextMenuOption>,
    sideWindowCustomization: SideWindowCustomizationState,
    toolbarCustomization: ToolbarCustomizationState,
    tabSwitcherStyle: TabSwitcherStyle,
    credentials: List<SavedCredential>,
    userScripts: List<UserScriptEntry>,
    isMeteredNetwork: Boolean,
    onExportBackupJson: (Set<BackupCategory>, (String) -> Unit) -> Unit,
    onInspectBackupCategories: (String) -> Set<BackupCategory>?,
    onImportBackupJson: (String, Set<BackupCategory>) -> Boolean,
    onSelectProfile: (BrowserProfile) -> Unit,
    onCreateProfile: () -> Unit,
    onEditProfile: (BrowserProfile) -> Unit,
    onToggleProfileLock: (BrowserProfile, Boolean) -> Unit,
    onDeleteProfile: (BrowserProfile) -> Unit,
    onSelectToolbarStyle: (ToolbarStyle) -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onSelectColorPalette: (MaterialColorPalette) -> Unit,
    onToggleForceDarkWeb: (Boolean) -> Unit,
    onOpenTextSize: () -> Unit,
    onToggleGlobalDesktopMode: (Boolean) -> Unit,
    onOpenSavedPages: () -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onToggleGlobalJs: (Boolean) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onAddCustomFilter: (String) -> Unit,
    onRemoveCustomFilter: (String) -> Unit,
    onSetSiteJs: (String, Boolean) -> Unit,
    onSetSiteAdBlock: (String, Boolean) -> Unit,
    onOpenElementPicker: () -> Unit,
    onAddElementRule: (String, String) -> Unit,
    onRemoveElementRule: (String) -> Unit,
    onUpdateDownloadSettings: (DownloadSettingsState) -> Unit,
    onUpdateExtraSettings: (ExtraSettingsState) -> Unit,
    onUpdateHomeCustomization: (HomeCustomizationState) -> Unit,
    onUpdateHiddenContextOptions: (Set<ContextMenuOption>) -> Unit,
    onUpdateSideWindowCustomization: (SideWindowCustomizationState) -> Unit,
    onUpdateToolbarCustomization: (ToolbarCustomizationState) -> Unit,
    onSelectTabSwitcherStyle: (TabSwitcherStyle) -> Unit,
    onAddCredential: (String, String, String) -> Unit,
    onUpdateCredential: (String, String, String, String) -> Unit,
    onDeleteCredential: (String) -> Unit,
    onAddUserScript: (String, String, String) -> Unit,
    onToggleUserScript: (String) -> Unit,
    onDeleteUserScript: (String) -> Unit,
    onClearBrowsingData: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val listState = rememberLazyListState()

    var activeCustomSub by remember(initialCustomizationSub, section) {
        mutableStateOf(if (section == SettingsSection.CUSTOMIZATION) initialCustomizationSub else null)
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            } catch (_: Exception) {
                // Persist permission best-effort across providers.
            }
            val display = formatTreeUriDisplay(uri)
            onUpdateDownloadSettings(
                downloadSettings.copy(
                    downloadPath = display,
                    downloadTreeUri = uri.toString()
                )
            )
        }
    }

    BackHandler(enabled = activeCustomSub != null) {
        activeCustomSub = null
    }

    var showAddFilterDialog by remember { mutableStateOf(false) }
    var showAddElementDialog by remember { mutableStateOf(false) }
    var showScheduleClock by remember { mutableStateOf(false) }
    var showAddCredDialog by remember { mutableStateOf(false) }
    var editingCred by remember { mutableStateOf<SavedCredential?>(null) }
    var passwordsUnlocked by remember(section) { mutableStateOf(false) }
    var passwordUnlockError by remember(section) { mutableStateOf<String?>(null) }
    var revealedCredIds by remember(section) { mutableStateOf<Set<String>>(emptySet()) }
    var showAddScriptDialog by remember { mutableStateOf(false) }
    var showCustomEngineDialog by remember { mutableStateOf(false) }
    var showToolbarActionDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<BrowserShortcutAction?>(null) }
    var backupText by remember { mutableStateOf("") }
    var showBackupDialog by remember { mutableStateOf(false) }
    var backupDialogIsExport by remember { mutableStateOf(true) }
    var backupSelectedCategories by remember { mutableStateOf(BackupCategory.entries.toSet()) }
    var backupAvailableCategories by remember { mutableStateOf(BackupCategory.entries.toSet()) }
    var pendingExportJson by remember { mutableStateOf("") }
    var showPasteBackupDialog by remember { mutableStateOf(false) }
    var backupStatus by remember { mutableStateOf("") }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null && pendingExportJson.isNotBlank()) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(pendingExportJson.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Backup saved successfully", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(context, "Could not save backup file", Toast.LENGTH_SHORT).show()
            }
        }
        pendingExportJson = ""
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val found = onInspectBackupCategories(raw)
                if (found == null) {
                    Toast.makeText(context, "Invalid backup file format", Toast.LENGTH_SHORT).show()
                } else {
                    backupText = raw
                    backupAvailableCategories = if (found.isEmpty()) BackupCategory.entries.toSet() else found
                    backupSelectedCategories = backupAvailableCategories
                    backupDialogIsExport = false
                    backupStatus = "Select what to import from the backup file"
                    showBackupDialog = true
                }
            } catch (_: Exception) {
                Toast.makeText(context, "Could not read backup file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val legacyCredAuth = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            passwordsUnlocked = true
            passwordUnlockError = null
        }
    }

    LaunchedEffect(scrollToGrabber, scrollToVideoPlayer) {
        if (scrollToGrabber) {
            listState.animateScrollToItem(4)
        } else if (scrollToVideoPlayer) {
            listState.animateScrollToItem(3)
        }
    }

    val topTitle = if (section == SettingsSection.CUSTOMIZATION && activeCustomSub != null) {
        activeCustomSub!!.title
    } else {
        section.title
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(topTitle) },
                navigationIcon = {
                    val shouldShowBack = showBackButton ||
                        (section == SettingsSection.CUSTOMIZATION && activeCustomSub != null)
                    if (shouldShowBack) {
                        IconButton(onClick = {
                            if (section == SettingsSection.CUSTOMIZATION && activeCustomSub != null) {
                                if (initialCustomizationSub != null && showBackButton) onBack() else activeCustomSub = null
                            } else {
                                onBack()
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            when (section) {
                SettingsSection.PROFILES -> {
                    item {
                        val multiSupported = remember { ProfileWebViewManager.isMultiProfileSupported() }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ProfileAvatarBadge(profile = activeProfile, size = 48.dp, showLockBadge = true)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Active: ${activeProfile.label}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = if (multiSupported) {
                                            "Full multi-account isolation active. Each profile keeps separate logins, cookies, tabs, site settings, permissions & wallpaper."
                                        } else {
                                            "Profile isolation active with separate tabs, cookies, logins, settings & wallpaper."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    item {
                        SettingsGroup("Active Profile Controls") {
                            SettingsSwitchRow(
                                title = "Lock ${activeProfile.label} profile",
                                subtitle = "Ask for phone PIN or fingerprint when switching to this profile",
                                checked = activeProfile.isLocked,
                                onCheckedChange = { locked -> onToggleProfileLock(activeProfile, locked) },
                                showDivider = true
                            )
                            SettingsOptionRow(
                                title = "Edit DP, avatar & wallpaper",
                                subtitle = "Choose from 10 default avatars, custom photo, or home background",
                                selected = false,
                                showDivider = false,
                                onClick = { onEditProfile(activeProfile) }
                            )
                        }
                    }

                    item {
                        SettingsGroup("All Profiles (${profiles.size})") {
                            profiles.forEachIndexed { i, p ->
                                val isSelected = p.id == activeProfile.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectProfile(p) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    ProfileAvatarBadge(profile = p, size = 40.dp, showLockBadge = true)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = p.label,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (p.isLocked) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Lock,
                                                    contentDescription = "Locked",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = p.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Active",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(onClick = { onEditProfile(p) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit ${p.label}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                if (i < profiles.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.padding(start = 68.dp, end = 16.dp)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        androidx.compose.material3.Button(
                            onClick = onCreateProfile,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Create new profile")
                        }
                    }
                }

                SettingsSection.GENERAL -> {
                    item {
                        SettingsGroup("Translate Page") {
                            SettingsSwitchRow(
                                title = "Full page translation",
                                subtitle = "Translate full webpages via side menu",
                                checked = extraSettings.fullPageTranslateEnabled,
                                onCheckedChange = {
                                    onUpdateExtraSettings(extraSettings.copy(fullPageTranslateEnabled = it))
                                },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Selected text translation window",
                                subtitle = "Translate highlighted text in a compact pop-up",
                                checked = extraSettings.selectedTextTranslateEnabled,
                                onCheckedChange = {
                                    onUpdateExtraSettings(extraSettings.copy(selectedTextTranslateEnabled = it))
                                },
                                showDivider = true
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val currentLangName = TRANSLATE_LANGUAGES.firstOrNull { it.first == extraSettings.translateTargetLang }?.second
                                    ?: extraSettings.translateTargetLang.uppercase()
                                Text(
                                    text = "Target language ($currentLangName)",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TRANSLATE_LANGUAGES.forEach { (code, name) ->
                                        FilterChip(
                                            selected = extraSettings.translateTargetLang == code,
                                            onClick = {
                                                onUpdateExtraSettings(extraSettings.copy(translateTargetLang = code))
                                            },
                                            label = { Text(name) },
                                            shape = CircleShape
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            SettingsInfoRow("App language", extraSettings.language, true)
                            SettingsSwitchRow(
                                title = "Background playback",
                                subtitle = "Allow media audio to continue in background",
                                checked = extraSettings.backgroundPlayback,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(backgroundPlayback = it)) },
                                showDivider = false
                            )
                        }
                    }
                    item {
                        var customUaDraft by remember(extraSettings.customUserAgent) {
                            mutableStateOf(extraSettings.customUserAgent)
                        }
                        SettingsGroup("User Agents") {
                            UserAgentMode.entries.forEachIndexed { idx, mode ->
                                SettingsOptionRow(
                                    title = mode.label,
                                    subtitle = mode.description,
                                    selected = extraSettings.userAgentMode == mode,
                                    showDivider = idx < UserAgentMode.entries.lastIndex || mode == UserAgentMode.CUSTOM && extraSettings.userAgentMode == UserAgentMode.CUSTOM,
                                    onClick = {
                                        onUpdateExtraSettings(extraSettings.copy(userAgentMode = mode))
                                        onToggleGlobalDesktopMode(mode == UserAgentMode.DESKTOP)
                                    }
                                )
                            }
                            if (extraSettings.userAgentMode == UserAgentMode.CUSTOM) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = customUaDraft,
                                        onValueChange = { customUaDraft = it },
                                        label = { Text("Custom User-Agent") },
                                        placeholder = { Text("Mozilla/5.0 ...") },
                                        maxLines = 3,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Button(
                                            onClick = {
                                                onUpdateExtraSettings(extraSettings.copy(customUserAgent = customUaDraft.trim()))
                                                Toast.makeText(context, "User-Agent updated", Toast.LENGTH_SHORT).show()
                                            },
                                            shape = CircleShape
                                        ) { Text("Apply UA") }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        SettingsGroup("Video Player Settings") {
                            SettingsSwitchRow(
                                title = "Built-in player for websites",
                                subtitle = "Use Breeze's full-screen player UI when tapping fullscreen on websites",
                                checked = extraSettings.builtInVideoPlayerForWebsites,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(builtInVideoPlayerForWebsites = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Background playback",
                                subtitle = "Keep video audio playing when minimized or switching apps",
                                checked = extraSettings.backgroundPlayback,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(backgroundPlayback = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Auto-play on open",
                                subtitle = "Start video playback automatically when loaded",
                                checked = extraSettings.videoAutoPlay,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(videoAutoPlay = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Loop playback",
                                subtitle = "Automatically repeat videos when they finish",
                                checked = extraSettings.videoLooping,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(videoLooping = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Mute by default",
                                subtitle = "Start videos with audio muted",
                                checked = extraSettings.videoMutedByDefault,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(videoMutedByDefault = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Show media controls",
                                subtitle = "Display seek bar and play/pause overlay",
                                checked = extraSettings.videoShowControls,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(videoShowControls = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Keep screen on",
                                subtitle = "Prevent screen sleep while playing video",
                                checked = extraSettings.videoKeepScreenOn,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(videoKeepScreenOn = it)) },
                                showDivider = true
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Default playback speed", style = MaterialTheme.typography.bodyLarge)
                                val speeds = listOf(0.75f to "0.75x", 1.0f to "1x", 1.25f to "1.25x", 1.5f to "1.5x", 2.0f to "2x")
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    speeds.forEach { (spd, lbl) ->
                                        FilterChip(
                                            selected = kotlin.math.abs(extraSettings.videoPlaybackSpeed - spd) < 0.05f,
                                            onClick = { onUpdateExtraSettings(extraSettings.copy(videoPlaybackSpeed = spd)) },
                                            label = { Text(lbl) },
                                            shape = CircleShape
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsSection.SEARCH -> {
                    item {
                        SettingsGroup("What the Search Bar Will Show") {
                            SearchBarDisplayMode.entries.forEachIndexed { idx, mode ->
                                SettingsOptionRow(
                                    title = mode.label,
                                    subtitle = mode.description,
                                    selected = extraSettings.searchBarDisplayMode == mode,
                                    showDivider = idx < SearchBarDisplayMode.entries.lastIndex,
                                    onClick = {
                                        onUpdateExtraSettings(extraSettings.copy(searchBarDisplayMode = mode))
                                    }
                                )
                            }
                        }
                    }
                    item {
                        SettingsGroup("Select Search Engines") {
                            SearchEngine.entries.forEachIndexed { i, e ->
                                val title = if (e == SearchEngine.CUSTOM && extraSettings.customSearchName.isNotBlank()) {
                                    extraSettings.customSearchName
                                } else {
                                    e.label
                                }
                                val subtitle = if (e == SearchEngine.CUSTOM) {
                                    extraSettings.customSearchUrlTemplate.ifBlank { "Tap to configure custom search URL (%s)" }
                                } else {
                                    e.homeUrl.removePrefix("https://")
                                }
                                SettingsOptionRow(
                                    title = title,
                                    subtitle = subtitle,
                                    selected = e == searchEngine,
                                    showDivider = true,
                                    leading = {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            SearchEngineIcon(engine = e, size = 22.dp)
                                        }
                                    },
                                    onClick = {
                                        if (e == SearchEngine.CUSTOM && extraSettings.customSearchUrlTemplate.isBlank()) {
                                            showCustomEngineDialog = true
                                        } else {
                                            onSelectSearchEngine(e)
                                        }
                                    }
                                )
                            }
                            SettingsActionRow(
                                title = if (extraSettings.customSearchUrlTemplate.isBlank()) {
                                    "Add Custom Search Engine"
                                } else {
                                    "Edit Custom Search Engine"
                                },
                                subtitle = extraSettings.customSearchUrlTemplate.ifBlank {
                                    "Example: https://example.com/search?q=%s"
                                },
                                showDivider = false,
                                onClick = { showCustomEngineDialog = true }
                            )
                        }
                    }
                    item {
                        SettingsGroup("Search Bar Icons") {
                            SettingsSwitchRow(
                                title = "Download icon",
                                subtitle = "Quickly open Downloads from the search bar",
                                checked = toolbarCustomization.showDownloadIcon,
                                onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showDownloadIcon = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Back and Forward page icons",
                                subtitle = "Show desktop-style navigation arrows in the search bar",
                                checked = toolbarCustomization.showBackForwardIcons,
                                onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showBackForwardIcons = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Save icon",
                                subtitle = "Save the current page offline with one tap",
                                checked = toolbarCustomization.showSaveIcon,
                                onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showSaveIcon = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "History icon",
                                subtitle = "Quickly open browsing history from the search bar",
                                checked = toolbarCustomization.showHistoryIcon,
                                onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showHistoryIcon = it)) },
                                showDivider = false
                            )
                        }
                    }
                    item {
                        SettingsGroup("Homepage & Incognito") {
                            SettingsSwitchRow(
                                title = "Open new tabs in Incognito",
                                subtitle = "Default privacy mode for fresh sessions",
                                checked = extraSettings.defaultIncognito,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(defaultIncognito = it)) },
                                showDivider = false
                            )
                        }
                    }
                }

                SettingsSection.CUSTOMIZATION -> {
                    when (activeCustomSub) {
                        null -> {
                            item {
                                SettingsGroup("Theme") {
                                    ThemeMode.entries.forEachIndexed { i, m ->
                                        SettingsOptionRow(
                                            title = m.label,
                                            subtitle = m.description,
                                            selected = m == themeMode,
                                            showDivider = i < ThemeMode.entries.lastIndex,
                                            onClick = { onSelectThemeMode(m) }
                                        )
                                    }
                                }
                            }
                            item {
                                SettingsGroup("Customization Sections") {
                                    CustomizationSubSection.entries.forEachIndexed { i, sub ->
                                        SettingsActionRow(
                                            title = sub.title,
                                            subtitle = sub.subtitle,
                                            showDivider = i < CustomizationSubSection.entries.lastIndex,
                                            onClick = { activeCustomSub = sub }
                                        )
                                    }
                                }
                            }
                            item {
                                SettingsGroup("Dynamic Colour & Palettes") {
                                    if (supportsDynamic) {
                                        SettingsSwitchRow(
                                            title = "Dynamic Material You",
                                            subtitle = "Adapt accents to your wallpaper",
                                            checked = useDynamicColor,
                                            onCheckedChange = onToggleDynamicColor,
                                            showDivider = true
                                        )
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text("Custom color palette (${colorPalette.label})", style = MaterialTheme.typography.bodyLarge)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            MaterialColorPalette.entries.forEach { pal ->
                                                val sel = pal == colorPalette
                                                Box(
                                                    modifier = Modifier
                                                        .size(38.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(pal.primaryLight))
                                                        .border(
                                                            width = if (sel) 3.dp else 0.dp,
                                                            color = if (sel) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                                            shape = CircleShape
                                                        )
                                                        .clickable {
                                                            if (useDynamicColor && supportsDynamic) onToggleDynamicColor(false)
                                                            onSelectColorPalette(pal)
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (sel) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    SettingsSwitchRow(
                                        title = "Force Dark for web pages",
                                        subtitle = "Darken light websites automatically",
                                        checked = forceDarkWeb,
                                        onCheckedChange = onToggleForceDarkWeb,
                                        showDivider = false
                                    )
                                }
                            }
                        }

                        // A) Home Page Setting
                        CustomizationSubSection.HOME_PAGE -> {
                            item {
                                SettingsGroup("Date & Time") {
                                    SettingsSwitchRow(
                                        title = "Show Date and Time",
                                        subtitle = "Display live date and time on the homepage (in the corner in landscape)",
                                        checked = homeCustomization.showDateTime,
                                        onCheckedChange = { onUpdateHomeCustomization(homeCustomization.copy(showDateTime = it)) },
                                        showDivider = false
                                    )
                                }
                            }
                            item {
                                SettingsGroup("Brand Header") {
                                    SettingsSwitchRow(
                                        title = "Hide app icon",
                                        subtitle = "Hide the Breeze icon above the Home search bar",
                                        checked = homeCustomization.hideAppIcon,
                                        onCheckedChange = { onUpdateHomeCustomization(homeCustomization.copy(hideAppIcon = it)) },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Hide app name",
                                        subtitle = "Hide the Breeze title on Home",
                                        checked = homeCustomization.hideAppName,
                                        onCheckedChange = { onUpdateHomeCustomization(homeCustomization.copy(hideAppName = it)) },
                                        showDivider = false
                                    )
                                }
                            }
                            item {
                                SettingsGroup("Search Bar") {
                                    SettingsSwitchRow(
                                        title = "Hide homepage search bar",
                                        subtitle = "Completely hide the search bar on Home",
                                        checked = homeCustomization.hideSearchBar,
                                        onCheckedChange = { onUpdateHomeCustomization(homeCustomization.copy(hideSearchBar = it)) },
                                        showDivider = !homeCustomization.hideSearchBar
                                    )
                                    if (!homeCustomization.hideSearchBar) {
                                        SettingsSwitchRow(
                                            title = "Show Mic icon",
                                            subtitle = "Display voice search button in the Home search bar",
                                            checked = homeCustomization.showMicIcon,
                                            onCheckedChange = { onUpdateHomeCustomization(homeCustomization.copy(showMicIcon = it)) },
                                            showDivider = true
                                        )
                                        SettingsSwitchRow(
                                            title = "Show Lens icon",
                                            subtitle = "Display visual search button in the Home search bar",
                                            checked = homeCustomization.showLensIcon,
                                            onCheckedChange = { onUpdateHomeCustomization(homeCustomization.copy(showLensIcon = it)) },
                                            showDivider = false
                                        )
                                    }
                                }
                            }
                            item {
                                SettingsGroup("Shortcuts") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("Add or remove shortcuts", style = MaterialTheme.typography.bodyLarge)
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            HomeShortcutId.entries.forEach { id ->
                                                val enabled = id in homeCustomization.enabledShortcuts
                                                FilterChip(
                                                    selected = enabled,
                                                    onClick = {
                                                        val updated = if (enabled) {
                                                            homeCustomization.enabledShortcuts - id
                                                        } else {
                                                            homeCustomization.enabledShortcuts + id
                                                        }
                                                        onUpdateHomeCustomization(homeCustomization.copy(enabledShortcuts = updated))
                                                    },
                                                    label = { Text(id.label) },
                                                    shape = CircleShape
                                                )
                                            }
                                        }
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(horizontal = 16.dp))
                                    SettingsSwitchRow(
                                        title = "Colored shortcuts",
                                        subtitle = "Show colorful accents for shortcut icons",
                                        checked = homeCustomization.shortcutsColored || homeCustomization.shortcutsLayout == TileLayoutStyle.COLORED,
                                        onCheckedChange = { enabled ->
                                            val layout = if (!enabled && homeCustomization.shortcutsLayout == TileLayoutStyle.COLORED) {
                                                TileLayoutStyle.ROUND
                                            } else {
                                                homeCustomization.shortcutsLayout
                                            }
                                            onUpdateHomeCustomization(
                                                homeCustomization.copy(shortcutsColored = enabled, shortcutsLayout = layout)
                                            )
                                        },
                                        showDivider = true
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("Shortcuts layout", style = MaterialTheme.typography.bodyLarge)
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            TileLayoutStyle.entries.filter { it != TileLayoutStyle.COLORED }.forEach { style ->
                                                FilterChip(
                                                    selected = homeCustomization.shortcutsLayout == style ||
                                                        (homeCustomization.shortcutsLayout == TileLayoutStyle.COLORED && style == TileLayoutStyle.ROUND),
                                                    onClick = { onUpdateHomeCustomization(homeCustomization.copy(shortcutsLayout = style)) },
                                                    label = { Text(style.label) },
                                                    shape = CircleShape
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                SettingsGroup("Favorites & Recent Activity") {
                                    SettingsSwitchRow(
                                        title = "Hide Favorites",
                                        subtitle = "Hide the Favorites section from the homepage",
                                        checked = homeCustomization.hideFavorites,
                                        onCheckedChange = { onUpdateHomeCustomization(homeCustomization.copy(hideFavorites = it)) },
                                        showDivider = true
                                    )
                                    if (!homeCustomization.hideFavorites) {
                                        SettingsSwitchRow(
                                            title = "Colored favorites",
                                            subtitle = "Show colorful accents on favorite site icons",
                                            checked = homeCustomization.favoritesColored || homeCustomization.favoritesLayout == TileLayoutStyle.COLORED,
                                            onCheckedChange = { enabled ->
                                                val layout = if (!enabled && homeCustomization.favoritesLayout == TileLayoutStyle.COLORED) {
                                                    TileLayoutStyle.ROUND
                                                } else {
                                                    homeCustomization.favoritesLayout
                                                }
                                                onUpdateHomeCustomization(
                                                    homeCustomization.copy(favoritesColored = enabled, favoritesLayout = layout)
                                                )
                                            },
                                            showDivider = true
                                        )
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text("Favorites icon", style = MaterialTheme.typography.bodyLarge)
                                            Text(
                                                text = "Choose generic letter badges or auto-fetched real website favicons",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                FavoriteIconStyle.entries.forEach { iconStyle ->
                                                    FilterChip(
                                                        selected = homeCustomization.favoriteIconStyle == iconStyle,
                                                        onClick = {
                                                            onUpdateHomeCustomization(
                                                                homeCustomization.copy(favoriteIconStyle = iconStyle)
                                                            )
                                                        },
                                                        label = { Text(iconStyle.label) },
                                                        shape = CircleShape
                                                    )
                                                }
                                            }
                                        }
                                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(horizontal = 16.dp))
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text("Favorites layout", style = MaterialTheme.typography.bodyLarge)
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                TileLayoutStyle.entries.filter { it != TileLayoutStyle.COLORED }.forEach { style ->
                                                    FilterChip(
                                                        selected = homeCustomization.favoritesLayout == style ||
                                                            (homeCustomization.favoritesLayout == TileLayoutStyle.COLORED && style == TileLayoutStyle.ROUND),
                                                        onClick = { onUpdateHomeCustomization(homeCustomization.copy(favoritesLayout = style)) },
                                                        label = { Text(style.label) },
                                                        shape = CircleShape
                                                    )
                                                }
                                            }
                                        }
                                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(horizontal = 16.dp))
                                    }
                                    SettingsSwitchRow(
                                        title = "Recent activity section",
                                        subtitle = "Show recently visited pages on Home",
                                        checked = homeCustomization.showRecentActivity,
                                        onCheckedChange = { onUpdateHomeCustomization(homeCustomization.copy(showRecentActivity = it)) },
                                        showDivider = false
                                    )
                                }
                            }
                        }

                        // Tabs UI Style Setting (Classic vs Recent Style UI)
                        CustomizationSubSection.TABS -> {
                            item {
                                SettingsGroup("Tabs UI Style") {
                                    TabSwitcherStyle.entries.forEachIndexed { idx, style ->
                                        SettingsOptionRow(
                                            title = style.label,
                                            subtitle = style.description,
                                            selected = tabSwitcherStyle == style,
                                            showDivider = idx < TabSwitcherStyle.entries.lastIndex,
                                            onClick = { onSelectTabSwitcherStyle(style) }
                                        )
                                    }
                                }
                            }
                            item {
                                SettingsGroup("Recent Style UI Tips") {
                                    SettingsActionRow(
                                        title = "Swipe up on a tab",
                                        subtitle = "Quickly close and remove any tab card",
                                        showDivider = true,
                                        onClick = {}
                                    )
                                    SettingsActionRow(
                                        title = "Top-left & top-right arrows",
                                        subtitle = "Step through tabs in both portrait and landscape mode",
                                        showDivider = true,
                                        onClick = {}
                                    )
                                    SettingsActionRow(
                                        title = "Tab 3-dot pill menu",
                                        subtitle = "Add to Group, New Group, or send tab to another profile",
                                        showDivider = false,
                                        onClick = {}
                                    )
                                }
                            }
                        }

                        // B) Context Menu Setting (12 options)
                        CustomizationSubSection.CONTEXT_MENU -> {
                            item {
                                SettingsGroup("Long-press Context Menu Options") {
                                    ContextMenuOption.entries.forEachIndexed { idx, opt ->
                                        val isVisible = opt !in hiddenContextOptions
                                        SettingsSwitchRow(
                                            title = opt.label,
                                            subtitle = if (isVisible) "Shown on long-press" else "Hidden",
                                            checked = isVisible,
                                            onCheckedChange = { checked ->
                                                val updated = if (checked) hiddenContextOptions - opt else hiddenContextOptions + opt
                                                onUpdateHiddenContextOptions(updated)
                                            },
                                            showDivider = idx < ContextMenuOption.entries.lastIndex
                                        )
                                    }
                                }
                            }
                        }

                        // C) Side Window Setting (8 shortcut slots + 4 layouts + 19 toggleable options)
                        CustomizationSubSection.SIDE_WINDOW -> {
                            item {
                                SettingsGroup("Top Shortcut Buttons (${sideWindowCustomization.topShortcuts.size}/8)") {
                                    val activeShortcuts = sideWindowCustomization.topShortcuts
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("Active shortcuts (reorder or remove)", style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "All 8 slots — including Forward, Reload, Bookmark & Download — can be removed, added, or reordered.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (activeShortcuts.isEmpty()) {
                                            Text(
                                                "No shortcuts selected. Add any below.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(vertical = 4.dp)
                                            )
                                        } else {
                                            activeShortcuts.forEachIndexed { idx, shortcut ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                        .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "${idx + 1}. ${shortcut.label}",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            val list = activeShortcuts.toMutableList()
                                                            val prev = list[idx - 1]
                                                            list[idx - 1] = list[idx]
                                                            list[idx] = prev
                                                            onUpdateSideWindowCustomization(sideWindowCustomization.copy(topShortcuts = list))
                                                        },
                                                        enabled = idx > 0
                                                    ) {
                                                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up", modifier = Modifier.size(20.dp))
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            val list = activeShortcuts.toMutableList()
                                                            val next = list[idx + 1]
                                                            list[idx + 1] = list[idx]
                                                            list[idx] = next
                                                            onUpdateSideWindowCustomization(sideWindowCustomization.copy(topShortcuts = list))
                                                        },
                                                        enabled = idx < activeShortcuts.lastIndex
                                                    ) {
                                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move down", modifier = Modifier.size(20.dp))
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            val updated = activeShortcuts.toMutableList().apply { removeAt(idx) }
                                                            onUpdateSideWindowCustomization(sideWindowCustomization.copy(topShortcuts = updated))
                                                        }
                                                    ) {
                                                        Icon(Icons.Rounded.Close, contentDescription = "Remove ${shortcut.label}", modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text("Add shortcuts (${8 - activeShortcuts.size} slots left)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        val availableToAdd = SideWindowShortcutId.entries.filter { it !in activeShortcuts }
                                        if (availableToAdd.isEmpty()) {
                                            Text("All available shortcuts are already added.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        } else {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                availableToAdd.forEach { shortcut ->
                                                    val canAdd = activeShortcuts.size < 8
                                                    FilterChip(
                                                        selected = false,
                                                        enabled = canAdd,
                                                        onClick = {
                                                            if (activeShortcuts.size < 8) {
                                                                onUpdateSideWindowCustomization(
                                                                    sideWindowCustomization.copy(topShortcuts = activeShortcuts + shortcut)
                                                                )
                                                            }
                                                        },
                                                        leadingIcon = { Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp)) },
                                                        label = { Text(shortcut.label) },
                                                        shape = CircleShape
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(horizontal = 16.dp))
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("Shortcut button layout", style = MaterialTheme.typography.bodyLarge)
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            SideWindowShortcutLayout.entries.forEach { layout ->
                                                FilterChip(
                                                    selected = sideWindowCustomization.shortcutLayout == layout,
                                                    onClick = { onUpdateSideWindowCustomization(sideWindowCustomization.copy(shortcutLayout = layout)) },
                                                    label = { Text(layout.label) },
                                                    shape = CircleShape
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                SettingsGroup("Side Window Options (19)") {
                                    SideWindowOption.entries.forEachIndexed { idx, opt ->
                                        val isVisible = opt !in sideWindowCustomization.hiddenOptions
                                        SettingsSwitchRow(
                                            title = opt.label,
                                            subtitle = if (isVisible) "Visible in Side Window" else "Hidden",
                                            checked = isVisible,
                                            onCheckedChange = { checked ->
                                                val updated = if (checked) {
                                                    sideWindowCustomization.hiddenOptions - opt
                                                } else {
                                                    sideWindowCustomization.hiddenOptions + opt
                                                }
                                                onUpdateSideWindowCustomization(sideWindowCustomization.copy(hiddenOptions = updated))
                                            },
                                            showDivider = idx < SideWindowOption.entries.lastIndex
                                        )
                                    }
                                }
                            }
                        }

                        // D) Toolbar Setting
                        CustomizationSubSection.TOOLBAR -> {
                            item {
                                SettingsGroup("Toolbar Layout") {
                                    ToolbarStyle.entries.forEachIndexed { i, style ->
                                        SettingsOptionRow(
                                            title = style.label,
                                            subtitle = style.description,
                                            selected = style == toolbarStyle,
                                            showDivider = i < ToolbarStyle.entries.lastIndex,
                                            onClick = { onSelectToolbarStyle(style) }
                                        )
                                    }
                                }
                            }
                            item {
                                SettingsGroup("Behavior & Tab Bar") {
                                    SettingsSwitchRow(
                                        title = "Hide toolbar when scrolling",
                                        subtitle = "Auto-hide browser bars when scrolling down",
                                        checked = toolbarCustomization.hideToolbarOnScroll,
                                        onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(hideToolbarOnScroll = it)) },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Enable tab bar",
                                        subtitle = "Show a desktop-browser-style tab strip",
                                        checked = toolbarCustomization.enableTabBar,
                                        onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(enableTabBar = it)) },
                                        showDivider = false
                                    )
                                }
                            }
                            item {
                                SettingsGroup("Search Bar Icons") {
                                    SettingsSwitchRow(
                                        title = "Download icon",
                                        subtitle = "Quickly open Downloads from the search bar",
                                        checked = toolbarCustomization.showDownloadIcon,
                                        onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showDownloadIcon = it)) },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Back and Forward page icons",
                                        subtitle = "Show desktop-style navigation arrows in the search bar",
                                        checked = toolbarCustomization.showBackForwardIcons,
                                        onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showBackForwardIcons = it)) },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Save icon",
                                        subtitle = "Save the current page offline with one tap",
                                        checked = toolbarCustomization.showSaveIcon,
                                        onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showSaveIcon = it)) },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "History icon",
                                        subtitle = "Quickly open browsing history from the search bar",
                                        checked = toolbarCustomization.showHistoryIcon,
                                        onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showHistoryIcon = it)) },
                                        showDivider = false
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsSection.AD_BLOCKING -> {
                    item {
                        SettingsGroup("Built-in Filters & Rules") {
                            SettingsSwitchRow(
                                title = "Ad & Tracker Blocker",
                                subtitle = "Built-in filter list · $blockedAdsCount blocked",
                                checked = adBlockEnabled,
                                onCheckedChange = onToggleAdBlock,
                                showDivider = true
                            )
                            if (currentSiteHost.isNotBlank()) {
                                SettingsSwitchRow(
                                    title = "Enable on $currentSiteHost",
                                    subtitle = "Per-site ad blocker override",
                                    checked = currentSiteConfig?.adBlockEnabled ?: adBlockEnabled,
                                    onCheckedChange = { onSetSiteAdBlock(currentSiteHost, it) },
                                    showDivider = true
                                )
                                SettingsActionRow(
                                    title = "Block element on $currentSiteHost",
                                    subtitle = "Open interactive element picker",
                                    showDivider = true,
                                    onClick = onOpenElementPicker
                                )
                            }
                            SettingsActionRow(
                                title = "Add custom filter domain",
                                subtitle = "${customFilterDomains.size} custom domain(s)",
                                showDivider = customFilterDomains.isNotEmpty(),
                                onClick = { showAddFilterDialog = true }
                            )
                            customFilterDomains.forEachIndexed { idx, domain ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(domain, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { onRemoveCustomFilter(domain) }) {
                                        Icon(Icons.Rounded.Delete, "Remove filter", modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (idx < customFilterDomains.lastIndex) {
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), modifier = Modifier.padding(horizontal = 16.dp))
                                }
                            }
                        }
                    }
                    item {
                        SettingsGroup("Blocked Elements (${elementRules.size})") {
                            SettingsActionRow(
                                title = "Add blocked element",
                                subtitle = "Add a CSS selector rule manually",
                                showDivider = true,
                                onClick = { showAddElementDialog = true }
                            )
                            if (elementRules.isEmpty()) {
                                Text(
                                    text = "No blocked elements yet. Add a rule above or use the element picker on any webpage.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                )
                            } else {
                                elementRules.forEachIndexed { idx, rule ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(rule.cssSelector, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(rule.host, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { onRemoveElementRule(rule.id) }) {
                                            Icon(Icons.Rounded.Delete, "Remove blocked element", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    if (idx < elementRules.lastIndex) {
                                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), modifier = Modifier.padding(horizontal = 16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsSection.PASSWORDS -> {
                    item {
                        SettingsGroup("Auto Fill Passwords") {
                            SettingsSwitchRow(
                                title = "Offer to save & autofill passwords",
                                subtitle = "Suggest saving logins on submit and require PIN or fingerprint to autofill",
                                checked = extraSettings.autofillEnabled,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(autofillEnabled = it)) },
                                showDivider = false
                            )
                        }
                    }

                    if (!passwordsUnlocked) {
                        item {
                            SettingsGroup("Password Vault Locked") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = "Unlock saved passwords",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = "Use your phone PIN, pattern, or fingerprint to view, add, edit, or remove saved site passwords.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    passwordUnlockError?.let { err ->
                                        Text(
                                            text = err,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    Button(
                                        shape = CircleShape,
                                        onClick = {
                                            passwordUnlockError = null
                                            ProfileAuthHelper.authenticate(
                                                context = context,
                                                title = "Unlock Passwords",
                                                subtitle = "Verify your identity to access saved logins",
                                                onLaunchLegacyIntent = { intent -> legacyCredAuth.launch(intent) },
                                                onSuccess = {
                                                    passwordsUnlocked = true
                                                    passwordUnlockError = null
                                                },
                                                onError = { msg -> passwordUnlockError = msg }
                                            )
                                        }
                                    ) {
                                        Text("Unlock with PIN / Fingerprint")
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            SettingsGroup("Saved Logins (${credentials.size})") {
                                SettingsActionRow(
                                    title = "Add password by site",
                                    subtitle = "Store site credentials locally in this profile",
                                    showDivider = credentials.isNotEmpty(),
                                    onClick = { showAddCredDialog = true }
                                )
                                credentials.forEachIndexed { idx, c ->
                                    val isRevealed = c.id in revealedCredIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    revealedCredIds = if (isRevealed) revealedCredIds - c.id else revealedCredIds + c.id
                                                }
                                        ) {
                                            Text(c.host, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                            Text(
                                                text = "${c.username} · ${if (isRevealed) c.password else "••••••••"}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { editingCred = c }) {
                                            Icon(Icons.Rounded.Edit, "Edit password", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Password", c.password))
                                            Toast.makeText(context, "Password copied", Toast.LENGTH_SHORT).show()
                                        }) {
                                            Icon(painterResource(R.drawable.ic_copy), "Copy password", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onDeleteCredential(c.id) }) {
                                            Icon(Icons.Rounded.Delete, "Delete login", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    if (idx < credentials.lastIndex) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Exact requested Download Settings groups!
                SettingsSection.DOWNLOADS -> {
                    item {
                        SettingsGroup("DOWNLOAD ENGINE") {
                            SettingsSliderRow(
                                title = "Parallel Download Parts",
                                subtitle = "Split files into segments for faster downloads (up to 32)",
                                valueLabel = "${downloadSettings.parallelParts}",
                                value = downloadSettings.parallelParts.toFloat(),
                                range = 1f..32f,
                                onValueChange = { onUpdateDownloadSettings(downloadSettings.copy(parallelParts = it.toInt())) }
                            )
                            SettingsSliderRow(
                                title = "Max Concurrent Downloads",
                                subtitle = "Number of active downloads at the same time (up to 20)",
                                valueLabel = "${downloadSettings.maxConcurrent}",
                                value = downloadSettings.maxConcurrent.toFloat(),
                                range = 1f..20f,
                                onValueChange = { onUpdateDownloadSettings(downloadSettings.copy(maxConcurrent = it.toInt())) }
                            )
                            SettingsSliderRow(
                                title = "Retry Count",
                                subtitle = "Max automatic retries after failure (0 = unlimited)",
                                valueLabel = if (downloadSettings.retryCount == 0) "Unlimited" else "${downloadSettings.retryCount}",
                                value = downloadSettings.retryCount.toFloat(),
                                range = 0f..10f,
                                onValueChange = { onUpdateDownloadSettings(downloadSettings.copy(retryCount = it.toInt())) }
                            )
                            SettingsSliderRow(
                                title = "Retry Interval",
                                subtitle = "Wait time between retry attempts (1–60s)",
                                valueLabel = "${downloadSettings.retryIntervalSec}s",
                                value = downloadSettings.retryIntervalSec.toFloat(),
                                range = 1f..60f,
                                onValueChange = { onUpdateDownloadSettings(downloadSettings.copy(retryIntervalSec = it.toInt())) }
                            )
                            SettingsInfoRow("Download Manager", "Built-in multi-part engine", true)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Duplicate File Handling", style = MaterialTheme.typography.bodyLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DuplicatePolicy.entries.forEach { policy ->
                                        FilterChip(
                                            selected = downloadSettings.duplicatePolicy == policy,
                                            onClick = { onUpdateDownloadSettings(downloadSettings.copy(duplicatePolicy = policy)) },
                                            label = { Text(policy.label, maxLines = 1) },
                                            shape = CircleShape
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SettingsGroup("SCHEDULE") {
                            SettingsActionRow(
                                title = "Default Schedule Time",
                                subtitle = "${formatTime12h(downloadSettings.defaultScheduleHHMM)} — Tap to pick hours, minutes & AM/PM",
                                showDivider = true,
                                onClick = { showScheduleClock = true }
                            )
                            SettingsSliderRow(
                                title = "Speed Limit",
                                subtitle = "0 is infinite (KB/s)",
                                valueLabel = if (downloadSettings.speedLimitKBps == 0) "∞" else "${downloadSettings.speedLimitKBps} KB/s",
                                value = downloadSettings.speedLimitKBps.toFloat(),
                                range = 0f..10240f,
                                onValueChange = { onUpdateDownloadSettings(downloadSettings.copy(speedLimitKBps = (it / 64).toInt() * 64)) },
                                showDivider = false
                            )
                        }
                    }

                    item {
                        SettingsGroup("NETWORK & STORAGE") {
                            SettingsSwitchRow(
                                title = "Download Only on Wi-Fi",
                                subtitle = "Pause active transfers on mobile data",
                                checked = downloadSettings.wifiOnly,
                                onCheckedChange = { onUpdateDownloadSettings(downloadSettings.copy(wifiOnly = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Auto-Resume on Reconnect",
                                subtitle = "Continue interrupted downloads when online",
                                checked = downloadSettings.autoResumeOnReconnect,
                                onCheckedChange = { onUpdateDownloadSettings(downloadSettings.copy(autoResumeOnReconnect = it)) },
                                showDivider = true
                            )
                            SettingsActionRow(
                                title = "Download Path",
                                subtitle = downloadSettings.downloadPath,
                                showDivider = false,
                                onClick = { folderPickerLauncher.launch(null) }
                            )
                        }
                    }

                    item {
                        SettingsGroup("NOTIFICATIONS") {
                            SettingsSwitchRow(
                                title = "Show Progress Notification",
                                subtitle = "Keep transfer status visible while downloading",
                                checked = downloadSettings.showProgressNotification,
                                onCheckedChange = { onUpdateDownloadSettings(downloadSettings.copy(showProgressNotification = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Display live speed and ETA",
                                subtitle = "Show live speed & ETA inside Downloads",
                                checked = downloadSettings.showLiveSpeedAndEta,
                                onCheckedChange = { onUpdateDownloadSettings(downloadSettings.copy(showLiveSpeedAndEta = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Download Complete Sound",
                                subtitle = "Play subtle chime when a file finishes",
                                checked = downloadSettings.completeSoundEnabled,
                                onCheckedChange = { onUpdateDownloadSettings(downloadSettings.copy(completeSoundEnabled = it)) },
                                showDivider = false
                            )
                        }
                    }

                    // MEDIA GRABBER section (direct deep-link target from Grabber top-right Settings gear!)
                    item {
                        SettingsGroup("MEDIA GRABBER") {
                            SettingsSwitchRow(
                                title = "Disable Images",
                                subtitle = "Hide Images tile and skip scanning image files",
                                checked = downloadSettings.grabberDisableImages,
                                onCheckedChange = { onUpdateDownloadSettings(downloadSettings.copy(grabberDisableImages = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Disable Audio",
                                subtitle = "Hide Audio tile and skip music tracks",
                                checked = downloadSettings.grabberDisableAudio,
                                onCheckedChange = { onUpdateDownloadSettings(downloadSettings.copy(grabberDisableAudio = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Disable Documents / PDF",
                                subtitle = "Hide Documents tile and skip PDF or office files",
                                checked = downloadSettings.grabberDisableDocuments,
                                onCheckedChange = { onUpdateDownloadSettings(downloadSettings.copy(grabberDisableDocuments = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Disable Files",
                                subtitle = "Hide File tile and skip archives, APKs & generic files",
                                checked = downloadSettings.grabberDisableFiles,
                                onCheckedChange = { onUpdateDownloadSettings(downloadSettings.copy(grabberDisableFiles = it)) },
                                showDivider = true
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Default Sort Order", style = MaterialTheme.typography.bodyLarge)
                                Text("Order grabbed media by quality or file size", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GrabberSortOrder.entries.forEach { opt ->
                                        FilterChip(
                                            selected = downloadSettings.grabberSortOrder == opt,
                                            onClick = { onUpdateDownloadSettings(downloadSettings.copy(grabberSortOrder = opt)) },
                                            label = { Text(opt.label) },
                                            shape = CircleShape
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsSwitchRow(
                                title = "Auto-scan on Open",
                                subtitle = "Scan the active page automatically when opening Grabber",
                                checked = downloadSettings.grabberAutoScanOnOpen,
                                onCheckedChange = { onUpdateDownloadSettings(downloadSettings.copy(grabberAutoScanOnOpen = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Auto-show Sniffer Button",
                                subtitle = "Highlight detected media icon & badge when video or audio loads",
                                checked = downloadSettings.grabberAutoShowSnifferBadge,
                                onCheckedChange = { onUpdateDownloadSettings(downloadSettings.copy(grabberAutoShowSnifferBadge = it)) },
                                showDivider = false
                            )
                        }
                    }
                }

                SettingsSection.PRIVACY -> {
                    item {
                        SettingsGroup("Privacy & Security") {
                            SettingsSwitchRow(
                                title = "HTTPS-Only Mode",
                                subtitle = "Upgrade HTTP requests to encrypted HTTPS",
                                checked = httpsOnlyMode,
                                onCheckedChange = onToggleHttpsOnly,
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "JavaScript (global)",
                                subtitle = "Allow websites to run JavaScript",
                                checked = globalJsEnabled,
                                onCheckedChange = onToggleGlobalJs,
                                showDivider = true
                            )
                            if (currentSiteHost.isNotBlank()) {
                                SettingsSwitchRow(
                                    title = "JavaScript on $currentSiteHost",
                                    subtitle = "Per-site override",
                                    checked = currentSiteConfig?.javascriptEnabled ?: globalJsEnabled,
                                    onCheckedChange = { onSetSiteJs(currentSiteHost, it) },
                                    showDivider = true
                                )
                            }
                            SettingsInfoRow("DNS Provider", extraSettings.dnsProvider, true)
                            SettingsSwitchRow(
                                title = "App lock",
                                subtitle = "Require unlock when reopening Breeze",
                                checked = extraSettings.appLockEnabled,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(appLockEnabled = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Autofill",
                                subtitle = "Suggest saved logins on matching sites",
                                checked = extraSettings.autofillEnabled,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(autofillEnabled = it)) },
                                showDivider = true
                            )
                            SettingsActionRow(
                                title = "Clear browsing data",
                                subtitle = "History, cache, cookies & site storage",
                                showDivider = false,
                                onClick = onClearBrowsingData
                            )
                        }
                    }
                }

                SettingsSection.BACKUP -> {
                    item {
                        SettingsGroup("Backup / Restore") {
                            SettingsActionRow(
                                title = "Export Backup",
                                subtitle = "Choose tabs, groups, rules, cookies, storage & settings to export",
                                showDivider = true,
                                onClick = {
                                    backupDialogIsExport = true
                                    backupAvailableCategories = BackupCategory.entries.toSet()
                                    backupSelectedCategories = BackupCategory.entries.toSet()
                                    backupStatus = "Select what to include in the backup"
                                    showBackupDialog = true
                                }
                            )
                            SettingsActionRow(
                                title = "Import Backup File",
                                subtitle = "Pick a backup JSON file and choose what to restore",
                                showDivider = true,
                                onClick = {
                                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                }
                            )
                            SettingsActionRow(
                                title = "Paste Backup JSON",
                                subtitle = "Paste backup data from clipboard and choose items to import",
                                showDivider = false,
                                onClick = {
                                    backupText = ""
                                    showPasteBackupDialog = true
                                }
                            )
                        }
                    }
                }

                SettingsSection.DATA_SAVER -> {
                    item {
                        val activeStatus = when {
                            !extraSettings.dataSaverEnabled -> "Off"
                            isMeteredNetwork -> "Active on metered network"
                            else -> "Paused (unmetered Wi-Fi)"
                        }
                        SettingsGroup("Data Saver") {
                            SettingsSwitchRow(
                                title = "Data Saver",
                                subtitle = "Turns on only for mobile data and metered Wi-Fi networks · $activeStatus",
                                checked = extraSettings.dataSaverEnabled,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(dataSaverEnabled = it)) },
                                showDivider = false
                            )
                        }
                    }
                    item {
                        SettingsGroup("Web Page") {
                            SettingsSwitchRow(
                                title = "Disable Images",
                                subtitle = "All images will not load.",
                                checked = extraSettings.reduceMedia,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(reduceMedia = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Block Video",
                                subtitle = "Videos will not load or play. Protected videos and some websites may still play.",
                                checked = extraSettings.blockVideo,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(blockVideo = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Disable Autoplay",
                                subtitle = "Videos and media will not play automatically. This may not work on all websites.",
                                checked = extraSettings.disableAutoplay,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(disableAutoplay = it)) },
                                showDivider = false
                            )
                        }
                    }
                    item {
                        SettingsGroup("Additional Savings") {
                            SettingsSwitchRow(
                                title = "Block web fonts",
                                subtitle = "Use system fonts to save bandwidth",
                                checked = extraSettings.blockWebFonts,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(blockWebFonts = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Reduce background data",
                                subtitle = "Limit background media scanning",
                                checked = extraSettings.reduceBackgroundData,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(reduceBackgroundData = it)) },
                                showDivider = false
                            )
                        }
                    }
                }

                SettingsSection.GESTURES -> {
                    item {
                        SettingsGroup("Navigation & Scrolling") {
                            SettingsSwitchRow(
                                title = "Use Volume Keys to Scroll",
                                subtitle = "Scroll webpages with volume up and down buttons",
                                checked = extraSettings.volumeKeysScroll,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(volumeKeysScroll = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Back and Forward Gesture",
                                subtitle = "Swipe from left edge for Back (<) or right edge for Forward (>)",
                                checked = extraSettings.edgeSwipeBackForward,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(edgeSwipeBackForward = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Swipe Left / Right on Search Bar to Switch Tabs",
                                subtitle = "Slide horizontally across the search bar to change tabs",
                                checked = extraSettings.swipeToSwitchTabs,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(swipeToSwitchTabs = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Swipe Down to Search on Homepage",
                                subtitle = "Pull down at the top of Home to open search",
                                checked = extraSettings.swipeDownToSearchHome,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(swipeDownToSearchHome = it)) },
                                showDivider = false
                            )
                        }
                    }
                    item {
                        SettingsGroup("Toolbar") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = { showToolbarActionDialog = true },
                                        onLongClick = {
                                            Toast.makeText(
                                                context,
                                                "Toolbar long-press: ${extraSettings.longPressToolbarAction}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Toolbar long-press action", style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            text = "Tap to set action, long-press to view",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = extraSettings.longPressToolbarAction,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                    item {
                        SettingsGroup("Keyboard Shortcuts") {
                            BrowserShortcutAction.entries.forEachIndexed { idx, action ->
                                val combo = extraSettings.keyboardShortcuts[action.id] ?: action.defaultCombo
                                SettingsActionRow(
                                    title = action.label,
                                    subtitle = combo,
                                    showDivider = true,
                                    onClick = { editingShortcut = action }
                                )
                            }
                            SettingsActionRow(
                                title = "Reset shortcuts to defaults",
                                subtitle = "Restore standard Ctrl/Alt key mappings",
                                showDivider = false,
                                onClick = {
                                    onUpdateExtraSettings(extraSettings.copy(keyboardShortcuts = defaultKeyboardShortcuts()))
                                    Toast.makeText(context, "Keyboard shortcuts reset", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }

                SettingsSection.ADVANCED -> {
                    item {
                        SettingsGroup("Advanced Options") {
                            SettingsActionRow(
                                title = "Text zoom",
                                subtitle = "Current: $textZoomPercent%",
                                showDivider = true,
                                onClick = onOpenTextSize
                            )
                            SettingsSwitchRow(
                                title = "Default Desktop User-Agent",
                                subtitle = "Request desktop sites for new tabs",
                                checked = globalDesktopMode,
                                onCheckedChange = onToggleGlobalDesktopMode,
                                showDivider = true
                            )
                            SettingsActionRow(
                                title = "Saved offline pages",
                                subtitle = "Open or manage archived MHTML files",
                                showDivider = true,
                                onClick = onOpenSavedPages
                            )
                            SettingsSwitchRow(
                                title = "WebView remote debugging",
                                subtitle = "Inspect tabs from chrome://inspect",
                                checked = extraSettings.webDebuggingEnabled,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(webDebuggingEnabled = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "SSL error warnings",
                                subtitle = "Alert on insecure certificate errors",
                                checked = extraSettings.warnSslErrors,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(warnSslErrors = it)) },
                                showDivider = false
                            )
                        }
                    }
                    item {
                        SettingsGroup("User Scripts (${userScripts.size})") {
                            SettingsActionRow(
                                title = "Add user script",
                                subtitle = "Inject custom JS on matching sites",
                                showDivider = userScripts.isNotEmpty(),
                                onClick = { showAddScriptDialog = true }
                            )
                            userScripts.forEachIndexed { idx, sc ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sc.name, style = MaterialTheme.typography.bodyMedium)
                                        Text(sc.matchPattern, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(checked = sc.enabled, onCheckedChange = { onToggleUserScript(sc.id) })
                                    IconButton(onClick = { onDeleteUserScript(sc.id) }) {
                                        Icon(Icons.Rounded.Delete, "Delete script", modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (idx < userScripts.lastIndex) {
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), modifier = Modifier.padding(horizontal = 16.dp))
                                }
                            }
                        }
                    }
                }

                SettingsSection.ABOUT -> Unit
            }
        }
    }

    if (showScheduleClock) {
        AnalogClockTimeDialog(
            initialHHMM = downloadSettings.defaultScheduleHHMM,
            title = "Default schedule time",
            onDismiss = { showScheduleClock = false },
            onConfirm = { hhmm ->
                onUpdateDownloadSettings(downloadSettings.copy(defaultScheduleHHMM = hhmm))
                showScheduleClock = false
            }
        )
    }

    if (showAddFilterDialog) {
        var domainInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddFilterDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Block domain") },
            text = {
                OutlinedTextField(
                    value = domainInput,
                    onValueChange = { domainInput = it },
                    label = { Text("Domain") },
                    placeholder = { Text("ads.example.com") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (domainInput.isNotBlank()) onAddCustomFilter(domainInput.trim())
                        showAddFilterDialog = false
                    },
                    enabled = domainInput.isNotBlank(),
                    shape = CircleShape
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddFilterDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddElementDialog) {
        var hostInput by remember { mutableStateOf(currentSiteHost) }
        var selectorInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddElementDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Add blocked element") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text("Site host") },
                        placeholder = { Text("example.com") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = selectorInput,
                        onValueChange = { selectorInput = it },
                        label = { Text("CSS selector") },
                        placeholder = { Text(".banner-ad, #popup") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val h = hostInput.trim().lowercase().removePrefix("www.")
                        val s = selectorInput.trim()
                        if (h.isNotBlank() && s.isNotBlank()) onAddElementRule(h, s)
                        showAddElementDialog = false
                    },
                    enabled = hostInput.isNotBlank() && selectorInput.isNotBlank(),
                    shape = CircleShape
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddElementDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddCredDialog || editingCred != null) {
        val currentEdit = editingCred
        var host by remember(currentEdit) { mutableStateOf(currentEdit?.host ?: currentSiteHost) }
        var user by remember(currentEdit) { mutableStateOf(currentEdit?.username ?: "") }
        var pass by remember(currentEdit) { mutableStateOf(currentEdit?.password ?: "") }
        var showPass by remember(currentEdit) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                showAddCredDialog = false
                editingCred = null
            },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(if (currentEdit != null) "Edit password" else "Add password by site") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(host, { host = it }, label = { Text("Site") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(user, { user = it }, label = { Text("Username / Email") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { showPass = !showPass }) {
                                Text(if (showPass) "Hide" else "Show")
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (host.isNotBlank() && user.isNotBlank()) {
                            if (currentEdit != null) {
                                onUpdateCredential(currentEdit.id, host.trim(), user.trim(), pass)
                            } else {
                                onAddCredential(host.trim(), user.trim(), pass)
                            }
                        }
                        showAddCredDialog = false
                        editingCred = null
                    },
                    enabled = host.isNotBlank() && user.isNotBlank(),
                    shape = CircleShape
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddCredDialog = false
                    editingCred = null
                }) { Text("Cancel") }
            }
        )
    }

    if (showAddScriptDialog) {
        var name by remember { mutableStateOf("") }
        var pattern by remember { mutableStateOf("*") }
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddScriptDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("New user script") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(pattern, { pattern = it }, label = { Text("Host match (* for all)") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(code, { code = it }, label = { Text("JavaScript") }, maxLines = 5, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank() && code.isNotBlank()) onAddUserScript(name.trim(), pattern.trim(), code)
                        showAddScriptDialog = false
                    },
                    enabled = name.isNotBlank() && code.isNotBlank(),
                    shape = CircleShape
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddScriptDialog = false }) { Text("Cancel") } }
        )
    }

    if (showPasteBackupDialog) {
        AlertDialog(
            onDismissRequest = { showPasteBackupDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Paste Backup JSON") },
            text = {
                OutlinedTextField(
                    value = backupText,
                    onValueChange = { backupText = it },
                    label = { Text("JSON payload") },
                    maxLines = 8,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val found = onInspectBackupCategories(backupText)
                        if (found == null) {
                            Toast.makeText(context, "Invalid JSON format", Toast.LENGTH_SHORT).show()
                        } else {
                            showPasteBackupDialog = false
                            backupAvailableCategories = if (found.isEmpty()) BackupCategory.entries.toSet() else found
                            backupSelectedCategories = backupAvailableCategories
                            backupDialogIsExport = false
                            backupStatus = "Select what to import"
                            showBackupDialog = true
                        }
                    },
                    enabled = backupText.isNotBlank(),
                    shape = CircleShape
                ) { Text("Next") }
            },
            dismissButton = {
                TextButton(onClick = { showPasteBackupDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBackupDialog) {
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(if (backupDialogIsExport) "Export Backup" else "Import Backup")
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (backupStatus.isNotBlank()) {
                        Text(
                            text = backupStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { backupSelectedCategories = backupAvailableCategories }
                        ) { Text("Select all") }
                        TextButton(
                            onClick = { backupSelectedCategories = emptySet() }
                        ) { Text("None") }
                    }
                    BackupCategory.entries.forEach { cat ->
                        val available = backupDialogIsExport || cat in backupAvailableCategories
                        val checked = available && cat in backupSelectedCategories
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = available) {
                                    backupSelectedCategories = if (checked) {
                                        backupSelectedCategories - cat
                                    } else {
                                        backupSelectedCategories + cat
                                    }
                                }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                enabled = available,
                                onCheckedChange = { isChecked ->
                                    backupSelectedCategories = if (isChecked) {
                                        backupSelectedCategories + cat
                                    } else {
                                        backupSelectedCategories - cat
                                    }
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (available) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    }
                                )
                                Text(
                                    text = if (available) cat.description else "Not present in this backup",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (available) 1f else 0.45f)
                                )
                            }
                        }
                    }
                    if (backupDialogIsExport) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                onExportBackupJson(backupSelectedCategories) { json ->
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Breeze Backup", json))
                                    Toast.makeText(context, "Backup copied to clipboard", Toast.LENGTH_SHORT).show()
                                    showBackupDialog = false
                                }
                            },
                            enabled = backupSelectedCategories.isNotEmpty(),
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Copy JSON to clipboard")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (backupDialogIsExport) {
                            onExportBackupJson(backupSelectedCategories) { json ->
                                pendingExportJson = json
                                showBackupDialog = false
                                exportBackupLauncher.launch("breeze_backup_${System.currentTimeMillis()}.json")
                            }
                        } else {
                            val ok = onImportBackupJson(backupText, backupSelectedCategories)
                            Toast.makeText(
                                context,
                                if (ok) "Selected backup items imported" else "Invalid backup data",
                                Toast.LENGTH_SHORT
                            ).show()
                            if (ok) showBackupDialog = false
                        }
                    },
                    enabled = backupSelectedCategories.isNotEmpty(),
                    shape = CircleShape
                ) {
                    Text(if (backupDialogIsExport) "Export file" else "Import selected")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackupDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCustomEngineDialog) {
        var nameInput by remember { mutableStateOf(extraSettings.customSearchName) }
        var urlInput by remember { mutableStateOf(extraSettings.customSearchUrlTemplate) }
        AlertDialog(
            onDismissRequest = { showCustomEngineDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Custom Search Engine") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Name") },
                        placeholder = { Text("My Search") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Search URL template") },
                        placeholder = { Text("https://example.com/search?q=%s") },
                        supportingText = { Text("Use %s where the search query should go") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmedUrl = urlInput.trim()
                        if (trimmedUrl.isNotBlank()) {
                            onUpdateExtraSettings(
                                extraSettings.copy(
                                    customSearchName = nameInput.trim().ifBlank { "Custom" },
                                    customSearchUrlTemplate = trimmedUrl
                                )
                            )
                            onSelectSearchEngine(SearchEngine.CUSTOM)
                        }
                        showCustomEngineDialog = false
                    },
                    enabled = urlInput.isNotBlank(),
                    shape = CircleShape
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomEngineDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showToolbarActionDialog) {
        AlertDialog(
            onDismissRequest = { showToolbarActionDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Toolbar long-press action") },
            text = {
                Column {
                    TOOLBAR_LONG_PRESS_OPTIONS.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateExtraSettings(extraSettings.copy(longPressToolbarAction = option))
                                    showToolbarActionDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = extraSettings.longPressToolbarAction == option,
                                onClick = {
                                    onUpdateExtraSettings(extraSettings.copy(longPressToolbarAction = option))
                                    showToolbarActionDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(option, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showToolbarActionDialog = false }) { Text("Close") }
            }
        )
    }

    editingShortcut?.let { action ->
        var comboInput by remember(action) {
            mutableStateOf(extraSettings.keyboardShortcuts[action.id] ?: action.defaultCombo)
        }
        AlertDialog(
            onDismissRequest = { editingShortcut = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(action.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = comboInput,
                        onValueChange = { comboInput = it },
                        label = { Text("Shortcut combo") },
                        placeholder = { Text(action.defaultCombo) },
                        supportingText = { Text("Examples: Ctrl+K, Ctrl+Shift+T, Alt+Left") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = { comboInput = action.defaultCombo }) {
                        Text("Use default (${action.defaultCombo})")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = comboInput.trim().ifBlank { action.defaultCombo }
                        val updated = extraSettings.keyboardShortcuts.toMutableMap().apply {
                            put(action.id, cleaned)
                        }
                        onUpdateExtraSettings(extraSettings.copy(keyboardShortcuts = updated))
                        editingShortcut = null
                    },
                    shape = CircleShape
                ) { Text("Assign") }
            },
            dismissButton = {
                TextButton(onClick = { editingShortcut = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) { content() }
        }
    }
}

@Composable
private fun SettingsOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leading != null) {
                leading()
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RadioButton(selected = selected, onClick = onClick)
        }
        if (showDivider) {
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    showDivider: Boolean
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
        if (showDivider) {
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        if (showDivider) {
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun SettingsInfoRow(title: String, value: String, showDivider: Boolean) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showDivider) {
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun SettingsSliderRow(
    title: String,
    subtitle: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    showDivider: Boolean = true
) {
    Column {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(valueLabel, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(value = value, onValueChange = onValueChange, valueRange = range)
        }
        if (showDivider) {
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

private fun formatTreeUriDisplay(uri: Uri): String {
    val last = uri.lastPathSegment.orEmpty()
    if (last.startsWith("primary:")) {
        return "/storage/emulated/0/" + last.removePrefix("primary:").trimStart('/')
    }
    if (last.contains(':')) {
        val parts = last.split(':', limit = 2)
        if (parts.size == 2 && parts[1].isNotBlank()) {
            return "${parts[0]}/${parts[1]}"
        }
    }
    return last.ifBlank { uri.toString() }
}
