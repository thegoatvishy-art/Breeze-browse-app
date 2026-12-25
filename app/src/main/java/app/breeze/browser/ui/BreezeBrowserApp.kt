package app.breeze.browser.ui

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon as AndroidIcon
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.breeze.browser.R
import app.breeze.browser.browser.AdBlocker
import app.breeze.browser.browser.BreezeWebViewFactory
import app.breeze.browser.browser.DownloadNotificationManager
import app.breeze.browser.browser.MultiPartDownloader
import app.breeze.browser.browser.PrivacySnapshot
import app.breeze.browser.browser.ProfileWebViewManager
import app.breeze.browser.browser.TabPreviewCache
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.browser.WebViewCallbacks
import app.breeze.browser.browser.globalPrivacySnapshot
import app.breeze.browser.data.ActivePanel
import app.breeze.browser.data.ArchivedTabEntry
import app.breeze.browser.data.ArchivedTabGroup
import app.breeze.browser.data.BackupCategory
import app.breeze.browser.data.BlockedElementRule
import app.breeze.browser.data.BookmarkItem
import app.breeze.browser.data.BrowserProfile
import app.breeze.browser.data.BrowserShortcutAction
import app.breeze.browser.data.BrowserStore
import app.breeze.browser.data.BrowserTab
import app.breeze.browser.data.ContextMenuOption
import app.breeze.browser.data.CustomizationSubSection
import app.breeze.browser.data.DownloadItem
import app.breeze.browser.data.ElementPickerState
import app.breeze.browser.data.FavoriteSite
import app.breeze.browser.data.HistoryItem
import app.breeze.browser.data.MediaItem
import app.breeze.browser.data.NewDownloadDraft
import app.breeze.browser.data.PROFILE_WALLPAPER_PRESETS
import app.breeze.browser.data.ReaderArticle
import app.breeze.browser.data.SavedCredential
import app.breeze.browser.data.SavedPageItem
import app.breeze.browser.data.SettingsSection
import app.breeze.browser.data.SideWindowOption
import app.breeze.browser.data.SiteConfig
import app.breeze.browser.data.TabGroup
import app.breeze.browser.data.TabSwitcherStyle
import app.breeze.browser.data.ThemeMode
import app.breeze.browser.data.ToolbarStyle
import app.breeze.browser.data.AppUpdateCheckResult
import app.breeze.browser.data.AppUpdateInfo
import app.breeze.browser.data.AppUpdater
import app.breeze.browser.data.PasswordSaveRequest
import app.breeze.browser.data.UpdateAvailableDialog
import app.breeze.browser.data.UpdateDownloadProgress
import app.breeze.browser.data.VideoPlaybackSession
import app.breeze.browser.data.UserAgentMode
import app.breeze.browser.data.UserScriptEntry
import app.breeze.browser.data.WebContextHitTarget
import app.breeze.browser.ui.components.BreezeCombinedToolbar
import app.breeze.browser.ui.components.BreezeIcons
import app.breeze.browser.ui.components.BreezeSplitBottomToolbar
import app.breeze.browser.ui.components.BreezeSplitTopToolbar
import app.breeze.browser.ui.components.BrowserTabBar
import app.breeze.browser.ui.components.FullScreenVideoPlayer
import app.breeze.browser.ui.components.ChromeStyleOverflowMenu
import app.breeze.browser.ui.components.ClearBrowsingDataDialog
import app.breeze.browser.ui.components.ElementPickerOverlay
import app.breeze.browser.ui.components.FavoriteEditorDialog
import app.breeze.browser.ui.components.FindInPageBar
import app.breeze.browser.ui.components.MediaGrabberSheet
import app.breeze.browser.ui.components.NewDownloadDialog
import app.breeze.browser.ui.components.ProfileAuthHelper
import app.breeze.browser.ui.components.ProfileEditorDialog
import app.breeze.browser.ui.components.ProfileLockGateOverlay
import app.breeze.browser.ui.components.ProfileSwitcherDialog
import app.breeze.browser.ui.components.ReaderModeOverlay
import app.breeze.browser.ui.components.RecentStyleTabSwitcher
import app.breeze.browser.ui.components.TabManagerOverlay
import app.breeze.browser.ui.components.TextSizeDialog
import app.breeze.browser.ui.components.UserAgentDialog
import app.breeze.browser.ui.components.VideoPlayerLauncherDialog
import app.breeze.browser.ui.components.WebContextMenuDialog
import app.breeze.browser.ui.components.formatTime12h
import app.breeze.browser.ui.home.HomePage
import app.breeze.browser.ui.panels.AboutPanel
import app.breeze.browser.ui.panels.BookmarksPanel
import app.breeze.browser.ui.panels.DownloadsPanel
import app.breeze.browser.ui.panels.HistoryPanel
import app.breeze.browser.ui.panels.SavedPagesPanel
import app.breeze.browser.ui.panels.SettingsPanel
import app.breeze.browser.ui.theme.BreezeTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun BreezeBrowserApp(
    windowSizeClass: WindowSizeClass,
    initialExternalUrl: String? = null,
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
    val tabManagerSnackbarState = remember { SnackbarHostState() }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled dynamically when notifying. */ }

    // Dynamic isolated profiles (Personal / Work / Study + user-created)
    val profiles = remember { mutableStateListOf<BrowserProfile>().apply { addAll(store.loadProfiles()) } }
    var activeProfile by remember { mutableStateOf(store.activeProfile) }
    var isProfileLockGateVisible by remember {
        mutableStateOf(activeProfile.isLocked && ProfileAuthHelper.isDeviceSecure(context))
    }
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
    var colorPalette by remember { mutableStateOf(store.loadColorPalette()) }
    var forceDarkWeb by remember { mutableStateOf(store.loadForceDarkWeb()) }
    var tabViewMode by remember { mutableStateOf(store.loadTabViewMode()) }
    var tabSwitcherStyle by remember { mutableStateOf(store.loadTabSwitcherStyle()) }
    var downloadsViewMode by remember { mutableStateOf(store.loadDownloadsViewMode()) }
    var textZoomPercent by remember { mutableIntStateOf(store.loadTextZoomPercent()) }
    var globalDesktopMode by remember { mutableStateOf(store.loadGlobalDesktopMode()) }
    var httpsOnlyMode by remember { mutableStateOf(store.loadHttpsOnlyMode()) }
    var globalJsEnabled by remember { mutableStateOf(store.loadJavaScriptEnabled()) }
    var adBlockEnabled by remember { mutableStateOf(store.loadAdBlockEnabled()) }
    var blockedAdsCount by remember { mutableLongStateOf(store.loadBlockedAdsCount()) }
    var downloadSettings by remember { mutableStateOf(store.loadDownloadSettings()) }
    var extraSettings by remember { mutableStateOf(store.loadExtraSettings()) }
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
    val savedPages = remember { mutableStateListOf<SavedPageItem>().apply { addAll(store.loadSavedPages()) } }
    val customFilterDomains = remember { mutableStateListOf<String>().apply { addAll(store.loadCustomFilterDomains()) } }
    val siteConfigs = remember { mutableStateMapOf<String, SiteConfig>().apply { putAll(store.loadSiteConfigs()) } }
    val elementRules = remember { mutableStateListOf<BlockedElementRule>().apply { addAll(store.loadBlockedElementRules()) } }
    val credentials = remember { mutableStateListOf<SavedCredential>().apply { addAll(store.loadCredentials()) } }
    val userScripts = remember { mutableStateListOf<UserScriptEntry>().apply { addAll(store.loadUserScripts()) } }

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
    val archivedTabs = remember { mutableStateListOf<ArchivedTabEntry>().apply { addAll(store.loadArchivedTabs()) } }
    val archivedGroups = remember { mutableStateListOf<ArchivedTabGroup>().apply { addAll(store.loadArchivedGroups()) } }
    var activeTabId by remember { mutableLongStateOf(initialTabId) }
    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull() ?: BrowserTab(id = -1L)

    // Pooled native WebView instances & active parallel download jobs
    val webViews = remember { mutableStateMapOf<Long, WebView>() }
    val downloadJobs = remember { mutableMapOf<Long, Job>() }
    val downloadHeaders = remember { mutableStateMapOf<Long, Pair<String, String>>() }
    val lastNotifMs = remember { mutableMapOf<Long, Long>() }

    // UI overlay state
    var activePanel by remember { mutableStateOf(ActivePanel.NONE) }
    var settingsInitialSection by remember { mutableStateOf<SettingsSection?>(null) }
    var settingsInitialCustomSub by remember { mutableStateOf<CustomizationSubSection?>(null) }
    var settingsScrollToGrabber by remember { mutableStateOf(false) }
    var settingsScrollToVideoPlayer by remember { mutableStateOf(false) }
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

    // Full-screen built-in player session, website fullscreen fallback view, and Home shortcut popup
    var videoSession by remember { mutableStateOf<VideoPlaybackSession?>(null) }
    var websiteFullscreenView by remember {
        mutableStateOf<Pair<android.view.View, android.webkit.WebChromeClient.CustomViewCallback>?>(null)
    }
    var playOnlineChoice by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showVideoLauncherDialog by remember { mutableStateOf(false) }

    // App update state (checked silently once per launch)
    var availableUpdateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var updateLaterDismissed by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateDownloadProgress by remember { mutableStateOf<UpdateDownloadProgress?>(null) }
    var updateDownloadError by remember { mutableStateOf<String?>(null) }

    // Password save offer & autofill suggestion state
    var pendingPasswordSave by remember { mutableStateOf<PasswordSaveRequest?>(null) }
    var autofillHostPrompt by remember { mutableStateOf<String?>(null) }
    var pendingAutofillCred by remember { mutableStateOf<SavedCredential?>(null) }

    LaunchedEffect(Unit) {
        when (val res = AppUpdater.checkLatestRelease(context)) {
            is AppUpdateCheckResult.Available -> availableUpdateInfo = res.info
            else -> Unit
        }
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

    var isMeteredNetwork by remember { mutableStateOf(MultiPartDownloader.isActiveNetworkMetered(context)) }
    val isExpandedWidth = windowSizeClass.widthSizeClass == WindowWidthSizeClass.Expanded

    fun syncEngineSnapshots(resetBlockedCounterTo: Long? = null) {
        val disabledAdBlockHosts = siteConfigs.values
            .filter { it.adBlockEnabled == false }
            .map { it.host }
            .toSet()
        AdBlocker.updateSnapshot(
            globalEnabled = adBlockEnabled,
            customDomains = customFilterDomains.toList(),
            disabledPageHosts = disabledAdBlockHosts,
            initialCount = resetBlockedCounterTo
        )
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
            dataSaverDisabledSites = dataSaverDisabledSites
        )
        WebView.setWebContentsDebuggingEnabled(extraSettings.webDebuggingEnabled)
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
                        syncEngineSnapshots()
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
        } catch (_: Exception) {}
        onDispose {
            try {
                cm?.unregisterNetworkCallback(callback)
            } catch (_: Exception) {}
        }
    }

    remember {
        syncEngineSnapshots(resetBlockedCounterTo = blockedAdsCount)
        true
    }

    LaunchedEffect(blockedAdsCount) {
        delay(500L)
        store.saveBlockedAdsCount(blockedAdsCount)
    }

    LaunchedEffect(tabs.toList(), activeTabId) {
        delay(400L)
        store.saveOpenTabs(tabs.toList(), activeTabId)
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

    fun showMessage(msg: String) {
        scope.launch {
            snackbarHostState.showSnackbar(msg)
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
                showMessage("Filled login for ${cred.username}")
            }
            autofillHostPrompt = null
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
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
        colorPalette = store.loadColorPalette()
        forceDarkWeb = store.loadForceDarkWeb()
        tabViewMode = store.loadTabViewMode()
        tabSwitcherStyle = store.loadTabSwitcherStyle()
        downloadsViewMode = store.loadDownloadsViewMode()
        textZoomPercent = store.loadTextZoomPercent()
        globalDesktopMode = store.loadGlobalDesktopMode()
        httpsOnlyMode = store.loadHttpsOnlyMode()
        globalJsEnabled = store.loadJavaScriptEnabled()
        adBlockEnabled = store.loadAdBlockEnabled()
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
        credentials.clear(); credentials.addAll(store.loadCredentials())
        userScripts.clear(); userScripts.addAll(store.loadUserScripts())
        tabGroups.clear(); tabGroups.addAll(store.loadTabGroups())
        archivedTabs.clear(); archivedTabs.addAll(store.loadArchivedTabs())
        archivedGroups.clear(); archivedGroups.addAll(store.loadArchivedGroups())
        syncEngineSnapshots(resetBlockedCounterTo = blockedAdsCount)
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

    fun performProfileSwitch(profile: BrowserProfile) {
        val outgoingId = activeProfile.id
        store.saveBlockedAdsCount(blockedAdsCount)
        store.saveOpenTabs(tabs.toList(), activeTabId)

        if (!ProfileWebViewManager.isMultiProfileSupported()) {
            val knownHosts = buildSet {
                tabs.mapNotNull { UrlUtils.canonicalHost(it.url).takeIf(String::isNotBlank) }.forEach(::add)
                history.mapNotNull { UrlUtils.canonicalHost(it.url).takeIf(String::isNotBlank) }.forEach(::add)
                bookmarks.mapNotNull { UrlUtils.canonicalHost(it.url).takeIf(String::isNotBlank) }.forEach(::add)
            }
            ProfileWebViewManager.swapFallbackCookiesIfNeeded(context, outgoingId, profile.id, knownHosts)
        }

        downloadJobs.values.forEach { it.cancel() }
        downloadJobs.clear()
        webViews.values.forEach { BreezeWebViewFactory.destroySafely(it) }
        webViews.clear()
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
        settingsScrollToGrabber = false
        settingsScrollToVideoPlayer = false
        showMessage("Switched to ${profile.label} profile")
    }

    fun switchToProfile(profile: BrowserProfile, skipAuth: Boolean = false) {
        if (profile.id == activeProfile.id) return
        if (profile.isLocked && !skipAuth) {
            runWithAuth(
                title = "Unlock ${profile.label}",
                subtitle = "Confirm your phone PIN or fingerprint to open this profile"
            ) {
                performProfileSwitch(profile)
            }
        } else {
            performProfileSwitch(profile)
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
            if (deletingActive) {
                downloadJobs.values.forEach { it.cancel() }
                downloadJobs.clear()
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
        val idx = downloads.indexOfFirst { it.id == downloadId }
        if (idx >= 0) {
            val paused = downloads[idx].copy(status = DownloadItem.STATUS_PAUSED, speedBytesPerSec = 0L)
            downloads[idx] = paused
            store.saveDownloads(downloads)
            if (downloadSettings.showProgressNotification) {
                DownloadNotificationManager.showProgress(context, paused)
            }
        }
    }

    fun cancelDownloadById(downloadId: Long) {
        downloadJobs.remove(downloadId)?.cancel()
        lastNotifMs.remove(downloadId)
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
        val job = scope.launch {
            val idx0 = downloads.indexOfFirst { it.id == item.id }
            if (idx0 >= 0) {
                val started = downloads[idx0].copy(
                    status = DownloadItem.STATUS_DOWNLOADING,
                    speedBytesPerSec = 0L
                )
                downloads[idx0] = started
                store.saveDownloads(downloads)
                if (downloadSettings.showProgressNotification) {
                    DownloadNotificationManager.showProgress(context, started)
                }
            }

            val hdr = downloadHeaders[item.id]
            val existingPath = item.filePath.takeIf { it.startsWith("/") && File(it).parentFile?.name == "Breeze" }
            val outDir = MultiPartDownloader.defaultOutputDir(context)
            val result = MultiPartDownloader.downloadFile(
                context = context,
                url = item.url,
                fileName = item.fileName,
                partsRequested = item.customParts.coerceIn(1, 32),
                retryLimit = item.retryLimit,
                retryIntervalSec = downloadSettings.retryIntervalSec,
                speedLimitKBps = item.speedLimitKBps,
                outputDir = outDir,
                userAgent = hdr?.second?.takeIf { it.isNotBlank() },
                referer = hdr?.first?.takeIf { it.isNotBlank() },
                existingFilePath = existingPath,
                onProgress = { progress ->
                    // Marshal progress updates onto the main thread so Compose snapshots update live.
                    mainHandler.post {
                        val idx = downloads.indexOfFirst { it.id == item.id }
                        if (idx >= 0 && downloads[idx].status == DownloadItem.STATUS_DOWNLOADING) {
                            val updated = downloads[idx].copy(
                                downloadedBytes = progress.downloadedBytes,
                                totalBytes = if (progress.totalBytes > 0L) progress.totalBytes else downloads[idx].totalBytes,
                                speedBytesPerSec = progress.speedBytesPerSec,
                                partsProgress = progress.partsProgress,
                                resumable = progress.resumable,
                                filePath = progress.filePath.ifBlank { downloads[idx].filePath },
                                status = DownloadItem.STATUS_DOWNLOADING
                            )
                            downloads[idx] = updated

                            if (downloadSettings.showProgressNotification) {
                                val now = System.currentTimeMillis()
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
            val finalIdx = downloads.indexOfFirst { it.id == item.id }
            if (finalIdx >= 0) {
                result.onSuccess { file ->
                    val done = downloads[finalIdx].copy(
                        status = DownloadItem.STATUS_COMPLETED,
                        filePath = file.absolutePath,
                        downloadedBytes = file.length(),
                        totalBytes = file.length(),
                        speedBytesPerSec = 0L,
                        partsProgress = List(downloads[finalIdx].customParts.coerceIn(1, 16)) { 1f }
                    )
                    downloads[finalIdx] = done
                    downloadHeaders.remove(item.id)
                    store.saveDownloads(downloads)
                    if (downloadSettings.showProgressNotification) {
                        DownloadNotificationManager.showCompleted(context, done)
                    }
                    if (downloadSettings.completeSoundEnabled) {
                        MultiPartDownloader.playCompleteChime()
                    }
                    showMessage("Downloaded ${file.name}")

                    // Auto-start next queued download if capacity is available
                    val nextQueued = downloads.firstOrNull { it.status == DownloadItem.STATUS_QUEUED }
                    if (nextQueued != null) {
                        launchMultiPartDownload(nextQueued)
                    }
                }.onFailure { err ->
                    if (downloads[finalIdx].status == DownloadItem.STATUS_DOWNLOADING) {
                        val failed = downloads[finalIdx].copy(
                            status = DownloadItem.STATUS_FAILED,
                            speedBytesPerSec = 0L
                        )
                        downloads[finalIdx] = failed
                        store.saveDownloads(downloads)
                        val reason = err.message.orEmpty().ifBlank { "Download failed" }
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
        userAgent: String = ""
    ) {
        val safeExt = fileExt.ifBlank { MultiPartDownloader.extractExt(fileName) }
        val newId = store.nextId()
        if (referer.isNotBlank() || userAgent.isNotBlank()) {
            downloadHeaders[newId] = referer to userAgent
        }
        val record = DownloadItem(
            id = newId,
            fileName = fileName.ifBlank { "download" },
            url = url,
            systemDownloadId = -1L,
            createdAt = System.currentTimeMillis(),
            mimeType = mimeType,
            status = when {
                scheduleHHMM != null -> DownloadItem.STATUS_SCHEDULED
                startImmediately -> DownloadItem.STATUS_DOWNLOADING
                else -> DownloadItem.STATUS_PAUSED
            },
            totalBytes = estBytes.coerceAtLeast(0L),
            filePath = storagePath,
            scheduledAtMs = if (scheduleHHMM != null) System.currentTimeMillis() else 0L,
            scheduleTime = scheduleHHMM.orEmpty(),
            customParts = parts.coerceIn(1, 32),
            retryLimit = retryLimit.coerceIn(0, 20),
            speedLimitKBps = speedLimitKBps.coerceAtLeast(0),
            fileExt = safeExt
        )
        downloads.add(0, record)
        store.saveDownloads(downloads)
        if (scheduleHHMM != null) {
            showMessage("Scheduled for ${formatTime12h(scheduleHHMM)}")
        } else if (startImmediately) {
            launchMultiPartDownload(record)
        }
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

    fun getOrCreateWebView(tab: BrowserTab): WebView {
        return webViews.getOrPut(tab.id) {
            BreezeWebViewFactory.create(
                context = context,
                profileId = activeProfile.id,
                isIncognito = tab.isIncognito,
                desktopMode = tab.desktopMode,
                textZoomPercent = textZoomPercent,
                userAgentMode = if (tab.desktopMode) UserAgentMode.DESKTOP else extraSettings.userAgentMode,
                customUserAgent = extraSettings.customUserAgent,
                callbacksProvider = {
                    val current = tabs.firstOrNull { it.id == tab.id }
                    WebViewCallbacks(
                        onPageStarted = { url ->
                            updateTab(tab.id) {
                                it.copy(url = url, isLoading = true, progress = 0.08f)
                            }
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
                            if (current?.isIncognito == false) recordHistory(title, url)
                            webViews[tab.id]?.let { wv ->
                                if (extraSettings.dataSaverEnabled && extraSettings.reduceMedia) {
                                    wv.settings.loadsImagesAutomatically = false
                                }
                                autoScanPageMedia(wv, tab.id)
                                TabPreviewCache.capture(tab.id, wv)
                            }
                        },
                        onProgressChanged = { p ->
                            updateTab(tab.id) { it.copy(progress = p, isLoading = p < 0.99f) }
                        },
                        onTitleChanged = { title ->
                            updateTab(tab.id) { it.copy(title = title) }
                        },
                        onDownloadRequested = { url, name, mime, referer, ua ->
                            newDownloadDraft = NewDownloadDraft(
                                url = url,
                                fileName = name,
                                fileExt = MultiPartDownloader.extractExt(name),
                                mimeType = mime.orEmpty(),
                                referer = referer,
                                userAgent = ua
                            )
                            showNewDownloadDialog = true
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
                        onPasswordFormSubmitted = { host, username, password ->
                            val active = tabs.firstOrNull { it.id == activeTabId }
                            if (active != null && !active.isIncognito && extraSettings.autofillEnabled) {
                                val exactExists = credentials.any {
                                    UrlUtils.canonicalHost(it.host) == host &&
                                        it.username == username &&
                                        it.password == password
                                }
                                if (!exactExists) {
                                    pendingPasswordSave = PasswordSaveRequest(host, username, password)
                                }
                            }
                        },
                        onPasswordFieldFocused = { host ->
                            val active = tabs.firstOrNull { it.id == activeTabId }
                            if (active != null && !active.isIncognito && extraSettings.autofillEnabled) {
                                val hasMatch = credentials.any {
                                    UrlUtils.canonicalHost(it.host) == host ||
                                        host.endsWith(".${UrlUtils.canonicalHost(it.host)}")
                                }
                                if (hasMatch) autofillHostPrompt = host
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
                                    val cm = ProfileWebViewManager.cookieManagerFor(activeProfile.id)
                                    val cookie = listOfNotNull(
                                        runCatching { cm.getCookie(directUrl) }.getOrNull(),
                                        if (referer.isNotBlank()) runCatching { cm.getCookie(referer) }.getOrNull() else null
                                    ).flatMap { it.split(";") }
                                        .map { it.trim() }
                                        .filter { it.contains("=") }
                                        .associate { it.substringBefore("=") to it.substringAfter("=") }
                                        .entries.joinToString("; ") { "${it.key}=${it.value}" }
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
                        }
                    )
                }
            )
        }
    }

    fun switchToRelativeTab(delta: Int) {
        if (tabs.size <= 1) return
        val idx = tabs.indexOfFirst { it.id == activeTabId }
        if (idx < 0) return
        val nextIdx = ((idx + delta) % tabs.size + tabs.size) % tabs.size
        val nextTab = tabs[nextIdx]
        activeTabId = nextTab.id
        isScrollingDown = false
        showFindBar = false
        findQuery = ""; findActiveMatch = 0; findTotalMatches = 0
        showElementPicker = false; pickerState = ElementPickerState()
        webViews[nextTab.id]?.let { autoScanPageMedia(it, nextTab.id) } ?: run { pageDetectedMedia = emptyList() }
    }

    fun navigateActiveTab(rawInput: String) {
        val resolved = UrlUtils.resolveInput(rawInput, searchEngine, extraSettings.customSearchUrlTemplate)
        val targetUrl = UrlUtils.upgradeToHttpsIfNeeded(resolved, httpsOnlyMode)
        if (targetUrl.isBlank()) return
        val host = UrlUtils.canonicalHost(targetUrl)
        if (host.isNotEmpty() && globalPrivacySnapshot.isSiteBlocked(host)) {
            showMessage("Blocked $host from opening")
            return
        }
        val tab = tabs.firstOrNull { it.id == activeTabId } ?: return
        showElementPicker = false
        pickerState = ElementPickerState()
        isScrollingDown = false
        val wv = getOrCreateWebView(tab)
        updateTab(tab.id) {
            it.copy(url = targetUrl, title = UrlUtils.displayHost(targetUrl), isLoading = true, progress = 0.08f)
        }
        wv.loadUrl(targetUrl)
        if (!isExpandedWidth) activePanel = ActivePanel.NONE
    }

    fun openUrlInNewTab(rawInput: String) {
        val resolved = UrlUtils.resolveInput(rawInput, searchEngine, extraSettings.customSearchUrlTemplate)
        val targetUrl = UrlUtils.upgradeToHttpsIfNeeded(resolved, httpsOnlyMode)
        if (targetUrl.isBlank()) return
        val host = UrlUtils.canonicalHost(targetUrl)
        if (host.isNotEmpty() && globalPrivacySnapshot.isSiteBlocked(host)) {
            showMessage("Blocked $host from opening")
            return
        }
        val current = tabs.firstOrNull { it.id == activeTabId }
        val newTab = BrowserTab(
            id = store.nextId(),
            title = UrlUtils.displayHost(targetUrl),
            url = targetUrl,
            isIncognito = current?.isIncognito ?: false,
            isLoading = true,
            progress = 0.08f,
            desktopMode = globalDesktopMode
        )
        tabs.add(newTab)
        activeTabId = newTab.id
        showElementPicker = false
        pickerState = ElementPickerState()
        showFindBar = false
        findQuery = ""
        isScrollingDown = false
        pageDetectedMedia = emptyList()
        val wv = getOrCreateWebView(newTab)
        wv.loadUrl(targetUrl)
        if (!isExpandedWidth) activePanel = ActivePanel.NONE
    }

    fun goHome() {
        val tab = tabs.firstOrNull { it.id == activeTabId } ?: return
        showFindBar = false
        showElementPicker = false
        pickerState = ElementPickerState()
        pageDetectedMedia = emptyList()
        findQuery = ""
        activePanel = ActivePanel.NONE

        if (!tab.isHome) {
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
        val newTab = BrowserTab(
            id = store.nextId(),
            title = if (incognito) "Incognito" else "New tab",
            isIncognito = incognito,
            desktopMode = globalDesktopMode
        )
        tabs.add(newTab)
        activeTabId = newTab.id
        activePanel = ActivePanel.NONE
        showFindBar = false
        pageDetectedMedia = emptyList()
    }

    fun closeTabInternal(tabId: Long) {
        val wv = webViews.remove(tabId)
        if (wv != null) BreezeWebViewFactory.destroySafely(wv)
        tabs.removeAll { it.id == tabId }
        ensureActiveTabValid()
        pruneEmptyGroups()
    }

    fun deleteTabsWithUndo(ids: List<Long>, message: String) {
        val removedTabs = tabs.filter { it.id in ids }
        if (removedTabs.isEmpty()) return
        val prevGroups = tabGroups.toList()
        val prevActive = activeTabId

        removedTabs.forEach { t ->
            webViews.remove(t.id)?.let { BreezeWebViewFactory.destroySafely(it) }
        }
        tabs.removeAll { it.id in ids }
        ensureActiveTabValid()
        pruneEmptyGroups()

        showUndoSnackbar(tabManagerSnackbarState, message) {
            if (tabs.size == 1 && tabs.first().isHome && tabs.first().id != prevActive) tabs.clear()
            removedTabs.forEach { rt -> if (tabs.none { it.id == rt.id }) tabs.add(rt) }
            tabGroups.clear(); tabGroups.addAll(prevGroups); store.saveTabGroups(tabGroups)
            activeTabId = prevActive
            ensureActiveTabValid()
        }
    }

    fun archiveTabsWithUndo(ids: List<Long>, message: String) {
        val targets = tabs.filter { it.id in ids }
        if (targets.isEmpty()) return
        val prevGroups = tabGroups.toList()
        val prevActive = activeTabId
        val now = System.currentTimeMillis()
        val entries = targets.map { t ->
            ArchivedTabEntry(
                id = "at_${store.nextId()}",
                title = t.title.ifBlank { "Tab" },
                url = t.url,
                isIncognito = t.isIncognito,
                isDesktopMode = t.desktopMode,
                archivedAtMs = now
            )
        }
        archivedTabs.addAll(0, entries)
        store.saveArchivedTabs(archivedTabs)
        targets.forEach { t -> webViews.remove(t.id)?.let { BreezeWebViewFactory.destroySafely(it) } }
        tabs.removeAll { it.id in ids }
        ensureActiveTabValid()
        pruneEmptyGroups()

        val entryIds = entries.map { it.id }.toSet()
        showUndoSnackbar(tabManagerSnackbarState, message) {
            archivedTabs.removeAll { it.id in entryIds }
            store.saveArchivedTabs(archivedTabs)
            if (tabs.size == 1 && tabs.first().isHome && tabs.first().id != prevActive) tabs.clear()
            targets.forEach { rt -> if (tabs.none { it.id == rt.id }) tabs.add(rt) }
            tabGroups.clear(); tabGroups.addAll(prevGroups); store.saveTabGroups(tabGroups)
            activeTabId = prevActive
            ensureActiveTabValid()
        }
    }

    fun archiveGroupWithUndo(groupId: String) {
        val group = tabGroups.firstOrNull { it.id == groupId } ?: return
        val groupTabs = tabs.filter { !it.pinned && it.groupId == groupId }
        val prevActive = activeTabId
        val now = System.currentTimeMillis()
        val archivedGroup = ArchivedTabGroup(
            id = "ag_${store.nextId()}",
            name = group.name,
            colorHex = group.colorHex,
            incognito = group.incognito,
            tabs = groupTabs.map { t ->
                ArchivedTabEntry(
                    id = "at_${store.nextId()}",
                    title = t.title.ifBlank { "Tab" },
                    url = t.url,
                    isIncognito = t.isIncognito,
                    isDesktopMode = t.desktopMode,
                    archivedAtMs = now
                )
            },
            archivedAtMs = now
        )
        archivedGroups.add(0, archivedGroup)
        store.saveArchivedGroups(archivedGroups)
        groupTabs.forEach { t -> webViews.remove(t.id)?.let { BreezeWebViewFactory.destroySafely(it) } }
        tabs.removeAll { !it.pinned && it.groupId == groupId }
        tabGroups.removeAll { it.id == groupId }
        store.saveTabGroups(tabGroups)
        ensureActiveTabValid()

        showUndoSnackbar(tabManagerSnackbarState, "Archived \"${group.name}\"") {
            archivedGroups.removeAll { it.id == archivedGroup.id }
            store.saveArchivedGroups(archivedGroups)
            if (tabGroups.none { it.id == group.id }) { tabGroups.add(group); store.saveTabGroups(tabGroups) }
            groupTabs.forEach { t -> if (tabs.none { it.id == t.id }) tabs.add(t) }
            activeTabId = prevActive
            ensureActiveTabValid()
        }
    }

    fun deleteGroupWithUndo(groupId: String) {
        val group = tabGroups.firstOrNull { it.id == groupId } ?: return
        val groupTabs = tabs.filter { !it.pinned && it.groupId == groupId }
        val prevActive = activeTabId
        groupTabs.forEach { t -> webViews.remove(t.id)?.let { BreezeWebViewFactory.destroySafely(it) } }
        tabs.removeAll { !it.pinned && it.groupId == groupId }
        tabGroups.removeAll { it.id == groupId }
        store.saveTabGroups(tabGroups)
        ensureActiveTabValid()

        showUndoSnackbar(tabManagerSnackbarState, "Deleted \"${group.name}\"") {
            if (tabGroups.none { it.id == group.id }) { tabGroups.add(group); store.saveTabGroups(tabGroups) }
            groupTabs.forEach { t -> if (tabs.none { it.id == t.id }) tabs.add(t) }
            activeTabId = prevActive
            ensureActiveTabValid()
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
        if (url.isBlank() || activeTab.isHome) return
        val title = activeTab.title.ifBlank { UrlUtils.displayHost(url) }
        val sm = context.getSystemService(ShortcutManager::class.java)
        if (sm != null && sm.isRequestPinShortcutSupported) {
            val shortcutIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                setPackage(context.packageName)
            }
            val info = ShortcutInfo.Builder(context, "app_${url.hashCode()}")
                .setShortLabel(title.take(24))
                .setLongLabel(title)
                .setIcon(AndroidIcon.createWithResource(context, R.drawable.ic_launcher_foreground))
                .setIntent(shortcutIntent)
                .build()
            sm.requestPinShortcut(info, null)
            showMessage("Shortcut requested for $title")
        } else {
            showMessage("Home screen pinning not supported by this launcher")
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

    fun openSettingsAt(
        section: SettingsSection? = null,
        scrollGrabber: Boolean = false,
        customSub: CustomizationSubSection? = null,
        scrollVideoPlayer: Boolean = false
    ) {
        settingsInitialSection = section
        settingsInitialCustomSub = customSub
        settingsScrollToGrabber = scrollGrabber
        settingsScrollToVideoPlayer = scrollVideoPlayer
        activePanel = ActivePanel.SETTINGS
    }

    fun triggerTranslatePageOrSelection() {
        if (activeTab.isHome) return
        val wv = webViews[activeTab.id]
        if (extraSettings.selectedTextTranslateEnabled && wv != null) {
            BreezeWebViewFactory.getSelectedText(wv) { selected ->
                if (selected.isNotBlank()) {
                    selectedTextTranslateTarget = selected
                } else if (extraSettings.fullPageTranslateEnabled) {
                    navigateActiveTab(BreezeWebViewFactory.buildTranslateUrl(activeTab.url, extraSettings.translateTargetLang))
                } else {
                    showMessage("Select text on the page to translate")
                }
            }
        } else if (extraSettings.fullPageTranslateEnabled) {
            navigateActiveTab(BreezeWebViewFactory.buildTranslateUrl(activeTab.url, extraSettings.translateTargetLang))
        } else {
            showMessage("Translation is disabled in Settings > General")
        }
    }

    fun runToolbarLongPressAction() {
        when (extraSettings.longPressToolbarAction) {
            "Tab manager" -> {
                if (!activeTab.isHome) TabPreviewCache.capture(activeTab.id, webViews[activeTab.id])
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

    DisposableEffect(Unit) {
        onDispose {
            downloadJobs.values.forEach { it.cancel() }
            downloadJobs.clear()
            webViews.values.forEach { BreezeWebViewFactory.destroySafely(it) }
            webViews.clear()
        }
    }

    BackHandler(enabled = isFullScreen || previewPageUrl != null || contextMenuTarget != null || (!showTabManager && !showElementPicker && readerArticle == null && (showFindBar || activePanel != ActivePanel.NONE || !activeTab.isHome))) {
        when {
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
                settingsScrollToGrabber = false
                settingsScrollToVideoPlayer = false
                activePanel = ActivePanel.NONE
            }
            webViews[activeTab.id]?.canGoBack() == true -> webViews[activeTab.id]?.goBack()
            !activeTab.isHome -> goHome()
        }
    }

    val liveBadgeCount = if (downloadSettings.grabberAutoShowSnifferBadge && !activeTab.isHome) {
        pageDetectedMedia.size
    } else 0

    val currentPageHost = UrlUtils.canonicalHost(activeTab.url)
    val isCurrentBookmarked = !activeTab.isHome && bookmarks.any { it.url == activeTab.url }
    val isDarkThemeNow = themeMode == ThemeMode.DARK || themeMode == ThemeMode.AMOLED
    val isCurrentSiteBlocked = currentPageHost.isNotEmpty() && currentPageHost in blockedSites
    val isCurrentSiteDataSaverDisabled = currentPageHost.isNotEmpty() && currentPageHost in dataSaverDisabledSites

    val overflowMenuSlot: @Composable (Boolean, () -> Unit) -> Unit = { expanded, onDismiss ->
        ChromeStyleOverflowMenu(
            expanded = expanded,
            onDismiss = onDismiss,
            isHome = activeTab.isHome,
            anchorAtBottom = toolbarStyle != ToolbarStyle.TOP,
            isLoading = activeTab.isLoading,
            canGoForward = activeTab.canGoForward,
            isBookmarked = isCurrentBookmarked,
            desktopMode = activeTab.desktopMode,
            isFullScreen = isFullScreen,
            builtInVideoPlayerEnabled = extraSettings.builtInVideoPlayerForWebsites,
            dataSaverEnabled = extraSettings.dataSaverEnabled,
            adBlockerEnabled = adBlockEnabled,
            isDarkTheme = isDarkThemeNow,
            isSiteBlockedFromOpening = isCurrentSiteBlocked,
            isDataSaverDisabledForSite = isCurrentSiteDataSaverDisabled,
            textZoomPercent = textZoomPercent,
            activeProfile = activeProfile,
            blockedAdsCount = blockedAdsCount,
            customization = sideWindowCustomization,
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
                    SideWindowOption.DESKTOP_MODE -> showUserAgentDialog = true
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
                        val next = if (isDarkThemeNow) ThemeMode.LIGHT else ThemeMode.AMOLED
                        themeMode = next
                        store.saveThemeMode(next)
                        showMessage("Theme: ${next.label}")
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
                }
            },
            onOpenSettings = { openSettingsAt(null, false, null) },
            onEditSideWindow = { openSettingsAt(SettingsSection.CUSTOMIZATION, false, CustomizationSubSection.SIDE_WINDOW) },
            onOpenProfileSwitcher = { showProfileSwitcher = true }
        )
    }

    BreezeTheme(
        themeMode = themeMode,
        useDynamicColor = useDynamicColor,
        colorPalette = colorPalette,
        isIncognito = activeTab.isIncognito
    ) {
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
                        matchesShortcut(event, sc[BrowserShortcutAction.ADDRESS_BAR.id] ?: BrowserShortcutAction.ADDRESS_BAR.defaultCombo) -> { focusSearchToken++; true }
                        matchesShortcut(event, sc[BrowserShortcutAction.NEW_TAB.id] ?: BrowserShortcutAction.NEW_TAB.defaultCombo) -> { createNewTab(false); true }
                        matchesShortcut(event, sc[BrowserShortcutAction.CLOSE_TAB.id] ?: BrowserShortcutAction.CLOSE_TAB.defaultCombo) -> { closeTabInternal(activeTab.id); true }
                        matchesShortcut(event, sc[BrowserShortcutAction.RELOAD.id] ?: BrowserShortcutAction.RELOAD.defaultCombo) -> { if (!activeTab.isHome) webViews[activeTab.id]?.reload(); true }
                        matchesShortcut(event, sc[BrowserShortcutAction.HISTORY.id] ?: BrowserShortcutAction.HISTORY.defaultCombo) -> { activePanel = ActivePanel.HISTORY; true }
                        matchesShortcut(event, sc[BrowserShortcutAction.BOOKMARK.id] ?: BrowserShortcutAction.BOOKMARK.defaultCombo) -> { if (!activeTab.isHome) toggleBookmark(activeTab.title, activeTab.url); true }
                        matchesShortcut(event, sc[BrowserShortcutAction.FIND_IN_PAGE.id] ?: BrowserShortcutAction.FIND_IN_PAGE.defaultCombo) -> { if (!activeTab.isHome) showFindBar = true; true }
                        matchesShortcut(event, sc[BrowserShortcutAction.BACK.id] ?: BrowserShortcutAction.BACK.defaultCombo) -> { if (!activeTab.isHome) webViews[activeTab.id]?.goBack(); true }
                        matchesShortcut(event, sc[BrowserShortcutAction.FORWARD.id] ?: BrowserShortcutAction.FORWARD.defaultCombo) -> { if (!activeTab.isHome) webViews[activeTab.id]?.goForward(); true }
                        else -> false
                    }
                }

            val hideBars = isFullScreen || (toolbarCustomization.hideToolbarOnScroll && isScrollingDown && !activeTab.isHome && activePanel == ActivePanel.NONE)

            val isFullScreenPanel = activePanel == ActivePanel.SETTINGS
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
                                        activeTabId = id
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
                                        focusRequestToken = focusSearchToken,
                                        isAtBottom = false,
                                        detectedMediaCount = liveBadgeCount,
                                        onSelectEngine = { e -> searchEngine = e; store.saveSearchEngine(e) },
                                        onSubmitQuery = { query ->
                                            if (activeTab.isHome) navigateActiveTab(query) else openUrlInNewTab(query)
                                        },
                                        onMediaGrabberClick = { openMediaGrabberPopup() },
                                        onHomeClick = { goHome() },
                                        onTabCountClick = {
                                            if (!activeTab.isHome) TabPreviewCache.capture(activeTab.id, webViews[activeTab.id])
                                            showTabManager = true
                                        },
                                        overflowMenuContent = { _, _ -> },
                                        menuExpanded = overflowExpanded,
                                        onMenuClick = { overflowExpanded = true },
                                        onMenuDismiss = { overflowExpanded = false },
                                        onSwipePrevTab = { switchToRelativeTab(-1) },
                                        onSwipeNextTab = { switchToRelativeTab(1) },
                                        onToolbarLongPress = { runToolbarLongPressAction() },
                                        toolbarCustomization = toolbarCustomization,
                                        canGoBack = activeTab.canGoBack,
                                        canGoForward = activeTab.canGoForward,
                                        onBackClick = { if (!activeTab.isHome) webViews[activeTab.id]?.goBack() },
                                        onForwardClick = { if (!activeTab.isHome) webViews[activeTab.id]?.goForward() },
                                        onDownloadsClick = { activePanel = ActivePanel.DOWNLOADS },
                                        onSavePageClick = { saveCurrentPageOffline() },
                                        onHistoryClick = { activePanel = ActivePanel.HISTORY }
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
                                        focusRequestToken = focusSearchToken,
                                        detectedMediaCount = liveBadgeCount,
                                        onSelectEngine = { e -> searchEngine = e; store.saveSearchEngine(e) },
                                        onSubmitQuery = { query ->
                                            if (activeTab.isHome) navigateActiveTab(query) else openUrlInNewTab(query)
                                        },
                                        onMediaGrabberClick = { openMediaGrabberPopup() },
                                        onSwipePrevTab = { switchToRelativeTab(-1) },
                                        onSwipeNextTab = { switchToRelativeTab(1) },
                                        onToolbarLongPress = { runToolbarLongPressAction() },
                                        toolbarCustomization = toolbarCustomization,
                                        canGoBack = activeTab.canGoBack,
                                        canGoForward = activeTab.canGoForward,
                                        onBackClick = { if (!activeTab.isHome) webViews[activeTab.id]?.goBack() },
                                        onForwardClick = { if (!activeTab.isHome) webViews[activeTab.id]?.goForward() },
                                        onDownloadsClick = { activePanel = ActivePanel.DOWNLOADS },
                                        onSavePageClick = { saveCurrentPageOffline() },
                                        onHistoryClick = { activePanel = ActivePanel.HISTORY }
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
                                    focusRequestToken = focusSearchToken,
                                    isAtBottom = true,
                                    detectedMediaCount = liveBadgeCount,
                                    onSelectEngine = { e -> searchEngine = e; store.saveSearchEngine(e) },
                                    onSubmitQuery = { query ->
                                        if (activeTab.isHome) navigateActiveTab(query) else openUrlInNewTab(query)
                                    },
                                    onMediaGrabberClick = { openMediaGrabberPopup() },
                                    onHomeClick = { goHome() },
                                    onTabCountClick = {
                                        if (!activeTab.isHome) TabPreviewCache.capture(activeTab.id, webViews[activeTab.id])
                                        showTabManager = true
                                    },
                                    overflowMenuContent = { _, _ -> },
                                    menuExpanded = overflowExpanded,
                                    onMenuClick = { overflowExpanded = true },
                                    onMenuDismiss = { overflowExpanded = false },
                                    onSwipePrevTab = { switchToRelativeTab(-1) },
                                    onSwipeNextTab = { switchToRelativeTab(1) },
                                    onToolbarLongPress = { runToolbarLongPressAction() },
                                    toolbarCustomization = toolbarCustomization,
                                    canGoBack = activeTab.canGoBack,
                                    canGoForward = activeTab.canGoForward,
                                    onBackClick = { if (!activeTab.isHome) webViews[activeTab.id]?.goBack() },
                                    onForwardClick = { if (!activeTab.isHome) webViews[activeTab.id]?.goForward() },
                                    onDownloadsClick = { activePanel = ActivePanel.DOWNLOADS },
                                    onSavePageClick = { saveCurrentPageOffline() },
                                    onHistoryClick = { activePanel = ActivePanel.HISTORY }
                                )
                            }
                            ToolbarStyle.BOTH -> {
                                BreezeSplitBottomToolbar(
                                    canGoBack = activeTab.canGoBack,
                                    canGoForward = activeTab.canGoForward,
                                    isHome = activeTab.isHome,
                                    isIncognito = activeTab.isIncognito,
                                    tabCount = tabs.size,
                                    onBackClick = { if (!activeTab.isHome) webViews[activeTab.id]?.goBack() },
                                    onForwardClick = { if (!activeTab.isHome) webViews[activeTab.id]?.goForward() },
                                    onHomeClick = { goHome() },
                                    onTabCountClick = {
                                        if (!activeTab.isHome) TabPreviewCache.capture(activeTab.id, webViews[activeTab.id])
                                        showTabManager = true
                                    },
                                    menuExpanded = overflowExpanded,
                                    onMenuClick = { overflowExpanded = true },
                                    onMenuDismiss = { overflowExpanded = false },
                                    overflowMenuContent = { _, _ -> }
                                )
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
                            swipeDownToSearchEnabled = extraSettings.swipeDownToSearchHome,
                            focusSearchToken = homeFocusSearchToken,
                            profileKey = activeProfile.id,
                            wallpaperPath = activeProfile.wallpaperPath,
                            wallpaperPreset = activeProfile.wallpaperPreset,
                            isDarkTheme = isDarkThemeNow,
                            onToggleTheme = {
                                val next = if (isDarkThemeNow) ThemeMode.LIGHT else ThemeMode.DARK
                                themeMode = next
                                store.saveThemeMode(next)
                            },
                            onOpenHomeCustomization = {
                                openSettingsAt(
                                    section = SettingsSection.CUSTOMIZATION,
                                    customSub = CustomizationSubSection.HOME_PAGE
                                )
                            },
                            onSelectEngine = { e -> searchEngine = e; store.saveSearchEngine(e) },
                            onSubmitSearch = { navigateActiveTab(it) },
                            onSwipeDownToSearch = { focusSearchToken++ },
                            onMicClick = { showMessage("Voice search: tap search bar to speak via keyboard mic") },
                            onLensClick = { navigateActiveTab("https://lens.google.com") },
                            onDownloadsClick = { activePanel = ActivePanel.DOWNLOADS },
                            onVideoPlayerClick = { showVideoLauncherDialog = true },
                            onSettingsClick = { openSettingsAt(null, false) },
                            onBookmarksClick = { activePanel = ActivePanel.BOOKMARKS },
                            onHistoryClick = { activePanel = ActivePanel.HISTORY },
                            onIncognitoClick = { createNewTab(true) },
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
                            availableUpdateVersion = availableUpdateInfo?.takeIf { !updateLaterDismissed }?.latestVersion,
                            onUpdatePillClick = { showUpdateDialog = true }
                        )
                    } else {
                        val wv = getOrCreateWebView(activeTab)
                        val hostKey = UrlUtils.canonicalHost(activeTab.url)
                        Box(modifier = Modifier.fillMaxSize()) {
                            key(activeTab.id) {
                                AndroidView(
                                    factory = {
                                        (wv.parent as? android.view.ViewGroup)?.removeView(wv)
                                        wv
                                    },
                                    update = { view ->
                                        if (view.url.isNullOrBlank() && activeTab.url.isNotBlank()) {
                                            view.loadUrl(activeTab.url)
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (showElementPicker && hostKey.isNotBlank()) {
                                ElementPickerOverlay(
                                    host = hostKey,
                                    pickerState = pickerState,
                                    existingRulesForHost = elementRules.filter { it.host == hostKey },
                                    onTapNormalized = { nx, ny -> BreezeWebViewFactory.selectElementAtNormalized(wv, nx, ny) },
                                    onDepthChange = { depth -> BreezeWebViewFactory.setPickerDepth(wv, depth) },
                                    onTogglePreview = { hidden -> BreezeWebViewFactory.setPickerPreview(wv, hidden) },
                                    onAddRule = { selector ->
                                        elementRules.add(0, BlockedElementRule("el_${store.nextId()}", hostKey, selector, System.currentTimeMillis()))
                                        store.saveBlockedElementRules(elementRules)
                                        syncEngineSnapshots()
                                        BreezeWebViewFactory.stopElementPicker(wv)
                                        BreezeWebViewFactory.applyBlockedElementsCss(wv, hostKey, elementRules)
                                        showElementPicker = false
                                        pickerState = ElementPickerState()
                                        showMessage("Blocked $selector")
                                    },
                                    onRemoveRule = { ruleId ->
                                        elementRules.removeAll { it.id == ruleId }
                                        store.saveBlockedElementRules(elementRules)
                                        syncEngineSnapshots()
                                        BreezeWebViewFactory.applyBlockedElementsCss(wv, hostKey, elementRules)
                                        showMessage("Rule removed")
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
                                                        if (wv.canGoBack()) wv.goBack() else goHome()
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
                        }
                    }
                }

                val panelContent: @Composable (ActivePanel) -> Unit = { panel ->
                    val currentHost = UrlUtils.canonicalHost(activeTab.url)
                    when (panel) {
                        ActivePanel.SETTINGS -> SettingsPanel(
                            initialSection = settingsInitialSection,
                            initialCustomizationSub = settingsInitialCustomSub,
                            scrollToGrabber = settingsScrollToGrabber,
                            scrollToVideoPlayer = settingsScrollToVideoPlayer,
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
                            currentSiteHost = currentHost,
                            currentSiteConfig = siteConfigs[currentHost],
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
                            onToggleDynamicColor = { e -> useDynamicColor = e; store.saveUseDynamicColor(e) },
                            onSelectColorPalette = { p -> colorPalette = p; store.saveColorPalette(p) },
                            onToggleForceDarkWeb = { e ->
                                forceDarkWeb = e; store.saveForceDarkWeb(e); syncEngineSnapshots()
                                webViews.values.forEach { BreezeWebViewFactory.applyForceDark(it, e) }
                            },
                            onOpenTextSize = { showTextSizeDialog = true },
                            onToggleGlobalDesktopMode = { e ->
                                globalDesktopMode = e; store.saveGlobalDesktopMode(e)
                                for (i in tabs.indices) tabs[i] = tabs[i].copy(desktopMode = e)
                                webViews.values.forEach { BreezeWebViewFactory.applyDesktopMode(it, e, reload = true) }
                            },
                            onOpenSavedPages = { activePanel = ActivePanel.SAVED_PAGES },
                            onToggleHttpsOnly = { e -> httpsOnlyMode = e; store.saveHttpsOnlyMode(e); syncEngineSnapshots() },
                            onToggleGlobalJs = { e ->
                                globalJsEnabled = e; store.saveJavaScriptEnabled(e); syncEngineSnapshots()
                                webViews.values.forEach { wv ->
                                    BreezeWebViewFactory.applyJsForHost(wv, UrlUtils.canonicalHost(wv.url.orEmpty()))
                                    wv.reload()
                                }
                            },
                            onToggleAdBlock = { e -> adBlockEnabled = e; store.saveAdBlockEnabled(e); syncEngineSnapshots() },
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
                                store.saveSiteConfigs(siteConfigs); syncEngineSnapshots()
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
                                WebView.setWebContentsDebuggingEnabled(es.webDebuggingEnabled)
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
                                credentials.add(0, SavedCredential("cred_${store.nextId()}", host, user, pass, System.currentTimeMillis()))
                                store.saveCredentials(credentials)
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
                                    store.saveCredentials(credentials)
                                }
                            },
                            onDeleteCredential = { id ->
                                credentials.removeAll { it.id == id }
                                store.saveCredentials(credentials)
                            },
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
                            onOpenAbout = { activePanel = ActivePanel.ABOUT },
                            onBack = {
                                settingsInitialSection = null
                                settingsInitialCustomSub = null
                                settingsScrollToGrabber = false
                                settingsScrollToVideoPlayer = false
                                activePanel = ActivePanel.NONE
                            }
                        )
                        ActivePanel.ABOUT -> AboutPanel(
                            onOpenUrl = { url -> navigateActiveTab(url) },
                            onBack = { activePanel = ActivePanel.SETTINGS },
                            initialUpdateInfo = availableUpdateInfo,
                            onUpdateInfoFound = { info ->
                                availableUpdateInfo = info
                                updateLaterDismissed = false
                            }
                        )
                        ActivePanel.SAVED_PAGES -> SavedPagesPanel(
                            savedPages = savedPages,
                            onOpenPage = { item ->
                                val tab = tabs.firstOrNull { it.id == activeTabId } ?: return@SavedPagesPanel
                                val wv = getOrCreateWebView(tab)
                                if (BreezeWebViewFactory.loadSavedArchive(wv, context, item.filePath)) {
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
                                try {
                                    context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                                } catch (_: Exception) {
                                    showMessage("Saved at ${item.filePath}")
                                }
                            },
                            onDeleteItems = { ids ->
                                val idSet = ids.toSet()
                                idSet.forEach {
                                    downloadJobs.remove(it)?.cancel()
                                    downloadHeaders.remove(it)
                                    lastNotifMs.remove(it)
                                    DownloadNotificationManager.cancel(context, it)
                                }
                                downloads.removeAll { it.id in idSet }
                                store.saveDownloads(downloads)
                            },
                            onBack = { activePanel = ActivePanel.NONE }
                        )
                        ActivePanel.NONE -> Unit
                    }
                }

                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    if (isFullScreenPanel) {
                        panelContent(activePanel)
                    } else if (isExpandedWidth && activePanel != ActivePanel.NONE) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { mainContent() }
                            VerticalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Box(modifier = Modifier.width(420.dp).fillMaxHeight()) { panelContent(activePanel) }
                        }
                    } else if (activePanel != ActivePanel.NONE) {
                        panelContent(activePanel)
                    } else {
                        mainContent()
                    }
                }
            }

            if (showTabManager && tabSwitcherStyle == TabSwitcherStyle.RECENT_STYLE) {
                RecentStyleTabSwitcher(
                    tabs = tabs,
                    activeTabId = activeTab.id,
                    groups = tabGroups,
                    profiles = profiles,
                    activeProfile = activeProfile,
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
                        if (!activeTab.isHome && activeTab.id != id) {
                            TabPreviewCache.capture(activeTab.id, webViews[activeTab.id])
                        }
                        activeTabId = id
                        showFindBar = false
                        findQuery = ""; findActiveMatch = 0; findTotalMatches = 0
                        showElementPicker = false; pickerState = ElementPickerState()
                        webViews[id]?.let { autoScanPageMedia(it, id) } ?: run { pageDetectedMedia = emptyList() }
                    },
                    onNewTab = { incognito -> createNewTab(incognito) },
                    onCloseTab = { tabId ->
                        webViews.remove(tabId)?.let { BreezeWebViewFactory.destroySafely(it) }
                        TabPreviewCache.remove(tabId)
                        tabs.removeAll { it.id == tabId }
                        if (tabs.isNotEmpty() && tabs.none { it.id == activeTabId }) {
                            activeTabId = tabs.last().id
                        }
                        store.saveOpenTabs(tabs.toList(), activeTabId)
                        pruneEmptyGroups()
                    },
                    onClearAllTabs = {
                        webViews.values.forEach { BreezeWebViewFactory.destroySafely(it) }
                        webViews.clear()
                        TabPreviewCache.clear()
                        tabs.clear()
                        tabGroups.clear()
                        store.saveTabGroups(tabGroups)
                        store.saveOpenTabs(emptyList(), -1L)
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
            } else if (showTabManager) {
                TabManagerOverlay(
                    tabs = tabs,
                    activeTabId = activeTab.id,
                    groups = tabGroups,
                    archivedTabs = archivedTabs,
                    archivedGroups = archivedGroups,
                    viewMode = tabViewMode,
                    isExpandedWidth = isExpandedWidth,
                    snackbarHostState = tabManagerSnackbarState,
                    onDismiss = { showTabManager = false },
                    onSelectTab = { id ->
                        activeTabId = id
                        showFindBar = false
                        findQuery = ""; findActiveMatch = 0; findTotalMatches = 0
                        showElementPicker = false; pickerState = ElementPickerState()
                        webViews[id]?.let { autoScanPageMedia(it, id) } ?: run { pageDetectedMedia = emptyList() }
                    },
                    onNewTab = { createNewTab(it) },
                    onToggleViewMode = { m -> tabViewMode = m; store.saveTabViewMode(m) },
                    onTogglePinTab = { id ->
                        updateTab(id) { it.copy(pinned = !it.pinned, groupId = if (!it.pinned) null else it.groupId) }
                        pruneEmptyGroups()
                    },
                    onSetTabsPinned = { ids, pinned ->
                        val s = ids.toSet()
                        for (i in tabs.indices) if (tabs[i].id in s) tabs[i] = tabs[i].copy(pinned = pinned, groupId = if (pinned) null else tabs[i].groupId)
                        pruneEmptyGroups()
                    },
                    onCreateGroup = { name, colorHex, incognito, tabIds ->
                        val groupId = "grp_${store.nextId()}"
                        tabGroups.add(0, TabGroup(groupId, name, colorHex, incognito))
                        if (tabIds.isNotEmpty()) {
                            val s = tabIds.toSet()
                            for (i in tabs.indices) if (tabs[i].id in s) tabs[i] = tabs[i].copy(pinned = false, groupId = groupId)
                        } else {
                            tabs.add(BrowserTab(store.nextId(), if (incognito) "Incognito" else "New tab", isIncognito = incognito, desktopMode = globalDesktopMode, groupId = groupId))
                        }
                        store.saveTabGroups(tabGroups)
                    },
                    onUpdateGroup = { gid, name, colorHex ->
                        val i = tabGroups.indexOfFirst { it.id == gid }
                        if (i >= 0) { tabGroups[i] = tabGroups[i].copy(name = name, colorHex = colorHex); store.saveTabGroups(tabGroups) }
                    },
                    onToggleGroupCollapsed = { gid ->
                        val i = tabGroups.indexOfFirst { it.id == gid }
                        if (i >= 0) { tabGroups[i] = tabGroups[i].copy(collapsed = !tabGroups[i].collapsed); store.saveTabGroups(tabGroups) }
                    },
                    onMoveTabsToGroup = { tabIds, gid ->
                        val s = tabIds.toSet()
                        for (i in tabs.indices) if (tabs[i].id in s) tabs[i] = tabs[i].copy(pinned = if (gid != null) false else tabs[i].pinned, groupId = gid)
                        pruneEmptyGroups()
                    },
                    onUngroupAll = { gid ->
                        for (i in tabs.indices) if (tabs[i].groupId == gid) tabs[i] = tabs[i].copy(groupId = null)
                        tabGroups.removeAll { it.id == gid }; store.saveTabGroups(tabGroups)
                    },
                    onReorderTabs = { fromId, toId ->
                        val fi = tabs.indexOfFirst { it.id == fromId }
                        val ti = tabs.indexOfFirst { it.id == toId }
                        if (fi >= 0 && ti >= 0 && fi != ti) { val m = tabs.removeAt(fi); tabs.add(ti, m) }
                    },
                    onReorderGroups = { fromId, toId ->
                        val fi = tabGroups.indexOfFirst { it.id == fromId }
                        val ti = tabGroups.indexOfFirst { it.id == toId }
                        if (fi >= 0 && ti >= 0 && fi != ti) { val m = tabGroups.removeAt(fi); tabGroups.add(ti, m); store.saveTabGroups(tabGroups) }
                    },
                    onDeleteTabWithUndo = { deleteTabsWithUndo(listOf(it), "Tab closed") },
                    onDeleteTabsBulkWithUndo = { deleteTabsWithUndo(it, "${it.size} tabs closed") },
                    onArchiveTabWithUndo = { archiveTabsWithUndo(listOf(it), "Tab archived") },
                    onArchiveTabsBulkWithUndo = { archiveTabsWithUndo(it, "${it.size} tabs archived") },
                    onDeleteGroupWithUndo = { deleteGroupWithUndo(it) },
                    onArchiveGroupWithUndo = { archiveGroupWithUndo(it) },
                    onRestoreArchivedTab = { id ->
                        val e = archivedTabs.firstOrNull { it.id == id } ?: return@TabManagerOverlay
                        archivedTabs.removeAll { it.id == id }; store.saveArchivedTabs(archivedTabs)
                        val r = BrowserTab(store.nextId(), e.title, e.url, e.isIncognito, desktopMode = e.isDesktopMode)
                        tabs.add(r); activeTabId = r.id
                    },
                    onDeleteArchivedTab = { id -> archivedTabs.removeAll { it.id == id }; store.saveArchivedTabs(archivedTabs) },
                    onRestoreArchivedGroup = { gid ->
                        val ag = archivedGroups.firstOrNull { it.id == gid } ?: return@TabManagerOverlay
                        archivedGroups.removeAll { it.id == gid }; store.saveArchivedGroups(archivedGroups)
                        val newGid = "grp_${store.nextId()}"
                        tabGroups.add(0, TabGroup(newGid, ag.name, ag.colorHex, ag.incognito))
                        ag.tabs.forEach { e -> tabs.add(BrowserTab(store.nextId(), e.title, e.url, e.isIncognito, desktopMode = e.isDesktopMode, groupId = newGid)) }
                        store.saveTabGroups(tabGroups)
                    },
                    onDeleteArchivedGroup = { gid -> archivedGroups.removeAll { it.id == gid }; store.saveArchivedGroups(archivedGroups) },
                    onClearAllArchive = {
                        archivedTabs.clear(); archivedGroups.clear()
                        store.saveArchivedTabs(archivedTabs); store.saveArchivedGroups(archivedGroups)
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
                }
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

        // Lock gate on cold start if the active profile is locked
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
                }
            )
        }

        // Webpage Long-Press Context Menu honoring all 12 ContextMenuOption toggles
        contextMenuTarget?.let { target ->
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
                                    desktopMode = globalDesktopMode
                                )
                                tabs.add(nt)
                                activeTabId = nt.id
                                activePanel = ActivePanel.NONE
                            }
                        }
                        ContextMenuOption.OPEN_IN_BACKGROUND -> {
                            if (target.linkUrl.isNotBlank()) {
                                tabs.add(
                                    BrowserTab(
                                        id = store.nextId(),
                                        title = target.linkText.ifBlank { UrlUtils.displayHost(target.linkUrl) },
                                        url = target.linkUrl,
                                        isIncognito = activeTab.isIncognito,
                                        desktopMode = globalDesktopMode
                                    )
                                )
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
                                    groupId = groupId
                                )
                                tabs.add(nt)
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
                                    mimeType = "image/*"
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
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .fillMaxSize(0.72f)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = UrlUtils.displayHost(url).ifBlank { "Preview" },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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

        // Media Grabber rounded popup window
        if (showMediaSheet) {
            MediaGrabberSheet(
                items = grabberItems,
                isScanning = isScanningMedia,
                settings = downloadSettings,
                initialUrl = if (activeTab.isHome) "" else activeTab.url,
                onDismiss = { showMediaSheet = false },
                onOpenGrabberSettings = {
                    showMediaSheet = false
                    openSettingsAt(SettingsSection.DOWNLOADS, scrollGrabber = true)
                },
                onScanUrl = { targetUrl ->
                    isScanningMedia = true
                    scope.launch {
                        val found = MultiPartDownloader.scanRemoteUrl(targetUrl, downloadSettings)
                        grabberItems = found
                        isScanningMedia = false
                        if (found.isEmpty()) showMessage("No downloadable media found at that URL")
                    }
                },
                onStreamItem = { media ->
                    val pageUrl = activeTab.url
                    val ua = webViews[activeTab.id]?.settings?.userAgentString.orEmpty()
                    val cm = ProfileWebViewManager.cookieManagerFor(activeProfile.id)
                    val cookie = listOfNotNull(
                        runCatching { cm.getCookie(media.url) }.getOrNull(),
                        if (pageUrl.isNotBlank()) runCatching { cm.getCookie(pageUrl) }.getOrNull() else null
                    ).flatMap { it.split(";") }
                        .map { it.trim() }
                        .filter { it.contains("=") }
                        .associate { it.substringBefore("=") to it.substringAfter("=") }
                        .entries.joinToString("; ") { "${it.key}=${it.value}" }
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
                    newDownloadDraft = NewDownloadDraft(
                        url = media.url,
                        fileName = media.label.let {
                            if (media.extension.isNotBlank() && !it.endsWith(media.extension, true)) "$it${media.extension}" else it
                        },
                        fileExt = media.extension.removePrefix("."),
                        estBytes = media.sizeBytes
                    )
                    showNewDownloadDialog = true
                },
                onPlayExternalItem = { media -> playExternal(media.url) }
            )
        }

        // Shared round-and-pill New Download popup window (recreated from screenshot!)
        if (showNewDownloadDialog) {
            NewDownloadDialog(
                defaults = downloadSettings,
                draft = newDownloadDraft,
                onDismiss = { showNewDownloadDialog = false; newDownloadDraft = null },
                onPlayOnline = { url, title ->
                    playOnlineChoice = title to url
                },
                onSubmit = { url, fileName, fileExt, mimeType, estBytes, storagePath, parts, retryLimit, speedLimitKBps, scheduleHHMM, startNow ->
                    val draft = newDownloadDraft
                    submitNewDownload(
                        url, fileName, fileExt, mimeType, estBytes, storagePath,
                        parts, retryLimit, speedLimitKBps, scheduleHHMM, startNow,
                        referer = draft?.referer.orEmpty().ifBlank { activeTab.url },
                        userAgent = draft?.userAgent.orEmpty().ifBlank {
                            webViews[activeTab.id]?.settings?.userAgentString.orEmpty()
                        }
                    )
                    showNewDownloadDialog = false
                    newDownloadDraft = null
                }
            )
        }

        // Compact Home shortcut Video Player popup (Close on left, Settings icon on right)
        if (showVideoLauncherDialog) {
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
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .fillMaxSize(0.62f)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Translate (${extraSettings.translateTargetLang.uppercase()})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
                        playOnlineChoice = null
                        playExternal(url)
                    }) { Text("Other App") }
                },
                confirmButton = {
                    Button(
                        shape = CircleShape,
                        onClick = {
                            val draft = newDownloadDraft
                            playOnlineChoice = null
                            showNewDownloadDialog = false
                            newDownloadDraft = null
                            val pageUrl = draft?.referer.orEmpty().ifBlank { activeTab.url }
                            val ua = draft?.userAgent.orEmpty().ifBlank {
                                webViews[activeTab.id]?.settings?.userAgentString.orEmpty()
                            }
                            val cm = ProfileWebViewManager.cookieManagerFor(activeProfile.id)
                            val cookie = listOfNotNull(
                                runCatching { cm.getCookie(url) }.getOrNull(),
                                if (pageUrl.isNotBlank()) runCatching { cm.getCookie(pageUrl) }.getOrNull() else null
                            ).flatMap { it.split(";") }
                                .map { it.trim() }
                                .filter { it.contains("=") }
                                .associate { it.substringBefore("=") to it.substringAfter("=") }
                                .entries.joinToString("; ") { "${it.key}=${it.value}" }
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

        // Full-screen native Material 3 Video Player (immediately full screen!)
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
                onDismiss = { videoSession = null }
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

        // Autofill suggestion floating pill (requires PIN / Fingerprint before filling)
        val activeAutofillHost = autofillHostPrompt
        val matchingCreds = remember(activeAutofillHost, credentials.toList(), activeTab.isHome, activeTab.isIncognito) {
            if (activeAutofillHost.isNullOrBlank() || activeTab.isHome || activeTab.isIncognito || !extraSettings.autofillEnabled) {
                emptyList()
            } else {
                val tabHost = UrlUtils.canonicalHost(activeTab.url)
                credentials.filter { c ->
                    val ch = UrlUtils.canonicalHost(c.host)
                    ch.isNotEmpty() && (ch == tabHost || tabHost.endsWith(".$ch"))
                }
            }
        }
        if (matchingCreds.isNotEmpty() && activePanel == ActivePanel.NONE && !showTabManager && videoSession == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp, start = 16.dp, end = 16.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Autofill",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        matchingCreds.take(2).forEach { cred ->
                            TextButton(onClick = {
                                ProfileAuthHelper.authenticate(
                                    context = context,
                                    title = "Autofill Password",
                                    subtitle = "Unlock to fill ${cred.username} on ${cred.host}",
                                    onLaunchLegacyIntent = { intent ->
                                        pendingAutofillCred = cred
                                        legacyAutofillAuthLauncher.launch(intent)
                                    },
                                    onSuccess = {
                                        webViews[activeTab.id]?.let { wv ->
                                            BreezeWebViewFactory.fillCredentials(wv, cred.username, cred.password)
                                            showMessage("Filled login for ${cred.username}")
                                        }
                                        autofillHostPrompt = null
                                    },
                                    onError = { msg -> showMessage(msg) }
                                )
                            }) {
                                Text(cred.username, maxLines = 1)
                            }
                        }
                        TextButton(onClick = { autofillHostPrompt = null }) { Text("Dismiss") }
                    }
                }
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
                            val existingIdx = credentials.indexOfFirst {
                                UrlUtils.canonicalHost(it.host) == req.host && it.username == req.username
                            }
                            if (existingIdx >= 0) {
                                credentials[existingIdx] = credentials[existingIdx].copy(
                                    password = req.password,
                                    updatedAtMs = System.currentTimeMillis()
                                )
                            } else {
                                credentials.add(
                                    0,
                                    SavedCredential(
                                        id = "cred_${store.nextId()}",
                                        host = req.host,
                                        username = req.username,
                                        password = req.password,
                                        updatedAtMs = System.currentTimeMillis()
                                    )
                                )
                            }
                            store.saveCredentials(credentials)
                            pendingPasswordSave = null
                            showMessage("Saved password for ${req.host}")
                        }
                    ) { Text("Save") }
                }
            )
        }

        // Homepage Update Available popup (parallel APK download + native installer)
        if (showUpdateDialog) {
            availableUpdateInfo?.let { info ->
                UpdateAvailableDialog(
                    info = info,
                    isDownloading = isDownloadingUpdate,
                    progress = updateDownloadProgress,
                    errorMessage = updateDownloadError,
                    onUpdateLater = {
                        updateLaterDismissed = true
                        showUpdateDialog = false
                    },
                    onUpdateNow = {
                        val apkUrl = info.apkDownloadUrl
                        if (apkUrl.isNullOrBlank()) {
                            showUpdateDialog = false
                            navigateActiveTab(info.releaseUrl)
                        } else {
                            isDownloadingUpdate = true
                            updateDownloadError = null
                            updateDownloadProgress = null
                            scope.launch {
                                val res = AppUpdater.downloadUpdateApkParallel(
                                    context = context,
                                    apkUrl = apkUrl,
                                    parallelParts = 6,
                                    onProgress = { p -> updateDownloadProgress = p }
                                )
                                isDownloadingUpdate = false
                                res.onSuccess { file ->
                                    val launched = runCatching { AppUpdater.launchApkInstaller(context, file) }.getOrDefault(false)
                                    if (launched) {
                                        showUpdateDialog = false
                                    } else {
                                        updateDownloadError = "Allow 'Install unknown apps' for Breeze Browser, then tap Update again."
                                    }
                                }.onFailure { err ->
                                    updateDownloadError = err.message ?: "Update download failed."
                                }
                            }
                        }
                    }
                )
            }
        }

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
            val host = UrlUtils.canonicalHost(activeTab.url)
            val siteJsEnabled = if (host.isNotBlank()) globalPrivacySnapshot.isJsEnabledForHost(host) else globalJsEnabled
            AlertDialog(
                onDismissRequest = { showSiteInfoDialog = false },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text(if (activeTab.isHome) "Breeze Browser" else UrlUtils.displayHost(activeTab.url)) },
                text = {
                    Text(
                        if (activeTab.isHome) {
                            "Profile: ${activeProfile.label}\nAds & trackers blocked: $blockedAdsCount\nHTTPS-Only: ${if (httpsOnlyMode) "On" else "Off"}"
                        } else {
                            val security = if (UrlUtils.isSecureUrl(activeTab.url)) "Connection is encrypted (HTTPS)." else "Connection is not encrypted (HTTP)."
                            "$security\nJavaScript: ${if (siteJsEnabled) "On" else "Off"}\nAds blocked: $blockedAdsCount\n\n${activeTab.url}"
                        }
                    )
                },
                confirmButton = { TextButton(onClick = { showSiteInfoDialog = false }) { Text("Close") } }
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
                    webViews[activeTab.id]?.let { BreezeWebViewFactory.applyDesktopMode(it, enabled) }
                },
                onSetGlobalDesktop = { enabled ->
                    globalDesktopMode = enabled; store.saveGlobalDesktopMode(enabled)
                    for (i in tabs.indices) tabs[i] = tabs[i].copy(desktopMode = enabled)
                    webViews.values.forEach { BreezeWebViewFactory.applyDesktopMode(it, enabled, reload = true) }
                }
            )
        }

        if (showClearDataDialog) {
            ClearBrowsingDataDialog(
                historyCount = history.size,
                onDismiss = { showClearDataDialog = false },
                onClear = { clearHistory, clearCache, clearCookies, clearStorage ->
                    BreezeWebViewFactory.clearBrowsingData(
                        context = context,
                        webView = webViews[activeTab.id],
                        clearCache = clearCache,
                        clearHistory = clearHistory,
                        clearCookies = clearCookies,
                        clearStorage = clearStorage,
                        profileId = activeProfile.id
                    )
                    if (clearHistory) { history.clear(); store.saveHistory(history) }
                    showMessage("Selected browsing data cleared")
                }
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
