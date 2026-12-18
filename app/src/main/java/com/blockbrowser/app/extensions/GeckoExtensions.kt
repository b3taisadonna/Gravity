package com.blockbrowser.app.extensions

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.blockbrowser.app.browser.GeckoEngine
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.io.File
import java.util.Collections
import java.util.WeakHashMap

/**
 * Real Firefox WebExtensions via GeckoView's WebExtensionController.
 * Extensions are installed from signed .xpi files, run their own background
 * scripts and content scripts, and expose their popup (browser action / action).
 */
object GeckoExtensions {

    private const val TAG = "GeckoExtensions"

    data class ActionEntry(
        val extension: WebExtension,
        val action: WebExtension.Action,
        val name: String,
        val title: String
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val extensions = LinkedHashMap<String, WebExtension>()
    private val actions = LinkedHashMap<String, WebExtension.Action>()
    private val sessions: MutableSet<GeckoSession> =
        Collections.newSetFromMap(WeakHashMap<GeckoSession, Boolean>())

    private var appContext: Context? = null
    private var runtime: GeckoRuntime? = null
    private var initialized = false
    private var legacyMigrationTried = false
    private var popupSession: GeckoSession? = null
    private var popupView: GeckoView? = null
    private var popupExtensionId: String? = null

    /** Called when the extension list or an extension action changes. Runs on the UI thread. */
    var onStateChanged: (() -> Unit)? = null

    /** Called when an extension popup must be shown. Runs on the UI thread. */
    var onPopupRequested: ((WebExtension, GeckoView) -> Unit)? = null

    /** Called when the extension popup was closed. Runs on the UI thread. */
    var onPopupClosed: (() -> Unit)? = null

    /** Creates a browser tab for the extension and returns its Gecko session. Runs on the UI thread. */
    var newTabHandler: ((String?) -> GeckoSession?)? = null

    /** Closes a browser tab that belongs to the given session. Runs on the UI thread. */
    var closeTabHandler: ((GeckoSession) -> Unit)? = null

    fun isInitialized(): Boolean = initialized

    fun ensureInitialized(context: Context) {
        if (initialized) return
        val app = context.applicationContext
        val rt = GeckoEngine.getRuntime(app)
        appContext = app
        runtime = rt
        initialized = true

        val controller = rt.webExtensionController
        controller.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<out String>,
                origins: Array<out String>
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                // Installed extensions are signed by Mozilla (AMO). Grant requested permissions.
                return GeckoResult.fromValue(WebExtension.PermissionPromptResponse(true, false))
            }

            override fun onInstallPrompt(extension: WebExtension): GeckoResult<AllowOrDeny> =
                GeckoResult.allow()

            override fun onInstallPrompt(
                extension: WebExtension,
                permissions: Array<out String>,
                origins: Array<out String>
            ): GeckoResult<AllowOrDeny> = GeckoResult.allow()

            override fun onUpdatePrompt(
                currentlyInstalled: WebExtension,
                updatedExtension: WebExtension,
                newPermissions: Array<out String>,
                newOrigins: Array<out String>
            ): GeckoResult<AllowOrDeny> = GeckoResult.allow()

            override fun onOptionalPrompt(
                extension: WebExtension,
                permissions: Array<out String>,
                origins: Array<out String>
            ): GeckoResult<AllowOrDeny> = GeckoResult.allow()
        }

