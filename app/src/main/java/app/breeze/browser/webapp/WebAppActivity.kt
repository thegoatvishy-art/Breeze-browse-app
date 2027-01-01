package app.breeze.browser.webapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import app.breeze.browser.ui.components.BreezeIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import app.breeze.browser.browser.BreezeWebViewFactory
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.browser.WebViewCallbacks
import app.breeze.browser.browser.privacy.PermissionDecision
import app.breeze.browser.browser.privacy.SitePermissionType
import app.breeze.browser.browser.privacy.WebViewPrivacyManager
import app.breeze.browser.data.BrowserStore
import app.breeze.browser.data.CrashDiagnosticsLogger
import app.breeze.browser.ui.theme.BreezeTheme
import app.breeze.browser.ui.webapp.InstallWebAppSheet
import app.breeze.browser.ui.webapp.InstalledAppsManagerSheet
import kotlinx.coroutines.launch

/**
 * Dedicated Android Activity used when an Installed Web App has **Standalone App** enabled.
 * Configured with `documentLaunchMode="intoExisting"` and unique `breeze-webapp://<id>` data URIs
 * so Android treats each installed web app as its own independent task in Recents with its own
 * custom name, icon, lifecycle, and optional isolated WebView Profile.
 */
class WebAppActivity : ComponentActivity() {

    private var activeAppId by mutableStateOf<String?>(null)
    private var launchedUrlOverride by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashDiagnosticsLogger.install(this, deferDiskWork = true)
        super.onCreate(savedInstanceState)
        app.breeze.browser.installFastSplashExit(this)
        try {
            enableEdgeToEdge()
        } catch (_: Throwable) {}

        val restoredId = savedInstanceState?.getString(STATE_APP_ID)?.takeIf(WebAppRules::isValidAppId)
        activeAppId = resolveAppId(intent) ?: restoredId

        val app = activeAppId?.let { WebAppStore.getById(this, it) }
        if (app == null) {
            finish()
            return
        }
        launchedUrlOverride = WebAppRules.resolveSafeLaunchUrl(
            app,
            intent?.getStringExtra(WebAppAndroidManager.EXTRA_WEBAPP_URL)
        )

        WebAppStore.touchLaunched(this, app.id)
        WebAppAndroidManager.applyTaskDescription(this, app)

        val store = BrowserStore(this)
        val themeMode = store.loadThemeMode()
        val useDynamicColor = store.loadUseDynamicColor()
        val dynamicBgTintEnabled = store.loadDynamicBgTintEnabled()
        val dynamicBgTintIntensity = store.loadDynamicBgTintIntensity()
        val colorPalette = store.loadColorPalette()
        val customAccentSeed = store.loadCustomAccentSeed()

