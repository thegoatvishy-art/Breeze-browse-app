package app.breeze.browser.ui.panels

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import app.breeze.browser.ui.theme.ColorPaletteEngine
import app.breeze.browser.ui.theme.CustomPalettePickerDialog
import app.breeze.browser.R
import app.breeze.browser.browser.AdBlocker
import app.breeze.browser.browser.adblock.AdBlockCustomConfig
import app.breeze.browser.browser.adblock.AdBlockPreset
import app.breeze.browser.browser.adblock.AdBlockSubscriptionCategory
import app.breeze.browser.browser.adblock.AdBlockSubscriptionSource
import app.breeze.browser.browser.adblock.FilterSubscriptionManager
import app.breeze.browser.browser.privacy.PermissionDecision
import app.breeze.browser.browser.privacy.PrivacySettingsConfig
import app.breeze.browser.browser.privacy.PrivacyStatsSnapshot
import app.breeze.browser.browser.privacy.PrivacySubSection
import app.breeze.browser.browser.privacy.SiteEntrySummary
import app.breeze.browser.browser.privacy.SitePermissionRecord
import app.breeze.browser.browser.privacy.SitePermissionType
import app.breeze.browser.browser.privacy.SiteSettingsPolicyConfig
import app.breeze.browser.browser.privacy.SiteSettingsSubSection
import app.breeze.browser.browser.security.PasswordSecurityHelper
import app.breeze.browser.browser.security.PasswordStrength
import app.breeze.browser.browser.security.VaultStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import app.breeze.browser.data.AppUpdateInfo
import app.breeze.browser.data.BackupCategory
import app.breeze.browser.data.BlockedElementRule
import app.breeze.browser.data.BrowserProfile
import app.breeze.browser.data.BrowserShortcutAction
import app.breeze.browser.data.ContextMenuOption
import app.breeze.browser.data.CrashDiagnosticsLogger
import app.breeze.browser.data.CustomizationSubSection
import app.breeze.browser.data.DownloadSettingsState
import app.breeze.browser.data.DuplicatePolicy
import app.breeze.browser.data.ExtraSettingsState
import app.breeze.browser.data.FavoriteIconStyle
import app.breeze.browser.data.GrabberSortOrder
import app.breeze.browser.data.HomeCustomizationState
import app.breeze.browser.data.HomeShortcutId
import app.breeze.browser.data.MaterialColorPalette
import app.breeze.browser.browser.security.BreezeAutofillService
import app.breeze.browser.browser.security.PasswordPinManager
import app.breeze.browser.browser.security.PasswordUnlockMethod
import app.breeze.browser.browser.security.PinVerificationResult
import app.breeze.browser.data.PROFILE_WALLPAPER_PRESETS
import app.breeze.browser.data.PasswordSubSection
import app.breeze.browser.data.ProfileMediaHelper
import app.breeze.browser.data.SavedCredential
import app.breeze.browser.data.SearchBarDisplayMode
import app.breeze.browser.data.SearchBarSwipeAction
import app.breeze.browser.data.SearchEngine
import app.breeze.browser.data.SettingsSection
import app.breeze.browser.data.SideWindowCustomizationState
import app.breeze.browser.data.SideWindowOption
import app.breeze.browser.data.SideWindowShortcutId
import app.breeze.browser.data.SideWindowShortcutLayout
import app.breeze.browser.data.SiteConfig
import app.breeze.browser.data.TabSwitcherStyle
import app.breeze.browser.ui.components.PasswordPinSetupDialog
import app.breeze.browser.ui.components.PasswordPinUnlockDialog
import app.breeze.browser.ui.components.ProfileAuthHelper
import app.breeze.browser.ui.components.openSystemScreenLockSettings
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.zIndex
import app.breeze.browser.data.TRANSLATE_LANGUAGES
import app.breeze.browser.data.ThemeMode
import app.breeze.browser.data.TileLayoutStyle
import app.breeze.browser.data.ToolbarCustomizationState
import app.breeze.browser.data.ToolbarIconId
import app.breeze.browser.data.ToolbarQuickShortcut
import app.breeze.browser.data.ToolbarStyle
import app.breeze.browser.data.UserAgentMode
import app.breeze.browser.data.UserScriptEntry
import app.breeze.browser.data.assignToolbarLongPressShortcut
import app.breeze.browser.data.defaultKeyboardShortcuts
import app.breeze.browser.data.defaultToolbarLongPressShortcuts
import app.breeze.browser.data.resolveToolbarLongPressShortcut
import app.breeze.browser.ui.components.AnalogClockTimeDialog
import app.breeze.browser.ui.components.BreezeIcons
import app.breeze.browser.browser.ProfileWebViewManager
import app.breeze.browser.ui.components.ProfileAvatarBadge
import app.breeze.browser.ui.components.ReorderableItemContainer
import app.breeze.browser.ui.components.SearchEngineIcon
import app.breeze.browser.ui.components.ToolbarIconPreviewGlyph
import app.breeze.browser.ui.components.ToolbarQuickShortcutIcon
import app.breeze.browser.ui.components.formatTime12h
import app.breeze.browser.ui.components.rememberReorderableSectionState
import app.breeze.browser.ui.components.reorderableListContainer

