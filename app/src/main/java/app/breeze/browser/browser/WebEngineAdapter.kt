package app.breeze.browser.browser

import android.webkit.WebView

/**
 * Lightweight browser engine contract so future rendering engines can be plugged in
 * without modifying UI code.
 */
interface WebEngineAdapter {
    fun loadUrl(url: String)
    fun goBack()
    fun goForward()
    fun reload()
    fun stopLoading()
    fun destroy()
}

/**
 * Default [WebEngineAdapter] backed by Android's System [WebView].
 */
class AndroidWebViewAdapter(
    private val webView: WebView
) : WebEngineAdapter {

    @Volatile
    private var destroyed: Boolean = false

    override fun loadUrl(url: String) {
        if (!destroyed) webView.loadUrl(url)
    }

    override fun goBack() {
        if (!destroyed && webView.canGoBack()) webView.goBack()
    }

    override fun goForward() {
        if (!destroyed && webView.canGoForward()) webView.goForward()
    }

    override fun reload() {
        if (!destroyed) webView.reload()
    }

    override fun stopLoading() {
        if (!destroyed) webView.stopLoading()
    }

    override fun destroy() {
        if (destroyed) return
        destroyed = true
        BreezeWebViewFactory.destroySafely(webView)
    }
}
