package com.blockbrowser.app.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Message
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import com.blockbrowser.app.devtools.ConsoleMessageItem
import com.blockbrowser.app.devtools.DevToolsManager
import com.blockbrowser.app.settings.SettingsManager
import org.json.JSONTokener

/** Tab content backed by Android's System WebView (Blink + V8). */
@SuppressLint("SetJavaScriptEnabled")
class WebViewEnginePage(
    context: Context,
    private val callbacks: EnginePage.Callbacks,
    initialUserAgent: String?,
    initialDesktop: Boolean,
    initialZoomPercent: Int = 100,
    private val onDownload: (url: String, userAgent: String, contentDisposition: String?, mimetype: String?) -> Unit
) : EnginePage {

    internal val webView: WebView = WebView(context)
    private val zoomController = ViewZoomController(webView, initialZoomPercent)

    override val view: View get() = webView

    override var visibility: Int
        get() = webView.visibility
        set(value) { webView.visibility = value }

    override val engineName: String = "Blink + V8"
    override val supportsJavascriptEvaluation: Boolean = true

    init {
        val settings = webView.settings
        settings.javaScriptEnabled = SettingsManager.isJavaScriptEnabled(context)
        settings.domStorageEnabled = SettingsManager.isDomStorageEnabled(context)
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.databaseEnabled = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.mediaPlaybackRequiresUserGesture = true
        settings.setSupportMultipleWindows(true)

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        settings.userAgentString = initialUserAgent
        val isDesktopLike = initialDesktop || initialUserAgent != null
        settings.useWideViewPort = isDesktopLike
        settings.loadWithOverviewMode = isDesktopLike

        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                DevToolsManager.addConsoleMessage(
                    ConsoleMessageItem(
                        level = consoleMessage.messageLevel().name,
                        message = consoleMessage.message(),
                        source = "${consoleMessage.sourceId()}:${consoleMessage.lineNumber()}"
                    )
                )
                return super.onConsoleMessage(consoleMessage)
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val popup = callbacks.createPopupPage(this@WebViewEnginePage, "") as? WebViewEnginePage
                    ?: return false
                transport.webView = popup.webView
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                callbacks.onPopupCloseRequested(this@WebViewEnginePage)
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                super.onReceivedIcon(view, icon)
                if (icon != null) {
                    callbacks.onFavicon(this@WebViewEnginePage, icon)
                }
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                callbacks.onProgressChanged(this@WebViewEnginePage, newProgress)
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
            onDownload(url, userAgent, contentDisposition, mimetype)
        }

        webView.webViewClient = BlockingWebViewClient(
            context,
            onPageStateChanged = { title, url, loading ->
                callbacks.onStateChanged(this@WebViewEnginePage, title, url, loading)
            },
            onRendererGone = { callbacks.onRendererGone(this@WebViewEnginePage) }
        )
    }

    override val currentUrl: String? get() = webView.url
    override val currentTitle: String? get() = webView.title
    override val userAgent: String get() = webView.settings.userAgentString ?: ""

    override fun loadUrl(url: String) {
        webView.loadUrl(url)
    }

    override fun reload() {
        webView.reload()
    }

    override fun goBack() {
        webView.goBack()
    }

    override fun goForward() {
        webView.goForward()
    }

    override fun canGoBack(): Boolean = webView.canGoBack()

    override fun canGoForward(): Boolean = webView.canGoForward()

    override fun setJavaScriptEnabled(enabled: Boolean) {
        webView.settings.javaScriptEnabled = enabled
    }

    override fun setDomStorageEnabled(enabled: Boolean) {
        webView.settings.domStorageEnabled = enabled
    }

    override fun applyUserAgent(userAgent: String?, desktopMode: Boolean) {
        val settings = webView.settings
        if (settings.userAgentString != userAgent) {
            settings.userAgentString = userAgent
        }
        val isDesktopLike = desktopMode || userAgent != null
        settings.useWideViewPort = isDesktopLike
        settings.loadWithOverviewMode = isDesktopLike
    }

    override fun setPageZoom(percent: Int) {
        zoomController.setPercent(percent)
    }

    override fun evaluateJavascript(script: String, callback: (String?) -> Unit) {
        webView.evaluateJavascript(script) { raw -> callback(decodeJsonRaw(raw)) }
    }

    override fun fetchSource(callback: (String?) -> Unit) {
        evaluateJavascript("document.documentElement.outerHTML") { html -> callback(html) }
    }

    override fun pause() {
        runCatching { webView.onPause() }
    }

    override fun resume() {
        runCatching { webView.onResume() }
    }

    override fun clearCacheAndHistory() {
        runCatching {
            webView.clearCache(true)
            webView.clearHistory()
        }
    }

    override fun destroy() {
        zoomController.release()
        runCatching { webView.destroy() }
    }

    /** WebView returns JSON-encoded values; turn quoted strings into plain text. */
    private fun decodeJsonRaw(raw: String?): String? {
        if (raw == null) return null
        return runCatching {
            when (val value = JSONTokener(raw).nextValue()) {
                null -> "null"
                is String -> value
                else -> raw
            }
        }.getOrDefault(raw)
    }
}
