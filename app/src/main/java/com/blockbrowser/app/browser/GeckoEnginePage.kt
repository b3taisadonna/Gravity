package com.blockbrowser.app.browser

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.View
import com.blockbrowser.app.data.DownloadsManager
import com.blockbrowser.app.data.HistoryManager
import com.blockbrowser.app.extensions.GeckoExtensions
import com.blockbrowser.app.settings.SettingsManager
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebResponse
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Holds the single GeckoRuntime (Gecko + SpiderMonkey) of the app process. */
object GeckoEngine {

    @Volatile
    private var runtime: GeckoRuntime? = null

    fun getRuntime(context: Context): GeckoRuntime {
        runtime?.let { return it }
        synchronized(this) {
            runtime?.let { return it }
            val app = context.applicationContext
            // Pages without a viewport meta tag (e.g. extension popups) get a 600px
            // fallback viewport instead of 980px, so desktop popups use their narrow layout.
            val configFile = File(app.filesDir, "geckoview-config.yaml")
            runCatching {
                if (!configFile.exists()) {
                    configFile.writeText("prefs:\n  browser.viewport.desktopWidth: 600\n")
                }
            }
            val settings = GeckoRuntimeSettings.Builder()
                .configFilePath(configFile.absolutePath)
                .fontSizeFactor(1.0f)
                .javaScriptEnabled(SettingsManager.isJavaScriptEnabled(app))
                .consoleOutput(false)
                .remoteDebuggingEnabled(SettingsManager.isRemoteDebuggingEnabled(app))
                .build()
            val created = GeckoRuntime.create(app, settings)
            runtime = created
            return created
        }
    }

    fun setJavaScriptEnabled(enabled: Boolean) {
        runCatching { runtime?.settings?.setJavaScriptEnabled(enabled) }
    }

    /** Opens/closes the Gecko remote debugging socket (Firefox about:debugging over USB/Wi-Fi). */
    fun setRemoteDebuggingEnabled(enabled: Boolean) {
        runCatching { runtime?.settings?.setRemoteDebuggingEnabled(enabled) }
    }

    /** Clears cookies, cache and site data from the Gecko profile, if Gecko is running. */
    fun clearDataIfRunning() {
        runCatching { runtime?.storageController?.clearData(StorageController.ClearFlags.ALL) }
    }
}

