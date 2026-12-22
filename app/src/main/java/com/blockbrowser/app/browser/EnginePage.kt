package com.blockbrowser.app.browser

import android.graphics.Bitmap
import android.net.Uri
import android.view.View

/**
 * Content view of one browser tab. Two implementations exist:
 *  - WebViewEnginePage: Android System WebView (Blink for HTML/CSS, V8 for JavaScript)
 *  - GeckoEnginePage:   Mozilla GeckoView (Gecko for HTML/CSS, SpiderMonkey for JavaScript)
 */
interface EnginePage {

    interface Callbacks {
        fun onStateChanged(source: EnginePage, title: String, url: String, loading: Boolean)
        fun onProgressChanged(source: EnginePage, progress: Int)
        fun onFavicon(source: EnginePage, icon: Bitmap)
        fun onRendererGone(source: EnginePage)
        /** Creates a pop-up window page for the request, or null to block it. */
        fun createPopupPage(source: EnginePage, url: String): EnginePage? = null
        fun onPopupCloseRequested(source: EnginePage) {}
        /** Opens the system file picker for uploads. Returns false if no picker can open. */
        fun pickFiles(mimeTypes: List<String>, multiple: Boolean, onResult: (List<Uri>) -> Unit): Boolean = false
        /** Called when a Firefox extension (.xpi) download starts. Return true to handle it here. */
        fun onXpiDownload(source: EnginePage, url: String, fileName: String): Boolean = false
    }

    val view: View
    var visibility: Int
    val currentUrl: String?
    val currentTitle: String?
    val userAgent: String
    val engineName: String
    val supportsJavascriptEvaluation: Boolean

    fun loadUrl(url: String)
    fun reload()
    fun goBack()
    fun goForward()
    fun canGoBack(): Boolean
    fun canGoForward(): Boolean
    fun setJavaScriptEnabled(enabled: Boolean)
    fun setDomStorageEnabled(enabled: Boolean)
    fun applyUserAgent(userAgent: String?, desktopMode: Boolean)
    fun setPageZoom(percent: Int)
    fun evaluateJavascript(script: String, callback: (String?) -> Unit)
    fun fetchSource(callback: (String?) -> Unit)
    fun pause()
    fun resume()
    fun clearCacheAndHistory()
    fun destroy()
}
