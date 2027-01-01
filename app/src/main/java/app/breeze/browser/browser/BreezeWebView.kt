package app.breeze.browser.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.ViewGroup
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ScriptHandler
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.Collections
import java.util.WeakHashMap
import app.breeze.browser.browser.adblock.AntiAdblockDetector
import app.breeze.browser.browser.adblock.DomainMatcher
import app.breeze.browser.browser.privacy.ExternalIntentAction
import app.breeze.browser.browser.privacy.ExternalIntentAssessment
import app.breeze.browser.browser.privacy.PrivacySettingsConfig
import app.breeze.browser.browser.privacy.SiteSecurityValidator
import app.breeze.browser.browser.privacy.SiteSettingsManager
import app.breeze.browser.browser.privacy.SiteSettingsPolicyConfig
import app.breeze.browser.browser.privacy.WebViewPrivacyManager
import app.breeze.browser.data.BlockedElementRule
import app.breeze.browser.data.BrowserProfile
import app.breeze.browser.data.CrashDiagnosticsLogger
import app.breeze.browser.data.ElementPickerState
import app.breeze.browser.data.MediaItem
import app.breeze.browser.data.PickedElementBox
import app.breeze.browser.data.ReaderArticle
import app.breeze.browser.data.SiteConfig
import app.breeze.browser.data.UserAgentMode
import app.breeze.browser.data.WebContextHitTarget
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

