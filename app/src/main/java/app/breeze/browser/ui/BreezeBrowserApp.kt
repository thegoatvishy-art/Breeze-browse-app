package app.breeze.browser.ui

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon as AndroidIcon
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.view.MotionEvent
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import app.breeze.browser.R
import app.breeze.browser.browser.AdBlocker
import app.breeze.browser.browser.PublicMediaStorageHelper
import app.breeze.browser.browser.SplitPane
import app.breeze.browser.browser.SplitScreenState
import app.breeze.browser.browser.screenshot.LongScreenshotCropBounds
import app.breeze.browser.browser.screenshot.LongScreenshotEngine
import app.breeze.browser.ui.components.LongScreenshotCaptureProgressPill
import app.breeze.browser.ui.components.LongScreenshotEditorDialog
import app.breeze.browser.ui.components.SplitScreenLayout
import app.breeze.browser.browser.adblock.AdBlockConfiguration
import app.breeze.browser.browser.adblock.AdBlockCustomConfig
import app.breeze.browser.browser.adblock.AdBlockPreset
import app.breeze.browser.browser.adblock.AdBlockSubscriptionSource
import app.breeze.browser.browser.adblock.FilterSubscriptionManager
import app.breeze.browser.browser.BreezeWebViewFactory
import app.breeze.browser.browser.DarkReaderManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import app.breeze.browser.browser.DownloadNotificationManager
import app.breeze.browser.browser.MultiPartDownloader
import app.breeze.browser.browser.BackNavigationAction
import app.breeze.browser.browser.BackNavigationController
import app.breeze.browser.browser.PrivacySnapshot
import app.breeze.browser.browser.ProfileWebViewManager
import app.breeze.browser.browser.TabPreviewCache
import app.breeze.browser.browser.TabRedirectTracker
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.browser.WebViewCallbacks
import app.breeze.browser.browser.globalPrivacySnapshot
import app.breeze.browser.browser.privacy.ClearDataSelection
import app.breeze.browser.browser.privacy.DownloadSecurityAssessment
import app.breeze.browser.browser.privacy.ExternalIntentAssessment
import app.breeze.browser.browser.privacy.PermissionDecision
import app.breeze.browser.browser.privacy.PrivacySettingsConfig
import app.breeze.browser.browser.privacy.SiteEntrySummary
import app.breeze.browser.browser.privacy.SitePermissionRecord
import app.breeze.browser.browser.privacy.SitePermissionType
import app.breeze.browser.browser.privacy.SiteSecurityValidator
import app.breeze.browser.browser.privacy.SiteSettingsManager
import app.breeze.browser.browser.privacy.SiteSettingsPolicyConfig
import app.breeze.browser.browser.privacy.SiteSettingsSubSection
import app.breeze.browser.browser.privacy.TabSecurityTelemetry
import app.breeze.browser.browser.privacy.WebViewPrivacyManager
import app.breeze.browser.browser.security.AutofillAnchorRect
import app.breeze.browser.browser.security.CredentialUpsertOutcome
import app.breeze.browser.browser.security.PasswordSecurityHelper
import app.breeze.browser.browser.security.PasswordUnlockMethod
import app.breeze.browser.browser.security.VaultStatus
import app.breeze.browser.ui.components.PerSitePrivacyDashboardDialog
import app.breeze.browser.data.ActivePanel
import app.breeze.browser.data.ArchivedTabEntry
import app.breeze.browser.data.ArchivedTabGroup
import app.breeze.browser.data.BackupCategory
import app.breeze.browser.data.BlockedElementRule
import app.breeze.browser.data.BookmarkItem
import app.breeze.browser.data.BrowserProfile
import app.breeze.browser.data.BreezeSoundEffects
import app.breeze.browser.data.BreezeSoundEvent
import app.breeze.browser.data.BrowserShortcutAction
import app.breeze.browser.data.BrowserStore
import app.breeze.browser.data.BrowserTab
import app.breeze.browser.data.ContextMenuOption
import app.breeze.browser.data.TabLockPolicy
import app.breeze.browser.data.MaterialColorPalette
import app.breeze.browser.data.CrashDiagnosticsLogger
import app.breeze.browser.data.CustomizationSubSection
import app.breeze.browser.data.DownloadItem
import app.breeze.browser.data.DuplicatePolicy
import app.breeze.browser.data.ElementPickerState
import app.breeze.browser.data.FavoriteSite
import app.breeze.browser.data.GrabberCategory
import app.breeze.browser.data.HistoryItem
import app.breeze.browser.data.MediaItem
import app.breeze.browser.data.NewDownloadDraft
import app.breeze.browser.data.PROFILE_WALLPAPER_PRESETS
import app.breeze.browser.data.ReaderArticle
import app.breeze.browser.data.SavedCredential
import app.breeze.browser.data.SavedPageItem
import app.breeze.browser.data.SearchBarSwipeAction
import app.breeze.browser.data.SettingsSection
import app.breeze.browser.data.SideWindowOption
import app.breeze.browser.data.SiteConfig
import app.breeze.browser.data.TabGroup
import app.breeze.browser.data.TabProvenance
import app.breeze.browser.data.TabSwitcherStyle
import app.breeze.browser.data.ThemeMode
import app.breeze.browser.data.ToolbarIconId
import app.breeze.browser.data.ToolbarQuickShortcut
import app.breeze.browser.data.ToolbarStyle
import app.breeze.browser.data.mergeUniqueBlockedElementRules
import app.breeze.browser.data.resolveSecurityIconStatus
import app.breeze.browser.data.resolveToolbarLongPressShortcut
import androidx.compose.runtime.collectAsState
import app.breeze.browser.data.AppUpdateManager
import app.breeze.browser.data.AppUpdater
import app.breeze.browser.data.PasswordSaveRequest
import app.breeze.browser.ui.components.FloatingUpdateProgressIndicator
import app.breeze.browser.ui.components.UpdateBottomSheetOverlay
import app.breeze.browser.data.VideoPlaybackSession
import app.breeze.browser.data.GuestSessionManager
import app.breeze.browser.data.ResumeSupportState
import app.breeze.browser.data.UserAgentMode
import app.breeze.browser.data.UserScriptEntry
import app.breeze.browser.data.WebContextHitTarget
import app.breeze.browser.ui.components.BreezeCombinedToolbar
import app.breeze.browser.ui.components.BreezeIcons
import app.breeze.browser.ui.components.BreezeLaunchSplashOverlay
import app.breeze.browser.ui.components.BreezeSplitBottomToolbar
import app.breeze.browser.ui.components.BreezeSplitTopToolbar
import app.breeze.browser.ui.components.BrowserTabBar
import app.breeze.browser.ui.components.FullScreenVideoPlayer
import app.breeze.browser.ui.components.ChromeStyleOverflowMenu
import app.breeze.browser.ui.components.ClearBrowsingDataDialog
import app.breeze.browser.ui.components.ElementPickerOverlay
import app.breeze.browser.ui.components.ExternalAppPromptDialog
import app.breeze.browser.ui.components.FavoriteEditorDialog
import app.breeze.browser.ui.components.FindInPageBar
import app.breeze.browser.ui.components.MediaGrabberSheet
import app.breeze.browser.ui.components.NewDownloadDialog
import app.breeze.browser.ui.components.PasswordPinUnlockDialog
import app.breeze.browser.ui.components.ProfileAuthHelper
import app.breeze.browser.ui.components.ProfileEditorDialog
import app.breeze.browser.ui.components.ProfileLockGateOverlay
import app.breeze.browser.ui.components.ProfileSwitcherDialog
import app.breeze.browser.ui.components.ReaderModeOverlay
import app.breeze.browser.ui.components.RecentStyleTabSwitcher
import app.breeze.browser.ui.components.SearchEnginePillBar
import app.breeze.browser.ui.components.SearchOverlayPage
import app.breeze.browser.ui.components.SitePermissionPromptDialog
import app.breeze.browser.ui.components.SuspiciousDownloadWarningDialog
import app.breeze.browser.ui.components.TextSizeDialog
import app.breeze.browser.ui.components.UserAgentDialog
import app.breeze.browser.ui.components.VideoPlayerLauncherDialog
import app.breeze.browser.ui.components.WebContextMenuDialog
import app.breeze.browser.ui.components.formatTime12h
import app.breeze.browser.ui.components.resolveClampedTargetTabIndex
import app.breeze.browser.ui.home.HomePage
import app.breeze.browser.ui.panels.AboutPanel
import app.breeze.browser.ui.panels.BookmarksPanel
import app.breeze.browser.ui.panels.DownloadsPanel
import app.breeze.browser.ui.panels.HistoryPanel
import app.breeze.browser.ui.panels.SavedPagesPanel
import app.breeze.browser.ui.panels.SettingsPanel
import app.breeze.browser.ui.theme.BreezeTheme
import app.breeze.browser.ui.theme.ThemeSyncHelper
import app.breeze.browser.ui.webapp.InstallWebAppSheet
import app.breeze.browser.ui.webapp.InstalledAppsManagerSheet
import app.breeze.browser.webapp.InstalledWebApp
import app.breeze.browser.webapp.WebAppAndroidManager
import app.breeze.browser.webapp.WebAppDraft
import app.breeze.browser.webapp.WebAppHostScreen
import app.breeze.browser.webapp.WebAppManifestInspector
import app.breeze.browser.webapp.WebAppRules
import app.breeze.browser.webapp.WebAppStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private data class AutofillPromptState(
    val tabId: Long,
    val host: String,
    val pageUrl: String,
    val anchor: AutofillAnchorRect
)

@Composable
fun BreezeBrowserApp(
    windowSizeClass: WindowSizeClass,
    initialExternalUrl: String? = null,
    launchWebAppId: String? = null,
    launchWebAppToken: Int = 0,
    openDownloadsToken: Int = 0,
    volumeScrollToken: Int = 0,
    volumeScrollDirection: Int = 0,
    onVolumeKeysScrollActiveChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val store = remember { BrowserStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var installedWebApps by remember { mutableStateOf<List<InstalledWebApp>>(emptyList()) }
    var installWebAppDraft by remember { mutableStateOf<WebAppDraft?>(null) }
    var installWebAppLoading by remember { mutableStateOf(false) }
    var showInstalledAppsManager by remember { mutableStateOf(false) }
    var managerInitialDetailAppId by remember { mutableStateOf<String?>(null) }
    var activeBrowserWebApp by remember { mutableStateOf<InstalledWebApp?>(null) }

    LaunchedEffect(launchWebAppToken) {
        if (launchWebAppToken > 0 && !launchWebAppId.isNullOrBlank()) {
            val found = WebAppStore.getById(context, launchWebAppId)
            if (found != null) {
                WebAppStore.touchLaunched(context, found.id)
                installedWebApps = WebAppStore.loadAll(context)
                activeBrowserWebApp = found
            }
        }
    }

    val pageSwipeOffsetX = remember { Animatable(0f) }
    val pageSwipeAlpha = remember { Animatable(1f) }
    fun showMessage(msg: String) {
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled dynamically when notifying. */ }

    // Dynamic isolated profiles (Personal / Work / Study + user-created)
    val profiles = remember { mutableStateListOf<BrowserProfile>().apply { addAll(store.loadProfiles()) } }
    var activeProfile by remember { mutableStateOf(store.activeProfile) }
    val initialExtraSettings = remember { store.loadExtraSettings() }
    var isProfileLockGateVisible by remember {
        mutableStateOf(
            (activeProfile.isLocked || initialExtraSettings.appLockEnabled) &&
                ProfileAuthHelper.isDeviceSecure(context)
        )
    }
    var guestSessionHandle by remember { mutableStateOf<GuestSessionManager.GuestSessionHandle?>(null) }
    var preGuestProfile by remember { mutableStateOf<BrowserProfile?>(null) }
    var preGuestWasLocked by remember { mutableStateOf(false) }
    val isGuestSession = activeProfile.isGuest
    var showProfileEditor by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<BrowserProfile?>(null) }
    var pendingLegacyAuthAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val legacyAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val action = pendingLegacyAuthAction
        pendingLegacyAuthAction = null
        if (result.resultCode == Activity.RESULT_OK) {
            action?.invoke()
        }
    }

    // Persistent preferences & lists
    var toolbarStyle by remember { mutableStateOf(store.loadToolbarStyle()) }
    var searchEngine by remember { mutableStateOf(store.loadSearchEngine()) }
    var themeMode by remember { mutableStateOf(store.loadThemeMode()) }
    var useDynamicColor by remember { mutableStateOf(store.loadUseDynamicColor()) }
    var dynamicBgTintEnabled by remember { mutableStateOf(store.loadDynamicBgTintEnabled()) }
    var dynamicBgTintIntensity by remember { mutableFloatStateOf(store.loadDynamicBgTintIntensity()) }
    var webViewInitError by remember { mutableStateOf<String?>(null) }
    var colorPalette by remember { mutableStateOf(store.loadColorPalette()) }
    var customAccentSeed by remember { mutableLongStateOf(store.loadCustomAccentSeed()) }
    var forceDarkWeb by remember { mutableStateOf(store.loadForceDarkWeb()) }
    var tabSwitcherStyle by remember { mutableStateOf(TabSwitcherStyle.RECENT_STYLE) }
    var downloadsViewMode by remember { mutableStateOf(store.loadDownloadsViewMode()) }
    var textZoomPercent by remember { mutableIntStateOf(store.loadTextZoomPercent()) }
    var globalDesktopMode by remember { mutableStateOf(store.loadGlobalDesktopMode()) }
    var httpsOnlyMode by remember { mutableStateOf(store.loadHttpsOnlyMode()) }
    var globalJsEnabled by remember { mutableStateOf(store.loadJavaScriptEnabled()) }
    var privacyConfig by remember { mutableStateOf(store.loadPrivacyConfig()) }
    var privacyStats by remember { mutableStateOf(WebViewPrivacyManager.readStatsSnapshot()) }
    var sslErrorPrompt by remember { mutableStateOf<Pair<String, String>?>(null) }
    var adBlockEnabled by remember { mutableStateOf(store.loadAdBlockEnabled()) }
    var adBlockPreset by remember { mutableStateOf(store.loadAdBlockPreset()) }
    var previousAdBlockPreset by remember { mutableStateOf(store.loadPreviousAdBlockPreset()) }
    var adBlockCustomConfig by remember { mutableStateOf(store.loadAdBlockCustomConfig()) }
    var remoteSubscriptions by remember { mutableStateOf(store.loadRemoteSubscriptions()) }
    val cachedSubscriptionRules = remember { mutableStateMapOf<String, List<String>>() }
    var temporaryAdBlockDisabledHosts by remember { mutableStateOf(emptySet<String>()) }
    val subscriptionDownloadJobs = remember { mutableStateMapOf<String, Job>() }
    val subscriptionDownloadProgress = remember { mutableStateMapOf<String, FilterSubscriptionManager.UpdateProgress>() }
    val isUpdatingSubscriptions = subscriptionDownloadJobs.isNotEmpty()
    val subscriptionUpdateProgress = subscriptionDownloadProgress.values.firstOrNull()
    var antiAdblockPrompt by remember { mutableStateOf<Pair<String, String>?>(null) }
    val dismissedAntiAdblockHosts = remember { mutableSetOf<String>() }
    val adBlockCache = remember(context) {
        FilterSubscriptionManager.SnapshotFileCache(java.io.File(context.filesDir, "adblock_cache"))
    }
    val subscriptionSemaphore = remember { Semaphore(4) }
    var blockedAdsCount by remember { mutableLongStateOf(store.loadBlockedAdsCount()) }
    var downloadSettings by remember { mutableStateOf(store.loadDownloadSettings()) }
    var extraSettings by remember { mutableStateOf(initialExtraSettings) }
    var homeCustomization by remember { mutableStateOf(store.loadHomeCustomization()) }
    var hiddenContextOptions by remember { mutableStateOf(store.loadHiddenContextOptions()) }
    var sideWindowCustomization by remember { mutableStateOf(store.loadSideWindowCustomization()) }
    var toolbarCustomization by remember { mutableStateOf(store.loadToolbarCustomization()) }
    var blockedSites by remember { mutableStateOf(store.loadBlockedSites()) }
    var dataSaverDisabledSites by remember { mutableStateOf(store.loadDataSaverDisabledSites()) }

    val favorites = remember { mutableStateListOf<FavoriteSite>().apply { addAll(store.loadFavorites()) } }
    val bookmarks = remember { mutableStateListOf<BookmarkItem>().apply { addAll(store.loadBookmarks()) } }
    val history = remember { mutableStateListOf<HistoryItem>().apply { addAll(store.loadHistory()) } }
    val downloads = remember { mutableStateListOf<DownloadItem>().apply { addAll(store.loadDownloads()) } }
    val savedPages = remember { mutableStateListOf<SavedPageItem>() }
    val customFilterDomains = remember { mutableStateListOf<String>().apply { addAll(store.loadCustomFilterDomains()) } }
    val siteConfigs = remember { mutableStateMapOf<String, SiteConfig>().apply { putAll(store.loadSiteConfigs()) } }
    val elementRules = remember { mutableStateListOf<BlockedElementRule>() }
    val credentials = remember { mutableStateListOf<SavedCredential>() }
    var vaultStatus by remember { mutableStateOf(VaultStatus.EMPTY) }
    var vaultErrorMessage by remember { mutableStateOf<String?>(null) }
    var passwordUnlockMethod by remember { mutableStateOf(store.loadPasswordUnlockMethod()) }
    var customPasswordPinLength by remember { mutableIntStateOf(store.loadCustomPasswordPinLength()) }
    var lastCleanupAtMs by remember { mutableLongStateOf(store.loadLastCleanupMs()) }
    val userScripts = remember { mutableStateListOf<UserScriptEntry>() }
    var sitePolicy by remember { mutableStateOf(store.loadSiteSettingsPolicy()) }
    val permissionRecords = remember {
        mutableStateListOf<SitePermissionRecord>().apply {
            val loaded = store.loadSitePermissionRecords()
            val (kept, removed) = SiteSecurityValidator.pruneUnusedPermissions(
                records = loaded,
                enabled = sitePolicy.autoRemoveUnusedPermissions,
                inactivityDays = sitePolicy.unusedPermissionDays,
                nowMs = System.currentTimeMillis()
            )
            if (removed > 0) store.saveSitePermissionRecords(kept)
            addAll(kept)
        }
    }
    var allSites by remember { mutableStateOf<List<SiteEntrySummary>>(emptyList()) }
    var pendingWebPermission by remember { mutableStateOf<Triple<String, List<SitePermissionType>, PermissionRequest>?>(null) }
    var pendingGeoPermission by remember { mutableStateOf<Pair<String, GeolocationPermissions.Callback>?>(null) }
    var pendingExternalAppPrompt by remember { mutableStateOf<Pair<ExternalIntentAssessment, String>?>(null) }
    var pendingSuspiciousDownload by remember { mutableStateOf<Pair<NewDownloadDraft, DownloadSecurityAssessment>?>(null) }
    var pendingRuntimePermissionCallback by remember { mutableStateOf<((Map<String, Boolean>) -> Unit)?>(null) }
    val siteRuntimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val cb = pendingRuntimePermissionCallback
        pendingRuntimePermissionCallback = null
        cb?.invoke(grants)
    }

    // Tab & Group & Archive state (persisted per isolated profile)
    val initialLoadedTabs = remember { store.loadOpenTabs() }
    val initialTabId = remember {
        val savedId = store.loadActiveTabId()
        if (initialLoadedTabs.any { it.id == savedId }) savedId
        else initialLoadedTabs.firstOrNull()?.id ?: store.nextId()
    }
    val tabs = remember {
        mutableStateListOf<BrowserTab>().apply {
            if (initialLoadedTabs.isNotEmpty()) {
                addAll(initialLoadedTabs)
            } else {
                add(
                    BrowserTab(
                        id = initialTabId,
                        isIncognito = extraSettings.defaultIncognito,
                        desktopMode = globalDesktopMode
                    )
                )
            }
        }
    }
    val tabGroups = remember { mutableStateListOf<TabGroup>().apply { addAll(store.loadTabGroups()) } }
    val archivedTabs = remember { mutableStateListOf<ArchivedTabEntry>() }
    val archivedGroups = remember { mutableStateListOf<ArchivedTabGroup>() }
    var activeTabId by remember { mutableLongStateOf(initialTabId) }
    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull() ?: BrowserTab(id = -1L)

    // Split Screen & Long Screenshot state (reusing existing tabs and WebView pool)
    var splitState by remember { mutableStateOf(SplitScreenState()) }
    var longScreenshotJob by remember { mutableStateOf<Job?>(null) }
    var isCapturingLongScreenshot by remember { mutableStateOf(false) }
    var longScreenshotProgress by remember { mutableFloatStateOf(0f) }
    var capturedLongScreenshot by remember { mutableStateOf<Bitmap?>(null) }
    var longScreenshotPageTitle by remember { mutableStateOf("") }
    var isSavingLongScreenshot by remember { mutableStateOf(false) }
    var isSharingLongScreenshot by remember { mutableStateOf(false) }
    var longScreenshotSaved by remember { mutableStateOf(false) }
    var longScreenshotStatus by remember { mutableStateOf<String?>(null) }
    var pendingScreenshotSaveCrop by remember { mutableStateOf<LongScreenshotCropBounds?>(null) }

    val legacyScreenshotPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pendingBounds = pendingScreenshotSaveCrop
        pendingScreenshotSaveCrop = null
        val bmp = capturedLongScreenshot
        if (granted && pendingBounds != null && bmp != null && !bmp.isRecycled) {
            isSavingLongScreenshot = true
            longScreenshotStatus = null
            scope.launch {
                val cropped = runCatching {
                    LongScreenshotEngine.cropBitmap(bmp, pendingBounds)
                }.getOrElse { err ->
                    isSavingLongScreenshot = false
                    longScreenshotStatus = err.message ?: "Failed to crop screenshot"
                    return@launch
                }
                val saveRes = LongScreenshotEngine.saveScreenshotToGallery(
                    context = context,
                    bitmap = cropped,
                    pageTitle = longScreenshotPageTitle
                )
                if (cropped !== bmp && !cropped.isRecycled) cropped.recycle()
                isSavingLongScreenshot = false
                saveRes.onSuccess { saved ->
                    longScreenshotSaved = true
                    longScreenshotStatus = "Saved to ${saved.displayLocation}"
                }.onFailure { err ->
                    longScreenshotSaved = false
                    longScreenshotStatus = err.message ?: "Could not save screenshot"
                }
            }
        } else if (!granted) {
            longScreenshotSaved = false
            longScreenshotStatus = "Storage permission is required to save screenshots"
        }
    }

    val legacyDownloadPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            showMessage("Storage permission needed to save to Downloads on this Android version")
        }
    }

    // Pooled native WebView instances & active parallel download jobs
    val webViews = remember { mutableStateMapOf<Long, WebView>() }
    val tabRedirectTrackers = remember { mutableStateMapOf<Long, TabRedirectTracker>() }
    val downloadJobs = remember { mutableMapOf<Long, Job>() }
    val downloadHeaders = remember { mutableStateMapOf<Long, Pair<String, String>>() }
    val downloadCookies = remember { mutableStateMapOf<Long, String>() }
    val downloadProfiles = remember { mutableStateMapOf<Long, Pair<String, Boolean>>() }
    val lastNotifMs = remember { mutableMapOf<Long, Long>() }
    val lastDownloadSaveMs = remember { mutableMapOf<Long, Long>() }

    fun cookiesForDownload(
        targetUrl: String,
        pageUrl: String = "",
        profileId: String = activeProfile.id,
        isIncognito: Boolean = activeTab.isIncognito
    ): String {
        val cm = ProfileWebViewManager.isolatedCookieManagerOrNull(profileId, isIncognito) ?: return ""
        val targetCookie = runCatching { cm.getCookie(targetUrl) }.getOrNull()
        val sameOriginPageCookie = if (
            pageUrl.isNotBlank() && MultiPartDownloader.shouldAttachCookieForReferer(targetUrl, pageUrl)
        ) {
            runCatching { cm.getCookie(pageUrl) }.getOrNull()
        } else null
        return MultiPartDownloader.mergeCookieStrings(targetCookie, sameOriginPageCookie).orEmpty()
    }

    // UI overlay state
    var activePanel by remember { mutableStateOf(ActivePanel.NONE) }
    var settingsInitialSection by remember { mutableStateOf<SettingsSection?>(null) }
    var settingsInitialCustomSub by remember { mutableStateOf<CustomizationSubSection?>(null) }
    var settingsInitialSiteSub by remember { mutableStateOf<SiteSettingsSubSection?>(null) }
    var settingsInitialSiteHost by remember { mutableStateOf<String?>(null) }
    var settingsScrollToGrabber by remember { mutableStateOf(false) }
    var settingsScrollToVideoPlayer by remember { mutableStateOf(false) }
    var settingsScrollToTranslate by remember { mutableStateOf(false) }
    var settingsScrollToAdBlockAlerts by remember { mutableStateOf(false) }
    var settingsScrollToSavedElements by remember { mutableStateOf(false) }
    var aboutScrollToDonateToken by remember { mutableIntStateOf(0) }
    val translatedOriginalUrls = remember { mutableStateMapOf<Long, String>() }
    var overflowExpanded by remember { mutableStateOf(false) }
    var showTabManager by remember { mutableStateOf(false) }
    var showProfileSwitcher by remember { mutableStateOf(false) }
    var isFullScreen by remember { mutableStateOf(false) }
    var isScrollingDown by remember { mutableStateOf(false) }
    var contextMenuTarget by remember { mutableStateOf<WebContextHitTarget?>(null) }
    var previewPageUrl by remember { mutableStateOf<String?>(null) }
    var selectedTextTranslateTarget by remember { mutableStateOf<String?>(null) }

    // Media Grabber + live toolbar badge state
    var showMediaSheet by remember { mutableStateOf(false) }
    var isScanningMedia by remember { mutableStateOf(false) }
    var pageDetectedMedia by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var grabberItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }

    // Shared New Download dialog (used by '+' in Downloads AND 'Download' in Media Grabber!)
    var showNewDownloadDialog by remember { mutableStateOf(false) }
    var newDownloadDraft by remember { mutableStateOf<NewDownloadDraft?>(null) }
    var pendingDuplicatePrompt by remember { mutableStateOf<PendingDownloadRequest?>(null) }
    val overwriteOnStartIds = remember { mutableStateMapOf<Long, Boolean>() }
    val suppressedDownloadUrls = remember { mutableMapOf<String, Long>() }
    val handledDownloadUrls = remember { mutableSetOf<String>() }
    val autoLoadedTabUrlMap = remember { mutableMapOf<Long, String>() }
    val pendingPopupTransportTabIds = remember { mutableSetOf<Long>() }
    var downloadPillBanner by remember { mutableStateOf<DownloadPillBanner?>(null) }
    var downloadsInitialTabIndex by remember { mutableIntStateOf(0) }
    var downloadsTabToken by remember { mutableIntStateOf(0) }
    fun showDownloadPill(message: String, targetTabIndex: Int = 0) {
        downloadPillBanner = DownloadPillBanner(
            id = System.nanoTime(),
            message = message,
            targetTabIndex = targetTabIndex
        )
    }
    LaunchedEffect(downloadPillBanner?.id) {
        val currentId = downloadPillBanner?.id ?: return@LaunchedEffect
        delay(2_600L)
        if (downloadPillBanner?.id == currentId) {
            downloadPillBanner = null
        }
    }
    var elementsSavedPillToken by remember { mutableIntStateOf(0) }
    var showElementsSavedPill by remember { mutableStateOf(false) }
    fun triggerElementsSavedPill() {
        showElementsSavedPill = true
        elementsSavedPillToken++
    }
    LaunchedEffect(elementsSavedPillToken) {
        if (elementsSavedPillToken == 0 || !showElementsSavedPill) return@LaunchedEffect
        val token = elementsSavedPillToken
        delay(3_500L)
        if (elementsSavedPillToken == token) {
            showElementsSavedPill = false
        }
    }

    // Full-screen built-in player session, website fullscreen fallback view, and Home shortcut popup
    var videoSession by remember { mutableStateOf<VideoPlaybackSession?>(null) }
    var websiteFullscreenView by remember {
        mutableStateOf<Pair<android.view.View, android.webkit.WebChromeClient.CustomViewCallback>?>(null)
    }
    var playOnlineChoice by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showVideoLauncherDialog by remember { mutableStateOf(false) }

    // App update state (application-scoped coordinator surviving rotation & navigation)
    val updateState by AppUpdateManager.state.collectAsState()

    // Password save offer & autofill suggestion state
    var pendingPasswordSave by remember { mutableStateOf<PasswordSaveRequest?>(null) }
    var autofillPrompt by remember { mutableStateOf<AutofillPromptState?>(null) }
    var pendingAutofillCred by remember { mutableStateOf<SavedCredential?>(null) }
    var autofillPinCred by remember { mutableStateOf<SavedCredential?>(null) }
    var autofillPinTabId by remember { mutableLongStateOf(-1L) }
    val autofilledTabs = remember { mutableStateMapOf<Long, Boolean>() }
    val tabSecurityTelemetry = remember { mutableStateMapOf<Long, TabSecurityTelemetry>() }
    var lastSubmittedCredKey by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var tabMomentumJob by remember { mutableStateOf<Job?>(null) }
    var webViewportSize by remember { mutableStateOf(IntSize.Zero) }

    fun captureTabPreview(tab: BrowserTab?) {
        if (tab == null || tab.isHome) return
        TabPreviewCache.capture(
            tabId = tab.id,
            webView = webViews[tab.id],
            isIncognito = tab.isIncognito || activeProfile.isGuest,
            context = context.applicationContext,
            profileId = activeProfile.id
        )
    }

    LaunchedEffect(activeProfile.id) {
        if (!activeProfile.isGuest) {
            TabPreviewCache.preloadProfile(context.applicationContext, activeProfile.id, tabs.toList())
        }
    }

    LaunchedEffect(Unit) {
        AppUpdateManager.hydratePreferences(context)
        AppUpdateManager.cleanupOldFilesAsync(context)
        delay(1200L)
        AppUpdateManager.checkForUpdates(context, isManual = false)
    }

    var showFavoriteDialog by remember { mutableStateOf(false) }
    var editingFavorite by remember { mutableStateOf<FavoriteSite?>(null) }
    var showSiteInfoDialog by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findActiveMatch by remember { mutableIntStateOf(0) }
    var findTotalMatches by remember { mutableIntStateOf(0) }
    var showTextSizeDialog by remember { mutableStateOf(false) }
    var showUserAgentDialog by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var showElementPicker by remember { mutableStateOf(false) }
    var pickerState by remember { mutableStateOf(ElementPickerState()) }
    var readerArticle by remember { mutableStateOf<ReaderArticle?>(null) }
    var focusSearchToken by remember { mutableIntStateOf(0) }
    var homeFocusSearchToken by remember { mutableIntStateOf(0) }
    var showSearchOverlay by remember { mutableStateOf(false) }
    var isSearchBarExpanded by remember { mutableStateOf(false) }
    var searchLiveQuery by remember { mutableStateOf("") }
    var searchClearFocusToken by remember { mutableIntStateOf(0) }
    var searchQueryOverride by remember { mutableStateOf("") }
    var searchQueryOverrideToken by remember { mutableIntStateOf(0) }
    var pendingRedirectPrompt by remember { mutableStateOf<Triple<Long, String, String>?>(null) }
    var pendingAutoDownloadPopup by remember { mutableStateOf(false) }
    var pendingRefreshDownloadId by remember { mutableStateOf<Long?>(null) }
    var pendingIncompatibleLinkPrompt by remember { mutableStateOf<Pair<DownloadItem, app.breeze.browser.browser.LinkCompatibilityResult>?>(null) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    var webPullOffsetPx by remember { mutableFloatStateOf(0f) }
    var webPullRefreshing by remember { mutableStateOf(false) }
    // Always play the full Breeze icon animation on app launch (starting immediately on frame 1
    // with zero pre-start/post-finish dead delays while keeping original animation speeds).
    var showLaunchSplash by remember {
        mutableStateOf(
            initialExternalUrl == null &&
                openDownloadsToken == 0
        )
    }

    LaunchedEffect(
        activeTabId,
        activeTab.url,
        activeTab.isHome,
        activeTab.isIncognito,
        activePanel,
        showTabManager,
        showSearchOverlay,
        isSearchBarExpanded,
        showMediaSheet,
        showNewDownloadDialog,
        showVideoLauncherDialog,
        videoSession,
        isProfileLockGateVisible
    ) {
        val cur = autofillPrompt ?: return@LaunchedEffect
        if (cur.tabId != activeTabId ||
            cur.pageUrl != activeTab.url ||
            activeTab.isHome ||
            activeTab.isIncognito ||
            activePanel != ActivePanel.NONE ||
            showTabManager ||
            showSearchOverlay ||
            isSearchBarExpanded ||
            showMediaSheet ||
            showNewDownloadDialog ||
            showVideoLauncherDialog ||
            videoSession != null ||
            isProfileLockGateVisible
        ) {
            autofillPrompt = null
        }
    }

    var isMeteredNetwork by remember { mutableStateOf(MultiPartDownloader.isActiveNetworkMetered(context)) }
    val isExpandedWidth = windowSizeClass.widthSizeClass == WindowWidthSizeClass.Expanded

    fun syncPrivacySnapshotOnly(updateUiState: Boolean = true) {
        WebViewPrivacyManager.updateConfig(privacyConfig)
        globalPrivacySnapshot = PrivacySnapshot(
            httpsOnlyMode = httpsOnlyMode,
            globalJsEnabled = globalJsEnabled,
            forceDarkWeb = forceDarkWeb,
            siteConfigs = siteConfigs.toMap(),
            elementRules = elementRules.toList(),
            blockedSites = blockedSites,
            dataSaverEnabled = extraSettings.dataSaverEnabled,
            isMeteredNetwork = isMeteredNetwork,
            reduceMedia = extraSettings.reduceMedia,
            blockVideo = extraSettings.blockVideo,
            disableAutoplay = extraSettings.disableAutoplay,
            dataSaverDisabledSites = dataSaverDisabledSites,
            adBlockEnabled = adBlockEnabled,
            temporaryDisabledHosts = temporaryAdBlockDisabledHosts,
            trackingParamCleaningEnabled = adBlockCustomConfig.trackingParamCleaningEnabled,
            shortenerUnwrapEnabled = adBlockCustomConfig.shortenerUnwrapEnabled,
            antiAdblockDetectionEnabled = adBlockCustomConfig.antiAdblockDetectionEnabled,
            redirectPopupAlertEnabled = adBlockCustomConfig.redirectPopupAlertEnabled,
            privacyConfig = privacyConfig,
            warnSslErrors = true,
            siteSettingsPolicy = sitePolicy,
            incognitoKeyboardPrivacy = extraSettings.incognitoKeyboardPrivacy
        )
        if (updateUiState) {
            privacyStats = WebViewPrivacyManager.readStatsSnapshot()
        }
    }

    fun refreshAllSites() {
        SiteSettingsManager.loadAllSites(
            profileId = activeProfile.id,
            siteConfigs = siteConfigs.toMap(),
            permissionRecords = permissionRecords.toList(),
            privacyOverrides = privacyConfig.perSiteOverrides,
            history = history.toList()
        ) { entries ->
            allSites = entries
        }
    }

    fun effectivePermissionForHost(host: String, type: SitePermissionType): PermissionDecision {
        val norm = SiteSecurityValidator.normalizeAndValidateHost(host)
        if (norm.isNotEmpty()) {
            permissionRecords.firstOrNull {
                SiteSecurityValidator.normalizeAndValidateHost(it.host) == norm && it.permission == type
            }?.let { return it.decision }
        }
        return sitePolicy.defaultFor(type)
    }

    fun saveSitePermissionDecision(host: String, type: SitePermissionType, decision: PermissionDecision) {
        val norm = SiteSecurityValidator.normalizeAndValidateHost(host)
        if (norm.isEmpty()) return
        val now = System.currentTimeMillis()
        permissionRecords.removeAll {
            SiteSecurityValidator.normalizeAndValidateHost(it.host) == norm && it.permission == type
        }
        permissionRecords.add(
            SitePermissionRecord(
                host = norm,
                permission = type,
                decision = decision,
                lastVisitedMs = now,
                updatedAtMs = now
            )
        )
        store.saveSitePermissionRecords(permissionRecords.toList())
        refreshAllSites()
    }

    fun runClearBrowsingData(selection: ClearDataSelection, silent: Boolean = false) {
        val currentIsIncognito = activeTab.isIncognito
        SiteSettingsManager.clearBrowsingDataAsync(
            context = context,
            activeWebView = webViews[activeTab.id],
            profileId = activeProfile.id,
            selection = selection,
            onClearHistory = {
                history.clear()
                store.saveHistory(history)
            },
            onClearPermissions = {
                permissionRecords.clear()
                store.saveSitePermissionRecords(emptyList())
            },
            onClearOpenTabs = {
                if (!currentIsIncognito) {
                    val toRemove = tabs.filter { !it.isIncognito }
                    toRemove.forEach { t ->
                        webViews.remove(t.id)?.let { BreezeWebViewFactory.destroySafely(it) }
                        TabPreviewCache.remove(t.id)
                    }
                    tabs.removeAll { !it.isIncognito }
                    if (tabs.isEmpty()) {
                        val fresh = BrowserTab(
                            id = store.nextId(),
                            title = "New tab",
                            desktopMode = globalDesktopMode
                        )
                        tabs.add(fresh)
                        activeTabId = fresh.id
                    } else {
                        activeTabId = tabs.first().id
                    }
                    store.saveOpenTabs(tabs.toList(), activeTabId)
                }
            },
            onComplete = { result ->
                if (!currentIsIncognito) {
                    val now = System.currentTimeMillis()
                    lastCleanupAtMs = now
                    store.saveLastCleanupMs(now)
                }
                refreshAllSites()
                if (!silent) showMessage(result.message)
            },
            isIncognito = currentIsIncognito
        )
    }

    fun requestAndroidPermissionsThen(
        requiredPerms: List<String>,
        deniedLabel: String,
        onResult: (granted: Boolean) -> Unit
    ) {
        val missing = requiredPerms.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            onResult(true)
            return
        }
        pendingRuntimePermissionCallback = { grants ->
            val allGranted = missing.all { perm ->
                grants[perm] == true ||
                    ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
            if (allGranted) {
                onResult(true)
            } else {
                onResult(false)
                val activity = context as? Activity
                val permanentlyDenied = activity != null && missing.none { perm ->
                    ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
                }
                if (permanentlyDenied) {
                    scope.launch {
                        val res = snackbarHostState.showSnackbar(
                            message = "$deniedLabel blocked in Android settings",
                            actionLabel = "Settings",
                            duration = SnackbarDuration.Long
                        )
                        if (res == SnackbarResult.ActionPerformed) {
                            SiteSettingsManager.openAppSystemSettings(context)
                        }
                    }
                } else {
                    showMessage("$deniedLabel permission denied")
                }
            }
        }
        siteRuntimePermLauncher.launch(missing.toTypedArray())
    }

    fun buildAdBlockConfig(initialCount: Long? = null): AdBlockConfiguration {
        val disabledAdBlockHosts = siteConfigs.values
            .filter { it.adBlockEnabled == false }
            .map { it.host }
            .toSet()
        return AdBlockConfiguration(
            globalEnabled = adBlockEnabled,
            preset = adBlockPreset,
            customConfig = adBlockCustomConfig,
            legacyCustomDomains = customFilterDomains.toList(),
            disabledPageHosts = disabledAdBlockHosts,
            temporaryDisabledHosts = temporaryAdBlockDisabledHosts,
            cachedRemoteSubscriptionRules = cachedSubscriptionRules.toMap(),
            remoteSubscriptions = remoteSubscriptions,
            initialBlockedCount = initialCount
        )
    }

    fun refreshOpenWebViewsCosmeticCss() {
        webViews.values.forEach { wv ->
            val h = UrlUtils.canonicalHost(wv.url.orEmpty())
            if (h.isNotEmpty()) {
                BreezeWebViewFactory.applyCosmeticFilteringCss(wv, h)
                BreezeWebViewFactory.applyBlockedElementsCss(wv, h, elementRules)
            }
        }
    }

    fun syncEngineSnapshots(resetBlockedCounterTo: Long? = null, asyncCompile: Boolean = false) {
        val config = buildAdBlockConfig(initialCount = resetBlockedCounterTo)
        if (asyncCompile) {
            AdBlocker.updateConfigurationAsync(config)
        } else {
            AdBlocker.updateConfiguration(config)
        }
        syncPrivacySnapshotOnly()
    }

    fun runSubscriptionUpdates(
        targetId: String? = null,
        onlyEnabled: Boolean = false,
        isAuto: Boolean = false,
        onlyMissing: Boolean = false
    ) {
        val currentList = remoteSubscriptions
        val candidates = when {
            targetId != null -> currentList.filter { it.id == targetId }
            onlyEnabled -> currentList.filter { it.enabled && it.isRemote }
            else -> currentList.filter { it.isRemote }
        }.let { list ->
            if (onlyMissing) {
                list.filter { it.lastUpdatedMs == 0L && !adBlockCache.hasCurrent(it.id) }
            } else {
                list
            }
        }
        if (candidates.isEmpty()) {
            if (!isAuto && !onlyMissing) showMessage("Enable at least one filter subscription first")
            return
        }
        val targets = candidates.filter { it.id !in subscriptionDownloadJobs }
        if (targets.isEmpty()) {
            return
        }

        val isBatchSummary = targets.size > 1
        val remaining = AtomicInteger(targets.size)
        val updatedAny = AtomicInteger(0)
        val failedCount = AtomicInteger(0)

        targets.forEachIndexed { idx, subSnapshot ->
            val subId = subSnapshot.id
            // Seed an initial queued/starting progress entry immediately so the row reflects activity right away.
            subscriptionDownloadProgress[subId] = FilterSubscriptionManager.UpdateProgress(
                subscriptionId = subId,
                subscriptionName = subSnapshot.name,
                currentIndex = idx,
                totalCount = targets.size,
                bytesRead = 0L,
                totalBytes = -1L
            )
            lateinit var job: Job
            job = scope.launch {
                try {
                    val outcome = subscriptionSemaphore.withPermit {
                        withContext(Dispatchers.IO) {
                            FilterSubscriptionManager.updateSubscription(
                                subscription = subSnapshot,
                                cache = adBlockCache,
                                index = idx,
                                total = targets.size,
                                onProgress = { prog ->
                                    scope.launch {
                                        if (subscriptionDownloadJobs[subId] === job) {
                                            subscriptionDownloadProgress[subId] = prog
                                        }
                                    }
                                }
                            )
                        }
                    }
                    // Merge into the LATEST remoteSubscriptions so concurrent toggles never revert.
                    val merged = FilterSubscriptionManager.mergeSubscriptionOutcome(
                        currentList = remoteSubscriptions,
                        outcome = outcome
                    )
                    remoteSubscriptions = merged
                    store.saveRemoteSubscriptions(merged)

                    val latestEntry = merged.firstOrNull { it.id == subId }
                    if (outcome.updated && outcome.cachedRules != null && latestEntry?.enabled == true) {
                        cachedSubscriptionRules[subId] = outcome.cachedRules
                        updatedAny.incrementAndGet()
                    } else if (outcome.updated && outcome.cachedRules != null && latestEntry != null) {
                        updatedAny.incrementAndGet()
                    } else if (outcome.error != null) {
                        failedCount.incrementAndGet()
                    }

                    if (isAuto && remaining.get() == 1) {
                        val cfg = adBlockCustomConfig.copy(lastAutoUpdateCheckMs = System.currentTimeMillis())
                        adBlockCustomConfig = cfg
                        store.saveAdBlockCustomConfig(cfg)
                    }
                    syncEngineSnapshots(asyncCompile = true)
                    refreshOpenWebViewsCosmeticCss()
                } catch (ce: CancellationException) {
                    throw ce
                } finally {
                    subscriptionDownloadProgress.remove(subId)
                    if (subscriptionDownloadJobs[subId] === job) {
                        subscriptionDownloadJobs.remove(subId)
                    }
                    val left = remaining.decrementAndGet()
                    if (!isAuto && left == 0) {
                        val up = updatedAny.get()
                        val fail = failedCount.get()
                        when {
                            isBatchSummary && up > 0 && fail == 0 -> showMessage("Updated $up filter list(s)")
                            isBatchSummary && up > 0 && fail > 0 -> showMessage("Updated $up list(s); $fail failed")
                            !isBatchSummary && up > 0 && fail == 0 -> showMessage("Installed ${subSnapshot.name}")
                            fail > 0 -> showMessage("Subscription update failed (cached rules preserved)")
                        }
                    }
                }
            }
            subscriptionDownloadJobs[subId] = job
        }
    }

    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val mainHandler = Handler(Looper.getMainLooper())
        val callback = object : ConnectivityManager.NetworkCallback() {
            private fun refresh() {
                mainHandler.post {
                    val metered = MultiPartDownloader.isActiveNetworkMetered(context)
                    if (isMeteredNetwork != metered) {
                        isMeteredNetwork = metered
                        syncPrivacySnapshotOnly()
                        webViews.values.forEach { wv ->
                            BreezeWebViewFactory.applyDataSaverForHost(wv, UrlUtils.canonicalHost(wv.url.orEmpty()))
                        }
                    }
                }
            }

            override fun onAvailable(network: Network) = refresh()
            override fun onLost(network: Network) = refresh()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refresh()
        }
        try {
            cm?.registerDefaultNetworkCallback(callback)
        } catch (_: Throwable) {}
        onDispose {
            try {
                cm?.unregisterNetworkCallback(callback)
            } catch (_: Throwable) {}
        }
    }

    // Set lightweight pure-Kotlin privacy snapshot synchronously without mutating Compose state;
    // compile adblock engine and sync UI stats asynchronously so frame 1 stays safe and fast.
    remember {
        syncPrivacySnapshotOnly(updateUiState = false)
        CrashDiagnosticsLogger.logBreadcrumb("Startup", "Privacy snapshot initialized")
        true
    }

    LaunchedEffect(Unit) {
        val startupProfileId = activeProfile.id
        privacyStats = WebViewPrivacyManager.readStatsSnapshot()
        CrashDiagnosticsLogger.logBreadcrumb("Startup", "BreezeBrowserApp mounted")
        val deferred = withContext(Dispatchers.IO) {
            val webApps = WebAppStore.loadAll(context)
            val saved = store.loadSavedPages()
            val rules = store.loadBlockedElementRules()
            val scripts = store.loadUserScripts()
            val archTabs = store.loadArchivedTabs()
            val archGroups = store.loadArchivedGroups()
            val vault = store.loadCredentialsWithStatus()
            Triple(Triple(webApps, saved, rules), Triple(scripts, archTabs, archGroups), vault)
        }
        if (installedWebApps.isEmpty() && deferred.first.first.isNotEmpty()) {
            installedWebApps = deferred.first.first
        }
        if (activeProfile.id == startupProfileId) {
            if (savedPages.isEmpty() && deferred.first.second.isNotEmpty()) {
                savedPages.addAll(deferred.first.second)
            }
            if (elementRules.isEmpty() && deferred.first.third.isNotEmpty()) {
                elementRules.addAll(deferred.first.third)
            }
            if (userScripts.isEmpty() && deferred.second.first.isNotEmpty()) {
                userScripts.addAll(deferred.second.first)
            }
            if (archivedTabs.isEmpty() && deferred.second.second.isNotEmpty()) {
                archivedTabs.addAll(deferred.second.second)
            }
            if (archivedGroups.isEmpty() && deferred.second.third.isNotEmpty()) {
                archivedGroups.addAll(deferred.second.third)
            }
            if (credentials.isEmpty() && deferred.third.credentials.isNotEmpty()) {
                credentials.addAll(deferred.third.credentials)
            }
            vaultStatus = deferred.third.status
            vaultErrorMessage = deferred.third.errorMessage
        }
        val loaded = withContext(Dispatchers.IO) {
            val rulesMap = HashMap<String, List<String>>()
            val rollbackMap = HashMap<String, Boolean>()
            val startupSnapshot = remoteSubscriptions.toList()
            startupSnapshot.forEach { sub ->
                val rules = if (sub.enabled && adBlockCache.hasCurrent(sub.id)) {
                    adBlockCache.loadCachedRules(sub.id)
                } else emptyList()
                if (rules.isNotEmpty()) rulesMap[sub.id] = rules
                rollbackMap[sub.id] = adBlockCache.hasRollback(sub.id)
            }
            rollbackMap to rulesMap
        }
        // Merge only rollback metadata into the latest list so startup IO never reverts user toggles.
        remoteSubscriptions = remoteSubscriptions.map { sub ->
            sub.copy(hasRollbackSnapshot = loaded.first[sub.id] ?: sub.hasRollbackSnapshot)
        }
        loaded.second.forEach { (id, rules) ->
            if (id !in cachedSubscriptionRules) {
                cachedSubscriptionRules[id] = rules
            }
        }
        AdBlocker.updateConfigurationAsync(buildAdBlockConfig(initialCount = blockedAdsCount))

        // Background 24h auto-update check for enabled remote subscriptions
        delay(3000L)
        val now = System.currentTimeMillis()
        val autoDue = adBlockCustomConfig.autoUpdateSubscriptions &&
            remoteSubscriptions.any {
                it.enabled && it.isRemote && (now - it.lastUpdatedMs) >= FilterSubscriptionManager.AUTO_UPDATE_INTERVAL_MS
            }
        if (autoDue) {
            runSubscriptionUpdates(onlyEnabled = true, isAuto = true)
        }
    }

    val isDebuggableBuild = remember(context) { CrashDiagnosticsLogger.isDebugBuild(context) }
    var webDebuggingApplied by remember { mutableStateOf(false) }
    LaunchedEffect(extraSettings.webDebuggingEnabled, isDebuggableBuild) {
        val desired = isDebuggableBuild && extraSettings.webDebuggingEnabled
        if (desired || webDebuggingApplied || !isDebuggableBuild) {
            try {
                WebView.setWebContentsDebuggingEnabled(desired)
                webDebuggingApplied = desired
            } catch (_: Throwable) {
                // Ignore WebView provider initialization errors on low-RAM / cold-start devices.
            }
        }
    }

    LaunchedEffect(extraSettings.soundSettings) {
        BreezeSoundEffects.currentSettings = extraSettings.soundSettings
    }

    LaunchedEffect(blockedAdsCount) {
        delay(500L)
        if (!isGuestSession && !isProfileLockGateVisible) {
            store.saveBlockedAdsCount(blockedAdsCount)
        }
    }

    LaunchedEffect(tabs.toList(), activeTabId) {
        delay(400L)
        if (!isGuestSession && !isProfileLockGateVisible) {
            store.saveOpenTabs(tabs.toList(), activeTabId)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val act = ProfileAuthHelper.findActivity(context)
            val handle = guestSessionHandle
            if (handle != null && (act == null || act.isFinishing)) {
                webViews.values.forEach { BreezeWebViewFactory.destroySafely(it) }
                webViews.clear()
                tabRedirectTrackers.clear()
                GuestSessionManager.endSession(context, handle)
                guestSessionHandle = null
            }
        }
    }

    LaunchedEffect(openDownloadsToken) {
        if (openDownloadsToken > 0) {
            activePanel = ActivePanel.DOWNLOADS
        }
    }

    LaunchedEffect(extraSettings.volumeKeysScroll, activeTab.isHome, activePanel, showTabManager) {
        onVolumeKeysScrollActiveChanged(
            extraSettings.volumeKeysScroll &&
                !activeTab.isHome &&
                activePanel == ActivePanel.NONE &&
                !showTabManager
        )
    }

    LaunchedEffect(volumeScrollToken) {
        if (volumeScrollToken > 0 && extraSettings.volumeKeysScroll && !activeTab.isHome) {
            webViews[activeTab.id]?.let { wv ->
                BreezeWebViewFactory.scrollPage(wv, volumeScrollDirection)
            }
        }
    }

    fun requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            downloadSettings.showProgressNotification &&
            !DownloadNotificationManager.hasPermission(context)
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val legacyAutofillAuthLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val cred = pendingAutofillCred
        pendingAutofillCred = null
        if (res.resultCode == Activity.RESULT_OK && cred != null) {
            webViews[activeTab.id]?.let { wv ->
                BreezeWebViewFactory.fillCredentials(wv, cred.username, cred.password)
                autofilledTabs[activeTab.id] = true
                showMessage("Filled login for ${cred.username}")
            }
            autofillPrompt = null
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        showMessage("Copied $label")
    }

    fun shareText(title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share link"))
    }

    fun showUndoSnackbar(host: SnackbarHostState, message: String, onUndo: () -> Unit) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            val result = host.showSnackbar(
                message = message,
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    fun reloadAllStateFromStore() {
        toolbarStyle = store.loadToolbarStyle()
        searchEngine = store.loadSearchEngine()
        themeMode = store.loadThemeMode()
        useDynamicColor = store.loadUseDynamicColor()
        dynamicBgTintEnabled = store.loadDynamicBgTintEnabled()
        dynamicBgTintIntensity = store.loadDynamicBgTintIntensity()
        colorPalette = store.loadColorPalette()
        customAccentSeed = store.loadCustomAccentSeed()
        forceDarkWeb = store.loadForceDarkWeb()
        tabSwitcherStyle = TabSwitcherStyle.RECENT_STYLE
        downloadsViewMode = store.loadDownloadsViewMode()
        textZoomPercent = store.loadTextZoomPercent()
        globalDesktopMode = store.loadGlobalDesktopMode()
        httpsOnlyMode = store.loadHttpsOnlyMode()
        globalJsEnabled = store.loadJavaScriptEnabled()
        privacyConfig = store.loadPrivacyConfig()
        adBlockEnabled = store.loadAdBlockEnabled()
        adBlockPreset = store.loadAdBlockPreset()
        previousAdBlockPreset = store.loadPreviousAdBlockPreset()
        adBlockCustomConfig = store.loadAdBlockCustomConfig()
        remoteSubscriptions = store.loadRemoteSubscriptions()
        blockedAdsCount = store.loadBlockedAdsCount()
        downloadSettings = store.loadDownloadSettings()
        extraSettings = store.loadExtraSettings()
        homeCustomization = store.loadHomeCustomization()
        hiddenContextOptions = store.loadHiddenContextOptions()
        sideWindowCustomization = store.loadSideWindowCustomization()
        toolbarCustomization = store.loadToolbarCustomization()
        blockedSites = store.loadBlockedSites()
        dataSaverDisabledSites = store.loadDataSaverDisabledSites()

        favorites.clear(); favorites.addAll(store.loadFavorites())
        bookmarks.clear(); bookmarks.addAll(store.loadBookmarks())
        history.clear(); history.addAll(store.loadHistory())
        downloads.clear(); downloads.addAll(store.loadDownloads())
        savedPages.clear(); savedPages.addAll(store.loadSavedPages())
        customFilterDomains.clear(); customFilterDomains.addAll(store.loadCustomFilterDomains())
        siteConfigs.clear(); siteConfigs.putAll(store.loadSiteConfigs())
        elementRules.clear(); elementRules.addAll(store.loadBlockedElementRules())
        val vaultLoad = store.loadCredentialsWithStatus()
        credentials.clear(); credentials.addAll(vaultLoad.credentials)
        vaultStatus = vaultLoad.status
        vaultErrorMessage = vaultLoad.errorMessage
        passwordUnlockMethod = store.loadPasswordUnlockMethod()
        customPasswordPinLength = store.loadCustomPasswordPinLength()
        autofillPinCred = null
        autofillPinTabId = -1L
        lastCleanupAtMs = store.loadLastCleanupMs()
        userScripts.clear(); userScripts.addAll(store.loadUserScripts())
        sitePolicy = store.loadSiteSettingsPolicy()
        val (keptPerms, removedPerms) = SiteSecurityValidator.pruneUnusedPermissions(
            records = store.loadSitePermissionRecords(),
            enabled = sitePolicy.autoRemoveUnusedPermissions,
            inactivityDays = sitePolicy.unusedPermissionDays,
            nowMs = System.currentTimeMillis()
        )
        if (removedPerms > 0) store.saveSitePermissionRecords(keptPerms)
        permissionRecords.clear(); permissionRecords.addAll(keptPerms)
        tabGroups.clear(); tabGroups.addAll(store.loadTabGroups())
        archivedTabs.clear(); archivedTabs.addAll(store.loadArchivedTabs())
        archivedGroups.clear(); archivedGroups.addAll(store.loadArchivedGroups())
        syncEngineSnapshots(resetBlockedCounterTo = blockedAdsCount)
        refreshAllSites()
    }

    fun runWithAuth(title: String, subtitle: String, onVerified: () -> Unit) {
        ProfileAuthHelper.authenticate(
            context = context,
            title = title,
            subtitle = subtitle,
            onLaunchLegacyIntent = { intent ->
                pendingLegacyAuthAction = onVerified
                legacyAuthLauncher.launch(intent)
            },
            onSuccess = onVerified,
            onError = { msg -> showMessage(msg) }
        )
    }

    fun exitGuestSession(targetProfile: BrowserProfile? = null, showToast: Boolean = true) {
        if (!activeProfile.isGuest && guestSessionHandle == null) return
        val handle = guestSessionHandle
        val restoreProfile = targetProfile
            ?: preGuestProfile
            ?: profiles.firstOrNull()
            ?: BrowserProfile.PERSONAL
        val restoreLocked = if (targetProfile != null) {
            targetProfile.isLocked && ProfileAuthHelper.isDeviceSecure(context)
        } else {
            (preGuestWasLocked || restoreProfile.isLocked) && ProfileAuthHelper.isDeviceSecure(context)
        }

        downloadJobs.values.forEach { it.cancel() }
        downloadJobs.clear()
        downloadHeaders.clear()
        downloadCookies.clear()
        downloadProfiles.clear()
        webViews.values.forEach { BreezeWebViewFactory.destroySafely(it) }
        webViews.clear()
        tabRedirectTrackers.clear()
        autofillPrompt = null
        pendingPasswordSave = null
        autofilledTabs.clear()
        tabSecurityTelemetry.clear()
        tabMomentumJob?.cancel()
        TabPreviewCache.clear(context.applicationContext, BrowserProfile.GUEST.id)

        GuestSessionManager.endSession(context, handle)
        guestSessionHandle = null
        preGuestProfile = null
        preGuestWasLocked = false

        if (targetProfile != null) {
            store.switchProfile(restoreProfile)
        } else {
            store.exitGuestMode(restoreProfile)
        }
        activeProfile = restoreProfile
        isProfileLockGateVisible = restoreLocked
        reloadAllStateFromStore()

        val savedTabs = store.loadOpenTabs()
        tabs.clear()
        if (savedTabs.isNotEmpty()) {
            tabs.addAll(savedTabs)
            val savedActive = store.loadActiveTabId()
            activeTabId = if (savedTabs.any { it.id == savedActive }) savedActive else savedTabs.first().id
        } else {
            val freshTab = BrowserTab(
                id = store.nextId(),
                isIncognito = extraSettings.defaultIncognito,
                desktopMode = globalDesktopMode
            )
            tabs.add(freshTab)
            activeTabId = freshTab.id
        }
        activePanel = ActivePanel.NONE
        showSearchOverlay = false
        isSearchBarExpanded = false
        searchLiveQuery = ""
        searchClearFocusToken++
        showTabManager = false
        showProfileSwitcher = false
        showMediaSheet = false
        showFindBar = false
        showElementPicker = false
        readerArticle = null
        pageDetectedMedia = emptyList()
        if (showToast) {
            showMessage("Guest session cleared")
        }
    }

    fun performProfileSwitch(profile: BrowserProfile) {
        if (activeProfile.isGuest) {
            exitGuestSession(targetProfile = profile)
            return
        }
        val multiProfileSupported = ProfileWebViewManager.isMultiProfileSupported()
        if (multiProfileSupported && ProfileWebViewManager.getOrCreateProfile(profile.id, isIncognito = false) == null) {
            showMessage("Could not create an isolated session for ${profile.label}. Profile switch cancelled.")
            return
        }
        val outgoingId = activeProfile.id
        store.saveBlockedAdsCount(blockedAdsCount)
        store.saveOpenTabs(tabs.toList(), activeTabId)

        if (!multiProfileSupported) {
            val knownHosts = buildSet {
                tabs.mapNotNull { UrlUtils.canonicalHost(it.url).takeIf(String::isNotBlank) }.forEach(::add)
                history.mapNotNull { UrlUtils.canonicalHost(it.url).takeIf(String::isNotBlank) }.forEach(::add)
                bookmarks.mapNotNull { UrlUtils.canonicalHost(it.url).takeIf(String::isNotBlank) }.forEach(::add)
            }
            ProfileWebViewManager.swapFallbackCookiesIfNeeded(context, outgoingId, profile.id, knownHosts)
        }

        downloadJobs.values.forEach { it.cancel() }
        downloadJobs.clear()
        downloadHeaders.clear()
        downloadCookies.clear()
        downloadProfiles.clear()
        webViews.values.forEach { BreezeWebViewFactory.destroySafely(it) }
        webViews.clear()
        tabRedirectTrackers.clear()
        autofillPrompt = null
        pendingPasswordSave = null
        autofilledTabs.clear()
        tabSecurityTelemetry.clear()
        tabMomentumJob?.cancel()
        TabPreviewCache.clear()

        store.switchProfile(profile)
        activeProfile = profile
        isProfileLockGateVisible = false
        reloadAllStateFromStore()

        val savedTabs = store.loadOpenTabs()
        tabs.clear()
        if (savedTabs.isNotEmpty()) {
            tabs.addAll(savedTabs)
            val savedActive = store.loadActiveTabId()
            activeTabId = if (savedTabs.any { it.id == savedActive }) savedActive else savedTabs.first().id
        } else {
            val freshTab = BrowserTab(
                id = store.nextId(),
                isIncognito = extraSettings.defaultIncognito,
                desktopMode = globalDesktopMode
            )
            tabs.add(freshTab)
            activeTabId = freshTab.id
        }
        showFindBar = false
        showElementPicker = false
        readerArticle = null
        pageDetectedMedia = emptyList()
        activePanel = ActivePanel.NONE
        settingsInitialSection = null
        settingsInitialCustomSub = null
        settingsInitialSiteSub = null
        settingsInitialSiteHost = null
        settingsScrollToGrabber = false
        settingsScrollToVideoPlayer = false
        settingsScrollToTranslate = false
        settingsScrollToAdBlockAlerts = false
        settingsScrollToSavedElements = false
        if (multiProfileSupported) {
            showMessage("Switched to ${profile.label} profile")
        } else {
            showMessage("Switched to ${profile.label} profile (this WebView shares storage across profiles)")
        }
    }

    fun enterGuestSession() {
        if (activeProfile.isGuest) return
        if (!ProfileWebViewManager.isMultiProfileSupported()) {
            showMessage("Guest mode is unavailable on this device because WebView cannot isolate Guest cookies and storage.")
            return
        }
        val guestWebKitProfile = ProfileWebViewManager.getOrCreateProfile(
            ProfileWebViewManager.GUEST_PROFILE_ID,
            isIncognito = false
        )
        if (guestWebKitProfile == null) {
            showMessage("Could not start an isolated Guest session. Your normal profile was kept unchanged.")
            return
        }
        val outgoingProfile = activeProfile
        val outgoingWasLocked = isProfileLockGateVisible
        if (!outgoingWasLocked) {
            store.saveBlockedAdsCount(blockedAdsCount)
            store.saveOpenTabs(tabs.toList(), activeTabId)
        }

        downloadJobs.values.forEach { it.cancel() }
        downloadJobs.clear()
        downloadHeaders.clear()
        downloadCookies.clear()
        downloadProfiles.clear()
        webViews.values.forEach { BreezeWebViewFactory.destroySafely(it) }
        webViews.clear()
        tabRedirectTrackers.clear()
        autofillPrompt = null
        pendingPasswordSave = null
        autofilledTabs.clear()
        tabSecurityTelemetry.clear()
        tabMomentumJob?.cancel()
        TabPreviewCache.clear()

        val handle = GuestSessionManager.startSession(context)
        guestSessionHandle = handle
        preGuestProfile = outgoingProfile
        preGuestWasLocked = outgoingWasLocked

        store.enterGuestMode(handle.prefsName)
        activeProfile = BrowserProfile.GUEST
        isProfileLockGateVisible = false

        // Reset in-memory state cleanly so zero regular profile data is visible in Guest mode.
        favorites.clear()
        bookmarks.clear()
        history.clear()
        downloads.clear()
        savedPages.clear()
        customFilterDomains.clear()
        siteConfigs.clear()
        elementRules.clear()
        credentials.clear()
        permissionRecords.clear()
        tabGroups.clear()
        archivedTabs.clear()
        archivedGroups.clear()
        blockedAdsCount = 0L

        val guestTab = BrowserTab(
            id = System.currentTimeMillis(),
            isIncognito = false,
            desktopMode = false
        )
        tabs.clear()
        tabs.add(guestTab)
        activeTabId = guestTab.id
        activePanel = ActivePanel.NONE
        showSearchOverlay = false
        isSearchBarExpanded = false
        searchLiveQuery = ""
        searchClearFocusToken++
        showTabManager = false
        showProfileSwitcher = false
        showMediaSheet = false
        showFindBar = false
        showElementPicker = false
        readerArticle = null
        pageDetectedMedia = emptyList()
        syncEngineSnapshots(resetBlockedCounterTo = 0L)
        showMessage("Browsing as Guest — data clears when you exit")
    }

    fun switchToProfile(profile: BrowserProfile, skipAuth: Boolean = false) {
        if (profile.id == activeProfile.id) return
        val doSwitch = {
            if (activeProfile.isGuest) {
                exitGuestSession(targetProfile = profile, showToast = true)
            } else {
                performProfileSwitch(profile)
            }
        }
        if (profile.isLocked && !skipAuth) {
            runWithAuth(
                title = "Unlock ${profile.label}",
                subtitle = "Confirm your phone PIN or fingerprint to open this profile"
            ) {
                doSwitch()
            }
        } else {
            doSwitch()
        }
    }

    fun saveProfileEntry(updated: BrowserProfile) {
        val idx = profiles.indexOfFirst { it.id == updated.id }
        val isNew = idx < 0
        val existing = if (!isNew) profiles[idx] else null
        val commit = {
            if (isNew) {
                profiles.add(updated)
            } else {
                profiles[idx] = updated
            }
            store.saveProfiles(profiles.toList())
            if (activeProfile.id == updated.id) {
                activeProfile = updated
            }
            showMessage(if (isNew) "Created ${updated.label} profile" else "Updated ${updated.label} profile")
        }
        if (existing?.isLocked == true && !updated.isLocked) {
            runWithAuth(
                title = "Unlock to remove lock",
                subtitle = "Verify your phone PIN or fingerprint to unlock ${existing.label}"
            ) {
                commit()
            }
        } else {
            commit()
        }
    }

    fun toggleProfileLock(profile: BrowserProfile, enable: Boolean) {
        if (enable && !ProfileAuthHelper.isDeviceSecure(context)) {
            showMessage("Set a phone PIN, pattern, or fingerprint in system Settings first.")
            return
        }
        val applyChange = {
            val updated = profile.copy(isLocked = enable)
            saveProfileEntry(updated)
        }
        if (!enable && profile.isLocked) {
            runWithAuth(
                title = "Unlock to remove lock",
                subtitle = "Verify your phone PIN or fingerprint to turn off lock for ${profile.label}"
            ) {
                applyChange()
            }
        } else {
            applyChange()
        }
    }

    fun deleteProfileEntry(profile: BrowserProfile) {
        if (profiles.size <= 1) {
            showMessage("You must keep at least one profile.")
            return
        }
        val performDelete = {
            val deletingActive = profile.id == activeProfile.id
            val removedDownloadIds = downloadProfiles.filterValues { it.first == profile.id }.keys.toList()
            removedDownloadIds.forEach { dlId ->
                downloadCookies.remove(dlId)
                downloadHeaders.remove(dlId)
                downloadProfiles.remove(dlId)
            }
            if (deletingActive) {
                downloadJobs.values.forEach { it.cancel() }
                downloadJobs.clear()
                downloadHeaders.clear()
                downloadCookies.clear()
                downloadProfiles.clear()
                webViews.values.forEach { BreezeWebViewFactory.destroySafely(it) }
                webViews.clear()
            }
            profiles.removeAll { it.id == profile.id }
            store.saveProfiles(profiles.toList())
            ProfileWebViewManager.deleteProfileData(context, profile.id)
            store.deleteProfileStorage(profile.id)

            if (deletingActive) {
                val fallback = profiles.firstOrNull { !it.isLocked } ?: profiles.first()
                performProfileSwitch(fallback)
                if (fallback.isLocked) {
                    isProfileLockGateVisible = true
                }
            }
            showMessage("Deleted ${profile.label} profile")
        }

        if (profile.isLocked) {
            runWithAuth(
                title = "Delete ${profile.label}",
                subtitle = "Verify your phone PIN or fingerprint to delete this locked profile"
            ) {
                performDelete()
            }
        } else {
            performDelete()
        }
    }

    fun pauseDownloadById(downloadId: Long) {
        downloadJobs.remove(downloadId)?.cancel()
        lastDownloadSaveMs.remove(downloadId)
        val idx = downloads.indexOfFirst { it.id == downloadId }
        if (idx >= 0) {
            val paused = downloads[idx].copy(status = DownloadItem.STATUS_PAUSED, speedBytesPerSec = 0L)
            downloads[idx] = paused
            store.saveDownloads(downloads)
            CrashDiagnosticsLogger.logDownloadEvent("Paused", "${paused.fileName} at ${paused.downloadedBytes}/${paused.totalBytes} bytes")
            if (downloadSettings.showProgressNotification) {
                DownloadNotificationManager.showProgress(context, paused)
            }
        }
    }

    fun cancelDownloadById(downloadId: Long) {
        downloadJobs.remove(downloadId)?.cancel()
        lastNotifMs.remove(downloadId)
        lastDownloadSaveMs.remove(downloadId)
        val idx = downloads.indexOfFirst { it.id == downloadId }
        if (idx >= 0) {
            downloads[idx] = downloads[idx].copy(status = DownloadItem.STATUS_CANCELLED, speedBytesPerSec = 0L)
            store.saveDownloads(downloads)
        }
        DownloadNotificationManager.cancel(context, downloadId)
    }

    fun launchMultiPartDownload(item: DownloadItem) {
        requestNotifPermissionIfNeeded()
        if (downloadSettings.wifiOnly && !MultiPartDownloader.isOnWifi(context)) {
            val idx = downloads.indexOfFirst { it.id == item.id }
            if (idx >= 0) {
                val paused = downloads[idx].copy(
                    status = DownloadItem.STATUS_PAUSED,
                    speedBytesPerSec = 0L
                )
                downloads[idx] = paused
                store.saveDownloads(downloads)
                if (downloadSettings.showProgressNotification) {
                    DownloadNotificationManager.showProgress(context, paused)
                }
            }
            showMessage("Paused — Download Only on Wi-Fi is enabled")
            return
        }

        val running = downloads.count { it.status == DownloadItem.STATUS_DOWNLOADING && it.id != item.id }
        if (running >= downloadSettings.maxConcurrent) {
            val idx = downloads.indexOfFirst { it.id == item.id }
            if (idx >= 0) {
                val queued = downloads[idx].copy(status = DownloadItem.STATUS_QUEUED, speedBytesPerSec = 0L)
                downloads[idx] = queued
                store.saveDownloads(downloads)
                if (downloadSettings.showProgressNotification) {
                    DownloadNotificationManager.showProgress(context, queued)
                }
            }
            showMessage("Queued (max ${downloadSettings.maxConcurrent} concurrent)")
            return
        }

        downloadJobs.remove(item.id)?.cancel()
        val job = scope.launch(CrashDiagnosticsLogger.createCoroutineExceptionHandler("DownloadEngine")) {
            val idx0 = downloads.indexOfFirst { it.id == item.id }
            if (idx0 >= 0) {
                val started = downloads[idx0].copy(
                    status = DownloadItem.STATUS_DOWNLOADING,
                    speedBytesPerSec = 0L,
                    lastError = ""
                )
                downloads[idx0] = started
                store.saveDownloads(downloads)
                BreezeSoundEffects.play(context, BreezeSoundEvent.DOWNLOAD_START)
                if (downloadSettings.showProgressNotification) {
                    DownloadNotificationManager.showProgress(context, started)
                }
            }

            val hdr = downloadHeaders[item.id]
            val (dlProfileId, dlIncognito) = downloadProfiles[item.id] ?: (activeProfile.id to false)
            val effectiveCookies = downloadCookies[item.id]
                ?.takeIf { it.isNotBlank() }
                ?: cookiesForDownload(
                    targetUrl = item.url,
                    pageUrl = hdr?.first.orEmpty().ifBlank { item.referer },
                    profileId = dlProfileId,
                    isIncognito = dlIncognito
                )
            val candidatePath = item.tempFilePath.ifBlank { item.filePath }
            val existingPath = candidatePath.takeIf { it.startsWith("/") && File(it).parentFile?.name == "Breeze" }
            val outDir = MultiPartDownloader.defaultOutputDir(context)
            val diskFileName = MultiPartDownloader.buildDiskFileName(item.fileName, item.fileExt)
            val shouldOverwrite = overwriteOnStartIds.remove(item.id) == true
            val result = MultiPartDownloader.downloadFile(
                context = context,
                url = item.url,
                fileName = diskFileName,
                partsRequested = item.customParts.coerceIn(1, 32),
                retryLimit = item.retryLimit,
                retryIntervalSec = downloadSettings.retryIntervalSec,
                speedLimitKBps = item.speedLimitKBps,
                outputDir = outDir,
                userAgent = hdr?.second?.takeIf { it.isNotBlank() },
                referer = hdr?.first?.takeIf { it.isNotBlank() },
                cookies = effectiveCookies.takeIf { it.isNotBlank() },
                existingFilePath = existingPath,
                overwriteExisting = shouldOverwrite,
                savedEtag = item.etag,
                savedLastModified = item.lastModified,
                savedTotalBytes = item.totalBytes,
                savedPartsCount = item.activeParts,
                profileId = dlProfileId,
                isIncognito = dlIncognito,
                onProgress = { progress ->
                    // Marshal progress updates onto the main thread so Compose snapshots update live.
                    mainHandler.post {
                        val idx = downloads.indexOfFirst { it.id == item.id }
                        if (idx >= 0 && downloads[idx].status == DownloadItem.STATUS_DOWNLOADING) {
                            val current = downloads[idx]
                            val updated = current.copy(
                                downloadedBytes = progress.downloadedBytes,
                                totalBytes = if (progress.totalBytes > 0L) progress.totalBytes else current.totalBytes,
                                speedBytesPerSec = progress.speedBytesPerSec,
                                partsProgress = progress.partsProgress,
                                resumable = progress.resumable,
                                resumeState = progress.resumeState,
                                activeParts = progress.activeParts.coerceAtLeast(1),
                                etag = progress.etag.ifBlank { current.etag },
                                lastModified = progress.lastModified.ifBlank { current.lastModified },
                                tempFilePath = progress.tempFilePath,
                                filePath = progress.filePath.ifBlank { current.filePath },
                                status = DownloadItem.STATUS_DOWNLOADING
                            )
                            downloads[idx] = updated

                            val now = System.currentTimeMillis()
                            val prevSave = lastDownloadSaveMs[item.id] ?: 0L
                            if (now - prevSave >= 1_500L) {
                                lastDownloadSaveMs[item.id] = now
                                store.saveDownloads(downloads)
                            }

                            if (downloadSettings.showProgressNotification) {
                                val prev = lastNotifMs[item.id] ?: 0L
                                if (now - prev >= 500L) {
                                    lastNotifMs[item.id] = now
                                    DownloadNotificationManager.showProgress(context, updated)
                                }
                            }
                        }
                    }
                }
            )

            downloadJobs.remove(item.id)
            lastNotifMs.remove(item.id)
            lastDownloadSaveMs.remove(item.id)
            val finalIdx = downloads.indexOfFirst { it.id == item.id }
            if (finalIdx >= 0) {
                result.onSuccess { file ->
                    val currentRecord = downloads[finalIdx]
                    val publishRes = PublicMediaStorageHelper.publishDownloadToPublicDownloads(
                        context = context,
                        sourceFile = file,
                        displayName = diskFileName,
                        mimeType = currentRecord.mimeType,
                        requestedPath = currentRecord.filePath.ifBlank { downloadSettings.downloadPath }
                    )
                    val published = publishRes.getOrNull()
                    val finalPath = published?.filePath ?: file.absolutePath
                    val finalSize = published?.sizeBytes ?: file.length()
                    val done = downloads[finalIdx].copy(
                        status = DownloadItem.STATUS_COMPLETED,
                        filePath = finalPath,
                        tempFilePath = "",
                        downloadedBytes = finalSize,
                        totalBytes = finalSize,
                        speedBytesPerSec = 0L,
                        lastError = "",
                        partsProgress = List(downloads[finalIdx].activeParts.coerceIn(1, 32)) { 1f }
                    )
                    downloads[finalIdx] = done
                    downloadHeaders.remove(item.id)
                    downloadCookies.remove(item.id)
                    downloadProfiles.remove(item.id)
                    store.saveDownloads(downloads)
                    if (downloadSettings.showProgressNotification) {
                        DownloadNotificationManager.showCompleted(context, done)
                    }
                    if (downloadSettings.completeSoundEnabled) {
                        BreezeSoundEffects.play(context, BreezeSoundEvent.DOWNLOAD_COMPLETE)
                    }
                    if (published != null) {
                        showMessage("Saved to ${published.displayLocation}: ${published.displayName}")
                    } else {
                        val publishErr = publishRes.exceptionOrNull()
                        if (publishErr is SecurityException && PublicMediaStorageHelper.needsLegacyWritePermission(context)) {
                            legacyDownloadPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                        showMessage("Downloaded ${file.name}")
                    }

                    // Auto-start next queued download if capacity is available
                    val nextQueued = downloads.firstOrNull { it.status == DownloadItem.STATUS_QUEUED }
                    if (nextQueued != null) {
                        launchMultiPartDownload(nextQueued)
                    }
                }.onFailure { err ->
                    if (downloads[finalIdx].status == DownloadItem.STATUS_DOWNLOADING) {
                        val reason = err.message.orEmpty().ifBlank { "Download failed" }
                        val failed = downloads[finalIdx].copy(
                            status = DownloadItem.STATUS_FAILED,
                            speedBytesPerSec = 0L,
                            lastError = reason
                        )
                        downloads[finalIdx] = failed
                        store.saveDownloads(downloads)
                        CrashDiagnosticsLogger.logDownloadEvent("Failed", "${failed.fileName}: $reason", app.breeze.browser.data.LogSeverity.ERROR)
                        if (downloadSettings.showProgressNotification) {
                            DownloadNotificationManager.showFailed(context, failed, reason)
                        }
                        showMessage(reason)
                    }
                }
            }
        }
        downloadJobs[item.id] = job
    }

    fun restartDownloadSafely(item: DownloadItem) {
        val previousJob = downloadJobs.remove(item.id)
        scope.launch {
            previousJob?.cancel()
            previousJob?.join()
            val latest = downloads.firstOrNull { it.id == item.id } ?: item
            launchMultiPartDownload(latest)
        }
    }

    fun validateAndApplyReplacementLink(
        id: Long,
        newUrl: String,
        newReferer: String? = null,
        newUserAgent: String? = null,
        newCookies: String? = null
    ) {
        val idx = downloads.indexOfFirst { it.id == id }
        if (idx < 0) return
        val existing = downloads[idx]
        val cleanUrl = newUrl.trim()
        if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) {
            showMessage("Invalid link URL")
            return
        }
        val hdr = downloadHeaders[id]
        val (dlProfileId, dlIncognito) = downloadProfiles[id] ?: (activeProfile.id to false)
        val effectiveReferer = newReferer?.takeIf { it.isNotBlank() } ?: hdr?.first ?: existing.referer
        val effectiveUa = newUserAgent?.takeIf { it.isNotBlank() } ?: hdr?.second
        val effectiveCookies = newCookies?.takeIf { it.isNotBlank() }
            ?: downloadCookies[id]?.takeIf { it.isNotBlank() }
            ?: cookiesForDownload(
                targetUrl = cleanUrl,
                pageUrl = effectiveReferer,
                profileId = dlProfileId,
                isIncognito = dlIncognito
            )

        showMessage("Checking link compatibility...")
        scope.launch {
            val check = MultiPartDownloader.validateReplacementLink(
                newUrl = cleanUrl,
                expectedFileName = existing.displayName,
                expectedFileExt = existing.fileExt,
                savedTotalBytes = existing.totalBytes,
                savedDownloadedBytes = existing.downloadedBytes,
                savedEtag = existing.etag,
                savedLastModified = existing.lastModified,
                userAgent = effectiveUa,
                referer = effectiveReferer,
                cookies = effectiveCookies.takeIf { it.isNotBlank() },
                profileId = dlProfileId,
                isIncognito = dlIncognito
            )
            val curIdx = downloads.indexOfFirst { it.id == id }
            if (curIdx < 0) return@launch
            val latest = downloads[curIdx]
            if (!check.compatible) {
                pendingIncompatibleLinkPrompt = latest to check
                return@launch
            }
            if (effectiveReferer.isNotBlank() || !effectiveUa.isNullOrBlank()) {
                downloadHeaders[id] = effectiveReferer to effectiveUa.orEmpty()
            }
            if (effectiveCookies.isNotBlank()) {
                downloadCookies[id] = effectiveCookies
            }
            val probe = check.probe
            val updated = latest.copy(
                url = probe.url.ifBlank { cleanUrl },
                referer = effectiveReferer,
                etag = probe.etag.ifBlank { latest.etag },
                lastModified = probe.lastModified.ifBlank { latest.lastModified },
                totalBytes = if (latest.totalBytes <= 0L && probe.contentLength > 0L) probe.contentLength else latest.totalBytes,
                mimeType = probe.mimeType.ifBlank { latest.mimeType },
                resumable = probe.resumeState != ResumeSupportState.UNSUPPORTED,
                resumeState = if (probe.resumeState != ResumeSupportState.UNKNOWN) probe.resumeState else latest.resumeState,
                status = DownloadItem.STATUS_PAUSED,
                speedBytesPerSec = 0L,
                lastError = ""
            )
            downloads[curIdx] = updated
            store.saveDownloads(downloads)
            showMessage("Link verified — resuming download")
            restartDownloadSafely(updated)
        }
    }

    LaunchedEffect(Unit) {
        DownloadNotificationManager.actions.collect { evt ->
            when (evt.action) {
                DownloadNotificationManager.ACTION_PAUSE -> pauseDownloadById(evt.downloadId)
                DownloadNotificationManager.ACTION_RESUME -> {
                    val target = downloads.firstOrNull { it.id == evt.downloadId }
                    if (target != null) launchMultiPartDownload(target)
                }
                DownloadNotificationManager.ACTION_CANCEL -> cancelDownloadById(evt.downloadId)
            }
        }
    }

    fun commitDownloadSubmission(
        req: PendingDownloadRequest,
        overrideBaseName: String? = null,
        overwriteExisting: Boolean = false
    ) {
        val finalBaseName = overrideBaseName ?: req.cleanBaseName
        val fullDiskName = MultiPartDownloader.buildDiskFileName(finalBaseName, req.safeExt)
        val outDir = MultiPartDownloader.defaultOutputDir(context)

        if (overwriteExisting) {
            // Cancel/remove matching existing download records and delete stale files on disk
            val matching = downloads.filter {
                it.status != DownloadItem.STATUS_CANCELLED &&
                    MultiPartDownloader.buildDiskFileName(it.fileName, it.fileExt)
                        .equals(fullDiskName, ignoreCase = true)
            }
            matching.forEach { old ->
                downloadJobs.remove(old.id)?.cancel()
                lastNotifMs.remove(old.id)
                downloadHeaders.remove(old.id)
                downloadCookies.remove(old.id)
                downloadProfiles.remove(old.id)
                DownloadNotificationManager.cancel(context, old.id)
                if (old.filePath.startsWith("/")) {
                    runCatching {
                        val f = File(old.filePath)
                        if (f.isFile) f.delete()
                        File(f.parentFile, "${f.name}.part").takeIf { it.exists() }?.delete()
                        File(f.parentFile, "${f.name}.breeze.meta").takeIf { it.exists() }?.delete()
                        File(f.parentFile, "${f.name}.merging").takeIf { it.exists() }?.delete()
                        for (idx in 0 until 32) {
                            File(f.parentFile, "${f.name}.part$idx").takeIf { it.exists() }?.delete()
                        }
                    }
                }
            }
            if (matching.isNotEmpty()) {
                downloads.removeAll { item -> matching.any { it.id == item.id } }
            }
            runCatching {
                val target = File(outDir, fullDiskName)
                if (target.isFile) target.delete()
                File(outDir, "$fullDiskName.part").takeIf { it.exists() }?.delete()
                File(outDir, "$fullDiskName.breeze.meta").takeIf { it.exists() }?.delete()
                File(outDir, "$fullDiskName.merging").takeIf { it.exists() }?.delete()
                for (idx in 0 until 32) {
                    File(outDir, "$fullDiskName.part$idx").takeIf { it.exists() }?.delete()
                }
            }
        }

        val newId = store.nextId()
        if (overwriteExisting) {
            overwriteOnStartIds[newId] = true
        }
        if (req.referer.isNotBlank() || req.userAgent.isNotBlank()) {
            downloadHeaders[newId] = req.referer to req.userAgent
        }
        downloadProfiles[newId] = req.profileId to req.isIncognito
        val resolvedCookies = req.cookies.ifBlank {
            cookiesForDownload(req.url, req.referer, req.profileId, req.isIncognito)
        }
        if (resolvedCookies.isNotBlank()) {
            downloadCookies[newId] = resolvedCookies
        }
        val record = DownloadItem(
            id = newId,
            fileName = finalBaseName.ifBlank { "download" },
            url = req.url,
            systemDownloadId = -1L,
            createdAt = System.currentTimeMillis(),
            mimeType = req.mimeType,
            status = when {
                req.scheduleHHMM != null -> DownloadItem.STATUS_SCHEDULED
                req.startImmediately -> DownloadItem.STATUS_DOWNLOADING
                else -> DownloadItem.STATUS_PAUSED
            },
            totalBytes = req.estBytes.coerceAtLeast(0L),
            filePath = req.storagePath,
            scheduledAtMs = if (req.scheduleHHMM != null) System.currentTimeMillis() else 0L,
            scheduleTime = req.scheduleHHMM.orEmpty(),
            customParts = req.parts.coerceIn(1, 32),
            retryLimit = req.retryLimit.coerceIn(0, 20),
            speedLimitKBps = req.speedLimitKBps.coerceAtLeast(0),
            fileExt = req.safeExt,
            referer = req.referer
        )
        downloads.add(0, record)
        store.saveDownloads(downloads)
        if (req.scheduleHHMM != null) {
            showDownloadPill("Scheduled · ${formatTime12h(req.scheduleHHMM)}", targetTabIndex = 1)
        } else if (req.startImmediately) {
            if (PublicMediaStorageHelper.needsLegacyWritePermission(context)) {
                legacyDownloadPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            launchMultiPartDownload(record)
            showDownloadPill("Downloading...", targetTabIndex = 0)
        } else {
            showDownloadPill("Download added", targetTabIndex = 0)
        }
    }

    fun buildDuplicateBaseNameFor(cleanBaseName: String, safeExt: String): String {
        val outDir = MultiPartDownloader.defaultOutputDir(context)
        val diskNames = outDir.listFiles()?.filter { it.isFile }?.map { it.name }?.toSet().orEmpty()
        val recordNames = downloads
            .filter { it.status != DownloadItem.STATUS_CANCELLED }
            .map { MultiPartDownloader.buildDiskFileName(it.fileName, it.fileExt) }
            .toSet()
        return MultiPartDownloader.suggestDuplicateBaseName(
            baseName = cleanBaseName,
            fileExt = safeExt,
            existingDiskNames = diskNames,
            existingRecordDiskNames = recordNames
        )
    }

    fun submitNewDownload(
        url: String,
        fileName: String,
        fileExt: String,
        mimeType: String,
        estBytes: Long,
        storagePath: String,
        parts: Int,
        retryLimit: Int,
        speedLimitKBps: Int,
        scheduleHHMM: String?,
        startImmediately: Boolean,
        referer: String = "",
        userAgent: String = "",
        cookies: String = "",
        profileId: String = activeProfile.id,
        isIncognito: Boolean = activeTab.isIncognito
    ) {
        val rawExt = fileExt.trim().removePrefix(".").lowercase(Locale.ROOT)
        val split = MultiPartDownloader.splitFileNameAndExt(fileName, url, mimeType)
        val safeExt = rawExt.ifBlank { split.second }
        val rawName = fileName.trim()
        val cleanBaseName = when {
            rawName.isBlank() -> split.first.ifBlank { "download" }
            safeExt.isNotBlank() && rawName.lowercase(Locale.ROOT).endsWith(".$safeExt") -> {
                rawName.dropLast(safeExt.length + 1).ifBlank { rawName }
            }
            else -> rawName
        }
        val fullDiskName = MultiPartDownloader.buildDiskFileName(cleanBaseName, safeExt)
        val outDir = MultiPartDownloader.defaultOutputDir(context)
        val existsInRecords = downloads.any {
            it.status != DownloadItem.STATUS_CANCELLED &&
                MultiPartDownloader.buildDiskFileName(it.fileName, it.fileExt)
                    .equals(fullDiskName, ignoreCase = true)
        }
        val existsOnDisk = File(outDir, fullDiskName).exists() ||
            (storagePath.startsWith("/") && File(storagePath, fullDiskName).exists())

        val request = PendingDownloadRequest(
            url = url,
            cleanBaseName = cleanBaseName.ifBlank { "download" },
            safeExt = safeExt,
            mimeType = mimeType,
            estBytes = estBytes,
            storagePath = storagePath,
            parts = parts,
            retryLimit = retryLimit,
            speedLimitKBps = speedLimitKBps,
            scheduleHHMM = scheduleHHMM,
            startImmediately = startImmediately,
            referer = referer,
            userAgent = userAgent,
            cookies = cookies,
            fullDiskName = fullDiskName,
            profileId = profileId,
            isIncognito = isIncognito
        )

        if (existsInRecords || existsOnDisk) {
            when (downloadSettings.duplicatePolicy) {
                DuplicatePolicy.ALWAYS_ASK -> {
                    pendingDuplicatePrompt = request
                    return
                }
                DuplicatePolicy.OVERWRITE -> {
                    commitDownloadSubmission(request, overwriteExisting = true)
                    return
                }
                DuplicatePolicy.ADD_DUPLICATE -> {
                    val uniqueBase = buildDuplicateBaseNameFor(request.cleanBaseName, request.safeExt)
                    commitDownloadSubmission(request, overrideBaseName = uniqueBase, overwriteExisting = false)
                    return
                }
            }
        }
        commitDownloadSubmission(request)
    }

    fun autoScanPageMedia(webView: WebView, tabId: Long) {
        if (tabId != activeTabId) return
        if (!downloadSettings.grabberAutoShowSnifferBadge || extraSettings.reduceBackgroundData) {
            pageDetectedMedia = emptyList()
            return
        }
        BreezeWebViewFactory.scanMedia(webView) { rawItems ->
            if (tabId == activeTabId) {
                pageDetectedMedia = MultiPartDownloader.filterItems(rawItems, downloadSettings)
            }
        }
    }

    fun openMediaGrabberPopup() {
        if (isProfileLockGateVisible) return
        showMediaSheet = true
        if (activeTab.isHome) {
            grabberItems = pageDetectedMedia
            return
        }
        val wv = webViews[activeTab.id]
        if (wv == null || !downloadSettings.grabberAutoScanOnOpen) {
            grabberItems = MultiPartDownloader.filterItems(pageDetectedMedia, downloadSettings)
            return
        }
        isScanningMedia = true
        BreezeWebViewFactory.scanMedia(wv) { rawItems ->
            val filtered = MultiPartDownloader.filterItems(rawItems, downloadSettings)
            pageDetectedMedia = filtered
            grabberItems = filtered
            isScanningMedia = false
        }
    }

    fun pruneEmptyGroups() {
        val usedGroupIds = tabs.mapNotNull { if (!it.pinned) it.groupId else null }.toSet()
        if (tabGroups.removeAll { it.id !in usedGroupIds }) store.saveTabGroups(tabGroups)
    }

    fun ensureActiveTabValid() {
        if (tabs.isEmpty()) {
            val replacement = BrowserTab(
                id = store.nextId(),
                isIncognito = extraSettings.defaultIncognito,
                desktopMode = globalDesktopMode
            )
            tabs.add(replacement)
            activeTabId = replacement.id
        } else if (tabs.none { it.id == activeTabId }) {
            activeTabId = tabs.first().id
        }
    }

    fun endPrivateSession() {
        val privateTabs = tabs.filter { it.isIncognito }
        if (privateTabs.isEmpty()) {
            showMessage("No active private tabs")
            return
        }
        val privateIds = privateTabs.map { it.id }
        val privateWvs = privateIds.mapNotNull { webViews.remove(it) }
        privateIds.forEach {
            tabRedirectTrackers.remove(it)
            tabSecurityTelemetry.remove(it)
        }
        val privateDownloadIds = downloadProfiles.filterValues { it.second }.keys.toList()
        privateDownloadIds.forEach { dlId ->
            downloadCookies.remove(dlId)
            downloadHeaders.remove(dlId)
        }
        tabs.removeAll { it.isIncognito }
        if (tabs.isEmpty()) {
            val freshNormal = BrowserTab(
                id = store.nextId(),
                isIncognito = false,
                desktopMode = globalDesktopMode
            )
            tabs.add(freshNormal)
            activeTabId = freshNormal.id
        } else if (tabs.none { it.id == activeTabId }) {
            activeTabId = tabs.first().id
        }
        pruneEmptyGroups()
        SiteSettingsManager.endPrivateSession(privateWvs, privateIds) { _, msg ->
            refreshAllSites()
            showMessage(msg)
        }
    }

    fun updateTab(tabId: Long, transform: (BrowserTab) -> BrowserTab) {
        val index = tabs.indexOfFirst { it.id == tabId }
        if (index >= 0) tabs[index] = transform(tabs[index])
    }

    fun recordHistory(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        val existingIdx = history.indexOfFirst { it.url == url }
        if (existingIdx >= 0) history.removeAt(existingIdx)
        history.add(
            0,
            HistoryItem(
                id = store.nextId(),
                title = title.ifBlank { UrlUtils.displayHost(url) },
                url = url,
                visitedAt = System.currentTimeMillis()
            )
        )
        store.saveHistory(history)
    }

    fun trackerForTab(tab: BrowserTab): TabRedirectTracker {
        return tabRedirectTrackers.getOrPut(tab.id) {
            TabRedirectTracker(
                tabId = tab.id,
                provenance = tab.provenance,
                openerTabId = tab.openerTabId ?: tab.parentTabId,
                createdAtMs = tab.popupCreatedAtMs
            )
        }
    }

    lateinit var openPopupChildTabFn: (Long, String, String, Boolean) -> Unit
    lateinit var createPopupChildWebViewFn: (Long, String, Boolean, Boolean) -> WebView?
    lateinit var closeTabInternalFn: (Long) -> Unit

    fun getOrCreateWebView(tab: BrowserTab): WebView? {
        webViews[tab.id]?.let { return it }
        return try {
            CrashDiagnosticsLogger.logBreadcrumb("WebView", "Creating WebView (incognito=${tab.isIncognito}, desktop=${tab.desktopMode})")
            val created = BreezeWebViewFactory.create(
                context = context,
                profileId = activeProfile.id,
                isIncognito = tab.isIncognito,
                desktopMode = tab.desktopMode,
                textZoomPercent = textZoomPercent,
                userAgentMode = if (tab.desktopMode) UserAgentMode.DESKTOP else extraSettings.userAgentMode,
                customUserAgent = extraSettings.customUserAgent,
                callbacksProvider = {
                    val current = tabs.firstOrNull { it.id == tab.id } ?: tab
                    val tracker = trackerForTab(current)
                    WebViewCallbacks(
                        onPageStarted = { url ->
                            pendingPopupTransportTabIds.remove(tab.id)
                            updateTab(tab.id) {
                                it.copy(url = url, isLoading = true, progress = 0.08f)
                            }
                            if (autofillPrompt?.tabId == tab.id) autofillPrompt = null
                            autofilledTabs.remove(tab.id)
                            tabSecurityTelemetry.remove(tab.id)
                            if (tab.id == activeTabId) pageDetectedMedia = emptyList()
                        },
                        onPageFinished = { url, title, back, forward ->
                            updateTab(tab.id) {
                                it.copy(
                                    url = url,
                                    title = title,
                                    isLoading = false,
                                    progress = 1f,
                                    canGoBack = back,
                                    canGoForward = forward
                                )
                            }
                            if (current?.isIncognito == false) {
                                recordHistory(title, url)
                                val visitedHost = SiteSecurityValidator.normalizeAndValidateHost(url)
                                if (visitedHost.isNotEmpty()) {
                                    val now = System.currentTimeMillis()
                                    val existingCfg = siteConfigs[visitedHost]
                                    if (existingCfg != null) {
                                        siteConfigs[visitedHost] = existingCfg.copy(lastVisitedMs = now)
                                        store.saveSiteConfigs(siteConfigs)
                                    }
                                    var permChanged = false
                                    for (i in permissionRecords.indices) {
                                        if (SiteSecurityValidator.normalizeAndValidateHost(permissionRecords[i].host) == visitedHost) {
                                            permissionRecords[i] = permissionRecords[i].copy(lastVisitedMs = now)
                                            permChanged = true
                                        }
                                    }
                                    if (permChanged) store.saveSitePermissionRecords(permissionRecords.toList())
                                }
                            }
                            webViews[tab.id]?.let { wv ->
                                if (wv.settings.javaScriptEnabled) {
                                    val hostForGuards = SiteSecurityValidator.normalizeAndValidateHost(url)
                                    if (hostForGuards.isNotEmpty()) {
                                        val notifBlocked = effectivePermissionForHost(hostForGuards, SitePermissionType.NOTIFICATIONS) == PermissionDecision.BLOCK
                                        val motionBlocked = effectivePermissionForHost(hostForGuards, SitePermissionType.MOTION_SENSORS) == PermissionDecision.BLOCK
                                        val clipBlocked = effectivePermissionForHost(hostForGuards, SitePermissionType.CLIPBOARD) == PermissionDecision.BLOCK
                                        wv.evaluateJavascript(
                                            SiteSettingsManager.buildJsFeatureGuards(notifBlocked, motionBlocked, clipBlocked),
                                            null
                                        )
                                    }
                                }
                                if (extraSettings.dataSaverEnabled && extraSettings.reduceMedia) {
                                    wv.settings.loadsImagesAutomatically = false
                                }
                                autoScanPageMedia(wv, tab.id)
                                val latestTab = tabs.firstOrNull { it.id == tab.id } ?: current
                                captureTabPreview(latestTab)
                                mainHandler.postDelayed({
                                    val settled = tabs.firstOrNull { it.id == tab.id }
                                    if (settled != null && !settled.isHome) {
                                        captureTabPreview(settled)
                                    }
                                }, 450L)
                            }
                        },
                        onProgressChanged = { p ->
                            updateTab(tab.id) { it.copy(progress = p, isLoading = p < 0.99f) }
                        },
                        onTitleChanged = { title ->
                            updateTab(tab.id) { it.copy(title = title) }
                        },
                        onDownloadRequested = { url, name, mime, referer, ua ->
                            // Match ClintBrowser's active-tab WebView guard: background tabs or hidden browser panels
                            // (Downloads, Settings, Tab Switcher) must never pop up download dialogs.
                            if (isProfileLockGateVisible || tab.id != activeTabId || activePanel != ActivePanel.NONE || showTabManager) {
                                return@WebViewCallbacks
                            }
                            val normalizedUrl = url.trim()
                            val nowMs = System.currentTimeMillis()
                            suppressedDownloadUrls.entries.removeAll { it.value <= nowMs }
                            if (videoSession != null) {
                                return@WebViewCallbacks
                            }
                            // Mark this download URL as handled so AndroidView.update NEVER re-loads it
                            // when returning from Downloads or switching back to this tab.
                            handledDownloadUrls.add(normalizedUrl)
                            autoLoadedTabUrlMap[tab.id] = normalizedUrl
                            webViews[tab.id]?.let { wv ->
                                if (wv.url.isNullOrBlank()) {
                                    runCatching { wv.stopLoading() }
                                }
                            }
                            val currentTabUrl = tabs.firstOrNull { it.id == tab.id }?.url?.trim().orEmpty()
                            if (currentTabUrl == normalizedUrl) {
                                val safeReferer = referer.trim()
                                updateTab(tab.id) {
                                    it.copy(
                                        url = if (safeReferer.isNotEmpty() && safeReferer != normalizedUrl) safeReferer else it.url,
                                        isLoading = false,
                                        progress = 1f
                                    )
                                }
                            }
                            if ((suppressedDownloadUrls[normalizedUrl] ?: 0L) > nowMs) {
                                return@WebViewCallbacks
                            }
                            if (showNewDownloadDialog && newDownloadDraft?.url?.trim() == normalizedUrl) {
                                return@WebViewCallbacks
                            }
                            val refreshId = pendingRefreshDownloadId
                            if (refreshId != null) {
                                pendingRefreshDownloadId = null
                                pendingAutoDownloadPopup = false
                                validateAndApplyReplacementLink(
                                    id = refreshId,
                                    newUrl = normalizedUrl,
                                    newReferer = referer,
                                    newUserAgent = ua,
                                    newCookies = cookiesForDownload(
                                        normalizedUrl,
                                        referer.ifBlank { tab.url },
                                        profileId = activeProfile.id,
                                        isIncognito = tab.isIncognito
                                    )
                                )
                                return@WebViewCallbacks
                            }
                            val sourceHost = SiteSecurityValidator.normalizeAndValidateHost(referer.ifBlank { tab.url })
                            val autoDlRule = effectivePermissionForHost(sourceHost, SitePermissionType.AUTO_DOWNLOADS)
                            val siteAutoDlBlocked = sourceHost.isNotEmpty() && siteConfigs[sourceHost]?.autoDownloadsAllowed == false
                            if (siteAutoDlBlocked || autoDlRule == PermissionDecision.BLOCK) {
                                showMessage("Blocked download from ${sourceHost.ifBlank { "this site" }}")
                            } else {
                                val (splitBase, splitExt) = MultiPartDownloader.splitFileNameAndExt(
                                    rawName = name,
                                    url = normalizedUrl,
                                    mimeType = mime.orEmpty()
                                )
                                val draft = NewDownloadDraft(
                                    url = normalizedUrl,
                                    fileName = splitBase,
                                    fileExt = splitExt,
                                    mimeType = mime.orEmpty(),
                                    referer = referer,
                                    userAgent = ua,
                                    cookies = cookiesForDownload(
                                        normalizedUrl,
                                        referer.ifBlank { tab.url },
                                        profileId = activeProfile.id,
                                        isIncognito = tab.isIncognito
                                    ),
                                    profileId = activeProfile.id,
                                    isIncognito = tab.isIncognito
                                )
                                val assessment = SiteSecurityValidator.assessDownload(normalizedUrl, name, mime)
                                if (!pendingAutoDownloadPopup && sitePolicy.warnSuspiciousDownloads && (assessment.isSuspicious || assessment.isBlockedScheme)) {
                                    pendingSuspiciousDownload = draft to assessment
                                } else {
                                    pendingAutoDownloadPopup = false
                                    newDownloadDraft = draft
                                    showNewDownloadDialog = true
                                }
                            }
                        },
                        onNavigationStateChanged = { back, forward ->
                            updateTab(tab.id) { it.copy(canGoBack = back, canGoForward = forward) }
                        },
                        onFindResult = { activeOrdinal, count, _ ->
                            if (tab.id == activeTabId) {
                                findActiveMatch = activeOrdinal
                                findTotalMatches = count
                            }
                        },
                        onPickerSelection = { state ->
                            if (tab.id == activeTabId) pickerState = state
                        },
                        onBlockedCountTick = {
                            blockedAdsCount = AdBlocker.blockedCount()
                            privacyStats = WebViewPrivacyManager.readStatsSnapshot()
                        },
                        onScrollDirectionChanged = { down ->
                            if (tab.id == activeTabId) isScrollingDown = down
                        },
                        onLongPressContext = { target ->
                            if (tab.id == activeTabId) contextMenuTarget = target
                        },
                        onBlockedSiteNavigation = { host ->
                            showMessage("Blocked $host from opening")
                        },
                        onNewWindowRedirectRequest = { sourceUrl, targetUrl, _ ->
                            pendingRedirectPrompt = Triple(tab.id, sourceUrl, targetUrl)
                        },
                        onOpenPopupTab = { sourceUrl, targetUrl, isUserGesture ->
                            openPopupChildTabFn(tab.id, sourceUrl, targetUrl, isUserGesture)
                        },
                        onCreatePopupChildWebView = { sourceUrl, isDialog, isUserGesture ->
                            createPopupChildWebViewFn(tab.id, sourceUrl, isDialog, isUserGesture)
                        },
                        onCloseWindowRequested = {
                            if (current.isPopupChild) {
                                closeTabInternalFn(tab.id)
                            }
                        },
                        onUserTouchInteraction = { nowMs ->
                            tracker.onUserTouch(nowMs)
                        },
                        onMainFrameNavigationHop = { url, isRedirect, hasUserGesture, isKnownAdOrShortener ->
                            tracker.onNavigationStarting(
                                url = url,
                                isRedirect = isRedirect,
                                hasUserGesture = hasUserGesture,
                                isKnownAdOrShortener = isKnownAdOrShortener,
                                nowMs = System.currentTimeMillis()
                            )
                        },
                        onMainFrameCommitted = { url, isSpaUpdate ->
                            tracker.onPageCommitted(
                                url = url,
                                isSpaUpdate = isSpaUpdate,
                                nowMs = System.currentTimeMillis()
                            )
                            if (isSpaUpdate && url.isNotBlank()) {
                                updateTab(tab.id) { it.copy(url = url) }
                            }
                        },
                        shouldSuppressAutoBounce = { url, hasUserGesture ->
                            tracker.shouldSuppressAutoBounce(url, hasUserGesture, System.currentTimeMillis())
                        },
                        onPasswordFormSubmitted = { rawHost, rawUsername, password ->
                            val active = tabs.firstOrNull { it.id == activeTabId }
                            val normHost = PasswordSecurityHelper.normalizeCredentialHost(rawHost)
                                .ifBlank { rawHost.trim().lowercase() }
                            val cleanUser = rawUsername.trim()
                            if (active != null && !active.isIncognito && extraSettings.autofillEnabled &&
                                normHost.isNotBlank() && password.isNotEmpty()
                            ) {
                                val nowMs = System.currentTimeMillis()
                                val dedupKey = "$normHost\u0000$cleanUser\u0000${password.hashCode()}"
                                val prev = lastSubmittedCredKey
                                if (prev == null || prev.first != dedupKey || nowMs - prev.second > 2000L) {
                                    lastSubmittedCredKey = dedupKey to nowMs
                                    autofillPrompt = null
                                    val result = PasswordSecurityHelper.upsertOrDetectDuplicate(
                                        credentials = credentials.toList(),
                                        hostOrUrl = normHost,
                                        rawUsername = cleanUser,
                                        password = password,
                                        idGenerator = { "cred_${store.nextId()}" },
                                        nowMs = nowMs
                                    )
                                    if (result.outcome == CredentialUpsertOutcome.ALREADY_SAVED) {
                                        pendingPasswordSave = null
                                        showMessage("This password is already saved for this website.")
                                    } else {
                                        pendingPasswordSave = PasswordSaveRequest(normHost, cleanUser, password)
                                    }
                                }
                            }
                        },
                        onPasswordFieldFocusedRect = { _, leftRatio, topRatio, rightRatio, bottomRatio ->
                            val active = tabs.firstOrNull { it.id == activeTabId }
                            if (active != null &&
                                !active.isHome &&
                                !active.isIncognito &&
                                extraSettings.autofillEnabled &&
                                extraSettings.autofillSuggestionsEnabled &&
                                UrlUtils.isSecureUrl(active.url) &&
                                PasswordSecurityHelper.findMatchingCredentials(credentials.toList(), active.url).isNotEmpty()
                            ) {
                                val normHost = PasswordSecurityHelper.normalizeCredentialHost(active.url)
                                if (normHost.isNotEmpty()) {
                                    autofillPrompt = AutofillPromptState(
                                        tabId = active.id,
                                        host = normHost,
                                        pageUrl = active.url,
                                        anchor = AutofillAnchorRect(leftRatio, topRatio, rightRatio, bottomRatio)
                                    )
                                }
                            }
                        },
                        onPasswordFieldRectUpdated = { _, leftRatio, topRatio, rightRatio, bottomRatio ->
                            val currentPrompt = autofillPrompt
                            val active = tabs.firstOrNull { it.id == activeTabId }
                            if (currentPrompt != null && active != null && currentPrompt.tabId == active.id) {
                                autofillPrompt = currentPrompt.copy(
                                    anchor = AutofillAnchorRect(leftRatio, topRatio, rightRatio, bottomRatio)
                                )
                            }
                        },
                        onPasswordFocusLost = { _ ->
                            if (autofillPrompt?.tabId == tab.id) {
                                autofillPrompt = null
                            }
                        },
                        onCredentialEditedAfterFill = { _, leftRatio, topRatio, rightRatio, bottomRatio ->
                            val active = tabs.firstOrNull { it.id == activeTabId }
                            val matches = if (active != null) {
                                PasswordSecurityHelper.findMatchingCredentials(credentials.toList(), active.url)
                            } else emptyList()
                            if (active != null &&
                                PasswordSecurityHelper.shouldReappearAfterEdit(
                                    hasPreviouslyAutofilledInTab = autofilledTabs[active.id] == true,
                                    isHttpsActivePage = UrlUtils.isSecureUrl(active.url),
                                    isIncognito = active.isIncognito,
                                    autofillEnabled = extraSettings.autofillEnabled && extraSettings.autofillSuggestionsEnabled,
                                    hasMatchingCredentials = matches.isNotEmpty()
                                )
                            ) {
                                val normHost = PasswordSecurityHelper.normalizeCredentialHost(active.url)
                                if (normHost.isNotEmpty()) {
                                    autofillPrompt = AutofillPromptState(
                                        tabId = active.id,
                                        host = normHost,
                                        pageUrl = active.url,
                                        anchor = AutofillAnchorRect(leftRatio, topRatio, rightRatio, bottomRatio)
                                    )
                                }
                            }
                        },
                        onEnterWebsiteFullscreen = { customView, callback, videoUrl, title, posMs, durMs, referer, ua ->
                            val webView = webViews[tab.id]
                            if (extraSettings.builtInVideoPlayerForWebsites) {
                                val directUrl = videoUrl.takeIf { it.isNotBlank() && !it.startsWith("blob:", true) }
                                    ?: pageDetectedMedia.firstOrNull {
                                        it.category == app.breeze.browser.data.GrabberCategory.VIDEO &&
                                            it.url.isNotBlank() &&
                                            !it.url.startsWith("blob:", true)
                                    }?.url
                                if (!directUrl.isNullOrBlank()) {
                                    if (webView != null) BreezeWebViewFactory.pauseActiveVideos(webView)
                                    runCatching { callback.onCustomViewHidden() }
                                    val cookie = cookiesForDownload(
                                        targetUrl = directUrl,
                                        pageUrl = referer,
                                        profileId = activeProfile.id,
                                        isIncognito = tab.isIncognito
                                    )
                                    val hdrs = buildMap {
                                        if (referer.isNotBlank()) put("Referer", referer)
                                        if (ua.isNotBlank()) put("User-Agent", ua)
                                        if (cookie.isNotBlank()) put("Cookie", cookie)
                                    }
                                    videoSession = VideoPlaybackSession(
                                        title = title,
                                        url = directUrl,
                                        headers = hdrs,
                                        startPositionMs = posMs,
                                        initialDurationMs = durMs,
                                        qualityCandidates = pageDetectedMedia,
                                        fromWebsiteFullscreen = true
                                    )
                                } else {
                                    // Encrypted/blob MSE stream — gracefully show native site fullscreen view
                                    websiteFullscreenView = customView to callback
                                }
                            } else {
                                websiteFullscreenView = customView to callback
                            }
                        },
                        onExitWebsiteFullscreen = {
                            websiteFullscreenView = null
                        },
                        onAntiAdblockDetected = { host, signal ->
                            if (adBlockEnabled &&
                                adBlockCustomConfig.antiAdblockDetectionEnabled &&
                                host !in dismissedAntiAdblockHosts &&
                                host !in temporaryAdBlockDisabledHosts &&
                                siteConfigs[host]?.adBlockEnabled != false
                            ) {
                                AdBlocker.recordAntiAdblockDetected()
                                antiAdblockPrompt = host to signal
                            }
                        },
                        onTrackingParamsCleaned = { _ ->
                            privacyStats = WebViewPrivacyManager.readStatsSnapshot()
                        },
                        onShortenerRedirectUnwrapped = { fromHost, toHost ->
                            showMessage("Bypassed redirect: $fromHost → $toHost")
                        },
                        onSslErrorBlocked = { host, reason ->
                            privacyStats = WebViewPrivacyManager.readStatsSnapshot()
                            val prev = tabSecurityTelemetry[tab.id] ?: TabSecurityTelemetry()
                            tabSecurityTelemetry[tab.id] = prev.copy(
                                sslWarningCount = prev.sslWarningCount + 1,
                                lastSslWarningReason = reason
                            )
                            sslErrorPrompt = host to reason
                        },
                        onMixedContentDetected = { _, blockedByPolicy ->
                            val prev = tabSecurityTelemetry[tab.id] ?: TabSecurityTelemetry()
                            tabSecurityTelemetry[tab.id] = prev.copy(
                                mixedContentCount = prev.mixedContentCount + 1,
                                mixedContentBlockedCount = prev.mixedContentBlockedCount + if (blockedByPolicy) 1 else 0
                            )
                        },
                        onWebPermissionRequest = { reqHost, request ->
                            val normHost = SiteSecurityValidator.normalizeAndValidateHost(reqHost)
                            val types = SiteSettingsManager.mapWebViewPermissionResources(request)
                            if (normHost.isEmpty() || types.isEmpty()) {
                                runCatching { request.deny() }
                            } else {
                                val effectivePrivacy = WebViewPrivacyManager.engine.effectivePolicyForHost(normHost, tab.isIncognito)
                                val decisions = types.associateWith { effectivePermissionForHost(normHost, it) }
                                val explicitAllowOverride = !tab.isIncognito && decisions.values.all { it == PermissionDecision.ALLOW }
                                if ((effectivePrivacy.blockWebViewPermissions && !explicitAllowOverride) ||
                                    decisions.values.any { it == PermissionDecision.BLOCK }
                                ) {
                                    runCatching { request.deny() }
                                } else if (decisions.values.all { it == PermissionDecision.ALLOW }) {
                                    val needed = SiteSettingsManager.androidRuntimePermissionsFor(types)
                                    val label = types.joinToString(" & ") { it.title }
                                    requestAndroidPermissionsThen(needed, label) { granted ->
                                        if (granted) runCatching { request.grant(request.resources) }
                                        else runCatching { request.deny() }
                                    }
                                } else {
                                    pendingWebPermission?.third?.let { old -> runCatching { old.deny() } }
                                    pendingWebPermission = Triple(normHost, types, request)
                                }
                            }
                        },
                        onGeolocationPrompt = { origin, callback ->
                            val normHost = SiteSecurityValidator.normalizeAndValidateHost(origin)
                            if (normHost.isEmpty()) {
                                runCatching { callback.invoke(origin, false, false) }
                            } else {
                                val effectivePrivacy = WebViewPrivacyManager.engine.effectivePolicyForHost(normHost, tab.isIncognito)
                                val decision = effectivePermissionForHost(normHost, SitePermissionType.LOCATION)
                                val explicitAllowOverride = !tab.isIncognito && decision == PermissionDecision.ALLOW
                                if ((effectivePrivacy.blockWebViewPermissions && !explicitAllowOverride) ||
                                    decision == PermissionDecision.BLOCK
                                ) {
                                    runCatching { callback.invoke(origin, false, false) }
                                } else if (decision == PermissionDecision.ALLOW) {
                                    requestAndroidPermissionsThen(
                                        requiredPerms = SiteSettingsManager.androidRuntimePermissionsFor(listOf(SitePermissionType.LOCATION)),
                                        deniedLabel = "Location"
                                    ) { granted ->
                                        runCatching { callback.invoke(origin, granted, granted && !tab.isIncognito) }
                                    }
                                } else {
                                    pendingGeoPermission?.let { (oldOrig, oldCb) ->
                                        runCatching { oldCb.invoke(oldOrig, false, false) }
                                    }
                                    pendingGeoPermission = origin to callback
                                }
                            }
                        },
                        onExternalAppRequest = { assessment, rawUri ->
                            val rule = effectivePermissionForHost(assessment.host, SitePermissionType.EXTERNAL_APPS)
                            when (rule) {
                                PermissionDecision.BLOCK -> {
                                    showMessage("Blocked external app link from ${assessment.host.ifBlank { "site" }}")
                                }
                                PermissionDecision.ALLOW -> {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUri)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Throwable) {
                                        showMessage("No app installed for ${assessment.displayTarget}")
                                    }
                                }
                                PermissionDecision.ASK -> {
                                    pendingExternalAppPrompt = assessment to rawUri
                                }
                            }
                        },
                        onRenderProcessGone = { didCrash ->
                            pendingPopupTransportTabIds.remove(tab.id)
                            val dead = webViews.remove(tab.id)
                            dead?.let { BreezeWebViewFactory.destroySafely(it) }
                            updateTab(tab.id) { it.copy(isLoading = false, progress = 1f) }
                            showMessage(if (didCrash) "Web page process crashed — tap Retry to reload" else "Web page paused by system — tap Retry")
                        }
                    )
                }
            )
            webViewInitError = null
            webViews[tab.id] = created
            created
        } catch (err: Throwable) {
            CrashDiagnosticsLogger.logError("WebView", "Failed initializing Chromium WebView", err)
            webViewInitError = err.message ?: err.javaClass.simpleName
            null
        }
    }

    fun animatePageSwipe(direction: Int, onSwitch: () -> Unit) {
        scope.launch {
            pageSwipeOffsetX.snapTo(0f)
            pageSwipeAlpha.snapTo(1f)
            pageSwipeOffsetX.animateTo(
                targetValue = -direction * 76f,
                animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing)
            )
            pageSwipeAlpha.snapTo(0.84f)
            onSwitch()
            pageSwipeOffsetX.snapTo(direction * 116f)
            launch {
                pageSwipeAlpha.animateTo(1f, animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing))
            }
            pageSwipeOffsetX.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    fun switchToRelativeTab(delta: Int, wrapAround: Boolean = true) {
        if (tabs.size <= 1) return
        val idx = tabs.indexOfFirst { it.id == activeTabId }
        if (idx < 0) return
        captureTabPreview(tabs[idx])
        val nextIdx = if (wrapAround) {
            ((idx + delta) % tabs.size + tabs.size) % tabs.size
        } else {
            resolveClampedTargetTabIndex(
                currentIndex = idx,
                direction = if (delta >= 0) 1 else -1,
                steps = abs(delta),
                tabCount = tabs.size
            )
        }
        if (nextIdx == idx || nextIdx !in tabs.indices) return
        val nextTab = tabs[nextIdx]
        activeTabId = nextTab.id
        autofillPrompt = null
        isScrollingDown = false
        showFindBar = false
        findQuery = ""; findActiveMatch = 0; findTotalMatches = 0
        showElementPicker = false; pickerState = ElementPickerState()
        BreezeSoundEffects.play(context, BreezeSoundEvent.TAB_SWIPE)
        webViews[nextTab.id]?.let { autoScanPageMedia(it, nextTab.id) } ?: run { pageDetectedMedia = emptyList() }
    }

    fun animateMomentumTabSwitch(direction: Int, requestedSteps: Int) {
        if (tabs.size <= 1 || direction == 0 || requestedSteps <= 0) return
        val currentIdx = tabs.indexOfFirst { it.id == activeTabId }
        if (currentIdx < 0) return
        val dir = if (direction > 0) 1 else -1
        val targetIdx = resolveClampedTargetTabIndex(currentIdx, dir, requestedSteps, tabs.size)
        val actualSteps = abs(targetIdx - currentIdx)
        tabMomentumJob?.cancel()
        tabMomentumJob = scope.launch {
            if (actualSteps == 0) {
                pageSwipeOffsetX.snapTo(0f)
                pageSwipeOffsetX.animateTo(
                    targetValue = -dir * 24f,
                    animationSpec = tween(durationMillis = 70, easing = FastOutSlowInEasing)
                )
                pageSwipeOffsetX.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
                )
                return@launch
            }
            if (actualSteps == 1) {
                animatePageSwipe(dir) { switchToRelativeTab(dir, wrapAround = false) }
                return@launch
            }
            for (step in 1..actualSteps) {
                val t = step.toFloat() / actualSteps.toFloat()
                val stepMs = (42 + (54f * t * t).toInt()).coerceIn(40, 105)
                pageSwipeOffsetX.snapTo(0f)
                pageSwipeOffsetX.animateTo(
                    targetValue = -dir * 64f,
                    animationSpec = tween(durationMillis = stepMs, easing = FastOutSlowInEasing)
                )
                pageSwipeAlpha.snapTo(0.86f)
                switchToRelativeTab(dir, wrapAround = false)
                pageSwipeOffsetX.snapTo(dir * 88f)
                if (step < actualSteps) {
                    pageSwipeAlpha.snapTo(0.95f)
                    pageSwipeOffsetX.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = stepMs, easing = FastOutSlowInEasing)
                    )
                } else {
                    launch {
                        pageSwipeAlpha.animateTo(1f, animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing))
                    }
                    pageSwipeOffsetX.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.84f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
            }
        }
    }

    fun navigateTab(tabId: Long, rawInput: String) {
        try {
            val resolved = UrlUtils.resolveInput(rawInput, searchEngine, extraSettings.customSearchUrlTemplate)
            val cleanOutcome = WebViewPrivacyManager.engine.cleanNavigationUrl(resolved)
            if (cleanOutcome.changed) {
                WebViewPrivacyManager.engine.recordParamsRemoved(cleanOutcome.removedParams.size)
            }
            val httpsOutcome = WebViewPrivacyManager.engine.upgradeToHttpsIfNeeded(cleanOutcome.cleanedUrl, httpsOnlyMode)
            if (httpsOutcome.upgraded) {
                WebViewPrivacyManager.engine.recordHttpsUpgrade()
            }
            val targetUrl = httpsOutcome.resolvedUrl
            if (targetUrl.isBlank()) return
            val host = UrlUtils.canonicalHost(targetUrl)
            CrashDiagnosticsLogger.logBreadcrumb("Navigation", "Navigating tab $tabId to $host")
            if (host.isNotEmpty() && globalPrivacySnapshot.isSiteBlocked(host)) {
                showMessage("Blocked $host from opening")
                return
            }
            val tab = tabs.firstOrNull { it.id == tabId } ?: return
            showElementPicker = false
            pickerState = ElementPickerState()
            isScrollingDown = false
            val wv = getOrCreateWebView(tab)
            if (wv == null) {
                showMessage("Unable to open web engine right now. Please retry.")
                return
            }
            runCatching {
                WebViewPrivacyManager.applyWebViewSettings(wv, activeProfile.id, tab.isIncognito, host)
            }.onFailure { err ->
                CrashDiagnosticsLogger.logError("Navigation", "applyWebViewSettings failed", err)
            }
            updateTab(tab.id) {
                it.copy(url = targetUrl, title = UrlUtils.displayHost(targetUrl), isLoading = true, progress = 0.08f)
            }
            val navHeaders = WebViewPrivacyManager.engine.buildNavigationHeaders(host, tab.isIncognito)
            if (navHeaders.isNotEmpty()) {
                WebViewPrivacyManager.engine.recordSignalsSent(navHeaders.size)
                wv.loadUrl(targetUrl, navHeaders)
            } else {
                wv.loadUrl(targetUrl)
            }
            privacyStats = WebViewPrivacyManager.readStatsSnapshot()
            if (!isExpandedWidth) activePanel = ActivePanel.NONE
        } catch (err: Throwable) {
            CrashDiagnosticsLogger.logError("Navigation", "navigateTab failed", err)
            showMessage("Could not open page")
        }
    }

    fun navigateActiveTab(rawInput: String) = navigateTab(activeTabId, rawInput)

    fun focusSplitPane(pane: SplitPane) {
        if (!splitState.active) return
        val next = splitState.focusPane(pane)
        splitState = next
        if (next.focusedTabId != activeTabId && tabs.any { it.id == next.focusedTabId }) {
            activeTabId = next.focusedTabId
        }
    }

    fun closeSplitScreen() {
        if (!splitState.active) return
        val prevLowerId = splitState.lowerTabId
        val prevActiveId = splitState.previousActiveTabId
        val (nextSplit, restoreId) = splitState.close(tabs.map { it.id }.toSet())
        splitState = nextSplit
        if (restoreId != null) {
            activeTabId = restoreId
        }
        // Clean up an unused empty homepage tab spawned solely for split screen.
        val spawnedLower = tabs.firstOrNull { it.id == prevLowerId }
        if (spawnedLower != null && spawnedLower.isHome && spawnedLower.id != prevActiveId && spawnedLower.id != activeTabId && tabs.size > 1) {
            tabs.removeAll { it.id == prevLowerId }
        }
    }

    fun toggleSplitScreen() {
        if (splitState.active) {
            closeSplitScreen()
            return
        }
        val current = tabs.firstOrNull { it.id == activeTabId } ?: return
        val homeTab = BrowserTab(
            id = store.nextId(),
            title = if (current.isIncognito) "Incognito" else "New tab",
            isIncognito = current.isIncognito,
            desktopMode = globalDesktopMode
        )
        tabs.add(homeTab)
        splitState = splitState.activate(
            upperTabId = current.id,
            lowerTabId = homeTab.id,
            previousActiveTabId = current.id
        ).focusPane(SplitPane.UPPER)
        activeTabId = current.id
        showElementPicker = false
        showFindBar = false
        activePanel = ActivePanel.NONE
    }

    fun cancelLongScreenshotCapture() {
        longScreenshotJob?.cancel()
        longScreenshotJob = null
        isCapturingLongScreenshot = false
        longScreenshotProgress = 0f
    }

    fun dismissLongScreenshotEditor() {
        val old = capturedLongScreenshot
        capturedLongScreenshot = null
        longScreenshotSaved = false
        longScreenshotStatus = null
        isSavingLongScreenshot = false
        isSharingLongScreenshot = false
        if (old != null && !old.isRecycled) {
            old.recycle()
        }
    }

    fun startLongScreenshotCapture() {
        val targetTab = if (splitState.active) {
            tabs.firstOrNull { it.id == splitState.focusedTabId } ?: activeTab
        } else {
            activeTab
        }
        if (targetTab.isHome) {
            showMessage("Open a webpage to take a long screenshot")
            return
        }
        val wv = webViews[targetTab.id]
        if (wv == null) {
            showMessage("Webpage is not ready to capture yet")
            return
        }
        cancelLongScreenshotCapture()
        isCapturingLongScreenshot = true
        longScreenshotProgress = 0.05f
        longScreenshotJob = scope.launch {
            val result = LongScreenshotEngine.captureWebViewLongScreenshot(wv) { p ->
                longScreenshotProgress = p
            }
            isCapturingLongScreenshot = false
            longScreenshotJob = null
            result.onSuccess { bmp ->
                longScreenshotSaved = false
                longScreenshotStatus = null
                longScreenshotPageTitle = targetTab.title.ifBlank { UrlUtils.displayHost(targetTab.url) }
                capturedLongScreenshot = bmp
            }.onFailure { err ->
                if (err !is kotlinx.coroutines.CancellationException) {
                    showMessage(err.message ?: "Could not capture long screenshot")
                }
            }
        }
    }

    fun openUrlInNewTab(
        rawInput: String,
        provenance: TabProvenance = TabProvenance.USER_ENTERED,
        openerTabId: Long? = null,
        originSourceUrl: String = "",
        isUserGesture: Boolean = true
    ) {
        try {
            val resolved = UrlUtils.resolveInput(rawInput, searchEngine, extraSettings.customSearchUrlTemplate)
            val targetUrl = UrlUtils.upgradeToHttpsIfNeeded(resolved, httpsOnlyMode)
            if (targetUrl.isBlank()) return
            val host = UrlUtils.canonicalHost(targetUrl)
            CrashDiagnosticsLogger.logBreadcrumb("Navigation", "Opening new tab ($provenance) for $host")
            if (host.isNotEmpty() && globalPrivacySnapshot.isSiteBlocked(host)) {
                showMessage("Blocked $host from opening")
                return
            }
            val current = tabs.firstOrNull { it.id == activeTabId }
            current?.takeIf { !it.isHome }?.let { captureTabPreview(it) }
            val resolvedOpener = openerTabId ?: if (provenance == TabProvenance.CONTEXT_MENU_TAB) {
                current?.takeIf { !it.isHome }?.id
            } else null
            val isPopup = provenance == TabProvenance.POPUP_WINDOW
            val now = System.currentTimeMillis()
            val newTab = BrowserTab(
                id = store.nextId(),
                title = UrlUtils.displayHost(targetUrl),
                url = targetUrl,
                isIncognito = current?.isIncognito ?: false,
                isLoading = true,
                progress = 0.08f,
                desktopMode = globalDesktopMode,
                parentTabId = resolvedOpener,
                provenance = provenance,
                openerTabId = resolvedOpener,
                originSourceUrl = originSourceUrl,
                isUserGestureInitiated = isUserGesture,
                popupCreatedAtMs = if (isPopup) now else 0L,
                returnToOpenerOnClose = isPopup
            )
            tabs.add(newTab)
            trackerForTab(newTab)
            activeTabId = newTab.id
            autofillPrompt = null
            showElementPicker = false
            pickerState = ElementPickerState()
            showFindBar = false
            findQuery = ""
            isScrollingDown = false
            pageDetectedMedia = emptyList()
            val wv = getOrCreateWebView(newTab)
            if (wv == null) {
                showMessage("Unable to open web engine right now. Please retry.")
                return
            }
            autoLoadedTabUrlMap[newTab.id] = targetUrl.trim()
            runCatching {
                WebViewPrivacyManager.applyWebViewSettings(wv, activeProfile.id, newTab.isIncognito, host)
            }
            val navHeaders = WebViewPrivacyManager.engine.buildNavigationHeadersForUrl(targetUrl, newTab.isIncognito)
            if (navHeaders.isNotEmpty()) {
                WebViewPrivacyManager.engine.recordSignalsSent(navHeaders.size)
                wv.loadUrl(targetUrl, navHeaders)
            } else {
                wv.loadUrl(targetUrl)
            }
            if (!isExpandedWidth) activePanel = ActivePanel.NONE
        } catch (err: Throwable) {
            CrashDiagnosticsLogger.logError("Navigation", "openUrlInNewTab failed", err)
            showMessage("Could not open new tab")
        }
    }

    fun openPopupChildTab(
        sourceTabId: Long,
        sourceUrl: String,
        targetUrl: String,
        isUserGesture: Boolean
    ) {
        val sourceTab = tabs.firstOrNull { it.id == sourceTabId }
        sourceTab?.takeIf { !it.isHome }?.let { captureTabPreview(it) }
        val resolved = UrlUtils.resolveInput(targetUrl, searchEngine, extraSettings.customSearchUrlTemplate)
        val upgraded = UrlUtils.upgradeToHttpsIfNeeded(resolved, httpsOnlyMode)
        if (upgraded.isBlank()) return
        val host = UrlUtils.canonicalHost(upgraded)
        if (host.isNotEmpty() && globalPrivacySnapshot.isSiteBlocked(host)) {
            showMessage("Blocked $host from opening")
            return
        }
        val now = System.currentTimeMillis()
        val popupTab = BrowserTab(
            id = store.nextId(),
            title = UrlUtils.displayHost(upgraded),
            url = upgraded,
            isIncognito = sourceTab?.isIncognito ?: activeTab.isIncognito,
            isLoading = true,
            progress = 0.08f,
            desktopMode = globalDesktopMode,
            parentTabId = sourceTab?.id,
            provenance = TabProvenance.POPUP_WINDOW,
            openerTabId = sourceTab?.id,
            originSourceUrl = sourceUrl,
            isUserGestureInitiated = isUserGesture,
            popupCreatedAtMs = now,
            returnToOpenerOnClose = true
        )
        tabs.add(popupTab)
        trackerForTab(popupTab)
        activeTabId = popupTab.id
        autofillPrompt = null
        showElementPicker = false
        pickerState = ElementPickerState()
        showFindBar = false
        findQuery = ""
        isScrollingDown = false
        pageDetectedMedia = emptyList()
        val wv = getOrCreateWebView(popupTab)
        if (wv != null) {
            runCatching {
                WebViewPrivacyManager.applyWebViewSettings(wv, activeProfile.id, popupTab.isIncognito, host)
            }
            val navHeaders = WebViewPrivacyManager.engine.buildNavigationHeadersForUrl(upgraded, popupTab.isIncognito)
            if (navHeaders.isNotEmpty()) {
                WebViewPrivacyManager.engine.recordSignalsSent(navHeaders.size)
                wv.loadUrl(upgraded, navHeaders)
            } else {
                wv.loadUrl(upgraded)
            }
        }
        if (!isExpandedWidth) activePanel = ActivePanel.NONE
    }
    openPopupChildTabFn = ::openPopupChildTab

    fun createPopupChildWebView(
        sourceTabId: Long,
        sourceUrl: String,
        isDialog: Boolean,
        isUserGesture: Boolean
    ): WebView? {
        val sourceTab = tabs.firstOrNull { it.id == sourceTabId } ?: return null
        if (!sourceTab.isHome) captureTabPreview(sourceTab)
        val now = System.currentTimeMillis()
        val popupTab = BrowserTab(
            id = store.nextId(),
            title = UrlUtils.displayHost(sourceUrl).ifBlank { "New tab" },
            url = "about:blank",
            isIncognito = sourceTab.isIncognito,
            isLoading = true,
            progress = 0.08f,
            desktopMode = globalDesktopMode,
            parentTabId = sourceTab.id,
            provenance = TabProvenance.POPUP_WINDOW,
            openerTabId = sourceTab.id,
            originSourceUrl = sourceUrl,
            isUserGestureInitiated = isUserGesture,
            popupCreatedAtMs = now,
            returnToOpenerOnClose = true
        )
        tabs.add(popupTab)
        trackerForTab(popupTab)
        activeTabId = popupTab.id
        autofillPrompt = null
        showElementPicker = false
        pickerState = ElementPickerState()
        showFindBar = false
        findQuery = ""
        isScrollingDown = false
        pageDetectedMedia = emptyList()
        autoLoadedTabUrlMap[popupTab.id] = "about:blank"
        pendingPopupTransportTabIds.add(popupTab.id)
        if (!isExpandedWidth) activePanel = ActivePanel.NONE
        return getOrCreateWebView(popupTab)
    }
    createPopupChildWebViewFn = ::createPopupChildWebView

    val voiceSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                showSearchOverlay = false
                isSearchBarExpanded = false
                searchLiveQuery = ""
                searchClearFocusToken++
                navigateActiveTab(spoken)
            }
        }
    }

    fun launchVoiceSearch() {
        val baseIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        val pm = context.packageManager
        val handlers = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(baseIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(baseIntent, 0)
            }
        }.getOrDefault(emptyList())

        val preferredPkg = listOf(
            "com.google.android.tts",
            "com.google.android.googlequicksearchbox"
        ).firstOrNull { targetPkg ->
            handlers.any { it.activityInfo?.packageName == targetPkg }
        }

        val launchedPreferred = if (preferredPkg != null) {
            runCatching {
                voiceSearchLauncher.launch(Intent(baseIntent).setPackage(preferredPkg))
            }.isSuccess
        } else false

        if (launchedPreferred) return

        if (runCatching { voiceSearchLauncher.launch(baseIntent) }.isSuccess) return

        showMessage("Speech Recognition & Synthesis from Google is not installed")
    }

    fun goHome() {
        if (splitState.active) {
            closeSplitScreen()
            return
        }
        val tab = tabs.firstOrNull { it.id == activeTabId } ?: return
        autofillPrompt = null
        showFindBar = false
        showElementPicker = false
        pickerState = ElementPickerState()
        pageDetectedMedia = emptyList()
        findQuery = ""
        activePanel = ActivePanel.NONE

        if (!tab.isHome) {
            captureTabPreview(tab)
            // Preserve the currently opened website tab by switching to or opening a Home tab.
            val existingHome = tabs.firstOrNull { it.isHome && it.isIncognito == tab.isIncognito }
            if (existingHome != null) {
                activeTabId = existingHome.id
            } else {
                val homeTab = BrowserTab(
                    id = store.nextId(),
                    title = if (tab.isIncognito) "Incognito" else "New tab",
                    isIncognito = tab.isIncognito,
                    desktopMode = globalDesktopMode
                )
                tabs.add(homeTab)
                activeTabId = homeTab.id
            }
            return
        }

        TabPreviewCache.remove(tab.id, context.applicationContext, activeProfile.id)
        webViews[tab.id]?.stopLoading()
        updateTab(tab.id) {
            it.copy(
                url = "",
                title = if (it.isIncognito) "Incognito" else "New tab",
                isLoading = false,
                progress = 0f,
                canGoBack = false,
                canGoForward = false
            )
        }
    }

    fun createNewTab(incognito: Boolean) {
        if (splitState.active) {
            splitState = SplitScreenState()
        }
        captureTabPreview(tabs.firstOrNull { it.id == activeTabId })
        val newTab = BrowserTab(
            id = store.nextId(),
            title = if (incognito) "Incognito" else "New tab",
            isIncognito = incognito,
            desktopMode = globalDesktopMode
        )
        tabs.add(newTab)
        activeTabId = newTab.id
        autofillPrompt = null
        activePanel = ActivePanel.NONE
        showFindBar = false
        pageDetectedMedia = emptyList()
    }

    fun openSearchMode(initialText: String = if (activeTab.isHome) "" else activeTab.url) {
        if (isProfileLockGateVisible) return
        searchLiveQuery = initialText
        isSearchBarExpanded = true
        showSearchOverlay = true
        focusSearchToken++
    }

    fun closeSearchMode() {
        isSearchBarExpanded = false
        showSearchOverlay = false
        searchLiveQuery = ""
        searchClearFocusToken++
    }

    fun toggleIncognitoMode() {
        val current = tabs.firstOrNull { it.id == activeTabId } ?: return
        if (current.isIncognito) {
            val normalTab = tabs.lastOrNull { !it.isIncognito }
            if (normalTab != null) {
                captureTabPreview(current)
                activeTabId = normalTab.id
                autofillPrompt = null
                showFindBar = false
                findQuery = ""; findActiveMatch = 0; findTotalMatches = 0
                showElementPicker = false; pickerState = ElementPickerState()
                webViews[normalTab.id]?.let { autoScanPageMedia(it, normalTab.id) }
                    ?: run { pageDetectedMedia = emptyList() }
            } else {
                createNewTab(false)
            }
        } else {
            createNewTab(true)
        }
    }

    fun toggleIncognitoInPlace() {
        val current = tabs.firstOrNull { it.id == activeTabId } ?: return
        val nextIncognito = !current.isIncognito
        updateTab(current.id) { tab ->
            tab.copy(
                isIncognito = nextIncognito,
                title = if (tab.isHome) {
                    if (nextIncognito) "Incognito" else "New tab"
                } else {
                    tab.title
                }
            )
        }
    }

    fun closeTabInternal(tabId: Long) {
        val closingTab = tabs.firstOrNull { it.id == tabId }
        val wasActive = tabId == activeTabId
        val wv = webViews.remove(tabId)
        tabRedirectTrackers.remove(tabId)
        autofilledTabs.remove(tabId)
        tabSecurityTelemetry.remove(tabId)
        pendingPopupTransportTabIds.remove(tabId)
        if (autofillPrompt?.tabId == tabId) autofillPrompt = null
        TabPreviewCache.remove(tabId, context.applicationContext, activeProfile.id)
        if (wv != null) BreezeWebViewFactory.destroySafely(wv)
        tabs.removeAll { it.id == tabId }
        BreezeSoundEffects.play(context, BreezeSoundEvent.TAB_CLOSE)
        if (splitState.containsTab(tabId)) {
            val (nextSplit, nextActive) = splitState.handleTabClosed(tabId, tabs.map { it.id }.toSet())
            splitState = nextSplit
            if (nextActive != null) {
                activeTabId = nextActive
            }
        } else {
            val preferredNextId = BackNavigationController.resolveTabToActivateAfterClosing(
                closedTab = closingTab,
                wasActive = wasActive,
                remainingTabs = tabs.toList(),
                currentActiveTabId = activeTabId
            )
            if (preferredNextId != null) {
                activeTabId = preferredNextId
            }
        }
        ensureActiveTabValid()
        pruneEmptyGroups()
    }
    closeTabInternalFn = ::closeTabInternal

    fun performBrowserBack(tab: BrowserTab = activeTab): Boolean {
        if (tab.isHome) return false
        val wv = webViews[tab.id]
        val tracker = tabRedirectTrackers[tab.id]
        val snapshot = BreezeWebViewFactory.buildHistorySnapshot(wv, tracker)
        return when (
            val action = BackNavigationController.resolveBackAction(
                activeTab = tab,
                allTabs = tabs.toList(),
                history = snapshot,
                tracker = tracker
            )
        ) {
            is BackNavigationAction.GoBackInWebView -> {
                val moved = if (wv != null) {
                    BreezeWebViewFactory.executeGoBackSteps(
                        webView = wv,
                        steps = action.steps,
                        targetUrl = action.targetUrl,
                        skippedRedirectUrls = action.skippedRedirectUrls,
                        tracker = tracker
                    )
                } else false
                if (!moved) {
                    val fallbackOpener = tab.openerTabId ?: tab.parentTabId
                    if (fallbackOpener != null && tabs.any { it.id == fallbackOpener }) {
                        activeTabId = fallbackOpener
                        closeTabInternal(tab.id)
                    } else {
                        goHome()
                    }
                }
                true
            }
            is BackNavigationAction.ClosePopupAndRestoreOpener -> {
                activeTabId = action.openerTabId
                closeTabInternal(action.popupTabId)
                true
            }
            is BackNavigationAction.CloseOrphanedPopup -> {
                if (action.fallbackTabId != null) {
                    activeTabId = action.fallbackTabId
                }
                closeTabInternal(action.popupTabId)
                true
            }
            is BackNavigationAction.ReturnToParentTab -> {
                activeTabId = action.parentTabId
                closeTabInternal(action.childTabId)
                true
            }
            is BackNavigationAction.GoHome -> {
                goHome()
                true
            }
            is BackNavigationAction.NoOpAtRootHome -> false
        }
    }

    fun toggleFavoriteCurrentPage(tab: BrowserTab) {
        if (tab.isHome || tab.url.isBlank()) return
        val existing = favorites.indexOfFirst { it.url == tab.url }
        if (existing >= 0) {
            favorites.removeAt(existing)
            store.saveFavorites(favorites)
            showMessage("Removed from Favorites")
        } else {
            val title = tab.title.ifBlank { UrlUtils.displayHost(tab.url) }
            favorites.add(FavoriteSite(store.nextId(), title, tab.url))
            store.saveFavorites(favorites)
            showMessage("Added $title to Favorites")
        }
    }

    fun toggleBookmark(title: String, url: String) {
        if (url.isBlank()) return
        val existingIdx = bookmarks.indexOfFirst { it.url == url }
        if (existingIdx >= 0) {
            bookmarks.removeAt(existingIdx)
            store.saveBookmarks(bookmarks)
            showMessage("Bookmark removed")
        } else {
            bookmarks.add(
                0,
                BookmarkItem(store.nextId(), title.ifBlank { UrlUtils.displayHost(url) }, url, System.currentTimeMillis())
            )
            store.saveBookmarks(bookmarks)
            showMessage("Saved to bookmarks")
        }
    }

    fun applyTextZoomAll(percent: Int) {
        val clamped = percent.coerceIn(50, 200)
        textZoomPercent = clamped
        store.saveTextZoomPercent(clamped)
        webViews.values.forEach { BreezeWebViewFactory.applyTextZoom(it, clamped) }
    }

    fun saveCurrentPageOffline() {
        val wv = webViews[activeTab.id] ?: return
        if (activeTab.isHome) return
        val pageTitle = activeTab.title.ifBlank { UrlUtils.displayHost(activeTab.url) }
        val pageUrl = activeTab.url
        BreezeWebViewFactory.savePageOffline(wv, context, pageTitle) { savedPath, sizeBytes ->
            if (savedPath != null) {
                savedPages.add(0, SavedPageItem(store.nextId(), pageTitle, pageUrl, savedPath, sizeBytes, System.currentTimeMillis()))
                store.saveSavedPages(savedPages)
                showMessage("Saved \"$pageTitle\" offline")
            } else showMessage("Couldn't save page offline")
        }
    }

    fun openReaderMode() {
        val wv = webViews[activeTab.id] ?: return
        if (activeTab.isHome) return
        BreezeWebViewFactory.extractReaderArticle(wv, activeTab.url) { article ->
            if (article != null) readerArticle = article
            else showMessage("No readable article found on this page")
        }
    }

    fun startElementPicker() {
        val wv = webViews[activeTab.id] ?: return
        if (activeTab.isHome) return
        if (!wv.settings.javaScriptEnabled) {
            showMessage("Enable JavaScript on this site to pick elements")
            return
        }
        pickerState = ElementPickerState()
        BreezeWebViewFactory.startElementPicker(wv)
        activePanel = ActivePanel.NONE
        showElementPicker = true
    }

    fun playExternal(url: String, mime: String? = null) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(url), mime ?: "video/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (_: Exception) {
                showMessage("No external player found")
            }
        }
    }

    fun installCurrentSiteAsApp() {
        val url = activeTab.url
        if (url.isBlank() || activeTab.isHome) {
            showMessage("Open a website to install it as an app")
            return
        }
        val host = UrlUtils.canonicalHost(url)
        val fallbackName = activeTab.title.trim().ifBlank { UrlUtils.displayHost(url).ifBlank { host } }
        val existing = installedWebApps.firstOrNull {
            it.originHost.equals(host, ignoreCase = true) && it.url == url
        } ?: installedWebApps.firstOrNull {
            it.originHost.equals(host, ignoreCase = true)
        }
        installWebAppDraft = WebAppDraft(
            existingAppId = existing?.id,
            pageUrl = url,
            startUrl = existing?.startUrl ?: url,
            scope = existing?.scope.orEmpty(),
            originHost = host,
            name = existing?.effectiveName ?: fallbackName,
            detectedName = existing?.detectedName ?: fallbackName,
            manifestUrl = existing?.manifestUrl,
            detectedIconPath = existing?.detectedIconPath,
            detectedIconUrl = existing?.detectedIconUrl,
            selectedIconPath = existing?.iconPath ?: existing?.detectedIconPath,
            selectedIconUrl = if (existing?.customIconSelected == true) null else existing?.detectedIconUrl,
            customIconSelected = existing?.customIconSelected == true,
            candidateIconUrls = existing?.candidateIconUrls.orEmpty(),
            fullScreen = existing?.fullScreen ?: true,
            standalone = existing?.standalone ?: true,
            openExternalSeparately = existing?.openExternalSeparately ?: true,
            isolatedData = existing?.isolatedData ?: false,
            themeColorHex = existing?.themeColorHex,
            backgroundColorHex = existing?.backgroundColorHex,
            hasValidManifest = existing?.manifestUrl != null
        )
        installWebAppLoading = true
        val liveWebView = webViews[activeTab.id]
        scope.launch {
            val inspected = WebAppManifestInspector.inspectForInstall(
                context = context,
                webView = liveWebView,
                pageUrl = url,
                fallbackTitle = fallbackName,
                existingApp = existing
            )
            // Only replace the draft if the user is still looking at the same install sheet.
            if (installWebAppDraft?.pageUrl == url) {
                installWebAppDraft = inspected
            }
            installWebAppLoading = false
        }
    }

    fun toggleOrientation() {
        val activity = context as? Activity ?: return
        val next = when (activity.requestedOrientation) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        activity.requestedOrientation = next
        val label = when (next) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE -> "Landscape"
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> "Portrait"
            else -> "Auto-rotate"
        }
        showMessage("Orientation: $label")
    }

    fun cycleThemeMode() {
        val next = themeMode.nextThemeMode()
        themeMode = next
        store.saveThemeMode(next)
        showMessage(next.toastLabel)
    }

    fun openSettingsAt(
        section: SettingsSection? = null,
        scrollGrabber: Boolean = false,
        customSub: CustomizationSubSection? = null,
        scrollVideoPlayer: Boolean = false,
        siteSub: SiteSettingsSubSection? = null,
        siteHost: String? = null,
        scrollTranslate: Boolean = false,
        scrollAdBlockAlerts: Boolean = false,
        scrollSavedElements: Boolean = false
    ) {
        settingsInitialSection = section
        settingsInitialCustomSub = customSub
        settingsInitialSiteSub = siteSub
        settingsInitialSiteHost = siteHost
        settingsScrollToGrabber = scrollGrabber
        settingsScrollToVideoPlayer = scrollVideoPlayer
        settingsScrollToTranslate = scrollTranslate
        settingsScrollToAdBlockAlerts = scrollAdBlockAlerts
        settingsScrollToSavedElements = scrollSavedElements
        activePanel = ActivePanel.SETTINGS
    }

    fun triggerTranslatePageOrSelection() {
        if (activeTab.isHome) return
        if (BreezeWebViewFactory.isTranslatedPageUrl(activeTab.url)) {
            val originalUrl = translatedOriginalUrls.remove(activeTab.id)
                ?: BreezeWebViewFactory.extractOriginalUrlFromTranslate(activeTab.url)
            if (!originalUrl.isNullOrBlank()) {
                navigateActiveTab(originalUrl)
                showMessage("Showing original page")
            } else {
                showMessage("Could not determine original page URL")
            }
            return
        }
        val wv = webViews[activeTab.id]
        if (extraSettings.selectedTextTranslateEnabled && wv != null) {
            BreezeWebViewFactory.getSelectedText(wv) { selected ->
                if (selected.isNotBlank()) {
                    selectedTextTranslateTarget = selected
                } else if (extraSettings.fullPageTranslateEnabled) {
                    translatedOriginalUrls[activeTab.id] = activeTab.url
                    navigateActiveTab(BreezeWebViewFactory.buildTranslateUrl(activeTab.url, extraSettings.translateTargetLang))
                } else {
                    showMessage("Select text on the page to translate")
                }
            }
        } else if (extraSettings.fullPageTranslateEnabled) {
            translatedOriginalUrls[activeTab.id] = activeTab.url
            navigateActiveTab(BreezeWebViewFactory.buildTranslateUrl(activeTab.url, extraSettings.translateTargetLang))
        } else {
            showMessage("Translation is disabled in Settings > General")
        }
    }

    val assignedToolbarLongPressIcons = remember(extraSettings.toolbarLongPressShortcuts) {
        ToolbarIconId.entries
            .filter { resolveToolbarLongPressShortcut(extraSettings.toolbarLongPressShortcuts, it) != ToolbarQuickShortcut.NONE }
            .toSet()
    }

    fun runToolbarQuickShortcut(shortcut: ToolbarQuickShortcut) {
        if (isProfileLockGateVisible) return
        when (shortcut) {
            ToolbarQuickShortcut.RELOAD_TAB -> {
                if (!activeTab.isHome) webViews[activeTab.id]?.reload()
                else showMessage("Open a website to reload")
            }
            ToolbarQuickShortcut.NEW_INCOGNITO_TAB -> createNewTab(true)
            ToolbarQuickShortcut.NEW_TAB -> createNewTab(false)
            ToolbarQuickShortcut.OPEN_SETTINGS -> activePanel = ActivePanel.SETTINGS
            ToolbarQuickShortcut.NIGHT_MODE -> {
                val next = !forceDarkWeb
                forceDarkWeb = next
                store.saveForceDarkWeb(next)
                syncEngineSnapshots()
                webViews.values.forEach { BreezeWebViewFactory.applyForceDark(it, next) }
                showMessage(if (next) "Night mode enabled" else "Night mode disabled")
            }
            ToolbarQuickShortcut.COPY_CURRENT_LINK -> {
                if (!activeTab.isHome && activeTab.url.isNotBlank()) copyToClipboard("link", activeTab.url)
                else showMessage("Open a website to copy its link")
            }
            ToolbarQuickShortcut.TRANSLATE_PAGE -> {
                if (!activeTab.isHome) triggerTranslatePageOrSelection()
                else showMessage("Open a website to translate")
            }
            ToolbarQuickShortcut.BLOCK_ELEMENTS -> {
                if (!activeTab.isHome) startElementPicker()
                else showMessage("Open a website to block elements")
            }
            ToolbarQuickShortcut.GRABBER -> openMediaGrabberPopup()
            ToolbarQuickShortcut.NONE -> Unit
        }
    }

    fun runToolbarIconLongPress(icon: ToolbarIconId) {
        if (isProfileLockGateVisible) return
        val shortcut = resolveToolbarLongPressShortcut(extraSettings.toolbarLongPressShortcuts, icon)
        if (shortcut != ToolbarQuickShortcut.NONE) {
            runToolbarQuickShortcut(shortcut)
        }
    }

    fun runToolbarLongPressAction() {
        if (isProfileLockGateVisible) return
        when (extraSettings.longPressToolbarAction) {
            "Tab manager" -> {
                captureTabPreview(activeTab)
                showTabManager = true
            }
            "New tab" -> createNewTab(false)
            "New incognito tab" -> createNewTab(true)
            "Reload page" -> if (!activeTab.isHome) webViews[activeTab.id]?.reload()
            "Copy link" -> if (!activeTab.isHome && activeTab.url.isNotBlank()) copyToClipboard("link", activeTab.url)
            "Share page" -> if (!activeTab.isHome && activeTab.url.isNotBlank()) shareText(activeTab.title, activeTab.url)
            "Translate page" -> triggerTranslatePageOrSelection()
            "Video player" -> showVideoLauncherDialog = true
            else -> Unit
        }
    }

    LaunchedEffect(initialExternalUrl) {
        if (!initialExternalUrl.isNullOrBlank()) navigateActiveTab(initialExternalUrl)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var clearedOnExitThisFinish by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    clearedOnExitThisFinish = false
                }
                Lifecycle.Event.ON_PAUSE -> {
                    captureTabPreview(tabs.firstOrNull { it.id == activeTabId })
                    autofillPrompt = null
                    autofillPinCred = null
                    autofillPinTabId = -1L
                }
                Lifecycle.Event.ON_STOP -> {
                    captureTabPreview(tabs.firstOrNull { it.id == activeTabId })
                    autofillPinCred = null
                    autofillPinTabId = -1L
                    val act = context as? Activity
                    if (act?.isFinishing == true &&
                        sitePolicy.clearOnExitEnabled &&
                        sitePolicy.clearOnExit.anySelected &&
                        !clearedOnExitThisFinish
                    ) {
                        clearedOnExitThisFinish = true
                        runClearBrowsingData(sitePolicy.clearOnExit, silent = true)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingWebPermission?.third?.let { runCatching { it.deny() } }
            pendingWebPermission = null
            pendingGeoPermission?.let { (orig, cb) -> runCatching { cb.invoke(orig, false, false) } }
            pendingGeoPermission = null
            downloadJobs.values.forEach { it.cancel() }
            downloadJobs.clear()
            subscriptionDownloadJobs.values.forEach { it.cancel() }
            subscriptionDownloadJobs.clear()
            subscriptionDownloadProgress.clear()
            webViews.values.forEach { BreezeWebViewFactory.destroySafely(it) }
            webViews.clear()
            tabRedirectTrackers.clear()
        }
    }

    LaunchedEffect(isProfileLockGateVisible) {
        if (isProfileLockGateVisible) {
            showSearchOverlay = false
            isSearchBarExpanded = false
            searchLiveQuery = ""
            searchClearFocusToken++
            showMediaSheet = false
            showNewDownloadDialog = false
            showVideoLauncherDialog = false
            showProfileSwitcher = false
            showTabManager = false
            contextMenuTarget = null
            previewPageUrl = null
            overflowExpanded = false
            pendingSuspiciousDownload = null
        }
    }

    BackHandler(enabled = !isProfileLockGateVisible && !showSearchOverlay && !isSearchBarExpanded && (isCapturingLongScreenshot || splitState.active || isFullScreen || previewPageUrl != null || contextMenuTarget != null || (!showTabManager && !showElementPicker && readerArticle == null && (showFindBar || activePanel != ActivePanel.NONE || !activeTab.isHome)))) {
        when {
            isCapturingLongScreenshot -> cancelLongScreenshotCapture()
            previewPageUrl != null -> previewPageUrl = null
            contextMenuTarget != null -> contextMenuTarget = null
            isFullScreen -> {
                isFullScreen = false
                isScrollingDown = false
            }
            showFindBar -> {
                showFindBar = false
                findQuery = ""
                findActiveMatch = 0
                findTotalMatches = 0
                webViews[activeTab.id]?.clearMatches()
            }
            activePanel == ActivePanel.ABOUT -> activePanel = ActivePanel.SETTINGS
            activePanel != ActivePanel.NONE -> {
                settingsInitialSection = null
                settingsInitialCustomSub = null
                settingsInitialSiteSub = null
                settingsInitialSiteHost = null
                settingsScrollToGrabber = false
                settingsScrollToVideoPlayer = false
                settingsScrollToTranslate = false
                settingsScrollToAdBlockAlerts = false
                settingsScrollToSavedElements = false
                activePanel = ActivePanel.NONE
            }
            splitState.active -> {
                val focusedTab = tabs.firstOrNull { it.id == splitState.focusedTabId } ?: activeTab
                if (focusedTab.isHome || !performBrowserBack(focusedTab)) {
                    closeSplitScreen()
                }
            }
            performBrowserBack(activeTab) -> Unit
            !activeTab.isHome -> goHome()
        }
    }

    // Double-back to exit on Home when no panels, overlays, or history stack are open
    val atRootHome = !isProfileLockGateVisible && !showSearchOverlay && !isSearchBarExpanded && !showTabManager && !showElementPicker && readerArticle == null &&
        !isFullScreen && !splitState.active && !isCapturingLongScreenshot && previewPageUrl == null && contextMenuTarget == null &&
        !showFindBar && activePanel == ActivePanel.NONE && activeTab.isHome &&
        !showMediaSheet && !showNewDownloadDialog && !showProfileSwitcher &&
        !showVideoLauncherDialog && pendingRedirectPrompt == null && videoSession == null
    BackHandler(enabled = atRootHome) {
        val now = System.currentTimeMillis()
        if (now - lastBackPressMs < 2000L) {
            (context as? Activity)?.finish()
        } else {
            lastBackPressMs = now
            Toast.makeText(context, "Tap again to exit app", Toast.LENGTH_SHORT).show()
        }
    }

    val liveBadgeCount = if (downloadSettings.grabberAutoShowSnifferBadge && !activeTab.isHome) {
        pageDetectedMedia.size
    } else 0

    val currentPageHost = UrlUtils.canonicalHost(activeTab.url)
    val isCurrentBookmarked = !activeTab.isHome && bookmarks.any { it.url == activeTab.url }
    val systemDark = isSystemInDarkTheme()
    val isDarkThemeNow = when (themeMode) {
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }
    val isIncognitoChromeActive = activeTab.isIncognito && activePanel == ActivePanel.NONE
    val effectiveDarkTheme = ThemeSyncHelper.resolveEffectiveDarkTheme(
        baseIsDark = isDarkThemeNow,
        isIncognitoChromeActive = isIncognitoChromeActive
    )
    val isCurrentSiteBlocked = currentPageHost.isNotEmpty() && currentPageHost in blockedSites
    val isCurrentSiteDataSaverDisabled = currentPageHost.isNotEmpty() && currentPageHost in dataSaverDisabledSites
    val isCurrentTabTranslated = !activeTab.isHome && BreezeWebViewFactory.isTranslatedPageUrl(activeTab.url)

    val overflowMenuSlot: @Composable (Boolean, () -> Unit) -> Unit = { expanded, onDismiss ->
        ChromeStyleOverflowMenu(
            expanded = expanded,
            onDismiss = onDismiss,
            isHome = activeTab.isHome,
            anchorAtBottom = toolbarStyle != ToolbarStyle.TOP,
            isLoading = activeTab.isLoading,
            canGoBack = activeTab.canGoBack || activeTab.openerTabId != null || activeTab.parentTabId != null || activeTab.isPopupChild,
            canGoForward = activeTab.canGoForward,
            isBookmarked = isCurrentBookmarked,
            desktopMode = activeTab.desktopMode,
            isFullScreen = isFullScreen,
            isSplitScreenActive = splitState.active,
            isReaderModeActive = readerArticle != null,
            builtInVideoPlayerEnabled = extraSettings.builtInVideoPlayerForWebsites,
            dataSaverEnabled = extraSettings.dataSaverEnabled,
            adBlockerEnabled = adBlockEnabled,
            isDarkTheme = effectiveDarkTheme,
            themeMode = themeMode,
            isPageTranslated = isCurrentTabTranslated,
            isNightModeEnabled = forceDarkWeb,
            isSiteBlockedFromOpening = isCurrentSiteBlocked,
            isDataSaverDisabledForSite = isCurrentSiteDataSaverDisabled,
            textZoomPercent = textZoomPercent,
            activeProfile = activeProfile,
            blockedAdsCount = blockedAdsCount,
            customization = sideWindowCustomization,
            onSelectThemeMode = { m ->
                themeMode = m
                store.saveThemeMode(m)
            },
            onBack = { if (!activeTab.isHome) performBrowserBack(activeTab) },
            onForward = { if (!activeTab.isHome) webViews[activeTab.id]?.goForward() },
            onReloadOrStop = {
                if (activeTab.isLoading) {
                    webViews[activeTab.id]?.stopLoading()
                    updateTab(activeTab.id) { it.copy(isLoading = false, progress = 0f) }
                } else if (!activeTab.isHome) webViews[activeTab.id]?.reload()
            },
            onToggleBookmark = { toggleBookmark(activeTab.title, activeTab.url) },
            onDownloadPage = {
                activePanel = ActivePanel.DOWNLOADS
            },
            onPageInfo = { showSiteInfoDialog = true },
            onNewTab = { createNewTab(false) },
            onNewIncognitoTab = { createNewTab(true) },
            onOpenHistory = { activePanel = ActivePanel.HISTORY },
            onOpenSavedPages = { activePanel = ActivePanel.SAVED_PAGES },
            onOptionClick = { option ->
                when (option) {
                    SideWindowOption.READER_MODE -> openReaderMode()
                    SideWindowOption.TRANSLATE_PAGE -> triggerTranslatePageOrSelection()
                    SideWindowOption.BLOCK_ELEMENTS -> startElementPicker()
                    SideWindowOption.FULL_SCREEN -> {
                        isFullScreen = !isFullScreen
                        isScrollingDown = false
                    }
                    SideWindowOption.BUILT_IN_VIDEO_PLAYER -> {
                        val next = extraSettings.copy(
                            builtInVideoPlayerForWebsites = !extraSettings.builtInVideoPlayerForWebsites
                        )
                        extraSettings = next
                        store.saveExtraSettings(next)
                        showMessage("Built-in video player for websites ${if (next.builtInVideoPlayerForWebsites) "on" else "off"}")
                    }
                    SideWindowOption.DATA_SAVER -> {
                        val next = extraSettings.copy(dataSaverEnabled = !extraSettings.dataSaverEnabled)
                        extraSettings = next
                        store.saveExtraSettings(next)
                        syncEngineSnapshots()
                        webViews.values.forEach { wv ->
                            BreezeWebViewFactory.applyDataSaverForHost(wv, UrlUtils.canonicalHost(wv.url.orEmpty()))
                        }
                        showMessage("Data saver ${if (next.dataSaverEnabled) "on" else "off"}")
                    }
                    SideWindowOption.AD_BLOCKER -> {
                        adBlockEnabled = !adBlockEnabled
                        store.saveAdBlockEnabled(adBlockEnabled)
                        syncEngineSnapshots()
                        showMessage("Ad blocker ${if (adBlockEnabled) "on" else "off"}")
                    }
                    SideWindowOption.DESKTOP_MODE -> {
                        val nextDesktop = !activeTab.desktopMode
                        updateTab(activeTab.id) { it.copy(desktopMode = nextDesktop) }
                        store.saveOpenTabs(tabs.toList(), activeTabId)
                        webViews[activeTab.id]?.let { wv ->
                            BreezeWebViewFactory.applyDesktopMode(wv, nextDesktop, reload = !activeTab.isHome)
                        }
                        CrashDiagnosticsLogger.logBreadcrumb("Menu", "Toggled desktopMode=$nextDesktop")
                        showMessage(if (nextDesktop) "Desktop site enabled" else "Mobile site enabled")
                    }
                    SideWindowOption.CREATE_FAVORITE -> {
                        if (!activeTab.isHome) {
                            val title = activeTab.title.ifBlank { UrlUtils.displayHost(activeTab.url) }
                            if (favorites.any { it.url == activeTab.url }) {
                                showMessage("Already in Favorites")
                            } else {
                                favorites.add(FavoriteSite(store.nextId(), title, activeTab.url))
                                store.saveFavorites(favorites)
                                showMessage("Added $title to Favorites")
                            }
                        }
                    }
                    SideWindowOption.INSTALL_AS_APP -> installCurrentSiteAsApp()
                    SideWindowOption.FIND_IN_PAGE -> {
                        findActiveMatch = 0; findTotalMatches = 0; showFindBar = true
                    }
                    SideWindowOption.DARK_LIGHT_MODE -> {
                        cycleThemeMode()
                    }
                    SideWindowOption.NIGHT_MODE -> {
                        val next = !forceDarkWeb
                        forceDarkWeb = next
                        store.saveForceDarkWeb(next)
                        syncEngineSnapshots()
                        webViews.values.forEach { BreezeWebViewFactory.applyForceDark(it, next) }
                        showMessage(if (next) "Night mode enabled" else "Night mode disabled")
                    }
                    SideWindowOption.EXIT -> (context as? Activity)?.finishAffinity()
                    SideWindowOption.OPEN_IN_APP -> {
                        if (!activeTab.isHome && activeTab.url.isNotBlank()) {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(activeTab.url)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                showMessage("No external app found for this link")
                            }
                        }
                    }
                    SideWindowOption.BLOCK_SITE_OPENING -> {
                        if (currentPageHost.isNotEmpty()) {
                            val updated = if (currentPageHost in blockedSites) blockedSites - currentPageHost else blockedSites + currentPageHost
                            blockedSites = updated
                            store.saveBlockedSites(updated)
                            syncEngineSnapshots()
                            showMessage(if (currentPageHost in updated) "Blocked $currentPageHost from opening" else "Unblocked $currentPageHost")
                        }
                    }
                    SideWindowOption.DISABLE_DATA_SAVER_SITE -> {
                        if (currentPageHost.isNotEmpty()) {
                            val updated = if (currentPageHost in dataSaverDisabledSites) {
                                dataSaverDisabledSites - currentPageHost
                            } else {
                                dataSaverDisabledSites + currentPageHost
                            }
                            dataSaverDisabledSites = updated
                            store.saveDataSaverDisabledSites(updated)
                            syncEngineSnapshots()
                            webViews[activeTab.id]?.let { BreezeWebViewFactory.applyDataSaverForHost(it, currentPageHost) }
                            showMessage(
                                if (currentPageHost in updated) "Data saver disabled for $currentPageHost"
                                else "Data saver enabled for $currentPageHost"
                            )
                        }
                    }
                    SideWindowOption.SHARE -> {
                        if (!activeTab.isHome) shareText(activeTab.title, activeTab.url)
                    }
                    SideWindowOption.BOOKMARKS -> activePanel = ActivePanel.BOOKMARKS
                    SideWindowOption.TEXT_SIZE -> showTextSizeDialog = true
                    SideWindowOption.ORIENTATION -> toggleOrientation()
                    SideWindowOption.SPLIT_SCREEN -> toggleSplitScreen()
                    SideWindowOption.LONG_SCREENSHOT -> startLongScreenshotCapture()
                }
            },
            onOptionLongClick = { option ->
                when (option) {
                    SideWindowOption.AD_BLOCKER -> openSettingsAt(SettingsSection.AD_BLOCKING)
                    SideWindowOption.DATA_SAVER -> openSettingsAt(SettingsSection.DATA_SAVER)
                    SideWindowOption.TRANSLATE_PAGE -> openSettingsAt(SettingsSection.GENERAL, scrollTranslate = true)
                    else -> Unit
                }
            },
            onOpenSettings = { openSettingsAt(null, false, null) },
            onEditSideWindow = { openSettingsAt(SettingsSection.CUSTOMIZATION, false, CustomizationSubSection.SIDE_WINDOW) },
            onOpenProfileSwitcher = { showProfileSwitcher = true },
            onExitGuest = { exitGuestSession() }
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(
        app.breeze.browser.ui.components.LocalIncognitoKeyboardPrivacy provides extraSettings.incognitoKeyboardPrivacy
    ) {
    BreezeTheme(
        themeMode = themeMode,
        useDynamicColor = useDynamicColor,
        dynamicBgTintEnabled = dynamicBgTintEnabled,
        dynamicBgTintIntensity = dynamicBgTintIntensity,
        colorPalette = colorPalette,
        customAccentSeed = customAccentSeed,
        isIncognito = isIncognitoChromeActive
    ) {
        val surfaceColorInt = MaterialTheme.colorScheme.surface.toArgb()
        LaunchedEffect(effectiveDarkTheme, forceDarkWeb, surfaceColorInt, webViews.size) {
            globalPrivacySnapshot = globalPrivacySnapshot.copy(appSurfaceColorInt = surfaceColorInt)
            webViews.values.forEach { wv ->
                BreezeWebViewFactory.applySmartTheme(
                    webView = wv,
                    isDarkTheme = effectiveDarkTheme,
                    forceDarkWeb = forceDarkWeb,
                    surfaceColorInt = surfaceColorInt
                )
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            val rootModifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val sc = extraSettings.keyboardShortcuts
                    when {
                        matchesShortcut(event, sc[BrowserShortcutAction.NEW_INCOGNITO.id] ?: BrowserShortcutAction.NEW_INCOGNITO.defaultCombo) -> { createNewTab(true); true }
                        matchesShortcut(event, sc[BrowserShortcutAction.ADDRESS_BAR.id] ?: BrowserShortcutAction.ADDRESS_BAR.defaultCombo) -> { openSearchMode(); true }
                        matchesShortcut(event, sc[BrowserShortcutAction.NEW_TAB.id] ?: BrowserShortcutAction.NEW_TAB.defaultCombo) -> { createNewTab(false); true }
                        matchesShortcut(event, sc[BrowserShortcutAction.CLOSE_TAB.id] ?: BrowserShortcutAction.CLOSE_TAB.defaultCombo) -> { closeTabInternal(activeTab.id); true }
                        matchesShortcut(event, sc[BrowserShortcutAction.RELOAD.id] ?: BrowserShortcutAction.RELOAD.defaultCombo) -> { if (!activeTab.isHome) webViews[activeTab.id]?.reload(); true }
                        matchesShortcut(event, sc[BrowserShortcutAction.HISTORY.id] ?: BrowserShortcutAction.HISTORY.defaultCombo) -> { activePanel = ActivePanel.HISTORY; true }
                        matchesShortcut(event, sc[BrowserShortcutAction.BOOKMARK.id] ?: BrowserShortcutAction.BOOKMARK.defaultCombo) -> { if (!activeTab.isHome) toggleBookmark(activeTab.title, activeTab.url); true }
                        matchesShortcut(event, sc[BrowserShortcutAction.FIND_IN_PAGE.id] ?: BrowserShortcutAction.FIND_IN_PAGE.defaultCombo) -> { if (!activeTab.isHome) showFindBar = true; true }
                        matchesShortcut(event, sc[BrowserShortcutAction.BACK.id] ?: BrowserShortcutAction.BACK.defaultCombo) -> { if (!activeTab.isHome) performBrowserBack(activeTab); true }
                        matchesShortcut(event, sc[BrowserShortcutAction.FORWARD.id] ?: BrowserShortcutAction.FORWARD.defaultCombo) -> { if (!activeTab.isHome) webViews[activeTab.id]?.goForward(); true }
                        else -> false
                    }
                }

            val isCurrentHttps = activeTab.isHome || UrlUtils.isSecureUrl(activeTab.url)
            val isCurrentProtectionActive = adBlockEnabled && (
                currentPageHost.isEmpty() || (
                    currentPageHost !in temporaryAdBlockDisabledHosts &&
                        siteConfigs[currentPageHost]?.adBlockEnabled != false
                    )
                )
            val currentSecurityTelemetry = tabSecurityTelemetry[activeTab.id] ?: TabSecurityTelemetry()
            val currentSecurityStatus = resolveSecurityIconStatus(
                isHome = activeTab.isHome,
                isHttps = isCurrentHttps,
                mixedContentCount = currentSecurityTelemetry.mixedContentCount,
                mixedContentBlockedCount = currentSecurityTelemetry.mixedContentBlockedCount,
                sslWarningCount = currentSecurityTelemetry.sslWarningCount,
                isProtectionActive = isCurrentProtectionActive
            )
            val hideBars = !showSearchOverlay && !isSearchBarExpanded && (isFullScreen || (toolbarCustomization.hideToolbarOnScroll && isScrollingDown && !activeTab.isHome && activePanel == ActivePanel.NONE))

            val isFullScreenPanel = activePanel == ActivePanel.SETTINGS ||
                activePanel == ActivePanel.ABOUT ||
                activePanel == ActivePanel.DOWNLOADS
            Scaffold(
                modifier = rootModifier,
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (!hideBars && !isFullScreenPanel && (activePanel == ActivePanel.NONE || isExpandedWidth)) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (toolbarCustomization.enableTabBar) {
                                BrowserTabBar(
                                    tabs = tabs,
                                    activeTabId = activeTab.id,
                                    onSelectTab = { id ->
                                        if (splitState.active) {
                                            splitState = if (splitState.containsTab(id)) {
                                                splitState.focusTabIfPresent(id)
                                            } else {
                                                SplitScreenState()
                                            }
                                        }
                                        if (activeTab.id != id) {
                                            captureTabPreview(activeTab)
                                        }
                                        activeTabId = id
                                        autofillPrompt = null
                                        isScrollingDown = false
                                        webViews[id]?.let { autoScanPageMedia(it, id) } ?: run { pageDetectedMedia = emptyList() }
                                    },
                                    onCloseTab = { closeTabInternal(it) },
                                    onNewTab = { createNewTab(false) }
                                )
                            }
                            when (toolbarStyle) {
                                ToolbarStyle.TOP -> {
                                    BreezeCombinedToolbar(
                                        currentUrl = activeTab.url,
                                        currentTitle = activeTab.title,
                                        isHome = activeTab.isHome,
                                        isLoading = activeTab.isLoading,
                                        progress = activeTab.progress,
                                        isIncognito = activeTab.isIncognito,
                                        tabCount = tabs.size,
                                        selectedEngine = searchEngine,
                                        customSearchName = extraSettings.customSearchName,
                                        searchBarDisplayMode = extraSettings.searchBarDisplayMode,
                                        enableTabSwipe = extraSettings.swipeToSwitchTabs,
                                        swipeAction = extraSettings.searchBarSwipeAction,
                                        focusRequestToken = focusSearchToken,
                                        onFocusRequestHandled = { focusSearchToken = 0 },
                                        isAtBottom = false,
                                        detectedMediaCount = liveBadgeCount,
                                        isHttps = isCurrentHttps,
                                        isProtectionActive = isCurrentProtectionActive,
                                        securityStatus = currentSecurityStatus,
                                        onSecurityIconClick = { showSiteInfoDialog = true },
                                        onSearchFocusChanged = { focused ->
                                            if (focused && !isProfileLockGateVisible) {
                                                isSearchBarExpanded = true
                                                showSearchOverlay = true
                                            } else if (!focused && isSearchBarExpanded && focusSearchToken == 0) {
                                                closeSearchMode()
                                            }
                                        },
                                        onSearchQueryChanged = { q -> searchLiveQuery = q },
                                        onSelectEngine = { e -> searchEngine = e; store.saveSearchEngine(e) },
                                        onSubmitQuery = { query ->
                                            closeSearchMode()
                                            navigateActiveTab(query)
                                        },
                                        onOpenSearchOverlay = null,
                                        isSearchExpanded = isSearchBarExpanded,
                                        externalClearFocusToken = searchClearFocusToken,
                                        externalQueryOverride = searchQueryOverride,
                                        externalQueryOverrideToken = searchQueryOverrideToken,
                                        onMicClick = {
                                            closeSearchMode()
                                            launchVoiceSearch()
                                        },
                                        onIncognitoClick = {
                                            toggleIncognitoInPlace()
                                        },
                                        onMediaGrabberClick = { openMediaGrabberPopup() },
                                        onHomeClick = { goHome() },
                                        onTabCountClick = {
                                            captureTabPreview(activeTab)
                                            showTabManager = true
                                        },
                                        overflowMenuContent = { _, _ -> },
                                        menuExpanded = overflowExpanded,
                                        onMenuClick = { overflowExpanded = true },
                                        onMenuDismiss = { overflowExpanded = false },
                                        onSwipePrevTab = {
                                            if (tabs.size > 1) animateMomentumTabSwitch(-1, 1)
                                        },
                                        onSwipeNextTab = {
                                            if (tabs.size > 1) animateMomentumTabSwitch(1, 1)
                                        },
                                        onMomentumSwipeTab = { dir, steps ->
                                            animateMomentumTabSwitch(dir, steps)
                                        },
                                        onSwipeBack = {
                                            if (!activeTab.isHome) {
                                                animatePageSwipe(-1) {
                                                    performBrowserBack(activeTab)
                                                }
                                            }
                                        },
                                        onSwipeForward = {
                                            if (!activeTab.isHome) {
                                                val wv = webViews[activeTab.id]
                                                if (wv?.canGoForward() == true) {
                                                    animatePageSwipe(1) { wv.goForward() }
                                                }
                                            }
                                        },
                                        onToolbarLongPress = { runToolbarLongPressAction() },
                                        assignedLongPressIcons = assignedToolbarLongPressIcons,
                                        onIconLongPress = { runToolbarIconLongPress(it) },
                                        toolbarCustomization = toolbarCustomization,
                                        canGoBack = activeTab.canGoBack || activeTab.openerTabId != null || activeTab.parentTabId != null || activeTab.isPopupChild,
                                        canGoForward = activeTab.canGoForward,
                                        onBackClick = {
                                            if (!activeTab.isHome) performBrowserBack(activeTab)
                                        },
                                        onForwardClick = { if (!activeTab.isHome) webViews[activeTab.id]?.goForward() },
                                        onDownloadsClick = { activePanel = ActivePanel.DOWNLOADS },
                                        onSavePageClick = { saveCurrentPageOffline() },
                                        onHistoryClick = { activePanel = ActivePanel.HISTORY },
                                        onNewTabClick = { createNewTab(activeTab.isIncognito) },
                                        onReloadClick = { if (!activeTab.isHome) webViews[activeTab.id]?.reload() },
                                        onToggleFavoriteClick = { toggleFavoriteCurrentPage(activeTab) },
                                        isCurrentFavorite = !activeTab.isHome && favorites.any { it.url == activeTab.url }
                                    )
                                }
                                ToolbarStyle.BOTH -> {
                                    BreezeSplitTopToolbar(
                                        currentUrl = activeTab.url,
                                        currentTitle = activeTab.title,
                                        isHome = activeTab.isHome,
                                        isLoading = activeTab.isLoading,
                                        progress = activeTab.progress,
                                        isIncognito = activeTab.isIncognito,
                                        selectedEngine = searchEngine,
                                        customSearchName = extraSettings.customSearchName,
                                        searchBarDisplayMode = extraSettings.searchBarDisplayMode,
                                        enableTabSwipe = extraSettings.swipeToSwitchTabs,
                                        swipeAction = extraSettings.searchBarSwipeAction,
                                        focusRequestToken = focusSearchToken,
                                        onFocusRequestHandled = { focusSearchToken = 0 },
                                        detectedMediaCount = liveBadgeCount,
                                        isHttps = isCurrentHttps,
                                        isProtectionActive = isCurrentProtectionActive,
                                        securityStatus = currentSecurityStatus,
                                        onSecurityIconClick = { showSiteInfoDialog = true },
                                        onSearchFocusChanged = { focused ->
                                            if (focused && !isProfileLockGateVisible) {
                                                isSearchBarExpanded = true
                                                showSearchOverlay = true
                                            } else if (!focused && isSearchBarExpanded && focusSearchToken == 0) {
                                                closeSearchMode()
                                            }
                                        },
                                        onSearchQueryChanged = { q -> searchLiveQuery = q },
                                        onSelectEngine = { e -> searchEngine = e; store.saveSearchEngine(e) },
                                        onSubmitQuery = { query ->
                                            closeSearchMode()
                                            navigateActiveTab(query)
                                        },
                                        onOpenSearchOverlay = null,
                                        isSearchExpanded = isSearchBarExpanded,
                                        externalClearFocusToken = searchClearFocusToken,
                                        externalQueryOverride = searchQueryOverride,
                                        externalQueryOverrideToken = searchQueryOverrideToken,
                                        onMicClick = {
                                            closeSearchMode()
                                            launchVoiceSearch()
                                        },
                                        onIncognitoClick = {
                                            toggleIncognitoInPlace()
                                        },
                                        onMediaGrabberClick = { openMediaGrabberPopup() },
                                        onHomeClick = { goHome() },
                                        onSwipePrevTab = {
                                            if (tabs.size > 1) animateMomentumTabSwitch(-1, 1)
                                        },
                                        onSwipeNextTab = {
                                            if (tabs.size > 1) animateMomentumTabSwitch(1, 1)
                                        },
                                        onMomentumSwipeTab = { dir, steps ->
                                            animateMomentumTabSwitch(dir, steps)
                                        },
                                        onSwipeBack = {
                                            if (!activeTab.isHome) {
                                                animatePageSwipe(-1) {
                                                    performBrowserBack(activeTab)
                                                }
                                            }
                                        },
                                        onSwipeForward = {
                                            if (!activeTab.isHome) {
                                                val wv = webViews[activeTab.id]
                                                if (wv?.canGoForward() == true) {
                                                    animatePageSwipe(1) { wv.goForward() }
                                                }
                                            }
                                        },
                                        onToolbarLongPress = { runToolbarLongPressAction() },
                                        assignedLongPressIcons = assignedToolbarLongPressIcons,
                                        onIconLongPress = { runToolbarIconLongPress(it) },
                                        toolbarCustomization = toolbarCustomization,
                                        canGoBack = activeTab.canGoBack || activeTab.openerTabId != null || activeTab.parentTabId != null || activeTab.isPopupChild,
                                        canGoForward = activeTab.canGoForward,
                                        onBackClick = {
                                            if (!activeTab.isHome) performBrowserBack(activeTab)
                                        },
                                        onForwardClick = { if (!activeTab.isHome) webViews[activeTab.id]?.goForward() },
                                        onDownloadsClick = { activePanel = ActivePanel.DOWNLOADS },
                                        onSavePageClick = { saveCurrentPageOffline() },
                                        onHistoryClick = { activePanel = ActivePanel.HISTORY },
                                        onNewTabClick = { createNewTab(activeTab.isIncognito) },
                                        onReloadClick = { if (!activeTab.isHome) webViews[activeTab.id]?.reload() },
                                        onToggleFavoriteClick = { toggleFavoriteCurrentPage(activeTab) },
                                        isCurrentFavorite = !activeTab.isHome && favorites.any { it.url == activeTab.url }
                                    )
                                }
                                ToolbarStyle.BOTTOM -> Unit
                            }
                            if (showFindBar && !activeTab.isHome) {
                                FindInPageBar(
                                    query = findQuery,
                                    activeMatchIndex = findActiveMatch,
                                    totalMatches = findTotalMatches,
                                    onQueryChange = { q ->
                                        findQuery = q
                                        if (q.isEmpty()) {
                                            findActiveMatch = 0; findTotalMatches = 0
                                            webViews[activeTab.id]?.clearMatches()
                                        } else webViews[activeTab.id]?.findAllAsync(q)
                                    },
                                    onFindNext = { webViews[activeTab.id]?.findNext(true) },
                                    onFindPrevious = { webViews[activeTab.id]?.findNext(false) },
                                    onClose = {
                                        showFindBar = false; findQuery = ""; findActiveMatch = 0; findTotalMatches = 0
                                        webViews[activeTab.id]?.clearMatches()
                                    }
                                )
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!hideBars && !isFullScreenPanel && (activePanel == ActivePanel.NONE || isExpandedWidth)) {
                        when (toolbarStyle) {
                            ToolbarStyle.BOTTOM -> {
                                BreezeCombinedToolbar(
                                    currentUrl = activeTab.url,
                                    currentTitle = activeTab.title,
                                    isHome = activeTab.isHome,
                                    isLoading = activeTab.isLoading,
                                    progress = activeTab.progress,
                                    isIncognito = activeTab.isIncognito,
                                    tabCount = tabs.size,
                                    selectedEngine = searchEngine,
                                    customSearchName = extraSettings.customSearchName,
                                    searchBarDisplayMode = extraSettings.searchBarDisplayMode,
                                    enableTabSwipe = extraSettings.swipeToSwitchTabs,
                                    swipeAction = extraSettings.searchBarSwipeAction,
                                    focusRequestToken = focusSearchToken,
                                    onFocusRequestHandled = { focusSearchToken = 0 },
                                    isAtBottom = true,
                                    detectedMediaCount = liveBadgeCount,
                                    isHttps = isCurrentHttps,
                                    isProtectionActive = isCurrentProtectionActive,
                                    securityStatus = currentSecurityStatus,
                                    onSecurityIconClick = { showSiteInfoDialog = true },
                                    onSearchFocusChanged = { focused ->
                                        if (focused && !isProfileLockGateVisible) {
                                            isSearchBarExpanded = true
                                            showSearchOverlay = true
                                        } else if (!focused && isSearchBarExpanded && focusSearchToken == 0) {
                                            closeSearchMode()
                                        }
                                    },
                                    onSearchQueryChanged = { q -> searchLiveQuery = q },
                                    onSelectEngine = { e -> searchEngine = e; store.saveSearchEngine(e) },
                                    onSubmitQuery = { query ->
                                        closeSearchMode()
                                        navigateActiveTab(query)
                                    },
                                    onOpenSearchOverlay = null,
                                    isSearchExpanded = isSearchBarExpanded,
                                    externalClearFocusToken = searchClearFocusToken,
                                    externalQueryOverride = searchQueryOverride,
                                    externalQueryOverrideToken = searchQueryOverrideToken,
                                    onMicClick = {
                                        closeSearchMode()
                                        launchVoiceSearch()
                                    },
                                    onIncognitoClick = {
                                        toggleIncognitoInPlace()
                                    },
                                    onMediaGrabberClick = { openMediaGrabberPopup() },
                                    onHomeClick = { goHome() },
                                    onTabCountClick = {
                                        captureTabPreview(activeTab)
                                        showTabManager = true
                                    },
                                    overflowMenuContent = { _, _ -> },
                                    menuExpanded = overflowExpanded,
                                    onMenuClick = { overflowExpanded = true },
                                    onMenuDismiss = { overflowExpanded = false },
                                    onSwipePrevTab = {
                                        if (tabs.size > 1) animateMomentumTabSwitch(-1, 1)
                                    },
                                    onSwipeNextTab = {
                                        if (tabs.size > 1) animateMomentumTabSwitch(1, 1)
                                    },
                                    onMomentumSwipeTab = { dir, steps ->
                                        animateMomentumTabSwitch(dir, steps)
                                    },
                                    onSwipeBack = {
                                        if (!activeTab.isHome) {
                                            animatePageSwipe(-1) {
                                                performBrowserBack(activeTab)
                                            }
                                        }
                                    },
                                    onSwipeForward = {
                                        if (!activeTab.isHome) {
                                            val wv = webViews[activeTab.id]
                                            if (wv?.canGoForward() == true) {
                                                animatePageSwipe(1) { wv.goForward() }
                                            }
                                        }
                                    },
                                    onToolbarLongPress = { runToolbarLongPressAction() },
                                    assignedLongPressIcons = assignedToolbarLongPressIcons,
                                    onIconLongPress = { runToolbarIconLongPress(it) },
                                    toolbarCustomization = toolbarCustomization,
                                    canGoBack = activeTab.canGoBack || activeTab.openerTabId != null || activeTab.parentTabId != null || activeTab.isPopupChild,
                                    canGoForward = activeTab.canGoForward,
                                    onBackClick = {
                                        if (!activeTab.isHome) performBrowserBack(activeTab)
                                    },
                                    onForwardClick = { if (!activeTab.isHome) webViews[activeTab.id]?.goForward() },
                                    onDownloadsClick = { activePanel = ActivePanel.DOWNLOADS },
                                    onSavePageClick = { saveCurrentPageOffline() },
                                    onHistoryClick = { activePanel = ActivePanel.HISTORY },
                                    onNewTabClick = { createNewTab(activeTab.isIncognito) },
                                    onReloadClick = { if (!activeTab.isHome) webViews[activeTab.id]?.reload() },
                                    onToggleFavoriteClick = { toggleFavoriteCurrentPage(activeTab) },
                                    isCurrentFavorite = !activeTab.isHome && favorites.any { it.url == activeTab.url }
                                )
                            }
                            ToolbarStyle.BOTH -> {
                                if (!showSearchOverlay && !isSearchBarExpanded) {
                                BreezeSplitBottomToolbar(
                                    canGoBack = activeTab.canGoBack || activeTab.openerTabId != null || activeTab.parentTabId != null || activeTab.isPopupChild,
                                    canGoForward = activeTab.canGoForward,
                                    isHome = activeTab.isHome,
                                    isIncognito = activeTab.isIncognito,
                                    tabCount = tabs.size,
                                    onBackClick = {
                                        if (!activeTab.isHome) performBrowserBack(activeTab)
                                    },
                                    onForwardClick = { if (!activeTab.isHome) webViews[activeTab.id]?.goForward() },
                                    onHomeClick = { goHome() },
                                    onTabCountClick = {
                                        captureTabPreview(activeTab)
                                        showTabManager = true
                                    },
                                    menuExpanded = overflowExpanded,
                                    onMenuClick = { overflowExpanded = true },
                                    onMenuDismiss = { overflowExpanded = false },
                                    overflowMenuContent = { _, _ -> },
                                    assignedLongPressIcons = assignedToolbarLongPressIcons,
                                    onIconLongPress = { runToolbarIconLongPress(it) }
                                )
                                }
                            }
                            ToolbarStyle.TOP -> Unit
                        }
                    }
                }
            ) { innerPadding ->
                val mainContent: @Composable () -> Unit = {
                    if (activeTab.isHome) {
                        HomePage(
                            widthSizeClass = windowSizeClass.widthSizeClass,
                            isIncognito = activeTab.isIncognito,
                            selectedEngine = searchEngine,
                            customSearchName = extraSettings.customSearchName,
                            favorites = favorites,
                            recentActivity = if (activeTab.isIncognito) emptyList() else history,
                            homeCustomization = homeCustomization,
                            swipeDownToSearchEnabled = !isProfileLockGateVisible && extraSettings.swipeDownToSearchHome,
                            focusSearchToken = homeFocusSearchToken,
                            profileKey = activeProfile.id,
                            wallpaperPath = activeProfile.wallpaperPath,
                            wallpaperPreset = activeProfile.wallpaperPreset,
                            isDarkTheme = effectiveDarkTheme,
                            onToggleTheme = { cycleThemeMode() },
                            onOpenHomeCustomization = {
                                openSettingsAt(
                                    section = SettingsSection.CUSTOMIZATION,
                                    customSub = CustomizationSubSection.HOME_PAGE
                                )
                            },
                            onSelectEngine = { e -> searchEngine = e; store.saveSearchEngine(e) },
                            onSubmitSearch = { navigateActiveTab(it) },
                            onOpenSearchOverlay = {
                                openSearchMode("")
                            },
                            onSwipeDownToSearch = {
                                if (activeTab.isHome) {
                                    openSearchMode("")
                                }
                            },
                            onMicClick = { launchVoiceSearch() },
                            onLensClick = { navigateActiveTab("https://lens.google.com") },
                            onDownloadsClick = { activePanel = ActivePanel.DOWNLOADS },
                            onVideoPlayerClick = { showVideoLauncherDialog = true },
                            onSettingsClick = { openSettingsAt(null, false) },
                            onBookmarksClick = { activePanel = ActivePanel.BOOKMARKS },
                            onHistoryClick = { activePanel = ActivePanel.HISTORY },
                            onIncognitoClick = { toggleIncognitoMode() },
                            onSavedPagesClick = { activePanel = ActivePanel.SAVED_PAGES },
                            onAdBlockerClick = { openSettingsAt(SettingsSection.AD_BLOCKING, false) },
                            onNewTabClick = { createNewTab(false) },
                            onFavoriteClick = { navigateActiveTab(it.url) },
                            onAddFavoriteClick = { editingFavorite = null; showFavoriteDialog = true },
                            onEditFavorite = { site -> editingFavorite = site; showFavoriteDialog = true },
                            onDeleteFavorite = { site ->
                                favorites.removeAll { it.id == site.id }
                                store.saveFavorites(favorites)
                                showMessage("Removed ${site.title}")
                            },
                            onSaveFavorite = { site ->
                                if (bookmarks.any { it.url == site.url }) {
                                    showMessage("${site.title} is already saved")
                                } else {
                                    bookmarks.add(0, BookmarkItem(store.nextId(), site.title, site.url, System.currentTimeMillis()))
                                    store.saveBookmarks(bookmarks)
                                    showMessage("Saved ${site.title} to Bookmarks")
                                }
                            },
                            onRecentItemClick = { navigateActiveTab(it.url) },
                            onSeeAllHistoryClick = { activePanel = ActivePanel.HISTORY },
                            availableUpdateVersion = updateState.visibleUpdatePillVersion,
                            onUpdatePillClick = { AppUpdateManager.openUpdateSheet() }
                        )
                    } else {
                        var webViewRetryTick by remember(activeTab.id) { mutableIntStateOf(0) }
                        val wv = remember(activeTab.id, webViews[activeTab.id], webViewRetryTick) {
                            getOrCreateWebView(activeTab)
                        }
                        if (wv == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "Web page couldn't start",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Text(
                                            text = webViewInitError?.takeIf { it.isNotBlank() }
                                                ?: "Android System WebView is still starting up. Tap Retry to reload this page.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            OutlinedButton(onClick = { goHome() }) {
                                                Text("Home")
                                            }
                                            Button(onClick = {
                                                webViewInitError = null
                                                webViewRetryTick++
                                            }) {
                                                Text("Retry")
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                        val hostKey = UrlUtils.canonicalHost(activeTab.url)
                        val detectedSearch = remember(
                            activeTab.url,
                            extraSettings.searchEnginePillEnabled,
                            extraSettings.customSearchUrlTemplate
                        ) {
                            if (extraSettings.searchEnginePillEnabled) {
                                UrlUtils.detectSearchPage(activeTab.url, extraSettings.customSearchUrlTemplate)
                            } else {
                                null
                            }
                        }
                        LaunchedEffect(activeTab.id) {
                            focusSearchToken = 0
                            homeFocusSearchToken = 0
                        }
                        val density = LocalDensity.current
                        val refreshTriggerPx = remember(density) { with(density) { 78.dp.toPx() } }
                        val refreshMaxPx = remember(density) { with(density) { 128.dp.toPx() } }
                        LaunchedEffect(activeTab.isLoading) {
                            if (!activeTab.isLoading && webPullRefreshing) {
                                webPullRefreshing = false
                            }
                        }
                        @SuppressLint("ClickableViewAccessibility")
                        DisposableEffect(wv, activeTab.id) {
                            var startX = 0f
                            var startY = 0f
                            var eligible = false
                            var pulling = false
                            val touchListener = android.view.View.OnTouchListener { view, event ->
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN -> {
                                        startX = event.x
                                        startY = event.y
                                        eligible = view.scrollY <= 2 && !showElementPicker && !webPullRefreshing
                                        pulling = false
                                    }
                                    MotionEvent.ACTION_MOVE -> {
                                        if (eligible && view.scrollY <= 2) {
                                            val dy = event.y - startY
                                            val dx = kotlin.math.abs(event.x - startX)
                                            if (dy > 28f && dy > dx * 1.4f) {
                                                pulling = true
                                                webPullOffsetPx = ((dy - 28f) * 0.55f).coerceIn(0f, refreshMaxPx)
                                            } else if (pulling && dy <= 0f) {
                                                pulling = false
                                                webPullOffsetPx = 0f
                                            }
                                        } else if (pulling) {
                                            pulling = false
                                            webPullOffsetPx = 0f
                                        }
                                    }
                                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                        if (pulling && webPullOffsetPx >= refreshTriggerPx) {
                                            webPullRefreshing = true
                                            BreezeSoundEffects.play(context, BreezeSoundEvent.PAGE_SWIPE_REFRESH)
                                            wv.reload()
                                        }
                                        pulling = false
                                        eligible = false
                                        webPullOffsetPx = 0f
                                    }
                                }
                                false
                            }
                            wv.setOnTouchListener(touchListener)
                            onDispose {
                                wv.setOnTouchListener(null)
                                webPullOffsetPx = 0f
                                webPullRefreshing = false
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { webViewportSize = it }
                        ) {
                            key(activeTab.id) {
                                AndroidView(
                                    factory = {
                                        runCatching { (wv.parent as? android.view.ViewGroup)?.removeView(wv) }
                                        wv
                                    },
                                    update = { view ->
                                        val tabUrl = activeTab.url.trim()
                                        if (view.url.isNullOrBlank() &&
                                            tabUrl.isNotBlank() &&
                                            !tabUrl.equals("about:blank", ignoreCase = true) &&
                                            activeTab.id !in pendingPopupTransportTabIds &&
                                            tabUrl !in handledDownloadUrls &&
                                            autoLoadedTabUrlMap[activeTab.id] != tabUrl
                                        ) {
                                            autoLoadedTabUrlMap[activeTab.id] = tabUrl
                                            runCatching {
                                                val host = UrlUtils.canonicalHost(tabUrl)
                                                WebViewPrivacyManager.applyWebViewSettings(
                                                    view, activeProfile.id, activeTab.isIncognito, host
                                                )
                                                val navHeaders = WebViewPrivacyManager.engine
                                                    .buildNavigationHeadersForUrl(tabUrl, activeTab.isIncognito)
                                                if (navHeaders.isNotEmpty()) {
                                                    WebViewPrivacyManager.engine.recordSignalsSent(navHeaders.size)
                                                    view.loadUrl(tabUrl, navHeaders)
                                                } else {
                                                    view.loadUrl(tabUrl)
                                                }
                                            }.onFailure { err ->
                                                CrashDiagnosticsLogger.logError("WebView", "update loadUrl failed", err)
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            // Swipe-down-to-refresh indicator (strictly separate from Homepage swipe-to-search)
                            if (webPullOffsetPx > 6f || webPullRefreshing) {
                                val progress = (webPullOffsetPx / refreshTriggerPx).coerceIn(0f, 1f)
                                val indicatorY = if (webPullRefreshing) 54.dp else with(density) { (webPullOffsetPx * 0.72f).toDp() }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shadowElevation = 6.dp,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .offset(y = indicatorY)
                                        .size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (webPullRefreshing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(22.dp),
                                                strokeWidth = 2.5.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = "Pull to refresh",
                                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f + 0.6f * progress),
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .graphicsLayer { rotationZ = progress * 270f }
                                            )
                                        }
                                    }
                                }
                            }
                            if (showElementPicker && hostKey.isNotBlank()) {
                                ElementPickerOverlay(
                                    host = hostKey,
                                    pickerState = pickerState,
                                    existingRulesForHost = elementRules.filter { it.host == hostKey },
                                    onTapNormalized = { nx, ny -> BreezeWebViewFactory.selectElementAtNormalized(wv, nx, ny) },
                                    onDepthChange = { depth -> BreezeWebViewFactory.setPickerDepth(wv, depth) },
                                    onTogglePreview = { hidden -> BreezeWebViewFactory.setPickerPreview(wv, hidden) },
                                    onUndo = { BreezeWebViewFactory.pickerUndo(wv) },
                                    onRedo = { BreezeWebViewFactory.pickerRedo(wv) },
                                    onSaveRules = { selectors ->
                                        val (merged, _) = mergeUniqueBlockedElementRules(
                                            existingRules = elementRules,
                                            host = hostKey,
                                            selectors = selectors,
                                            nowMs = System.currentTimeMillis(),
                                            idProvider = { "el_${store.nextId()}" }
                                        )
                                        elementRules.clear()
                                        elementRules.addAll(merged)
                                        store.saveBlockedElementRules(elementRules)
                                        syncEngineSnapshots()
                                        BreezeWebViewFactory.stopElementPicker(wv)
                                        BreezeWebViewFactory.applyBlockedElementsCss(wv, hostKey, elementRules)
                                        showElementPicker = false
                                        pickerState = ElementPickerState()
                                        triggerElementsSavedPill()
                                    },
                                    onScrollPage = { dir ->
                                        BreezeWebViewFactory.scrollPage(wv, dir)
                                    },
                                    onCancel = {
                                        BreezeWebViewFactory.stopElementPicker(wv)
                                        showElementPicker = false
                                        pickerState = ElementPickerState()
                                    }
                                )
                            }

                            // Optional edge-swipe Back / Forward gesture (Default: OFF)
                            if (extraSettings.edgeSwipeBackForward && !showElementPicker) {
                                var leftDrag by remember { mutableFloatStateOf(0f) }
                                var rightDrag by remember { mutableFloatStateOf(0f) }
                                val triggerPx = 110f

                                // Left edge -> Back (<)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .fillMaxHeight()
                                        .width(28.dp)
                                        .pointerInput(activeTab.id) {
                                            detectHorizontalDragGestures(
                                                onDragStart = { leftDrag = 0f },
                                                onHorizontalDrag = { _, dragAmount ->
                                                    leftDrag = (leftDrag + dragAmount).coerceIn(0f, 180f)
                                                },
                                                onDragEnd = {
                                                    if (leftDrag >= triggerPx) {
                                                        performBrowserBack(activeTab)
                                                    }
                                                    leftDrag = 0f
                                                },
                                                onDragCancel = { leftDrag = 0f }
                                            )
                                        }
                                )
                                // Right edge -> Forward (>)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .fillMaxHeight()
                                        .width(28.dp)
                                        .pointerInput(activeTab.id) {
                                            detectHorizontalDragGestures(
                                                onDragStart = { rightDrag = 0f },
                                                onHorizontalDrag = { _, dragAmount ->
                                                    rightDrag = (rightDrag - dragAmount).coerceIn(0f, 180f)
                                                },
                                                onDragEnd = {
                                                    if (rightDrag >= triggerPx && wv.canGoForward()) {
                                                        wv.goForward()
                                                    }
                                                    rightDrag = 0f
                                                },
                                                onDragCancel = { rightDrag = 0f }
                                            )
                                        }
                                )
                                if (leftDrag > 12f) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (leftDrag >= triggerPx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .offset { IntOffset((leftDrag * 0.45f).roundToInt(), 0) }
                                            .size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                                contentDescription = "Back",
                                                tint = if (leftDrag >= triggerPx) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                                if (rightDrag > 12f) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (rightDrag >= triggerPx && wv.canGoForward()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .offset { IntOffset(-(rightDrag * 0.45f).roundToInt(), 0) }
                                            .size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = "Forward",
                                                tint = if (rightDrag >= triggerPx && wv.canGoForward()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            // Floating bottom-center Search Engine Pill (shown only on Search Engine Results Pages)
                            val pillEngines = extraSettings.searchEnginePillOrder
                            AnimatedVisibility(
                                visible = detectedSearch != null &&
                                    pillEngines.isNotEmpty() &&
                                    !showElementPicker &&
                                    activePanel == ActivePanel.NONE &&
                                    !isFullScreen,
                                enter = slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it } +
                                    fadeIn(tween(180, easing = FastOutSlowInEasing)),
                                exit = slideOutVertically(tween(170, easing = FastOutSlowInEasing)) { it } +
                                    fadeOut(tween(140, easing = FastOutSlowInEasing)),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .then(
                                        if (toolbarStyle == ToolbarStyle.TOP || hideBars) {
                                            Modifier.navigationBarsPadding()
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                detectedSearch?.let { search ->
                                    SearchEnginePillBar(
                                        engines = pillEngines,
                                        activeEngine = search.engine,
                                        customSearchName = extraSettings.customSearchName,
                                        onSelectEngine = { targetEngine ->
                                            if (!UrlUtils.isSameSearchProvider(targetEngine, search.engine)) {
                                                val targetUrl = UrlUtils.buildSearchUrlForEngine(
                                                    query = search.query,
                                                    engine = targetEngine,
                                                    customUrlTemplate = extraSettings.customSearchUrlTemplate
                                                )
                                                navigateActiveTab(targetUrl)
                                            }
                                        }
                                    )
                                }
                            }

                            // Field-anchored compact Autofill popup positioned inside visible WebView bounds above IME
                            val promptState = autofillPrompt
                            val matchingCreds = remember(
                                promptState,
                                activeTab.id,
                                activeTab.url,
                                credentials.toList(),
                                activeTab.isHome,
                                activeTab.isIncognito,
                                extraSettings.autofillEnabled,
                                extraSettings.autofillSuggestionsEnabled
                            ) {
                                if (promptState == null ||
                                    promptState.tabId != activeTab.id ||
                                    promptState.pageUrl != activeTab.url ||
                                    activeTab.isHome ||
                                    activeTab.isIncognito ||
                                    !extraSettings.autofillEnabled ||
                                    !extraSettings.autofillSuggestionsEnabled ||
                                    !UrlUtils.isSecureUrl(activeTab.url)
                                ) {
                                    emptyList()
                                } else {
                                    PasswordSecurityHelper.findMatchingCredentials(credentials.toList(), activeTab.url)
                                }
                            }
                            if (promptState != null &&
                                matchingCreds.isNotEmpty() &&
                                activePanel == ActivePanel.NONE &&
                                !showTabManager &&
                                !showSearchOverlay &&
                                !showMediaSheet &&
                                !showNewDownloadDialog &&
                                !showVideoLauncherDialog &&
                                videoSession == null &&
                                !isProfileLockGateVisible
                            ) {
                                val defaultPopupWidthPx = with(density) { 218.dp.roundToPx() }
                                val defaultPopupHeightPx = with(density) { (44 + matchingCreds.take(2).size * 38).dp.roundToPx() }
                                var popupSizePx by remember(promptState.tabId, matchingCreds.size) {
                                    mutableStateOf(IntSize(defaultPopupWidthPx, defaultPopupHeightPx))
                                }
                                val placement = PasswordSecurityHelper.computeAutofillPlacement(
                                    containerWidthPx = webViewportSize.width,
                                    containerHeightPx = webViewportSize.height,
                                    popupWidthPx = popupSizePx.width.takeIf { it > 0 } ?: defaultPopupWidthPx,
                                    popupHeightPx = popupSizePx.height.takeIf { it > 0 } ?: defaultPopupHeightPx,
                                    anchor = promptState.anchor,
                                    topClearancePx = with(density) { 8.dp.roundToPx() },
                                    bottomClearancePx = with(density) { 8.dp.roundToPx() },
                                    edgeMarginPx = with(density) { 10.dp.roundToPx() },
                                    gapPx = with(density) { 6.dp.roundToPx() }
                                )
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    tonalElevation = 4.dp,
                                    shadowElevation = 6.dp,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .offset { IntOffset(placement.xPx, placement.yPx) }
                                        .onSizeChanged { popupSizePx = it }
                                        .widthIn(min = 168.dp, max = 236.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "Autofill",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .clickable { autofillPrompt = null },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Dismiss autofill",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        matchingCreds.take(2).forEach { cred ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .minimumInteractiveComponentSize()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        val fillAction = {
                                                            webViews[activeTab.id]?.let { targetWv ->
                                                                BreezeWebViewFactory.fillCredentials(targetWv, cred.username, cred.password)
                                                                autofilledTabs[activeTab.id] = true
                                                                showMessage("Filled login for ${cred.username}")
                                                            }
                                                            autofillPrompt = null
                                                        }
                                                        if (extraSettings.autofillRequireBiometric) {
                                                            when (passwordUnlockMethod) {
                                                                PasswordUnlockMethod.CUSTOM_PIN -> {
                                                                    autofillPinCred = cred
                                                                    autofillPinTabId = activeTab.id
                                                                    autofillPrompt = null
                                                                }
                                                                PasswordUnlockMethod.DEVICE_AUTH -> {
                                                                    ProfileAuthHelper.authenticate(
                                                                        context = context,
                                                                        title = "Autofill Password",
                                                                        subtitle = "Unlock to fill ${cred.username} on ${cred.host}",
                                                                        onLaunchLegacyIntent = { intent ->
                                                                            pendingAutofillCred = cred
                                                                            legacyAutofillAuthLauncher.launch(intent)
                                                                        },
                                                                        onSuccess = fillAction,
                                                                        onError = { msg -> showMessage(msg) }
                                                                    )
                                                                }
                                                                PasswordUnlockMethod.NONE -> {
                                                                    if (ProfileAuthHelper.isDeviceSecure(context)) {
                                                                        ProfileAuthHelper.authenticate(
                                                                            context = context,
                                                                            title = "Autofill Password",
                                                                            subtitle = "Unlock to fill ${cred.username} on ${cred.host}",
                                                                            onLaunchLegacyIntent = { intent ->
                                                                                pendingAutofillCred = cred
                                                                                legacyAutofillAuthLauncher.launch(intent)
                                                                            },
                                                                            onSuccess = fillAction,
                                                                            onError = { msg -> showMessage(msg) }
                                                                        )
                                                                    } else {
                                                                        showMessage("Set up a browser PIN or phone lock in Password Manager settings")
                                                                    }
                                                                }
                                                            }
                                                        } else {
                                                            fillAction()
                                                        }
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        text = cred.username.ifBlank { cred.host },
                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Text(
                                                        text = "Fill",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.primary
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

                val settingsPanelContent: @Composable (String) -> Unit = { currentHost ->
                    SettingsPanel(
                            initialSection = settingsInitialSection,
                            initialCustomizationSub = settingsInitialCustomSub,
                            initialSiteSub = settingsInitialSiteSub,
                            initialSiteHost = settingsInitialSiteHost,
                            scrollToGrabber = settingsScrollToGrabber,
                            scrollToVideoPlayer = settingsScrollToVideoPlayer,
                            scrollToTranslate = settingsScrollToTranslate,
                            scrollToAdBlockAlerts = settingsScrollToAdBlockAlerts,
                            scrollToSavedElements = settingsScrollToSavedElements,
                            profiles = profiles,
                            activeProfile = activeProfile,
                            toolbarStyle = toolbarStyle,
                            searchEngine = searchEngine,
                            themeMode = themeMode,
                            useDynamicColor = useDynamicColor,
                            dynamicBgTintEnabled = dynamicBgTintEnabled,
                            dynamicBgTintIntensity = dynamicBgTintIntensity,
                            colorPalette = colorPalette,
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
                            downloadingSubscriptionIds = subscriptionDownloadJobs.keys.toSet(),
                            subscriptionProgressMap = subscriptionDownloadProgress.toMap(),
                            temporaryDisabledAdBlockHosts = temporaryAdBlockDisabledHosts,
                            blockedAdsCount = blockedAdsCount,
                            customFilterDomains = customFilterDomains,
                            currentSiteHost = currentHost,
                            currentSiteConfig = siteConfigs[currentHost],
                            siteConfigs = siteConfigs.toMap(),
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
                            onExportBackupJson = { selectedCategories, onReady ->
                                val hosts = buildSet {
                                    tabs.mapNotNull { UrlUtils.canonicalHost(it.url).takeIf(String::isNotBlank) }.forEach(::add)
                                    history.mapNotNull { UrlUtils.canonicalHost(it.url).takeIf(String::isNotBlank) }.forEach(::add)
                                    bookmarks.mapNotNull { UrlUtils.canonicalHost(it.url).takeIf(String::isNotBlank) }.forEach(::add)
                                }
                                val cookiesJson = if (BackupCategory.COOKIES in selectedCategories) {
                                    BreezeWebViewFactory.exportCookiesJson(hosts, activeProfile.id)
                                } else {
                                    org.json.JSONObject()
                                }
                                if (BackupCategory.WEBSITE_STORAGE in selectedCategories) {
                                    BreezeWebViewFactory.exportLocalStorageForWebViews(webViews.values.toList()) { storageJson ->
                                        val json = store.exportBackupJson(
                                            selectedCategories = selectedCategories,
                                            tabs = tabs.toList(),
                                            tabGroups = tabGroups.toList(),
                                            archivedTabs = archivedTabs.toList(),
                                            archivedGroups = archivedGroups.toList(),
                                            cookiesJson = cookiesJson,
                                            storageJson = storageJson
                                        )
                                        onReady(json)
                                    }
                                } else {
                                    val json = store.exportBackupJson(
                                        selectedCategories = selectedCategories,
                                        tabs = tabs.toList(),
                                        tabGroups = tabGroups.toList(),
                                        archivedTabs = archivedTabs.toList(),
                                        archivedGroups = archivedGroups.toList(),
                                        cookiesJson = cookiesJson,
                                        storageJson = org.json.JSONObject()
                                    )
                                    onReady(json)
                                }
                            },
                            onInspectBackupCategories = { raw -> store.inspectBackupCategories(raw) },
                            onImportBackupJson = { raw, selectedCategories ->
                                val result = store.importBackupJson(raw, selectedCategories)
                                if (result.ok) {
                                    reloadAllStateFromStore()
                                    result.tabGroups?.let {
                                        tabGroups.clear(); tabGroups.addAll(it)
                                    }
                                    result.archivedTabs?.let {
                                        archivedTabs.clear(); archivedTabs.addAll(it)
                                    }
                                    result.archivedGroups?.let {
                                        archivedGroups.clear(); archivedGroups.addAll(it)
                                    }
                                    result.tabs?.takeIf { it.isNotEmpty() }?.let { imported ->
                                        webViews.values.forEach { BreezeWebViewFactory.destroySafely(it) }
                                        webViews.clear()
                                        tabRedirectTrackers.clear()
                                        tabs.clear()
                                        tabs.addAll(imported)
                                        activeTabId = imported.first().id
                                    }
                                    result.cookiesJson?.let { BreezeWebViewFactory.importCookiesJson(it, activeProfile.id) }
                                    result.storageJson?.let {
                                        BreezeWebViewFactory.applyLocalStorageToWebViews(it, webViews.values.toList())
                                    }
                                    webViews.values.forEach { wv ->
                                        BreezeWebViewFactory.applyDataSaverForHost(wv, UrlUtils.canonicalHost(wv.url.orEmpty()))
                                    }
                                }
                                result.ok
                            },
                            onSelectProfile = { switchToProfile(it) },
                            onCreateProfile = {
                                editingProfile = null
                                showProfileEditor = true
                            },
                            onEditProfile = { p ->
                                if (p.isLocked && p.id != activeProfile.id) {
                                    runWithAuth(
                                        title = "Edit ${p.label}",
                                        subtitle = "Verify your phone PIN or fingerprint to edit this locked profile"
                                    ) {
                                        editingProfile = p
                                        showProfileEditor = true
                                    }
                                } else {
                                    editingProfile = p
                                    showProfileEditor = true
                                }
                            },
                            onToggleProfileLock = { p, locked -> toggleProfileLock(p, locked) },
                            onDeleteProfile = { p -> deleteProfileEntry(p) },
                            onSelectToolbarStyle = { s -> toolbarStyle = s; store.saveToolbarStyle(s) },
                            onSelectSearchEngine = { e -> searchEngine = e; store.saveSearchEngine(e) },
                            onSelectThemeMode = { m -> themeMode = m; store.saveThemeMode(m) },
                            onToggleDynamicColor = { e ->
                                useDynamicColor = e
                                store.saveUseDynamicColor(e)
                                if (e && colorPalette == MaterialColorPalette.CUSTOM) {
                                    colorPalette = MaterialColorPalette.LAVENDER
                                    store.saveColorPalette(MaterialColorPalette.LAVENDER)
                                }
                            },
                            onToggleDynamicBgTint = { e -> dynamicBgTintEnabled = e; store.saveDynamicBgTintEnabled(e) },
                            onDynamicBgTintIntensityChange = { v -> dynamicBgTintIntensity = v; store.saveDynamicBgTintIntensity(v) },
                            onSelectColorPalette = { p -> colorPalette = p; store.saveColorPalette(p) },
                            customAccentSeed = customAccentSeed,
                            onUpdateCustomAccentSeed = { seed ->
                                customAccentSeed = seed
                                store.saveCustomAccentSeed(seed)
                                if (useDynamicColor) {
                                    useDynamicColor = false
                                    store.saveUseDynamicColor(false)
                                }
                                colorPalette = MaterialColorPalette.CUSTOM
                                store.saveColorPalette(MaterialColorPalette.CUSTOM)
                            },
                            onToggleForceDarkWeb = { e ->
                                forceDarkWeb = e; store.saveForceDarkWeb(e); syncEngineSnapshots()
                                webViews.values.forEach { BreezeWebViewFactory.applyForceDark(it, e) }
                            },
                            onOpenTextSize = { showTextSizeDialog = true },
                            onToggleGlobalDesktopMode = { e ->
                                globalDesktopMode = e; store.saveGlobalDesktopMode(e)
                                for (i in tabs.indices) tabs[i] = tabs[i].copy(desktopMode = e)
                                store.saveOpenTabs(tabs.toList(), activeTabId)
                                webViews.values.forEach { BreezeWebViewFactory.applyDesktopMode(it, e, reload = true) }
                            },
                            onOpenSavedPages = { activePanel = ActivePanel.SAVED_PAGES },
                            onToggleHttpsOnly = { e -> httpsOnlyMode = e; store.saveHttpsOnlyMode(e); syncEngineSnapshots() },
                            onUpdatePrivacyConfig = { next ->
                                privacyConfig = next
                                store.savePrivacyConfig(next)
                                syncPrivacySnapshotOnly()
                                webViews.forEach { (tabId, wv) ->
                                    val t = tabs.firstOrNull { it.id == tabId }
                                    val host = UrlUtils.canonicalHost(wv.url.orEmpty())
                                    WebViewPrivacyManager.applyWebViewSettings(
                                        webView = wv,
                                        profileId = activeProfile.id,
                                        isIncognito = t?.isIncognito == true,
                                        host = host
                                    )
                                    WebViewPrivacyManager.applyReferrerPolicyJs(
                                        webView = wv,
                                        host = host,
                                        isIncognito = t?.isIncognito == true
                                    )
                                }
                            },
                            onResetPrivacyStats = {
                                WebViewPrivacyManager.engine.resetStats()
                                privacyStats = WebViewPrivacyManager.readStatsSnapshot()
                            },
                            onOpenPasswordsSection = {
                                openSettingsAt(SettingsSection.PASSWORDS, false)
                            },
                            onToggleGlobalJs = { e ->
                                globalJsEnabled = e; store.saveJavaScriptEnabled(e); syncEngineSnapshots()
                                webViews.values.forEach { wv ->
                                    BreezeWebViewFactory.applyJsForHost(wv, UrlUtils.canonicalHost(wv.url.orEmpty()))
                                    wv.reload()
                                }
                            },
                            onToggleAdBlock = { e ->
                                adBlockEnabled = e
                                store.saveAdBlockEnabled(e)
                                syncEngineSnapshots()
                                refreshOpenWebViewsCosmeticCss()
                            },
                            onSelectAdBlockPreset = { nextPreset ->
                                if (nextPreset != adBlockPreset) {
                                    previousAdBlockPreset = adBlockPreset
                                    store.savePreviousAdBlockPreset(adBlockPreset)
                                    adBlockPreset = nextPreset
                                    store.saveAdBlockPreset(nextPreset)
                                    syncEngineSnapshots()
                                    refreshOpenWebViewsCosmeticCss()
                                    showMessage("Ad blocking preset: ${nextPreset.title}")
                                }
                            },
                            onRestorePreviousAdBlockPreset = {
                                val prev = previousAdBlockPreset
                                if (prev != null && prev != adBlockPreset) {
                                    val discarded = adBlockPreset
                                    adBlockPreset = prev
                                    previousAdBlockPreset = discarded
                                    store.saveAdBlockPreset(prev)
                                    store.savePreviousAdBlockPreset(discarded)
                                    syncEngineSnapshots()
                                    refreshOpenWebViewsCosmeticCss()
                                    showMessage("Restored ${prev.title} preset")
                                }
                            },
                            onUpdateAdBlockCustomConfig = { updatedCfg ->
                                adBlockCustomConfig = updatedCfg
                                store.saveAdBlockCustomConfig(updatedCfg)
                                syncEngineSnapshots(asyncCompile = true)
                                refreshOpenWebViewsCosmeticCss()
                            },
                            onToggleRemoteSubscription = { subId, enabled ->
                                val nextList = remoteSubscriptions.map {
                                    if (it.id == subId) it.copy(enabled = enabled) else it
                                }
                                remoteSubscriptions = nextList
                                store.saveRemoteSubscriptions(nextList)
                                val target = nextList.firstOrNull { it.id == subId }
                                if (enabled && target != null) {
                                    if (target.lastUpdatedMs == 0L && !adBlockCache.hasCurrent(subId)) {
                                        runSubscriptionUpdates(targetId = subId)
                                    } else if (subId !in cachedSubscriptionRules) {
                                        scope.launch {
                                            val rules = withContext(Dispatchers.IO) { adBlockCache.loadCachedRules(subId) }
                                            if (rules.isNotEmpty() && remoteSubscriptions.any { it.id == subId && it.enabled }) {
                                                cachedSubscriptionRules[subId] = rules
                                            }
                                            syncEngineSnapshots(asyncCompile = true)
                                            refreshOpenWebViewsCosmeticCss()
                                        }
                                    } else {
                                        syncEngineSnapshots(asyncCompile = true)
                                        refreshOpenWebViewsCosmeticCss()
                                    }
                                } else {
                                    // Cancel only the disabled filter's in-flight download without affecting other active downloads.
                                    subscriptionDownloadJobs.remove(subId)?.cancel()
                                    subscriptionDownloadProgress.remove(subId)
                                    syncEngineSnapshots(asyncCompile = true)
                                    refreshOpenWebViewsCosmeticCss()
                                }
                            },
                            onUpdateRemoteSubscription = { subId ->
                                runSubscriptionUpdates(targetId = subId)
                            },
                            onUpdateAllSubscriptions = {
                                runSubscriptionUpdates(onlyEnabled = true)
                            },
                            onEnableAllSubscriptions = {
                                val nextList = remoteSubscriptions.map { it.copy(enabled = true) }
                                remoteSubscriptions = nextList
                                store.saveRemoteSubscriptions(nextList)
                                val cachedToLoad = nextList.filter { it.id !in cachedSubscriptionRules && adBlockCache.hasCurrent(it.id) }
                                if (cachedToLoad.isNotEmpty()) {
                                    scope.launch {
                                        val loadedRules = withContext(Dispatchers.IO) {
                                            cachedToLoad.mapNotNull { sub ->
                                                val rules = adBlockCache.loadCachedRules(sub.id)
                                                if (rules.isNotEmpty()) sub.id to rules else null
                                            }
                                        }
                                        loadedRules.forEach { (id, rules) ->
                                            if (remoteSubscriptions.any { it.id == id && it.enabled }) {
                                                cachedSubscriptionRules[id] = rules
                                            }
                                        }
                                        syncEngineSnapshots(asyncCompile = true)
                                        refreshOpenWebViewsCosmeticCss()
                                    }
                                } else {
                                    syncEngineSnapshots(asyncCompile = true)
                                    refreshOpenWebViewsCosmeticCss()
                                }
                                runSubscriptionUpdates(onlyEnabled = true, onlyMissing = true)
                            },
                            onAddCustomSubscriptionUrl = { name, rawUrl ->
                                if (FilterSubscriptionManager.isValidSubscriptionUrl(rawUrl)) {
                                    val nextSub = AdBlockSubscriptionSource(
                                        id = "url_${store.nextId()}",
                                        name = name.trim().ifBlank { "Custom Filter List" },
                                        enabled = true,
                                        url = rawUrl.trim(),
                                        isBuiltIn = false,
                                        regionLabel = "Custom URL"
                                    )
                                    remoteSubscriptions = remoteSubscriptions + nextSub
                                    store.saveRemoteSubscriptions(remoteSubscriptions)
                                    runSubscriptionUpdates(targetId = nextSub.id)
                                } else {
                                    showMessage("Enter a valid https:// filter list URL")
                                }
                            },
                            onRemoveRemoteSubscription = { subId ->
                                val target = remoteSubscriptions.firstOrNull { it.id == subId }
                                if (target != null && !target.isBuiltIn) {
                                    subscriptionDownloadJobs.remove(subId)?.cancel()
                                    subscriptionDownloadProgress.remove(subId)
                                    remoteSubscriptions = remoteSubscriptions.filterNot { it.id == subId }
                                    cachedSubscriptionRules.remove(subId)
                                    store.saveRemoteSubscriptions(remoteSubscriptions)
                                    scope.launch(Dispatchers.IO) { adBlockCache.deleteSnapshot(subId) }
                                    syncEngineSnapshots(asyncCompile = true)
                                    refreshOpenWebViewsCosmeticCss()
                                }
                            },
                            onRollbackRemoteSubscription = { subId ->
                                scope.launch {
                                    val restored = withContext(Dispatchers.IO) {
                                        adBlockCache.rollbackToPrevious(subId)
                                    }
                                    if (restored != null) {
                                        cachedSubscriptionRules[subId] = restored
                                        val hasMoreBak = withContext(Dispatchers.IO) { adBlockCache.hasRollback(subId) }
                                        remoteSubscriptions = remoteSubscriptions.map { sub ->
                                            if (sub.id == subId) {
                                                sub.copy(
                                                    lastUpdatedMs = if (sub.previousUpdatedMs > 0L) sub.previousUpdatedMs else sub.lastUpdatedMs,
                                                    validRuleCount = restored.size,
                                                    lastError = null,
                                                    hasRollbackSnapshot = hasMoreBak
                                                )
                                            } else sub
                                        }
                                        store.saveRemoteSubscriptions(remoteSubscriptions)
                                        syncEngineSnapshots(asyncCompile = true)
                                        refreshOpenWebViewsCosmeticCss()
                                        showMessage("Rolled back to last valid snapshot")
                                    } else {
                                        showMessage("No previous snapshot available")
                                    }
                                }
                            },
                            onResumeTemporaryDisabledSite = { host ->
                                temporaryAdBlockDisabledHosts = temporaryAdBlockDisabledHosts - host
                                syncEngineSnapshots()
                                refreshOpenWebViewsCosmeticCss()
                                showMessage("Resumed ad blocking on $host")
                            },
                            onResetFilterConfig = {
                                scope.launch {
                                    subscriptionDownloadJobs.values.forEach { it.cancel() }
                                    subscriptionDownloadJobs.clear()
                                    subscriptionDownloadProgress.clear()
                                    withContext(Dispatchers.IO) { adBlockCache.clearAll() }
                                    cachedSubscriptionRules.clear()
                                    temporaryAdBlockDisabledHosts = emptySet()
                                    dismissedAntiAdblockHosts.clear()
                                    AdBlocker.resetVerifiedStats()
                                    store.resetAdBlockConfiguration()
                                    adBlockEnabled = true
                                    adBlockPreset = AdBlockPreset.AGGRESSIVE
                                    previousAdBlockPreset = null
                                    adBlockCustomConfig = AdBlockCustomConfig()
                                    customFilterDomains.clear()
                                    siteConfigs.clear(); siteConfigs.putAll(store.loadSiteConfigs())
                                    remoteSubscriptions = store.loadRemoteSubscriptions()
                                    blockedAdsCount = 0L
                                    syncEngineSnapshots(resetBlockedCounterTo = 0L)
                                    refreshOpenWebViewsCosmeticCss()
                                    showMessage("Ad-blocking configuration reset to defaults")
                                }
                            },
                            onAddCustomFilter = { raw ->
                                val norm = AdBlocker.normalizeFilterDomain(raw)
                                if (norm != null && norm !in customFilterDomains) {
                                    customFilterDomains.add(0, norm)
                                    store.saveCustomFilterDomains(customFilterDomains)
                                    syncEngineSnapshots()
                                    showMessage("Blocked domain $norm")
                                }
                            },
                            onRemoveCustomFilter = { d ->
                                customFilterDomains.remove(d)
                                store.saveCustomFilterDomains(customFilterDomains)
                                syncEngineSnapshots()
                            },
                            onSetSiteJs = { h, e ->
                                val prev = siteConfigs[h] ?: SiteConfig(host = h)
                                siteConfigs[h] = prev.copy(javascriptEnabled = e)
                                store.saveSiteConfigs(siteConfigs); syncEngineSnapshots()
                                webViews[activeTab.id]?.let { BreezeWebViewFactory.applyJsForHost(it, h); it.reload() }
                            },
                            onSetSiteAdBlock = { h, e ->
                                val prev = siteConfigs[h] ?: SiteConfig(host = h)
                                siteConfigs[h] = prev.copy(adBlockEnabled = e)
                                store.saveSiteConfigs(siteConfigs)
                                syncEngineSnapshots()
                                refreshOpenWebViewsCosmeticCss()
                            },
                            onOpenElementPicker = { startElementPicker() },
                            onAddElementRule = { host, selector ->
                                elementRules.add(0, BlockedElementRule("el_${store.nextId()}", host, selector, System.currentTimeMillis()))
                                store.saveBlockedElementRules(elementRules)
                                syncEngineSnapshots()
                                if (host == currentHost) {
                                    webViews[activeTab.id]?.let { BreezeWebViewFactory.applyBlockedElementsCss(it, currentHost, elementRules) }
                                }
                                showMessage("Blocked $selector on $host")
                            },
                            onRemoveElementRule = { id ->
                                val rh = elementRules.firstOrNull { it.id == id }?.host.orEmpty()
                                elementRules.removeAll { it.id == id }
                                store.saveBlockedElementRules(elementRules); syncEngineSnapshots()
                                if (rh == currentHost) webViews[activeTab.id]?.let { BreezeWebViewFactory.applyBlockedElementsCss(it, currentHost, elementRules) }
                            },
                            onUpdateDownloadSettings = { ds ->
                                downloadSettings = ds
                                store.saveDownloadSettings(ds)
                                webViews[activeTab.id]?.let { autoScanPageMedia(it, activeTab.id) }
                            },
                            onUpdateExtraSettings = { es ->
                                val uaChanged = es.userAgentMode != extraSettings.userAgentMode ||
                                    es.customUserAgent != extraSettings.customUserAgent
                                extraSettings = es
                                store.saveExtraSettings(es)
                                syncEngineSnapshots()
                                try {
                                    val debugAllowed = isDebuggableBuild && es.webDebuggingEnabled
                                    WebView.setWebContentsDebuggingEnabled(debugAllowed)
                                    webDebuggingApplied = debugAllowed
                                } catch (_: Throwable) {}
                                webViews.values.forEach { wv ->
                                    BreezeWebViewFactory.applyDataSaverForHost(wv, UrlUtils.canonicalHost(wv.url.orEmpty()))
                                    if (uaChanged) {
                                        BreezeWebViewFactory.applyUserAgent(wv, es.userAgentMode, es.customUserAgent, reload = true)
                                    }
                                }
                            },
                            onUpdateHomeCustomization = { hc ->
                                homeCustomization = hc
                                store.saveHomeCustomization(hc)
                            },
                            onUpdateHiddenContextOptions = { opts ->
                                hiddenContextOptions = opts
                                store.saveHiddenContextOptions(opts)
                            },
                            onUpdateSideWindowCustomization = { sw ->
                                sideWindowCustomization = sw
                                store.saveSideWindowCustomization(sw)
                            },
                            onUpdateToolbarCustomization = { tc ->
                                toolbarCustomization = tc
                                store.saveToolbarCustomization(tc)
                                if (!tc.hideToolbarOnScroll) isScrollingDown = false
                            },
                            onSelectTabSwitcherStyle = { style ->
                                tabSwitcherStyle = style
                                store.saveTabSwitcherStyle(style)
                            },
                            onAddCredential = { host, user, pass ->
                                val res = PasswordSecurityHelper.upsertOrDetectDuplicate(
                                    credentials = credentials.toList(),
                                    hostOrUrl = host,
                                    rawUsername = user,
                                    password = pass,
                                    idGenerator = { "cred_${store.nextId()}" },
                                    nowMs = System.currentTimeMillis()
                                )
                                if (res.outcome == CredentialUpsertOutcome.ALREADY_SAVED) {
                                    showMessage("This password is already saved for this website.")
                                } else {
                                    credentials.clear()
                                    credentials.addAll(res.updatedList)
                                    val st = store.saveCredentials(credentials)
                                    vaultStatus = st
                                    vaultErrorMessage = store.lastVaultError
                                    if (st == VaultStatus.KEY_INVALIDATED || st == VaultStatus.MIGRATION_FAILED) {
                                        showMessage(vaultErrorMessage ?: "Could not encrypt saved password")
                                    } else if (res.outcome == CredentialUpsertOutcome.UPDATED) {
                                        showMessage("Updated password for ${res.host}")
                                    }
                                }
                            },
                            onUpdateCredential = { id, host, user, pass ->
                                val idx = credentials.indexOfFirst { it.id == id }
                                if (idx >= 0) {
                                    credentials[idx] = credentials[idx].copy(
                                        host = host,
                                        username = user,
                                        password = pass,
                                        updatedAtMs = System.currentTimeMillis()
                                    )
                                    val st = store.saveCredentials(credentials)
                                    vaultStatus = st
                                    vaultErrorMessage = store.lastVaultError
                                }
                            },
                            onDeleteCredential = { id ->
                                credentials.removeAll { it.id == id }
                                val st = store.saveCredentials(credentials)
                                vaultStatus = st
                                vaultErrorMessage = store.lastVaultError
                            },
                            onDeleteAllCredentials = {
                                credentials.clear()
                                val st = store.saveCredentials(emptyList())
                                vaultStatus = st
                                vaultErrorMessage = store.lastVaultError
                                showMessage("Cleared all saved logins")
                            },
                            onImportCredentials = { imported ->
                                var working = credentials.toList()
                                var changed = 0
                                val nowMs = System.currentTimeMillis()
                                for (entry in imported) {
                                    val res = PasswordSecurityHelper.upsertOrDetectDuplicate(
                                        credentials = working,
                                        hostOrUrl = entry.host,
                                        rawUsername = entry.username,
                                        password = entry.password,
                                        idGenerator = { "cred_${store.nextId()}" },
                                        nowMs = nowMs
                                    )
                                    if (res.outcome != CredentialUpsertOutcome.ALREADY_SAVED) {
                                        working = res.updatedList
                                        changed++
                                    }
                                }
                                if (changed > 0) {
                                    credentials.clear()
                                    credentials.addAll(working)
                                    val st = store.saveCredentials(credentials)
                                    vaultStatus = st
                                    vaultErrorMessage = store.lastVaultError
                                }
                                changed
                            },
                            vaultStatus = vaultStatus,
                            vaultErrorMessage = vaultErrorMessage,
                            onResetInvalidatedVault = {
                                if (store.resetInvalidatedCredentialVault()) {
                                    credentials.clear()
                                    vaultStatus = store.lastVaultStatus
                                    vaultErrorMessage = store.lastVaultError
                                    showMessage("Vault key recreated")
                                } else {
                                    showMessage("Could not recreate security key")
                                }
                            },
                            passwordUnlockMethod = passwordUnlockMethod,
                            customPasswordPinLength = customPasswordPinLength,
                            onSetCustomPasswordPin = { pin ->
                                val ok = store.setCustomPasswordPin(pin)
                                if (ok) {
                                    passwordUnlockMethod = store.loadPasswordUnlockMethod()
                                    customPasswordPinLength = store.loadCustomPasswordPinLength()
                                }
                                ok
                            },
                            onSelectDeviceAuthMethod = {
                                store.savePasswordUnlockMethod(PasswordUnlockMethod.DEVICE_AUTH)
                                passwordUnlockMethod = store.loadPasswordUnlockMethod()
                            },
                            onVerifyCustomPasswordPin = { pin ->
                                store.verifyCustomPasswordPin(pin)
                            },
                            onGetPasswordPinLockoutMs = {
                                store.getPasswordPinLockoutRemainingMs()
                            },
                            lastCleanupAtMs = lastCleanupAtMs,
                            onAddUserScript = { name, pat, code ->
                                userScripts.add(0, UserScriptEntry("us_${store.nextId()}", name, pat, code, true))
                                store.saveUserScripts(userScripts)
                            },
                            onToggleUserScript = { id ->
                                val idx = userScripts.indexOfFirst { it.id == id }
                                if (idx >= 0) {
                                    userScripts[idx] = userScripts[idx].copy(enabled = !userScripts[idx].enabled)
                                    store.saveUserScripts(userScripts)
                                }
                            },
                            onDeleteUserScript = { id ->
                                userScripts.removeAll { it.id == id }
                                store.saveUserScripts(userScripts)
                            },
                            onClearBrowsingData = { showClearDataDialog = true },
                            allSites = allSites,
                            permissionRecords = permissionRecords.toList(),
                            sitePolicy = sitePolicy,
                            incognitoTabCount = tabs.count { it.isIncognito },
                            onUpdateSitePolicy = { nextPolicy ->
                                val prevPrune = sitePolicy.autoRemoveUnusedPermissions to sitePolicy.unusedPermissionDays
                                sitePolicy = nextPolicy
                                store.saveSiteSettingsPolicy(nextPolicy)
                                if (nextPolicy.autoRemoveUnusedPermissions &&
                                    (!prevPrune.first || prevPrune.second != nextPolicy.unusedPermissionDays)
                                ) {
                                    val (kept, removed) = SiteSecurityValidator.pruneUnusedPermissions(
                                        records = permissionRecords.toList(),
                                        enabled = true,
                                        inactivityDays = nextPolicy.unusedPermissionDays,
                                        nowMs = System.currentTimeMillis()
                                    )
                                    if (removed > 0) {
                                        permissionRecords.clear(); permissionRecords.addAll(kept)
                                        store.saveSitePermissionRecords(kept)
                                    }
                                }
                                syncPrivacySnapshotOnly()
                                webViews.forEach { (tabId, wv) ->
                                    val h = UrlUtils.canonicalHost(wv.url.orEmpty())
                                    if (h.isNotEmpty()) {
                                        BreezeWebViewFactory.applyJsForHost(wv, h)
                                        if (wv.settings.javaScriptEnabled) {
                                            wv.evaluateJavascript(
                                                SiteSettingsManager.buildMediaSoundGuardJs(
                                                    globalPrivacySnapshot.isSoundAllowedForHost(h)
                                                ),
                                                null
                                            )
                                        }
                                    }
                                }
                                refreshAllSites()
                            },
                            onUpdateSiteConfig = { rawHost, transform ->
                                val norm = SiteSecurityValidator.normalizeAndValidateHost(rawHost)
                                if (norm.isNotEmpty()) {
                                    val existing = siteConfigs[norm] ?: SiteConfig(host = norm)
                                    val updated = transform(existing).copy(host = norm, lastVisitedMs = System.currentTimeMillis())
                                    siteConfigs[norm] = updated
                                    store.saveSiteConfigs(siteConfigs)
                                    syncEngineSnapshots()
                                    refreshOpenWebViewsCosmeticCss()
                                    webViews.forEach { (tabId, wv) ->
                                        val h = SiteSecurityValidator.normalizeAndValidateHost(wv.url.orEmpty())
                                        if (h == norm) {
                                            val t = tabs.firstOrNull { it.id == tabId }
                                            BreezeWebViewFactory.applyJsForHost(wv, norm)
                                            WebViewPrivacyManager.applyWebViewSettings(
                                                webView = wv,
                                                profileId = activeProfile.id,
                                                isIncognito = t?.isIncognito == true,
                                                host = norm,
                                                siteThirdPartyCookiesOverride = updated.thirdPartyCookiesAllowed
                                            )
                                            if (updated.desktopSite != null) {
                                                BreezeWebViewFactory.applyDesktopMode(wv, updated.desktopSite, reload = false)
                                            }
                                            if (wv.settings.javaScriptEnabled) {
                                                wv.evaluateJavascript(
                                                    SiteSettingsManager.buildMediaSoundGuardJs(
                                                        globalPrivacySnapshot.isSoundAllowedForHost(norm)
                                                    ),
                                                    null
                                                )
                                            }
                                        }
                                    }
                                    refreshAllSites()
                                }
                            },
                            onSetSitePermission = { host, type, decision ->
                                saveSitePermissionDecision(host, type, decision)
                                showMessage("${type.title} for $host: ${decision.label}")
                            },
                            onResetSitePermissions = { rawHost ->
                                val norm = SiteSecurityValidator.normalizeAndValidateHost(rawHost)
                                if (norm.isNotEmpty()) {
                                    permissionRecords.removeAll {
                                        SiteSecurityValidator.normalizeAndValidateHost(it.host) == norm
                                    }
                                    store.saveSitePermissionRecords(permissionRecords.toList())
                                    refreshAllSites()
                                    showMessage("Reset permissions for $norm")
                                }
                            },
                            onResetAllSitePermissions = {
                                permissionRecords.clear()
                                store.saveSitePermissionRecords(emptyList())
                                refreshAllSites()
                                showMessage("Reset all Breeze site permissions")
                            },
                            onClearSiteData = { host ->
                                SiteSettingsManager.clearSiteData(host, activeProfile.id) { msg ->
                                    val now = System.currentTimeMillis()
                                    lastCleanupAtMs = now
                                    store.saveLastCleanupMs(now)
                                    refreshAllSites()
                                    showMessage(msg)
                                }
                            },
                            onDeleteSiteCookiesBestEffort = { host ->
                                SiteSettingsManager.deleteCookiesBestEffort(host, activeProfile.id) { msg ->
                                    refreshAllSites()
                                    showMessage(msg)
                                }
                            },
                            onResetSiteSettings = { rawHost ->
                                val norm = SiteSecurityValidator.normalizeAndValidateHost(rawHost)
                                if (norm.isNotEmpty()) {
                                    siteConfigs.remove(norm)
                                    store.saveSiteConfigs(siteConfigs)
                                    if (privacyConfig.perSiteOverrides.containsKey(norm)) {
                                        val nextOv = privacyConfig.perSiteOverrides - norm
                                        privacyConfig = privacyConfig.copy(perSiteOverrides = nextOv)
                                        store.savePrivacyConfig(privacyConfig)
                                    }
                                    syncEngineSnapshots()
                                    refreshOpenWebViewsCosmeticCss()
                                    refreshAllSites()
                                    showMessage("Reset overrides for $norm")
                                }
                            },
                            onOpenSiteUrl = { url -> navigateActiveTab(url) },
                            onEndPrivateSession = { endPrivateSession() },
                            installedAppsCount = installedWebApps.size,
                            onOpenInstalledApps = {
                                installedWebApps = WebAppStore.loadAll(context)
                                managerInitialDetailAppId = null
                                showInstalledAppsManager = true
                            },
                            onRefreshAllSites = { refreshAllSites() },
                            onOpenAbout = { activePanel = ActivePanel.ABOUT },
                            onOpenDonate = {
                                aboutScrollToDonateToken++
                                activePanel = ActivePanel.ABOUT
                            },
                            onUpdateActiveProfileWallpaper = { path, preset ->
                                saveProfileEntry(
                                    activeProfile.copy(
                                        wallpaperPath = path,
                                        wallpaperPreset = preset
                                    )
                                )
                            },
                            onOpenAboutUrl = { url -> navigateActiveTab(url) },
                            initialUpdateInfo = updateState.availableUpdate,
                            onUpdateInfoFound = { _ ->
                                AppUpdateManager.openUpdateSheet()
                            },
                            onBack = {
                                settingsInitialSection = null
                                settingsInitialCustomSub = null
                                settingsInitialSiteSub = null
                                settingsInitialSiteHost = null
                                settingsScrollToGrabber = false
                                settingsScrollToVideoPlayer = false
                                settingsScrollToTranslate = false
                                settingsScrollToAdBlockAlerts = false
                                settingsScrollToSavedElements = false
                                activePanel = ActivePanel.NONE
                            }
                        )
                }

                val panelContent: @Composable (ActivePanel) -> Unit = { panel ->
                    val currentHost = UrlUtils.canonicalHost(activeTab.url)
                    when (panel) {
                        ActivePanel.SETTINGS -> settingsPanelContent(currentHost)
                        ActivePanel.ABOUT -> AboutPanel(
                            onOpenUrl = { url -> navigateActiveTab(url) },
                            onBack = { activePanel = ActivePanel.SETTINGS },
                            initialUpdateInfo = updateState.availableUpdate,
                            onUpdateInfoFound = { _ ->
                                AppUpdateManager.openUpdateSheet()
                            },
                            scrollToDonateToken = aboutScrollToDonateToken
                        )
                        ActivePanel.SAVED_PAGES -> SavedPagesPanel(
                            savedPages = savedPages,
                            onOpenPage = { item ->
                                val tab = tabs.firstOrNull { it.id == activeTabId } ?: return@SavedPagesPanel
                                val wv = getOrCreateWebView(tab)
                                if (wv == null) {
                                    showMessage("Unable to open web engine right now. Please retry.")
                                } else if (BreezeWebViewFactory.loadSavedArchive(wv, context, item.filePath)) {
                                    updateTab(tab.id) { it.copy(url = item.url.ifBlank { "file://${item.filePath}" }, title = item.title, isLoading = true, progress = 0.2f) }
                                    if (!isExpandedWidth) activePanel = ActivePanel.NONE
                                } else showMessage("Offline file missing")
                            },
                            onDeletePage = { item ->
                                try { File(item.filePath).delete() } catch (_: Exception) {}
                                savedPages.removeAll { it.id == item.id }
                                store.saveSavedPages(savedPages)
                            },
                            onBack = { activePanel = ActivePanel.NONE }
                        )
                        ActivePanel.BOOKMARKS -> BookmarksPanel(
                            bookmarks = bookmarks,
                            onOpenUrl = { url -> if (activeTab.isHome) navigateActiveTab(url) else openUrlInNewTab(url) },
                            onDelete = { id -> bookmarks.removeAll { it.id == id }; store.saveBookmarks(bookmarks) },
                            onBack = { activePanel = ActivePanel.NONE }
                        )
                        ActivePanel.HISTORY -> HistoryPanel(
                            history = history,
                            onOpenUrl = { url -> if (activeTab.isHome) navigateActiveTab(url) else openUrlInNewTab(url) },
                            onDeleteItem = { id -> history.removeAll { it.id == id }; store.saveHistory(history) },
                            onClearAll = { history.clear(); store.saveHistory(history); showMessage("History cleared") },
                            onBack = { activePanel = ActivePanel.NONE }
                        )
                        ActivePanel.DOWNLOADS -> DownloadsPanel(
                            downloads = downloads,
                            downloadSettings = downloadSettings,
                            viewMode = downloadsViewMode,
                            initialTabIndex = downloadsInitialTabIndex,
                            initialTabToken = downloadsTabToken,
                            onToggleViewMode = { m -> downloadsViewMode = m; store.saveDownloadsViewMode(m) },
                            onOpenNewDownloadDialog = { newDownloadDraft = null; showNewDownloadDialog = true },
                            onOpenDownloadSettings = { openSettingsAt(SettingsSection.DOWNLOADS, false) },
                            onPauseDownload = { item -> pauseDownloadById(item.id) },
                            onResumeDownload = { item -> launchMultiPartDownload(item) },
                            onCancelDownload = { item -> cancelDownloadById(item.id) },
                            onCopyLink = { item -> copyToClipboard("download link", item.url) },
                            onShareDownload = { item -> shareText(item.fileName, item.url) },
                            onUpdateSchedule = { id, hhmm ->
                                val idx = downloads.indexOfFirst { it.id == id }
                                if (idx >= 0) {
                                    downloads[idx] = downloads[idx].copy(
                                        status = DownloadItem.STATUS_SCHEDULED,
                                        scheduleTime = hhmm,
                                        scheduledAtMs = System.currentTimeMillis()
                                    )
                                    store.saveDownloads(downloads)
                                    showMessage("Scheduled for ${formatTime12h(hhmm)}")
                                }
                            },
                            onStartScheduledNow = { item -> launchMultiPartDownload(item) },
                            onOpenItem = { item ->
                                val viewIntent = if (item.isCompleted) {
                                    PublicMediaStorageHelper.buildOpenDownloadIntent(
                                        context = context,
                                        filePath = item.filePath,
                                        mimeType = item.mimeType,
                                        fileExt = item.fileExt
                                    )
                                } else null
                                val opened = if (viewIntent != null) {
                                    runCatching {
                                        context.startActivity(Intent.createChooser(viewIntent, "Open ${item.displayName}"))
                                    }.isSuccess
                                } else false
                                if (!opened) {
                                    try {
                                        context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                                    } catch (_: Exception) {
                                        showMessage("Saved in Downloads: ${item.displayName}")
                                    }
                                }
                            },
                            onDeleteItems = { ids ->
                                val idSet = ids.toSet()
                                idSet.forEach {
                                    downloadJobs.remove(it)?.cancel()
                                    downloadHeaders.remove(it)
                                    downloadCookies.remove(it)
                                    downloadProfiles.remove(it)
                                    lastNotifMs.remove(it)
                                    DownloadNotificationManager.cancel(context, it)
                                }
                                downloads.removeAll { it.id in idSet }
                                store.saveDownloads(downloads)
                            },
                            onUpdateDownloadUrl = { id, newUrl ->
                                validateAndApplyReplacementLink(id, newUrl)
                            },
                            onRefreshLinkFromBrowser = { item ->
                                val target = item.referer.ifBlank { item.url }
                                if (target.isNotBlank()) {
                                    pendingRefreshDownloadId = item.id
                                    pendingAutoDownloadPopup = true
                                    activePanel = ActivePanel.NONE
                                    navigateActiveTab(target)
                                    showMessage("Opened source page — trigger download to refresh & validate link")
                                } else {
                                    showMessage("No source URL saved for this download")
                                }
                            },
                            onChangeDownloadParts = { id, parts ->
                                val clamped = parts.coerceIn(1, 32)
                                val idx = downloads.indexOfFirst { it.id == id }
                                if (idx >= 0) {
                                    val existing = downloads[idx]
                                    if (existing.effectiveResumeState == ResumeSupportState.UNSUPPORTED) {
                                        showMessage("Cannot change parts — resume not supported by server")
                                    } else {
                                        val wasRunning = existing.status == DownloadItem.STATUS_DOWNLOADING
                                        val updated = existing.copy(customParts = clamped)
                                        downloads[idx] = updated
                                        store.saveDownloads(downloads)
                                        showMessage("Download parts set to $clamped")
                                        if (wasRunning) {
                                            restartDownloadSafely(updated)
                                        }
                                    }
                                }
                            },
                            onPauseAll = {
                                val toPause = downloads.filter { it.isActiveTabEntry && (it.status == DownloadItem.STATUS_DOWNLOADING || it.status == DownloadItem.STATUS_QUEUED) }
                                toPause.forEach { pauseDownloadById(it.id) }
                            },
                            onResumeAll = {
                                val toResume = downloads.filter { it.isActiveTabEntry && (it.status == DownloadItem.STATUS_PAUSED || it.status == DownloadItem.STATUS_FAILED) }
                                toResume.forEach { launchMultiPartDownload(it) }
                            },
                            onBack = { activePanel = ActivePanel.NONE }
                        )
                        ActivePanel.NONE -> Unit
                    }
                }

                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    val showExpandedSidePanel = isExpandedWidth && !isFullScreenPanel && activePanel != ActivePanel.NONE
                    val showFullOverlayPanel = isFullScreenPanel || (!isExpandedWidth && activePanel != ActivePanel.NONE)

                    var lastSidePanel by remember { mutableStateOf(ActivePanel.NONE) }
                    if (showExpandedSidePanel && activePanel != ActivePanel.NONE) {
                        lastSidePanel = activePanel
                    }
                    var lastOverlayPanel by remember { mutableStateOf(ActivePanel.NONE) }
                    if (showFullOverlayPanel && activePanel != ActivePanel.NONE) {
                        lastOverlayPanel = activePanel
                    }

                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    translationX = pageSwipeOffsetX.value
                                    alpha = pageSwipeAlpha.value
                                }
                        ) {
                            if (splitState.active) {
                                val upperExists = tabs.any { it.id == splitState.upperTabId }
                                val lowerExists = tabs.any { it.id == splitState.lowerTabId }
                                if (upperExists && lowerExists) {
                                    SplitScreenLayout(
                                        splitState = splitState,
                                        onDividerFractionChange = { next ->
                                            splitState = splitState.updateDividerFraction(next)
                                        },
                                        onToggleControls = { splitState = splitState.toggleControls() },
                                        onHideControls = { splitState = splitState.hideControls() },
                                        onFocusPane = { pane -> focusSplitPane(pane) },
                                        onSwapPanes = {
                                            splitState = splitState.swap().hideControls()
                                            val focused = splitState.focusedTabId
                                            if (tabs.any { it.id == focused }) activeTabId = focused
                                        },
                                        onCloseSplit = { closeSplitScreen() },
                                        modifier = Modifier.fillMaxSize()
                                    ) { paneTabId, _, pane ->
                                        val paneTab = tabs.firstOrNull { it.id == paneTabId }
                                        if (paneTab != null) {
                                            if (paneTab.isHome) {
                                                HomePage(
                                                    widthSizeClass = WindowWidthSizeClass.Compact,
                                                    isIncognito = paneTab.isIncognito,
                                                    selectedEngine = searchEngine,
                                                    customSearchName = extraSettings.customSearchName,
                                                    favorites = favorites,
                                                    recentActivity = if (paneTab.isIncognito) emptyList() else history,
                                                    homeCustomization = homeCustomization,
                                                    swipeDownToSearchEnabled = false,
                                                    focusSearchToken = 0,
                                                    profileKey = activeProfile.id,
                                                    wallpaperPath = activeProfile.wallpaperPath,
                                                    wallpaperPreset = activeProfile.wallpaperPreset,
                                                    isDarkTheme = effectiveDarkTheme,
                                                    onToggleTheme = { cycleThemeMode() },
                                                    onOpenHomeCustomization = {
                                                        openSettingsAt(
                                                            section = SettingsSection.CUSTOMIZATION,
                                                            customSub = CustomizationSubSection.HOME_PAGE
                                                        )
                                                    },
                                                    onSelectEngine = { e -> searchEngine = e; store.saveSearchEngine(e) },
                                                    onSubmitSearch = { q ->
                                                        focusSplitPane(pane)
                                                        navigateTab(paneTab.id, q)
                                                    },
                                                    onOpenSearchOverlay = {
                                                        focusSplitPane(pane)
                                                        openSearchMode("")
                                                    },
                                                    onSwipeDownToSearch = {
                                                        focusSplitPane(pane)
                                                        openSearchMode("")
                                                    },
                                                    onMicClick = { launchVoiceSearch() },
                                                    onLensClick = {
                                                        focusSplitPane(pane)
                                                        navigateTab(paneTab.id, "https://lens.google.com")
                                                    },
                                                    onDownloadsClick = { activePanel = ActivePanel.DOWNLOADS },
                                                    onVideoPlayerClick = { showVideoLauncherDialog = true },
                                                    onSettingsClick = { openSettingsAt(null, false) },
                                                    onBookmarksClick = { activePanel = ActivePanel.BOOKMARKS },
                                                    onHistoryClick = { activePanel = ActivePanel.HISTORY },
                                                    onIncognitoClick = { toggleIncognitoMode() },
                                                    onSavedPagesClick = { activePanel = ActivePanel.SAVED_PAGES },
                                                    onAdBlockerClick = { openSettingsAt(SettingsSection.AD_BLOCKING, false) },
                                                    onNewTabClick = { createNewTab(paneTab.isIncognito) },
                                                    onFavoriteClick = { site ->
                                                        focusSplitPane(pane)
                                                        navigateTab(paneTab.id, site.url)
                                                    },
                                                    onAddFavoriteClick = { editingFavorite = null; showFavoriteDialog = true },
                                                    onEditFavorite = { site -> editingFavorite = site; showFavoriteDialog = true },
                                                    onDeleteFavorite = { site ->
                                                        favorites.removeAll { it.id == site.id }
                                                        store.saveFavorites(favorites)
                                                        showMessage("Removed ${site.title}")
                                                    },
                                                    onSaveFavorite = { site ->
                                                        if (bookmarks.any { it.url == site.url }) {
                                                            showMessage("${site.title} is already saved")
                                                        } else {
                                                            bookmarks.add(0, BookmarkItem(store.nextId(), site.title, site.url, System.currentTimeMillis()))
                                                            store.saveBookmarks(bookmarks)
                                                            showMessage("Saved ${site.title} to Bookmarks")
                                                        }
                                                    },
                                                    onRecentItemClick = { item ->
                                                        focusSplitPane(pane)
                                                        navigateTab(paneTab.id, item.url)
                                                    },
                                                    onSeeAllHistoryClick = { activePanel = ActivePanel.HISTORY },
                                                    availableUpdateVersion = null,
                                                    onUpdatePillClick = {}
                                                )
                                            } else {
                                                val paneWv = remember(paneTab.id, webViews[paneTab.id]) {
                                                    getOrCreateWebView(paneTab)
                                                }
                                                if (paneWv != null) {
                                                    AndroidView(
                                                        factory = {
                                                            runCatching { (paneWv.parent as? android.view.ViewGroup)?.removeView(paneWv) }
                                                            paneWv
                                                        },
                                                        update = { view ->
                                                            val tabUrl = paneTab.url.trim()
                                                            if (view.url.isNullOrBlank() &&
                                                                tabUrl.isNotBlank() &&
                                                                !tabUrl.equals("about:blank", ignoreCase = true) &&
                                                                paneTab.id !in pendingPopupTransportTabIds &&
                                                                tabUrl !in handledDownloadUrls &&
                                                                autoLoadedTabUrlMap[paneTab.id] != tabUrl
                                                            ) {
                                                                autoLoadedTabUrlMap[paneTab.id] = tabUrl
                                                                runCatching {
                                                                    val host = UrlUtils.canonicalHost(tabUrl)
                                                                    WebViewPrivacyManager.applyWebViewSettings(
                                                                        view, activeProfile.id, paneTab.isIncognito, host
                                                                    )
                                                                    val navHeaders = WebViewPrivacyManager.engine
                                                                        .buildNavigationHeadersForUrl(tabUrl, paneTab.isIncognito)
                                                                    if (navHeaders.isNotEmpty()) {
                                                                        WebViewPrivacyManager.engine.recordSignalsSent(navHeaders.size)
                                                                        view.loadUrl(tabUrl, navHeaders)
                                                                    } else {
                                                                        view.loadUrl(tabUrl)
                                                                    }
                                                                }
                                                            }
                                                        },
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    LaunchedEffect(Unit) { closeSplitScreen() }
                                    mainContent()
                                }
                            } else {
                                mainContent()
                            }
                        }

                        AnimatedVisibility(
                            visible = showExpandedSidePanel,
                            enter = expandHorizontally(
                                expandFrom = Alignment.End,
                                animationSpec = tween(220, easing = FastOutSlowInEasing)
                            ) + fadeIn(tween(200)),
                            exit = shrinkHorizontally(
                                shrinkTowards = Alignment.End,
                                animationSpec = tween(180, easing = FastOutSlowInEasing)
                            ) + fadeOut(tween(150))
                        ) {
                            Row(modifier = Modifier.fillMaxHeight()) {
                                VerticalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                Box(modifier = Modifier.width(420.dp).fillMaxHeight()) {
                                    AnimatedContent(
                                        targetState = lastSidePanel,
                                        transitionSpec = {
                                            fadeIn(tween(190)) togetherWith fadeOut(tween(140))
                                        },
                                        label = "SidePanelTransition"
                                    ) { panel ->
                                        if (panel != ActivePanel.NONE) {
                                            panelContent(panel)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Search page content ONLY — sits inside Scaffold innerPadding so the REAL
                    // toolbar search bar is excluded from the page transition and stretches independently.
                    SearchOverlayPage(
                        visible = showSearchOverlay && !isProfileLockGateVisible,
                        query = searchLiveQuery,
                        isIncognito = activeTab.isIncognito,
                        selectedEngine = searchEngine,
                        favorites = favorites,
                        history = history,
                        onFillQuery = { filled ->
                            searchQueryOverride = filled
                            searchQueryOverrideToken++
                        },
                        onSubmitQuery = { query ->
                            closeSearchMode()
                            navigateActiveTab(query)
                        },
                        onOpenUrl = { url ->
                            closeSearchMode()
                            navigateActiveTab(url)
                        },
                        searchSuggestionsEnabled = extraSettings.searchSuggestionsEnabled,
                        recentHistorySuggestionsEnabled = extraSettings.recentHistorySuggestionsEnabled,
                        modifier = Modifier.fillMaxSize()
                    )

                    AnimatedVisibility(
                        visible = showFullOverlayPanel,
                        enter = slideInVertically(
                            animationSpec = tween(250, easing = FastOutSlowInEasing)
                        ) { it / 12 } + fadeIn(tween(210, easing = FastOutSlowInEasing)),
                        exit = slideOutVertically(
                            animationSpec = tween(200, easing = FastOutSlowInEasing)
                        ) { it / 12 } + fadeOut(tween(160, easing = FastOutSlowInEasing))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        ) {
                            AnimatedContent(
                                targetState = lastOverlayPanel,
                                transitionSpec = {
                                    val forward = targetState == ActivePanel.ABOUT ||
                                        (initialState != ActivePanel.NONE && targetState == ActivePanel.SETTINGS)
                                    (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { w ->
                                        if (forward) w / 4 else -w / 4
                                    } + fadeIn(tween(200))) togetherWith
                                        (slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { w ->
                                            if (forward) -w / 4 else w / 4
                                        } + fadeOut(tween(160)))
                                },
                                label = "FullPanelTransition"
                            ) { panel ->
                                if (panel != ActivePanel.NONE) {
                                    panelContent(panel)
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showTabManager,
                enter = fadeIn(tween(210, easing = FastOutSlowInEasing)) +
                    scaleIn(
                        initialScale = 0.94f,
                        animationSpec = spring(
                            dampingRatio = 0.85f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) +
                    slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 20 },
                exit = fadeOut(tween(170, easing = FastOutSlowInEasing)) +
                    scaleOut(
                        targetScale = 0.95f,
                        animationSpec = tween(170, easing = FastOutSlowInEasing)
                    ) +
                    slideOutVertically(tween(170, easing = FastOutSlowInEasing)) { it / 20 }
            ) {
                RecentStyleTabSwitcher(
                    tabs = tabs,
                    activeTabId = activeTab.id,
                    groups = tabGroups,
                    profiles = profiles,
                    activeProfile = activeProfile,
                    isIncognito = activeTab.isIncognito,
                    showClearAllInPill = extraSettings.showClearAllInTabPill,
                    sidePillIconsOnly = extraSettings.tabPillIconsOnly,
                    onDismiss = {
                        if (tabs.isEmpty()) {
                            val homeTab = BrowserTab(
                                id = store.nextId(),
                                title = "New tab",
                                isIncognito = extraSettings.defaultIncognito,
                                desktopMode = globalDesktopMode
                            )
                            tabs.add(homeTab)
                            activeTabId = homeTab.id
                        }
                        showTabManager = false
                    },
                    onSelectTab = { id ->
                        if (splitState.active) {
                            splitState = if (splitState.containsTab(id)) {
                                splitState.focusTabIfPresent(id)
                            } else {
                                SplitScreenState()
                            }
                        }
                        if (activeTab.id != id) {
                            captureTabPreview(activeTab)
                        }
                        activeTabId = id
                        autofillPrompt = null
                        showFindBar = false
                        findQuery = ""; findActiveMatch = 0; findTotalMatches = 0
                        showElementPicker = false; pickerState = ElementPickerState()
                        webViews[id]?.let { autoScanPageMedia(it, id) } ?: run { pageDetectedMedia = emptyList() }
                    },
                    onNewTab = { incognito -> createNewTab(incognito) },
                    onCloseTab = { tabId ->
                        val result = TabLockPolicy.closeSingle(tabs.toList(), activeTabId, tabId)
                        if (result.blockedByLock) {
                            Toast.makeText(context, "Locked", Toast.LENGTH_SHORT).show()
                        } else if (result.closedTabIds.isNotEmpty()) {
                            result.closedTabIds.forEach { closedId ->
                                webViews.remove(closedId)?.let { BreezeWebViewFactory.destroySafely(it) }
                                autofilledTabs.remove(closedId)
                                tabSecurityTelemetry.remove(closedId)
                                if (autofillPrompt?.tabId == closedId) autofillPrompt = null
                                TabPreviewCache.remove(closedId, context.applicationContext, activeProfile.id)
                            }
                            tabs.clear()
                            tabs.addAll(result.remainingTabs)
                            activeTabId = result.nextActiveTabId
                            if (splitState.active) {
                                val remainingIds = tabs.map { it.id }.toSet()
                                if (!remainingIds.contains(splitState.upperTabId) || !remainingIds.contains(splitState.lowerTabId)) {
                                    splitState = SplitScreenState()
                                }
                            }
                            store.saveOpenTabs(tabs.toList(), activeTabId)
                            pruneEmptyGroups()
                        }
                    },
                    onClearAllTabs = {
                        val result = TabLockPolicy.clearAllUnlocked(tabs.toList(), activeTabId)
                        if (result.blockedByLock) {
                            Toast.makeText(context, "Locked", Toast.LENGTH_SHORT).show()
                        } else {
                            result.closedTabIds.forEach { closedId ->
                                webViews.remove(closedId)?.let { BreezeWebViewFactory.destroySafely(it) }
                                tabRedirectTrackers.remove(closedId)
                                autofilledTabs.remove(closedId)
                                tabSecurityTelemetry.remove(closedId)
                                if (autofillPrompt?.tabId == closedId) autofillPrompt = null
                                TabPreviewCache.remove(closedId, context.applicationContext, activeProfile.id)
                            }
                            tabs.clear()
                            tabs.addAll(result.remainingTabs)
                            activeTabId = result.nextActiveTabId
                            if (splitState.active) {
                                val remainingIds = tabs.map { it.id }.toSet()
                                if (!remainingIds.contains(splitState.upperTabId) || !remainingIds.contains(splitState.lowerTabId)) {
                                    splitState = SplitScreenState()
                                }
                            }
                            if (tabs.isEmpty()) {
                                tabGroups.clear()
                                store.saveTabGroups(tabGroups)
                            } else {
                                pruneEmptyGroups()
                            }
                            store.saveOpenTabs(tabs.toList(), activeTabId)
                        }
                    },
                    onToggleTabLock = { tabId ->
                        val updated = TabLockPolicy.toggleLock(tabs.toList(), tabId)
                        val isNowLocked = updated.firstOrNull { it.id == tabId }?.isLocked == true
                        tabs.clear()
                        tabs.addAll(updated)
                        store.saveOpenTabs(tabs.toList(), activeTabId)
                        Toast.makeText(
                            context,
                            if (isNowLocked) "Tab locked" else "Tab unlocked",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onCreateGroup = { name, colorHex, incognito, tabIds ->
                        val groupId = "grp_${store.nextId()}"
                        tabGroups.add(0, TabGroup(groupId, name, colorHex, incognito))
                        if (tabIds.isNotEmpty()) {
                            val s = tabIds.toSet()
                            for (i in tabs.indices) if (tabs[i].id in s) {
                                tabs[i] = tabs[i].copy(pinned = false, groupId = groupId)
                            }
                        }
                        store.saveTabGroups(tabGroups)
                        store.saveOpenTabs(tabs.toList(), activeTabId)
                    },
                    onAddTabToGroup = { tabId, gid ->
                        val idx = tabs.indexOfFirst { it.id == tabId }
                        if (idx >= 0) {
                            tabs[idx] = tabs[idx].copy(pinned = false, groupId = gid)
                            store.saveOpenTabs(tabs.toList(), activeTabId)
                            val gName = tabGroups.firstOrNull { it.id == gid }?.name ?: "group"
                            showMessage("Added tab to $gName")
                        }
                    },
                    onDeleteGroup = { gid ->
                        for (i in tabs.indices) if (tabs[i].groupId == gid) {
                            tabs[i] = tabs[i].copy(groupId = null)
                        }
                        tabGroups.removeAll { it.id == gid }
                        store.saveTabGroups(tabGroups)
                        store.saveOpenTabs(tabs.toList(), activeTabId)
                    },
                    onSwitchProfile = { target ->
                        switchToProfile(target)
                    },
                    onCreateProfile = {
                        editingProfile = null
                        showProfileEditor = true
                    },
                    onSendTabToProfile = { tab, targetProfile ->
                        val ok = store.appendTabToProfile(targetProfile.id, tab)
                        showMessage(
                            if (ok) "Sent tab to ${targetProfile.label}"
                            else "Couldn't send tab to ${targetProfile.label}"
                        )
                    },
                    onOpenTabsSettings = {
                        if (tabs.isEmpty()) {
                            val homeTab = BrowserTab(
                                id = store.nextId(),
                                title = "New tab",
                                isIncognito = extraSettings.defaultIncognito,
                                desktopMode = globalDesktopMode
                            )
                            tabs.add(homeTab)
                            activeTabId = homeTab.id
                        }
                        showTabManager = false
                        openSettingsAt(
                            section = SettingsSection.CUSTOMIZATION,
                            customSub = CustomizationSubSection.TABS
                        )
                    }
                )
            }

            // Root-level Side Window overlay so it shares exact Activity window bounds & insets
            overflowMenuSlot(overflowExpanded) { overflowExpanded = false }

            // Single floating exit-fullscreen button (auto-hides on scroll down, reappears on scroll up)
            AnimatedVisibility(
                visible = isFullScreen && !isScrollingDown,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = 20.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            isFullScreen = false
                            isScrollingDown = false
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = BreezeIcons.FullscreenExit,
                            contentDescription = "Exit full screen",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Profile Switcher popup triggered from Side Window's floating Profile DP button
        if (showProfileSwitcher) {
            ProfileSwitcherDialog(
                profiles = profiles,
                activeProfile = activeProfile,
                onDismiss = { showProfileSwitcher = false },
                onSelectProfile = { switchToProfile(it) },
                onCreateProfile = {
                    editingProfile = null
                    showProfileEditor = true
                },
                onManageProfiles = {
                    openSettingsAt(SettingsSection.PROFILES, false, null)
                },
                isGuestSession = isGuestSession,
                onEnterGuest = { enterGuestSession() },
                onExitGuest = { exitGuestSession() }
            )
        }

        // Profile Create / Edit dialog (DP photo, 10 default avatars, accent color, wallpaper, lock toggle, delete)
        if (showProfileEditor) {
            val usedPresets = remember(profiles.size) { profiles.map { it.wallpaperPreset }.toSet() }
            val presetPool = remember { PROFILE_WALLPAPER_PRESETS.filter { it.id != "none" } }
            val nextPreset = presetPool.firstOrNull { it.id !in usedPresets }?.id
                ?: presetPool[profiles.size % presetPool.size].id
            ProfileEditorDialog(
                existingProfile = editingProfile,
                canDelete = profiles.size > 1,
                defaultNewWallpaperPreset = nextPreset,
                onDismiss = { showProfileEditor = false },
                onSave = { updated -> saveProfileEntry(updated) },
                onDelete = { toDelete -> deleteProfileEntry(toDelete) },
                onNotify = { msg -> showMessage(msg) }
            )
        }

        // Webpage Long-Press Context Menu honoring all 12 ContextMenuOption toggles
        if (!isProfileLockGateVisible) contextMenuTarget?.let { target ->
            WebContextMenuDialog(
                target = target,
                hiddenOptions = hiddenContextOptions,
                onDismiss = { contextMenuTarget = null },
                onSelectOption = { option ->
                    when (option) {
                        ContextMenuOption.OPEN_IN_NEW_TAB -> {
                            if (target.linkUrl.isNotBlank()) {
                                val nt = BrowserTab(
                                    id = store.nextId(),
                                    title = target.linkText.ifBlank { UrlUtils.displayHost(target.linkUrl) },
                                    url = target.linkUrl,
                                    isIncognito = activeTab.isIncognito,
                                    desktopMode = globalDesktopMode,
                                    parentTabId = activeTab.takeIf { !it.isHome }?.id,
                                    provenance = TabProvenance.CONTEXT_MENU_TAB,
                                    openerTabId = activeTab.takeIf { !it.isHome }?.id,
                                    originSourceUrl = activeTab.url
                                )
                                tabs.add(nt)
                                trackerForTab(nt)
                                activeTabId = nt.id
                                activePanel = ActivePanel.NONE
                            }
                        }
                        ContextMenuOption.OPEN_IN_BACKGROUND -> {
                            if (target.linkUrl.isNotBlank()) {
                                val nt = BrowserTab(
                                    id = store.nextId(),
                                    title = target.linkText.ifBlank { UrlUtils.displayHost(target.linkUrl) },
                                    url = target.linkUrl,
                                    isIncognito = activeTab.isIncognito,
                                    desktopMode = globalDesktopMode,
                                    parentTabId = activeTab.takeIf { !it.isHome }?.id,
                                    provenance = TabProvenance.CONTEXT_MENU_TAB,
                                    openerTabId = activeTab.takeIf { !it.isHome }?.id,
                                    originSourceUrl = activeTab.url
                                )
                                tabs.add(nt)
                                trackerForTab(nt)
                                showMessage("Opened in background tab")
                            }
                        }
                        ContextMenuOption.OPEN_IN_NEW_TAB_GROUP -> {
                            if (target.linkUrl.isNotBlank()) {
                                val groupId = "grp_${store.nextId()}"
                                val groupName = UrlUtils.displayHost(target.linkUrl).ifBlank { "Group" }
                                tabGroups.add(0, TabGroup(groupId, groupName, 0xFF4285F4L, activeTab.isIncognito))
                                store.saveTabGroups(tabGroups)
                                val nt = BrowserTab(
                                    id = store.nextId(),
                                    title = target.linkText.ifBlank { groupName },
                                    url = target.linkUrl,
                                    isIncognito = activeTab.isIncognito,
                                    desktopMode = globalDesktopMode,
                                    groupId = groupId,
                                    parentTabId = activeTab.takeIf { !it.isHome }?.id,
                                    provenance = TabProvenance.CONTEXT_MENU_TAB,
                                    openerTabId = activeTab.takeIf { !it.isHome }?.id,
                                    originSourceUrl = activeTab.url
                                )
                                tabs.add(nt)
                                trackerForTab(nt)
                                activeTabId = nt.id
                                activePanel = ActivePanel.NONE
                                showMessage("Opened in group \"$groupName\"")
                            }
                        }
                        ContextMenuOption.OPEN_IN_INCOGNITO -> {
                            if (target.linkUrl.isNotBlank()) {
                                val nt = BrowserTab(
                                    id = store.nextId(),
                                    title = target.linkText.ifBlank { UrlUtils.displayHost(target.linkUrl) },
                                    url = target.linkUrl,
                                    isIncognito = true,
                                    desktopMode = globalDesktopMode
                                )
                                tabs.add(nt)
                                activeTabId = nt.id
                                activePanel = ActivePanel.NONE
                            }
                        }
                        ContextMenuOption.BLOCK_ELEMENTS -> startElementPicker()
                        ContextMenuOption.DOWNLOAD_IMAGE,
                        ContextMenuOption.SAVE_IMAGE -> {
                            if (target.imageUrl.isNotBlank()) {
                                val guessed = MultiPartDownloader.guessFileName(target.imageUrl, null, "image.jpg")
                                newDownloadDraft = NewDownloadDraft(
                                    url = target.imageUrl,
                                    fileName = guessed,
                                    fileExt = MultiPartDownloader.extractExt(guessed).ifBlank { "jpg" },
                                    mimeType = "image/*",
                                    referer = activeTab.url,
                                    userAgent = webViews[activeTab.id]?.settings?.userAgentString.orEmpty(),
                                    cookies = cookiesForDownload(
                                        target.imageUrl,
                                        activeTab.url,
                                        profileId = activeProfile.id,
                                        isIncognito = activeTab.isIncognito
                                    ),
                                    profileId = activeProfile.id,
                                    isIncognito = activeTab.isIncognito
                                )
                                showNewDownloadDialog = true
                            }
                        }
                        ContextMenuOption.SAVE_PAGE -> saveCurrentPageOffline()
                        ContextMenuOption.SHARE_LINK -> {
                            if (target.linkUrl.isNotBlank()) {
                                shareText(target.linkText.ifBlank { target.linkUrl }, target.linkUrl)
                            }
                        }
                        ContextMenuOption.COPY_LINK_TEXT -> {
                            val txt = target.linkText.ifBlank { target.linkUrl }
                            if (txt.isNotBlank()) copyToClipboard("link text", txt)
                        }
                        ContextMenuOption.COPY_LINK_ADDRESS -> {
                            if (target.linkUrl.isNotBlank()) copyToClipboard("link address", target.linkUrl)
                        }
                        ContextMenuOption.PREVIEW_PAGE -> {
                            if (target.linkUrl.isNotBlank()) previewPageUrl = target.linkUrl
                        }
                    }
                }
            )
        }

        // Compact Preview Page dialog triggered by Context Menu -> Preview page
        previewPageUrl?.let { url ->
            Dialog(
                onDismissRequest = { previewPageUrl = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            WindowInsets.systemBars
                                .union(WindowInsets.displayCutout)
                                .union(WindowInsets.ime)
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val isDesktop = maxWidth >= 600.dp && maxHeight >= 500.dp
                    val cardWidth = if (isDesktop) 780.dp else (maxWidth - 8.dp).coerceIn(280.dp, 680.dp)
                    val cardHeight = if (maxWidth > maxHeight && !isDesktop) {
                        (maxHeight - 12.dp).coerceAtLeast(220.dp)
                    } else {
                        (maxHeight * 0.80f).coerceIn(260.dp, 640.dp)
                    }
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .widthIn(max = cardWidth)
                            .heightIn(max = cardHeight)
                            .fillMaxSize()
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = UrlUtils.displayHost(url).ifBlank { "Preview" },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    previewPageUrl = null
                                    val nt = BrowserTab(store.nextId(), UrlUtils.displayHost(url), url, activeTab.isIncognito, desktopMode = globalDesktopMode)
                                    tabs.add(nt); activeTabId = nt.id; activePanel = ActivePanel.NONE
                                }) { Text("Open") }
                                TextButton(onClick = { previewPageUrl = null }) { Text("Close") }
                            }
                            val previewWebView = remember(url) {
                                BreezeWebViewFactory.create(
                                    context = context,
                                    isIncognito = true,
                                    desktopMode = false,
                                    textZoomPercent = textZoomPercent,
                                    callbacksProvider = {
                                        WebViewCallbacks(
                                            onPageStarted = {},
                                            onPageFinished = { _, _, _, _ -> },
                                            onProgressChanged = {},
                                            onTitleChanged = {},
                                            onDownloadRequested = { _, _, _, _, _ -> },
                                            onNavigationStateChanged = { _, _ -> }
                                        )
                                    }
                                ).apply { loadUrl(url) }
                            }
                            DisposableEffect(previewWebView) {
                                onDispose {
                                    BreezeWebViewFactory.destroySafely(previewWebView)
                                }
                            }
                            AndroidView(
                                factory = {
                                    (previewWebView.parent as? android.view.ViewGroup)?.removeView(previewWebView)
                                    previewWebView
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Media Grabber rounded popup window
        if (showMediaSheet && !isProfileLockGateVisible) {
            val previewPageUrl = if (activeTab.isHome) "" else activeTab.url
            val previewUa = webViews[activeTab.id]?.settings?.userAgentString.orEmpty()
            val previewHeaders = buildMap {
                if (previewPageUrl.isNotBlank()) put("Referer", previewPageUrl)
                if (previewUa.isNotBlank()) put("User-Agent", previewUa)
            }
            MediaGrabberSheet(
                items = grabberItems,
                isScanning = isScanningMedia,
                settings = downloadSettings,
                initialUrl = previewPageUrl,
                requestHeaders = previewHeaders,
                profileId = activeProfile.id,
                isIncognito = activeTab.isIncognito,
                onDismiss = { showMediaSheet = false },
                onOpenGrabberSettings = {
                    showMediaSheet = false
                    openSettingsAt(SettingsSection.DOWNLOADS, scrollGrabber = true)
                },
                onScanUrl = { targetUrl ->
                    isScanningMedia = true
                    val scanUa = webViews[activeTab.id]?.settings?.userAgentString
                    val scanRef = activeTab.url.takeIf { it.isNotBlank() && !activeTab.isHome }
                    val scanProfileId = activeProfile.id
                    val scanIncognito = activeTab.isIncognito
                    val scanCookies = cookiesForDownload(targetUrl, scanRef.orEmpty(), scanProfileId, scanIncognito).takeIf { it.isNotBlank() }
                    scope.launch {
                        val found = MultiPartDownloader.scanRemoteUrl(
                            rawUrl = targetUrl,
                            settings = downloadSettings,
                            userAgent = scanUa,
                            referer = scanRef,
                            cookies = scanCookies,
                            profileId = scanProfileId,
                            isIncognito = scanIncognito
                        )
                        grabberItems = found
                        isScanningMedia = false
                        if (found.isEmpty()) showMessage("No downloadable media found at that URL")
                    }
                },
                onStreamItem = { media ->
                    val pageUrl = activeTab.url
                    val ua = webViews[activeTab.id]?.settings?.userAgentString.orEmpty()
                    val cookie = cookiesForDownload(
                        targetUrl = media.url,
                        pageUrl = pageUrl,
                        profileId = activeProfile.id,
                        isIncognito = activeTab.isIncognito
                    )
                    val hdrs = buildMap {
                        if (pageUrl.isNotBlank()) put("Referer", pageUrl)
                        if (ua.isNotBlank()) put("User-Agent", ua)
                        if (cookie.isNotBlank()) put("Cookie", cookie)
                    }
                    showMediaSheet = false
                    videoSession = VideoPlaybackSession(
                        title = media.label,
                        url = media.url,
                        headers = hdrs,
                        qualityCandidates = (pageDetectedMedia + grabberItems).distinctBy { it.url }
                    )
                },
                onDownloadItem = { media ->
                    // Opens Breeze's existing round-and-pill NewDownloadDialog directly!
                    showMediaSheet = false
                    val pageUrl = if (activeTab.isHome) "" else activeTab.url
                    val hintedMime = when {
                        media.category == GrabberCategory.IMAGES && media.extension.isBlank() -> "image/*"
                        media.category == GrabberCategory.VIDEO && media.extension.isBlank() -> "video/*"
                        media.category == GrabberCategory.AUDIO && media.extension.isBlank() -> "audio/*"
                        else -> ""
                    }
                    newDownloadDraft = NewDownloadDraft(
                        url = media.url,
                        fileName = media.label.let {
                            if (media.extension.isNotBlank() && !it.endsWith(media.extension, true)) "$it${media.extension}" else it
                        },
                        fileExt = media.extension.removePrefix("."),
                        mimeType = hintedMime,
                        estBytes = media.sizeBytes,
                        referer = pageUrl,
                        userAgent = webViews[activeTab.id]?.settings?.userAgentString.orEmpty(),
                        cookies = cookiesForDownload(
                            media.url,
                            pageUrl,
                            profileId = activeProfile.id,
                            isIncognito = activeTab.isIncognito
                        ),
                        profileId = activeProfile.id,
                        isIncognito = activeTab.isIncognito
                    )
                    showNewDownloadDialog = true
                },
                onPlayExternalItem = { media -> playExternal(media.url) }
            )
        }

        // Shared round-and-pill New Download popup window (recreated from screenshot!)
        if (showNewDownloadDialog && !isProfileLockGateVisible) {
            NewDownloadDialog(
                defaults = downloadSettings,
                draft = newDownloadDraft,
                onDismiss = {
                    val dismissedUrl = newDownloadDraft?.url?.trim().orEmpty()
                    if (dismissedUrl.isNotEmpty()) {
                        suppressedDownloadUrls[dismissedUrl] = System.currentTimeMillis() + 20_000L
                    }
                    showNewDownloadDialog = false
                    newDownloadDraft = null
                },
                onPlayOnline = { url, title ->
                    val nowMs = System.currentTimeMillis()
                    suppressedDownloadUrls[url.trim()] = nowMs + 20_000L
                    newDownloadDraft?.url?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        suppressedDownloadUrls[it] = nowMs + 20_000L
                    }
                    playOnlineChoice = title to url
                },
                onSubmit = { url, fileName, fileExt, mimeType, estBytes, storagePath, parts, retryLimit, speedLimitKBps, scheduleHHMM, startNow ->
                    val draft = newDownloadDraft
                    val nowMs = System.currentTimeMillis()
                    suppressedDownloadUrls[url.trim()] = nowMs + 20_000L
                    draft?.url?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        suppressedDownloadUrls[it] = nowMs + 20_000L
                    }
                    submitNewDownload(
                        url, fileName, fileExt, mimeType, estBytes, storagePath,
                        parts, retryLimit, speedLimitKBps, scheduleHHMM, startNow,
                        referer = draft?.referer.orEmpty().ifBlank { activeTab.url },
                        userAgent = draft?.userAgent.orEmpty().ifBlank {
                            webViews[activeTab.id]?.settings?.userAgentString.orEmpty()
                        },
                        cookies = draft?.cookies.orEmpty().ifBlank {
                            cookiesForDownload(
                                url,
                                draft?.referer.orEmpty().ifBlank { activeTab.url },
                                profileId = draft?.profileId ?: activeProfile.id,
                                isIncognito = draft?.isIncognito ?: activeTab.isIncognito
                            )
                        },
                        profileId = draft?.profileId ?: activeProfile.id,
                        isIncognito = draft?.isIncognito ?: activeTab.isIncognito
                    )
                    showNewDownloadDialog = false
                    newDownloadDraft = null
                }
            )
        }

        // Compact Home shortcut Video Player popup (Close on left, Settings icon on right)
        if (showVideoLauncherDialog && !isProfileLockGateVisible) {
            VideoPlayerLauncherDialog(
                onDismiss = { showVideoLauncherDialog = false },
                onOpenSettings = {
                    showVideoLauncherDialog = false
                    openSettingsAt(SettingsSection.GENERAL, scrollGrabber = false, scrollVideoPlayer = true)
                },
                onPlayUrl = { title, url ->
                    showVideoLauncherDialog = false
                    videoSession = VideoPlaybackSession(
                        title = title,
                        url = url,
                        qualityCandidates = pageDetectedMedia
                    )
                }
            )
        }

        // Compact Selected Text Translation Window popup
        selectedTextTranslateTarget?.let { selectedText ->
            val translateUrl = remember(selectedText, extraSettings.translateTargetLang) {
                BreezeWebViewFactory.buildTranslateTextUrl(selectedText, extraSettings.translateTargetLang)
            }
            Dialog(
                onDismissRequest = { selectedTextTranslateTarget = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            WindowInsets.systemBars
                                .union(WindowInsets.displayCutout)
                                .union(WindowInsets.ime)
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val isDesktop = maxWidth >= 600.dp && maxHeight >= 500.dp
                    val cardWidth = if (isDesktop) 680.dp else (maxWidth - 8.dp).coerceIn(280.dp, 600.dp)
                    val cardHeight = if (maxWidth > maxHeight && !isDesktop) {
                        (maxHeight - 12.dp).coerceAtLeast(220.dp)
                    } else {
                        (maxHeight * 0.72f).coerceIn(240.dp, 560.dp)
                    }
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .widthIn(max = cardWidth)
                            .heightIn(max = cardHeight)
                            .fillMaxSize()
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Translate (${extraSettings.translateTargetLang.uppercase()})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    selectedTextTranslateTarget = null
                                    navigateActiveTab(translateUrl)
                                }) { Text("Open tab") }
                                TextButton(onClick = { selectedTextTranslateTarget = null }) { Text("Close") }
                            }
                            val translateWebView = remember(translateUrl) {
                                BreezeWebViewFactory.create(
                                    context = context,
                                    isIncognito = true,
                                    desktopMode = false,
                                    textZoomPercent = textZoomPercent,
                                    callbacksProvider = {
                                        WebViewCallbacks(
                                            onPageStarted = {},
                                            onPageFinished = { _, _, _, _ -> },
                                            onProgressChanged = {},
                                            onTitleChanged = {},
                                            onDownloadRequested = { _, _, _, _, _ -> },
                                            onNavigationStateChanged = { _, _ -> }
                                        )
                                    }
                                ).apply { loadUrl(translateUrl) }
                            }
                            DisposableEffect(translateWebView) {
                                onDispose { BreezeWebViewFactory.destroySafely(translateWebView) }
                            }
                            AndroidView(
                                factory = {
                                    (translateWebView.parent as? android.view.ViewGroup)?.removeView(translateWebView)
                                    translateWebView
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Choose Built-in Player vs External Player for Download window "Play Online"
        playOnlineChoice?.let { (title, url) ->
            AlertDialog(
                onDismissRequest = { playOnlineChoice = null },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Play Online") },
                text = { Text("Choose how to play \"$title\"") },
                dismissButton = {
                    TextButton(onClick = {
                        val nowMs = System.currentTimeMillis()
                        suppressedDownloadUrls[url.trim()] = nowMs + 30_000L
                        newDownloadDraft?.url?.trim()?.takeIf { it.isNotEmpty() }?.let {
                            suppressedDownloadUrls[it] = nowMs + 30_000L
                        }
                        playOnlineChoice = null
                        showNewDownloadDialog = false
                        newDownloadDraft = null
                        playExternal(url)
                    }) { Text("Other App") }
                },
                confirmButton = {
                    Button(
                        shape = CircleShape,
                        onClick = {
                            val draft = newDownloadDraft
                            val nowMs = System.currentTimeMillis()
                            suppressedDownloadUrls[url.trim()] = nowMs + 30_000L
                            draft?.url?.trim()?.takeIf { it.isNotEmpty() }?.let {
                                suppressedDownloadUrls[it] = nowMs + 30_000L
                            }
                            playOnlineChoice = null
                            showNewDownloadDialog = false
                            newDownloadDraft = null
                            val pageUrl = draft?.referer.orEmpty().ifBlank { activeTab.url }
                            val ua = draft?.userAgent.orEmpty().ifBlank {
                                webViews[activeTab.id]?.settings?.userAgentString.orEmpty()
                            }
                            val cookie = cookiesForDownload(
                                targetUrl = url,
                                pageUrl = pageUrl,
                                profileId = draft?.profileId ?: activeProfile.id,
                                isIncognito = draft?.isIncognito ?: activeTab.isIncognito
                            )
                            val hdrs = buildMap {
                                if (pageUrl.isNotBlank()) put("Referer", pageUrl)
                                if (ua.isNotBlank()) put("User-Agent", ua)
                                if (cookie.isNotBlank()) put("Cookie", cookie)
                            }
                            videoSession = VideoPlaybackSession(
                                title = title,
                                url = url,
                                headers = hdrs,
                                qualityCandidates = (pageDetectedMedia + grabberItems).distinctBy { it.url }
                            )
                        }
                    ) { Text("Built-in Player") }
                }
            )
        }

        // Full-screen native Material 3 Video Player (Media3 ExoPlayer + SubtitleView)
        videoSession?.let { session ->
            FullScreenVideoPlayer(
                session = session,
                autoPlay = extraSettings.videoAutoPlay,
                looping = extraSettings.videoLooping,
                mutedByDefault = extraSettings.videoMutedByDefault,
                showControlsInitially = extraSettings.videoShowControls,
                defaultSpeed = extraSettings.videoPlaybackSpeed,
                keepScreenOn = extraSettings.videoKeepScreenOn,
                backgroundPlayback = extraSettings.backgroundPlayback,
                onToggleBackgroundPlayback = { enabled ->
                    val next = extraSettings.copy(backgroundPlayback = enabled)
                    extraSettings = next
                    store.saveExtraSettings(next)
                },
                onPlayExternal = { externalUrl ->
                    videoSession = null
                    playExternal(externalUrl)
                },
                onDismiss = { videoSession = null },
                preferredSubtitleLanguage = extraSettings.preferredSubtitleLanguage,
                autoSelectSubtitles = extraSettings.autoSelectSubtitles
            )
        }

        // Website's own fullscreen video view (used when Side Window toggle is OFF or stream is DRM/blob)
        websiteFullscreenView?.let { (customView, callback) ->
            BackHandler {
                runCatching { callback.onCustomViewHidden() }
                websiteFullscreenView = null
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = {
                        (customView.parent as? android.view.ViewGroup)?.removeView(customView)
                        customView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Offer to Save Password dialog (Chrome-style prompt on login form submission)
        pendingPasswordSave?.let { req ->
            AlertDialog(
                onDismissRequest = { pendingPasswordSave = null },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Save password?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Site: ${req.host}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                        Text("Username: ${req.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Password: ••••••••", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingPasswordSave = null }) { Text("Not now") }
                },
                confirmButton = {
                    Button(
                        shape = CircleShape,
                        onClick = {
                            val res = PasswordSecurityHelper.upsertOrDetectDuplicate(
                                credentials = credentials.toList(),
                                hostOrUrl = req.host,
                                rawUsername = req.username,
                                password = req.password,
                                idGenerator = { "cred_${store.nextId()}" },
                                nowMs = System.currentTimeMillis()
                            )
                            pendingPasswordSave = null
                            if (res.outcome == CredentialUpsertOutcome.ALREADY_SAVED) {
                                showMessage("This password is already saved for this website.")
                            } else {
                                credentials.clear()
                                credentials.addAll(res.updatedList)
                                val st = store.saveCredentials(credentials)
                                vaultStatus = st
                                vaultErrorMessage = store.lastVaultError
                                val actionWord = if (res.outcome == CredentialUpsertOutcome.UPDATED) "Updated" else "Saved"
                                showMessage(
                                    if (st == VaultStatus.ENCRYPTED || st == VaultStatus.EMPTY) {
                                        "$actionWord password for ${res.host}"
                                    } else {
                                        vaultErrorMessage ?: "Could not save encrypted password"
                                    }
                                )
                            }
                        }
                    ) { Text("Save") }
                }
            )
        }

        autofillPinCred?.let { cred ->
            val targetTabId = autofillPinTabId
            PasswordPinUnlockDialog(
                title = "Autofill Password",
                subtitle = "Enter your browser PIN to fill ${cred.username.ifBlank { cred.host }} on ${cred.host}",
                expectedLength = customPasswordPinLength,
                initialLockoutMs = store.getPasswordPinLockoutRemainingMs(),
                onVerifyPin = { pin -> store.verifyCustomPasswordPin(pin) },
                onSuccess = {
                    autofillPinCred = null
                    autofillPinTabId = -1L
                    val tab = tabs.firstOrNull { it.id == targetTabId }
                    if (tab != null && !tab.isIncognito && PasswordSecurityHelper.isStrictOriginMatch(cred.host, tab.url)) {
                        webViews[targetTabId]?.let { targetWv ->
                            BreezeWebViewFactory.fillCredentials(targetWv, cred.username, cred.password)
                            autofilledTabs[targetTabId] = true
                            showMessage("Filled login for ${cred.username}")
                        }
                    }
                },
                onDismiss = {
                    autofillPinCred = null
                    autofillPinTabId = -1L
                }
            )
        }

        // Legacy dialog slot intentionally moved to bottom-slide UpdateBottomSheetOverlay above lock gate.

        if (showFavoriteDialog) {
            FavoriteEditorDialog(
                initial = editingFavorite,
                onDismiss = { showFavoriteDialog = false; editingFavorite = null },
                onConfirm = { title, rawUrl ->
                    val normalizedUrl = UrlUtils.normalizeFavoriteUrl(rawUrl)
                    val target = editingFavorite
                    if (target == null) {
                        favorites.add(FavoriteSite(store.nextId(), title, normalizedUrl))
                        showMessage("Added $title")
                    } else {
                        val idx = favorites.indexOfFirst { it.id == target.id }
                        if (idx >= 0) favorites[idx] = target.copy(title = title, url = normalizedUrl)
                        showMessage("Updated $title")
                    }
                    store.saveFavorites(favorites)
                    showFavoriteDialog = false; editingFavorite = null
                }
            )
        }

        if (showSiteInfoDialog) {
            val host = SiteSecurityValidator.normalizeAndValidateHost(activeTab.url)
            val sitePermissionsHere = permissionRecords.filter {
                SiteSecurityValidator.normalizeAndValidateHost(it.host) == host
            }
            val siteBlockCounts = if (host.isNotEmpty()) {
                AdBlocker.siteBlockCountsForHost(host)
            } else {
                app.breeze.browser.browser.adblock.SiteBlockCounts()
            }
            val sslCert = webViews[activeTab.id]?.certificate
            var storageLoading by remember(activeTab.id, host, activeTab.isIncognito) {
                mutableStateOf(!activeTab.isHome && host.isNotEmpty())
            }
            var hasOriginStorage by remember(activeTab.id, host, activeTab.isIncognito) {
                mutableStateOf(false)
            }
            var originStorageBytes by remember(activeTab.id, host, activeTab.isIncognito) {
                mutableLongStateOf(0L)
            }
            var dataRefreshNonce by remember { mutableIntStateOf(0) }

            LaunchedEffect(showSiteInfoDialog, host, activeProfile.id, activeTab.isIncognito, dataRefreshNonce) {
                if (!activeTab.isHome && host.isNotEmpty()) {
                    storageLoading = true
                    SiteSettingsManager.loadOriginStorageUsage(
                        host = host,
                        profileId = activeProfile.id,
                        isIncognito = activeTab.isIncognito
                    ) { hasOrigin, bytes ->
                        hasOriginStorage = hasOrigin
                        originStorageBytes = bytes
                        storageLoading = false
                    }
                } else {
                    storageLoading = false
                    hasOriginStorage = false
                    originStorageBytes = 0L
                }
            }

            val visibleCookieCount = remember(activeTab.url, activeTab.isHome, activeTab.isIncognito, showSiteInfoDialog, dataRefreshNonce) {
                if (activeTab.isHome || activeTab.url.isBlank()) {
                    0
                } else {
                    runCatching {
                        val cm = ProfileWebViewManager.isolatedCookieManagerOrNull(activeProfile.id, isIncognito = activeTab.isIncognito)
                        val raw = cm?.getCookie(activeTab.url).orEmpty()
                        raw.split(';').count { it.isNotBlank() && it.contains('=') }
                    }.getOrDefault(0)
                }
            }
            val tpEnabledHere = if (host.isEmpty()) {
                adBlockEnabled
            } else {
                adBlockEnabled && host !in temporaryAdBlockDisabledHosts && siteConfigs[host]?.adBlockEnabled != false
            }
            val nightModeEnabledHere = if (host.isEmpty()) {
                forceDarkWeb
            } else {
                globalPrivacySnapshot.isNightModeEnabledForHost(host)
            }
            PerSitePrivacyDashboardDialog(
                isHome = activeTab.isHome,
                host = host,
                displayHost = UrlUtils.displayHost(activeTab.url),
                isHttps = UrlUtils.isSecureUrl(activeTab.url),
                isIncognito = activeTab.isIncognito,
                profileLabel = activeProfile.label,
                siteTrackersBlocked = siteBlockCounts.trackersBlocked,
                sslCertificate = sslCert,
                securityTelemetry = tabSecurityTelemetry[activeTab.id] ?: TabSecurityTelemetry(),
                storageLoading = storageLoading,
                hasStorageOrigin = hasOriginStorage,
                storageBytes = originStorageBytes,
                cookieCount = visibleCookieCount,
                trackingProtectionEnabledHere = tpEnabledHere,
                nightModeEnabledHere = nightModeEnabledHere,
                privacyConfig = privacyConfig,
                privacyStats = privacyStats,
                siteConfig = siteConfigs[host],
                sitePermissions = sitePermissionsHere,
                onDismiss = { showSiteInfoDialog = false },
                onToggleTrackingProtection = { enabled ->
                    if (host.isEmpty()) {
                        adBlockEnabled = enabled
                        store.saveAdBlockEnabled(enabled)
                        syncEngineSnapshots()
                        showMessage("Tracking Protection ${if (enabled) "on" else "off"}")
                    } else {
                        if (enabled && !adBlockEnabled) {
                            adBlockEnabled = true
                            store.saveAdBlockEnabled(true)
                        }
                        val prev = siteConfigs[host] ?: SiteConfig(host = host)
                        siteConfigs[host] = prev.copy(adBlockEnabled = enabled)
                        store.saveSiteConfigs(siteConfigs)
                        temporaryAdBlockDisabledHosts = if (enabled) {
                            temporaryAdBlockDisabledHosts - host
                        } else {
                            temporaryAdBlockDisabledHosts + host
                        }
                        syncEngineSnapshots()
                        if (!activeTab.isHome) webViews[activeTab.id]?.reload()
                        showMessage("Tracking Protection ${if (enabled) "on" else "off"} for $host")
                    }
                },
                onToggleNightMode = { enabled ->
                    if (host.isEmpty()) {
                        forceDarkWeb = enabled
                        store.saveForceDarkWeb(enabled)
                        syncEngineSnapshots()
                        webViews.values.forEach { BreezeWebViewFactory.applyForceDark(it, enabled) }
                        showMessage("Night mode ${if (enabled) "on" else "off"}")
                    } else {
                        val normHost = DarkReaderManager.normalizeHost(host)
                        val prev = siteConfigs[host] ?: siteConfigs[normHost] ?: SiteConfig(host = host)
                        siteConfigs[prev.host] = prev.copy(nightModeEnabled = enabled)
                        store.saveSiteConfigs(siteConfigs)
                        syncEngineSnapshots()
                        webViews.values.forEach { wv ->
                            BreezeWebViewFactory.applyForceDark(wv, forceDarkWeb)
                        }
                        showMessage("Night mode ${if (enabled) "on" else "off"} for $host")
                    }
                },
                onOpenSiteSettings = {
                    showSiteInfoDialog = false
                    openSettingsAt(
                        section = SettingsSection.SITE_SETTINGS,
                        siteSub = if (host.isNotEmpty()) SiteSettingsSubSection.ALL_SITES else SiteSettingsSubSection.PERMISSIONS,
                        siteHost = host.takeIf { it.isNotEmpty() }
                    )
                },
                onClearSiteData = {
                    if (host.isNotEmpty()) {
                        SiteSettingsManager.clearSiteData(
                            host = host,
                            profileId = activeProfile.id,
                            isIncognito = activeTab.isIncognito
                        ) { msg ->
                            val now = System.currentTimeMillis()
                            lastCleanupAtMs = now
                            store.saveLastCleanupMs(now)
                            dataRefreshNonce++
                            refreshAllSites()
                            showMessage(msg)
                        }
                    }
                },
                onResetSitePermissions = {
                    if (host.isNotEmpty()) {
                        permissionRecords.removeAll {
                            SiteSecurityValidator.normalizeAndValidateHost(it.host) == host
                        }
                        store.saveSitePermissionRecords(permissionRecords.toList())
                        refreshAllSites()
                        showMessage("Reset permissions for $host")
                    }
                }
            )
        }

        if (showTextSizeDialog) {
            TextSizeDialog(
                currentPercent = textZoomPercent,
                onDismiss = { showTextSizeDialog = false },
                onChangeZoom = { applyTextZoomAll(it) }
            )
        }

        if (showUserAgentDialog) {
            UserAgentDialog(
                isTabDesktop = activeTab.desktopMode,
                isHome = activeTab.isHome,
                globalDesktop = globalDesktopMode,
                onDismiss = { showUserAgentDialog = false },
                onSetTabDesktop = { enabled ->
                    updateTab(activeTab.id) { it.copy(desktopMode = enabled) }
                    store.saveOpenTabs(tabs.toList(), activeTabId)
                    webViews[activeTab.id]?.let { BreezeWebViewFactory.applyDesktopMode(it, enabled, reload = !activeTab.isHome) }
                },
                onSetGlobalDesktop = { enabled ->
                    globalDesktopMode = enabled; store.saveGlobalDesktopMode(enabled)
                    for (i in tabs.indices) tabs[i] = tabs[i].copy(desktopMode = enabled)
                    store.saveOpenTabs(tabs.toList(), activeTabId)
                    webViews.values.forEach { BreezeWebViewFactory.applyDesktopMode(it, enabled, reload = true) }
                }
            )
        }

        if (showClearDataDialog) {
            ClearBrowsingDataDialog(
                historyCount = history.size,
                permissionCount = permissionRecords.size,
                onDismiss = { showClearDataDialog = false },
                onClear = { selection -> runClearBrowsingData(selection) }
            )
        }

        readerArticle?.let { article ->
            ReaderModeOverlay(
                article = article,
                textZoomPercent = textZoomPercent,
                onChangeTextZoom = { applyTextZoomAll(it) },
                onClose = { readerArticle = null }
            )
        }

        antiAdblockPrompt?.let { (detectedHost, signalPhrase) ->
            AlertDialog(
                onDismissRequest = { antiAdblockPrompt = null },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .align(Alignment.End)
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable {
                                    antiAdblockPrompt = null
                                    openSettingsAt(SettingsSection.AD_BLOCKING, scrollAdBlockAlerts = true)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("anti_adblock_turn_off_button")
                        ) {
                            Text(
                                text = "Turn off?",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Open ad-blocking settings to disable this prompt",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text("Anti-Adblock Notice Detected")
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "$detectedHost appears to be showing an ad-blocker warning (\"$signalPhrase\"). Detection is best-effort; Breeze never permanently whitelists sites automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                antiAdblockPrompt = null
                                webViews[activeTab.id]?.reload()
                            },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Reload page")
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                temporaryAdBlockDisabledHosts = temporaryAdBlockDisabledHosts + detectedHost
                                antiAdblockPrompt = null
                                syncEngineSnapshots()
                                refreshOpenWebViewsCosmeticCss()
                                webViews[activeTab.id]?.reload()
                                showMessage("Temporarily disabled protection on $detectedHost for this session")
                            },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Temporarily disable protection for this site")
                        }
                        androidx.compose.material3.OutlinedButton(
                            onClick = {
                                if (adBlockPreset != AdBlockPreset.NORMAL) {
                                    previousAdBlockPreset = adBlockPreset
                                    store.savePreviousAdBlockPreset(adBlockPreset)
                                    adBlockPreset = AdBlockPreset.NORMAL
                                    store.saveAdBlockPreset(AdBlockPreset.NORMAL)
                                    syncEngineSnapshots()
                                    refreshOpenWebViewsCosmeticCss()
                                }
                                antiAdblockPrompt = null
                                webViews[activeTab.id]?.reload()
                                showMessage("Switched to Normal preset")
                            },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Switch to Normal")
                        }
                        TextButton(
                            onClick = {
                                dismissedAntiAdblockHosts.add(detectedHost)
                                antiAdblockPrompt = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Keep blocking")
                        }
                    }
                },
                confirmButton = {}
            )
        }

        sslErrorPrompt?.let { (errHost, errReason) ->
            AlertDialog(
                onDismissRequest = { sslErrorPrompt = null },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Connection Not Private") },
                text = {
                    Text(
                        text = "Breeze blocked the connection to $errHost because the site's security certificate could not be verified.\n\n$errReason\n\nFor your safety, SSL certificate errors cannot be bypassed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    Button(
                        shape = CircleShape,
                        onClick = {
                            sslErrorPrompt = null
                            if (!performBrowserBack(activeTab)) {
                                updateTab(activeTab.id) { it.copy(url = "", title = "New tab", isLoading = false, progress = 0f) }
                            }
                        }
                    ) {
                        Text("Back to safety")
                    }
                }
            )
        }

        pendingWebPermission?.let { (permHost, permTypes, request) ->
            SitePermissionPromptDialog(
                host = permHost,
                permissions = permTypes,
                onAllow = { rememberChoice ->
                    pendingWebPermission = null
                    if (rememberChoice && !activeTab.isIncognito) {
                        permTypes.forEach { t -> saveSitePermissionDecision(permHost, t, PermissionDecision.ALLOW) }
                    }
                    val needed = SiteSettingsManager.androidRuntimePermissionsFor(permTypes)
                    val label = permTypes.joinToString(" & ") { it.title }
                    requestAndroidPermissionsThen(needed, label) { granted ->
                        if (granted) runCatching { request.grant(request.resources) }
                        else runCatching { request.deny() }
                    }
                },
                onBlock = { rememberChoice ->
                    pendingWebPermission = null
                    if (rememberChoice && !activeTab.isIncognito) {
                        permTypes.forEach { t -> saveSitePermissionDecision(permHost, t, PermissionDecision.BLOCK) }
                    }
                    runCatching { request.deny() }
                }
            )
        }

        pendingGeoPermission?.let { (origin, callback) ->
            val geoHost = SiteSecurityValidator.normalizeAndValidateHost(origin).ifBlank { origin }
            SitePermissionPromptDialog(
                host = geoHost,
                permissions = listOf(SitePermissionType.LOCATION),
                onAllow = { rememberChoice ->
                    pendingGeoPermission = null
                    if (rememberChoice && !activeTab.isIncognito) {
                        saveSitePermissionDecision(geoHost, SitePermissionType.LOCATION, PermissionDecision.ALLOW)
                    }
                    requestAndroidPermissionsThen(
                        requiredPerms = SiteSettingsManager.androidRuntimePermissionsFor(listOf(SitePermissionType.LOCATION)),
                        deniedLabel = "Location"
                    ) { granted ->
                        runCatching { callback.invoke(origin, granted, granted && !activeTab.isIncognito) }
                    }
                },
                onBlock = { rememberChoice ->
                    pendingGeoPermission = null
                    if (rememberChoice && !activeTab.isIncognito) {
                        saveSitePermissionDecision(geoHost, SitePermissionType.LOCATION, PermissionDecision.BLOCK)
                    }
                    runCatching { callback.invoke(origin, false, false) }
                }
            )
        }

        pendingExternalAppPrompt?.let { (assessment, rawUri) ->
            ExternalAppPromptDialog(
                assessment = assessment,
                onCancel = { pendingExternalAppPrompt = null },
                onOpen = {
                    pendingExternalAppPrompt = null
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUri)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    } catch (_: Throwable) {
                        showMessage("No app installed for ${assessment.displayTarget}")
                    }
                }
            )
        }

        pendingSuspiciousDownload?.let { (draft, assessment) ->
            SuspiciousDownloadWarningDialog(
                fileName = draft.fileName,
                assessment = assessment,
                onCancel = { pendingSuspiciousDownload = null },
                onProceed = {
                    pendingSuspiciousDownload = null
                    if (!assessment.isBlockedScheme) {
                        newDownloadDraft = draft
                        showNewDownloadDialog = true
                    }
                }
            )
        }

        pendingDuplicatePrompt?.let { req ->
            AlertDialog(
                onDismissRequest = { pendingDuplicatePrompt = null },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("File already exists") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "\"${req.fullDiskName}\" already exists. Do you want to override the existing file or add a duplicate?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                pendingDuplicatePrompt = null
                                commitDownloadSubmission(req, overwriteExisting = true)
                            },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Override")
                        }
                        OutlinedButton(
                            onClick = {
                                pendingDuplicatePrompt = null
                                val uniqueBase = buildDuplicateBaseNameFor(req.cleanBaseName, req.safeExt)
                                commitDownloadSubmission(req, overrideBaseName = uniqueBase, overwriteExisting = false)
                            },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Add Duplicate")
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { pendingDuplicatePrompt = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        pendingIncompatibleLinkPrompt?.let { (item, check) ->
            val probe = check.probe
            AlertDialog(
                onDismissRequest = { pendingIncompatibleLinkPrompt = null },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Incompatible link") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Cannot safely resume \"${item.displayName}\" with the new link. ${check.reason}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { pendingIncompatibleLinkPrompt = null },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Keep Partial File")
                        }
                        if (probe.ok) {
                            OutlinedButton(
                                onClick = {
                                    pendingIncompatibleLinkPrompt = null
                                    val (splitBase, splitExt) = MultiPartDownloader.splitFileNameAndExt(
                                        rawName = probe.fileName,
                                        url = probe.url.ifBlank { item.url },
                                        mimeType = probe.mimeType
                                    )
                                    val newBase = splitBase.ifBlank { item.fileName }
                                    val newExt = probe.extension.ifBlank { splitExt }.ifBlank { item.fileExt }
                                    newDownloadDraft = NewDownloadDraft(
                                        url = probe.url,
                                        fileName = newBase,
                                        fileExt = newExt,
                                        estBytes = probe.contentLength.coerceAtLeast(0L),
                                        mimeType = probe.mimeType,
                                        referer = item.referer
                                    )
                                    showNewDownloadDialog = true
                                },
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Download as New (0%)")
                            }
                        }
                    }
                },
                confirmButton = {}
            )
        }

        // Redirect / New-Window popup confirmation alert
        pendingRedirectPrompt?.let { (sourceTabId, sourceUrl, targetUrl) ->
            AlertDialog(
                onDismissRequest = { pendingRedirectPrompt = null },
                title = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .align(Alignment.End)
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable {
                                    pendingRedirectPrompt = null
                                    openSettingsAt(SettingsSection.AD_BLOCKING, scrollAdBlockAlerts = true)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("redirect_popup_turn_off_button")
                        ) {
                            Text(
                                text = "Turn off?",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Open ad-blocking settings to disable popup alerts",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text("This page is trying to open a new window")
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (sourceUrl.isNotBlank()) {
                            Text(
                                text = "From: ${UrlUtils.displayHost(sourceUrl)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "To: $targetUrl",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Do you want to allow this page to open?",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRedirectPrompt = null }) {
                        Text("No")
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val target = targetUrl
                            val sId = sourceTabId
                            val sUrl = sourceUrl
                            pendingRedirectPrompt = null
                            openPopupChildTab(sId, sUrl, target, true)
                        }
                    ) {
                        Text("Yes")
                    }
                }
            )
        }

        // Compact bottom-left floating update progress indicator (persists across all screens & tabs).
        if (!isProfileLockGateVisible && !showLaunchSplash) {
            val indicatorBottomOffset = if (activePanel == ActivePanel.NONE && toolbarStyle != ToolbarStyle.TOP && !isFullScreen) {
                84.dp
            } else {
                20.dp
            }
            FloatingUpdateProgressIndicator(
                downloadState = updateState.downloadState,
                bottomClearance = indicatorBottomOffset,
                onInstallClick = { AppUpdateManager.installDownloadedApk(context) },
                onOpenPermissionSettings = { AppUpdater.openInstallUnknownAppsSettings(context) },
                onRetryClick = { info -> AppUpdateManager.startDownload(context, info) },
                onCancelOrDismiss = { AppUpdateManager.cancelOrClearDownload(context) },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Smooth bottom-slide update sheet (auto-shown once per new release or via About → Check for Updates).
        if (!isProfileLockGateVisible && !showLaunchSplash) {
            UpdateBottomSheetOverlay(
                visible = updateState.isSheetVisible,
                info = updateState.availableUpdate,
                onUpdateLater = { AppUpdateManager.dismissUpdateSheetLater(context) },
                onUpdateNow = { info -> AppUpdateManager.startDownload(context, info) },
                onOpenReleasePage = { url ->
                    AppUpdateManager.closeUpdateSheetOnly()
                    activePanel = ActivePanel.NONE
                    navigateActiveTab(url)
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Lock gate sits above every screen, sheet, menu, and search overlay so nothing leaks behind it.
        if (isProfileLockGateVisible) {
            ProfileLockGateOverlay(
                profile = activeProfile,
                fallbackProfiles = profiles.filter { it.id != activeProfile.id && !it.isLocked },
                onUnlockClick = {
                    runWithAuth(
                        title = "Unlock ${activeProfile.label}",
                        subtitle = "Confirm your phone PIN or fingerprint to continue"
                    ) {
                        isProfileLockGateVisible = false
                    }
                },
                onSwitchFallback = { alt ->
                    performProfileSwitch(alt)
                },
                onBrowseAsGuest = {
                    enterGuestSession()
                }
            )
        }

        // Compact top-bar pill notification when a download is started, added, or scheduled
        if (!isProfileLockGateVisible && !showLaunchSplash) {
            var lastBanner by remember { mutableStateOf<DownloadPillBanner?>(null) }
            downloadPillBanner?.let { lastBanner = it }
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                    .padding(top = 8.dp, start = 16.dp, end = 16.dp)
            ) {
                AnimatedVisibility(
                    visible = downloadPillBanner != null,
                    enter = slideInVertically(
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                        initialOffsetY = { -it }
                    ) + fadeIn(tween(180)),
                    exit = slideOutVertically(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        targetOffsetY = { -it }
                    ) + fadeOut(tween(180))
                ) {
                    val banner = lastBanner
                    if (banner != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                            shape = CircleShape,
                            shadowElevation = 6.dp,
                            border = BorderStroke(
                                width = 0.5.dp,
                                color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 40.dp)
                                .widthIn(max = 360.dp)
                                .clip(CircleShape)
                                .clickable {
                                    val targetTab = banner.targetTabIndex
                                    downloadPillBanner = null
                                    showTabManager = false
                                    showSearchOverlay = false
                                    isSearchBarExpanded = false
                                    searchLiveQuery = ""
                                    searchClearFocusToken++
                                    overflowExpanded = false
                                    downloadsInitialTabIndex = targetTab
                                    downloadsTabToken++
                                    activePanel = ActivePanel.DOWNLOADS
                                }
                                .testTag("download_top_pill_notification")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_download),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.inversePrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            Text(
                                text = banner.message,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.inverseOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Box(
                                modifier = Modifier
                                    .size(3.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.4f))
                            )
                            Text(
                                text = "View",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.inversePrimary,
                                maxLines = 1
                            )
                            }
                        }
                    }
                }
            }

            // Compact bottom pill notification when blocked elements are saved (consumes all taps cleanly)
            val savedPillBottomPadding = if (
                toolbarStyle != ToolbarStyle.TOP &&
                !isFullScreen &&
                activePanel == ActivePanel.NONE
            ) 68.dp else 16.dp
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(30f)
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                    .padding(bottom = savedPillBottomPadding, start = 16.dp, end = 16.dp)
            ) {
                AnimatedVisibility(
                    visible = showElementsSavedPill,
                    enter = slideInVertically(
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                        initialOffsetY = { it }
                    ) + fadeIn(tween(180)),
                    exit = slideOutVertically(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        targetOffsetY = { it }
                    ) + fadeOut(tween(180))
                ) {
                    Surface(
                        onClick = {
                            if (showElementsSavedPill) {
                                showElementsSavedPill = false
                                showTabManager = false
                                showSearchOverlay = false
                                isSearchBarExpanded = false
                                searchLiveQuery = ""
                                searchClearFocusToken++
                                overflowExpanded = false
                                openSettingsAt(
                                    section = SettingsSection.AD_BLOCKING,
                                    scrollSavedElements = true
                                )
                            }
                        },
                        color = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        shape = CircleShape,
                        shadowElevation = 8.dp,
                        border = BorderStroke(
                            width = 0.5.dp,
                            color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.16f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(max = 360.dp)
                            .testTag("elements_saved_bottom_pill_notification")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = BreezeIcons.Block,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.inversePrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Elements saved",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.inverseOnSurface,
                                maxLines = 1
                            )
                            Box(
                                modifier = Modifier
                                    .size(3.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.4f))
                            )
                            Text(
                                text = "See elements",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.inversePrimary,
                                maxLines = 1,
                                modifier = Modifier.testTag("elements_saved_see_elements_action")
                            )
                        }
                    }
                }
            }
        }

        // Non-standalone Installed Web App host (launched inside browser task from shortcut)
        activeBrowserWebApp?.let { webApp ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(44f)
            ) {
                WebAppHostScreen(
                    app = webApp,
                    onAppUpdated = { updated ->
                        activeBrowserWebApp = updated
                        installedWebApps = WebAppStore.loadAll(context)
                    },
                    onCloseHost = {
                        activeBrowserWebApp = null
                    }
                )
            }
        }

        // Installed Web Apps Manager & per-app permissions/data/uninstall
        if (showInstalledAppsManager) {
            InstalledAppsManagerSheet(
                apps = installedWebApps,
                initialDetailAppId = managerInitialDetailAppId,
                onAppsChanged = { list -> installedWebApps = list },
                onLaunchApp = { app ->
                    showInstalledAppsManager = false
                    managerInitialDetailAppId = null
                    if (app.standalone) {
                        val ok = WebAppAndroidManager.launchApp(context, app)
                        if (!ok) showMessage("Could not launch ${app.effectiveName}")
                    } else {
                        WebAppStore.touchLaunched(context, app.id)
                        activeBrowserWebApp = app
                    }
                },
                onEditApp = { app ->
                    showInstalledAppsManager = false
                    installWebAppLoading = false
                    installWebAppDraft = WebAppDraft(
                        existingAppId = app.id,
                        pageUrl = app.url,
                        startUrl = app.startUrl,
                        scope = app.scope,
                        originHost = app.originHost,
                        name = app.effectiveName,
                        detectedName = app.detectedName,
                        manifestUrl = app.manifestUrl,
                        detectedIconPath = app.detectedIconPath,
                        detectedIconUrl = app.detectedIconUrl,
                        selectedIconPath = app.iconPath ?: app.detectedIconPath,
                        selectedIconUrl = if (app.customIconSelected) null else app.detectedIconUrl,
                        customIconSelected = app.customIconSelected,
                        candidateIconUrls = app.candidateIconUrls,
                        fullScreen = app.fullScreen,
                        standalone = app.standalone,
                        openExternalSeparately = app.openExternalSeparately,
                        isolatedData = app.isolatedData,
                        themeColorHex = app.themeColorHex,
                        backgroundColorHex = app.backgroundColorHex,
                        hasValidManifest = app.manifestUrl != null
                    )
                },
                onShowMessage = { showMessage(it) },
                onDismiss = {
                    showInstalledAppsManager = false
                    managerInitialDetailAppId = null
                }
            )
        }

        // Install / Edit Web App customization sheet
        installWebAppDraft?.let { draft ->
            InstallWebAppSheet(
                draft = draft,
                isLoadingMetadata = installWebAppLoading,
                installedAppsCount = installedWebApps.size,
                onDismiss = {
                    installWebAppDraft = null
                    installWebAppLoading = false
                },
                onConfirm = { finalDraft ->
                    val isEdit = finalDraft.existingAppId != null
                    installWebAppDraft = null
                    installWebAppLoading = false
                    scope.launch {
                        val now = System.currentTimeMillis()
                        val appId = finalDraft.existingAppId ?: WebAppRules.stableAppId(finalDraft.startUrl)
                        val existing = installedWebApps.firstOrNull { it.id == appId }
                        val savedIconPath = if (finalDraft.customIconSelected) {
                            WebAppManifestInspector.commitIconSelection(context, appId, finalDraft.selectedIconPath)
                        } else {
                            finalDraft.detectedIconPath
                        }
                        val app = InstalledWebApp(
                            id = appId,
                            url = finalDraft.pageUrl,
                            startUrl = finalDraft.startUrl,
                            scope = finalDraft.scope,
                            originHost = finalDraft.originHost,
                            name = finalDraft.name,
                            detectedName = finalDraft.detectedName,
                            customName = if (finalDraft.name.trim() != finalDraft.detectedName.trim()) {
                                finalDraft.name.trim()
                            } else {
                                null
                            },
                            manifestUrl = finalDraft.manifestUrl,
                            iconPath = savedIconPath,
                            detectedIconPath = finalDraft.detectedIconPath,
                            detectedIconUrl = finalDraft.detectedIconUrl,
                            customIconSelected = finalDraft.customIconSelected,
                            candidateIconUrls = finalDraft.candidateIconUrls,
                            fullScreen = finalDraft.fullScreen,
                            standalone = finalDraft.standalone,
                            openExternalSeparately = finalDraft.openExternalSeparately,
                            isolatedData = finalDraft.isolatedData,
                            themeColorHex = finalDraft.themeColorHex,
                            backgroundColorHex = finalDraft.backgroundColorHex,
                            installedAtMs = existing?.installedAtMs ?: now,
                            updatedAtMs = now,
                            lastLaunchedMs = existing?.lastLaunchedMs ?: 0L,
                            perAppPermissions = existing?.perAppPermissions.orEmpty()
                        )
                        installedWebApps = WebAppStore.upsert(context, app)
                        val outcome = WebAppAndroidManager.pinOrUpdateShortcut(
                            context = context,
                            app = app,
                            updateOnlyIfPinned = isEdit
                        )
                        val msg = when {
                            isEdit -> "Saved ${app.effectiveName}"
                            outcome == WebAppAndroidManager.ShortcutOutcome.REQUESTED ->
                                "Shortcut requested for ${app.effectiveName}"
                            outcome == WebAppAndroidManager.ShortcutOutcome.UPDATED ->
                                "Updated shortcut for ${app.effectiveName}"
                            outcome == WebAppAndroidManager.ShortcutOutcome.UNSUPPORTED ->
                                "Saved ${app.effectiveName} in Installed web apps (launcher pinning unsupported)"
                            else -> "Saved ${app.effectiveName} in Installed web apps"
                        }
                        showMessage(msg)
                    }
                },
                onOpenManager = {
                    installWebAppDraft = null
                    installWebAppLoading = false
                    installedWebApps = WebAppStore.loadAll(context)
                    managerInitialDetailAppId = null
                    showInstalledAppsManager = true
                },
                onOpenAppSettings = draft.existingAppId?.let { existingId ->
                    {
                        installWebAppDraft = null
                        installWebAppLoading = false
                        installedWebApps = WebAppStore.loadAll(context)
                        managerInitialDetailAppId = existingId
                        showInstalledAppsManager = true
                    }
                }
            )
        }

        if (isCapturingLongScreenshot) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(40f),
                contentAlignment = Alignment.BottomCenter
            ) {
                LongScreenshotCaptureProgressPill(
                    visible = true,
                    progress = longScreenshotProgress,
                    onCancel = { cancelLongScreenshotCapture() },
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 84.dp)
                )
            }
        }

        val editorBitmap = capturedLongScreenshot
        if (editorBitmap != null && !editorBitmap.isRecycled) {
            LongScreenshotEditorDialog(
                bitmap = editorBitmap,
                pageTitle = longScreenshotPageTitle,
                isSaving = isSavingLongScreenshot,
                isSharing = isSharingLongScreenshot,
                savedSuccessfully = longScreenshotSaved,
                statusMessage = longScreenshotStatus,
                onSave = { bounds ->
                    if (!isSavingLongScreenshot) {
                        if (PublicMediaStorageHelper.needsLegacyWritePermission(context)) {
                            pendingScreenshotSaveCrop = bounds
                            legacyScreenshotPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else {
                            isSavingLongScreenshot = true
                            longScreenshotStatus = null
                            scope.launch {
                                val cropped = runCatching {
                                    LongScreenshotEngine.cropBitmap(editorBitmap, bounds)
                                }.getOrElse { err ->
                                    isSavingLongScreenshot = false
                                    longScreenshotStatus = err.message ?: "Failed to crop screenshot"
                                    return@launch
                                }
                                val saveRes = LongScreenshotEngine.saveScreenshotToGallery(
                                    context = context,
                                    bitmap = cropped,
                                    pageTitle = longScreenshotPageTitle
                                )
                                if (cropped !== editorBitmap && !cropped.isRecycled) cropped.recycle()
                                isSavingLongScreenshot = false
                                saveRes.onSuccess { saved ->
                                    longScreenshotSaved = true
                                    longScreenshotStatus = "Saved to ${saved.displayLocation}"
                                }.onFailure { err ->
                                    longScreenshotSaved = false
                                    longScreenshotStatus = err.message ?: "Could not save screenshot"
                                }
                            }
                        }
                    }
                },
                onShare = { bounds ->
                    if (!isSharingLongScreenshot) {
                        isSharingLongScreenshot = true
                        longScreenshotStatus = null
                        scope.launch {
                            val cropped = runCatching {
                                LongScreenshotEngine.cropBitmap(editorBitmap, bounds)
                            }.getOrElse { err ->
                                isSharingLongScreenshot = false
                                longScreenshotStatus = err.message ?: "Failed to crop screenshot"
                                return@launch
                            }
                            val uriRes = LongScreenshotEngine.prepareShareScreenshotUri(
                                context = context,
                                bitmap = cropped,
                                pageTitle = longScreenshotPageTitle
                            )
                            if (cropped !== editorBitmap && !cropped.isRecycled) cropped.recycle()
                            isSharingLongScreenshot = false
                            uriRes.onSuccess { uri ->
                                runCatching {
                                    LongScreenshotEngine.launchShareScreenshot(context, uri, longScreenshotPageTitle)
                                }.onFailure { err ->
                                    longScreenshotStatus = err.message ?: "No app available to share screenshot"
                                }
                            }.onFailure { err ->
                                longScreenshotStatus = err.message ?: "Could not prepare screenshot to share"
                            }
                        }
                    }
                },
                onDismiss = { dismissLongScreenshotEditor() }
            )
        }

        if (showLaunchSplash) {
            BreezeLaunchSplashOverlay(
                onFinished = { showLaunchSplash = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
    }
}

private fun matchesShortcut(event: KeyEvent, comboRaw: String): Boolean {
    val parts = comboRaw.split('+').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    if (parts.isEmpty()) return false
    val needCtrl = "ctrl" in parts || "control" in parts
    val needShift = "shift" in parts
    val needAlt = "alt" in parts
    if (event.isCtrlPressed != needCtrl || event.isShiftPressed != needShift || event.isAltPressed != needAlt) {
        return false
    }
    val keyToken = parts.lastOrNull { it !in setOf("ctrl", "control", "shift", "alt") } ?: return false
    val expectedKey = when (keyToken) {
        "a" -> Key.A; "b" -> Key.B; "c" -> Key.C; "d" -> Key.D; "e" -> Key.E
        "f" -> Key.F; "g" -> Key.G; "h" -> Key.H; "i" -> Key.I; "j" -> Key.J
        "k" -> Key.K; "l" -> Key.L; "m" -> Key.M; "n" -> Key.N; "o" -> Key.O
        "p" -> Key.P; "q" -> Key.Q; "r" -> Key.R; "s" -> Key.S; "t" -> Key.T
        "u" -> Key.U; "v" -> Key.V; "w" -> Key.W; "x" -> Key.X; "y" -> Key.Y
        "z" -> Key.Z
        "0" -> Key.Zero; "1" -> Key.One; "2" -> Key.Two; "3" -> Key.Three; "4" -> Key.Four
        "5" -> Key.Five; "6" -> Key.Six; "7" -> Key.Seven; "8" -> Key.Eight; "9" -> Key.Nine
        "left", "←" -> Key.DirectionLeft
        "right", "→" -> Key.DirectionRight
        "up", "↑" -> Key.DirectionUp
        "down", "↓" -> Key.DirectionDown
        "enter" -> Key.Enter
        "backspace" -> Key.Backspace
        "escape", "esc" -> Key.Escape
        "f1" -> Key.F1; "f2" -> Key.F2; "f3" -> Key.F3; "f4" -> Key.F4
        "f5" -> Key.F5; "f6" -> Key.F6; "f7" -> Key.F7; "f8" -> Key.F8
        "f9" -> Key.F9; "f10" -> Key.F10; "f11" -> Key.F11; "f12" -> Key.F12
        else -> return false
    }
    return event.key == expectedKey
}

private data class PendingDownloadRequest(
    val url: String,
    val cleanBaseName: String,
    val safeExt: String,
    val mimeType: String,
    val estBytes: Long,
    val storagePath: String,
    val parts: Int,
    val retryLimit: Int,
    val speedLimitKBps: Int,
    val scheduleHHMM: String?,
    val startImmediately: Boolean,
    val referer: String,
    val userAgent: String,
    val cookies: String,
    val fullDiskName: String,
    val profileId: String = "personal",
    val isIncognito: Boolean = false
)

private data class DownloadPillBanner(
    val id: Long,
    val message: String,
    val targetTabIndex: Int
)
