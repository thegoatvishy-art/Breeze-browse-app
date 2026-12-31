package app.breeze.browser.browser

import android.content.Context
import android.os.Build
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.net.URI
import java.util.Locale
import java.util.WeakHashMap

/**
 * Manages the bundled official Dark Reader (v4.9.135, MIT) Dynamic Theme engine inside
 * Breeze Browser's WebViews.
 *
 * Key design choices:
 * - Zero external CDN requests and zero browser extensions: loads `assets/darkreader/darkreader.js`
 *   locally once and caches it in memory lazily (never loaded until Night Mode or a per-site
 *   inclusion override is enabled).
 * - Uses `WebViewCompat.addDocumentStartJavaScript` when supported so Dark Reader applies
 *   before first paint (no white flash), with `evaluateJavascript` lifecycle hooks as a safe
 *   fallback for older WebView builds and SPA route changes.
 * - Zero overhead when OFF: removes the `ScriptHandler` completely when neither global Night Mode
 *   nor any per-site inclusion override is active.
 * - Preserves WebView security, CORS, and CSP: configures `DarkReader.setFetchMethod` with
 *   `window.fetch(url, { credentials: 'same-origin' })`.
 */
object DarkReaderManager {

    const val ASSET_PATH = "darkreader/darkreader.js"
    const val DARK_SCHEME_BG = "#181a1b"
    const val DARK_SCHEME_TEXT = "#e8e6e3"

    internal const val THEME_OPTIONS_JSON =
        """{"mode":1,"brightness":100,"contrast":100,"grayscale":0,"sepia":0,"useFont":false,"textStroke":0,"engine":"dynamicTheme","darkSchemeBackgroundColor":"$DARK_SCHEME_BG","darkSchemeTextColor":"$DARK_SCHEME_TEXT","styleSystemControls":true,"scrollbarColor":"auto","selectionColor":"auto"}"""

    private const val DOC_START_ALL_ORIGINS = "*"

    @Volatile
    private var cachedBundleJs: String? = null
    private val bundleLock = Any()

    // Main-thread guarded map of active document-start script handlers per WebView.
    private val scriptHandlers = WeakHashMap<WebView, ScriptHandler>()
    private val registeredScriptSignatures = WeakHashMap<WebView, String>()

    internal fun normalizeHost(rawHost: String): String {
        return rawHost.trim()
            .lowercase(Locale.ROOT)
            .removePrefix("www.")
            .trimEnd('.')
    }