/**
 * Exact 14-item Settings structure with a bottom floating pill-style search bar
 * (with round search icon button) and direct deep-linking to Downloads / Grabber / Customizations.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPanel(
    initialSection: SettingsSection? = null,
    initialCustomizationSub: CustomizationSubSection? = null,
    initialSiteSub: SiteSettingsSubSection? = null,
    initialSiteHost: String? = null,
    scrollToGrabber: Boolean = false,
    scrollToVideoPlayer: Boolean = false,
    scrollToTranslate: Boolean = false,
    scrollToAdBlockAlerts: Boolean = false,
    scrollToSavedElements: Boolean = false,
    profiles: List<BrowserProfile>,
    activeProfile: BrowserProfile,
    toolbarStyle: ToolbarStyle,
    searchEngine: SearchEngine,
    themeMode: ThemeMode,
    useDynamicColor: Boolean,
    dynamicBgTintEnabled: Boolean = true,
    dynamicBgTintIntensity: Float = 1.0f,
    colorPalette: MaterialColorPalette,
    customAccentSeed: Long = ColorPaletteEngine.DEFAULT_CUSTOM_SEED_ARGB,
    forceDarkWeb: Boolean,
    textZoomPercent: Int,
    globalDesktopMode: Boolean,
    httpsOnlyMode: Boolean,
    globalJsEnabled: Boolean,
    privacyConfig: PrivacySettingsConfig = PrivacySettingsConfig(),
    privacyStats: PrivacyStatsSnapshot = PrivacyStatsSnapshot(),
    adBlockEnabled: Boolean,
    adBlockPreset: AdBlockPreset = AdBlockPreset.AGGRESSIVE,
    previousAdBlockPreset: AdBlockPreset? = null,
    adBlockCustomConfig: AdBlockCustomConfig = AdBlockCustomConfig(),
    remoteSubscriptions: List<AdBlockSubscriptionSource> = emptyList(),
    isUpdatingSubscriptions: Boolean = false,
    subscriptionUpdateProgress: FilterSubscriptionManager.UpdateProgress? = null,
    downloadingSubscriptionIds: Set<String> = emptySet(),
    subscriptionProgressMap: Map<String, FilterSubscriptionManager.UpdateProgress> = emptyMap(),
    temporaryDisabledAdBlockHosts: Set<String> = emptySet(),
    blockedAdsCount: Long,
    customFilterDomains: List<String>,
    currentSiteHost: String,
    currentSiteConfig: SiteConfig?,
    siteConfigs: Map<String, SiteConfig> = emptyMap(),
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
    onToggleDynamicBgTint: (Boolean) -> Unit = {},
    onDynamicBgTintIntensityChange: (Float) -> Unit = {},
    onSelectColorPalette: (MaterialColorPalette) -> Unit,
    onUpdateCustomAccentSeed: (Long) -> Unit = {},
    onToggleForceDarkWeb: (Boolean) -> Unit,
    onOpenTextSize: () -> Unit,
    onToggleGlobalDesktopMode: (Boolean) -> Unit,
    onOpenSavedPages: () -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onUpdatePrivacyConfig: (PrivacySettingsConfig) -> Unit = {},
    onResetPrivacyStats: () -> Unit = {},
    onOpenPasswordsSection: () -> Unit = {},
    onToggleGlobalJs: (Boolean) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onSelectAdBlockPreset: (AdBlockPreset) -> Unit = {},
    onRestorePreviousAdBlockPreset: () -> Unit = {},
    onUpdateAdBlockCustomConfig: (AdBlockCustomConfig) -> Unit = {},
    onToggleRemoteSubscription: (String, Boolean) -> Unit = { _, _ -> },
    onUpdateRemoteSubscription: (String) -> Unit = {},
    onUpdateAllSubscriptions: () -> Unit = {},
    onEnableAllSubscriptions: () -> Unit = {},
    onAddCustomSubscriptionUrl: (String, String) -> Unit = { _, _ -> },
    onRemoveRemoteSubscription: (String) -> Unit = {},
    onRollbackRemoteSubscription: (String) -> Unit = {},
    onResumeTemporaryDisabledSite: (String) -> Unit = {},
    onResetFilterConfig: () -> Unit = {},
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
    onUpdateActiveProfileWallpaper: (wallpaperPath: String, wallpaperPreset: String) -> Unit = { _, _ -> },
    onUpdateHiddenContextOptions: (Set<ContextMenuOption>) -> Unit = {},
    onUpdateSideWindowCustomization: (SideWindowCustomizationState) -> Unit = {},
    onUpdateToolbarCustomization: (ToolbarCustomizationState) -> Unit = {},
    onSelectTabSwitcherStyle: (TabSwitcherStyle) -> Unit = {},
    onAddCredential: (host: String, username: String, password: String) -> Unit,
    onUpdateCredential: (id: String, host: String, username: String, password: String) -> Unit = { _, _, _, _ -> },
    onDeleteCredential: (String) -> Unit,
    onDeleteAllCredentials: () -> Unit = {},
    onImportCredentials: (List<SavedCredential>) -> Int = { 0 },
    vaultStatus: VaultStatus = VaultStatus.EMPTY,
    vaultErrorMessage: String? = null,
    onResetInvalidatedVault: () -> Unit = {},
    passwordUnlockMethod: PasswordUnlockMethod = PasswordUnlockMethod.NONE,
    customPasswordPinLength: Int = PasswordPinManager.MIN_PIN_LENGTH,
    onSetCustomPasswordPin: (String) -> Boolean = { false },
    onSelectDeviceAuthMethod: () -> Unit = {},
    onVerifyCustomPasswordPin: (String) -> PinVerificationResult = {
        PinVerificationResult(success = false, errorMessage = "PIN verification unavailable")
    },
    onGetPasswordPinLockoutMs: () -> Long = { 0L },
    lastCleanupAtMs: Long = 0L,
    onAddUserScript: (name: String, pattern: String, code: String) -> Unit,
    onToggleUserScript: (String) -> Unit,
    onDeleteUserScript: (String) -> Unit,
    onClearBrowsingData: () -> Unit,
    allSites: List<SiteEntrySummary> = emptyList(),
    permissionRecords: List<SitePermissionRecord> = emptyList(),
    sitePolicy: SiteSettingsPolicyConfig = SiteSettingsPolicyConfig(),
    incognitoTabCount: Int = 0,
    onUpdateSitePolicy: (SiteSettingsPolicyConfig) -> Unit = {},
    onUpdateSiteConfig: (String, (SiteConfig) -> SiteConfig) -> Unit = { _, _ -> },
    onSetSitePermission: (String, SitePermissionType, PermissionDecision) -> Unit = { _, _, _ -> },
    onResetSitePermissions: (String) -> Unit = {},
    onResetAllSitePermissions: () -> Unit = {},
    onClearSiteData: (String) -> Unit = {},
    onDeleteSiteCookiesBestEffort: (String) -> Unit = {},
    onResetSiteSettings: (String) -> Unit = {},
    onOpenSiteUrl: (String) -> Unit = {},
    onEndPrivateSession: () -> Unit = {},
    installedAppsCount: Int = 0,
    onOpenInstalledApps: () -> Unit = {},
    onRefreshAllSites: () -> Unit = {},
    onOpenAbout: () -> Unit,
    onOpenDonate: () -> Unit = onOpenAbout,
    onOpenAboutUrl: (String) -> Unit = {},
    initialUpdateInfo: AppUpdateInfo? = null,
    onUpdateInfoFound: (AppUpdateInfo) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }
    var searchCustomSub by remember(initialCustomizationSub) { mutableStateOf(initialCustomizationSub) }
    var searchPrivacySub by remember { mutableStateOf<PrivacySubSection?>(null) }
    var searchSiteSub by remember(initialSiteSub) { mutableStateOf(initialSiteSub) }
    var searchQuery by remember { mutableStateOf("") }
    var donateScrollToken by remember { mutableIntStateOf(0) }
    val rootListState = rememberLazyListState()
    val dualPaneListState = rememberLazyListState()

    val isSearching = searchQuery.trim().isNotEmpty()
    val matchedSearchEntries = remember(searchQuery) {
        if (searchQuery.trim().isEmpty()) emptyList() else SettingsSearchIndex.search(searchQuery)
    }
    val listSections = SettingsSection.entries
    val showDonationTile = !isSearching

    fun openSearchEntry(entry: SettingsSearchEntry, isDualPaneMode: Boolean) {
        if (entry.opensDonate) {
            if (isDualPaneMode) {
                activeSection = SettingsSection.ABOUT
                donateScrollToken++
            } else {
                onOpenDonate()
            }
            return
        }
        if (entry.section == SettingsSection.ABOUT && !isDualPaneMode) {
            onOpenAbout()
            return
        }
        searchCustomSub = entry.customizationSub
        searchPrivacySub = entry.privacySub
        searchSiteSub = entry.siteSub
        activeSection = entry.section
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isDualPane = maxWidth >= 600.dp

        if (isDualPane) {
            val selectedSection = activeSection ?: initialSection ?: SettingsSection.PROFILES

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
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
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
                            actions = {
                                DevelopmentNoticeBadge(modifier = Modifier.padding(end = 8.dp))
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                ) { leftPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = leftPadding.calculateTopPadding())
                    ) {
                        LazyColumn(
                            state = dualPaneListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (showDonationTile) {
                                item {
                                    DonationHighlightTile(
                                        compact = true,
                                        onClick = {
                                            activeSection = SettingsSection.ABOUT
                                            donateScrollToken++
                                        }
                                    )
                                }
                            }
                            item {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        if (isSearching) {
                                            matchedSearchEntries.forEachIndexed { idx, entry ->
                                                val isSelected = entry.section == selectedSection &&
                                                    entry.customizationSub == searchCustomSub &&
                                                    entry.privacySub == searchPrivacySub &&
                                                    entry.siteSub == searchSiteSub
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .background(
                                                            if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                                            else Color.Transparent
                                                        )
                                                        .clickable { openSearchEntry(entry, isDualPaneMode = true) }
                                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    SectionIconBadge(entry.section)
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = entry.title,
                                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                            color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${entry.categoryLabel} · ${entry.subtitle}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                if (idx < matchedSearchEntries.lastIndex) {
                                                    HorizontalDivider(
                                                        thickness = 0.5.dp,
                                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                                        modifier = Modifier.padding(start = 60.dp, end = 14.dp)
                                                    )
                                                }
                                            }
                                            if (matchedSearchEntries.isEmpty()) {
                                                Text(
                                                    text = "No matching settings for \"$searchQuery\".",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(16.dp)
                                                )
                                            }
                                        } else {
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
                                                            searchCustomSub = null
                                                            searchPrivacySub = null
                                                            searchSiteSub = null
                                                            activeSection = section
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
                                        }
                                    }
                                }
                            }
                        }

                        // Floating search bar over left pane with no opaque backing layout
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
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
                    AnimatedContent(
                        targetState = selectedSection,
                        transitionSpec = {
                            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 20 }) togetherWith
                                fadeOut(tween(140))
                        },
                        label = "settings_dual_pane_detail"
                    ) { targetSec ->
                    if (targetSec == SettingsSection.ABOUT) {
                        AboutPanel(
                            onOpenUrl = onOpenAboutUrl,
                            onBack = onBack,
                            initialUpdateInfo = initialUpdateInfo,
                            onUpdateInfoFound = onUpdateInfoFound,
                            showBackButton = false,
                            scrollToDonateToken = donateScrollToken
                        )
                    } else {
                    SettingsSubScreen(
                        section = targetSec,
                        initialCustomizationSub = if (targetSec == SettingsSection.CUSTOMIZATION) searchCustomSub else null,
                        initialPrivacySub = if (targetSec == SettingsSection.PRIVACY) searchPrivacySub else null,
                        initialSiteSub = if (targetSec == SettingsSection.SITE_SETTINGS) searchSiteSub else null,
                        initialSiteHost = if (targetSec == SettingsSection.SITE_SETTINGS) initialSiteHost else null,
                        showBackButton = false,
                        scrollToGrabber = scrollToGrabber && targetSec == SettingsSection.DOWNLOADS,
                        scrollToVideoPlayer = scrollToVideoPlayer && targetSec == SettingsSection.GENERAL,
                        scrollToTranslate = scrollToTranslate && targetSec == SettingsSection.GENERAL,
                        scrollToAdBlockAlerts = scrollToAdBlockAlerts && targetSec == SettingsSection.AD_BLOCKING,
                        scrollToSavedElements = scrollToSavedElements && targetSec == SettingsSection.AD_BLOCKING,
                        profiles = profiles,
                        activeProfile = activeProfile,
                        toolbarStyle = toolbarStyle,
                        searchEngine = searchEngine,
                        themeMode = themeMode,
                        useDynamicColor = useDynamicColor,
                        dynamicBgTintEnabled = dynamicBgTintEnabled,
                        dynamicBgTintIntensity = dynamicBgTintIntensity,
                        colorPalette = colorPalette,
                        customAccentSeed = customAccentSeed,
                        forceDarkWeb = forceDarkWeb,
                        textZoomPercent = textZoomPercent,
                        globalDesktopMode = globalDesktopMode,
                        httpsOnlyMode = httpsOnlyMode,
                        globalJsEnabled = globalJsEnabled,
                        privacyConfig = privacyConfig,
                        privacyStats = privacyStats,
                        adBlockEnabled = adBlockEnabled,
                        adBlockPreset = adBlockPreset,
                        previousAdBlockPreset = previousAdBlockPreset,
                        adBlockCustomConfig = adBlockCustomConfig,
                        remoteSubscriptions = remoteSubscriptions,
                        isUpdatingSubscriptions = isUpdatingSubscriptions,
                        subscriptionUpdateProgress = subscriptionUpdateProgress,
                        downloadingSubscriptionIds = downloadingSubscriptionIds,
                        subscriptionProgressMap = subscriptionProgressMap,
                        temporaryDisabledAdBlockHosts = temporaryDisabledAdBlockHosts,
                        blockedAdsCount = blockedAdsCount,
                        customFilterDomains = customFilterDomains,
                        currentSiteHost = currentSiteHost,
                        currentSiteConfig = currentSiteConfig,
                        siteConfigs = siteConfigs,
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
                        onToggleDynamicBgTint = onToggleDynamicBgTint,
                        onDynamicBgTintIntensityChange = onDynamicBgTintIntensityChange,
                        onSelectColorPalette = onSelectColorPalette,
                        onUpdateCustomAccentSeed = onUpdateCustomAccentSeed,
                        onToggleForceDarkWeb = onToggleForceDarkWeb,
                        onOpenTextSize = onOpenTextSize,
                        onToggleGlobalDesktopMode = onToggleGlobalDesktopMode,
                        onOpenSavedPages = onOpenSavedPages,
                        onToggleHttpsOnly = onToggleHttpsOnly,
                        onUpdatePrivacyConfig = onUpdatePrivacyConfig,
                        onResetPrivacyStats = onResetPrivacyStats,
                        onOpenPasswordsSection = { activeSection = SettingsSection.PASSWORDS; onOpenPasswordsSection() },
                        onOpenSiteSettingsSection = { activeSection = SettingsSection.SITE_SETTINGS },
                        onToggleGlobalJs = onToggleGlobalJs,
                        onToggleAdBlock = onToggleAdBlock,
                        onSelectAdBlockPreset = onSelectAdBlockPreset,
                        onRestorePreviousAdBlockPreset = onRestorePreviousAdBlockPreset,
                        onUpdateAdBlockCustomConfig = onUpdateAdBlockCustomConfig,
                        onToggleRemoteSubscription = onToggleRemoteSubscription,
                        onUpdateRemoteSubscription = onUpdateRemoteSubscription,
                        onUpdateAllSubscriptions = onUpdateAllSubscriptions,
                        onEnableAllSubscriptions = onEnableAllSubscriptions,
                        onAddCustomSubscriptionUrl = onAddCustomSubscriptionUrl,
                        onRemoveRemoteSubscription = onRemoveRemoteSubscription,
                        onRollbackRemoteSubscription = onRollbackRemoteSubscription,
                        onResumeTemporaryDisabledSite = onResumeTemporaryDisabledSite,
                        onResetFilterConfig = onResetFilterConfig,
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
                        onUpdateActiveProfileWallpaper = onUpdateActiveProfileWallpaper,
                        onUpdateHiddenContextOptions = onUpdateHiddenContextOptions,
                        onUpdateSideWindowCustomization = onUpdateSideWindowCustomization,
                        onUpdateToolbarCustomization = onUpdateToolbarCustomization,
                        onSelectTabSwitcherStyle = onSelectTabSwitcherStyle,
                        onAddCredential = onAddCredential,
                        onUpdateCredential = onUpdateCredential,
                        onDeleteCredential = onDeleteCredential,
                        onDeleteAllCredentials = onDeleteAllCredentials,
                        onImportCredentials = onImportCredentials,
                        vaultStatus = vaultStatus,
                        vaultErrorMessage = vaultErrorMessage,
                        onResetInvalidatedVault = onResetInvalidatedVault,
                        passwordUnlockMethod = passwordUnlockMethod,
                        customPasswordPinLength = customPasswordPinLength,
                        onSetCustomPasswordPin = onSetCustomPasswordPin,
                        onSelectDeviceAuthMethod = onSelectDeviceAuthMethod,
                        onVerifyCustomPasswordPin = onVerifyCustomPasswordPin,
                        onGetPasswordPinLockoutMs = onGetPasswordPinLockoutMs,
                        lastCleanupAtMs = lastCleanupAtMs,
                        onAddUserScript = onAddUserScript,
                        onToggleUserScript = onToggleUserScript,
                        onDeleteUserScript = onDeleteUserScript,
                        onClearBrowsingData = onClearBrowsingData,
                        allSites = allSites,
                        permissionRecords = permissionRecords,
                        sitePolicy = sitePolicy,
                        incognitoTabCount = incognitoTabCount,
                        onUpdateSitePolicy = onUpdateSitePolicy,
                        onUpdateSiteConfig = onUpdateSiteConfig,
                        onSetSitePermission = onSetSitePermission,
                        onResetSitePermissions = onResetSitePermissions,
                        onResetAllSitePermissions = onResetAllSitePermissions,
                        onClearSiteData = onClearSiteData,
                        onDeleteSiteCookiesBestEffort = onDeleteSiteCookiesBestEffort,
                        onResetSiteSettings = onResetSiteSettings,
                        onOpenSiteUrl = onOpenSiteUrl,
                        onEndPrivateSession = onEndPrivateSession,
                        installedAppsCount = installedAppsCount,
                        onOpenInstalledApps = onOpenInstalledApps,
                        onRefreshAllSites = onRefreshAllSites,
                        onBack = onBack
                    )
                    }
                    }
                }
            }
            return@BoxWithConstraints
        }

        val rootBackProgress = remember { Animatable(0f) }
        var rootBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
        val backScope = rememberCoroutineScope()

        PredictiveBackHandler(enabled = activeSection != null) { progress ->
            try {
                progress.collect { event ->
                    rootBackEdge = event.swipeEdge
                    rootBackProgress.snapTo(event.progress.coerceIn(0f, 1f))
                }
                rootBackProgress.snapTo(0f)
                searchCustomSub = null
                searchPrivacySub = null
                searchSiteSub = null
                activeSection = null
            } catch (_: CancellationException) {
                backScope.launch {
                    rootBackProgress.animateTo(
                        0f,
                        spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
                    )
                }
            }
        }

        val currentSection = activeSection
        Box(modifier = Modifier.fillMaxSize()) {
        val showUnderlayRoot = currentSection != null && rootBackProgress.value > 0.001f
        if (showUnderlayRoot) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = rootBackProgress.value
                        alpha = 0.55f + 0.45f * p
                        val sign = if (rootBackEdge == BackEventCompat.EDGE_RIGHT) 1f else -1f
                        translationX = sign * (1f - p) * (-size.width * 0.08f)
                    }
            ) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    topBar = {
                        TopAppBar(
                            title = { Text("Settings", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                            navigationIcon = {
                                IconButton(onClick = onBack) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                        )
                    }
                ) { underlayPad ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(underlayPad),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    SettingsSection.entries.forEachIndexed { idx, section ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (section == SettingsSection.PROFILES) {
                                                ProfileAvatarBadge(profile = activeProfile, size = 36.dp, showLockBadge = true)
                                            } else {
                                                SectionIconBadge(section)
                                            }
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(section.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                                                Text(section.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        if (idx < SettingsSection.entries.lastIndex) {
                                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(start = 66.dp, end = 16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedContent(
            targetState = activeSection,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = if (activeSection != null) rootBackProgress.value else 0f
                    if (p > 0.001f) {
                        val sign = if (rootBackEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                        translationX = sign * p * size.width * 0.24f
                        val s = 1f - 0.06f * p
                        scaleX = s
                        scaleY = s
                        shape = RoundedCornerShape((24f * p).dp)
                        clip = true
                        shadowElevation = 18f * p
                    }
                },
            transitionSpec = {
                val enteringSub = initialState == null && targetState != null
                if (enteringSub) {
                    (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 6 } + fadeOut(tween(160)))
                } else {
                    (slideInHorizontally(tween(250, easing = FastOutSlowInEasing)) { -it / 5 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 3 } + fadeOut(tween(170)))
                }
            },
            label = "settings_mobile_section"
        ) { currentSection ->
        if (currentSection != null) {
            SettingsSubScreen(
                section = currentSection,
                initialCustomizationSub = if (currentSection == SettingsSection.CUSTOMIZATION) searchCustomSub else null,
                initialPrivacySub = if (currentSection == SettingsSection.PRIVACY) searchPrivacySub else null,
                initialSiteSub = if (currentSection == SettingsSection.SITE_SETTINGS) searchSiteSub else null,
                initialSiteHost = if (currentSection == SettingsSection.SITE_SETTINGS) initialSiteHost else null,
                showBackButton = true,
                scrollToGrabber = scrollToGrabber && currentSection == SettingsSection.DOWNLOADS,
                scrollToVideoPlayer = scrollToVideoPlayer && currentSection == SettingsSection.GENERAL,
                scrollToTranslate = scrollToTranslate && currentSection == SettingsSection.GENERAL,
                scrollToAdBlockAlerts = scrollToAdBlockAlerts && currentSection == SettingsSection.AD_BLOCKING,
                scrollToSavedElements = scrollToSavedElements && currentSection == SettingsSection.AD_BLOCKING,
                profiles = profiles,
                activeProfile = activeProfile,
                toolbarStyle = toolbarStyle,
                searchEngine = searchEngine,
                themeMode = themeMode,
                useDynamicColor = useDynamicColor,
                dynamicBgTintEnabled = dynamicBgTintEnabled,
                dynamicBgTintIntensity = dynamicBgTintIntensity,
                colorPalette = colorPalette,
                customAccentSeed = customAccentSeed,
                forceDarkWeb = forceDarkWeb,
                textZoomPercent = textZoomPercent,
                globalDesktopMode = globalDesktopMode,
                httpsOnlyMode = httpsOnlyMode,
                globalJsEnabled = globalJsEnabled,
                privacyConfig = privacyConfig,
                privacyStats = privacyStats,
                adBlockEnabled = adBlockEnabled,
                adBlockPreset = adBlockPreset,
                previousAdBlockPreset = previousAdBlockPreset,
                adBlockCustomConfig = adBlockCustomConfig,
                remoteSubscriptions = remoteSubscriptions,
                isUpdatingSubscriptions = isUpdatingSubscriptions,
                subscriptionUpdateProgress = subscriptionUpdateProgress,
                downloadingSubscriptionIds = downloadingSubscriptionIds,
                subscriptionProgressMap = subscriptionProgressMap,
                temporaryDisabledAdBlockHosts = temporaryDisabledAdBlockHosts,
                blockedAdsCount = blockedAdsCount,
                customFilterDomains = customFilterDomains,
                currentSiteHost = currentSiteHost,
                currentSiteConfig = currentSiteConfig,
                siteConfigs = siteConfigs,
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
                onToggleDynamicBgTint = onToggleDynamicBgTint,
                onDynamicBgTintIntensityChange = onDynamicBgTintIntensityChange,
                onSelectColorPalette = onSelectColorPalette,
                onUpdateCustomAccentSeed = onUpdateCustomAccentSeed,
                onToggleForceDarkWeb = onToggleForceDarkWeb,
                onOpenTextSize = onOpenTextSize,
                onToggleGlobalDesktopMode = onToggleGlobalDesktopMode,
                onOpenSavedPages = onOpenSavedPages,
                onToggleHttpsOnly = onToggleHttpsOnly,
                onUpdatePrivacyConfig = onUpdatePrivacyConfig,
                onResetPrivacyStats = onResetPrivacyStats,
                onOpenPasswordsSection = { activeSection = SettingsSection.PASSWORDS; onOpenPasswordsSection() },
                onOpenSiteSettingsSection = { activeSection = SettingsSection.SITE_SETTINGS },
                onToggleGlobalJs = onToggleGlobalJs,
                onToggleAdBlock = onToggleAdBlock,
                onSelectAdBlockPreset = onSelectAdBlockPreset,
                onRestorePreviousAdBlockPreset = onRestorePreviousAdBlockPreset,
                onUpdateAdBlockCustomConfig = onUpdateAdBlockCustomConfig,
                onToggleRemoteSubscription = onToggleRemoteSubscription,
                onUpdateRemoteSubscription = onUpdateRemoteSubscription,
                onUpdateAllSubscriptions = onUpdateAllSubscriptions,
                onEnableAllSubscriptions = onEnableAllSubscriptions,
                onAddCustomSubscriptionUrl = onAddCustomSubscriptionUrl,
                onRemoveRemoteSubscription = onRemoveRemoteSubscription,
                onRollbackRemoteSubscription = onRollbackRemoteSubscription,
                onResumeTemporaryDisabledSite = onResumeTemporaryDisabledSite,
                onResetFilterConfig = onResetFilterConfig,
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
                onUpdateActiveProfileWallpaper = onUpdateActiveProfileWallpaper,
                onUpdateHiddenContextOptions = onUpdateHiddenContextOptions,
                onUpdateSideWindowCustomization = onUpdateSideWindowCustomization,
                onUpdateToolbarCustomization = onUpdateToolbarCustomization,
                onSelectTabSwitcherStyle = onSelectTabSwitcherStyle,
                onAddCredential = onAddCredential,
                onUpdateCredential = onUpdateCredential,
                onDeleteCredential = onDeleteCredential,
                onDeleteAllCredentials = onDeleteAllCredentials,
                onImportCredentials = onImportCredentials,
                vaultStatus = vaultStatus,
                vaultErrorMessage = vaultErrorMessage,
                onResetInvalidatedVault = onResetInvalidatedVault,
                passwordUnlockMethod = passwordUnlockMethod,
                customPasswordPinLength = customPasswordPinLength,
                onSetCustomPasswordPin = onSetCustomPasswordPin,
                onSelectDeviceAuthMethod = onSelectDeviceAuthMethod,
                onVerifyCustomPasswordPin = onVerifyCustomPasswordPin,
                onGetPasswordPinLockoutMs = onGetPasswordPinLockoutMs,
                lastCleanupAtMs = lastCleanupAtMs,
                onAddUserScript = onAddUserScript,
                onToggleUserScript = onToggleUserScript,
                onDeleteUserScript = onDeleteUserScript,
                onClearBrowsingData = onClearBrowsingData,
                allSites = allSites,
                permissionRecords = permissionRecords,
                sitePolicy = sitePolicy,
                incognitoTabCount = incognitoTabCount,
                onUpdateSitePolicy = onUpdateSitePolicy,
                onUpdateSiteConfig = onUpdateSiteConfig,
                onSetSitePermission = onSetSitePermission,
                onResetSitePermissions = onResetSitePermissions,
                onResetAllSitePermissions = onResetAllSitePermissions,
                onClearSiteData = onClearSiteData,
                onDeleteSiteCookiesBestEffort = onDeleteSiteCookiesBestEffort,
                onResetSiteSettings = onResetSiteSettings,
                onOpenSiteUrl = onOpenSiteUrl,
                onEndPrivateSession = onEndPrivateSession,
                installedAppsCount = installedAppsCount,
                onOpenInstalledApps = onOpenInstalledApps,
                onRefreshAllSites = onRefreshAllSites,
                onBack = {
                    if (initialSection != null) onBack() else activeSection = null
                }
            )
        } else {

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
                actions = {
                    DevelopmentNoticeBadge(modifier = Modifier.padding(end = 12.dp))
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
                state = rootListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showDonationTile) {
                    item {
                        DonationHighlightTile(
                            compact = false,
                            onClick = onOpenDonate
                        )
                    }
                }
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
                            if (isSearching) {
                                matchedSearchEntries.forEachIndexed { idx, entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { openSearchEntry(entry, isDualPaneMode = false) }
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SectionIconBadge(entry.section)
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.title,
                                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                                            )
                                            Text(
                                                text = "${entry.categoryLabel} · ${entry.subtitle}",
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
                                    if (idx < matchedSearchEntries.lastIndex) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                            modifier = Modifier.padding(start = 66.dp, end = 16.dp)
                                        )
                                    }
                                }
                                if (matchedSearchEntries.isEmpty()) {
                                    Text(
                                        text = "No matching settings for \"$searchQuery\".",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(20.dp)
                                    )
                                }
                            } else {
                                listSections.forEachIndexed { idx, section ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (section == SettingsSection.ABOUT) {
                                                    onOpenAbout()
                                                } else {
                                                    searchCustomSub = null
                                                    searchPrivacySub = null
                                                    searchSiteSub = null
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
        SettingsSection.SITE_SETTINGS -> Color(0xFF38BDF8)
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
            SettingsSection.SITE_SETTINGS -> Icon(Icons.Rounded.Settings, null, tint = color, modifier = Modifier.size(19.dp))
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
    initialPrivacySub: PrivacySubSection? = null,
    initialSiteSub: SiteSettingsSubSection? = null,
    initialSiteHost: String? = null,
    showBackButton: Boolean = true,
    scrollToGrabber: Boolean,
    scrollToVideoPlayer: Boolean,
    scrollToTranslate: Boolean = false,
    scrollToAdBlockAlerts: Boolean = false,
    scrollToSavedElements: Boolean = false,
    profiles: List<BrowserProfile>,
    activeProfile: BrowserProfile,
    toolbarStyle: ToolbarStyle,
    searchEngine: SearchEngine,
    themeMode: ThemeMode,
    useDynamicColor: Boolean,
    dynamicBgTintEnabled: Boolean,
    dynamicBgTintIntensity: Float,
    colorPalette: MaterialColorPalette,
    customAccentSeed: Long = ColorPaletteEngine.DEFAULT_CUSTOM_SEED_ARGB,
    forceDarkWeb: Boolean,
    textZoomPercent: Int,
    globalDesktopMode: Boolean,
    httpsOnlyMode: Boolean,
    globalJsEnabled: Boolean,
    privacyConfig: PrivacySettingsConfig,
    privacyStats: PrivacyStatsSnapshot,
    adBlockEnabled: Boolean,
    adBlockPreset: AdBlockPreset,
    previousAdBlockPreset: AdBlockPreset?,
    adBlockCustomConfig: AdBlockCustomConfig,
    remoteSubscriptions: List<AdBlockSubscriptionSource>,
    isUpdatingSubscriptions: Boolean,
    subscriptionUpdateProgress: FilterSubscriptionManager.UpdateProgress?,
    downloadingSubscriptionIds: Set<String>,
    subscriptionProgressMap: Map<String, FilterSubscriptionManager.UpdateProgress>,
    temporaryDisabledAdBlockHosts: Set<String>,
    blockedAdsCount: Long,
    customFilterDomains: List<String>,
    currentSiteHost: String,
    currentSiteConfig: SiteConfig?,
    siteConfigs: Map<String, SiteConfig>,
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
    onToggleDynamicBgTint: (Boolean) -> Unit,
    onDynamicBgTintIntensityChange: (Float) -> Unit,
    onSelectColorPalette: (MaterialColorPalette) -> Unit,
    onUpdateCustomAccentSeed: (Long) -> Unit = {},
    onToggleForceDarkWeb: (Boolean) -> Unit,
    onOpenTextSize: () -> Unit,
    onToggleGlobalDesktopMode: (Boolean) -> Unit,
    onOpenSavedPages: () -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onUpdatePrivacyConfig: (PrivacySettingsConfig) -> Unit,
    onResetPrivacyStats: () -> Unit,
    onOpenPasswordsSection: () -> Unit,
    onOpenSiteSettingsSection: () -> Unit,
    onToggleGlobalJs: (Boolean) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onSelectAdBlockPreset: (AdBlockPreset) -> Unit,
    onRestorePreviousAdBlockPreset: () -> Unit,
    onUpdateAdBlockCustomConfig: (AdBlockCustomConfig) -> Unit,
    onToggleRemoteSubscription: (String, Boolean) -> Unit,
    onUpdateRemoteSubscription: (String) -> Unit,
    onUpdateAllSubscriptions: () -> Unit,
    onEnableAllSubscriptions: () -> Unit,
    onAddCustomSubscriptionUrl: (String, String) -> Unit,
    onRemoveRemoteSubscription: (String) -> Unit,
    onRollbackRemoteSubscription: (String) -> Unit,
    onResumeTemporaryDisabledSite: (String) -> Unit,
    onResetFilterConfig: () -> Unit,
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
    onUpdateActiveProfileWallpaper: (wallpaperPath: String, wallpaperPreset: String) -> Unit = { _, _ -> },
    onUpdateHiddenContextOptions: (Set<ContextMenuOption>) -> Unit,
    onUpdateSideWindowCustomization: (SideWindowCustomizationState) -> Unit,
    onUpdateToolbarCustomization: (ToolbarCustomizationState) -> Unit,
    onSelectTabSwitcherStyle: (TabSwitcherStyle) -> Unit,
    onAddCredential: (String, String, String) -> Unit,
    onUpdateCredential: (String, String, String, String) -> Unit,
    onDeleteCredential: (String) -> Unit,
    onDeleteAllCredentials: () -> Unit,
    onImportCredentials: (List<SavedCredential>) -> Int = { 0 },
    vaultStatus: VaultStatus,
    vaultErrorMessage: String?,
    onResetInvalidatedVault: () -> Unit,
    passwordUnlockMethod: PasswordUnlockMethod = PasswordUnlockMethod.NONE,
    customPasswordPinLength: Int = PasswordPinManager.MIN_PIN_LENGTH,
    onSetCustomPasswordPin: (String) -> Boolean = { false },
    onSelectDeviceAuthMethod: () -> Unit = {},
    onVerifyCustomPasswordPin: (String) -> PinVerificationResult = {
        PinVerificationResult(success = false, errorMessage = "PIN verification unavailable")
    },
    onGetPasswordPinLockoutMs: () -> Long = { 0L },
    lastCleanupAtMs: Long,
    onAddUserScript: (String, String, String) -> Unit,
    onToggleUserScript: (String) -> Unit,
    onDeleteUserScript: (String) -> Unit,
    onClearBrowsingData: () -> Unit,
    allSites: List<SiteEntrySummary> = emptyList(),
    permissionRecords: List<SitePermissionRecord> = emptyList(),
    sitePolicy: SiteSettingsPolicyConfig = SiteSettingsPolicyConfig(),
    incognitoTabCount: Int = 0,
    onUpdateSitePolicy: (SiteSettingsPolicyConfig) -> Unit = {},
    onUpdateSiteConfig: (String, (SiteConfig) -> SiteConfig) -> Unit = { _, _ -> },
    onSetSitePermission: (String, SitePermissionType, PermissionDecision) -> Unit = { _, _, _ -> },
    onResetSitePermissions: (String) -> Unit = {},
    onResetAllSitePermissions: () -> Unit = {},
    onClearSiteData: (String) -> Unit = {},
    onDeleteSiteCookiesBestEffort: (String) -> Unit = {},
    onResetSiteSettings: (String) -> Unit = {},
    onOpenSiteUrl: (String) -> Unit = {},
    onEndPrivateSession: () -> Unit = {},
    installedAppsCount: Int = 0,
    onOpenInstalledApps: () -> Unit = {},
    onRefreshAllSites: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val listState = rememberLazyListState()

    var activeCustomSub by remember(initialCustomizationSub, section) {
        mutableStateOf(if (section == SettingsSection.CUSTOMIZATION) initialCustomizationSub else null)
    }
    var activePrivacySub by remember(initialPrivacySub, section) {
        mutableStateOf(if (section == SettingsSection.PRIVACY) initialPrivacySub else null)
    }
    var activeSiteSub by remember(initialSiteSub, section) {
        mutableStateOf(if (section == SettingsSection.SITE_SETTINGS) initialSiteSub else null)
    }
    var selectedSiteHost by remember(initialSiteHost, section) {
        mutableStateOf(if (section == SettingsSection.SITE_SETTINGS) initialSiteHost else null)
    }
    var siteSearchQuery by remember(section) {
        mutableStateOf("")
    }
    var activePasswordSub by remember(section, activeProfile.id) {
        mutableStateOf<PasswordSubSection?>(null)
    }
    var passwordSearchQuery by remember(section, activeProfile.id) {
        mutableStateOf("")
    }
    var passwordFilterMode by remember(section, activeProfile.id) {
        mutableStateOf(PasswordFilterMode.ALL)
    }
    var isAutofillServiceActive by remember(section) {
        mutableStateOf(BreezeAutofillService.isDefaultAutofillService(context))
    }
    var isDeviceSecure by remember(section, activeProfile.id) {
        mutableStateOf(ProfileAuthHelper.isDeviceSecure(context))
    }
    LaunchedEffect(section, activeSiteSub, selectedSiteHost) {
        if (section == SettingsSection.SITE_SETTINGS) {
            onRefreshAllSites()
        }
    }
    var showAddUrlExceptionDialog by remember { mutableStateOf(false) }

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
            val display = runCatching { formatTreeUriDisplay(uri) }
                .onFailure { err ->
                    CrashDiagnosticsLogger.logError("DownloadStorage", "formatTreeUriDisplay failed for $uri", err)
                }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: return@rememberLauncherForActivityResult
            onUpdateDownloadSettings(
                downloadSettings.copy(
                    downloadPath = display,
                    downloadTreeUri = uri.toString()
                )
            )
        }
    }

    val subBackProgress = remember { Animatable(0f) }
    var subBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    val subBackScope = rememberCoroutineScope()
    val hasNestedSub = activeCustomSub != null ||
        activePrivacySub != null ||
        selectedSiteHost != null ||
        activeSiteSub != null ||
        activePasswordSub != null

    PredictiveBackHandler(enabled = hasNestedSub) { progress ->
        try {
            progress.collect { event ->
                subBackEdge = event.swipeEdge
                subBackProgress.snapTo(event.progress.coerceIn(0f, 1f))
            }
            subBackProgress.snapTo(0f)
            when {
                selectedSiteHost != null -> selectedSiteHost = null
                activeSiteSub != null -> activeSiteSub = null
                activePrivacySub != null -> activePrivacySub = null
                activePasswordSub != null -> activePasswordSub = null
                else -> activeCustomSub = null
            }
        } catch (_: CancellationException) {
            subBackScope.launch {
                subBackProgress.animateTo(
                    0f,
                    spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
                )
            }
        }
    }

    var showCustomPaletteDialog by remember { mutableStateOf(false) }
    val routeScrollStates = remember(section) { mutableMapOf<String, LazyListState>() }

    var showAddFilterDialog by remember { mutableStateOf(false) }
    var showAddAllowRuleDialog by remember { mutableStateOf(false) }
    var showAddBlockRuleDialog by remember { mutableStateOf(false) }
    var showAddSubscriptionDialog by remember { mutableStateOf(false) }
    var showAddRemoteUrlDialog by remember { mutableStateOf(false) }
    var showResetFilterDialog by remember { mutableStateOf(false) }
    var showAddElementDialog by remember { mutableStateOf(false) }
    var showScheduleClock by remember { mutableStateOf(false) }
    var showAddCredDialog by remember { mutableStateOf(false) }
    var editingCred by remember { mutableStateOf<SavedCredential?>(null) }
    var passwordsUnlocked by remember(section, activeProfile.id) { mutableStateOf(false) }
    var passwordUnlockError by remember(section, activeProfile.id) { mutableStateOf<String?>(null) }
    var revealedCredIds by remember(section, activeProfile.id) { mutableStateOf<Set<String>>(emptySet()) }
    var showExportPasswordsConfirm by remember { mutableStateOf(false) }
    var showWipePasswordsConfirm by remember { mutableStateOf(false) }
    var showResetVaultKeyConfirm by remember { mutableStateOf(false) }
    var pendingPasswordExportJson by remember { mutableStateOf("") }
    var isAwaitingPasswordExportPicker by remember { mutableStateOf(false) }
    var showPinUnlockDialog by remember { mutableStateOf(false) }
    var pinUnlockTitle by remember { mutableStateOf("Enter Browser PIN") }
    var pinUnlockSubtitle by remember { mutableStateOf("Enter your custom Breeze Browser PIN to continue") }
    var pendingAfterPinVerify by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var pinSetupIsChange by remember { mutableStateOf(false) }
    var pinSetupUnlockAfterSave by remember { mutableStateOf(false) }
    val settingsLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(settingsLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAutofillServiceActive = BreezeAutofillService.isDefaultAutofillService(context)
                isDeviceSecure = ProfileAuthHelper.isDeviceSecure(context)
            } else if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                passwordsUnlocked = false
                passwordUnlockError = null
                revealedCredIds = emptySet()
                activePasswordSub = null
                passwordSearchQuery = ""
                passwordFilterMode = PasswordFilterMode.ALL
                showAddCredDialog = false
                editingCred = null
                showExportPasswordsConfirm = false
                showWipePasswordsConfirm = false
                showResetVaultKeyConfirm = false
                showPinUnlockDialog = false
                pendingAfterPinVerify = null
                showPinSetupDialog = false
                if (!isAwaitingPasswordExportPicker) {
                    pendingPasswordExportJson = ""
                }
            }
        }
        settingsLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            settingsLifecycleOwner.lifecycle.removeObserver(observer)
            passwordsUnlocked = false
            passwordUnlockError = null
            revealedCredIds = emptySet()
            activePasswordSub = null
            passwordSearchQuery = ""
            passwordFilterMode = PasswordFilterMode.ALL
            showAddCredDialog = false
            editingCred = null
            showExportPasswordsConfirm = false
            showWipePasswordsConfirm = false
            showResetVaultKeyConfirm = false
            showPinUnlockDialog = false
            pendingAfterPinVerify = null
            showPinSetupDialog = false
            if (!isAwaitingPasswordExportPicker) {
                pendingPasswordExportJson = ""
            }
        }
    }
    var showAddScriptDialog by remember { mutableStateOf(false) }
    var showCustomEngineDialog by remember { mutableStateOf(false) }
    var editingToolbarLongPressIcon by remember { mutableStateOf<ToolbarIconId?>(null) }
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

    val exportPasswordsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        isAwaitingPasswordExportPicker = false
        if (uri != null && pendingPasswordExportJson.isNotBlank()) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(pendingPasswordExportJson.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Passwords exported to CSV", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(context, "Could not export passwords CSV", Toast.LENGTH_SHORT).show()
            }
        }
        pendingPasswordExportJson = ""
    }

    val importPasswordsCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                    app.breeze.browser.data.BoundedStreamReader.readText(
                        it,
                        maxChars = 5 * 1024 * 1024,
                        truncateIfExceeded = false
                    )
                }
                if (raw == null) {
                    Toast.makeText(context, "CSV file is too large (max 5 MB)", Toast.LENGTH_SHORT).show()
                    return@rememberLauncherForActivityResult
                }
                var seq = 0
                val parsed = PasswordSecurityHelper.parseCredentialImportCsv(
                    rawCsv = raw,
                    idGenerator = { "csv_${System.currentTimeMillis()}_${seq++}" },
                    nowMs = System.currentTimeMillis()
                )
                if (parsed.credentials.isEmpty()) {
                    Toast.makeText(
                        context,
                        parsed.errorMessage ?: "No valid logins found in CSV",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@rememberLauncherForActivityResult
                }
                val importedCount = onImportCredentials(parsed.credentials)
                val suffix = if (parsed.skippedRows > 0) " (${parsed.skippedRows} skipped)" else ""
                Toast.makeText(
                    context,
                    "Imported $importedCount ${if (importedCount == 1) "password" else "passwords"}$suffix",
                    Toast.LENGTH_SHORT
                ).show()
            } catch (_: Exception) {
                Toast.makeText(context, "Could not read CSV file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                    app.breeze.browser.data.BoundedStreamReader.readText(it, maxChars = 10 * 1024 * 1024, truncateIfExceeded = false)
                }
                if (raw == null) {
                    Toast.makeText(context, "Backup file is too large (max 10 MB)", Toast.LENGTH_SHORT).show()
                    return@rememberLauncherForActivityResult
                }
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
            if (passwordUnlockMethod == PasswordUnlockMethod.NONE) {
                onSelectDeviceAuthMethod()
            }
            passwordsUnlocked = true
            passwordUnlockError = null
        }
    }

    val legacySwitchPinAuth = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            pinSetupIsChange = false
            pinSetupUnlockAfterSave = true
            showPinSetupDialog = true
        }
    }

    val legacyExportAuth = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            pendingPasswordExportJson = PasswordSecurityHelper.buildCredentialExportCsv(credentials)
            isAwaitingPasswordExportPicker = true
            exportPasswordsLauncher.launch("breeze_passwords_${System.currentTimeMillis()}.csv")
        }
    }

    fun requestPinVerification(title: String, subtitle: String, onVerified: () -> Unit) {
        pinUnlockTitle = title
        pinUnlockSubtitle = subtitle
        pendingAfterPinVerify = onVerified
        showPinUnlockDialog = true
    }

    fun verifyActivePasswordAuth(
        title: String,
        subtitle: String,
        onLaunchLegacyIntent: (Intent) -> Unit,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        when (passwordUnlockMethod) {
            PasswordUnlockMethod.CUSTOM_PIN -> requestPinVerification(title, subtitle, onSuccess)
            PasswordUnlockMethod.DEVICE_AUTH -> ProfileAuthHelper.authenticate(
                context = context,
                title = title,
                subtitle = subtitle,
                onLaunchLegacyIntent = onLaunchLegacyIntent,
                onSuccess = onSuccess,
                onError = onError
            )
            PasswordUnlockMethod.NONE -> {
                if (ProfileAuthHelper.isDeviceSecure(context)) {
                    ProfileAuthHelper.authenticate(
                        context = context,
                        title = title,
                        subtitle = subtitle,
                        onLaunchLegacyIntent = onLaunchLegacyIntent,
                        onSuccess = onSuccess,
                        onError = onError
                    )
                } else {
                    onError("Create a custom browser PIN or set up phone lock first.")
                }
            }
        }
    }

    LaunchedEffect(scrollToGrabber, scrollToVideoPlayer, scrollToTranslate, scrollToAdBlockAlerts, scrollToSavedElements, adBlockPreset) {
        if (scrollToGrabber) {
            listState.animateScrollToItem(4)
        } else if (scrollToVideoPlayer) {
            listState.animateScrollToItem(3)
        } else if (scrollToTranslate) {
            listState.animateScrollToItem(0)
        } else if (scrollToSavedElements) {
            listState.animateScrollToItem(if (adBlockPreset == AdBlockPreset.CUSTOM) 9 else 5)
        } else if (scrollToAdBlockAlerts) {
            listState.animateScrollToItem(3)
        }
    }

    val currentCustomSub = activeCustomSub
    val currentPrivacySub = activePrivacySub
    val currentSiteSub = activeSiteSub
    val currentSelectedSite = selectedSiteHost
    val currentPasswordSub = activePasswordSub
    val topTitle = when {
        section == SettingsSection.CUSTOMIZATION && currentCustomSub != null -> currentCustomSub.title
        section == SettingsSection.PRIVACY && currentPrivacySub != null -> currentPrivacySub.title
        section == SettingsSection.SITE_SETTINGS && currentSelectedSite != null -> currentSelectedSite
        section == SettingsSection.SITE_SETTINGS && currentSiteSub != null -> currentSiteSub.title
        section == SettingsSection.PASSWORDS && currentPasswordSub != null -> currentPasswordSub.title
        else -> section.title
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(topTitle) },
                navigationIcon = {
                    val shouldShowBack = showBackButton ||
                        (section == SettingsSection.CUSTOMIZATION && activeCustomSub != null) ||
                        (section == SettingsSection.PRIVACY && activePrivacySub != null) ||
                        (section == SettingsSection.SITE_SETTINGS && (selectedSiteHost != null || activeSiteSub != null)) ||
                        (section == SettingsSection.PASSWORDS && activePasswordSub != null)
                    if (shouldShowBack) {
                        IconButton(onClick = {
                            when {
                                section == SettingsSection.CUSTOMIZATION && activeCustomSub != null -> {
                                    if (initialCustomizationSub != null && showBackButton) onBack() else activeCustomSub = null
                                }
                                section == SettingsSection.PRIVACY && activePrivacySub != null -> {
                                    activePrivacySub = null
                                }
                                section == SettingsSection.SITE_SETTINGS && selectedSiteHost != null -> {
                                    selectedSiteHost = null
                                }
                                section == SettingsSection.SITE_SETTINGS && activeSiteSub != null -> {
                                    activeSiteSub = null
                                }
                                section == SettingsSection.PASSWORDS && activePasswordSub != null -> {
                                    activePasswordSub = null
                                }
                                else -> onBack()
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
        val subRouteState = listOf(section, activeCustomSub, activePrivacySub, activeSiteSub, selectedSiteHost, activePasswordSub)
        AnimatedContent(
            targetState = subRouteState,
            transitionSpec = {
                val depthInitial = initialState.drop(1).count { it != null }
                val depthTarget = targetState.drop(1).count { it != null }
                if (depthTarget >= depthInitial) {
                    (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 4 } + fadeIn(tween(210))) togetherWith
                        (slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 6 } + fadeOut(tween(150)))
                } else {
                    (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 5 } + fadeIn(tween(210))) togetherWith
                        (slideOutHorizontally(tween(190, easing = FastOutSlowInEasing)) { it / 4 } + fadeOut(tween(160)))
                }
            },
            label = "settings_sub_route",
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .graphicsLayer {
                    val p = if (hasNestedSub) subBackProgress.value else 0f
                    if (p > 0.001f) {
                        val sign = if (subBackEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                        translationX = sign * p * size.width * 0.22f
                        val s = 1f - 0.055f * p
                        scaleX = s
                        scaleY = s
                        alpha = 1f - 0.14f * p
                        shape = RoundedCornerShape((22f * p).dp)
                        clip = true
                        shadowElevation = 14f * p
                    }
                }
        ) { route ->
            val routeSection = route[0] as SettingsSection
            val routeCustomSub = route[1] as CustomizationSubSection?
            val routePrivacySub = route[2] as PrivacySubSection?
            val routeSiteSub = route[3] as SiteSettingsSubSection?
            val routeSelectedHost = route[4] as String?
            val routePasswordSub = route[5] as PasswordSubSection?
            val routeKey = "${routeSection.name}_${routeCustomSub?.name}_${routePrivacySub?.name}_${routeSiteSub?.name}_${routeSelectedHost}_${routePasswordSub?.name}"
            val routeListState = remember(routeKey) {
                routeScrollStates.getOrPut(routeKey) { LazyListState() }
            }
            val isSideWindowRoute = routeSection == SettingsSection.CUSTOMIZATION &&
                routeCustomSub == CustomizationSubSection.SIDE_WINDOW
            val visibleShortcuts = remember(
                sideWindowCustomization.topShortcuts,
                sideWindowCustomization.hiddenShortcuts
            ) {
                sideWindowCustomization.topShortcuts.filter { it !in sideWindowCustomization.hiddenShortcuts }
            }
            val shortcutReorderState = rememberReorderableSectionState(
                sectionKeyPrefix = "sc_drag_",
                items = visibleShortcuts,
                listState = routeListState,
                keyOf = { it.name },
                onCommit = { reorderedVisible ->
                    onUpdateSideWindowCustomization(
                        sideWindowCustomization.withVisibleShortcutsOrder(reorderedVisible)
                    )
                }
            )
            val normalizedWindowOptions = remember(sideWindowCustomization.optionOrder) {
                SideWindowOption.normalizeOptionOrder(sideWindowCustomization.optionOrder)
            }
            val visibleWindowOptions = remember(
                normalizedWindowOptions,
                sideWindowCustomization.hiddenOptions
            ) {
                normalizedWindowOptions.filter { it !in sideWindowCustomization.hiddenOptions }
            }
            val windowOptionReorderState = rememberReorderableSectionState(
                sectionKeyPrefix = "wo_drag_",
                items = visibleWindowOptions,
                listState = routeListState,
                keyOf = { it.name },
                onCommit = { reorderedVisible ->
                    onUpdateSideWindowCustomization(
                        sideWindowCustomization.withVisibleOptionsOrder(reorderedVisible)
                    )
                }
            )
        LazyColumn(
            state = routeListState,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isSideWindowRoute) {
                        Modifier.reorderableListContainer(shortcutReorderState, windowOptionReorderState)
                    } else {
                        Modifier
                    }
                ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = if (isSideWindowRoute) {
                Arrangement.spacedBy(0.dp)
            } else {
                Arrangement.spacedBy(18.dp)
            }
        ) {
            when (routeSection) {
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
                                title = "Edit DP & avatar",
                                subtitle = "Choose from 10 default avatars or a custom photo",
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
                            SettingsSwitchRow(
                                title = "Default subtitle auto-select",
                                subtitle = "Automatically enable embedded subtitles matching your default language",
                                checked = extraSettings.autoSelectSubtitles,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(autoSelectSubtitles = it)) },
                                showDivider = true
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Default subtitle language", style = MaterialTheme.typography.bodyLarge)
                                val subLanguages = listOf(
                                    "en" to "English",
                                    "hi" to "Hindi",
                                    "es" to "Spanish",
                                    "fr" to "French",
                                    "de" to "German",
                                    "ja" to "Japanese",
                                    "ar" to "Arabic"
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    subLanguages.forEach { (code, lbl) ->
                                        FilterChip(
                                            selected = extraSettings.preferredSubtitleLanguage.equals(code, ignoreCase = true),
                                            onClick = { onUpdateExtraSettings(extraSettings.copy(preferredSubtitleLanguage = code)) },
                                            label = { Text(lbl) },
                                            shape = CircleShape
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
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
                        SettingsGroup("Search Engine Pill on Search Engine Page") {
                            SettingsSwitchRow(
                                title = "Show Search Engine Pill",
                                subtitle = "Show a bottom pill on search results pages to switch engines for the same query",
                                checked = extraSettings.searchEnginePillEnabled,
                                onCheckedChange = {
                                    onUpdateExtraSettings(extraSettings.copy(searchEnginePillEnabled = it))
                                },
                                showDivider = extraSettings.searchEnginePillEnabled
                            )
                            if (extraSettings.searchEnginePillEnabled) {
                                val orderedEngines = extraSettings.searchEnginePillOrder
                                val availableToAdd = SearchEngine.entries.filter { candidate ->
                                    candidate !in orderedEngines &&
                                        !(candidate == SearchEngine.BRAVE_SEARCH && SearchEngine.BRAVE in orderedEngines) &&
                                        !(candidate == SearchEngine.CUSTOM && extraSettings.customSearchUrlTemplate.isBlank())
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Pill order (${orderedEngines.size} selected)",
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        text = "Arrange first to last. Appears only on search engine pages and hides on regular websites.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (orderedEngines.isEmpty()) {
                                        Text(
                                            text = "No search engines added yet. Tap engines below to add them.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(vertical = 4.dp)
                                        )
                                    } else {
                                        orderedEngines.forEachIndexed { idx, eng ->
                                            val label = if (eng == SearchEngine.CUSTOM && extraSettings.customSearchName.isNotBlank()) {
                                                extraSettings.customSearchName
                                            } else {
                                                eng.label
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        SearchEngineIcon(engine = eng, size = 18.dp)
                                                    }
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = label,
                                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = when (idx) {
                                                                0 -> "First"
                                                                orderedEngines.lastIndex -> "Last"
                                                                else -> "Position ${idx + 1}"
                                                            },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    IconButton(
                                                        enabled = idx > 0,
                                                        onClick = {
                                                            val list = orderedEngines.toMutableList()
                                                            val item = list.removeAt(idx)
                                                            list.add(idx - 1, item)
                                                            onUpdateExtraSettings(extraSettings.copy(searchEnginePillOrder = list))
                                                        }
                                                    ) {
                                                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up", modifier = Modifier.size(20.dp))
                                                    }
                                                    IconButton(
                                                        enabled = idx < orderedEngines.lastIndex,
                                                        onClick = {
                                                            val list = orderedEngines.toMutableList()
                                                            val item = list.removeAt(idx)
                                                            list.add(idx + 1, item)
                                                            onUpdateExtraSettings(extraSettings.copy(searchEnginePillOrder = list))
                                                        }
                                                    ) {
                                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move down", modifier = Modifier.size(20.dp))
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            val list = orderedEngines.filterNot { it == eng }
                                                            onUpdateExtraSettings(extraSettings.copy(searchEnginePillOrder = list))
                                                        }
                                                    ) {
                                                        Icon(Icons.Rounded.Close, contentDescription = "Remove $label", modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (availableToAdd.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Add search engines to pill",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            availableToAdd.forEach { eng ->
                                                val label = if (eng == SearchEngine.CUSTOM && extraSettings.customSearchName.isNotBlank()) {
                                                    extraSettings.customSearchName
                                                } else {
                                                    eng.label
                                                }
                                                FilterChip(
                                                    selected = false,
                                                    onClick = {
                                                        onUpdateExtraSettings(
                                                            extraSettings.copy(searchEnginePillOrder = orderedEngines + eng)
                                                        )
                                                    },
                                                    label = { Text(label) },
                                                    leadingIcon = {
                                                        SearchEngineIcon(engine = eng, size = 16.dp)
                                                    },
                                                    shape = CircleShape
                                                )
                                            }
                                        }
                                    }
                                }
                            }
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
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "New tab (+) icon",
                                subtitle = "Show or hide the + New Tab button in the search bar",
                                checked = toolbarCustomization.showNewTabIcon,
                                onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showNewTabIcon = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Media grabber icon",
                                subtitle = "Show or hide the Media Grabber icon in the search bar",
                                checked = toolbarCustomization.showMediaGrabberIcon,
                                onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showMediaGrabberIcon = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Reload icon",
                                subtitle = "Reload the current page (shown on the left side in landscape)",
                                checked = toolbarCustomization.showReloadIcon,
                                onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showReloadIcon = it)) },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Favourite star icon",
                                subtitle = "Save or remove the current website in Favorites with one tap",
                                checked = toolbarCustomization.showFavoriteIcon,
                                onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showFavoriteIcon = it)) },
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
                    when (routeCustomSub) {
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
                                            onCheckedChange = { enabled ->
                                                if (enabled && colorPalette == MaterialColorPalette.CUSTOM) {
                                                    onSelectColorPalette(MaterialColorPalette.LAVENDER)
                                                }
                                                onToggleDynamicColor(enabled)
                                            },
                                            showDivider = true
                                        )
                                        if (useDynamicColor) {
                                            SettingsSwitchRow(
                                                title = "Subtle background tint",
                                                subtitle = "Blend a soft hint of your wallpaper color into backgrounds",
                                                checked = dynamicBgTintEnabled,
                                                onCheckedChange = onToggleDynamicBgTint,
                                                showDivider = true
                                            )
                                            if (dynamicBgTintEnabled) {
                                                val tintPercent = (dynamicBgTintIntensity.coerceIn(0f, 1f) * 100f).toInt()
                                                SettingsSliderRow(
                                                    title = "Background tint intensity",
                                                    subtitle = "Adjust how noticeable the wallpaper tint is",
                                                    valueLabel = "$tintPercent%",
                                                    value = dynamicBgTintIntensity.coerceIn(0f, 1f),
                                                    range = 0f..1f,
                                                    onValueChange = onDynamicBgTintIntensityChange,
                                                    showDivider = true
                                                )
                                            }
                                        }
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        val isDarkPalettePreview = themeMode == ThemeMode.DARK ||
                                            themeMode == ThemeMode.AMOLED ||
                                            (themeMode == ThemeMode.SYSTEM && isSystemInDarkTheme())
                                        val isAmoledPreview = themeMode == ThemeMode.AMOLED
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "Colour palettes",
                                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                                            )
                                            Text(
                                                text = when {
                                                    useDynamicColor && supportsDynamic -> "Material You"
                                                    colorPalette == MaterialColorPalette.CUSTOM -> ColorPaletteEngine.argbToHex(customAccentSeed)
                                                    else -> colorPalette.label
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        // Single horizontally scrollable row of 6 Android 17-inspired 3-colour circular palettes
                                        LazyRow(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("palette_selector_row"),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp)
                                        ) {
                                            items(MaterialColorPalette.entries, key = { it.name }) { pal ->
                                                val sel = !(useDynamicColor && supportsDynamic) && pal == colorPalette
                                                val isCustom = pal == MaterialColorPalette.CUSTOM
                                                val customScheme = if (isCustom) {
                                                    remember(customAccentSeed, isDarkPalettePreview, isAmoledPreview) {
                                                        ColorPaletteEngine.generateScheme(
                                                            seedArgb = customAccentSeed,
                                                            useDark = isDarkPalettePreview,
                                                            usePureAmoled = isAmoledPreview
                                                        )
                                                    }
                                                } else null
                                                val swatchPrimary = if (isCustom) {
                                                    Color(customScheme!!.primary)
                                                } else {
                                                    Color(if (isDarkPalettePreview) pal.primaryDark else pal.primaryLight)
                                                }
                                                val swatchContainer = if (isCustom) {
                                                    Color(customScheme!!.primaryContainer)
                                                } else {
                                                    Color(if (isDarkPalettePreview) pal.containerDark else pal.containerLight)
                                                }
                                                val swatchSurface = if (isCustom) {
                                                    Color(customScheme!!.surfaceContainerHigh)
                                                } else {
                                                    Color(if (isDarkPalettePreview) pal.surfaceDark else pal.surfaceLight)
                                                }
                                                val ringColor = if (sel) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                                }
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                                    modifier = Modifier
                                                        .width(58.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable {
                                                            if (isCustom) {
                                                                showCustomPaletteDialog = true
                                                            } else {
                                                                if (useDynamicColor && supportsDynamic) onToggleDynamicColor(false)
                                                                onSelectColorPalette(pal)
                                                            }
                                                        }
                                                        .padding(vertical = 4.dp)
                                                        .testTag("palette_option_${pal.name.lowercase()}")
                                                ) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .size(50.dp)
                                                            .clip(CircleShape)
                                                            .border(
                                                                width = if (sel) 2.5.dp else 1.dp,
                                                                color = ringColor,
                                                                shape = CircleShape
                                                            )
                                                            .padding(if (sel) 4.dp else 2.dp)
                                                    ) {
                                                        Canvas(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .clip(CircleShape)
                                                        ) {
                                                            val diameter = size.minDimension
                                                            val arcSize = Size(diameter, diameter)
                                                            val topLeft = Offset(
                                                                (size.width - diameter) / 2f,
                                                                (size.height - diameter) / 2f
                                                            )
                                                            // Top half: primary
                                                            drawArc(
                                                                color = swatchPrimary,
                                                                startAngle = 180f,
                                                                sweepAngle = 180f,
                                                                useCenter = true,
                                                                topLeft = topLeft,
                                                                size = arcSize
                                                            )
                                                            // Bottom-left quarter: container
                                                            drawArc(
                                                                color = swatchContainer,
                                                                startAngle = 90f,
                                                                sweepAngle = 90f,
                                                                useCenter = true,
                                                                topLeft = topLeft,
                                                                size = arcSize
                                                            )
                                                            // Bottom-right quarter: surface
                                                            drawArc(
                                                                color = swatchSurface,
                                                                startAngle = 0f,
                                                                sweepAngle = 90f,
                                                                useCenter = true,
                                                                topLeft = topLeft,
                                                                size = arcSize
                                                            )
                                                        }
                                                        if (sel) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(18.dp)
                                                                    .clip(CircleShape)
                                                                    .background(MaterialTheme.colorScheme.primary)
                                                                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.Check,
                                                                    contentDescription = "Selected",
                                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                                    modifier = Modifier.size(11.dp)
                                                                )
                                                            }
                                                        } else if (isCustom) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(18.dp)
                                                                    .clip(CircleShape)
                                                                    .background(Color.Black.copy(alpha = 0.45f)),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.Edit,
                                                                    contentDescription = "Customize palette",
                                                                    tint = Color.White,
                                                                    modifier = Modifier.size(10.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Text(
                                                        text = pal.label,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 11.sp,
                                                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium
                                                        ),
                                                        color = if (sel) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                        }
                                        if (showCustomPaletteDialog) {
                                            CustomPalettePickerDialog(
                                                initialSeedArgb = customAccentSeed,
                                                isDarkPreview = isDarkPalettePreview,
                                                usePureAmoledPreview = isAmoledPreview,
                                                onDismiss = { showCustomPaletteDialog = false },
                                                onApply = { seed ->
                                                    showCustomPaletteDialog = false
                                                    onUpdateCustomAccentSeed(seed)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // A) Home Page Setting
                        CustomizationSubSection.HOME_PAGE -> {
                            item {
                                HomeWallpaperSettingsGroup(
                                    profileId = activeProfile.id,
                                    wallpaperPath = activeProfile.wallpaperPath,
                                    wallpaperPreset = activeProfile.wallpaperPreset,
                                    onUpdateWallpaper = onUpdateActiveProfileWallpaper
                                )
                            }
                            item {
                                SettingsGroup("Date, Time & Top Icons") {
                                    SettingsSwitchRow(
                                        title = "Show Date and Time",
                                        subtitle = "Display live date and time on the homepage (in the corner in landscape)",
                                        checked = homeCustomization.showDateTime,
                                        onCheckedChange = { onUpdateHomeCustomization(homeCustomization.copy(showDateTime = it)) },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Show Theme & Edit pill",
                                        subtitle = "Display the compact Theme & Customize pill in the top corner",
                                        checked = homeCustomization.showThemeAndEditPill,
                                        onCheckedChange = { onUpdateHomeCustomization(homeCustomization.copy(showThemeAndEditPill = it)) },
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
                                            .padding(vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Shortcut icon shapes",
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                        HorizontalIconShapeSelectorRow(
                                            selectedStyle = if (homeCustomization.shortcutsLayout == TileLayoutStyle.COLORED) {
                                                TileLayoutStyle.ROUND
                                            } else {
                                                homeCustomization.shortcutsLayout
                                            },
                                            onSelect = { style ->
                                                onUpdateHomeCustomization(homeCustomization.copy(shortcutsLayout = style))
                                            }
                                        )
                                    }
                                }
                            }
                            item {
                                val favoritesHidden = homeCustomization.favoritesLayout == TileLayoutStyle.HIDDEN
                                SettingsGroup("Favorites & Recent Activity") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Favourite icon shapes",
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                        HorizontalIconShapeSelectorRow(
                                            selectedStyle = if (homeCustomization.favoritesLayout == TileLayoutStyle.COLORED) {
                                                TileLayoutStyle.ROUND
                                            } else {
                                                homeCustomization.favoritesLayout
                                            },
                                            onSelect = { style ->
                                                onUpdateHomeCustomization(
                                                    homeCustomization.copy(
                                                        favoritesLayout = style,
                                                        hideFavorites = style == TileLayoutStyle.HIDDEN
                                                    )
                                                )
                                            }
                                        )
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(horizontal = 16.dp))
                                    if (!favoritesHidden) {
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
                                                    homeCustomization.copy(
                                                        favoritesColored = enabled,
                                                        favoritesLayout = layout,
                                                        hideFavorites = false
                                                    )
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

                        // Tabs Recent Style UI Controls & Tips (Recent Style is the default & active UI)
                        CustomizationSubSection.TABS -> {
                            item {
                                SettingsGroup("Tab Switcher Behavior") {
                                    SettingsSwitchRow(
                                        title = "Default to Incognito tabs",
                                        subtitle = "Open newly created tabs in Incognito mode by default",
                                        checked = extraSettings.defaultIncognito,
                                        onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(defaultIncognito = it)) },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Show Clear All Button",
                                        subtitle = "Show the Clear all button inside the tab switcher pill",
                                        checked = extraSettings.showClearAllInTabPill,
                                        onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(showClearAllInTabPill = it)) },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Icons Only",
                                        subtitle = "Show only icons in the left and right pill buttons.",
                                        checked = extraSettings.tabPillIconsOnly,
                                        onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(tabPillIconsOnly = it)) },
                                        showDivider = false
                                    )
                                }
                            }
                            item {
                                SettingsGroup("Recent Style Tab Switcher") {
                                    SettingsActionRow(
                                        title = "Swipe up on a tab card",
                                        subtitle = "Smoothly closes the tab and slides the next tab forward",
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

                        // C) Three-dot Window Setting (6 shortcut shapes + colored toggle + drag-and-drop shortcuts & window options)
                        CustomizationSubSection.SIDE_WINDOW -> {
                            val activeShortcuts = shortcutReorderState.workingItems
                            val hiddenOrderedShortcuts = sideWindowCustomization.topShortcuts.filter {
                                it in sideWindowCustomization.hiddenShortcuts
                            }
                            val unaddedShortcuts = SideWindowShortcutId.entries.filter {
                                it !in sideWindowCustomization.topShortcuts
                            }
                            val disabledShortcuts = hiddenOrderedShortcuts + unaddedShortcuts
                            val canAddMoreShortcuts = activeShortcuts.size < 8

                            val activeOptions = windowOptionReorderState.workingItems
                            val disabledOptions = normalizedWindowOptions.filter {
                                it in sideWindowCustomization.hiddenOptions
                            }

                            // --- Shortcuts group header ---
                            item(key = "sc_header") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "Shortcuts (${activeShortcuts.size}/8 visible)",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 12.dp, bottom = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(
                                                    text = "Shortcut shapes",
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    modifier = Modifier.padding(horizontal = 16.dp)
                                                )
                                                HorizontalSideWindowShapeSelectorRow(
                                                    selectedShape = sideWindowCustomization.effectiveShortcutShape,
                                                    onSelect = { shape ->
                                                        onUpdateSideWindowCustomization(
                                                            sideWindowCustomization.withShortcutShape(shape)
                                                        )
                                                    }
                                                )
                                            }
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                                modifier = Modifier.padding(horizontal = 16.dp)
                                            )
                                            SettingsSwitchRow(
                                                title = "Colored shortcuts",
                                                subtitle = "Show colorful accents for shortcut icons",
                                                checked = sideWindowCustomization.isShortcutsColored,
                                                onCheckedChange = { enabled ->
                                                    onUpdateSideWindowCustomization(
                                                        sideWindowCustomization.withShortcutsColored(enabled)
                                                    )
                                                },
                                                showDivider = true
                                            )
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = "Active shortcuts",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    text = "Turn off to move below · Hold anywhere to drag and reorder",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (activeShortcuts.isEmpty()) {
                                                Text(
                                                    text = "No active shortcuts. Turn any on below.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // --- Reorderable active shortcut rows ---
                            itemsIndexed(
                                items = activeShortcuts,
                                key = { _, shortcut -> shortcutReorderState.fullKey(shortcut) },
                                contentType = { _, _ -> "side_window_shortcut_row" }
                            ) { idx, shortcut ->
                                val isDraggedOrSettling = shortcutReorderState.isItemDragged(shortcut) ||
                                    shortcutReorderState.isItemSettling(shortcut)
                                val animModifier = if (isDraggedOrSettling) {
                                    Modifier
                                } else {
                                    Modifier.animateItem(
                                        fadeInSpec = null,
                                        placementSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        ),
                                        fadeOutSpec = null
                                    )
                                }
                                Box(
                                    modifier = animModifier
                                        .fillMaxWidth()
                                        .zIndex(if (isDraggedOrSettling) 10f else 0f)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    ReorderableItemContainer(
                                        state = shortcutReorderState,
                                        item = shortcut,
                                        itemShape = RoundedCornerShape(12.dp),
                                        enableRowLongPressDrag = true
                                    ) { isDragged, dragHandle, rowDragModifier ->
                                        val rowBg by animateColorAsState(
                                            targetValue = if (isDragged) {
                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                            animationSpec = tween(durationMillis = 180),
                                            label = "sc_row_bg"
                                        )
                                        val hideShortcut = {
                                            onUpdateSideWindowCustomization(
                                                sideWindowCustomization.toggleShortcutVisibility(shortcut, visible = false)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(rowBg)
                                                .clickable(onClick = hideShortcut)
                                                .then(rowDragModifier)
                                                .padding(start = 2.dp, end = 6.dp)
                                                .testTag("side_window_sc_row_${shortcut.name}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            dragHandle(
                                                "Hold to reorder ${shortcut.label}",
                                                if (isDragged) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "${idx + 1}.",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.width(22.dp)
                                            )
                                            Text(
                                                text = shortcut.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(vertical = 10.dp)
                                            )
                                            MinimalVisibilityToggle(
                                                checked = true,
                                                contentDescription = "Move ${shortcut.label} to Add shortcuts",
                                                onToggle = hideShortcut,
                                                modifier = Modifier.testTag("side_window_sc_vis_${shortcut.name}")
                                            )
                                        }
                                    }
                                }
                            }

                            // --- Add shortcuts header ---
                            item(key = "sc_add_header") {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                        )
                                        val slotsLeft = (8 - activeShortcuts.size).coerceAtLeast(0)
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "Add shortcuts ($slotsLeft slots left)",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = if (canAddMoreShortcuts) {
                                                    "Turn on to add back to Shortcuts"
                                                } else {
                                                    "Maximum 8 active shortcuts — turn one off above to add another"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (disabledShortcuts.isEmpty()) {
                                            Text(
                                                text = "All shortcuts are enabled.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // --- Disabled shortcuts (same row style) ---
                            itemsIndexed(
                                items = disabledShortcuts,
                                key = { _, shortcut -> "sc_add_${shortcut.name}" },
                                contentType = { _, _ -> "side_window_shortcut_add_row" }
                            ) { _, shortcut ->
                                val enableShortcut = {
                                    if (canAddMoreShortcuts) {
                                        onUpdateSideWindowCustomization(
                                            sideWindowCustomization.addShortcut(shortcut)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .animateItem(
                                            fadeInSpec = null,
                                            placementSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            ),
                                            fadeOutSpec = null
                                        )
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                            .clickable(
                                                enabled = canAddMoreShortcuts,
                                                onClick = enableShortcut
                                            )
                                            .padding(start = 12.dp, end = 6.dp)
                                            .testTag("side_window_sc_add_row_${shortcut.name}"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = if (canAddMoreShortcuts) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = shortcut.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (canAddMoreShortcuts) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(vertical = 10.dp)
                                        )
                                        MinimalVisibilityToggle(
                                            checked = false,
                                            enabled = canAddMoreShortcuts,
                                            contentDescription = "Add ${shortcut.label} to Shortcuts",
                                            onToggle = enableShortcut,
                                            modifier = Modifier.testTag("side_window_sc_add_vis_${shortcut.name}")
                                        )
                                    }
                                }
                            }

                            // --- Shortcuts group footer (Reset to Default) ---
                            item(key = "sc_footer") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Surface(
                                        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .minimumInteractiveComponentSize()
                                                    .clickable {
                                                        onUpdateSideWindowCustomization(
                                                            sideWindowCustomization.resetShortcutsToDefault()
                                                        )
                                                        Toast.makeText(
                                                            context,
                                                            "Shortcuts reset to default",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                                    .testTag("side_window_sc_reset_button"),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Refresh,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "Reset to default",
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(18.dp))
                                }
                            }

                            // --- Window Options group header ---
                            item(key = "wo_header") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "Window Options (${activeOptions.size}/${normalizedWindowOptions.size} visible)",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                text = "Turn off to move below · Hold anywhere to drag and reorder",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                            )
                                            if (activeOptions.isEmpty()) {
                                                Text(
                                                    text = "No active options. Turn any on below.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // --- Reorderable active window option rows ---
                            itemsIndexed(
                                items = activeOptions,
                                key = { _, opt -> windowOptionReorderState.fullKey(opt) },
                                contentType = { _, _ -> "side_window_option_row" }
                            ) { idx, opt ->
                                val isDraggedOrSettling = windowOptionReorderState.isItemDragged(opt) ||
                                    windowOptionReorderState.isItemSettling(opt)
                                val animModifier = if (isDraggedOrSettling) {
                                    Modifier
                                } else {
                                    Modifier.animateItem(
                                        fadeInSpec = null,
                                        placementSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        ),
                                        fadeOutSpec = null
                                    )
                                }
                                Box(
                                    modifier = animModifier
                                        .fillMaxWidth()
                                        .zIndex(if (isDraggedOrSettling) 10f else 0f)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    ReorderableItemContainer(
                                        state = windowOptionReorderState,
                                        item = opt,
                                        itemShape = RoundedCornerShape(12.dp),
                                        enableRowLongPressDrag = true
                                    ) { isDragged, dragHandle, rowDragModifier ->
                                        val rowBg by animateColorAsState(
                                            targetValue = if (isDragged) {
                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                            animationSpec = tween(durationMillis = 180),
                                            label = "wo_row_bg"
                                        )
                                        val hideOption = {
                                            onUpdateSideWindowCustomization(
                                                sideWindowCustomization.toggleOptionVisibility(opt, visible = false)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(rowBg)
                                                .clickable(onClick = hideOption)
                                                .then(rowDragModifier)
                                                .padding(start = 2.dp, end = 6.dp)
                                                .testTag("side_window_opt_row_${opt.name}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            dragHandle(
                                                "Hold to reorder ${opt.label}",
                                                if (isDragged) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "${idx + 1}.",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.width(24.dp)
                                            )
                                            Text(
                                                text = opt.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(vertical = 10.dp)
                                            )
                                            MinimalVisibilityToggle(
                                                checked = true,
                                                contentDescription = "Move ${opt.label} to Add options",
                                                onToggle = hideOption,
                                                modifier = Modifier.testTag("side_window_opt_vis_${opt.name}")
                                            )
                                        }
                                    }
                                }
                            }

                            // --- Add options header ---
                            item(key = "wo_add_header") {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                        )
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "Add options (${disabledOptions.size} hidden)",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "Turn on to add back to Window Options",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (disabledOptions.isEmpty()) {
                                            Text(
                                                text = "All options are enabled.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // --- Disabled options (same row style) ---
                            itemsIndexed(
                                items = disabledOptions,
                                key = { _, opt -> "wo_add_${opt.name}" },
                                contentType = { _, _ -> "side_window_option_add_row" }
                            ) { _, opt ->
                                val enableOption = {
                                    onUpdateSideWindowCustomization(
                                        sideWindowCustomization.toggleOptionVisibility(opt, visible = true)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .animateItem(
                                            fadeInSpec = null,
                                            placementSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            ),
                                            fadeOutSpec = null
                                        )
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                            .clickable(onClick = enableOption)
                                            .padding(start = 12.dp, end = 6.dp)
                                            .testTag("side_window_opt_add_row_${opt.name}"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = opt.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(vertical = 10.dp)
                                        )
                                        MinimalVisibilityToggle(
                                            checked = false,
                                            contentDescription = "Add ${opt.label} to Window Options",
                                            onToggle = enableOption,
                                            modifier = Modifier.testTag("side_window_opt_add_vis_${opt.name}")
                                        )
                                    }
                                }
                            }

                            // --- Window Options group footer (Reset to Default) ---
                            item(key = "wo_footer") {
                                Surface(
                                    shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .clickable {
                                                    onUpdateSideWindowCustomization(
                                                        sideWindowCustomization.resetOptionsToDefault()
                                                    )
                                                    Toast.makeText(
                                                        context,
                                                        "Window options reset to default",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                                .testTag("side_window_opt_reset_button"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Reset to default",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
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
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "New tab (+) icon",
                                        subtitle = "Show or hide the + New Tab button in the search bar",
                                        checked = toolbarCustomization.showNewTabIcon,
                                        onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showNewTabIcon = it)) },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Media grabber icon",
                                        subtitle = "Show or hide the Media Grabber icon in the search bar",
                                        checked = toolbarCustomization.showMediaGrabberIcon,
                                        onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showMediaGrabberIcon = it)) },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Reload icon",
                                        subtitle = "Reload the current page (shown on the left side in landscape)",
                                        checked = toolbarCustomization.showReloadIcon,
                                        onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showReloadIcon = it)) },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Favourite star icon",
                                        subtitle = "Save or remove the current website in Favorites with one tap",
                                        checked = toolbarCustomization.showFavoriteIcon,
                                        onCheckedChange = { onUpdateToolbarCustomization(toolbarCustomization.copy(showFavoriteIcon = it)) },
                                        showDivider = false
                                    )
                                }
                            }
                            item {
                                val heightPct = (sideWindowCustomization.windowHeightPercent * 100f).toInt().coerceIn(0, 100)
                                val bottomOffsetPct = (sideWindowCustomization.bottomOffsetPercent * 100f).toInt().coerceIn(0, 100)
                                SettingsGroup("Slide Toolbar Window") {
                                    SettingsSliderRow(
                                        title = "Height Slider",
                                        subtitle = "0% = half window height · 100% = full height from bottom to top",
                                        valueLabel = "$heightPct%",
                                        value = sideWindowCustomization.windowHeightPercent.coerceIn(0f, 1f),
                                        range = 0f..1f,
                                        onValueChange = {
                                            onUpdateSideWindowCustomization(
                                                sideWindowCustomization.copy(windowHeightPercent = it.coerceIn(0f, 1f))
                                            )
                                        },
                                        showDivider = true
                                    )
                                    SettingsSliderRow(
                                        title = "Length from Bottom Edge",
                                        subtitle = "0% = right bottom · 100% = right top",
                                        valueLabel = "$bottomOffsetPct%",
                                        value = sideWindowCustomization.bottomOffsetPercent.coerceIn(0f, 1f),
                                        range = 0f..1f,
                                        onValueChange = {
                                            onUpdateSideWindowCustomization(
                                                sideWindowCustomization.copy(bottomOffsetPercent = it.coerceIn(0f, 1f))
                                            )
                                        },
                                        showDivider = false
                                    )
                                }
                            }
                        }

                        // E) Sound Effects Setting
                        CustomizationSubSection.SOUND -> {
                            item {
                                val sound = extraSettings.soundSettings
                                val soundContext = androidx.compose.ui.platform.LocalContext.current
                                SettingsGroup("Browser Sound Effects") {
                                    SettingsSwitchRow(
                                        title = "Homepage swipe-down-to-search",
                                        subtitle = "Play an airy chime when pulling down to search",
                                        checked = sound.homeSwipeSearchSound,
                                        onCheckedChange = { checked ->
                                            val updated = sound.copy(homeSwipeSearchSound = checked)
                                            onUpdateExtraSettings(extraSettings.copy(soundSettings = updated))
                                            if (checked) app.breeze.browser.data.BreezeSoundEffects.play(soundContext, app.breeze.browser.data.BreezeSoundEvent.HOME_SWIPE_SEARCH, updated)
                                        },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Download Complete sound",
                                        subtitle = "Play a bright triad chime when a file finishes",
                                        checked = sound.downloadCompleteSound,
                                        onCheckedChange = { checked ->
                                            val updated = sound.copy(downloadCompleteSound = checked)
                                            onUpdateExtraSettings(extraSettings.copy(soundSettings = updated))
                                            if (checked) app.breeze.browser.data.BreezeSoundEffects.play(soundContext, app.breeze.browser.data.BreezeSoundEvent.DOWNLOAD_COMPLETE, updated)
                                        },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Download Start sound",
                                        subtitle = "Play a soft tone when a download begins",
                                        checked = sound.downloadStartSound,
                                        onCheckedChange = { checked ->
                                            val updated = sound.copy(downloadStartSound = checked)
                                            onUpdateExtraSettings(extraSettings.copy(soundSettings = updated))
                                            if (checked) app.breeze.browser.data.BreezeSoundEffects.play(soundContext, app.breeze.browser.data.BreezeSoundEvent.DOWNLOAD_START, updated)
                                        },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Page swipe-down-to-refresh",
                                        subtitle = "Play a crisp drop sound on web & search reload",
                                        checked = sound.pageSwipeRefreshSound,
                                        onCheckedChange = { checked ->
                                            val updated = sound.copy(pageSwipeRefreshSound = checked)
                                            onUpdateExtraSettings(extraSettings.copy(soundSettings = updated))
                                            if (checked) app.breeze.browser.data.BreezeSoundEffects.play(soundContext, app.breeze.browser.data.BreezeSoundEvent.PAGE_SWIPE_REFRESH, updated)
                                        },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Tab Close sound",
                                        subtitle = "Play a gentle pop when closing a tab",
                                        checked = sound.tabCloseSound,
                                        onCheckedChange = { checked ->
                                            val updated = sound.copy(tabCloseSound = checked)
                                            onUpdateExtraSettings(extraSettings.copy(soundSettings = updated))
                                            if (checked) app.breeze.browser.data.BreezeSoundEffects.play(soundContext, app.breeze.browser.data.BreezeSoundEvent.TAB_CLOSE, updated)
                                        },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Tab Left-Right Swipe sound",
                                        subtitle = "Play a soft tick when switching tabs by swiping",
                                        checked = sound.tabSwipeSound,
                                        onCheckedChange = { checked ->
                                            val updated = sound.copy(tabSwipeSound = checked)
                                            onUpdateExtraSettings(extraSettings.copy(soundSettings = updated))
                                            if (checked) app.breeze.browser.data.BreezeSoundEffects.play(soundContext, app.breeze.browser.data.BreezeSoundEvent.TAB_SWIPE, updated)
                                        },
                                        showDivider = true
                                    )
                                    SettingsSwitchRow(
                                        title = "Tap sound",
                                        subtitle = "Play a subtle click on browser toolbar actions",
                                        checked = sound.tapSound,
                                        onCheckedChange = { checked ->
                                            val updated = sound.copy(tapSound = checked)
                                            onUpdateExtraSettings(extraSettings.copy(soundSettings = updated))
                                            if (checked) app.breeze.browser.data.BreezeSoundEffects.play(soundContext, app.breeze.browser.data.BreezeSoundEvent.TAP, updated)
                                        },
                                        showDivider = false
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsSection.AD_BLOCKING -> {
                    item {
                        val engineStats = remember(
                            adBlockEnabled,
                            adBlockPreset,
                            adBlockCustomConfig,
                            remoteSubscriptions,
                            customFilterDomains.size,
                            siteConfigs.size,
                            temporaryDisabledAdBlockHosts.size,
                            blockedAdsCount
                        ) {
                            AdBlocker.stats()
                        }
                        SettingsGroup("Protection Overview") {
                            SettingsSwitchRow(
                                title = "Ad & Tracker Blocker",
                                subtitle = "${adBlockPreset.title} mode · $blockedAdsCount verified blocked",
                                checked = adBlockEnabled,
                                onCheckedChange = onToggleAdBlock,
                                showDivider = true
                            )
                            SettingsInfoRow(
                                title = "Compiled Rules",
                                value = "${engineStats.compiledBlockRules} block · ${engineStats.compiledAllowRules} allow · ${engineStats.duplicateRulesRemoved} deduped",
                                showDivider = previousAdBlockPreset != null && previousAdBlockPreset != adBlockPreset
                            )
                            if (previousAdBlockPreset != null && previousAdBlockPreset != adBlockPreset) {
                                SettingsActionRow(
                                    title = "Restore previous preset (${previousAdBlockPreset.title})",
                                    subtitle = "Revert from ${adBlockPreset.title} back to ${previousAdBlockPreset.title}",
                                    showDivider = false,
                                    onClick = onRestorePreviousAdBlockPreset
                                )
                            }
                        }
                    }

                    item {
                        SettingsGroup("Protection Presets") {
                            AdBlockPreset.entries.forEachIndexed { idx, preset ->
                                val tag = when (preset) {
                                    AdBlockPreset.NORMAL -> "${preset.title} (Default)"
                                    AdBlockPreset.AGGRESSIVE -> "${preset.title} (Higher breakage risk)"
                                    else -> preset.title
                                }
                                SettingsOptionRow(
                                    title = tag,
                                    subtitle = preset.shortDescription,
                                    selected = adBlockPreset == preset,
                                    showDivider = idx < AdBlockPreset.entries.lastIndex || adBlockPreset == AdBlockPreset.AGGRESSIVE,
                                    onClick = { onSelectAdBlockPreset(preset) }
                                )
                            }
                            if (adBlockPreset == AdBlockPreset.AGGRESSIVE) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Info,
                                            contentDescription = "Breakage risk warning",
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = AdBlockPreset.AGGRESSIVE.breakageRiskNote.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SettingsGroup("Download Filters — English & India (${remoteSubscriptions.count { it.enabled }} enabled)") {
                            SettingsSwitchRow(
                                title = "Automatic Updates",
                                subtitle = "Check enabled subscriptions every 24h on background",
                                checked = adBlockCustomConfig.autoUpdateSubscriptions,
                                onCheckedChange = { checked ->
                                    onUpdateAdBlockCustomConfig(
                                        adBlockCustomConfig.copy(autoUpdateSubscriptions = checked)
                                    )
                                },
                                showDivider = true
                            )
                            val activeCount = downloadingSubscriptionIds.size
                            val anyDisabled = remoteSubscriptions.any { !it.enabled }
                            if (anyDisabled) {
                                SettingsActionRow(
                                    title = "Enable & download all",
                                    subtitle = "Turns on all filter lists and downloads missing ones in parallel",
                                    showDivider = true,
                                    onClick = onEnableAllSubscriptions
                                )
                            }
                            SettingsActionRow(
                                title = if (activeCount > 0) "Downloading $activeCount filter(s)..." else "Update enabled lists now",
                                subtitle = if (activeCount > 0) {
                                    val names = remoteSubscriptions
                                        .filter { it.id in downloadingSubscriptionIds }
                                        .joinToString(", ") { it.name }
                                    "Active: $names"
                                } else {
                                    subscriptionUpdateProgress?.let {
                                        "Downloading ${it.subscriptionName} (${it.currentIndex + 1}/${it.totalCount})"
                                    } ?: "Downloads, validates, deduplicates & caches snapshots"
                                },
                                showDivider = true,
                                onClick = onUpdateAllSubscriptions
                            )
                            if (activeCount > 0) {
                                val avgFraction = subscriptionProgressMap.values
                                    .mapNotNull { p ->
                                        if (p.totalBytes > 0L) (p.bytesRead.toFloat() / p.totalBytes.toFloat()).coerceIn(0f, 1f) else null
                                    }
                                    .takeIf { it.isNotEmpty() }
                                    ?.average()
                                    ?.toFloat()
                                if (avgFraction != null) {
                                    LinearProgressIndicator(
                                        progress = { avgFraction.coerceIn(0.05f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            SettingsActionRow(
                                title = "Add custom filter URL",
                                subtitle = "Subscribe to any EasyList / AdGuard / hosts filter URL",
                                showDivider = remoteSubscriptions.isNotEmpty(),
                                onClick = { showAddRemoteUrlDialog = true }
                            )

                            val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
                            remoteSubscriptions.forEachIndexed { idx, sub ->
                                val isRowDownloading = sub.id in downloadingSubscriptionIds
                                val rowProgress = subscriptionProgressMap[sub.id]
                                val rowFraction = rowProgress?.takeIf { it.totalBytes > 0L }?.let {
                                    (it.bytesRead.toFloat() / it.totalBytes.toFloat()).coerceIn(0f, 1f)
                                }
                                val statusLine = buildString {
                                    append(sub.regionLabel)
                                    if (isRowDownloading) {
                                        if (rowFraction != null) {
                                            append(" · Downloading ${(rowFraction * 100).toInt()}%")
                                        } else {
                                            append(" · Downloading...")
                                        }
                                    } else if (sub.lastUpdatedMs > 0L) {
                                        append(" · Updated ${dateFmt.format(Date(sub.lastUpdatedMs))}")
                                        append(" · ${sub.validRuleCount} rules")
                                        if (sub.duplicateRemovedCount > 0) {
                                            append(" (${sub.duplicateRemovedCount} deduped)")
                                        }
                                    } else {
                                        append(" · Not downloaded yet")
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = sub.name,
                                                style = MaterialTheme.typography.bodyLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = statusLine,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (isRowDownloading) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                            if (!isRowDownloading && !sub.lastError.isNullOrBlank()) {
                                                Text(
                                                    text = "Last update error: ${sub.lastError}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                        if (isRowDownloading) {
                                            Box(
                                                modifier = Modifier.size(48.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp
                                                )
                                            }
                                        } else {
                                            IconButton(
                                                onClick = { onUpdateRemoteSubscription(sub.id) }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Refresh,
                                                    contentDescription = "Update ${sub.name}",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        if (!sub.isBuiltIn) {
                                            IconButton(onClick = { onRemoveRemoteSubscription(sub.id) }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = "Remove ${sub.name}",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Switch(
                                            checked = sub.enabled,
                                            onCheckedChange = { checked -> onToggleRemoteSubscription(sub.id, checked) }
                                        )
                                    }
                                    if (isRowDownloading) {
                                        if (rowFraction != null) {
                                            LinearProgressIndicator(
                                                progress = { rowFraction.coerceIn(0.05f, 1f) },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 6.dp, end = 10.dp)
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 6.dp, end = 10.dp)
                                            )
                                        }
                                    }
                                    if (sub.hasRollbackSnapshot) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(onClick = { onRollbackRemoteSubscription(sub.id) }) {
                                                Text("Rollback to previous valid snapshot")
                                            }
                                        }
                                    }
                                }
                                if (idx < remoteSubscriptions.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        SettingsGroup("Advanced Filtering Controls") {
                            SettingsSwitchRow(
                                title = "Cosmetic Element Hiding",
                                subtitle = "Hide empty ad slots & sponsored containers via CSS",
                                checked = adBlockCustomConfig.cosmeticFilteringEnabled,
                                onCheckedChange = { checked ->
                                    onUpdateAdBlockCustomConfig(
                                        adBlockCustomConfig.copy(cosmeticFilteringEnabled = checked)
                                    )
                                },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Tracking-Parameter Cleaning",
                                subtitle = "Strip utm_*, fbclid, gclid, igshid while skipping OAuth & payments",
                                checked = adBlockCustomConfig.trackingParamCleaningEnabled,
                                onCheckedChange = { checked ->
                                    onUpdateAdBlockCustomConfig(
                                        adBlockCustomConfig.copy(trackingParamCleaningEnabled = checked)
                                    )
                                },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Ad Redirect Wrapper Removal",
                                subtitle = "Unwrap transparent click redirects safely (never bypasses CAPTCHA/auth)",
                                checked = adBlockCustomConfig.shortenerUnwrapEnabled,
                                onCheckedChange = { checked ->
                                    onUpdateAdBlockCustomConfig(
                                        adBlockCustomConfig.copy(shortenerUnwrapEnabled = checked)
                                    )
                                },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Anti-Adblock Warning Prompt",
                                subtitle = "Best-effort detection when sites block access; never auto-whitelists",
                                checked = adBlockCustomConfig.antiAdblockDetectionEnabled,
                                onCheckedChange = { checked ->
                                    onUpdateAdBlockCustomConfig(
                                        adBlockCustomConfig.copy(antiAdblockDetectionEnabled = checked)
                                    )
                                },
                                showDivider = true
                            )
                            SettingsSwitchRow(
                                title = "Redirect / New-Window Popup Alert",
                                subtitle = "Ask before opening a new window or ad redirect with source & target URL",
                                checked = adBlockCustomConfig.redirectPopupAlertEnabled,
                                onCheckedChange = { checked ->
                                    onUpdateAdBlockCustomConfig(
                                        adBlockCustomConfig.copy(redirectPopupAlertEnabled = checked)
                                    )
                                },
                                showDivider = false
                            )
                        }
                    }

                    if (adBlockPreset == AdBlockPreset.CUSTOM) {
                        item {
                            SettingsGroup("Custom Protection Categories") {
                                AdBlockSubscriptionCategory.entries.forEachIndexed { idx, category ->
                                    val enabled = category in adBlockCustomConfig.enabledCategories
                                    SettingsSwitchRow(
                                        title = category.title,
                                        subtitle = category.description,
                                        checked = enabled,
                                        onCheckedChange = { checked ->
                                            val updatedCats = if (checked) {
                                                adBlockCustomConfig.enabledCategories + category
                                            } else {
                                                adBlockCustomConfig.enabledCategories - category
                                            }
                                            onUpdateAdBlockCustomConfig(
                                                adBlockCustomConfig.copy(enabledCategories = updatedCats)
                                            )
                                        },
                                        showDivider = idx < AdBlockSubscriptionCategory.entries.lastIndex
                                    )
                                }
                            }
                        }

                        item {
                            val subs = adBlockCustomConfig.customSubscriptions
                            SettingsGroup("Pasted Filter Lists (${subs.size})") {
                                SettingsActionRow(
                                    title = "Add pasted filter list",
                                    subtitle = "Paste EasyList / domain rules as a toggleable list",
                                    showDivider = subs.isNotEmpty(),
                                    onClick = { showAddSubscriptionDialog = true }
                                )
                                subs.forEachIndexed { idx, sub ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sub.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = "${sub.ruleLines().size} rule line(s)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = sub.enabled,
                                            onCheckedChange = { checked ->
                                                val updated = subs.map {
                                                    if (it.id == sub.id) it.copy(enabled = checked) else it
                                                }
                                                onUpdateAdBlockCustomConfig(
                                                    adBlockCustomConfig.copy(customSubscriptions = updated)
                                                )
                                            }
                                        )
                                        IconButton(onClick = {
                                            onUpdateAdBlockCustomConfig(
                                                adBlockCustomConfig.copy(
                                                    customSubscriptions = subs.filterNot { it.id == sub.id }
                                                )
                                            )
                                        }) {
                                            Icon(Icons.Rounded.Delete, "Remove subscription", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    if (idx < subs.lastIndex) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            val allowRules = adBlockCustomConfig.allowlistRules
                            SettingsGroup("Custom Allowlist (${allowRules.size})") {
                                SettingsActionRow(
                                    title = "Add allowlist domain or rule",
                                    subtitle = "Example: partner.com or @@||cdn.site.com^",
                                    showDivider = allowRules.isNotEmpty(),
                                    onClick = { showAddAllowRuleDialog = true }
                                )
                                allowRules.forEachIndexed { idx, rule ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(rule, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                        IconButton(onClick = {
                                            onUpdateAdBlockCustomConfig(
                                                adBlockCustomConfig.copy(allowlistRules = allowRules - rule)
                                            )
                                        }) {
                                            Icon(Icons.Rounded.Delete, "Remove allowlist rule", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    if (idx < allowRules.lastIndex) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            val blockRules = adBlockCustomConfig.blocklistRules
                            SettingsGroup("Custom Filtering & Blocklist Rules (${blockRules.size})") {
                                SettingsActionRow(
                                    title = "Add custom filter rule",
                                    subtitle = "Supports EasyList syntax (||host^, \$third-party, /path/*)",
                                    showDivider = blockRules.isNotEmpty(),
                                    onClick = { showAddBlockRuleDialog = true }
                                )
                                blockRules.forEachIndexed { idx, rule ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(rule, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                        IconButton(onClick = {
                                            onUpdateAdBlockCustomConfig(
                                                adBlockCustomConfig.copy(blocklistRules = blockRules - rule)
                                            )
                                        }) {
                                            Icon(Icons.Rounded.Delete, "Remove block rule", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    if (idx < blockRules.lastIndex) {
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

                    item {
                        val disabledHosts = remember(siteConfigs) {
                            siteConfigs.values.filter { it.adBlockEnabled == false }.map { it.host }.sorted()
                        }
                        val tempDisabledList = remember(temporaryDisabledAdBlockHosts) {
                            temporaryDisabledAdBlockHosts.sorted()
                        }
                        SettingsGroup("Per-Site Protection & Exceptions") {
                            if (currentSiteHost.isNotBlank()) {
                                SettingsSwitchRow(
                                    title = "Enable on $currentSiteHost",
                                    subtitle = "Per-site ad blocker override",
                                    checked = (currentSiteConfig?.adBlockEnabled ?: adBlockEnabled) &&
                                        currentSiteHost !in temporaryDisabledAdBlockHosts,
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
                                subtitle = "${customFilterDomains.size} quick-blocked domain(s)",
                                showDivider = customFilterDomains.isNotEmpty() || disabledHosts.isNotEmpty() || tempDisabledList.isNotEmpty(),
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
                                if (idx < customFilterDomains.lastIndex || disabledHosts.isNotEmpty() || tempDisabledList.isNotEmpty()) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            }
                            tempDisabledList.forEachIndexed { idx, host ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(host, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "Temporarily paused (this session only)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { onResumeTemporaryDisabledSite(host) }) {
                                        Text("Resume")
                                    }
                                }
                                if (idx < tempDisabledList.lastIndex || disabledHosts.isNotEmpty()) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            }
                            disabledHosts.forEachIndexed { idx, host ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(host, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "Ad blocking paused on this site",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { onSetSiteAdBlock(host, true) }) {
                                        Text("Re-enable")
                                    }
                                }
                                if (idx < disabledHosts.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        SettingsGroup("Saved Elements (${elementRules.size})") {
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

                    item {
                        val engineStats = remember(
                            adBlockEnabled,
                            adBlockPreset,
                            remoteSubscriptions,
                            blockedAdsCount
                        ) { AdBlocker.stats() }
                        SettingsGroup("Verified Ad-Blocking Statistics") {
                            SettingsInfoRow(
                                title = "Total Blocked Requests",
                                value = "$blockedAdsCount",
                                showDivider = true
                            )
                            SettingsInfoRow(
                                title = "Session Ads vs Trackers",
                                value = "${engineStats.adsBlockedCount} ads · ${engineStats.trackersBlockedCount} trackers",
                                showDivider = true
                            )
                            SettingsInfoRow(
                                title = "Service Worker Requests",
                                value = "${engineStats.serviceWorkerBlocked} blocked / ${engineStats.serviceWorkerInspected} inspected",
                                showDivider = true
                            )
                            SettingsInfoRow(
                                title = "Tracking Params Cleaned",
                                value = "${engineStats.trackingParamsCleaned} parameter(s)",
                                showDivider = true
                            )
                            SettingsInfoRow(
                                title = "Shortener Redirects Unwrapped",
                                value = "${engineStats.shortenersUnwrapped} redirect(s)",
                                showDivider = false
                            )
                        }
                    }

                    item {
                        val caps = remember { AdBlocker.capabilities() }
                        SettingsGroup("WebView Capabilities & Reset") {
                            SettingsInfoRow(
                                title = "Supported Filtering",
                                value = "Subresources · Main-frame redirects · Service Workers · Cosmetic CSS",
                                showDivider = true
                            )
                            SettingsInfoRow(
                                title = "WebView Limitations",
                                value = caps.limitations.joinToString(" "),
                                showDivider = true
                            )
                            SettingsActionRow(
                                title = "Reset filter configuration",
                                subtitle = "Restore Normal mode, clear custom rules, cached snapshots & counters",
                                showDivider = false,
                                onClick = { showResetFilterDialog = true }
                            )
                        }
                    }
                }

                SettingsSection.PASSWORDS -> {
                    val reusedMap = PasswordSecurityHelper.findReusedCredentialIds(credentials)
                    if (!passwordsUnlocked) {
                        passwordVaultLockedItems(
                            unlockMethod = passwordUnlockMethod,
                            isDeviceSecure = isDeviceSecure,
                            vaultStatus = vaultStatus,
                            vaultErrorMessage = vaultErrorMessage,
                            reuseCount = reusedMap.size,
                            unlockError = passwordUnlockError,
                            onUnlockClick = {
                                passwordUnlockError = null
                                verifyActivePasswordAuth(
                                    title = "Unlock Passwords",
                                    subtitle = if (passwordUnlockMethod == PasswordUnlockMethod.CUSTOM_PIN) {
                                        "Enter your browser PIN to access saved logins"
                                    } else {
                                        "Verify your identity to access saved logins"
                                    },
                                    onLaunchLegacyIntent = { intent -> legacyCredAuth.launch(intent) },
                                    onSuccess = {
                                        passwordsUnlocked = true
                                        passwordUnlockError = null
                                    },
                                    onError = { msg -> passwordUnlockError = msg }
                                )
                            },
                            onChooseCustomPin = {
                                passwordUnlockError = null
                                pinSetupIsChange = false
                                pinSetupUnlockAfterSave = true
                                showPinSetupDialog = true
                            },
                            onChooseDeviceAuth = {
                                passwordUnlockError = null
                                val secureNow = ProfileAuthHelper.isDeviceSecure(context)
                                isDeviceSecure = secureNow
                                if (!secureNow) {
                                    passwordUnlockError = "No phone PIN, pattern, or fingerprint is set up on this device. Set one up in security settings or create a browser PIN above."
                                } else {
                                    ProfileAuthHelper.authenticate(
                                        context = context,
                                        title = "Enable Phone Authentication",
                                        subtitle = "Verify your device lock to protect saved passwords",
                                        onLaunchLegacyIntent = { intent -> legacyCredAuth.launch(intent) },
                                        onSuccess = {
                                            onSelectDeviceAuthMethod()
                                            passwordsUnlocked = true
                                            passwordUnlockError = null
                                            Toast.makeText(context, "Phone authentication enabled", Toast.LENGTH_SHORT).show()
                                        },
                                        onError = { msg -> passwordUnlockError = msg }
                                    )
                                }
                            },
                            onOpenSecuritySettings = {
                                val opened = openSystemScreenLockSettings(context)
                                if (!opened) {
                                    Toast.makeText(context, "Could not open phone security settings", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onSwitchUnlockMethodClick = {
                                passwordUnlockError = null
                                if (passwordUnlockMethod == PasswordUnlockMethod.CUSTOM_PIN) {
                                    val secureNow = ProfileAuthHelper.isDeviceSecure(context)
                                    isDeviceSecure = secureNow
                                    if (!secureNow) {
                                        passwordUnlockError = "No phone lock is set up yet. Turn on a phone screen lock in settings to switch."
                                    } else {
                                        requestPinVerification(
                                            title = "Verify Current PIN",
                                            subtitle = "Enter your browser PIN before switching to phone authentication"
                                        ) {
                                            onSelectDeviceAuthMethod()
                                            Toast.makeText(context, "Switched to phone authentication", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                } else {
                                    val secureNow = ProfileAuthHelper.isDeviceSecure(context)
                                    isDeviceSecure = secureNow
                                    if (secureNow) {
                                        ProfileAuthHelper.authenticate(
                                            context = context,
                                            title = "Switch to Browser PIN",
                                            subtitle = "Verify your phone lock to create a custom browser PIN",
                                            onLaunchLegacyIntent = { intent -> legacySwitchPinAuth.launch(intent) },
                                            onSuccess = {
                                                pinSetupIsChange = false
                                                pinSetupUnlockAfterSave = true
                                                showPinSetupDialog = true
                                            },
                                            onError = { msg -> passwordUnlockError = msg }
                                        )
                                    } else {
                                        pinSetupIsChange = false
                                        pinSetupUnlockAfterSave = true
                                        showPinSetupDialog = true
                                    }
                                }
                            },
                            onResetInvalidatedVault = {
                                if (vaultStatus == VaultStatus.KEY_INVALIDATED) {
                                    showResetVaultKeyConfirm = true
                                }
                            }
                        )
                    } else {
                        when (routePasswordSub) {
                            PasswordSubSection.ALL_PASSWORDS -> {
                                allPasswordsSubItems(
                                    credentials = credentials,
                                    reusedMap = reusedMap,
                                    searchQuery = passwordSearchQuery,
                                    filterMode = passwordFilterMode,
                                    revealedCredIds = revealedCredIds,
                                    onSearchQueryChange = { passwordSearchQuery = it },
                                    onFilterModeChange = { passwordFilterMode = it },
                                    onToggleReveal = { id ->
                                        revealedCredIds = if (id in revealedCredIds) {
                                            revealedCredIds - id
                                        } else {
                                            revealedCredIds + id
                                        }
                                    },
                                    onAddClick = { showAddCredDialog = true },
                                    onEditClick = { editingCred = it },
                                    onDeleteClick = { cred -> onDeleteCredential(cred.id) }
                                )
                            }

                            PasswordSubSection.PASSWORD_SETTINGS -> {
                                passwordSettingsSubItems(
                                    extraSettings = extraSettings,
                                    credentialsCount = credentials.size,
                                    unlockMethod = passwordUnlockMethod,
                                    isDeviceSecure = isDeviceSecure,
                                    isAutofillServiceActive = isAutofillServiceActive,
                                    onSelectCustomPinMethod = {
                                        if (passwordUnlockMethod == PasswordUnlockMethod.CUSTOM_PIN) {
                                            Toast.makeText(context, "Custom browser PIN is already active", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val secureNow = ProfileAuthHelper.isDeviceSecure(context)
                                            isDeviceSecure = secureNow
                                            if (passwordUnlockMethod == PasswordUnlockMethod.DEVICE_AUTH && secureNow) {
                                                ProfileAuthHelper.authenticate(
                                                    context = context,
                                                    title = "Switch to Browser PIN",
                                                    subtitle = "Verify your phone lock to create a custom browser PIN",
                                                    onLaunchLegacyIntent = { intent -> legacySwitchPinAuth.launch(intent) },
                                                    onSuccess = {
                                                        pinSetupIsChange = false
                                                        pinSetupUnlockAfterSave = true
                                                        showPinSetupDialog = true
                                                    },
                                                    onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                                                )
                                            } else {
                                                pinSetupIsChange = false
                                                pinSetupUnlockAfterSave = true
                                                showPinSetupDialog = true
                                            }
                                        }
                                    },
                                    onSelectDeviceAuthMethod = {
                                        val secureNow = ProfileAuthHelper.isDeviceSecure(context)
                                        isDeviceSecure = secureNow
                                        if (!secureNow) {
                                            Toast.makeText(context, "Set up a phone lock in Android Settings first", Toast.LENGTH_SHORT).show()
                                            openSystemScreenLockSettings(context)
                                        } else if (passwordUnlockMethod == PasswordUnlockMethod.DEVICE_AUTH) {
                                            Toast.makeText(context, "Phone authentication is already active", Toast.LENGTH_SHORT).show()
                                        } else if (passwordUnlockMethod == PasswordUnlockMethod.CUSTOM_PIN) {
                                            requestPinVerification(
                                                title = "Verify Current PIN",
                                                subtitle = "Enter your browser PIN to switch to phone authentication"
                                            ) {
                                                onSelectDeviceAuthMethod()
                                                Toast.makeText(context, "Switched to phone authentication", Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            onSelectDeviceAuthMethod()
                                            Toast.makeText(context, "Phone authentication enabled", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onChangeCustomPinClick = {
                                        requestPinVerification(
                                            title = "Verify Current PIN",
                                            subtitle = "Enter your current browser PIN to choose a new one"
                                        ) {
                                            pinSetupIsChange = true
                                            pinSetupUnlockAfterSave = true
                                            showPinSetupDialog = true
                                        }
                                    },
                                    onUpdateExtraSettings = onUpdateExtraSettings,
                                    onConfigureAndroidAutofill = {
                                        val opened = BreezeAutofillService.openSystemAutofillSettings(context)
                                        if (!opened) {
                                            Toast.makeText(
                                                context,
                                                "Could not open Android Autofill settings",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    onImportCsvClick = {
                                        importPasswordsCsvLauncher.launch(
                                            arrayOf(
                                                "text/csv",
                                                "text/comma-separated-values",
                                                "text/plain",
                                                "*/*"
                                            )
                                        )
                                    },
                                    onExportCsvClick = { showExportPasswordsConfirm = true },
                                    onDeleteAllClick = { showWipePasswordsConfirm = true }
                                )
                            }

                            null -> {
                                passwordVaultHubItems(
                                    credentials = credentials,
                                    vaultStatus = vaultStatus,
                                    vaultErrorMessage = vaultErrorMessage,
                                    reusedMap = reusedMap,
                                    extraSettings = extraSettings,
                                    isAutofillServiceActive = isAutofillServiceActive,
                                    onOpenAllPasswords = { activePasswordSub = PasswordSubSection.ALL_PASSWORDS },
                                    onOpenPasswordSettings = { activePasswordSub = PasswordSubSection.PASSWORD_SETTINGS },
                                    onAddPasswordClick = { showAddCredDialog = true },
                                    onResetInvalidatedVault = {
                                        if (vaultStatus == VaultStatus.KEY_INVALIDATED) {
                                            showResetVaultKeyConfirm = true
                                        }
                                    }
                                )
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
                                onClick = {
                                    val hostActivity = ProfileAuthHelper.findActivity(context)
                                    if (hostActivity == null || hostActivity.isFinishing || hostActivity.isDestroyed) {
                                        Toast.makeText(context, "Folder picker unavailable right now", Toast.LENGTH_SHORT).show()
                                        return@SettingsActionRow
                                    }
                                    runCatching {
                                        folderPickerLauncher.launch(null)
                                    }.onFailure { err ->
                                        CrashDiagnosticsLogger.logError("DownloadStorage", "OpenDocumentTree launch failed in Settings", err)
                                        Toast.makeText(context, "System folder picker unavailable on this device", Toast.LENGTH_SHORT).show()
                                    }
                                }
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
                    privacySettingsItems(
                        activeSub = routePrivacySub,
                        onSelectSub = { activePrivacySub = it },
                        privacyConfig = privacyConfig,
                        privacyStats = privacyStats,
                        httpsOnlyMode = httpsOnlyMode,
                        globalJsEnabled = globalJsEnabled,
                        adBlockEnabled = adBlockEnabled,
                        sitePolicy = sitePolicy,
                        onUpdateSitePolicy = onUpdateSitePolicy,
                        incognitoTabCount = incognitoTabCount,
                        vaultStatus = vaultStatus,
                        lastCleanupAtMs = lastCleanupAtMs,
                        currentSiteHost = currentSiteHost,
                        currentSiteConfig = currentSiteConfig,
                        extraSettings = extraSettings,
                        onToggleHttpsOnly = onToggleHttpsOnly,
                        onToggleGlobalJs = onToggleGlobalJs,
                        onSetSiteJs = onSetSiteJs,
                        onUpdatePrivacyConfig = onUpdatePrivacyConfig,
                        onResetPrivacyStats = onResetPrivacyStats,
                        onUpdateExtraSettings = onUpdateExtraSettings,
                        onOpenPasswordsSection = onOpenPasswordsSection,
                        onOpenSiteSettingsSection = onOpenSiteSettingsSection,
                        onClearBrowsingData = onClearBrowsingData,
                        onShowAddExceptionDialog = { showAddUrlExceptionDialog = true }
                    )
                }

                SettingsSection.SITE_SETTINGS -> {
                    siteSettingsItems(
                        activeSub = routeSiteSub,
                        selectedSiteHost = routeSelectedHost,
                        searchQuery = siteSearchQuery,
                        allSites = allSites,
                        siteConfigs = siteConfigs,
                        permissionRecords = permissionRecords,
                        sitePolicy = sitePolicy,
                        privacyConfig = privacyConfig,
                        globalJsEnabled = globalJsEnabled,
                        globalDesktopMode = globalDesktopMode,
                        adBlockEnabled = adBlockEnabled,
                        incognitoTabCount = incognitoTabCount,
                        onSelectSub = { activeSiteSub = it },
                        onSelectSiteHost = { selectedSiteHost = it },
                        onSearchQueryChange = { siteSearchQuery = it },
                        onUpdatePolicy = onUpdateSitePolicy,
                        onUpdatePrivacyConfig = onUpdatePrivacyConfig,
                        onToggleGlobalJs = onToggleGlobalJs,
                        onToggleGlobalDesktop = onToggleGlobalDesktopMode,
                        onToggleAdBlock = onToggleAdBlock,
                        onUpdateSiteConfig = onUpdateSiteConfig,
                        onSetSitePermission = onSetSitePermission,
                        onResetSitePermissions = onResetSitePermissions,
                        onResetAllSitePermissions = onResetAllSitePermissions,
                        onClearSiteData = onClearSiteData,
                        onDeleteSiteCookiesBestEffort = onDeleteSiteCookiesBestEffort,
                        onResetSiteSettings = onResetSiteSettings,
                        onOpenSiteUrl = onOpenSiteUrl,
                        onClearBrowsingData = onClearBrowsingData,
                        onEndPrivateSession = onEndPrivateSession,
                        installedAppsCount = installedAppsCount,
                        onOpenInstalledApps = onOpenInstalledApps
                    )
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
                                title = "Swipe Gesture on Search Bar",
                                subtitle = if (extraSettings.swipeToSwitchTabs) {
                                    "Active: ${extraSettings.searchBarSwipeAction.label}"
                                } else {
                                    "Disabled — swipe left or right on the search bar to navigate"
                                },
                                checked = extraSettings.swipeToSwitchTabs,
                                onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(swipeToSwitchTabs = it)) },
                                showDivider = true
                            )
                            if (extraSettings.swipeToSwitchTabs) {
                                SearchBarSwipeAction.entries.forEach { action ->
                                    SettingsOptionRow(
                                        title = action.label,
                                        subtitle = action.description,
                                        selected = extraSettings.searchBarSwipeAction == action,
                                        showDivider = true,
                                        onClick = {
                                            onUpdateExtraSettings(
                                                extraSettings.copy(
                                                    swipeToSwitchTabs = true,
                                                    searchBarSwipeAction = action
                                                )
                                            )
                                        }
                                    )
                                }
                            }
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
                        val assignments = extraSettings.toolbarLongPressShortcuts
                        val activeCount = ToolbarIconId.entries.count {
                            resolveToolbarLongPressShortcut(assignments, it) != ToolbarQuickShortcut.NONE
                        }
                        SettingsGroup("Long Press on Toolbar") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Tap an icon to assign a shortcut",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (activeCount > 0) {
                                        TextButton(
                                            onClick = {
                                                onUpdateExtraSettings(
                                                    extraSettings.copy(
                                                        toolbarLongPressShortcuts = defaultToolbarLongPressShortcuts()
                                                    )
                                                )
                                            },
                                            modifier = Modifier.testTag("gesture_toolbar_reset_button")
                                        ) {
                                            Text("Reset")
                                        }
                                    }
                                }
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    items(ToolbarIconId.entries, key = { it.id }) { iconId ->
                                        val assigned = resolveToolbarLongPressShortcut(assignments, iconId)
                                        val hasShortcut = assigned != ToolbarQuickShortcut.NONE
                                        val isPicking = editingToolbarLongPressIcon == iconId
                                        val containerColor = when {
                                            isPicking || hasShortcut -> MaterialTheme.colorScheme.primaryContainer
                                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        }
                                        val borderColor = when {
                                            isPicking -> MaterialTheme.colorScheme.primary
                                            hasShortcut -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                        }
                                        val iconTint = when {
                                            isPicking || hasShortcut -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        val accessibilityLabel = if (hasShortcut) {
                                            "${iconId.label} long-press: ${assigned.label}"
                                        } else {
                                            "${iconId.label} long-press: None"
                                        }
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable { editingToolbarLongPressIcon = iconId }
                                                .semantics { contentDescription = accessibilityLabel }
                                                .testTag("gesture_toolbar_icon_${iconId.id}")
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = containerColor,
                                                border = BorderStroke(
                                                    width = if (isPicking) 2.dp else if (hasShortcut) 1.25.dp else 0.75.dp,
                                                    color = borderColor
                                                ),
                                                modifier = Modifier.size(42.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    ToolbarIconPreviewGlyph(
                                                        iconId = iconId,
                                                        tint = iconTint,
                                                        size = if (iconId == ToolbarIconId.HOME) 21.dp else 20.dp
                                                    )
                                                }
                                            }
                                            if (hasShortcut) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(top = 5.dp, end = 5.dp)
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary)
                                                        .border(
                                                            width = 1.dp,
                                                            color = MaterialTheme.colorScheme.surface,
                                                            shape = CircleShape
                                                        )
                                                )
                                            }
                                        }
                                    }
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
                            if (app.breeze.browser.data.CrashDiagnosticsLogger.isDebugBuild(context)) {
                                SettingsSwitchRow(
                                    title = "WebView remote debugging",
                                    subtitle = "Inspect tabs from chrome://inspect (debug builds only)",
                                    checked = extraSettings.webDebuggingEnabled,
                                    onCheckedChange = { onUpdateExtraSettings(extraSettings.copy(webDebuggingEnabled = it)) },
                                    showDivider = true
                                )
                            }
                            SettingsInfoRow(
                                title = "SSL certificate protection",
                                value = "Always on (never bypassed)",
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

    if (showAddUrlExceptionDialog) {
        AddUrlCleanerExceptionDialog(
            initialHost = currentSiteHost,
            onDismiss = { showAddUrlExceptionDialog = false },
            onConfirm = { host ->
                onUpdatePrivacyConfig(
                    privacyConfig.copy(urlCleanerExceptions = privacyConfig.urlCleanerExceptions + host)
                )
                showAddUrlExceptionDialog = false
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

    if (showAddAllowRuleDialog) {
        var ruleInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddAllowRuleDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Add Allowlist Rule") },
            text = {
                OutlinedTextField(
                    value = ruleInput,
                    onValueChange = { ruleInput = it },
                    label = { Text("Domain or @@ exception rule") },
                    placeholder = { Text("example.com or @@||cdn.example.com^") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = ruleInput.trim()
                        if (cleaned.isNotEmpty() && cleaned !in adBlockCustomConfig.allowlistRules) {
                            onUpdateAdBlockCustomConfig(
                                adBlockCustomConfig.copy(
                                    allowlistRules = listOf(cleaned) + adBlockCustomConfig.allowlistRules
                                )
                            )
                        }
                        showAddAllowRuleDialog = false
                    },
                    enabled = ruleInput.isNotBlank(),
                    shape = CircleShape
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddAllowRuleDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddBlockRuleDialog) {
        var ruleInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddBlockRuleDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Add Custom Filter Rule") },
            text = {
                OutlinedTextField(
                    value = ruleInput,
                    onValueChange = { ruleInput = it },
                    label = { Text("EasyList rule or domain") },
                    placeholder = { Text("||tracker.example^\$third-party") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = ruleInput.trim()
                        if (cleaned.isNotEmpty() && cleaned !in adBlockCustomConfig.blocklistRules) {
                            onUpdateAdBlockCustomConfig(
                                adBlockCustomConfig.copy(
                                    blocklistRules = listOf(cleaned) + adBlockCustomConfig.blocklistRules
                                )
                            )
                        }
                        showAddBlockRuleDialog = false
                    },
                    enabled = ruleInput.isNotBlank(),
                    shape = CircleShape
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddBlockRuleDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddSubscriptionDialog) {
        var nameInput by remember { mutableStateOf("") }
        var rulesInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSubscriptionDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("New Filter Subscription") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("List name") },
                        placeholder = { Text("My Regional Ad List") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = rulesInput,
                        onValueChange = { rulesInput = it },
                        label = { Text("Filter rules (one per line)") },
                        placeholder = { Text("||ads.example^\n/banner.js\$script") },
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanName = nameInput.trim()
                        val cleanRules = rulesInput.trim()
                        if (cleanName.isNotEmpty() && cleanRules.isNotEmpty()) {
                            val nextSub = AdBlockSubscriptionSource(
                                id = "sub_${System.currentTimeMillis()}",
                                name = cleanName,
                                enabled = true,
                                rulesText = cleanRules
                            )
                            onUpdateAdBlockCustomConfig(
                                adBlockCustomConfig.copy(
                                    customSubscriptions = listOf(nextSub) + adBlockCustomConfig.customSubscriptions
                                )
                            )
                        }
                        showAddSubscriptionDialog = false
                    },
                    enabled = nameInput.isNotBlank() && rulesInput.isNotBlank(),
                    shape = CircleShape
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddSubscriptionDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddRemoteUrlDialog) {
        var nameInput by remember { mutableStateOf("") }
        var urlInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddRemoteUrlDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Add Filter List URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Subscription Name") },
                        placeholder = { Text("Regional / Custom List") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Filter URL (https://)") },
                        placeholder = { Text("https://easylist-downloads.adblockplus.org/...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCustomSubscriptionUrl(nameInput.trim(), urlInput.trim())
                        showAddRemoteUrlDialog = false
                    },
                    enabled = FilterSubscriptionManager.isValidSubscriptionUrl(urlInput),
                    shape = CircleShape
                ) { Text("Subscribe") }
            },
            dismissButton = { TextButton(onClick = { showAddRemoteUrlDialog = false }) { Text("Cancel") } }
        )
    }

    if (showResetFilterDialog) {
        AlertDialog(
            onDismissRequest = { showResetFilterDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Reset Filter Configuration?") },
            text = {
                Text(
                    "This restores the Normal preset, clears custom allowlist/blocklist rules, resets remote subscriptions & cached snapshots, and resets verified counters.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetFilterDialog = false
                        onResetFilterConfig()
                    },
                    shape = CircleShape
                ) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { showResetFilterDialog = false }) { Text("Cancel") } }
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
        DisposableEffect(settingsLifecycleOwner, currentEdit) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                    showPass = false
                }
            }
            settingsLifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                settingsLifecycleOwner.lifecycle.removeObserver(observer)
                showPass = false
            }
        }
        val passStrength = remember(pass) { PasswordSecurityHelper.assessPasswordStrength(pass) }
        val matchesOtherSite = remember(pass, currentEdit, credentials.toList()) {
            pass.isNotEmpty() && credentials.any { it.id != currentEdit?.id && it.password == pass }
        }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val strengthColor = when (passStrength) {
                            PasswordStrength.STRONG -> Color(0xFF4ADE80)
                            PasswordStrength.FAIR -> Color(0xFFFBBF24)
                            PasswordStrength.WEAK -> MaterialTheme.colorScheme.error
                        }
                        Text(
                            text = if (pass.isEmpty()) "Enter or generate a password" else "Strength: ${passStrength.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (pass.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else strengthColor
                        )
                        OutlinedButton(
                            onClick = {
                                pass = PasswordSecurityHelper.generateStrongPassword(16, true)
                                showPass = true
                            },
                            shape = CircleShape
                        ) {
                            Text("Generate strong", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (matchesOtherSite) {
                        Text(
                            text = "This password is already saved for another site. Consider generating a unique password.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFBBF24)
                        )
                    }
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
                    enabled = host.isNotBlank() && user.isNotBlank() && pass.isNotBlank(),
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

    if (showExportPasswordsConfirm) {
        AlertDialog(
            onDismissRequest = { showExportPasswordsConfirm = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Export passwords as CSV?") },
            text = {
                Text(
                    "The exported .csv file will contain your saved websites, usernames, and passwords in readable form. Only save it to a trusted location and delete it when finished.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    shape = CircleShape,
                    onClick = {
                        showExportPasswordsConfirm = false
                        verifyActivePasswordAuth(
                            title = "Confirm Export",
                            subtitle = if (passwordUnlockMethod == PasswordUnlockMethod.CUSTOM_PIN) {
                                "Enter your browser PIN before exporting saved passwords"
                            } else {
                                "Verify your identity before exporting saved passwords"
                            },
                            onLaunchLegacyIntent = { intent -> legacyExportAuth.launch(intent) },
                            onSuccess = {
                                pendingPasswordExportJson = PasswordSecurityHelper.buildCredentialExportCsv(credentials)
                                isAwaitingPasswordExportPicker = true
                                exportPasswordsLauncher.launch("breeze_passwords_${System.currentTimeMillis()}.csv")
                            },
                            onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                        )
                    }
                ) { Text("Verify & Export CSV") }
            },
            dismissButton = {
                TextButton(onClick = { showExportPasswordsConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showWipePasswordsConfirm) {
        AlertDialog(
            onDismissRequest = { showWipePasswordsConfirm = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Delete all saved passwords?") },
            text = {
                Text(
                    "This permanently removes all ${credentials.size} saved logins from this profile's encrypted vault.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    shape = CircleShape,
                    onClick = {
                        showWipePasswordsConfirm = false
                        onDeleteAllCredentials()
                    }
                ) { Text("Delete All") }
            },
            dismissButton = {
                TextButton(onClick = { showWipePasswordsConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showResetVaultKeyConfirm) {
        AlertDialog(
            onDismissRequest = { showResetVaultKeyConfirm = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Recreate invalidated vault key?") },
            text = {
                Text(
                    "Your device lock screen security key was invalidated. Recreating the key allows saving new passwords, and removes unreadable encrypted data.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    shape = CircleShape,
                    onClick = {
                        showResetVaultKeyConfirm = false
                        onResetInvalidatedVault()
                    }
                ) { Text("Recreate Key") }
            },
            dismissButton = {
                TextButton(onClick = { showResetVaultKeyConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showPinUnlockDialog) {
        PasswordPinUnlockDialog(
            title = pinUnlockTitle,
            subtitle = pinUnlockSubtitle,
            expectedLength = customPasswordPinLength,
            initialLockoutMs = onGetPasswordPinLockoutMs(),
            onVerifyPin = onVerifyCustomPasswordPin,
            onSuccess = {
                val action = pendingAfterPinVerify
                showPinUnlockDialog = false
                pendingAfterPinVerify = null
                action?.invoke()
            },
            onDismiss = {
                showPinUnlockDialog = false
                pendingAfterPinVerify = null
            }
        )
    }

    if (showPinSetupDialog) {
        PasswordPinSetupDialog(
            isChangeFlow = pinSetupIsChange,
            onPinConfirmed = { newPin ->
                val saved = onSetCustomPasswordPin(newPin)
                if (saved) {
                    showPinSetupDialog = false
                    passwordUnlockError = null
                    if (pinSetupUnlockAfterSave) {
                        passwordsUnlocked = true
                    }
                    Toast.makeText(
                        context,
                        if (pinSetupIsChange) "Browser PIN updated" else "Browser PIN created",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                saved
            },
            onDismiss = {
                showPinSetupDialog = false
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
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    if (cm != null) {
                                        cm.setPrimaryClip(ClipData.newPlainText("Breeze Backup", json))
                                        Toast.makeText(context, "Backup copied to clipboard", Toast.LENGTH_SHORT).show()
                                    }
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

    editingToolbarLongPressIcon?.let { iconId ->
        val haptic = LocalHapticFeedback.current
        val currentAssigned = resolveToolbarLongPressShortcut(extraSettings.toolbarLongPressShortcuts, iconId)
        AlertDialog(
            onDismissRequest = { editingToolbarLongPressIcon = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            ToolbarIconPreviewGlyph(
                                iconId = iconId,
                                tint = MaterialTheme.colorScheme.primary,
                                size = if (iconId == ToolbarIconId.HOME) 20.dp else 19.dp
                            )
                        }
                    }
                    Column {
                        Text(
                            text = iconId.label,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Long press shortcut",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ToolbarQuickShortcut.entries.forEach { shortcut ->
                        val isSelected = shortcut == currentAssigned
                        val rowTint = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            Color.Transparent
                        }
                        val contentTint = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else if (shortcut == ToolbarQuickShortcut.NONE) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(rowTint)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val updated = assignToolbarLongPressShortcut(
                                        assignments = extraSettings.toolbarLongPressShortcuts,
                                        icon = iconId,
                                        shortcut = shortcut
                                    )
                                    onUpdateExtraSettings(extraSettings.copy(toolbarLongPressShortcuts = updated))
                                    editingToolbarLongPressIcon = null
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("toolbar_shortcut_option_${shortcut.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ToolbarQuickShortcutIcon(
                                shortcut = shortcut,
                                tint = contentTint,
                                size = 20.dp
                            )
                            Text(
                                text = shortcut.label,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = contentTint,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Assigned",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingToolbarLongPressIcon = null }) {
                    Text("Close")
                }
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

@Composable
private fun DevelopmentNoticeBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Text(
            text = "In Development · Bugs may occur",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun DonationHighlightTile(
    compact: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.28f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            colors.primaryContainer.copy(alpha = 0.92f),
                            colors.tertiaryContainer.copy(alpha = 0.76f)
                        )
                    )
                )
                .padding(horizontal = if (compact) 12.dp else 16.dp, vertical = if (compact) 12.dp else 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(if (compact) 38.dp else 44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Support Breeze Browser",
                            tint = colors.primary,
                            modifier = Modifier.size(if (compact) 20.dp else 22.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Enjoying Breeze? Your support keeps independent development alive. ❤️",
                        style = (if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium)
                            .copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onPrimaryContainer,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.primary
                    ) {
                        Text(
                            text = "Support",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onPrimary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.onPrimaryContainer.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeWallpaperSettingsGroup(
    profileId: String,
    wallpaperPath: String,
    wallpaperPreset: String,
    onUpdateWallpaper: (wallpaperPath: String, wallpaperPreset: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val customBitmap by produceState<Bitmap?>(initialValue = null, wallpaperPath) {
        value = if (wallpaperPath.isNotBlank()) {
            ProfileMediaHelper.decodeBitmap(wallpaperPath, 300)
        } else {
            null
        }
    }

    fun handlePickedWallpaper(uri: Uri?) {
        if (uri == null) return
        scope.launch {
            val savedPath = ProfileMediaHelper.saveProfileWallpaper(context, profileId, uri)
            if (!savedPath.isNullOrBlank()) {
                onUpdateWallpaper(savedPath, "custom")
                Toast.makeText(context, "Wallpaper updated", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Could not load selected image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> handlePickedWallpaper(uri) }

    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> handlePickedWallpaper(uri) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> handlePickedWallpaper(uri) }

    fun launchWallpaperPicker() {
        runCatching {
            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.onFailure {
            runCatching {
                getContentLauncher.launch("image/*")
            }.onFailure {
                runCatching {
                    openDocLauncher.launch(arrayOf("image/*"))
                }.onFailure {
                    Toast.makeText(context, "No image picker available on this device", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val hasCustomWallpaper = wallpaperPath.isNotBlank()
    val colors = MaterialTheme.colorScheme

    SettingsGroup("Wallpaper") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Swipe to pick a background preset or add your own photo",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(PROFILE_WALLPAPER_PRESETS, key = { it.id }) { preset ->
                    val isSelected = !hasCustomWallpaper && wallpaperPreset == preset.id
                    Surface(
                        modifier = Modifier
                            .size(width = 76.dp, height = 104.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onUpdateWallpaper("", preset.id) },
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceContainerHigh,
                        border = BorderStroke(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) colors.primary else colors.outlineVariant.copy(alpha = 0.6f)
                        )
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (preset.colors.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(preset.colors.map { Color(it) })
                                        )
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(colors.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Default",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = colors.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            if (isSelected) {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.primary,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(20.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = colors.onPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                            if (preset.colors.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.45f),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(horizontal = 5.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = preset.label.substringBefore(" "),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (hasCustomWallpaper) {
                    item(key = "custom_wallpaper_preview") {
                        val isSelected = wallpaperPreset == "custom" || hasCustomWallpaper
                        val bmp = customBitmap
                        Surface(
                            modifier = Modifier
                                .size(width = 76.dp, height = 104.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onUpdateWallpaper(wallpaperPath, "custom") },
                            shape = RoundedCornerShape(16.dp),
                            color = colors.surfaceContainerHigh,
                            border = BorderStroke(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) colors.primary else colors.outlineVariant.copy(alpha = 0.6f)
                            )
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Custom wallpaper",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(6.dp),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Info,
                                            contentDescription = "Missing wallpaper image",
                                            tint = colors.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Missing",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = colors.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                                if (isSelected) {
                                    Surface(
                                        shape = CircleShape,
                                        color = colors.primary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(20.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = colors.onPrimary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(horizontal = 5.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "Custom",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = Color.White,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "add_custom_wallpaper") {
                    Surface(
                        modifier = Modifier
                            .size(width = 76.dp, height = 104.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { launchWallpaperPicker() },
                        shape = RoundedCornerShape(16.dp),
                        color = colors.secondaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add custom wallpaper",
                                tint = colors.primary,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Add",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onSecondaryContainer
                            )
                        }
                    }
                }
            }
            if (hasCustomWallpaper) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { onUpdateWallpaper("", "none") }) {
                        Text("Remove custom wallpaper")
                    }
                }
            }
        }
    }
}

@Composable
private fun HorizontalIconShapeSelectorRow(
    selectedStyle: TileLayoutStyle,
    onSelect: (TileLayoutStyle) -> Unit
) {
    val options = remember { TileLayoutStyle.entries.filter { it != TileLayoutStyle.COLORED } }
    val colors = MaterialTheme.colorScheme
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(options, key = { it.name }) { style ->
            val isSelected = selectedStyle == style
            val shortLabel = when (style) {
                TileLayoutStyle.PILL -> "Pill"
                TileLayoutStyle.ROUND -> "Round"
                TileLayoutStyle.SQUIRCLE -> "Squircle"
                TileLayoutStyle.NONE -> "None"
                TileLayoutStyle.HIDDEN -> "Hidden"
                TileLayoutStyle.COLORED -> "Colored"
            }
            Surface(
                modifier = Modifier
                    .size(width = 86.dp, height = 68.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelect(style) },
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) colors.primaryContainer.copy(alpha = 0.72f) else colors.surfaceContainerHigh,
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) colors.primary else colors.outlineVariant.copy(alpha = 0.6f)
                )
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colors.primary)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when (style) {
                            TileLayoutStyle.PILL -> Box(
                                modifier = Modifier
                                    .size(width = 36.dp, height = 18.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.35f))
                            )
                            TileLayoutStyle.ROUND -> Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.35f))
                            )
                            TileLayoutStyle.SQUIRCLE -> Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (isSelected) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.35f))
                            )
                            TileLayoutStyle.NONE -> Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .border(
                                        1.5.dp,
                                        if (isSelected) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.45f),
                                        RoundedCornerShape(6.dp)
                                    )
                            )
                            TileLayoutStyle.HIDDEN -> Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Hidden",
                                tint = if (isSelected) colors.primary else colors.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            TileLayoutStyle.COLORED -> Unit
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HorizontalSideWindowShapeSelectorRow(
    selectedShape: SideWindowShortcutLayout,
    onSelect: (SideWindowShortcutLayout) -> Unit
) {
    val options = remember { SideWindowShortcutLayout.selectableShapes }
    val colors = MaterialTheme.colorScheme
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("side_window_shape_selector_row"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(options, key = { it.name }) { style ->
            val isSelected = selectedShape.effectiveShape == style
            val fillTint = if (isSelected) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.35f)
            Surface(
                modifier = Modifier
                    .size(width = 86.dp, height = 68.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelect(style) }
                    .testTag("side_window_shape_${style.name.lowercase()}"),
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) colors.primaryContainer.copy(alpha = 0.72f) else colors.surfaceContainerHigh,
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) colors.primary else colors.outlineVariant.copy(alpha = 0.6f)
                )
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colors.primary)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when (style) {
                            SideWindowShortcutLayout.PILL,
                            SideWindowShortcutLayout.COLORED -> Box(
                                modifier = Modifier
                                    .size(width = 36.dp, height = 18.dp)
                                    .clip(CircleShape)
                                    .background(fillTint)
                            )
                            SideWindowShortcutLayout.SQUARE -> Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(fillTint)
                            )
                            SideWindowShortcutLayout.MATERIAL -> Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(
                                        RoundedCornerShape(
                                            topStart = 9.dp,
                                            topEnd = 3.dp,
                                            bottomEnd = 9.dp,
                                            bottomStart = 3.dp
                                        )
                                    )
                                    .background(fillTint)
                            )
                            SideWindowShortcutLayout.ROUND -> Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(fillTint)
                            )
                            SideWindowShortcutLayout.SQUIRCLE -> Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(fillTint)
                            )
                            SideWindowShortcutLayout.NONE -> Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .border(
                                        1.5.dp,
                                        if (isSelected) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.45f),
                                        RoundedCornerShape(6.dp)
                                    )
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = style.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalVisibilityToggle(
    checked: Boolean,
    contentDescription: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.surfaceContainerHighest.copy(alpha = 0.55f)
            checked -> colors.primary
            else -> colors.surfaceContainerHighest
        },
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "min_toggle_track"
    )
    val trackBorder by animateColorAsState(
        targetValue = when {
            !enabled -> colors.outline.copy(alpha = 0.3f)
            checked -> colors.primary
            else -> colors.outline.copy(alpha = 0.72f)
        },
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "min_toggle_border"
    )
    val thumbColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.onSurfaceVariant.copy(alpha = 0.38f)
            checked -> colors.onPrimary
            else -> colors.onSurfaceVariant.copy(alpha = 0.78f)
        },
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "min_toggle_thumb_color"
    )
    val thumbSize by animateDpAsState(
        targetValue = if (checked) 16.dp else 12.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = 480f
        ),
        label = "min_toggle_thumb_size"
    )
    val thumbOffsetX by animateDpAsState(
        targetValue = if (checked) 21.dp else 5.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = 480f
        ),
        label = "min_toggle_thumb_offset"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(
                enabled = enabled,
                onClickLabel = contentDescription,
                role = Role.Switch,
                onClick = onToggle
            )
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Switch
                this.stateDescription = if (checked) "Visible" else "Hidden"
            }
            .padding(horizontal = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .width(40.dp)
                .height(22.dp)
                .clip(CircleShape)
                .background(trackColor, CircleShape)
                .border(1.dp, trackBorder, CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffsetX)
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(thumbColor, CircleShape)
            )
        }
    }
}