data class WebViewCallbacks(
    val onPageStarted: (url: String) -> Unit,
    val onPageFinished: (url: String, title: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    val onProgressChanged: (progress: Float) -> Unit,
    val onTitleChanged: (title: String) -> Unit,
    val onDownloadRequested: (url: String, fileName: String, mimeType: String?, referer: String, userAgent: String) -> Unit,
    val onNavigationStateChanged: (canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    val onFindResult: (activeOrdinal: Int, numberOfMatches: Int, isDoneCounting: Boolean) -> Unit = { _, _, _ -> },
    val onPickerSelection: (ElementPickerState) -> Unit = {},
    val onBlockedCountTick: () -> Unit = {},
    val onScrollDirectionChanged: (scrollingDown: Boolean) -> Unit = {},
    val onLongPressContext: (WebContextHitTarget) -> Unit = {},
    val onBlockedSiteNavigation: (host: String) -> Unit = {},
    val onPasswordFormSubmitted: (host: String, username: String, password: String) -> Unit = { _, _, _ -> },
    val onPasswordFieldFocused: (host: String) -> Unit = {},
    val onPasswordFieldFocusedRect: (host: String, leftRatio: Float, topRatio: Float, rightRatio: Float, bottomRatio: Float) -> Unit = { _, _, _, _, _ -> },
    val onPasswordFieldRectUpdated: (host: String, leftRatio: Float, topRatio: Float, rightRatio: Float, bottomRatio: Float) -> Unit = { _, _, _, _, _ -> },
    val onPasswordFocusLost: (host: String) -> Unit = {},
    val onCredentialEditedAfterFill: (host: String, leftRatio: Float, topRatio: Float, rightRatio: Float, bottomRatio: Float) -> Unit = { _, _, _, _, _ -> },
    val onEnterWebsiteFullscreen: (
        customView: android.view.View,
        callback: WebChromeClient.CustomViewCallback,
        videoUrl: String,
        title: String,
        currentPosMs: Long,
        durationMs: Long,
        referer: String,
        userAgent: String
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    val onExitWebsiteFullscreen: () -> Unit = {},
    val onAntiAdblockDetected: (host: String, signal: String) -> Unit = { _, _ -> },
    val onTrackingParamsCleaned: (count: Int) -> Unit = {},
    val onShortenerRedirectUnwrapped: (originalHost: String, destinationHost: String) -> Unit = { _, _ -> },
    val onSslErrorBlocked: (host: String, reason: String) -> Unit = { _, _ -> },
    val onMixedContentDetected: (subresourceUrl: String, blockedByPolicy: Boolean) -> Unit = { _, _ -> },
    val onWebPermissionRequest: (host: String, request: PermissionRequest) -> Unit = { _, req -> req.deny() },
    val onGeolocationPrompt: (origin: String, callback: GeolocationPermissions.Callback) -> Unit = { orig, cb -> cb.invoke(orig, false, false) },
    val onExternalAppRequest: (assessment: ExternalIntentAssessment, rawUri: String) -> Unit = { _, _ -> },
    val onNewWindowRedirectRequest: (sourceUrl: String, targetUrl: String, isUserGesture: Boolean) -> Unit = { _, _, _ -> },
    val onOpenPopupTab: (sourceUrl: String, targetUrl: String, isUserGesture: Boolean) -> Unit = { _, _, _ -> },
    val onCreatePopupChildWebView: (sourceUrl: String, isDialog: Boolean, isUserGesture: Boolean) -> WebView? = { _, _, _ -> null },
    val onCloseWindowRequested: () -> Unit = {},
    val onUserTouchInteraction: (nowMs: Long) -> Unit = {},
    val onMainFrameNavigationHop: (url: String, isRedirect: Boolean, hasUserGesture: Boolean, isKnownAdOrShortener: Boolean) -> Unit = { _, _, _, _ -> },
    val onMainFrameCommitted: (url: String, isSpaUpdate: Boolean) -> Unit = { _, _ -> },
    val shouldSuppressAutoBounce: (url: String, hasUserGesture: Boolean) -> Boolean = { _, _ -> false },
    val shouldInterceptExternalNavigation: (url: String, hasUserGesture: Boolean) -> Boolean = { _, _ -> false },
    val onRenderProcessGone: (didCrash: Boolean) -> Unit = {}
)

/**
 * Runtime privacy/blocker snapshot readable safely from WebView background threads.
 */
@Volatile
var globalPrivacySnapshot = PrivacySnapshot()

data class PrivacySnapshot(
    val httpsOnlyMode: Boolean = true,
    val globalJsEnabled: Boolean = true,
    val forceDarkWeb: Boolean = false,
    val siteConfigs: Map<String, SiteConfig> = emptyMap(),
    val elementRules: List<BlockedElementRule> = emptyList(),
    val blockedSites: Set<String> = emptySet(),
    val dataSaverEnabled: Boolean = false,
    val isMeteredNetwork: Boolean = false,
    val reduceMedia: Boolean = false,
    val blockVideo: Boolean = false,
    val disableAutoplay: Boolean = false,
    val dataSaverDisabledSites: Set<String> = emptySet(),
    val adBlockEnabled: Boolean = true,
    val temporaryDisabledHosts: Set<String> = emptySet(),
    val trackingParamCleaningEnabled: Boolean = true,
    val shortenerUnwrapEnabled: Boolean = true,
    val antiAdblockDetectionEnabled: Boolean = true,
    val redirectPopupAlertEnabled: Boolean = true,
    val appSurfaceColorInt: Int = android.graphics.Color.TRANSPARENT,
    val privacyConfig: PrivacySettingsConfig = PrivacySettingsConfig(),
    val warnSslErrors: Boolean = true,
    val siteSettingsPolicy: SiteSettingsPolicyConfig = SiteSettingsPolicyConfig(),
    val incognitoKeyboardPrivacy: Boolean = true
) {
    fun isSoundAllowedForHost(host: String): Boolean {
        val key = host.lowercase().removePrefix("www.")
        return siteConfigs[key]?.soundAllowed ?: siteSettingsPolicy.soundAllowedDefault
    }

    fun arePopupsAllowedForHost(host: String): Boolean {
        val key = host.lowercase().removePrefix("www.")
        return siteConfigs[key]?.popupsAllowed ?: siteSettingsPolicy.popupsAllowedDefault
    }

    fun thirdPartyCookiesOverrideForHost(host: String): Boolean? {
        val key = host.lowercase().removePrefix("www.")
        return siteConfigs[key]?.thirdPartyCookiesAllowed
    }

    fun desktopSiteOverrideForHost(host: String): Boolean? {
        val key = host.lowercase().removePrefix("www.")
        return siteConfigs[key]?.desktopSite
    }

    fun effectiveAdBlockDisabledHosts(): Set<String> {
        val permanent = siteConfigs.values
            .filter { it.adBlockEnabled == false }
            .map { it.host }
        if (permanent.isEmpty() && temporaryDisabledHosts.isEmpty()) return emptySet()
        return HashSet<String>(permanent.size + temporaryDisabledHosts.size).apply {
            addAll(permanent)
            addAll(temporaryDisabledHosts)
        }
    }
    fun isJsEnabledForHost(host: String): Boolean {
        val key = host.lowercase().removePrefix("www.")
        return siteConfigs[key]?.javascriptEnabled ?: globalJsEnabled
    }

    fun isNightModeEnabledForHost(host: String): Boolean {
        val key = DarkReaderManager.normalizeHost(host)
        if (key.isEmpty()) return forceDarkWeb
        val override = siteConfigs.entries.firstOrNull { (k, _) ->
            DarkReaderManager.normalizeHost(k) == key
        }?.value?.nightModeEnabled
        return override ?: forceDarkWeb
    }

    fun excludedNightModeHosts(): Set<String> {
        val excluded = siteConfigs.values
            .filter { it.nightModeEnabled == false }
            .map { DarkReaderManager.normalizeHost(it.host) }
            .filter { it.isNotEmpty() }
            .toSet()
        return excluded
    }

    fun includedNightModeHosts(): Set<String> {
        val included = siteConfigs.values
            .filter { it.nightModeEnabled == true }
            .map { DarkReaderManager.normalizeHost(it.host) }
            .filter { it.isNotEmpty() }
            .toSet()
        return included
    }

    fun isSiteBlocked(host: String): Boolean {
        val key = host.lowercase().removePrefix("www.")
        return key.isNotEmpty() && blockedSites.any { it.lowercase().removePrefix("www.") == key }
    }

    /** Data Saver is only active on mobile data or metered Wi-Fi networks. */
    fun isDataSaverActive(): Boolean = dataSaverEnabled && isMeteredNetwork

    private fun isDataSaverAllowedOnHost(host: String): Boolean {
        if (!isDataSaverActive()) return false
        val key = host.lowercase().removePrefix("www.")
        return dataSaverDisabledSites.none { it.lowercase().removePrefix("www.") == key }
    }

    fun shouldBlockImagesForHost(host: String): Boolean {
        return reduceMedia && isDataSaverAllowedOnHost(host)
    }

    fun shouldBlockVideoForHost(host: String): Boolean {
        return blockVideo && isDataSaverAllowedOnHost(host)
    }

    fun shouldDisableAutoplayForHost(host: String): Boolean {
        return disableAutoplay && isDataSaverAllowedOnHost(host)
    }
}

object BreezeWebViewFactory {

    /**
     * Tracks live WebViews weakly so Service Worker requests are attributed only by their
     * verified request headers (`Referer` / `Origin`) to matching tabs/profiles without
     * global mutable last-tab-wins attribution or cross-Incognito leakage.
     */
    internal object ServiceWorkerRequestRegistry {
        data class Entry(
            val profileId: String,
            val isIncognito: Boolean,
            val hostRef: AtomicReference<String>,
            val onBlockedTick: () -> Unit
        )

        private val entries: MutableMap<WebView, Entry> =
            java.util.Collections.synchronizedMap(java.util.WeakHashMap())

        fun register(
            webView: WebView,
            profileId: String,
            isIncognito: Boolean,
            hostRef: AtomicReference<String>,
            onBlockedTick: () -> Unit
        ) {
            entries[webView] = Entry(profileId, isIncognito, hostRef, onBlockedTick)
        }

        fun unregister(webView: WebView) {
            entries.remove(webView)
        }

        fun extractVerifiedHost(requestHeaders: Map<String, String>?): String {
            if (requestHeaders.isNullOrEmpty()) return ""
            val referer = requestHeaders.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
            val refHost = referer?.let { DomainMatcher.extractHostFromUrl(it) }.orEmpty()
            if (refHost.isNotEmpty()) return DomainMatcher.canonicalHost(refHost)
            val origin = requestHeaders.entries.firstOrNull { it.key.equals("Origin", ignoreCase = true) }?.value
            val originHost = origin?.let { DomainMatcher.extractHostFromUrl(it) }.orEmpty()
            return if (originHost.isNotEmpty()) DomainMatcher.canonicalHost(originHost) else ""
        }

        fun resolveMatchingCallbacks(
            snapshotEntries: Collection<Entry>,
            documentHost: String
        ): List<() -> Unit> {
            val canonicalDoc = DomainMatcher.canonicalHost(documentHost)
            if (canonicalDoc.isEmpty()) return emptyList()
            val exactMatches = snapshotEntries.filter { entry ->
                DomainMatcher.canonicalHost(entry.hostRef.get()) == canonicalDoc
            }
            if (exactMatches.isEmpty()) return emptyList()
            // Avoid leaking blocked-count telemetry across Incognito/normal or different profiles
            // when the same host is simultaneously open in conflicting privacy contexts.
            val distinctContexts = exactMatches.map { it.profileId to it.isIncognito }.toSet()
            if (distinctContexts.size > 1) return emptyList()
            return listOf(exactMatches.first().onBlockedTick)
        }

        fun dispatchBlockedTick(documentHost: String, mainHandler: Handler) {
            val snapshot = synchronized(entries) { entries.values.toList() }
            val callbacks = resolveMatchingCallbacks(snapshot, documentHost)
            if (callbacks.isNotEmpty()) {
                mainHandler.post { callbacks.forEach { runCatching(it) } }
            }
        }
    }

    private val serviceWorkerHookInstalled = AtomicBoolean(false)
    private val serviceWorkerMainHandler by lazy { Handler(Looper.getMainLooper()) }

    private fun ensureServiceWorkerInterception() {
        if (!serviceWorkerHookInstalled.compareAndSet(false, true)) return
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE) &&
                WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_SHOULD_INTERCEPT_REQUEST)
            ) {
                ServiceWorkerControllerCompat.getInstance().setServiceWorkerClient(
                    object : ServiceWorkerClientCompat() {
                        override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                            val verifiedHost = ServiceWorkerRequestRegistry.extractVerifiedHost(request.requestHeaders)
                            val outcome = AdBlocker.interceptServiceWorker(
                                request = request,
                                fallbackPageHost = ""
                            )
                            if (outcome.blocked) {
                                if (verifiedHost.isNotEmpty()) {
                                    ServiceWorkerRequestRegistry.dispatchBlockedTick(
                                        verifiedHost,
                                        serviceWorkerMainHandler
                                    )
                                }
                                return outcome.response
                            }
                            return null
                        }
                    }
                )
            }
        } catch (_: Throwable) {
            // Safely ignore on older/OEM WebView implementations that do not expose ServiceWorkerController.
        }
    }

    private const val DESKTOP_USER_AGENT_FALLBACK_MAJOR = "131"
    private const val DESKTOP_VIEWPORT_CONTENT = "width=1280, user-scalable=yes"
    private val CHROME_MAJOR_REGEX = Regex("""Chrome/(\d+)""")

    private val desktopModeByWebView = Collections.synchronizedMap(WeakHashMap<WebView, Boolean>())
    private val mobileUserAgentByWebView = Collections.synchronizedMap(WeakHashMap<WebView, String>())
    private val mobileMetadataByWebView = Collections.synchronizedMap(WeakHashMap<WebView, UserAgentMetadata?>())
    private val desktopViewportScriptHandlers = Collections.synchronizedMap(WeakHashMap<WebView, ScriptHandler>())

    internal fun buildDesktopUserAgent(mobileUserAgent: String): String {
        val major = CHROME_MAJOR_REGEX.find(mobileUserAgent)?.groupValues?.getOrNull(1)
            ?.takeIf { it.isNotBlank() }
            ?: DESKTOP_USER_AGENT_FALLBACK_MAJOR
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$major.0.0.0 Safari/537.36"
    }

    internal val DESKTOP_VIEWPORT_JS: String = """
        (function() {
          try {
            window.__breezeDesktopModeActive = true;
            var DESKTOP_CONTENT = '$DESKTOP_VIEWPORT_CONTENT';
            function applyViewport() {
              if (!window.__breezeDesktopModeActive) return;
              var head = document.head || document.getElementsByTagName('head')[0];
              if (!head) return;
              var metas = head.querySelectorAll('meta[name="viewport" i]');
              if (metas.length === 0) {
                var m = document.createElement('meta');
                m.setAttribute('name', 'viewport');
                m.setAttribute('content', DESKTOP_CONTENT);
                m.setAttribute('data-breeze-injected', '1');
                head.appendChild(m);
                return;
              }
              for (var i = 0; i < metas.length; i++) {
                var el = metas[i];
                var cur = el.getAttribute('content') || '';
                if (!el.hasAttribute('data-breeze-orig-viewport') && cur !== DESKTOP_CONTENT) {
                  el.setAttribute('data-breeze-orig-viewport', cur);
                }
                if (cur !== DESKTOP_CONTENT) {
                  el.setAttribute('content', DESKTOP_CONTENT);
                }
              }
            }
            applyViewport();
            if (!window.__breezeDesktopObserver && typeof MutationObserver !== 'undefined') {
              var root = document.documentElement || document;
              var obs = new MutationObserver(function() {
                if (window.__breezeDesktopModeActive) applyViewport();
              });
              obs.observe(root, { childList: true, subtree: true, attributes: true, attributeFilter: ['content'] });
              window.__breezeDesktopObserver = obs;
            }
            if (!window.__breezeDesktopDomListener) {
              window.__breezeDesktopDomListener = true;
              document.addEventListener('DOMContentLoaded', applyViewport, { passive: true });
            }
          } catch (e) {}
        })();
    """.trimIndent()

    private const val MOBILE_VIEWPORT_RESTORE_JS = """
        (function() {
          try {
            window.__breezeDesktopModeActive = false;
            if (window.__breezeDesktopObserver) {
              try { window.__breezeDesktopObserver.disconnect(); } catch (e) {}
              window.__breezeDesktopObserver = null;
            }
            var metas = document.querySelectorAll('meta[name="viewport" i]');
            for (var i = 0; i < metas.length; i++) {
              var el = metas[i];
              if (el.getAttribute('data-breeze-injected') === '1') {
                el.remove();
              } else if (el.hasAttribute('data-breeze-orig-viewport')) {
                el.setAttribute('content', el.getAttribute('data-breeze-orig-viewport') || 'width=device-width, initial-scale=1');
                el.removeAttribute('data-breeze-orig-viewport');
              }
            }
          } catch (e) {}
        })();
    """

    private fun buildDesktopMetadata(base: UserAgentMetadata?): UserAgentMetadata {
        val builder = UserAgentMetadata.Builder()
            .setMobile(false)
            .setPlatform("Linux")
            .setPlatformVersion("6.6.0")
            .setArchitecture("x86")
            .setBitness(64)
            .setModel("")
            .setWow64(false)
        if (base != null) {
            if (base.brandVersionList.isNotEmpty()) {
                builder.setBrandVersionList(base.brandVersionList)
            }
            if (!base.fullVersion.isNullOrBlank()) {
                builder.setFullVersion(base.fullVersion)
            }
        }
        return builder.build()
    }

    private fun detachDesktopViewportScript(webView: WebView) {
        val handler = desktopViewportScriptHandlers.remove(webView) ?: return
        runCatching { handler.remove() }
    }

    private fun syncDesktopViewportScript(webView: WebView, enabled: Boolean) {
        detachDesktopViewportScript(webView)
        if (!enabled) return
        val supportsDocStart = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        }.getOrDefault(false)
        if (!supportsDocStart) return
        runCatching {
            val handler = WebViewCompat.addDocumentStartJavaScript(
                webView,
                DESKTOP_VIEWPORT_JS,
                setOf("https://*", "http://*")
            )
            desktopViewportScriptHandlers[webView] = handler
        }
    }

    private fun applyUserAgentMetadataForDesktop(
        webView: WebView,
        desktopMode: Boolean,
        wasDesktop: Boolean = false
    ) {
        val supported = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)
        }.getOrDefault(false)
        if (!supported) return
        runCatching {
            if (!mobileMetadataByWebView.containsKey(webView)) {
                mobileMetadataByWebView[webView] = runCatching {
                    WebSettingsCompat.getUserAgentMetadata(webView.settings)
                }.getOrNull()
            }
            val original = mobileMetadataByWebView[webView]
            when {
                desktopMode -> {
                    WebSettingsCompat.setUserAgentMetadata(webView.settings, buildDesktopMetadata(original))
                }
                original != null -> {
                    WebSettingsCompat.setUserAgentMetadata(webView.settings, original)
                }
                wasDesktop -> {
                    WebSettingsCompat.setUserAgentMetadata(
                        webView.settings,
                        UserAgentMetadata.Builder()
                            .setMobile(true)
                            .setPlatform("Android")
                            .build()
                    )
                }
            }
        }
    }

    private fun syncDesktopModeInternal(
        webView: WebView,
        desktopMode: Boolean,
        targetUa: String,
        reload: Boolean
    ) {
        val prevDesktop = desktopModeByWebView[webView]
        val prevUa = runCatching { webView.settings.userAgentString }.getOrNull()
        val stateChanged = (prevDesktop != null && prevDesktop != desktopMode) || prevUa != targetUa

        desktopModeByWebView[webView] = desktopMode
        if (prevUa != targetUa) {
            webView.settings.userAgentString = targetUa
        }
        webView.settings.useWideViewPort = true
        webView.settings.loadWithOverviewMode = true
        applyUserAgentMetadataForDesktop(webView, desktopMode, wasDesktop = prevDesktop == true)
        syncDesktopViewportScript(webView, desktopMode)

        if (stateChanged) {
            if (webView.settings.javaScriptEnabled) {
                runCatching {
                    webView.evaluateJavascript(
                        if (desktopMode) DESKTOP_VIEWPORT_JS else MOBILE_VIEWPORT_RESTORE_JS,
                        null
                    )
                }
            }
            if (reload) {
                val curUrl = webView.url.orEmpty()
                if (curUrl.startsWith("http://", ignoreCase = true) || curUrl.startsWith("https://", ignoreCase = true)) {
                    webView.loadUrl(curUrl, mapOf("Cache-Control" to "no-cache"))
                } else {
                    webView.reload()
                }
            }
        }
    }

    @Volatile
    private var appIsDarkTheme: Boolean = false

    private const val MEDIA_SCAN_SCRIPT = """
        (function() {
          var seen = {};
          var items = [];
          function add(url, label, kind) {
            if (!url || url.indexOf('data:') === 0 || url.indexOf('blob:') === 0) return;
            if (seen[url]) return;
            seen[url] = true;
            items.push({ url: url, label: (label || '').slice(0, 64), kind: kind || '' });
          }
          document.querySelectorAll('video').forEach(function(v, i) {
            if (v.currentSrc) add(v.currentSrc, 'Video ' + (i + 1), 'video');
            if (v.src) add(v.src, 'Video ' + (i + 1), 'video');
            v.querySelectorAll('source').forEach(function(s) {
              if (s.src) add(s.src, 'Video source ' + (i + 1), 'video');
            });
          });
          document.querySelectorAll('audio').forEach(function(a, i) {
            if (a.currentSrc) add(a.currentSrc, 'Audio ' + (i + 1), 'audio');
            if (a.src) add(a.src, 'Audio ' + (i + 1), 'audio');
            a.querySelectorAll('source').forEach(function(s) {
              if (s.src) add(s.src, 'Audio source ' + (i + 1), 'audio');
            });
          });
          var dlRe = /\.(mp4|mkv|webm|mov|m3u8|ts|mp3|m4a|flac|wav|ogg|aac|pdf|doc|docx|xls|xlsx|ppt|pptx|txt|zip|rar|7z|tar|gz|apk)(\?|#|$)/i;
          document.querySelectorAll('a[href]').forEach(function(a) {
            if (a.href && dlRe.test(a.href)) add(a.href, (a.innerText || a.download || '').trim(), 'link');
          });
          document.querySelectorAll('img').forEach(function(img) {
            var w = img.naturalWidth || img.width || 0;
            var h = img.naturalHeight || img.height || 0;
            if (w >= 160 || h >= 160) {
              var imgUrl = img.currentSrc || img.src || img.getAttribute('data-src') || '';
              add(imgUrl, img.alt ? img.alt.slice(0, 48) : (w + 'x' + h + ' image'), 'image');
            }
          });
          return JSON.stringify(items.slice(0, 50));
        })();
    """

    private const val READER_EXTRACT_SCRIPT = """
        (function() {
          var title = document.title || '';
          var h1 = document.querySelector('article h1, main h1, h1');
          if (h1 && h1.innerText && h1.innerText.trim().length > 2) {
            title = h1.innerText.trim();
          }
          var byline = '';
          var metaAuthor = document.querySelector('meta[name="author"], [rel="author"], .author, .byline');
          if (metaAuthor) {
            byline = (metaAuthor.getAttribute && metaAuthor.getAttribute('content')) || metaAuthor.innerText || '';
            byline = byline.trim().slice(0, 80);
          }
          var root = document.querySelector('article') || document.querySelector('main') || document.querySelector('[role="main"]') || document.body;
          var paras = [];
          var seen = {};
          if (root) {
            var nodes = root.querySelectorAll('h2, h3, p, blockquote, li');
            for (var i = 0; i < nodes.length && paras.length < 180; i++) {
              var n = nodes[i];
              var text = (n.innerText || '').replace(/\s+/g, ' ').trim();
              if (text.length < (n.tagName === 'H2' || n.tagName === 'H3' ? 4 : 32)) continue;
              if (seen[text]) continue;
              seen[text] = true;
              paras.push(n.tagName === 'H2' || n.tagName === 'H3' ? '## ' + text : text);
            }
          }
          return JSON.stringify({ title: title, byline: byline, paragraphs: paras });
        })();
    """

    private const val ELEMENT_PICKER_INIT_SCRIPT = """
        (function() {
          if (window.__breezePicker) return;
          function buildSelector(el) {
            if (!el || !el.tagName) return 'body';
            var tag = el.tagName.toLowerCase();
            if (tag === 'html' || tag === 'body') return tag;
            if (el.id && /^[a-zA-Z][\w-]*$/.test(el.id)) return '#' + el.id;
            var cls = Array.prototype.slice.call(el.classList || [])
              .filter(function(c) { return /^[a-zA-Z_][\w-]*$/.test(c) && c.indexOf('breeze-') !== 0; })
              .slice(0, 2);
            var base = cls.length > 0 ? (tag + '.' + cls.join('.')) : tag;
            var p = el.parentElement;
            if (p) {
              var sameTag = Array.prototype.filter.call(p.children, function(c) { return c.tagName === el.tagName; });
              if (sameTag.length > 1) {
                var sameMatch = cls.length > 0
                  ? sameTag.filter(function(c) {
                      return cls.every(function(cl) { return c.classList && c.classList.contains(cl); });
                    })
                  : sameTag;
                if (sameMatch.length > 1 || cls.length === 0) {
                  return base + ':nth-of-type(' + (sameTag.indexOf(el) + 1) + ')';
                }
              }
            }
            return base;
          }
          function cloneSnapshot(cur) {
            if (!cur || !cur.chain || !cur.chain.length) return null;
            return {
              chain: cur.chain.slice(),
              depth: cur.depth || 0
            };
          }
          function pushUndo() {
            state.undoStack.push(cloneSnapshot(state.current));
            if (state.undoStack.length > 50) state.undoStack.shift();
            state.redoStack = [];
          }
          function restorePreview() {
            if (state.previewEl) {
              try {
                state.previewEl.style.display = state.savedDisplay;
              } catch (_) {}
              state.previewEl = null;
            }
            state.previewHidden = false;
          }
          function emit() {
            var vw = Math.max(1, window.innerWidth || 1);
            var vh = Math.max(1, window.innerHeight || 1);
            var cur = state.current;
            var el = (cur && cur.chain && cur.chain.length) ? cur.chain[cur.depth] : null;
            var boxes = [];
            var selector = '';
            var tagName = '';
            var left = 0, top = 0, width = 0, height = 0;
            if (el) {
              var r = el.getBoundingClientRect ? el.getBoundingClientRect() : { left: 0, top: 0, width: 0, height: 0 };
              selector = buildSelector(el);
              tagName = (el.tagName || '').toLowerCase();
              left = r.left / vw;
              top = r.top / vh;
              width = r.width / vw;
              height = r.height / vh;
              boxes.push({
                selector: selector,
                tagName: tagName,
                left: left,
                top: top,
                width: width,
                height: height
              });
            }
            var payload = JSON.stringify({
              selector: selector,
              tagName: tagName,
              depthIndex: cur ? cur.depth : 0,
              maxDepth: (cur && cur.chain) ? Math.max(0, cur.chain.length - 1) : 0,
              left: left,
              top: top,
              width: width,
              height: height,
              isPreviewHidden: state.previewHidden,
              canUndo: state.undoStack.length > 0,
              canRedo: state.redoStack.length > 0,
              selectedElements: boxes
            });
            if (window.PickerJsBridge) {
              if (window.PickerJsBridge.postMessage) {
                window.PickerJsBridge.postMessage(payload);
              } else if (window.PickerJsBridge.onSelectionChanged) {
                window.PickerJsBridge.onSelectionChanged(payload);
              }
            }
          }
          var rafId = null;
          function onScrollOrResize() {
            if (!state.current || state.previewHidden) return;
            if (rafId !== null) return;
            rafId = window.requestAnimationFrame(function() {
              rafId = null;
              emit();
            });
          }
          var state = {
            current: null,
            undoStack: [],
            redoStack: [],
            previewEl: null,
            savedDisplay: '',
            previewHidden: false
          };
          window.addEventListener('scroll', onScrollOrResize, { passive: true, capture: true });
          window.addEventListener('resize', onScrollOrResize, { passive: true });
          window.__breezePicker = {
            selectAt: function(normX, normY) {
              restorePreview();
              var x = Math.max(0, Math.min(window.innerWidth - 1, normX * window.innerWidth));
              var y = Math.max(0, Math.min(window.innerHeight - 1, normY * window.innerHeight));
              var el = document.elementFromPoint(x, y);
              if (!el) return;
              var chain = [];
              var cur = el;
              while (cur && cur.tagName && chain.length < 25) {
                chain.push(cur);
                if (cur === document.body) break;
                cur = cur.parentElement;
              }
              if (state.current) {
                pushUndo();
              } else {
                state.undoStack.push(null);
                state.redoStack = [];
              }
              state.current = { chain: chain, depth: 0 };
              emit();
            },
            setDepth: function(d) {
              var cur = state.current;
              if (!cur || !cur.chain || !cur.chain.length) return;
              restorePreview();
              var nextDepth = Math.max(0, Math.min(cur.chain.length - 1, d));
              if (nextDepth === cur.depth) {
                emit();
                return;
              }
              pushUndo();
              state.current = { chain: cur.chain.slice(), depth: nextDepth };
              emit();
            },
            undo: function() {
              if (!state.undoStack.length) return;
              restorePreview();
              state.redoStack.push(cloneSnapshot(state.current));
              state.current = state.undoStack.pop();
              emit();
            },
            redo: function() {
              if (!state.redoStack.length) return;
              restorePreview();
              state.undoStack.push(cloneSnapshot(state.current));
              state.current = state.redoStack.pop();
              emit();
            },
            setPreview: function(hidden) {
              var cur = state.current;
              if (!cur || !cur.chain || !cur.chain.length) return;
              var target = cur.chain[cur.depth];
              if (!target) return;
              if (hidden && !state.previewHidden) {
                state.previewEl = target;
                state.savedDisplay = target.style.display || '';
                target.style.display = 'none';
                state.previewHidden = true;
              } else if (!hidden) {
                restorePreview();
              }
              emit();
            },
            cleanup: function() {
              if (rafId !== null) {
                window.cancelAnimationFrame(rafId);
                rafId = null;
              }
              window.removeEventListener('scroll', onScrollOrResize, { capture: true });
              window.removeEventListener('resize', onScrollOrResize);
              restorePreview();
              state.current = null;
              state.undoStack = [];
              state.redoStack = [];
              delete window.__breezePicker;
            }
          };
        })();
    """

    internal object WebMessageOriginValidator {
        data class ParsedOrigin(val scheme: String, val rawHost: String, val port: Int)

        fun parseOrigin(rawUrl: String?): ParsedOrigin? {
            if (rawUrl.isNullOrBlank()) return null
            val uri = runCatching { java.net.URI(rawUrl.trim()) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase(java.util.Locale.ROOT) ?: return null
            if (scheme != "http" && scheme != "https") return null
            val rawHost = uri.host?.lowercase(java.util.Locale.ROOT)?.trim()?.removeSuffix(".").orEmpty()
            if (rawHost.isEmpty() || SiteSecurityValidator.normalizeAndValidateHost(rawHost).isEmpty()) return null
            val port = if (uri.port > 0) uri.port else if (scheme == "https") 443 else 80
            return ParsedOrigin(scheme, rawHost, port)
        }

        fun canonicalOrigin(rawUrl: String?): String {
            val parsed = parseOrigin(rawUrl) ?: return ""
            return "${parsed.scheme}://${parsed.rawHost}:${parsed.port}"
        }

        /**
         * Verifies a bridge call using Chromium-enforced [sourceOrigin] and [isMainFrame]
         * against the natively tracked [activeMainFrameOrigin]. Never trusts webpage JS input.
         * Returns the verified native credential/domain host if valid, or null if rejected.
         */
        fun verify(
            sourceOrigin: String?,
            isMainFrame: Boolean,
            activeMainFrameOrigin: String?,
            requireHttps: Boolean
        ): String? {
            if (!isMainFrame) return null
            val src = parseOrigin(sourceOrigin) ?: return null
            val expected = parseOrigin(activeMainFrameOrigin) ?: return null
            if (requireHttps && (src.scheme != "https" || expected.scheme != "https")) return null
            if (src != expected) return null
            val baseHost = SiteSecurityValidator.normalizeAndValidateHost(expected.rawHost)
            if (baseHost.isEmpty()) return null
            return if (requireHttps && expected.port != 443) "$baseHost:${expected.port}" else baseHost
        }
    }

    internal fun parsePickerStateJson(json: String?): ElementPickerState? {
        if (json.isNullOrBlank() || json.length > 32768) return null
        return try {
            val obj = JSONObject(json)
            val selectedList = mutableListOf<PickedElementBox>()
            val arr = obj.optJSONArray("selectedElements")
            if (arr != null) {
                val count = arr.length().coerceAtMost(100)
                for (i in 0 until count) {
                    val item = arr.optJSONObject(i) ?: continue
                    val sel = item.optString("selector").take(256)
                    if (sel.isBlank()) continue
                    selectedList.add(
                        PickedElementBox(
                            selector = sel,
                            tagName = item.optString("tagName").take(64),
                            left = item.optDouble("left", 0.0).toFloat(),
                            top = item.optDouble("top", 0.0).toFloat(),
                            width = item.optDouble("width", 0.0).toFloat(),
                            height = item.optDouble("height", 0.0).toFloat()
                        )
                    )
                }
            }
            ElementPickerState(
                selector = obj.optString("selector").take(256),
                tagName = obj.optString("tagName").take(64),
                depthIndex = obj.optInt("depthIndex", 0).coerceIn(0, 64),
                maxDepth = obj.optInt("maxDepth", 0).coerceIn(0, 64),
                left = obj.optDouble("left", 0.0).toFloat(),
                top = obj.optDouble("top", 0.0).toFloat(),
                width = obj.optDouble("width", 0.0).toFloat(),
                height = obj.optDouble("height", 0.0).toFloat(),
                isPreviewHidden = obj.optBoolean("isPreviewHidden", false),
                selectedElements = selectedList,
                canUndo = obj.optBoolean("canUndo", false),
                canRedo = obj.optBoolean("canRedo", false)
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Kept safe under R8 via `-keepclassmembers` and explicit `PickerJsBridge` keep rule in proguard-rules.pro.
     * Fallback strictly for WebViews without WebViewFeature.WEB_MESSAGE_LISTENER.
     */
    class PickerJsBridge(
        private val onUpdate: (ElementPickerState) -> Unit
    ) {
        private val mainHandler = Handler(Looper.getMainLooper())

        @JavascriptInterface
        fun onSelectionChanged(json: String?) {
            val state = parsePickerStateJson(json) ?: return
            mainHandler.post { onUpdate(state) }
        }
    }

    fun savedPagesDir(context: Context): File {
        return File(context.filesDir, "saved_pages").apply {
            if (!exists()) mkdirs()
        }
    }

    internal fun isPathInsideDir(file: File, dir: File): Boolean {
        return try {
            val rootPath = dir.canonicalPath
            val rootPrefix = if (rootPath.endsWith(File.separator)) rootPath else rootPath + File.separator
            val filePath = file.canonicalPath
            filePath.startsWith(rootPrefix)
        } catch (_: Throwable) {
            false
        }
    }

    internal fun sanitizeTranslateLang(targetLang: String): String {
        val clean = targetLang.trim()
        return if (TRANSLATE_LANG_REGEX.matches(clean)) clean else "en"
    }

    private val TRANSLATE_LANG_REGEX = Regex("^[a-zA-Z]{2,3}(?:-[a-zA-Z]{2,4})?$")

    fun buildTranslateUrl(url: String, targetLang: String = "en"): String {
        val encoded = URLEncoder.encode(url, StandardCharsets.UTF_8.name())
        val safeLang = sanitizeTranslateLang(targetLang)
        return "https://translate.google.com/translate?sl=auto&tl=$safeLang&u=$encoded"
    }

    fun isTranslatedPageUrl(url: String): Boolean {
        if (url.isBlank()) return false
        val parsed = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
        val host = parsed.host?.lowercase()?.removeSuffix(".") ?: return false
        val path = parsed.rawPath.orEmpty()
        if (host.endsWith(".translate.goog")) return true
        if (host.startsWith("translate.google.") && (path.startsWith("/translate") || path.startsWith("/website"))) {
            return extractQueryParam(parsed.rawQuery, "u") != null
        }
        return false
    }

    fun extractOriginalUrlFromTranslate(url: String): String? {
        if (url.isBlank()) return null
        val parsed = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return null
        val host = parsed.host?.lowercase()?.removeSuffix(".") ?: return null
        val path = parsed.rawPath.orEmpty()
        if (host.startsWith("translate.google.") && (path.startsWith("/translate") || path.startsWith("/website"))) {
            val rawTarget = extractQueryParam(parsed.rawQuery, "u") ?: return null
            val decoded = runCatching {
                java.net.URLDecoder.decode(rawTarget, StandardCharsets.UTF_8.name())
            }.getOrNull()?.trim().orEmpty()
            return decoded.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        }
        if (host.endsWith(".translate.goog")) {
            val encodedHost = host.removeSuffix(".translate.goog")
            if (encodedHost.isBlank()) return null
            val restoredHost = encodedHost
                .replace("--", "\u0000")
                .replace("-", ".")
                .replace("\u0000", "-")
            val filteredQuery = parsed.rawQuery
                ?.split('&')
                ?.filter { pair ->
                    val key = pair.substringBefore('=').lowercase()
                    key.isNotEmpty() && !key.startsWith("_x_tr_")
                }
                ?.joinToString("&")
                ?.takeIf { it.isNotEmpty() }
            val queryPart = if (filteredQuery != null) "?$filteredQuery" else ""
            val fragPart = parsed.rawFragment?.takeIf { it.isNotEmpty() }?.let { "#$it" }.orEmpty()
            val scheme = parsed.scheme?.lowercase()?.takeIf { it == "http" || it == "https" } ?: "https"
            return "$scheme://$restoredHost${path.ifEmpty { "/" }}$queryPart$fragPart"
        }
        return null
    }

    private fun extractQueryParam(rawQuery: String?, key: String): String? {
        if (rawQuery.isNullOrBlank()) return null
        val prefix = "$key="
        return rawQuery.split('&').firstOrNull { it.startsWith(prefix) }?.substring(prefix.length)
    }

    fun buildTranslateTextUrl(text: String, targetLang: String = "en"): String {
        val encoded = URLEncoder.encode(text, StandardCharsets.UTF_8.name())
        val safeLang = sanitizeTranslateLang(targetLang)
        return "https://translate.google.com/?sl=auto&tl=$safeLang&text=$encoded&op=translate"
    }

    fun getSelectedText(webView: WebView, onResult: (String) -> Unit) {
        if (!webView.settings.javaScriptEnabled) {
            onResult("")
            return
        }
        webView.evaluateJavascript("(window.getSelection ? window.getSelection().toString() : '').trim()") { raw ->
            val text = try {
                if (raw.isNullOrBlank() || raw == "null") "" else (JSONTokener(raw).nextValue() as? String).orEmpty().trim()
            } catch (_: Exception) {
                ""
            }
            onResult(text)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun create(
        context: Context,
        profileId: String = BrowserProfile.PERSONAL.id,
        isIncognito: Boolean,
        desktopMode: Boolean,
        textZoomPercent: Int,
        userAgentMode: UserAgentMode = if (desktopMode) UserAgentMode.DESKTOP else UserAgentMode.MOBILE,
        customUserAgent: String = "",
        callbacksProvider: () -> WebViewCallbacks
    ): WebView {
        val appContext = context.applicationContext
        val mainHandler = Handler(Looper.getMainLooper())
        val webView: WebView = object : WebView(context) {
            override fun onCreateInputConnection(outAttrs: android.view.inputmethod.EditorInfo): android.view.inputmethod.InputConnection? {
                val conn = super.onCreateInputConnection(outAttrs)
                if (isIncognito && globalPrivacySnapshot.incognitoKeyboardPrivacy) {
                    outAttrs.imeOptions = outAttrs.imeOptions or
                        android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                }
                return conn
            }
        }.apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(globalPrivacySnapshot.appSurfaceColorInt)
        }
        // Attach the isolated Chromium WebView profile (separate profile for Incognito/Guest when MULTI_PROFILE is supported).
        val attachResult = runCatching {
            ProfileWebViewManager.attachProfile(webView, profileId, isIncognito)
        }.getOrElse { err ->
            CrashDiagnosticsLogger.logError("WebView", "attachProfile failed", err)
            ProfileWebViewManager.ProfileAttachmentResult(isolated = false, profileName = null, reason = err.message)
        }
        val ephemeralUnisolated = !attachResult.isolated && ProfileWebViewManager.isEphemeralProfile(profileId, isIncognito)
        runCatching {
            ensureServiceWorkerInterception()
        }.onFailure { err ->
            CrashDiagnosticsLogger.logError("WebView", "ensureServiceWorkerInterception failed", err)
        }

        val mobileUserAgent = runCatching { webView.settings.userAgentString.orEmpty() }.getOrDefault("")
        val lastMainFrameHost = AtomicReference("")
        val lastMainFrameOrigin = AtomicReference("")
        val lastMainFrameIsHttps = AtomicBoolean(false)
        ServiceWorkerRequestRegistry.register(
            webView = webView,
            profileId = profileId,
            isIncognito = isIncognito,
            hostRef = lastMainFrameHost,
            onBlockedTick = { callbacksProvider().onBlockedCountTick() }
        )
        webView.tag = mobileUserAgent
        mobileUserAgentByWebView[webView] = mobileUserAgent
        val isCustomUa = userAgentMode == UserAgentMode.CUSTOM && customUserAgent.isNotBlank()
        val initialDesktop = !isCustomUa && (desktopMode || userAgentMode == UserAgentMode.DESKTOP)
        val resolvedUa = when {
            isCustomUa -> customUserAgent.trim()
            initialDesktop -> buildDesktopUserAgent(mobileUserAgent)
            else -> mobileUserAgent
        }

        with(webView.settings) {
            javaScriptEnabled = globalPrivacySnapshot.globalJsEnabled
            domStorageEnabled = !isIncognito && !ephemeralUnisolated
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            setSupportMultipleWindows(true)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = if (isIncognito || ephemeralUnisolated) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = true
            allowFileAccess = false
            allowContentAccess = !isIncognito && !ephemeralUnisolated
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            saveFormData = false
            textZoom = textZoomPercent.coerceIn(50, 200)
            userAgentString = resolvedUa
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Keep Chromium's algorithmic darkening disabled so it never conflicts with Dark Reader Dynamic Theme.
                isAlgorithmicDarkeningAllowed = false
            }
        }
        desktopModeByWebView[webView] = initialDesktop
        applyUserAgentMetadataForDesktop(webView, initialDesktop)
        syncDesktopViewportScript(webView, initialDesktop)
        DarkReaderManager.syncScriptHandler(webView, globalPrivacySnapshot)
        WebViewPrivacyManager.syncReferrerPolicyScript(webView, "", isIncognito)

        val supportsWebMessageListener = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
        }.getOrDefault(false)

        if (supportsWebMessageListener) {
            val webOrigins = setOf("https://*", "http://*")
            val httpsOrigins = setOf("https://*")

            runCatching {
                WebViewCompat.addWebMessageListener(webView, "PickerJsBridge", webOrigins) { _, message, sourceOrigin, isMainFrame, _ ->
                    WebMessageOriginValidator.verify(
                        sourceOrigin = sourceOrigin.toString(),
                        isMainFrame = isMainFrame,
                        activeMainFrameOrigin = lastMainFrameOrigin.get(),
                        requireHttps = false
                    ) ?: return@addWebMessageListener
                    val state = parsePickerStateJson(message.data) ?: return@addWebMessageListener
                    mainHandler.post { callbacksProvider().onPickerSelection(state) }
                }
            }.onFailure { err ->
                CrashDiagnosticsLogger.logError("WebView", "addWebMessageListener(PickerJsBridge) failed", err)
            }

            if (!isIncognito && !ephemeralUnisolated) {
                runCatching {
                    WebViewCompat.addWebMessageListener(webView, "BreezePasswordBridge", httpsOrigins) { _, message, sourceOrigin, isMainFrame, _ ->
                        val verifiedHost = WebMessageOriginValidator.verify(
                            sourceOrigin = sourceOrigin.toString(),
                            isMainFrame = isMainFrame,
                            activeMainFrameOrigin = lastMainFrameOrigin.get(),
                            requireHttps = true
                        ) ?: return@addWebMessageListener
                        val raw = message.data
                        if (raw.isNullOrBlank() || raw.length > 8192) return@addWebMessageListener
                        try {
                            val obj = JSONObject(raw)
                            fun clampRatio(v: Double): Float =
                                if (v.isFinite()) v.toFloat().coerceIn(0f, 1f) else 0f
                            val l = clampRatio(obj.optDouble("l", 0.08))
                            val t = clampRatio(obj.optDouble("t", 0.28))
                            val r = clampRatio(obj.optDouble("r", 0.92)).coerceAtLeast(l)
                            val b = clampRatio(obj.optDouble("b", 0.36)).coerceAtLeast(t)
                            when (obj.optString("action")) {
                                "submit" -> {
                                    val u = obj.optString("u").trim().take(256)
                                    val p = obj.optString("p").take(512)
                                    if (u.isNotEmpty() && p.isNotEmpty()) {
                                        mainHandler.post { callbacksProvider().onPasswordFormSubmitted(verifiedHost, u, p) }
                                    }
                                }
                                "focus" -> {
                                    mainHandler.post {
                                        val cb = callbacksProvider()
                                        cb.onPasswordFieldFocused(verifiedHost)
                                        cb.onPasswordFieldFocusedRect(verifiedHost, l, t, r, b)
                                    }
                                }
                                "rect" -> mainHandler.post { callbacksProvider().onPasswordFieldRectUpdated(verifiedHost, l, t, r, b) }
                                "blur" -> mainHandler.post { callbacksProvider().onPasswordFocusLost(verifiedHost) }
                                "edited" -> mainHandler.post { callbacksProvider().onCredentialEditedAfterFill(verifiedHost, l, t, r, b) }
                            }
                        } catch (_: Exception) {
                            // Ignore malformed page messages.
                        }
                    }
                }.onFailure { err ->
                    CrashDiagnosticsLogger.logError("WebView", "addWebMessageListener(BreezePasswordBridge) failed", err)
                }
            }

            runCatching {
                WebViewCompat.addWebMessageListener(webView, "BreezeAdBlockBridge", webOrigins) { _, message, sourceOrigin, isMainFrame, _ ->
                    val verifiedHost = WebMessageOriginValidator.verify(
                        sourceOrigin = sourceOrigin.toString(),
                        isMainFrame = isMainFrame,
                        activeMainFrameOrigin = lastMainFrameOrigin.get(),
                        requireHttps = false
                    ) ?: return@addWebMessageListener
                    val raw = message.data
                    if (raw.isNullOrBlank() || raw.length > 1024) return@addWebMessageListener
                    val sig = try {
                        JSONObject(raw).optString("phrase").trim().take(120)
                    } catch (_: Exception) {
                        ""
                    }
                    if (sig.isNotEmpty()) {
                        mainHandler.post { callbacksProvider().onAntiAdblockDetected(verifiedHost, sig) }
                    }
                }
            }.onFailure { err ->
                CrashDiagnosticsLogger.logError("WebView", "addWebMessageListener(BreezeAdBlockBridge) failed", err)
            }
        } else {
            webView.addJavascriptInterface(
                PickerJsBridge { state -> callbacksProvider().onPickerSelection(state) },
                "PickerJsBridge"
            )
            if (!isIncognito && !ephemeralUnisolated) {
                webView.addJavascriptInterface(
                    PasswordJsBridge(
                        activeMainFrameHost = lastMainFrameHost,
                        activeMainFrameOrigin = lastMainFrameOrigin,
                        activeMainFrameIsHttps = lastMainFrameIsHttps,
                        onSubmit = { host, user, pass ->
                            callbacksProvider().onPasswordFormSubmitted(host, user, pass)
                        },
                        onFocus = { host, left, top, right, bottom ->
                            val cb = callbacksProvider()
                            cb.onPasswordFieldFocused(host)
                            cb.onPasswordFieldFocusedRect(host, left, top, right, bottom)
                        },
                        onRectUpdate = { host, left, top, right, bottom ->
                            callbacksProvider().onPasswordFieldRectUpdated(host, left, top, right, bottom)
                        },
                        onFocusLost = { host ->
                            callbacksProvider().onPasswordFocusLost(host)
                        },
                        onEditedAfterFill = { host, left, top, right, bottom ->
                            callbacksProvider().onCredentialEditedAfterFill(host, left, top, right, bottom)
                        }
                    ),
                    "BreezePasswordBridge"
                )
            }
            webView.addJavascriptInterface(
                BreezeAdBlockBridge(
                    activeMainFrameHost = lastMainFrameHost,
                    onAntiAdblock = { host, signal ->
                        callbacksProvider().onAntiAdblockDetected(host, signal)
                    }
                ),
                "BreezeAdBlockBridge"
            )
        }

        WebViewPrivacyManager.applyWebViewSettings(webView, profileId, isIncognito, "")

        webView.setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
            callbacksProvider().onFindResult(activeMatchOrdinal, numberOfMatches, isDoneCounting)
        }

        val lastTouchMs = AtomicReference(0L)
        webView.setOnTouchListener { _, event ->
            val act = event?.actionMasked
            if (act == android.view.MotionEvent.ACTION_DOWN || act == android.view.MotionEvent.ACTION_UP) {
                val now = System.currentTimeMillis()
                lastTouchMs.set(now)
                callbacksProvider().onUserTouchInteraction(now)
            }
            false
        }

        // Scroll direction detection with hysteresis & cooldown to eliminate bar-hide flicker.
        var accumulatedScrollDelta = 0
        var lastEmittedScrollingDown: Boolean? = null
        var lastToggleTimeMs = 0L
        webView.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            val delta = scrollY - oldScrollY
            if (scrollY <= 8) {
                accumulatedScrollDelta = 0
                if (lastEmittedScrollingDown != false) {
                    lastEmittedScrollingDown = false
                    lastToggleTimeMs = System.currentTimeMillis()
                    callbacksProvider().onScrollDirectionChanged(false)
                }
                return@setOnScrollChangeListener
            }
            if ((delta > 0 && accumulatedScrollDelta < 0) || (delta < 0 && accumulatedScrollDelta > 0)) {
                accumulatedScrollDelta = 0
            }
            accumulatedScrollDelta += delta
            val now = System.currentTimeMillis()
            if (now - lastToggleTimeMs < 380L) return@setOnScrollChangeListener
            if (accumulatedScrollDelta > 96 && scrollY > 140) {
                accumulatedScrollDelta = 0
                if (lastEmittedScrollingDown != true) {
                    lastEmittedScrollingDown = true
                    lastToggleTimeMs = now
                    callbacksProvider().onScrollDirectionChanged(true)
                }
            } else if (accumulatedScrollDelta < -96) {
                accumulatedScrollDelta = 0
                if (lastEmittedScrollingDown != false) {
                    lastEmittedScrollingDown = false
                    lastToggleTimeMs = now
                    callbacksProvider().onScrollDirectionChanged(false)
                }
            }
        }

        // Long-press webpage context menu honoring the 12 ContextMenuOption toggles.
        webView.setOnLongClickListener { view ->
            val wv = view as? WebView ?: return@setOnLongClickListener false
            val hit = wv.hitTestResult
            val type = hit.type
            val extra = hit.extra.orEmpty()
            when (type) {
                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                    val msgHandler = Handler(Looper.getMainLooper()) { msg ->
                        val linkUrl = msg.data?.getString("url").orEmpty()
                        val title = msg.data?.getString("title").orEmpty()
                        callbacksProvider().onLongPressContext(
                            WebContextHitTarget(
                                linkUrl = linkUrl,
                                imageUrl = extra,
                                linkText = title,
                                isImage = extra.isNotBlank(),
                                isLink = linkUrl.isNotBlank()
                            )
                        )
                        true
                    }
                    wv.requestFocusNodeHref(Message.obtain(msgHandler))
                    true
                }
                WebView.HitTestResult.SRC_ANCHOR_TYPE,
                WebView.HitTestResult.ANCHOR_TYPE -> {
                    val msgHandler = Handler(Looper.getMainLooper()) { msg ->
                        val linkUrl = msg.data?.getString("url").orEmpty().ifBlank { extra }
                        val title = msg.data?.getString("title").orEmpty()
                        callbacksProvider().onLongPressContext(
                            WebContextHitTarget(
                                linkUrl = linkUrl,
                                linkText = title,
                                isLink = linkUrl.isNotBlank()
                            )
                        )
                        true
                    }
                    wv.requestFocusNodeHref(Message.obtain(msgHandler))
                    true
                }
                WebView.HitTestResult.IMAGE_TYPE -> {
                    callbacksProvider().onLongPressContext(
                        WebContextHitTarget(
                            imageUrl = extra,
                            isImage = extra.isNotBlank()
                        )
                    )
                    true
                }
                else -> false
            }
        }

        webView.setDownloadListener(
            DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                if (url.isNullOrBlank()) return@DownloadListener
                val guessedName = MultiPartDownloader.guessFileName(
                    url = url,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType.orEmpty()
                ).ifBlank { "download" }
                val referer = webView.url.orEmpty()
                val ua = userAgent.orEmpty().ifBlank { webView.settings.userAgentString.orEmpty() }
                callbacksProvider().onDownloadRequested(url, guessedName, mimeType, referer, ua)
            }
        )

        // Track host upgraded once per navigation to avoid infinite HTTPS-redirect loops.
        val upgradedOnceUrls = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                return try {
                    val uri = request.url ?: return null
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    if (scheme != "http" && scheme != "https") return null
                    val pageHost = lastMainFrameHost.get()
                    if (request.isForMainFrame) {
                        val mainOutcome = AdBlocker.interceptMainFrame(request, pageHost)
                        if (mainOutcome.blocked) {
                            mainHandler.post { callbacksProvider().onBlockedCountTick() }
                            return mainOutcome.response
                        }
                        return null
                    }
                    if (!request.isForMainFrame && scheme == "http" && lastMainFrameIsHttps.get()) {
                        val mixedBlocked = WebViewPrivacyManager.engine
                            .effectivePolicyForHost(pageHost, isIncognito)
                            .mixedContentPolicy == app.breeze.browser.browser.privacy.MixedContentPolicy.BLOCK_ALL
                        val mixedUrl = uri.toString()
                        mainHandler.post { callbacksProvider().onMixedContentDetected(mixedUrl, mixedBlocked) }
                    }
                    if (globalPrivacySnapshot.shouldBlockVideoForHost(pageHost)) {
                        val headers = request.requestHeaders
                        val accept = headers?.get("Accept")?.lowercase().orEmpty()
                        val path = uri.path?.lowercase().orEmpty()
                        val isVideoExt = path.endsWith(".mp4") || path.endsWith(".mkv") ||
                            path.endsWith(".webm") || path.endsWith(".mov") || path.endsWith(".avi") ||
                            path.endsWith(".m4v") || path.endsWith(".m3u8") || path.endsWith(".mpd") ||
                            path.endsWith(".flv")
                        if (isVideoExt || accept.startsWith("video/")) {
                            return AdBlocker.emptyResponse()
                        }
                    }
                    val blockedResponse = AdBlocker.intercept(request, pageHost)
                    if (blockedResponse != null) {
                        mainHandler.post { callbacksProvider().onBlockedCountTick() }
                        return blockedResponse
                    }
                    null
                } catch (err: Throwable) {
                    CrashDiagnosticsLogger.logError("WebView", "shouldInterceptRequest error", err)
                    null
                }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                return try {
                    val uri = request.url ?: return false
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    if (scheme == "http" || scheme == "https" || scheme == "about") {
                        view.settings.allowFileAccess = false
                        val rawUrl = uri.toString()
                        val host = UrlUtils.canonicalHost(rawUrl)
                        if (host.isNotEmpty() && globalPrivacySnapshot.isSiteBlocked(host)) {
                            callbacksProvider().onBlockedSiteNavigation(host)
                            return true
                        }
                        if (scheme == "http" || scheme == "https") {
                            val now = System.currentTimeMillis()
                            val hasGesture = request.hasGesture() ||
                                (now - lastTouchMs.get()) in 0L..TabRedirectTracker.USER_GESTURE_WINDOW_MS
                            val cb = callbacksProvider()
                            if (request.isForMainFrame && cb.shouldSuppressAutoBounce(rawUrl, hasGesture)) {
                                return true
                            }
                            val redirectCheck = AdBlocker.shouldBlockNavigationRedirect(
                                uri = uri,
                                pageHost = lastMainFrameHost.get(),
                                isRedirect = request.isRedirect
                            )
                            if (redirectCheck.blocked) {
                                WebViewPrivacyManager.engine.recordPopupOrRedirectBlocked(
                                    domain = host.ifBlank { lastMainFrameHost.get() },
                                    detail = "Redirect blocked"
                                )
                                mainHandler.post { callbacksProvider().onBlockedCountTick() }
                                return true
                            }
                            val isKnownPopunderHost = host.isNotEmpty() && isKnownAdRedirectHost(host)
                            if (request.isForMainFrame) {
                                var targetUrl = rawUrl
                                var unwrappedFromTo: Pair<String, String>? = null
                                var isShortenerHop = false
                                if (globalPrivacySnapshot.adBlockEnabled && globalPrivacySnapshot.shortenerUnwrapEnabled) {
                                    val shortEval = AdBlocker.evaluateShortenerRedirect(targetUrl)
                                    if (shortEval.wasUnwrapped) {
                                        targetUrl = shortEval.destinationUrl
                                        unwrappedFromTo = shortEval.originalHost to shortEval.destinationHost
                                        isShortenerHop = true
                                    }
                                }
                                cb.onMainFrameNavigationHop(
                                    rawUrl,
                                    request.isRedirect,
                                    hasGesture,
                                    isKnownPopunderHost || isShortenerHop
                                )
                                if (cb.shouldInterceptExternalNavigation(targetUrl, hasGesture)) {
                                    return true
                                }
                                if (rawUrl !in upgradedOnceUrls) {
                                    var cleanedCount = 0
                                    val cleanRes = WebViewPrivacyManager.engine.cleanNavigationUrl(targetUrl)
                                    if (cleanRes.changed) {
                                        targetUrl = cleanRes.cleanedUrl
                                        cleanedCount = cleanRes.removedParams.size
                                    }
                                    val httpsRes = WebViewPrivacyManager.engine.upgradeToHttpsIfNeeded(
                                        targetUrl,
                                        globalPrivacySnapshot.httpsOnlyMode
                                    )
                                    val finalUrl = httpsRes.resolvedUrl
                                    val navHeaders = WebViewPrivacyManager.engine.buildNavigationHeaders(
                                        host = UrlUtils.canonicalHost(finalUrl),
                                        isIncognito = isIncognito
                                    )
                                    // IMPORTANT: Never hijack normal in-page links or HTTP redirects via view.loadUrl()
                                    // solely to attach DNT/Sec-GPC headers, as calling loadUrl() inside shouldOverrideUrlLoading
                                    // breaks WebView's BackForwardList redirect replacement and traps Back navigation.
                                    val urlActuallyChanged = finalUrl != rawUrl
                                    if (urlActuallyChanged && finalUrl !in upgradedOnceUrls) {
                                        upgradedOnceUrls.add(rawUrl)
                                        upgradedOnceUrls.add(targetUrl)
                                        upgradedOnceUrls.add(finalUrl)
                                        if (unwrappedFromTo != null) {
                                            AdBlocker.recordShortenerUnwrapped()
                                            val pair = unwrappedFromTo
                                            mainHandler.post {
                                                callbacksProvider().onShortenerRedirectUnwrapped(pair.first, pair.second)
                                            }
                                        }
                                        if (cleanedCount > 0) {
                                            WebViewPrivacyManager.engine.recordParamsRemoved(cleanedCount)
                                            mainHandler.post {
                                                callbacksProvider().onTrackingParamsCleaned(cleanedCount)
                                            }
                                        }
                                        if (httpsRes.upgraded) {
                                            WebViewPrivacyManager.engine.recordHttpsUpgrade()
                                        }
                                        if (navHeaders.isNotEmpty()) {
                                            WebViewPrivacyManager.engine.recordSignalsSent(navHeaders.size)
                                            view.loadUrl(finalUrl, navHeaders)
                                        } else {
                                            view.loadUrl(finalUrl)
                                        }
                                        return true
                                    }
                                }
                            }
                        }
                        if (host.isNotEmpty()) {
                            lastMainFrameHost.set(host)
                            lastMainFrameOrigin.set(WebMessageOriginValidator.canonicalOrigin(uri.toString()))
                            lastMainFrameIsHttps.set(scheme == "https")
                            WebViewPrivacyManager.applyWebViewSettings(
                                view, profileId, isIncognito, host,
                                siteThirdPartyCookiesOverride = globalPrivacySnapshot.thirdPartyCookiesOverrideForHost(host)
                            )
                            applyJsForHost(view, host)
                            applyDataSaverForHost(view, host)
                        }
                        return false
                    }
                    if (scheme == "file") {
                        val targetFile = File(uri.path.orEmpty())
                        val ext = targetFile.extension.lowercase()
                        val allowedExt = ext == "mht" || ext == "mhtml"
                        return !allowedExt || !targetFile.isFile || !isPathInsideDir(targetFile, savedPagesDir(appContext))
                    }
                    val sourceHost = lastMainFrameHost.get()
                    val assessment = SiteSecurityValidator.evaluateExternalIntent(uri.toString(), sourceHost)
                    when (assessment.action) {
                        ExternalIntentAction.BLOCK -> true
                        ExternalIntentAction.ALLOW_IN_WEBVIEW -> false
                        ExternalIntentAction.PROMPT_USER -> {
                            mainHandler.post {
                                callbacksProvider().onExternalAppRequest(assessment, uri.toString())
                            }
                            true
                        }
                    }
                } catch (err: Throwable) {
                    CrashDiagnosticsLogger.logError("WebView", "shouldOverrideUrlLoading error", err)
                    false
                }
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                val safeUrl = url.orEmpty()
                val host = UrlUtils.canonicalHost(safeUrl)
                lastMainFrameOrigin.set(WebMessageOriginValidator.canonicalOrigin(safeUrl))
                lastMainFrameIsHttps.set(safeUrl.startsWith("https://", ignoreCase = true))
                if (host.isNotEmpty()) {
                    lastMainFrameHost.set(host)
                    applyJsForHost(view, host)
                    applyDataSaverForHost(view, host)
                } else {
                    lastMainFrameHost.set("")
                }
                val cb = callbacksProvider()
                cb.onMainFrameCommitted(safeUrl, false)
                cb.onPageStarted(safeUrl)
                cb.onNavigationStateChanged(view.canGoBack(), view.canGoForward())
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                val safeUrl = url.orEmpty()
                if (safeUrl.isNotBlank()) {
                    DarkReaderManager.syncPage(view, safeUrl, globalPrivacySnapshot)
                }
                if (desktopModeByWebView[view] == true && view.settings.javaScriptEnabled) {
                    runCatching { view.evaluateJavascript(DESKTOP_VIEWPORT_JS, null) }
                }
                if (safeUrl.isNotBlank() && !isReload) {
                    val cb = callbacksProvider()
                    cb.onMainFrameCommitted(safeUrl, true)
                    cb.onNavigationStateChanged(view.canGoBack(), view.canGoForward())
                }
            }

            override fun onPageCommitVisible(view: WebView, url: String?) {
                super.onPageCommitVisible(view, url)
                if (desktopModeByWebView[view] == true && view.settings.javaScriptEnabled) {
                    runCatching { view.evaluateJavascript(DESKTOP_VIEWPORT_JS, null) }
                }
                DarkReaderManager.syncPage(view, url ?: view.url, globalPrivacySnapshot)
            }

            override fun onPageFinished(view: WebView, url: String?) {
                val safeUrl = url.orEmpty()
                val host = UrlUtils.canonicalHost(safeUrl)
                lastMainFrameOrigin.set(WebMessageOriginValidator.canonicalOrigin(safeUrl))
                lastMainFrameIsHttps.set(safeUrl.startsWith("https://", ignoreCase = true))
                if (host.isNotEmpty()) {
                    lastMainFrameHost.set(host)
                } else {
                    lastMainFrameHost.set("")
                }
                upgradedOnceUrls.clear()
                WebViewPrivacyManager.applyWebViewSettings(
                    view, profileId, isIncognito, host,
                    siteThirdPartyCookiesOverride = globalPrivacySnapshot.thirdPartyCookiesOverrideForHost(host)
                )
                applyDataSaverForHost(view, host)
                DarkReaderManager.syncPage(view, safeUrl, globalPrivacySnapshot)
                applyCosmeticFilteringCss(view, host)
                applyBlockedElementsCss(view, host, globalPrivacySnapshot.elementRules)
                if (view.settings.javaScriptEnabled && host.isNotEmpty()) {
                    if (desktopModeByWebView[view] == true) {
                        runCatching { view.evaluateJavascript(DESKTOP_VIEWPORT_JS, null) }
                    }
                    WebViewPrivacyManager.applyReferrerPolicyJs(view, host, isIncognito)
                    view.evaluateJavascript(
                        SiteSettingsManager.buildMediaSoundGuardJs(globalPrivacySnapshot.isSoundAllowedForHost(host)),
                        null
                    )
                    // Only hook password forms on HTTPS non-incognito pages.
                    if (!isIncognito && safeUrl.startsWith("https://", ignoreCase = true)) {
                        view.evaluateJavascript(PASSWORD_HOOK_SCRIPT, null)
                    }
                    val snap = globalPrivacySnapshot
                    if (snap.adBlockEnabled &&
                        snap.antiAdblockDetectionEnabled &&
                        AntiAdblockDetector.shouldInspectHost(host, snap.effectiveAdBlockDisabledHosts())
                    ) {
                        view.evaluateJavascript(AntiAdblockDetector.ANTI_ADBLOCK_DETECTOR_JS, null)
                    }
                }

                val safeTitle = view.title.orEmpty().ifBlank { UrlUtils.displayHost(safeUrl) }
                val cb = callbacksProvider()
                cb.onMainFrameCommitted(safeUrl, false)
                cb.onPageFinished(
                    safeUrl,
                    safeTitle,
                    view.canGoBack(),
                    view.canGoForward()
                )
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                // Strict rule: never bypass SSL certificate errors.
                handler?.cancel()
                val errHost = UrlUtils.canonicalHost(error?.url.orEmpty()).ifBlank { lastMainFrameHost.get() }
                val decision = WebViewPrivacyManager.engine.evaluateSslErrorAction(
                    primaryError = error?.primaryError ?: -1,
                    host = errHost.ifBlank { "this site" }
                )
                WebViewPrivacyManager.engine.recordSslErrorBlocked(
                    domain = errHost.ifBlank { "unknown" },
                    detail = decision.reason
                )
                mainHandler.post {
                    callbacksProvider().onSslErrorBlocked(decision.host, decision.reason)
                }
            }

            override fun onSafeBrowsingHit(
                view: WebView?,
                request: WebResourceRequest?,
                threatType: Int,
                callback: android.webkit.SafeBrowsingResponse?
            ) {
                val hitHost = UrlUtils.canonicalHost(request?.url?.toString().orEmpty())
                    .ifBlank { lastMainFrameHost.get() }
                WebViewPrivacyManager.engine.recordSafeBrowsingThreatBlocked(
                    domain = hitHost.ifBlank { "unknown" },
                    detail = "Safe Browsing threat"
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    runCatching { callback?.backToSafety(true) }
                }
                mainHandler.post {
                    callbacksProvider().onSslErrorBlocked(
                        hitHost.ifBlank { "this site" },
                        "Blocked unsafe page by Safe Browsing."
                    )
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                // Routine per-site load errors are intentionally not persisted to crash logs.
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?
            ) {
                // Routine per-site HTTP errors are intentionally not persisted to crash logs.
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                val crashed = runCatching { detail?.didCrash() == true }.getOrDefault(true)
                CrashDiagnosticsLogger.logError(
                    "WebView",
                    "WebView renderer process terminated (didCrash=$crashed)"
                )
                mainHandler.post {
                    callbacksProvider().onRenderProcessGone(crashed)
                }
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                callbacksProvider().onProgressChanged(newProgress / 100f)
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                if (!title.isNullOrBlank()) {
                    callbacksProvider().onTitleChanged(title)
                }
            }

            override fun onShowCustomView(view: android.view.View?, callback: CustomViewCallback?) {
                if (view == null || callback == null) {
                    super.onShowCustomView(view, callback)
                    return
                }
                val pageUrl = webView.url.orEmpty()
                val pageTitle = webView.title.orEmpty().ifBlank { UrlUtils.displayHost(pageUrl) }
                val ua = webView.settings.userAgentString.orEmpty()
                if (!webView.settings.javaScriptEnabled) {
                    callbacksProvider().onEnterWebsiteFullscreen(
                        view, callback, "", pageTitle, 0L, -1L, pageUrl, ua
                    )
                    return
                }
                webView.evaluateJavascript(ACTIVE_VIDEO_INFO_SCRIPT) { raw ->
                    var src = ""
                    var posMs = 0L
                    var durMs = -1L
                    var title = pageTitle
                    try {
                        val unwrapped = JSONTokener(raw ?: "null").nextValue() as? String
                        if (!unwrapped.isNullOrBlank()) {
                            val obj = JSONObject(unwrapped)
                            src = obj.optString("src").trim()
                            val t = obj.optDouble("currentTime", 0.0)
                            if (t.isFinite() && t > 0.0) posMs = (t * 1000.0).toLong()
                            val d = obj.optDouble("duration", -1.0)
                            if (d.isFinite() && d > 0.0) durMs = (d * 1000.0).toLong()
                            val vt = obj.optString("title").trim()
                            if (vt.isNotBlank()) title = vt
                        }
                    } catch (_: Exception) {
                        // Fall back cleanly to custom view
                    }
                    callbacksProvider().onEnterWebsiteFullscreen(
                        view, callback, src, title, posMs, durMs, pageUrl, ua
                    )
                }
            }

            override fun onHideCustomView() {
                callbacksProvider().onExitWebsiteFullscreen()
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val originHost = SiteSecurityValidator.normalizeAndValidateHost(request.origin?.toString().orEmpty())
                    .ifBlank { lastMainFrameHost.get() }
                mainHandler.post {
                    callbacksProvider().onWebPermissionRequest(originHost, request)
                }
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                if (callback == null) return
                val safeOrigin = origin.orEmpty()
                if (safeOrigin.isBlank()) {
                    callback.invoke(safeOrigin, false, false)
                    return
                }
                mainHandler.post {
                    callbacksProvider().onGeolocationPrompt(safeOrigin, callback)
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val sourceUrl = view?.url.orEmpty()
                val sourceHost = UrlUtils.canonicalHost(sourceUrl).ifBlank { lastMainFrameHost.get() }
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false

                if (!isUserGesture && !globalPrivacySnapshot.arePopupsAllowedForHost(sourceHost)) {
                    WebViewPrivacyManager.engine.recordPopupOrRedirectBlocked(
                        domain = sourceHost,
                        detail = "Popup blocked"
                    )
                    callbacksProvider().onBlockedCountTick()
                    return false
                }

                // When popup alert is disabled, attach a real child popup WebView directly via WebViewTransport
                // so window.open()/target="_blank" cookies, opener state, and redirect chains stay isolated in a child tab.
                if (!globalPrivacySnapshot.redirectPopupAlertEnabled) {
                    val childWebView = callbacksProvider().onCreatePopupChildWebView(sourceUrl, isDialog, isUserGesture)
                    val isUnnavigated = childWebView != null &&
                        childWebView.url == null &&
                        childWebView.originalUrl == null &&
                        runCatching { childWebView.copyBackForwardList().size == 0 }.getOrDefault(false)
                    if (isUnnavigated && childWebView != null) {
                        transport.webView = childWebView
                        resultMsg.sendToTarget()
                        return true
                    }
                }

                // Otherwise stage the initial target URL cleanly without ever hijacking or overwriting the opener WebView.
                val tempWebView = WebView(appContext).apply {
                    settings.javaScriptEnabled = false
                    webViewClient = object : WebViewClient() {
                        private val handled = AtomicBoolean(false)

                        private fun handleTarget(targetUrl: String) {
                            val cleanTarget = targetUrl.trim()
                            if (cleanTarget.isBlank() || cleanTarget.startsWith("about:", ignoreCase = true)) return
                            if (!handled.compareAndSet(false, true)) return
                            mainHandler.post {
                                runCatching { destroy() }
                                val targetUri = runCatching { android.net.Uri.parse(cleanTarget) }.getOrNull() ?: return@post
                                val scheme = targetUri.scheme?.lowercase().orEmpty()
                                if (scheme != "http" && scheme != "https") return@post

                                val targetHost = UrlUtils.canonicalHost(cleanTarget)
                                val popunderCheck = AdBlocker.shouldBlockNavigationRedirect(
                                    uri = targetUri,
                                    pageHost = sourceHost,
                                    isRedirect = true
                                )
                                val isKnownPopunder = targetHost.isNotEmpty() && isKnownAdRedirectHost(targetHost)
                                if (globalPrivacySnapshot.adBlockEnabled && (popunderCheck.blocked || isKnownPopunder)) {
                                    WebViewPrivacyManager.engine.recordPopupOrRedirectBlocked(
                                        domain = targetHost.ifBlank { sourceHost },
                                        detail = "Pop-under redirect blocked"
                                    )
                                    callbacksProvider().onBlockedCountTick()
                                    return@post
                                }

                                val sameSite = sourceHost.isNotEmpty() &&
                                    (targetHost == sourceHost || targetHost.endsWith(".$sourceHost") || sourceHost.endsWith(".$targetHost"))
                                if (globalPrivacySnapshot.redirectPopupAlertEnabled && (!sameSite || isDialog)) {
                                    callbacksProvider().onNewWindowRedirectRequest(sourceUrl, cleanTarget, isUserGesture)
                                } else {
                                    // Always open in a tracked POPUP_WINDOW child tab rather than overwriting the parent WebView!
                                    callbacksProvider().onOpenPopupTab(sourceUrl, cleanTarget, isUserGesture)
                                }
                            }
                        }

                        override fun shouldOverrideUrlLoading(v: WebView?, request: WebResourceRequest?): Boolean {
                            val url = request?.url?.toString().orEmpty()
                            if (url.startsWith("about:", ignoreCase = true)) return false
                            handleTarget(url)
                            return true
                        }

                        override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                            handleTarget(url.orEmpty())
                        }
                    }
                }
                transport.webView = tempWebView
                resultMsg.sendToTarget()
                mainHandler.postDelayed({ runCatching { tempWebView.destroy() } }, 4000L)
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                callbacksProvider().onCloseWindowRequested()
            }
        }

        return webView
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun applyJsForHost(webView: WebView, host: String) {
        val enabled = globalPrivacySnapshot.isJsEnabledForHost(host)
        if (webView.settings.javaScriptEnabled != enabled) {
            webView.settings.javaScriptEnabled = enabled
        }
        val popupsAllowed = globalPrivacySnapshot.arePopupsAllowedForHost(host)
        if (webView.settings.javaScriptCanOpenWindowsAutomatically != popupsAllowed) {
            webView.settings.javaScriptCanOpenWindowsAutomatically = popupsAllowed
        }
    }

    fun applyDataSaverForHost(webView: WebView, host: String) {
        val blockImages = globalPrivacySnapshot.shouldBlockImagesForHost(host)
        val blockVideo = globalPrivacySnapshot.shouldBlockVideoForHost(host)
        val disableAutoplay = globalPrivacySnapshot.shouldDisableAutoplayForHost(host)

        if (webView.settings.loadsImagesAutomatically == blockImages) {
            webView.settings.loadsImagesAutomatically = !blockImages
        }
        if (webView.settings.blockNetworkImage != blockImages) {
            webView.settings.blockNetworkImage = blockImages
        }
        if (webView.settings.mediaPlaybackRequiresUserGesture != disableAutoplay) {
            webView.settings.mediaPlaybackRequiresUserGesture = disableAutoplay
        }
        if (webView.settings.javaScriptEnabled) {
            val js = """
                (function() {
                  var vidStyleId = '__breeze_block_video__';
                  var oldVidStyle = document.getElementById(vidStyleId);
                  if ($blockVideo) {
                    if (!oldVidStyle) {
                      oldVidStyle = document.createElement('style');
                      oldVidStyle.id = vidStyleId;
                      oldVidStyle.textContent = 'video, source[type^="video"] { display: none !important; visibility: hidden !important; }';
                      (document.head || document.documentElement).appendChild(oldVidStyle);
                    }
                    document.querySelectorAll('video').forEach(function(v) {
                      try { v.pause(); v.removeAttribute('src'); v.load(); } catch(e) {}
                    });
                  } else if (oldVidStyle) {
                    oldVidStyle.remove();
                  }

                  if ($disableAutoplay) {
                    document.querySelectorAll('video, audio').forEach(function(m) {
                      try {
                        m.autoplay = false;
                        m.removeAttribute('autoplay');
                        if (!m.paused) m.pause();
                      } catch(e) {}
                    });
                    if (!window.__breezeAutoplayGuard) {
                      window.__breezeAutoplayGuard = true;
                      document.addEventListener('play', function(ev) {
                        if (window.__breezeDisableAutoplay && ev.target && !ev.isTrusted) {
                          try { ev.target.pause(); } catch(e) {}
                        }
                      }, true);
                    }
                  }
                  window.__breezeDisableAutoplay = $disableAutoplay;
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }
    }

    fun exportCookiesJson(
        hosts: Set<String>,
        profileId: String = BrowserProfile.PERSONAL.id
    ): JSONObject {
        val obj = JSONObject()
        val cm = ProfileWebViewManager.isolatedCookieManagerOrNull(profileId) ?: return obj
        hosts.filter { it.isNotBlank() }.take(80).forEach { host ->
            val url = if (host.startsWith("http")) host else "https://$host"
            val cookie = try { cm.getCookie(url) } catch (_: Exception) { null }
            if (!cookie.isNullOrBlank()) obj.put(url, cookie)
        }
        return obj
    }

    fun importCookiesJson(
        cookiesObj: JSONObject,
        profileId: String = BrowserProfile.PERSONAL.id
    ) {
        val cm = ProfileWebViewManager.isolatedCookieManagerOrNull(profileId) ?: return
        val keys = cookiesObj.keys()
        while (keys.hasNext()) {
            val url = keys.next()
            val rawCookies = cookiesObj.optString(url)
            if (rawCookies.isBlank()) continue
            rawCookies.split(';').forEach { part ->
                val trimmed = part.trim()
                if (trimmed.isNotEmpty()) {
                    try { cm.setCookie(url, trimmed) } catch (_: Exception) {}
                }
            }
        }
        try { cm.flush() } catch (_: Exception) {}
    }

    fun exportLocalStorageForWebViews(
        webViews: List<WebView>,
        onComplete: (JSONObject) -> Unit
    ) {
        val active = webViews.filter { !it.url.isNullOrBlank() && it.settings.javaScriptEnabled }
        if (active.isEmpty()) {
            onComplete(JSONObject())
            return
        }
        val result = JSONObject()
        var remaining = active.size
        active.forEach { wv ->
            val url = wv.url.orEmpty()
            val host = UrlUtils.canonicalHost(url)
            if (host.isBlank()) {
                remaining--
                if (remaining == 0) onComplete(result)
                return@forEach
            }
            wv.evaluateJavascript(
                "(function(){try{var o={};for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);o[k]=localStorage.getItem(k);}return JSON.stringify(o);}catch(e){return '{}';}})();"
            ) { raw ->
                try {
                    val unwrapped = JSONTokener(raw ?: "{}").nextValue() as? String ?: "{}"
                    val parsed = JSONObject(unwrapped)
                    if (parsed.length() > 0) result.put(host, parsed)
                } catch (_: Exception) {}
                remaining--
                if (remaining == 0) onComplete(result)
            }
        }
    }

    fun applyLocalStorageToWebViews(storageObj: JSONObject, webViews: List<WebView>) {
        webViews.forEach { wv ->
            val host = UrlUtils.canonicalHost(wv.url.orEmpty())
            val siteData = storageObj.optJSONObject(host) ?: return@forEach
            if (!wv.settings.javaScriptEnabled) return@forEach
            val quoted = JSONObject.quote(siteData.toString())
            wv.evaluateJavascript(
                "(function(){try{var d=JSON.parse($quoted);Object.keys(d).forEach(function(k){localStorage.setItem(k,d[k]);});}catch(e){}})();",
                null
            )
        }
    }

    fun applyForceDark(webView: WebView, enabled: Boolean) {
        val snapshot = if (globalPrivacySnapshot.forceDarkWeb == enabled) {
            globalPrivacySnapshot
        } else {
            globalPrivacySnapshot.copy(forceDarkWeb = enabled)
        }
        DarkReaderManager.syncWebView(webView, snapshot)
    }

    fun applySmartTheme(
        webView: WebView,
        isDarkTheme: Boolean,
        forceDarkWeb: Boolean,
        surfaceColorInt: Int
    ) {
        appIsDarkTheme = isDarkTheme
        runCatching { webView.setBackgroundColor(surfaceColorInt) }
        applyForceDark(webView, forceDarkWeb)
    }

    fun buildHistorySnapshot(
        webView: WebView?,
        tracker: TabRedirectTracker? = null
    ): BackHistorySnapshot {
        val list = runCatching { webView?.copyBackForwardList() }.getOrNull()
            ?: return BackHistorySnapshot(currentIndex = -1, entries = emptyList())
        val size = list.size
        if (size <= 0) return BackHistorySnapshot(currentIndex = -1, entries = emptyList())
        val entries = buildList(size) {
            for (i in 0 until size) {
                val u = list.getItemAtIndex(i)?.url.orEmpty()
                val h = canonicalNavigationHost(u)
                val marked = tracker?.isUrlMarkedRedirectHop(u) == true || isKnownAdRedirectHost(h)
                add(TabHistoryEntry(url = u, host = h, isRedirectHop = marked))
            }
        }
        return BackHistorySnapshot(
            currentIndex = list.currentIndex.coerceIn(0, entries.lastIndex),
            entries = entries
        )
    }

    /**
     * Navigates back while skipping over ad-redirect / popunder history hops so pressing Back
     * reliably escapes ad-redirect traps and returns to the real originating page.
     */
    fun skipAdRedirectBack(
        webView: WebView,
        tracker: TabRedirectTracker? = null
    ): Boolean {
        val snapshot = buildHistorySnapshot(webView, tracker)
        val currentIdx = snapshot.currentIndex
        if (currentIdx <= 0) return false
        var targetIdx = currentIdx - 1
        while (targetIdx >= 0) {
            val entry = snapshot.entries[targetIdx]
            if (!entry.isRedirectHop && !isKnownAdRedirectHost(entry.host)) break
            targetIdx--
        }
        if (targetIdx < 0) return false
        val stepsBack = (currentIdx - targetIdx).coerceAtLeast(1)
        val skippedUrls = snapshot.entries.subList(targetIdx + 1, currentIdx + 1).map { it.url }
        tracker?.onNavigatedBackTo(snapshot.entries[targetIdx].url, System.currentTimeMillis())
        tracker?.recordSuppressedBounceTargets(skippedUrls, System.currentTimeMillis())
        return if (stepsBack == 1 && webView.canGoBack()) {
            webView.goBack()
            true
        } else if (webView.canGoBackOrForward(-stepsBack)) {
            webView.goBackOrForward(-stepsBack)
            true
        } else if (webView.canGoBack()) {
            webView.goBack()
            true
        } else {
            false
        }
    }

    fun executeGoBackSteps(
        webView: WebView,
        steps: Int,
        targetUrl: String,
        skippedRedirectUrls: List<String>,
        tracker: TabRedirectTracker?
    ): Boolean {
        val safeSteps = steps.coerceAtLeast(1)
        val now = System.currentTimeMillis()
        tracker?.onNavigatedBackTo(targetUrl, now)
        if (skippedRedirectUrls.isNotEmpty()) {
            tracker?.recordSuppressedBounceTargets(skippedRedirectUrls, now)
        }
        return when {
            safeSteps == 1 && webView.canGoBack() -> {
                webView.goBack()
                true
            }
            webView.canGoBackOrForward(-safeSteps) -> {
                webView.goBackOrForward(-safeSteps)
                true
            }
            webView.canGoBack() -> {
                webView.goBack()
                true
            }
            else -> false
        }
    }

    fun applyCosmeticFilteringCss(
        webView: WebView,
        host: String
    ) {
        if (!webView.settings.javaScriptEnabled || host.isBlank()) return
        val cssText = AdBlocker.cosmeticCssForHost(host)
        val quoted = JSONObject.quote(cssText)
        val js = """
            (function() {
              var id = '__breeze_cosmetic_rules__';
              var old = document.getElementById(id);
              if (!$quoted) { if (old) old.remove(); return; }
              if (!old) {
                old = document.createElement('style');
                old.id = id;
                (document.head || document.documentElement).appendChild(old);
              }
              old.textContent = $quoted;
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    fun applyBlockedElementsCss(
        webView: WebView,
        host: String,
        rules: List<BlockedElementRule>
    ) {
        if (!webView.settings.javaScriptEnabled || host.isBlank()) return
        val hostKey = host.lowercase().removePrefix("www.")
        val selectors = rules
            .filter { it.host.lowercase().removePrefix("www.") == hostKey }
            .map { it.cssSelector }
            .filter { it.isNotBlank() }

        val cssText = if (selectors.isEmpty()) "" else "${selectors.joinToString(", ")} { display: none !important; }"
        val quoted = JSONObject.quote(cssText)
        val js = """
            (function() {
              var id = '__breeze_elem_rules__';
              var old = document.getElementById(id);
              if (!$quoted) { if (old) old.remove(); return; }
              if (!old) {
                old = document.createElement('style');
                old.id = id;
                (document.head || document.documentElement).appendChild(old);
              }
              old.textContent = $quoted;
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    fun startElementPicker(webView: WebView) {
        webView.evaluateJavascript(ELEMENT_PICKER_INIT_SCRIPT, null)
    }

    fun selectElementAtNormalized(webView: WebView, normX: Float, normY: Float) {
        webView.evaluateJavascript(
            "window.__breezePicker && window.__breezePicker.selectAt($normX, $normY);",
            null
        )
    }

    fun setPickerDepth(webView: WebView, depth: Int) {
        webView.evaluateJavascript(
            "window.__breezePicker && window.__breezePicker.setDepth($depth);",
            null
        )
    }

    fun setPickerPreview(webView: WebView, hidden: Boolean) {
        webView.evaluateJavascript(
            "window.__breezePicker && window.__breezePicker.setPreview($hidden);",
            null
        )
    }

    fun pickerUndo(webView: WebView) {
        webView.evaluateJavascript(
            "window.__breezePicker && window.__breezePicker.undo();",
            null
        )
    }

    fun pickerRedo(webView: WebView) {
        webView.evaluateJavascript(
            "window.__breezePicker && window.__breezePicker.redo();",
            null
        )
    }

    fun stopElementPicker(webView: WebView) {
        webView.evaluateJavascript(
            "window.__breezePicker && window.__breezePicker.cleanup();",
            null
        )
    }

    fun scrollPage(webView: WebView, direction: Int) {
        val dir = if (direction < 0) -1 else 1
        if (webView.settings.javaScriptEnabled) {
            webView.evaluateJavascript(
                "window.scrollBy({ top: Math.round((window.innerHeight || 600) * 0.65 * $dir), behavior: 'smooth' });",
                null
            )
        } else {
            val delta = ((webView.height.coerceAtLeast(400)) * 0.65f * dir).toInt()
            webView.scrollBy(0, delta)
        }
    }

    fun applyDesktopMode(webView: WebView, desktopMode: Boolean, reload: Boolean = true) {
        val defaultUa = mobileUserAgentByWebView[webView] ?: (webView.tag as? String) ?: return
        val targetUa = if (desktopMode) buildDesktopUserAgent(defaultUa) else defaultUa
        syncDesktopModeInternal(webView, desktopMode, targetUa, reload)
    }

    fun applyUserAgent(
        webView: WebView,
        mode: UserAgentMode,
        customUserAgent: String,
        reload: Boolean = true
    ) {
        val defaultUa = mobileUserAgentByWebView[webView] ?: (webView.tag as? String) ?: return
        val isDesktop = mode == UserAgentMode.DESKTOP
        val targetUa = when (mode) {
            UserAgentMode.MOBILE -> defaultUa
            UserAgentMode.DESKTOP -> buildDesktopUserAgent(defaultUa)
            UserAgentMode.CUSTOM -> customUserAgent.trim().ifBlank { defaultUa }
        }
        syncDesktopModeInternal(webView, isDesktop, targetUa, reload)
    }

    fun applyTextZoom(webView: WebView, percent: Int) {
        val clamped = percent.coerceIn(50, 200)
        if (webView.settings.textZoom != clamped) {
            webView.settings.textZoom = clamped
        }
    }

    fun loadSavedArchive(webView: WebView, context: Context, filePath: String): Boolean {
        return try {
            val file = File(filePath)
            val ext = file.extension.lowercase()
            val allowedExt = ext == "mht" || ext == "mhtml"
            if (!allowedExt || !file.isFile || !isPathInsideDir(file, savedPagesDir(context))) {
                false
            } else {
                webView.settings.allowContentAccess = false
                webView.settings.allowFileAccess = true
                webView.loadUrl("file://${file.canonicalPath}")
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun savePageOffline(
        webView: WebView,
        context: Context,
        title: String,
        onSaved: (filePath: String?, sizeBytes: Long) -> Unit
    ) {
        val sanitized = title
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(40)
            .ifBlank { "page" }
        val target = File(savedPagesDir(context), "${sanitized}_${System.currentTimeMillis()}.mht")
        webView.saveWebArchive(target.absolutePath, false) { savedPath ->
            if (!savedPath.isNullOrBlank()) {
                val f = File(savedPath)
                onSaved(savedPath, if (f.exists()) f.length() else 0L)
            } else {
                onSaved(null, 0L)
            }
        }
    }

    fun extractReaderArticle(
        webView: WebView,
        url: String,
        onResult: (ReaderArticle?) -> Unit
    ) {
        webView.evaluateJavascript(READER_EXTRACT_SCRIPT) { raw ->
            if (raw.isNullOrBlank() || raw == "null") {
                onResult(null)
                return@evaluateJavascript
            }
            val article = try {
                val unwrapped = JSONTokener(raw).nextValue() as? String ?: return@evaluateJavascript onResult(null)
                val obj = JSONObject(unwrapped)
                val parasJson = obj.optJSONArray("paragraphs") ?: JSONArray()
                val paras = buildList(parasJson.length()) {
                    for (i in 0 until parasJson.length()) {
                        val line = parasJson.optString(i).trim()
                        if (line.isNotEmpty()) add(line)
                    }
                }
                if (paras.isEmpty()) null else ReaderArticle(
                    title = obj.optString("title").ifBlank { UrlUtils.displayHost(url) },
                    byline = obj.optString("byline"),
                    host = UrlUtils.displayHost(url),
                    paragraphs = paras
                )
            } catch (_: Exception) {
                null
            }
            onResult(article)
        }
    }

    fun scanMedia(webView: WebView, onResult: (List<MediaItem>) -> Unit) {
        if (!webView.settings.javaScriptEnabled) {
            onResult(emptyList())
            return
        }
        webView.evaluateJavascript(MEDIA_SCAN_SCRIPT) { raw ->
            if (raw.isNullOrBlank() || raw == "null") {
                onResult(emptyList())
                return@evaluateJavascript
            }
            val parsed = try {
                val unwrapped = JSONTokener(raw).nextValue() as? String ?: "[]"
                val array = JSONArray(unwrapped)
                buildList(array.length()) {
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        val url = obj.optString("url")
                        val rawLabel = obj.optString("label")
                        val kind = obj.optString("kind")
                        val built = MultiPartDownloader.buildMediaItem(
                            url = url,
                            label = rawLabel.ifBlank {
                                MultiPartDownloader.guessFileName(
                                    url = url,
                                    contentDisposition = null,
                                    mimeType = if (kind == "image") "image/jpeg" else ""
                                )
                            },
                            sizeBytes = 0L,
                            kindHint = kind
                        )
                        if (built != null) add(built)
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
            onResult(parsed)
        }
    }

    fun destroySafely(webView: WebView) {
        try {
            webView.stopLoading()
            webView.onPause()
            webView.removeJavascriptInterface("PickerJsBridge")
            webView.removeJavascriptInterface("BreezePasswordBridge")
            webView.removeJavascriptInterface("BreezeAdBlockBridge")
            if (runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) }.getOrDefault(false)) {
                runCatching { WebViewCompat.removeWebMessageListener(webView, "PickerJsBridge") }
                runCatching { WebViewCompat.removeWebMessageListener(webView, "BreezePasswordBridge") }
                runCatching { WebViewCompat.removeWebMessageListener(webView, "BreezeAdBlockBridge") }
            }
            webView.setDownloadListener(null)
            webView.setOnTouchListener(null)
            webView.setOnLongClickListener(null)
            webView.setOnScrollChangeListener(null)
            webView.setFindListener(null)
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.removeAllViews()
            detachDesktopViewportScript(webView)
            desktopModeByWebView.remove(webView)
            mobileUserAgentByWebView.remove(webView)
            mobileMetadataByWebView.remove(webView)
            DarkReaderManager.detach(webView)
            WebViewPrivacyManager.detachReferrerPolicyScript(webView)
            ServiceWorkerRequestRegistry.unregister(webView)
            webView.destroy()
        } catch (_: Exception) {
            // Best-effort teardown when WebView was already destroyed.
        }
    }

    fun clearBrowsingData(
        context: Context,
        webView: WebView?,
        clearCache: Boolean,
        clearHistory: Boolean,
        clearCookies: Boolean,
        clearStorage: Boolean,
        profileId: String = BrowserProfile.PERSONAL.id,
        isIncognito: Boolean = false
    ) {
        if (clearCache) {
            webView?.clearCache(true)
            // Only clear non-essential web favicon cache on normal default-profile wipes;
            // never wipe the whole cacheDir (updates, sound effects, subtitles, other profiles).
            if (!isIncognito && ProfileWebViewManager.isDefaultProfile(profileId, isIncognito)) {
                runCatching { File(context.cacheDir, "favicons").deleteRecursively() }
            }
        }
        if (clearHistory) {
            webView?.clearHistory()
        }
        if (clearCookies) {
            ProfileWebViewManager.isolatedCookieManagerOrNull(profileId, isIncognito)?.let { cm ->
                cm.removeAllCookies(null)
                cm.flush()
            }
        }
        if (clearStorage) {
            webView?.clearFormData()
            ProfileWebViewManager.isolatedWebStorageOrNull(profileId, isIncognito)?.deleteAllData()
        }
    }

    class BreezeAdBlockBridge(
        private val activeMainFrameHost: AtomicReference<String>,
        private val onAntiAdblock: (host: String, signal: String) -> Unit
    ) {
        private val mainHandler = Handler(Looper.getMainLooper())

        @JavascriptInterface
        fun onAntiAdblockDetected(host: String?, phrase: String?) {
            // Never trust a JS-supplied hostname as origin proof; always attribute to the native main-frame host.
            val expected = DomainMatcher.canonicalHost(activeMainFrameHost.get())
            val sig = phrase.orEmpty().trim().take(120)
            if (expected.isNotEmpty() && sig.isNotEmpty()) {
                mainHandler.post { onAntiAdblock(expected, sig) }
            }
        }
    }

    class PasswordJsBridge(
        private val activeMainFrameHost: AtomicReference<String>,
        private val activeMainFrameOrigin: AtomicReference<String> = AtomicReference(""),
        private val activeMainFrameIsHttps: AtomicBoolean,
        private val onSubmit: (host: String, username: String, password: String) -> Unit,
        private val onFocus: (host: String, leftRatio: Float, topRatio: Float, rightRatio: Float, bottomRatio: Float) -> Unit,
        private val onRectUpdate: (host: String, leftRatio: Float, topRatio: Float, rightRatio: Float, bottomRatio: Float) -> Unit = { _, _, _, _, _ -> },
        private val onFocusLost: (host: String) -> Unit = {},
        private val onEditedAfterFill: (host: String, leftRatio: Float, topRatio: Float, rightRatio: Float, bottomRatio: Float) -> Unit = { _, _, _, _, _ -> }
    ) {
        private val mainHandler = Handler(Looper.getMainLooper())

        private fun validMainFrameHost(@Suppress("UNUSED_PARAMETER") host: String?): String? {
            if (!activeMainFrameIsHttps.get()) return null
            val origin = activeMainFrameOrigin.get()
            if (origin.isNotEmpty()) {
                val parsed = WebMessageOriginValidator.parseOrigin(origin) ?: return null
                if (parsed.scheme != "https") return null
                val baseHost = SiteSecurityValidator.normalizeAndValidateHost(parsed.rawHost)
                if (baseHost.isEmpty()) return null
                return if (parsed.port != 443) "$baseHost:${parsed.port}" else baseHost
            }
            val expected = SiteSecurityValidator.normalizeAndValidateHost(activeMainFrameHost.get())
            return expected.ifEmpty { null }
        }

        private fun clampRatio(value: Float): Float =
            if (value.isFinite()) value.coerceIn(0f, 1f) else 0f

        @JavascriptInterface
        fun onCredentialsSubmitted(host: String?, username: String?, password: String?) {
            val h = validMainFrameHost(host) ?: return
            val u = username.orEmpty().trim().take(256)
            val p = password.orEmpty().take(512)
            // Only accept submissions from the active HTTPS main-frame origin.
            if (u.isNotEmpty() && p.isNotEmpty()) {
                mainHandler.post { onSubmit(h, u, p) }
            }
        }

        @JavascriptInterface
        fun onPasswordFocused(host: String?) {
            val h = validMainFrameHost(host) ?: return
            mainHandler.post { onFocus(h, 0.08f, 0.28f, 0.92f, 0.36f) }
        }

        @JavascriptInterface
        fun onPasswordFocusedRect(
            host: String?,
            leftRatio: Float,
            topRatio: Float,
            rightRatio: Float,
            bottomRatio: Float
        ) {
            val h = validMainFrameHost(host) ?: return
            val l = clampRatio(leftRatio)
            val t = clampRatio(topRatio)
            val r = clampRatio(rightRatio).coerceAtLeast(l)
            val b = clampRatio(bottomRatio).coerceAtLeast(t)
            mainHandler.post { onFocus(h, l, t, r, b) }
        }

        @JavascriptInterface
        fun onPasswordRectUpdated(
            host: String?,
            leftRatio: Float,
            topRatio: Float,
            rightRatio: Float,
            bottomRatio: Float
        ) {
            val h = validMainFrameHost(host) ?: return
            val l = clampRatio(leftRatio)
            val t = clampRatio(topRatio)
            val r = clampRatio(rightRatio).coerceAtLeast(l)
            val b = clampRatio(bottomRatio).coerceAtLeast(t)
            mainHandler.post { onRectUpdate(h, l, t, r, b) }
        }

        @JavascriptInterface
        fun onPasswordFocusLost(host: String?) {
            val h = validMainFrameHost(host) ?: return
            mainHandler.post { onFocusLost(h) }
        }

        @JavascriptInterface
        fun onCredentialEditedAfterFill(
            host: String?,
            leftRatio: Float,
            topRatio: Float,
            rightRatio: Float,
            bottomRatio: Float
        ) {
            val h = validMainFrameHost(host) ?: return
            val l = clampRatio(leftRatio)
            val t = clampRatio(topRatio)
            val r = clampRatio(rightRatio).coerceAtLeast(l)
            val b = clampRatio(bottomRatio).coerceAtLeast(t)
            mainHandler.post { onEditedAfterFill(h, l, t, r, b) }
        }
    }

    fun fillCredentials(webView: WebView, username: String, password: String) {
        if (!webView.settings.javaScriptEnabled) return
        val qUser = JSONObject.quote(username)
        val qPass = JSONObject.quote(password)
        val js = """
            (function() {
              try {
                window.__breezeFilling = true;
                window.__breezeWasAutofilled = true;
                window.__breezeFilledUser = $qUser;
                window.__breezeFilledPass = $qPass;
                function isVisible(el) {
                  if (!el || el.disabled || el.readOnly) return false;
                  var r = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                  return !!r && r.width > 0 && r.height > 0;
                }
                function setVal(el, val) {
                  if (!el) return;
                  var proto = window.HTMLInputElement && window.HTMLInputElement.prototype;
                  var setter = proto ? Object.getOwnPropertyDescriptor(proto, 'value')?.set : null;
                  if (setter) setter.call(el, val); else el.value = val;
                  el.dataset.breezeAutofilled = '1';
                  el.dispatchEvent(new Event('input', { bubbles: true }));
                  el.dispatchEvent(new Event('change', { bubbles: true }));
                }
                var pwCandidates = document.querySelectorAll('input[type="password"], input[data-breeze-pw="1"], input[autocomplete*="password" i]');
                var pw = null;
                for (var p = 0; p < pwCandidates.length; p++) {
                  if (isVisible(pwCandidates[p])) { pw = pwCandidates[p]; break; }
                }
                if (!pw && pwCandidates.length > 0) pw = pwCandidates[0];
                if (pw) {
                  pw.dataset.breezePw = '1';
                  setVal(pw, $qPass);
                }
                var form = (pw && pw.form) || (document.activeElement && document.activeElement.form) || document;
                var activeEl = document.activeElement;
                var filledUser = false;
                if (activeEl && activeEl.tagName === 'INPUT') {
                  var at = (activeEl.type || '').toLowerCase();
                  if (at === 'email' || at === 'text' || at === 'tel') {
                    setVal(activeEl, $qUser);
                    filledUser = true;
                  }
                }
                if (!filledUser) {
                  var userInputs = form.querySelectorAll('input[type="email"], input[autocomplete="username"], input[name*="user" i], input[name*="email" i], input[id*="user" i], input[id*="email" i], input[type="text"]');
                  for (var i = 0; i < userInputs.length; i++) {
                    var inp = userInputs[i];
                    if (inp !== pw && isVisible(inp)) {
                      setVal(inp, $qUser);
                      filledUser = true;
                      break;
                    }
                  }
                }
              } catch(e) {
              } finally {
                setTimeout(function() { window.__breezeFilling = false; }, 140);
              }
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    fun pauseActiveVideos(webView: WebView) {
        if (!webView.settings.javaScriptEnabled) return
        webView.evaluateJavascript(
            "(function(){document.querySelectorAll('video').forEach(function(v){try{v.pause();}catch(e){}});})();",
            null
        )
    }

    private const val ACTIVE_VIDEO_INFO_SCRIPT = """
        (function() {
          try {
            var vids = Array.prototype.slice.call(document.querySelectorAll('video'));
            var best = null;
            for (var i = 0; i < vids.length; i++) {
              var v = vids[i];
              if (!v.paused || (v.currentTime && v.currentTime > 0)) { best = v; break; }
            }
            if (!best && vids.length > 0) best = vids[0];
            if (!best) return JSON.stringify({ src: '', currentTime: 0, duration: -1, title: document.title || '' });
            var src = best.currentSrc || best.src || '';
            if (!src) {
              var s = best.querySelector('source[src]');
              if (s) src = s.src || '';
            }
            if (src && src.indexOf('blob:') === 0) src = '';
            return JSON.stringify({
              src: src,
              currentTime: isFinite(best.currentTime) ? best.currentTime : 0,
              duration: isFinite(best.duration) ? best.duration : -1,
              title: document.title || ''
            });
          } catch(e) {
            return JSON.stringify({ src: '', currentTime: 0, duration: -1, title: '' });
          }
        })();
    """

    private const val PASSWORD_HOOK_SCRIPT = """
        (function() {
          if (window.__breezePwHooked) return;
          window.__breezePwHooked = true;
          var editTimer = null;
          var focusOutTimer = null;
          var lastRectTimer = null;

          function isCredentialInput(el) {
            if (!el || el.tagName !== 'INPUT') return false;
            var t = (el.type || '').toLowerCase();
            if (t === 'hidden' || t === 'submit' || t === 'button' || t === 'checkbox' || t === 'radio') return false;
            var ac = (el.autocomplete || '').toLowerCase();
            if (t === 'password' || el.dataset.breezePw === '1' || t === 'email') return true;
            if (ac.indexOf('username') >= 0 || ac.indexOf('password') >= 0) return true;
            if (t === 'text' || t === 'tel') {
              var meta = ((el.name || '') + ' ' + (el.id || '') + ' ' + (el.placeholder || '')).toLowerCase();
              var form = el.form || document;
              if (form.querySelector('input[type="password"], input[data-breeze-pw="1"]')) {
                if (/user|email|login|account|phone|id/.test(meta) || el.dataset.breezeAutofilled === '1') return true;
              }
            }
            return false;
          }

          function normalizedRect(el) {
            var vw = Math.max(window.innerWidth || document.documentElement.clientWidth || 1, 1);
            var vh = Math.max((window.visualViewport && window.visualViewport.height) || window.innerHeight || document.documentElement.clientHeight || 1, 1);
            var r = el.getBoundingClientRect();
            return [
              Math.max(0, Math.min(1, r.left / vw)),
              Math.max(0, Math.min(1, r.top / vh)),
              Math.max(0, Math.min(1, r.right / vw)),
              Math.max(0, Math.min(1, r.bottom / vh))
            ];
          }

          function findPasswordInput(root) {
            var list = root.querySelectorAll('input[type="password"], input[data-breeze-pw="1"], input[autocomplete*="password" i]');
            for (var i = 0; i < list.length; i++) {
              if (list[i].value && list[i].value.length > 0) return list[i];
            }
            return list.length > 0 ? list[0] : null;
          }

          function findUser(root) {
            var sel = 'input[type="email"], input[autocomplete="username"], input[name*="email" i], input[name*="user" i], input[id*="email" i], input[id*="user" i], input[type="text"]';
            var list = root.querySelectorAll(sel);
            for (var i = 0; i < list.length; i++) {
              if (list[i].type === 'password' || list[i].dataset.breezePw === '1') continue;
              if (list[i].value && list[i].value.trim().length > 0) return list[i].value.trim();
            }
            return '';
          }

          function capture(root) {
            try {
              var pw = findPasswordInput(root);
              if (!pw || !pw.value) return;
              pw.dataset.breezePw = '1';
              var user = findUser(root) || findUser(document);
              if (!user) return;
              var now = Date.now();
              var key = location.hostname + '|' + user + '|' + pw.value;
              if (window.__breezeLastSubmitKey === key && (now - (window.__breezeLastSubmitMs || 0)) < 1600) {
                return;
              }
              window.__breezeLastSubmitKey = key;
              window.__breezeLastSubmitMs = now;
              if (window.BreezePasswordBridge) {
                if (window.BreezePasswordBridge.postMessage) {
                  window.BreezePasswordBridge.postMessage(JSON.stringify({ action: 'submit', u: user, p: pw.value }));
                } else if (window.BreezePasswordBridge.onCredentialsSubmitted) {
                  window.BreezePasswordBridge.onCredentialsSubmitted('', user, pw.value);
                }
              }
            } catch(e) {}
          }

          function isLikelySubmitButton(btn) {
            if (!btn) return false;
            var t = (btn.getAttribute('type') || '').toLowerCase();
            if (t === 'button' || t === 'reset') return false;
            if (t === 'submit') return true;
            var meta = (
              (btn.getAttribute('aria-label') || '') + ' ' +
              (btn.getAttribute('title') || '') + ' ' +
              (btn.className || '') + ' ' +
              (btn.id || '') + ' ' +
              (btn.innerText || '')
            ).toLowerCase();
            if (/\b(show|hide|reveal|toggle|eye|visibility|clear|cancel|close|forgot|help)\b/.test(meta)) {
              return false;
            }
            return true;
          }

          document.addEventListener('submit', function(ev) {
            if (ev.target) capture(ev.target);
          }, true);

          document.addEventListener('focusin', function(ev) {
            var el = ev.target;
            if (!isCredentialInput(el)) return;
            if (focusOutTimer) { clearTimeout(focusOutTimer); focusOutTimer = null; }
            if ((el.type || '').toLowerCase() === 'password') el.dataset.breezePw = '1';
            if (window.BreezePasswordBridge) {
              var rc = normalizedRect(el);
              if (window.BreezePasswordBridge.postMessage) {
                window.BreezePasswordBridge.postMessage(JSON.stringify({ action: 'focus', l: rc[0], t: rc[1], r: rc[2], b: rc[3] }));
              } else if (window.BreezePasswordBridge.onPasswordFocusedRect) {
                window.BreezePasswordBridge.onPasswordFocusedRect('', rc[0], rc[1], rc[2], rc[3]);
              } else if (window.BreezePasswordBridge.onPasswordFocused) {
                window.BreezePasswordBridge.onPasswordFocused('');
              }
            }
          }, true);

          document.addEventListener('focusout', function(ev) {
            if (!isCredentialInput(ev.target)) return;
            if (focusOutTimer) clearTimeout(focusOutTimer);
            focusOutTimer = setTimeout(function() {
              var active = document.activeElement;
              if (!isCredentialInput(active) && window.BreezePasswordBridge) {
                if (window.BreezePasswordBridge.postMessage) {
                  window.BreezePasswordBridge.postMessage(JSON.stringify({ action: 'blur' }));
                } else if (window.BreezePasswordBridge.onPasswordFocusLost) {
                  window.BreezePasswordBridge.onPasswordFocusLost('');
                }
              }
            }, 140);
          }, true);

          document.addEventListener('input', function(ev) {
            var el = ev.target;
            if (window.__breezeFilling || !isCredentialInput(el)) return;
            if ((el.type || '').toLowerCase() === 'password') el.dataset.breezePw = '1';
            if (window.BreezePasswordBridge) {
              var rcNow = normalizedRect(el);
              if (window.BreezePasswordBridge.postMessage) {
                window.BreezePasswordBridge.postMessage(JSON.stringify({ action: 'rect', l: rcNow[0], t: rcNow[1], r: rcNow[2], b: rcNow[3] }));
              } else if (window.BreezePasswordBridge.onPasswordRectUpdated) {
                window.BreezePasswordBridge.onPasswordRectUpdated('', rcNow[0], rcNow[1], rcNow[2], rcNow[3]);
              }
            }
            if (window.__breezeWasAutofilled || el.dataset.breezeAutofilled === '1') {
              if (editTimer) clearTimeout(editTimer);
              editTimer = setTimeout(function() {
                if (!document.activeElement || document.activeElement !== el) return;
                var val = el.value || '';
                var matchesFilled = (val === (window.__breezeFilledPass || '') || val === (window.__breezeFilledUser || ''));
                if (!matchesFilled && window.BreezePasswordBridge) {
                  var rc = normalizedRect(el);
                  if (window.BreezePasswordBridge.postMessage) {
                    window.BreezePasswordBridge.postMessage(JSON.stringify({ action: 'edited', l: rc[0], t: rc[1], r: rc[2], b: rc[3] }));
                  } else if (window.BreezePasswordBridge.onCredentialEditedAfterFill) {
                    window.BreezePasswordBridge.onCredentialEditedAfterFill('', rc[0], rc[1], rc[2], rc[3]);
                  }
                }
              }, 350);
            }
          }, true);

          function scheduleRectSync() {
            var el = document.activeElement;
            if (!isCredentialInput(el)) return;
            if (lastRectTimer) clearTimeout(lastRectTimer);
            lastRectTimer = setTimeout(function() {
              var cur = document.activeElement;
              if (!isCredentialInput(cur) || !window.BreezePasswordBridge) return;
              var rc = normalizedRect(cur);
              if (window.BreezePasswordBridge.postMessage) {
                window.BreezePasswordBridge.postMessage(JSON.stringify({ action: 'rect', l: rc[0], t: rc[1], r: rc[2], b: rc[3] }));
              } else if (window.BreezePasswordBridge.onPasswordRectUpdated) {
                window.BreezePasswordBridge.onPasswordRectUpdated('', rc[0], rc[1], rc[2], rc[3]);
              }
            }, 55);
          }

          window.addEventListener('scroll', scheduleRectSync, true);
          window.addEventListener('resize', scheduleRectSync, true);
          if (window.visualViewport) {
            window.visualViewport.addEventListener('resize', scheduleRectSync);
            window.visualViewport.addEventListener('scroll', scheduleRectSync);
          }

          document.addEventListener('click', function(ev) {
            var btn = ev.target && ev.target.closest ? ev.target.closest('button[type="submit"],input[type="submit"],button') : null;
            if (!btn || !isLikelySubmitButton(btn)) return;
            var form = btn.form || document;
            capture(form);
          }, true);
        })();
    """
}