/** Tab content backed by Mozilla GeckoView (Gecko for HTML/CSS, SpiderMonkey for JavaScript). */
class GeckoEnginePage(
    private val context: Context,
    private val callbacks: EnginePage.Callbacks,
    initialDesktop: Boolean,
    initialUserAgent: String?,
    private val openImmediately: Boolean = true,
    // Keeps audio and JavaScript running when the view loses its surface (hidden panel,
    // app in the background), e.g. for SoundCloud background playback.
    private val keepActiveInBackground: Boolean = false,
    initialZoomPercent: Int = 100
) : EnginePage {

    private val runtime: GeckoRuntime = GeckoEngine.getRuntime(context)
    private val geckoView: GeckoView = GeckoView(context)
    private val zoomController = ViewZoomController(geckoView, initialZoomPercent)
    private lateinit var session: GeckoSession
    private val mainHandler = Handler(Looper.getMainLooper())

    private var keepAlive = false
    private val keepAliveRunnable = object : Runnable {
        override fun run() {
            if (!keepAlive) return
            runCatching { session.setActive(true) }
            mainHandler.postDelayed(this, 400)
        }
    }

    private var lastUrl: String = ""
    private var lastTitle: String = ""
    private var canGoBackState = false
    private var canGoForwardState = false
    private var loading = false
    private var jsEnabled = SettingsManager.isJavaScriptEnabled(context)
    private var userAgentValue: String = initialUserAgent ?: GeckoSession.getDefaultUserAgent()

    override val view: View get() = geckoView

    override var visibility: Int
        get() = geckoView.visibility
        set(value) {
            geckoView.visibility = value
            val visible = value == View.VISIBLE || keepActiveInBackground
            runCatching { session.setActive(visible) }
            GeckoExtensions.setSessionActive(session, visible)
        }

    override val engineName: String = "Gecko + SpiderMonkey"
    override val supportsJavascriptEvaluation: Boolean = false

    init {
        GeckoExtensions.ensureInitialized(context)
        val desktopLike = initialDesktop || initialUserAgent != null
        val builder = GeckoSessionSettings.Builder()
            .allowJavascript(jsEnabled)
            .usePrivateMode(false)
            .suspendMediaWhenInactive(!keepActiveInBackground)
            .useTrackingProtection(AdBlockManager.isEnabled)
            .viewportMode(
                if (desktopLike) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            )
            .userAgentMode(
                if (desktopLike) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            )
        if (!initialUserAgent.isNullOrBlank()) {
            builder.userAgentOverride(initialUserAgent)
        }
        if (!openImmediately) {
            // Pop-ups are drawn on top of another GeckoView. SurfaceView cannot do that reliably
            // (white screen), TextureView can.
            geckoView.setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
        }
        session = GeckoSession(builder.build())

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                permissions: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (!url.isNullOrBlank()) lastUrl = url
                if (!openImmediately) {
                    attachAfterGeckoOpen()
                }
                callbacks.onStateChanged(
                    this@GeckoEnginePage,
                    lastTitle.ifBlank { lastUrl },
                    lastUrl,
                    loading
                )
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                canGoBackState = canGoBack
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                canGoForwardState = canGoForward
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                // Gecko needs an UNOPENED session here and opens it itself.
                // Return a real session so window.opener works (needed for sign-in pop-ups).
                val popup = callbacks.createPopupPage(this@GeckoEnginePage, uri) as? GeckoEnginePage
                    ?: return null
                // Attach before Gecko opens the session (same order as GeckoView example).
                popup.attachAfterGeckoOpen()
                mainHandler.post { popup.attachAfterGeckoOpen() }
                return GeckoResult.fromValue(popup.geckoSession)
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                lastTitle = title.orEmpty()
                callbacks.onStateChanged(
                    this@GeckoEnginePage,
                    lastTitle.ifBlank { lastUrl },
                    lastUrl,
                    loading
                )
            }

            override fun onCloseRequest(session: GeckoSession) {
                callbacks.onPopupCloseRequested(this@GeckoEnginePage)
            }

            override fun onCrash(session: GeckoSession) {
                callbacks.onRendererGone(this@GeckoEnginePage)
            }

            override fun onKill(session: GeckoSession) {
                callbacks.onRendererGone(this@GeckoEnginePage)
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val uri = response.uri
                val headers = response.headers
                val contentDisposition = headerValue(headers, "content-disposition")
                val mimeType = headerValue(headers, "content-type")?.substringBefore(';')?.trim()
                val fileName = DownloadsManager.resolveFileName(uri, contentDisposition, mimeType)
                val isXpi = fileName.endsWith(".xpi", ignoreCase = true) ||
                    mimeType.equals("application/x-xpinstall", ignoreCase = true) ||
                    uri.contains(".xpi", ignoreCase = true)
                if (isXpi && callbacks.onXpiDownload(this@GeckoEnginePage, uri, fileName)) {
                    return
                }
                val body = response.body
                if (body != null) {
                    // Gecko delivers the bytes here, also for blob: URLs and authenticated downloads.
                    DownloadsManager.saveStream(context, body, fileName, mimeType, uri)
                } else if (!uri.isNullOrBlank() && isHttpUrl(uri)) {
                    DownloadsManager.enqueueDownload(context, uri, userAgentValue, contentDisposition, mimeType)
                }
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                loading = true
                if (url.isNotBlank()) lastUrl = url
                if (!openImmediately) {
                    // Gecko has opened the pop-up session now; attach and activate it so it paints.
                    attachAfterGeckoOpen()
                }
                callbacks.onStateChanged(
                    this@GeckoEnginePage,
                    lastTitle.ifBlank { lastUrl },
                    lastUrl,
                    true
                )
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                callbacks.onProgressChanged(this@GeckoEnginePage, progress.coerceIn(0, 100))
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                loading = false
                callbacks.onProgressChanged(this@GeckoEnginePage, 100)
                callbacks.onStateChanged(
                    this@GeckoEnginePage,
                    lastTitle.ifBlank { lastUrl },
                    lastUrl,
                    false
                )
                if (success && isHttpUrl(lastUrl)) {
                    HistoryManager.add(context, lastTitle.ifBlank { lastUrl }, lastUrl)
                }
            }
        }

        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int> {
                // GeckoView denies content permissions when no delegate is set. SoundCloud and
                // other players ask for autoplay permission when playback starts after an async
                // request, so allow it. Other permissions stay denied as before.
                return when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS ->
                        GeckoResult.fromValue(
                            GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                        )
                    else -> GeckoResult.fromValue(
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                    )
                }
            }
        }

        session.promptDelegate = object : GeckoSession.PromptDelegate {
            override fun onPopupPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.PopupPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                // Allow pop-ups (Proton Drive and sign-in windows open them without a direct tap).
                return GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))
            }

            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                val mimeTypes = prompt.mimeTypes?.filter { it.isNotBlank() }.orEmpty()
                val multiple = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
                val opened = callbacks.pickFiles(mimeTypes, multiple) { uris ->
                    if (uris.isEmpty()) {
                        mainHandler.post {
                            if (!prompt.isComplete) result.complete(prompt.dismiss())
                        }
                        return@pickFiles
                    }
                    Thread {
                        val localUris = uris.mapNotNull { copyToCacheFile(it) }
                        mainHandler.post {
                            if (prompt.isComplete) return@post
                            if (localUris.isEmpty()) {
                                result.complete(prompt.dismiss())
                            } else {
                                result.complete(prompt.confirm(context, localUris.toTypedArray()))
                            }
                        }
                    }.start()
                }
                if (!opened) {
                    result.complete(prompt.dismiss())
                }
                return result
            }
        }

        if (openImmediately) {
            session.open(runtime)
            geckoView.setSession(session)
            GeckoExtensions.registerSession(session)
            if (geckoView.visibility == View.VISIBLE) {
                GeckoExtensions.setSessionActive(session, true)
            }
        }
    }

    /**
     * Attaches a pop-up session. GeckoView accepts an unopened session, so this can run
     * before Gecko opens it; calling it again after open makes the session active.
     */
    fun attachAfterGeckoOpen() {
        runCatching { geckoView.setSession(session) }
        if (session.isOpen) {
            runCatching {
                geckoView.visibility = View.VISIBLE
                session.setActive(true)
            }
            GeckoExtensions.registerSession(session)
            if (geckoView.visibility == View.VISIBLE) {
                GeckoExtensions.setSessionActive(session, true)
            }
        }
    }

    private fun headerValue(headers: Map<String, String>, name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    /** Gecko needs local file URIs for uploads, so copy content:// files into the cache. */
    private fun copyToCacheFile(uri: Uri): Uri? {
        if (uri.scheme.equals("file", ignoreCase = true)) return uri
        return runCatching {
            val dir = File(context.cacheDir, "uploads").apply { mkdirs() }
            var displayName = "upload.bin"
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                }
            }
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "upload.bin" }
            val file = File(dir, "${System.currentTimeMillis()}_$safeName")
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { source -> file.outputStream().use { target -> source.copyTo(target, 64 * 1024) } }
            Uri.fromFile(file)
        }.getOrNull()
    }

    internal val geckoSession: GeckoSession get() = session

    override val currentUrl: String? get() = lastUrl.ifBlank { null }
    override val currentTitle: String? get() = lastTitle.ifBlank { null }
    override val userAgent: String get() = userAgentValue

    override fun loadUrl(url: String) {
        lastUrl = url
        session.loadUri(url)
    }

    override fun reload() {
        runCatching { session.settings.setUseTrackingProtection(AdBlockManager.isEnabled) }
        session.reload()
    }

    override fun goBack() {
        if (canGoBackState) session.goBack()
    }

    override fun goForward() {
        if (canGoForwardState) session.goForward()
    }

    override fun canGoBack(): Boolean = canGoBackState

    override fun canGoForward(): Boolean = canGoForwardState

    override fun setJavaScriptEnabled(enabled: Boolean) {
        if (jsEnabled != enabled) {
            jsEnabled = enabled
            runCatching { session.settings.setAllowJavascript(enabled) }
        }
        GeckoEngine.setJavaScriptEnabled(enabled)
    }

    override fun setDomStorageEnabled(enabled: Boolean) {
        // GeckoView always allows DOM storage; no per-session switch exists.
    }

    override fun applyUserAgent(userAgent: String?, desktopMode: Boolean) {
        val desktopLike = desktopMode || userAgent != null
        userAgentValue = userAgent ?: GeckoSession.getDefaultUserAgent()
        runCatching {
            val settings = session.settings
            settings.setViewportMode(
                if (desktopLike) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            )
            settings.setUserAgentMode(
                if (desktopLike) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            )
            settings.setUserAgentOverride(userAgent)
        }
    }

    override fun setPageZoom(percent: Int) {
        zoomController.setPercent(percent)
    }

    override fun evaluateJavascript(script: String, callback: (String?) -> Unit) {
        // GeckoView does not expose in-page JavaScript evaluation to apps.
        callback(null)
    }

    override fun fetchSource(callback: (String?) -> Unit) {
        val url = lastUrl
        if (!isHttpUrl(url)) {
            callback(null)
            return
        }
        val ua = userAgentValue
        Thread {
            val html = runCatching {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.setRequestProperty("User-Agent", ua)
                connection.inputStream.bufferedReader().use { it.readText() }
            }.getOrNull()
            mainHandler.post { callback(html) }
        }.start()
    }

    override fun pause() {
        // Pages with background audio must not be paused or they stop playing.
        if (keepActiveInBackground) return
        runCatching { session.setActive(false) }
    }

    override fun resume() {
        val active = keepActiveInBackground || geckoView.visibility == View.VISIBLE
        runCatching { session.setActive(active) }
        if (keepActiveInBackground) {
            // GeckoView deactivates the session when its surface is destroyed (hidden panel,
            // app in the background). Set it active again after that callback.
            mainHandler.postDelayed({ runCatching { session.setActive(true) } }, 350)
            mainHandler.postDelayed({ runCatching { session.setActive(true) } }, 1000)
        }
    }

    /**
     * While enabled, keeps re-activating the session so the app being in the background
     * (which destroys the GeckoView surface and makes GeckoView deactivate the session)
     * does not freeze JavaScript or stop the SoundCloud player.
     */
    fun setBackgroundKeepAlive(enabled: Boolean) {
        keepAlive = enabled
        mainHandler.removeCallbacks(keepAliveRunnable)
        if (enabled) {
            runCatching { session.setActive(true) }
            mainHandler.postDelayed(keepAliveRunnable, 150)
        }
    }

    override fun clearCacheAndHistory() {
        runCatching { session.purgeHistory() }
    }

    override fun destroy() {
        keepAlive = false
        zoomController.release()
        mainHandler.removeCallbacks(keepAliveRunnable)
        GeckoExtensions.unregisterSession(session)
        runCatching { geckoView.releaseSession() }
        runCatching { session.close() }
    }

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
}