    internal fun extractHttpHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        return try {
            val uri = URI(url.trim())
            val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
            if (scheme != "http" && scheme != "https") return ""
            normalizeHost(uri.host.orEmpty())
        } catch (_: Exception) {
            ""
        }
    }

    internal fun isSupportedHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim().lowercase(Locale.ROOT)
        return trimmed.startsWith("http://") || trimmed.startsWith("https://")
    }

    internal fun hostMatchesAny(host: String, patterns: Set<String>): Boolean {
        val norm = normalizeHost(host)
        if (norm.isEmpty() || patterns.isEmpty()) return false
        for (raw in patterns) {
            val p = normalizeHost(raw)
            if (p.isEmpty()) continue
            if (norm == p || norm.endsWith(".$p")) return true
        }
        return false
    }

    /**
     * Resolves whether Dark Reader Dynamic Theme should be active for a given URL/host.
     * Explicit per-site exclusion wins over global ON; explicit per-site inclusion wins over global OFF.
     */
    fun shouldEnableNightMode(
        host: String,
        globalEnabled: Boolean,
        excludedHosts: Set<String>,
        includedHosts: Set<String>
    ): Boolean {
        val norm = normalizeHost(host)
        if (norm.isEmpty()) return false
        if (hostMatchesAny(norm, excludedHosts)) return false
        if (hostMatchesAny(norm, includedHosts)) return true
        return globalEnabled
    }

    fun shouldRegisterDocumentStartScript(
        globalEnabled: Boolean,
        includedHosts: Set<String>
    ): Boolean {
        return globalEnabled || includedHosts.any { normalizeHost(it).isNotEmpty() }
    }

    private fun escapeJsonString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u%04x".format(Locale.ROOT, ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private fun toJsonStringArray(hosts: Set<String>): String {
        val sorted = hosts.map(::normalizeHost).filter { it.isNotEmpty() }.distinct().sorted()
        return sorted.joinToString(prefix = "[", postfix = "]", separator = ",") { escapeJsonString(it) }
    }

    private fun buildConfigSignature(
        globalEnabled: Boolean,
        excludedHosts: Set<String>,
        includedHosts: Set<String>
    ): String {
        return "$globalEnabled|${toJsonStringArray(excludedHosts)}|${toJsonStringArray(includedHosts)}"
    }

    private fun buildHelperHeaderJs(
        globalEnabled: Boolean,
        excludedHosts: Set<String>,
        includedHosts: Set<String>
    ): String {
        val exJson = toJsonStringArray(excludedHosts)
        val inJson = toJsonStringArray(includedHosts)
        return """
            var cfg = {
              globalEnabled: $globalEnabled,
              excluded: $exJson,
              included: $inJson
            };
            window.__breezeDarkReaderConfig = cfg;
            function __breezeNormHost(h) {
              if (!h) return '';
              return String(h).trim().toLowerCase().replace(/^www\./, '').replace(/\.+$/, '');
            }
            function __breezeHostFromUrl(u) {
              try {
                if (!u) return '';
                var parsed = new URL(u);
                var p = (parsed.protocol || '').toLowerCase();
                if (p !== 'http:' && p !== 'https:') return '';
                return __breezeNormHost(parsed.hostname);
              } catch (e) {
                return '';
              }
            }
            function __breezeResolveEffectiveHost() {
              try {
                var locProto = (location && location.protocol || '').toLowerCase();
                if (locProto !== 'http:' && locProto !== 'https:') return '';
                if (window.self !== window.top) {
                  try {
                    var topHost = __breezeNormHost(window.top.location.hostname);
                    if (topHost) return topHost;
                  } catch (crossOriginErr) {
                    var refHost = __breezeHostFromUrl(document.referrer);
                    if (refHost) return refHost;
                  }
                }
                return __breezeNormHost(location.hostname);
              } catch (e) {
                return '';
              }
            }
            function __breezeMatches(host, list) {
              if (!host || !list || !list.length) return false;
              for (var i = 0; i < list.length; i++) {
                var p = __breezeNormHost(list[i]);
                if (!p) continue;
                if (host === p || host.slice(-(p.length + 1)) === '.' + p) return true;
              }
              return false;
            }
            function __breezeShouldEnable(host) {
              if (!host) return false;
              if (__breezeMatches(host, cfg.excluded)) return false;
              if (__breezeMatches(host, cfg.included)) return true;
              return !!cfg.globalEnabled;
            }
            function __breezeEnsureFetch(dr) {
              if (!window.__breezeDarkReaderFetchConfigured && typeof dr.setFetchMethod === 'function' && typeof window.fetch === 'function') {
                window.__breezeDarkReaderFetchConfigured = true;
                dr.setFetchMethod(function(url) {
                  return window.fetch(url, { credentials: 'same-origin' });
                });
              }
            }
        """.trimIndent()
    }

    /**
     * Builds the document-start bootstrap script registered via
     * `WebViewCompat.addDocumentStartJavaScript`. Contains the official bundled runtime guarded by
     * `window.__breezeDarkReaderLoaded` so it executes at most once per document.
     */
    internal fun buildDocumentStartScript(
        bundleJs: String,
        globalEnabled: Boolean,
        excludedHosts: Set<String>,
        includedHosts: Set<String>
    ): String {
        val helper = buildHelperHeaderJs(globalEnabled, excludedHosts, includedHosts)
        return """
            (function() {
              try {
                $helper
                var host = __breezeResolveEffectiveHost();
                if (!__breezeShouldEnable(host)) {
                  if (window.DarkReader && typeof window.DarkReader.isEnabled === 'function' && window.DarkReader.isEnabled()) {
                    window.DarkReader.disable();
                  }
                  return;
                }
                if (!window.__breezeDarkReaderLoaded) {
                  window.__breezeDarkReaderLoaded = true;
                  $bundleJs
                }
                var dr = window.DarkReader;
                if (!dr || typeof dr.enable !== 'function') return;
                __breezeEnsureFetch(dr);
                var apply = function() {
                  try {
                    var currentHost = __breezeResolveEffectiveHost();
                    if (!__breezeShouldEnable(currentHost)) {
                      if (typeof dr.isEnabled === 'function' && dr.isEnabled()) dr.disable();
                      return;
                    }
                    if (typeof dr.isEnabled !== 'function' || !dr.isEnabled()) {
                      dr.enable($THEME_OPTIONS_JSON);
                    }
                  } catch (e) {}
                };
                if (document.documentElement) {
                  apply();
                } else {
                  document.addEventListener('DOMContentLoaded', apply, { once: true });
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }

    /**
     * Builds the runtime script that loads the official Dark Reader runtime (if not yet loaded)
     * and enables Dynamic Theme without reloading the page.
     */
    internal fun buildApplyScript(
        bundleJs: String,
        globalEnabled: Boolean,
        excludedHosts: Set<String>,
        includedHosts: Set<String>
    ): String {
        val helper = buildHelperHeaderJs(globalEnabled, excludedHosts, includedHosts)
        return """
            (function() {
              try {
                $helper
                var host = __breezeResolveEffectiveHost();
                if (!__breezeShouldEnable(host)) {
                  if (window.DarkReader && typeof window.DarkReader.isEnabled === 'function' && window.DarkReader.isEnabled()) {
                    window.DarkReader.disable();
                  }
                  return;
                }
                if (!window.__breezeDarkReaderLoaded) {
                  window.__breezeDarkReaderLoaded = true;
                  $bundleJs
                }
                var dr = window.DarkReader;
                if (!dr || typeof dr.enable !== 'function') return;
                __breezeEnsureFetch(dr);
                if (typeof dr.isEnabled !== 'function' || !dr.isEnabled()) {
                  dr.enable($THEME_OPTIONS_JSON);
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }

    /**
     * Builds a lightweight script that completely tears down Dark Reader Dynamic Theme and
     * restores the page's original styles without requiring a reload.
     */
    internal fun buildDisableScript(): String {
        return """
            (function() {
              try {
                if (window.__breezeDarkReaderConfig) {
                  window.__breezeDarkReaderConfig.globalEnabled = false;
                }
                var dr = window.DarkReader;
                if (dr && typeof dr.disable === 'function') {
                  dr.disable();
                }
                var fallbackIds = ['__breeze_force_dark__', '__breeze_color_scheme_meta__'];
                for (var i = 0; i < fallbackIds.length; i++) {
                  var el = document.getElementById(fallbackIds[i]);
                  if (el) el.remove();
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }

    /**
     * Builds a tiny state-sync script used when `DarkReader` is already loaded on a page (for
     * example after `addDocumentStartJavaScript` ran or during SPA navigation) to verify
     * enabled/disabled state without re-evaluating the 354 KiB bundle.
     */
    internal fun buildEnsureDisabledOrSyncScript(
        globalEnabled: Boolean,
        excludedHosts: Set<String>,
        includedHosts: Set<String>
    ): String {
        val exJson = toJsonStringArray(excludedHosts)
        val inJson = toJsonStringArray(includedHosts)
        return """
            (function() {
              try {
                var cfg = { globalEnabled: $globalEnabled, excluded: $exJson, included: $inJson };
                window.__breezeDarkReaderConfig = cfg;
                var p = (location && location.protocol || '').toLowerCase();
                if (p !== 'http:' && p !== 'https:') return;
                var norm = function(h) { return h ? String(h).trim().toLowerCase().replace(/^www\./, '').replace(/\.+$/, '') : ''; };
                var match = function(h, list) {
                  if (!h || !list) return false;
                  for (var i = 0; i < list.length; i++) {
                    var x = norm(list[i]);
                    if (x && (h === x || h.slice(-(x.length + 1)) === '.' + x)) return true;
                  }
                  return false;
                };
                var host = norm(location.hostname);
                var want = !match(host, cfg.excluded) && (match(host, cfg.included) || !!cfg.globalEnabled);
                var dr = window.DarkReader;
                if (!dr) return 'NEED_LOAD';
                if (!want) {
                  if (typeof dr.disable === 'function' && (typeof dr.isEnabled !== 'function' || dr.isEnabled())) {
                    dr.disable();
                  }
                  return 'DISABLED';
                }
                if (typeof dr.enable === 'function' && (typeof dr.isEnabled !== 'function' || !dr.isEnabled())) {
                  dr.enable($THEME_OPTIONS_JSON);
                }
                return 'ENABLED';
              } catch (e) {
                return 'ERROR';
              }
            })();
        """.trimIndent()
    }

    /**
     * Exposes `DarkReader.exportGeneratedCSS()` for diagnostics and troubleshooting.
     */
    fun exportGeneratedCss(webView: WebView, callback: (String?) -> Unit) {
        val js = """
            (function() {
              try {
                if (window.DarkReader && typeof window.DarkReader.exportGeneratedCSS === 'function') {
                  window.DarkReader.exportGeneratedCSS().then(function(css) {
                    window.__breezeLastExportedCss = css || '';
                  }).catch(function() {
                    window.__breezeLastExportedCss = '';
                  });
                  return window.__breezeLastExportedCss || '';
                }
              } catch (e) {}
              return '';
            })();
        """.trimIndent()
        runCatching {
            webView.evaluateJavascript(js) { result ->
                callback(result?.takeIf { it != "null" })
            }
        }.onFailure { callback(null) }
    }

    private fun loadBundleJs(context: Context): String {
        val cached = cachedBundleJs
        if (!cached.isNullOrEmpty()) return cached
        return synchronized(bundleLock) {
            val doubleCheck = cachedBundleJs
            if (!doubleCheck.isNullOrEmpty()) {
                doubleCheck
            } else {
                val loaded = runCatching {
                    context.applicationContext.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
                }.getOrDefault("")
                if (loaded.isNotEmpty()) {
                    cachedBundleJs = loaded
                }
                loaded
            }
        }
    }

    private fun disableAlgorithmicDarkening(webView: WebView) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { webView.settings.isAlgorithmicDarkeningAllowed = false }
        }
    }

    /**
     * Registers, updates, or removes the `DOCUMENT_START_SCRIPT` handler for [webView] so future
     * navigations, reloads, redirects, and iframes get Dark Reader before first paint when active,
     * and zero script overhead when disabled.
     */
    fun syncScriptHandler(webView: WebView, snapshot: PrivacySnapshot) {
        disableAlgorithmicDarkening(webView)
        val globalEnabled = snapshot.forceDarkWeb
        val excludedHosts = snapshot.excludedNightModeHosts()
        val includedHosts = snapshot.includedNightModeHosts()
        val shouldRegister = shouldRegisterDocumentStartScript(globalEnabled, includedHosts)

        if (!shouldRegister) {
            detach(webView)
            return
        }

        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            return
        }

        val signature = buildConfigSignature(globalEnabled, excludedHosts, includedHosts)
        if (registeredScriptSignatures[webView] == signature && scriptHandlers.containsKey(webView)) {
            return
        }

        val bundle = loadBundleJs(webView.context)
        if (bundle.isEmpty()) return

        detach(webView)
        val script = buildDocumentStartScript(
            bundleJs = bundle,
            globalEnabled = globalEnabled,
            excludedHosts = excludedHosts,
            includedHosts = includedHosts
        )
        runCatching {
            val handler = WebViewCompat.addDocumentStartJavaScript(
                webView,
                script,
                setOf(DOC_START_ALL_ORIGINS)
            )
            scriptHandlers[webView] = handler
            registeredScriptSignatures[webView] = signature
        }
    }

    /**
     * Synchronizes both document-start registration and the currently displayed page in [webView]
     * without forcing a reload.
     */
    fun syncWebView(
        webView: WebView,
        snapshot: PrivacySnapshot = globalPrivacySnapshot,
        urlOverride: String? = null
    ) {
        disableAlgorithmicDarkening(webView)
        syncScriptHandler(webView, snapshot)
        syncPage(webView, urlOverride ?: runCatching { webView.url }.getOrNull(), snapshot)
    }

    /**
     * Applies or removes Dark Reader on the currently loaded page inside [webView].
     * Lightweight fast-path: checks if `window.DarkReader` is already present before loading
     * the bundled runtime, avoiding duplicate parsing or duplicate stylesheets.
     */
    fun syncPage(
        webView: WebView,
        url: String?,
        snapshot: PrivacySnapshot = globalPrivacySnapshot
    ) {
        disableAlgorithmicDarkening(webView)
        if (!runCatching { webView.settings.javaScriptEnabled }.getOrDefault(false)) return
        if (!isSupportedHttpUrl(url)) {
            runCatching { webView.evaluateJavascript(buildDisableScript(), null) }
            return
        }

        val host = extractHttpHost(url)
        val globalEnabled = snapshot.forceDarkWeb
        val excludedHosts = snapshot.excludedNightModeHosts()
        val includedHosts = snapshot.includedNightModeHosts()
        val shouldEnable = shouldEnableNightMode(
            host = host,
            globalEnabled = globalEnabled,
            excludedHosts = excludedHosts,
            includedHosts = includedHosts
        )

        if (!shouldEnable) {
            runCatching { webView.evaluateJavascript(buildDisableScript(), null) }
            return
        }

        val checkJs = buildEnsureDisabledOrSyncScript(globalEnabled, excludedHosts, includedHosts)
        runCatching {
            webView.evaluateJavascript(checkJs) { result ->
                val clean = result?.trim()?.trim('"')
                if (clean == "NEED_LOAD" || clean == "null" || clean.isNullOrEmpty()) {
                    val bundle = loadBundleJs(webView.context)
                    if (bundle.isNotEmpty()) {
                        val applyJs = buildApplyScript(
                            bundleJs = bundle,
                            globalEnabled = globalEnabled,
                            excludedHosts = excludedHosts,
                            includedHosts = includedHosts
                        )
                        runCatching { webView.evaluateJavascript(applyJs, null) }
                    }
                }
            }
        }
    }

    /**
     * Removes any registered `ScriptHandler` associated with [webView] to prevent leaks and stop
     * document-start injection cleanly.
     */
    fun detach(webView: WebView) {
        registeredScriptSignatures.remove(webView)
        val handler = scriptHandlers.remove(webView) ?: return
        runCatching { handler.remove() }
    }
}