        setContent {
            BreezeTheme(
                themeMode = themeMode,
                useDynamicColor = useDynamicColor,
                dynamicBgTintEnabled = dynamicBgTintEnabled,
                dynamicBgTintIntensity = dynamicBgTintIntensity,
                colorPalette = colorPalette,
                customAccentSeed = customAccentSeed,
                isIncognito = false
            ) {
                var currentApp by remember(activeAppId) {
                    mutableStateOf(activeAppId?.let { WebAppStore.getById(this@WebAppActivity, it) })
                }
                val liveApp = currentApp
                if (liveApp == null) {
                    LaunchedEffect(Unit) { finish() }
                } else {
                    LaunchedEffect(liveApp.effectiveName, liveApp.iconPath, liveApp.themeColorHex) {
                        WebAppAndroidManager.applyTaskDescription(this@WebAppActivity, liveApp)
                    }
                    WebAppHostScreen(
                        app = liveApp,
                        initialUrl = WebAppRules.resolveSafeLaunchUrl(liveApp, launchedUrlOverride),
                        onAppUpdated = { updated ->
                            currentApp = updated
                        },
                        onCloseHost = { finish() }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val id = resolveAppId(intent)
        if (id != null) {
            val found = WebAppStore.getById(this, id)
            if (found != null) {
                activeAppId = id
                launchedUrlOverride = WebAppRules.resolveSafeLaunchUrl(
                    found,
                    intent.getStringExtra(WebAppAndroidManager.EXTRA_WEBAPP_URL)
                )
                WebAppStore.touchLaunched(this, id)
                WebAppAndroidManager.applyTaskDescription(this, found)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        activeAppId?.let { outState.putString(STATE_APP_ID, it) }
    }

    private fun resolveAppId(intent: Intent?): String? {
        if (intent == null) return null
        val fromData = WebAppRules.extractAppIdFromDataUri(intent.dataString)
        val isTrustedAction = intent.action == WebAppAndroidManager.ACTION_LAUNCH_WEBAPP
        if (isTrustedAction) {
            val fromExtra = intent.getStringExtra(WebAppAndroidManager.EXTRA_WEBAPP_ID)?.trim()
            if (WebAppRules.isValidAppId(fromExtra)) return fromExtra
        }
        return fromData?.takeIf(WebAppRules::isValidAppId)
    }

    private companion object {
        const val STATE_APP_ID = "webapp_active_id"
    }
}

/**
 * Shared runtime container for an Installed Web App, reused identically by both:
 * - [WebAppActivity] (Standalone App in its own Recents task)
 * - [app.breeze.browser.ui.BreezeBrowserApp] (non-standalone launch inside the main browser)
 *
 * Implements:
 * - Per-app Full Screen (hides search/bottom bar when enabled; compact controls when disabled)
 * - Open Other Sites Separately (closable secondary WebView overlay with "Return to <App>")
 * - Genuine WebView data isolation via `ProfileWebViewManager` when [InstalledWebApp.isolatedData] is on
 * - Independent per-app permission decisions respecting Android runtime permission dialogs
 * - In-place app customization, metadata refresh, cache/data clearing, and uninstall
 */
@Composable
fun WebAppHostScreen(
    app: InstalledWebApp,
    initialUrl: String = app.startUrl.ifBlank { app.url },
    onAppUpdated: (InstalledWebApp) -> Unit,
    onCloseHost: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val safeInitialUrl = remember(app.id, initialUrl) {
        WebAppRules.resolveSafeLaunchUrl(app, initialUrl)
    }
    var currentUrl by remember(app.id) { mutableStateOf(safeInitialUrl) }
    var currentTitle by remember(app.id) { mutableStateOf(app.effectiveName) }
    var loadProgress by remember(app.id) { mutableFloatStateOf(0f) }
    var canGoBack by remember(app.id) { mutableStateOf(false) }

    // External-domain separate view state ("Open Other Sites Separately")
    var externalViewUrl by remember(app.id) { mutableStateOf<String?>(null) }
    var externalViewTitle by remember(app.id) { mutableStateOf("") }
    var externalViewProgress by remember(app.id) { mutableFloatStateOf(0f) }
    var externalCanGoBack by remember(app.id) { mutableStateOf(false) }

    // In-app management dialogs
    var showEditSheet by remember { mutableStateOf(false) }
    var showDetailsSheet by remember { mutableStateOf(false) }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }
    var allAppsCache by remember { mutableStateOf(WebAppStore.loadAll(context)) }

    // Pending Android runtime permissions for WebView requests
    var pendingPermissionRequest by remember { mutableStateOf<Pair<PermissionRequest, Array<String>>?>(null) }
    var pendingGeoRequest by remember { mutableStateOf<Pair<String, GeolocationPermissions.Callback>?>(null) }
    var pendingSitePrompt by remember { mutableStateOf<Triple<String, SitePermissionType, () -> Unit>?>(null) }
    var pendingDenyAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val primaryWebViewHolder = remember(app.id, app.isolatedData) { arrayOfNulls<WebView>(1) }
    val externalWebViewHolder = remember(app.id) { arrayOfNulls<WebView>(1) }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val req = pendingPermissionRequest
        pendingPermissionRequest = null
        if (req != null) {
            val allGranted = results.values.all { it }
            runCatching {
                if (allGranted) req.first.grant(req.first.resources) else req.first.deny()
            }
        }
    }

    val geoPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val req = pendingGeoRequest
        pendingGeoRequest = null
        if (req != null) {
            val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            runCatching { req.second.invoke(req.first, granted, false) }
        }
    }

    fun decisionFor(type: SitePermissionType): PermissionDecision {
        return app.perAppPermissions[type.id]
            ?.let { runCatching { PermissionDecision.valueOf(it) }.getOrNull() }
            ?: type.defaultDecision
    }

    fun requestAndroidPermissionsOrGrant(request: PermissionRequest) {
        val needed = buildList {
            if (request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) {
                add(Manifest.permission.CAMERA)
            }
            if (request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) {
                add(Manifest.permission.RECORD_AUDIO)
            }
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            runCatching { request.grant(request.resources) }
        } else {
            pendingPermissionRequest = request to missing.toTypedArray()
            runtimePermLauncher.launch(missing.toTypedArray())
        }
    }

    fun requestGeoOrGrant(origin: String, callback: GeolocationPermissions.Callback) {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            runCatching { callback.invoke(origin, true, false) }
        } else {
            pendingGeoRequest = origin to callback
            geoPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    // Properly destroy WebViews on disposal to prevent leaks
    DisposableEffect(app.id, app.isolatedData) {
        onDispose {
            primaryWebViewHolder[0]?.let { BreezeWebViewFactory.destroySafely(it) }
            primaryWebViewHolder[0] = null
        }
    }
    DisposableEffect(externalViewUrl == null) {
        onDispose {
            if (externalViewUrl == null) {
                externalWebViewHolder[0]?.let { BreezeWebViewFactory.destroySafely(it) }
                externalWebViewHolder[0] = null
            }
        }
    }

    // Auto-clear lightweight toast message
    LaunchedEffect(snackbarMessage) {
        if (snackbarMessage != null) {
            kotlinx.coroutines.delay(2600L)
            snackbarMessage = null
        }
    }

    // Back navigation priority: dialogs -> external separate view -> WebView history -> exit app
    BackHandler {
        when {
            showEditSheet -> showEditSheet = false
            showDetailsSheet -> showDetailsSheet = false
            externalViewUrl != null -> {
                val extWv = externalWebViewHolder[0]
                if (extWv != null && extWv.canGoBack()) {
                    extWv.goBack()
                } else {
                    externalWebViewHolder[0]?.let { BreezeWebViewFactory.destroySafely(it) }
                    externalWebViewHolder[0] = null
                    externalViewUrl = null
                }
            }
            primaryWebViewHolder[0]?.canGoBack() == true -> {
                primaryWebViewHolder[0]?.goBack()
            }
            else -> onCloseHost()
        }
    }

    val callbacks = remember(app.id, app.openExternalSeparately, app.isolatedData, app.perAppPermissions) {
        WebViewCallbacks(
            onPageStarted = { url ->
                currentUrl = url
                loadProgress = 0.08f
            },
            onPageFinished = { url, title, back, _ ->
                currentUrl = url
                if (title.isNotBlank()) currentTitle = title
                canGoBack = back
                loadProgress = 1f
                if (app.isolatedData) {
                    WebAppStore.recordIsolatedHistory(context, app.id, title.ifBlank { url }, url)
                }
            },
            onProgressChanged = { p -> loadProgress = p },
            onTitleChanged = { t -> if (t.isNotBlank()) currentTitle = t },
            onDownloadRequested = { url, _, _, _, _ ->
                val decision = decisionFor(SitePermissionType.AUTO_DOWNLOADS)
                when (decision) {
                    PermissionDecision.BLOCK -> snackbarMessage = "Download blocked by app permissions"
                    PermissionDecision.ALLOW -> WebAppAndroidManager.openInBrowser(context, url)
                    PermissionDecision.ASK -> {
                        pendingDenyAction = null
                        pendingSitePrompt = Triple(
                            "Allow download from ${app.effectiveName}?",
                            SitePermissionType.AUTO_DOWNLOADS
                        ) { WebAppAndroidManager.openInBrowser(context, url) }
                    }
                }
            },
            onNavigationStateChanged = { back, _ -> canGoBack = back },
            shouldInterceptExternalNavigation = { targetUrl, _ ->
                if (app.shouldOpenSeparately(targetUrl)) {
                    externalViewUrl = targetUrl
                    externalViewTitle = UrlUtils.displayHost(targetUrl)
                    externalViewProgress = 0.1f
                    true
                } else {
                    false
                }
            },
            onOpenPopupTab = { _, targetUrl, _ ->
                if (app.shouldOpenSeparately(targetUrl)) {
                    externalViewUrl = targetUrl
                    externalViewTitle = UrlUtils.displayHost(targetUrl)
                    externalViewProgress = 0.1f
                } else {
                    primaryWebViewHolder[0]?.loadUrl(targetUrl)
                }
            },
            onNewWindowRedirectRequest = { _, targetUrl, _ ->
                if (app.shouldOpenSeparately(targetUrl)) {
                    externalViewUrl = targetUrl
                    externalViewTitle = UrlUtils.displayHost(targetUrl)
                    externalViewProgress = 0.1f
                } else {
                    primaryWebViewHolder[0]?.loadUrl(targetUrl)
                }
            },
            onExternalAppRequest = { _, rawUri ->
                val decision = decisionFor(SitePermissionType.EXTERNAL_APPS)
                if (decision == PermissionDecision.BLOCK) {
                    snackbarMessage = "External app link blocked"
                } else {
                    val launchExternal = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rawUri)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            })
                        }.onFailure {
                            snackbarMessage = "No app found to open this link"
                        }
                        Unit
                    }
                    if (decision == PermissionDecision.ALLOW) {
                        launchExternal()
                    } else {
                        pendingDenyAction = null
                        pendingSitePrompt = Triple(
                            "Leave ${app.effectiveName} to open an external app?",
                            SitePermissionType.EXTERNAL_APPS,
                            launchExternal
                        )
                    }
                }
            },
            onWebPermissionRequest = { _, request ->
                val isCam = request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                val isMic = request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                val relevant = when {
                    isCam && decisionFor(SitePermissionType.CAMERA) == PermissionDecision.BLOCK -> false
                    isMic && decisionFor(SitePermissionType.MICROPHONE) == PermissionDecision.BLOCK -> false
                    else -> true
                }
                if (!relevant) {
                    runCatching { request.deny() }
                    return@WebViewCallbacks
                }
                val needsPrompt = (isCam && decisionFor(SitePermissionType.CAMERA) == PermissionDecision.ASK) ||
                    (isMic && decisionFor(SitePermissionType.MICROPHONE) == PermissionDecision.ASK)
                if (needsPrompt) {
                    pendingDenyAction = { runCatching { request.deny() } }
                    val label = when {
                        isCam && isMic -> "camera & microphone"
                        isCam -> "camera"
                        else -> "microphone"
                    }
                    pendingSitePrompt = Triple(
                        "Allow ${app.effectiveName} to use your $label?",
                        if (isCam) SitePermissionType.CAMERA else SitePermissionType.MICROPHONE
                    ) { requestAndroidPermissionsOrGrant(request) }
                } else {
                    requestAndroidPermissionsOrGrant(request)
                }
            },
            onGeolocationPrompt = { origin, callback ->
                when (decisionFor(SitePermissionType.LOCATION)) {
                    PermissionDecision.BLOCK -> runCatching { callback.invoke(origin, false, false) }
                    PermissionDecision.ALLOW -> requestGeoOrGrant(origin, callback)
                    PermissionDecision.ASK -> {
                        pendingDenyAction = { runCatching { callback.invoke(origin, false, false) } }
                        pendingSitePrompt = Triple(
                            "Allow ${app.effectiveName} to access your location?",
                            SitePermissionType.LOCATION
                        ) { requestGeoOrGrant(origin, callback) }
                    }
                }
            },
            onRenderProcessGone = {
                snackbarMessage = "Page restarted after unexpected close"
                primaryWebViewHolder[0]?.reload()
            }
        )
    }

    val callbacksRef = remember { arrayOf(callbacks) }
    callbacksRef[0] = callbacks

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // When Full Screen is OFF, show compact top bar (matching Breeze's design language).
            if (!app.fullScreen) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            if (canGoBack) primaryWebViewHolder[0]?.goBack() else onCloseHost()
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (canGoBack) "Back" else "Close",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentTitle.ifBlank { app.effectiveName },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = UrlUtils.displayHost(currentUrl).ifBlank { app.originHost },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { primaryWebViewHolder[0]?.reload() }) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reload",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = {
                            allAppsCache = WebAppStore.loadAll(context)
                            showDetailsSheet = true
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "App settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = onCloseHost) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close app",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }

            if (loadProgress in 0.01f..0.99f) {
                LinearProgressIndicator(
                    progress = { loadProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }

            // Primary WebView hosted inside the app's own profile (isolated when isolatedData == true)
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("webapp_primary_webview"),
                factory = { ctx ->
                    BreezeWebViewFactory.create(
                        context = ctx,
                        profileId = app.effectiveProfileId,
                        isIncognito = false,
                        desktopMode = false,
                        textZoomPercent = 100,
                        callbacksProvider = { callbacksRef[0] }
                    ).also { wv ->
                        wv.layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        primaryWebViewHolder[0] = wv
                        val navHeaders = WebViewPrivacyManager.engine
                            .buildNavigationHeadersForUrl(safeInitialUrl, isIncognito = false)
                        WebViewPrivacyManager.applyWebViewSettings(
                            wv, app.effectiveProfileId, isIncognito = false, host = UrlUtils.canonicalHost(safeInitialUrl)
                        )
                        if (navHeaders.isNotEmpty()) {
                            WebViewPrivacyManager.engine.recordSignalsSent(navHeaders.size)
                            wv.loadUrl(safeInitialUrl, navHeaders)
                        } else {
                            wv.loadUrl(safeInitialUrl)
                        }
                    }
                }
            )

            // When Full Screen is OFF, show a compact bottom navigation bar
            if (!app.fullScreen) {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { primaryWebViewHolder[0]?.loadUrl(app.startUrl.ifBlank { app.url }) }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = "App home",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { WebAppAndroidManager.openInBrowser(context, currentUrl) }
                        ) {
                            Icon(
                                imageVector = BreezeIcons.ExitApp,
                                contentDescription = "Open in Breeze Browser",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Separate closable external-website overlay when "Open Other Sites Separately" is ON
        AnimatedVisibility(
            visible = externalViewUrl != null,
            enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(35f)
        ) {
            val extUrl = externalViewUrl.orEmpty()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .testTag("webapp_external_view")
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                externalWebViewHolder[0]?.let { BreezeWebViewFactory.destroySafely(it) }
                                externalWebViewHolder[0] = null
                                externalViewUrl = null
                            },
                            modifier = Modifier.testTag("webapp_external_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Return to ${app.effectiveName}",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = externalViewTitle.ifBlank { UrlUtils.displayHost(extUrl) },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Return to ${app.effectiveName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { WebAppAndroidManager.openInBrowser(context, extUrl) }
                        ) {
                            Icon(
                                imageVector = BreezeIcons.ExitApp,
                                contentDescription = "Open in Breeze Browser",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                if (externalViewProgress in 0.01f..0.99f) {
                    LinearProgressIndicator(
                        progress = { externalViewProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                }
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { ctx ->
                        BreezeWebViewFactory.create(
                            context = ctx,
                            profileId = app.effectiveProfileId,
                            isIncognito = false,
                            desktopMode = false,
                            textZoomPercent = 100,
                            callbacksProvider = {
                                WebViewCallbacks(
                                    onPageStarted = { u ->
                                        externalViewUrl = u
                                        externalViewProgress = 0.08f
                                    },
                                    onPageFinished = { u, t, back, _ ->
                                        externalViewUrl = u
                                        if (t.isNotBlank()) externalViewTitle = t
                                        externalCanGoBack = back
                                        externalViewProgress = 1f
                                    },
                                    onProgressChanged = { p -> externalViewProgress = p },
                                    onTitleChanged = { t -> if (t.isNotBlank()) externalViewTitle = t },
                                    onDownloadRequested = { u, _, _, _, _ -> WebAppAndroidManager.openInBrowser(context, u) },
                                    onNavigationStateChanged = { back, _ -> externalCanGoBack = back },
                                    shouldInterceptExternalNavigation = { target, _ ->
                                        // If the user taps a link back to the installed app itself, return cleanly!
                                        if (app.isSameAppNavigation(target)) {
                                            externalWebViewHolder[0]?.let { BreezeWebViewFactory.destroySafely(it) }
                                            externalWebViewHolder[0] = null
                                            externalViewUrl = null
                                            primaryWebViewHolder[0]?.loadUrl(target)
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                )
                            }
                        ).also { wv ->
                            externalWebViewHolder[0] = wv
                            wv.loadUrl(extUrl)
                        }
                    }
                )
            }
        }

        // Bottom feedback pill
        AnimatedVisibility(
            visible = snackbarMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .zIndex(55f)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.inverseSurface,
                shadowElevation = 6.dp
            ) {
                Text(
                    text = snackbarMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }

        // Per-app details / permissions / data / uninstall sheet
        if (showDetailsSheet) {
            InstalledAppsManagerSheet(
                apps = allAppsCache,
                initialDetailAppId = app.id,
                activeWebViewForApp = { id -> if (id == app.id) primaryWebViewHolder[0] else null },
                onAppsChanged = { list ->
                    allAppsCache = list
                    val updated = list.firstOrNull { it.id == app.id }
                    if (updated != null) {
                        onAppUpdated(updated)
                    } else {
                        showDetailsSheet = false
                        onCloseHost()
                    }
                },
                onLaunchApp = { showDetailsSheet = false },
                onEditApp = {
                    showDetailsSheet = false
                    showEditSheet = true
                },
                onShowMessage = { snackbarMessage = it },
                onDismiss = { showDetailsSheet = false }
            )
        }

        // Edit app customization sheet
        if (showEditSheet) {
            val draft = remember(app) {
                WebAppDraft(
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
            }
            InstallWebAppSheet(
                draft = draft,
                onDismiss = { showEditSheet = false },
                onConfirm = { edited ->
                    showEditSheet = false
                    scope.launch {
                        val iconPath = if (edited.customIconSelected) {
                            WebAppManifestInspector.commitIconSelection(context, app.id, edited.selectedIconPath)
                        } else {
                            edited.detectedIconPath
                        }
                        val updated = app.copy(
                            name = edited.name,
                            customName = if (edited.name.trim() != edited.detectedName.trim()) edited.name.trim() else null,
                            iconPath = iconPath,
                            customIconSelected = edited.customIconSelected,
                            fullScreen = edited.fullScreen,
                            standalone = edited.standalone,
                            openExternalSeparately = edited.openExternalSeparately,
                            isolatedData = edited.isolatedData,
                            updatedAtMs = System.currentTimeMillis()
                        )
                        allAppsCache = WebAppStore.upsert(context, updated)
                        WebAppAndroidManager.pinOrUpdateShortcut(context, updated, updateOnlyIfPinned = true)
                        onAppUpdated(updated)
                        snackbarMessage = "Saved changes for ${updated.effectiveName}"
                    }
                },
                onOpenAppSettings = {
                    showEditSheet = false
                    allAppsCache = WebAppStore.loadAll(context)
                    showDetailsSheet = true
                }
            )
        }

        // Per-app permission prompt dialog
        pendingSitePrompt?.let { (message, permType, onAllow) ->
            AlertDialog(
                onDismissRequest = {
                    pendingDenyAction?.invoke()
                    pendingDenyAction = null
                    pendingSitePrompt = null
                },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text(permType.title) },
                text = { Text(message) },
                confirmButton = {
                    Button(
                        onClick = {
                            pendingSitePrompt = null
                            pendingDenyAction = null
                            onAllow()
                        },
                        shape = CircleShape
                    ) { Text("Allow") }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            pendingDenyAction?.invoke()
                            pendingDenyAction = null
                            pendingSitePrompt = null
                        }
                    ) { Text("Block") }
                }
            )
        }
    }
}