        refreshExtensions()
    }

    fun refreshExtensions() {
        val controller = runtime?.webExtensionController ?: return
        controller.list().accept(
            object : GeckoResult.Consumer<List<WebExtension>?> {
                override fun accept(value: List<WebExtension>?) {
                    mainHandler.post {
                        extensions.clear()
                        actions.clear()
                        value.orEmpty().forEach { registerExtension(it) }
                        onStateChanged?.invoke()
                        tryMigrateLegacyExtensions()
                    }
                }
            },
            object : GeckoResult.Consumer<Throwable?> {
                override fun accept(value: Throwable?) {
                    Log.w(TAG, "list failed: ${value?.message}")
                }
            }
        )
    }

    /** Installs already unzipped legacy .xpi folders (repacked as archive) once, if Gecko has none yet. */
    private fun tryMigrateLegacyExtensions() {
        val app = appContext ?: return
        if (legacyMigrationTried || extensions.isNotEmpty()) return
        legacyMigrationTried = true
        val legacy = XpiManager.getInstalledExtensions(app).filter { it.enabled }
        if (legacy.isEmpty()) return
        legacy.forEach { item ->
            val archive = XpiManager.ensureArchiveFromExtracted(app, item.id)
            if (archive != null) {
                installFromFile(app, archive) { result ->
                    Log.i(TAG, "Legacy migration ${item.name}: ${result.isSuccess}")
                }
            }
        }
    }

    private fun registerExtension(ext: WebExtension) {
        extensions[ext.id] = ext

        ext.setActionDelegate(object : WebExtension.ActionDelegate {
            override fun onBrowserAction(
                extension: WebExtension,
                session: GeckoSession?,
                action: WebExtension.Action
            ) {
                if (session == null) {
                    if (action.enabled == false) {
                        actions.remove(extension.id)
                    } else {
                        actions[extension.id] = action
                    }
                    onStateChanged?.invoke()
                }
            }

            override fun onPageAction(
                extension: WebExtension,
                session: GeckoSession?,
                action: WebExtension.Action
            ) {
                // Page actions are not shown in the toolbar.
            }

            override fun onTogglePopup(
                extension: WebExtension,
                action: WebExtension.Action
            ): GeckoResult<GeckoSession>? = openPopup(extension)

            override fun onOpenPopup(
                extension: WebExtension,
                action: WebExtension.Action
            ): GeckoResult<GeckoSession>? = openPopup(extension)
        })

        ext.setTabDelegate(object : WebExtension.TabDelegate {
            override fun onNewTab(
                source: WebExtension,
                createDetails: WebExtension.CreateTabDetails
            ): GeckoResult<GeckoSession> {
                val session = newTabHandler?.invoke(createDetails.url)
                return GeckoResult.fromValue(session)
            }

            override fun onOpenOptionsPage(source: WebExtension) {
                val url = source.metaData?.optionsPageUrl
                if (!url.isNullOrBlank()) {
                    newTabHandler?.invoke(url)
                }
            }
        })

        registerSessionForExtension(ext)
    }

    private val sessionTabDelegate = object : WebExtension.SessionTabDelegate {
        override fun onCloseTab(
            source: WebExtension?,
            session: GeckoSession
        ): GeckoResult<AllowOrDeny> {
            mainHandler.post { closeTabHandler?.invoke(session) }
            return GeckoResult.allow()
        }

        override fun onUpdateTab(
            extension: WebExtension,
            session: GeckoSession,
            details: WebExtension.UpdateTabDetails
        ): GeckoResult<AllowOrDeny> = GeckoResult.allow()
    }

    private fun registerSessionForExtension(ext: WebExtension) {
        sessions.toList().forEach { session ->
            runCatching {
                session.webExtensionController.setTabDelegate(ext, sessionTabDelegate)
            }
        }
    }

    /** Must be called for every browser tab session so tabs.* APIs work. */
    fun registerSession(session: GeckoSession) {
        sessions.add(session)
        extensions.values.forEach { ext ->
            runCatching {
                session.webExtensionController.setTabDelegate(ext, sessionTabDelegate)
            }
        }
    }

    /** Tells Gecko which tab is the active one for tabs.query({active: true}). */
    fun setSessionActive(session: GeckoSession, active: Boolean) {
        runCatching { runtime?.webExtensionController?.setTabActive(session, active) }
    }

    fun unregisterSession(session: GeckoSession) {
        sessions.remove(session)
        runCatching { runtime?.webExtensionController?.setTabActive(session, false) }
    }

    fun getExtensions(): List<WebExtension> = extensions.values.toList()

    fun getExtension(id: String): WebExtension? = extensions[id]

    fun getActionFor(extension: WebExtension): WebExtension.Action? = actions[extension.id]

    fun actionEntries(): List<ActionEntry> {
        return extensions.values.mapNotNull { ext ->
            val action = actions[ext.id] ?: return@mapNotNull null
            if (action.enabled == false) return@mapNotNull null
            val meta = ext.metaData
            val name = meta?.name ?: ext.id
            val title = action.title ?: name
            ActionEntry(ext, action, name, title)
        }
    }

    fun clickAction(entry: ActionEntry) {
        if (popupExtensionId == entry.extension.id && popupSession != null) {
            closePopup()
            return
        }
        runCatching { entry.action.click() }
            .onFailure { Log.w(TAG, "click failed: ${it.message}") }
    }

    private fun openPopup(ext: WebExtension): GeckoResult<GeckoSession>? {
        val app = appContext ?: return null
        val rt = runtime ?: return null
        closePopupSession()

        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            .build()
        val session = GeckoSession(settings)
        val view = GeckoView(app).apply {
            setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
        }
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(session: GeckoSession) {
                if (popupSession === session) {
                    mainHandler.post { closePopup() }
                }
            }
        }
        session.open(rt)
        view.setSession(session)
        popupSession = session
        popupView = view
        popupExtensionId = ext.id
        onPopupRequested?.invoke(ext, view)
        return GeckoResult.fromValue(session)
    }

    fun isPopupOpen(): Boolean = popupSession != null

    fun isPopupOpenFor(extensionId: String): Boolean =
        popupSession != null && popupExtensionId == extensionId

    private fun closePopupSession() {
        val session = popupSession
        popupSession = null
        popupView = null
        popupExtensionId = null
        if (session != null) {
            runCatching { session.setActive(false) }
            runCatching { session.close() }
        }
    }

    /** Closes the popup, closes its Gecko session and tells the UI to hide the overlay. */
    fun closePopup() {
        val hadPopup = popupSession != null || popupView != null
        closePopupSession()
        if (hadPopup) onPopupClosed?.invoke()
    }

    fun setEnabled(
        context: Context,
        extension: WebExtension,
        enabled: Boolean,
        onDone: (Result<WebExtension>) -> Unit
    ) {
        ensureInitialized(context)
        val controller = runtime?.webExtensionController ?: return
        val source = WebExtensionController.EnableSource.USER
        val result = if (enabled) controller.enable(extension, source)
        else controller.disable(extension, source)
        result.accept(
            object : GeckoResult.Consumer<WebExtension?> {
                override fun accept(value: WebExtension?) {
                    if (value == null) {
                        mainHandler.post { onDone(Result.failure(IllegalStateException("Erweiterung nicht verfügbar"))) }
                        return
                    }
                    mainHandler.post {
                        registerExtension(value)
                        onStateChanged?.invoke()
                        onDone(Result.success(value))
                    }
                }
            },
            object : GeckoResult.Consumer<Throwable?> {
                override fun accept(value: Throwable?) {
                    mainHandler.post {
                        onDone(Result.failure(value ?: IllegalStateException("Unbekannter Fehler")))
                    }
                }
            }
        )
    }

    fun uninstall(
        context: Context,
        extension: WebExtension,
        onDone: (Result<Unit>) -> Unit
    ) {
        ensureInitialized(context)
        val controller = runtime?.webExtensionController ?: return
        controller.uninstall(extension).accept(
            object : GeckoResult.Consumer<Void?> {
                override fun accept(value: Void?) {
                    mainHandler.post {
                        if (popupExtensionId == extension.id) closePopup()
                        extensions.remove(extension.id)
                        actions.remove(extension.id)
                        onStateChanged?.invoke()
                        onDone(Result.success(Unit))
                    }
                }
            },
            object : GeckoResult.Consumer<Throwable?> {
                override fun accept(value: Throwable?) {
                    mainHandler.post {
                        onDone(Result.failure(value ?: IllegalStateException("Unbekannter Fehler")))
                    }
                }
            }
        )
    }

    fun installFromFile(
        context: Context,
        file: File,
        onDone: (Result<WebExtension>) -> Unit
    ) {
        ensureInitialized(context)
        val controller = runtime?.webExtensionController ?: return
        val uri = Uri.fromFile(file).toString()
        controller.install(uri, WebExtensionController.INSTALLATION_METHOD_FROM_FILE).accept(
            object : GeckoResult.Consumer<WebExtension?> {
                override fun accept(value: WebExtension?) {
                    if (value == null) {
                        mainHandler.post { onDone(Result.failure(IllegalStateException("Erweiterung konnte nicht geladen werden"))) }
                        return
                    }
                    mainHandler.post {
                        registerExtension(value)
                        onStateChanged?.invoke()
                        refreshExtensions()
                        onDone(Result.success(value))
                    }
                }
            },
            object : GeckoResult.Consumer<Throwable?> {
                override fun accept(value: Throwable?) {
                    mainHandler.post {
                        onDone(Result.failure(value ?: IllegalStateException("Unbekannter Fehler")))
                    }
                }
            }
        )
    }

    fun installFromUrl(
        context: Context,
        url: String,
        onDone: (Result<WebExtension>) -> Unit
    ) {
        ensureInitialized(context)
        val controller = runtime?.webExtensionController ?: return
        controller.install(url, WebExtensionController.INSTALLATION_METHOD_MANAGER).accept(
            object : GeckoResult.Consumer<WebExtension?> {
                override fun accept(value: WebExtension?) {
                    if (value == null) {
                        mainHandler.post { onDone(Result.failure(IllegalStateException("Erweiterung konnte nicht geladen werden"))) }
                        return
                    }
                    mainHandler.post {
                        registerExtension(value)
                        onStateChanged?.invoke()
                        refreshExtensions()
                        onDone(Result.success(value))
                    }
                }
            },
            object : GeckoResult.Consumer<Throwable?> {
                override fun accept(value: Throwable?) {
                    mainHandler.post {
                        onDone(Result.failure(value ?: IllegalStateException("Unbekannter Fehler")))
                    }
                }
            }
        )
    }
}
