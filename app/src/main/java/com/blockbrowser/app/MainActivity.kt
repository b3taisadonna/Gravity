package com.blockbrowser.app

import android.app.Dialog
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.net.Uri
import android.net.VpnService
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import com.blockbrowser.app.audio.SoundCloudPlaybackService
import com.blockbrowser.app.browser.AdBlockManager
import com.blockbrowser.app.browser.BlockingWebViewClient
import com.blockbrowser.app.browser.BrowserTab
import com.blockbrowser.app.browser.EnginePage
import com.blockbrowser.app.browser.GeckoEngine
import com.blockbrowser.app.browser.GeckoEnginePage
import com.blockbrowser.app.browser.WebViewEnginePage
import com.blockbrowser.app.data.DownloadRecord
import com.blockbrowser.app.data.DownloadsManager
import com.blockbrowser.app.data.FavoriteItem
import com.blockbrowser.app.data.BrowserTask
import com.blockbrowser.app.data.FavoritesManager
import com.blockbrowser.app.data.HistoryItem
import com.blockbrowser.app.data.HistoryManager
import com.blockbrowser.app.data.SpeedDialManager
import com.blockbrowser.app.data.TaskManager
import com.blockbrowser.app.data.TaskTab
import com.blockbrowser.app.databinding.ActivityMainBinding
import com.blockbrowser.app.databinding.DialogBrowserMenuBinding
import com.blockbrowser.app.databinding.DialogDevtoolsBinding
import com.blockbrowser.app.databinding.DialogDownloadsBinding
import com.blockbrowser.app.databinding.DialogExtensionDetailsBinding
import com.blockbrowser.app.databinding.DialogExtensionWebviewBinding
import com.blockbrowser.app.databinding.DialogExtensionsBinding
import com.blockbrowser.app.databinding.DialogFavoritesBinding
import com.blockbrowser.app.databinding.DialogHistoryBinding
import com.blockbrowser.app.databinding.DialogSettingsBinding
import com.blockbrowser.app.databinding.DialogSourceViewerBinding
import com.blockbrowser.app.devtools.ConsoleMessageItem
import com.blockbrowser.app.devtools.DevToolsManager
import com.blockbrowser.app.devtools.UserAgentManager
import com.blockbrowser.app.devtools.UserAgentMode
import com.blockbrowser.app.extensions.ExtensionManager
import com.blockbrowser.app.extensions.GeckoExtensions
import com.blockbrowser.app.extensions.InstalledXpiExtension
import com.blockbrowser.app.extensions.WebExtensionBridge
import com.blockbrowser.app.extensions.XpiManager
import com.blockbrowser.app.settings.BrowserEngine
import com.blockbrowser.app.settings.SearchEngine
import com.blockbrowser.app.settings.SettingsManager
import com.blockbrowser.app.theme.AppTheme
import com.blockbrowser.app.theme.ThemeManager
import com.blockbrowser.app.ui.BuffyChatController
import com.blockbrowser.app.ui.SidebarPanelController
import com.blockbrowser.app.ui.StartPageController
import com.blockbrowser.app.ui.TvFocus
import com.blockbrowser.app.ui.TaskPanelController
import com.blockbrowser.app.vpn.AdBlockVpnService
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
import com.google.android.material.switchmaterial.SwitchMaterial
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabId: Long = -1
    private var nextTabId: Long = 1
    private var vpnActive = false
    private var appliedThemeName: String = ""
    private var appliedEngineName: String = ""
    private var geckoUnavailable = false
    private var startPageController: StartPageController? = null
    private var taskPanelController: TaskPanelController? = null
    private var suppressTaskSave = false
    private var popupPage: EnginePage? = null
    private var popupOverlay: ViewGroup? = null
    private var extensionPopupOverlay: ViewGroup? = null
    private var extensionPopupView: View? = null
    private var extensionPopupClose: View? = null
    private var buffyChat: BuffyChatController? = null
    private var sidePanelController: SidebarPanelController? = null
    private var soundcloudPage: EnginePage? = null
    private var pendingFilePickerCallback: ((List<Uri>) -> Unit)? = null
    private val isTelevision: Boolean by lazy {
        (getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType ==
            Configuration.UI_MODE_TYPE_TELEVISION
    }

    private val engineCallbacks = object : EnginePage.Callbacks {
        override fun onStateChanged(source: EnginePage, title: String, url: String, loading: Boolean) {
            runOnUiThread {
                val targetTab = tabs.find { it.page === source } ?: return@runOnUiThread
                if (title.isNotBlank()) {
                    targetTab.title = title
                }
                if (url.isNotBlank() && !url.startsWith("about:")) {
                    targetTab.url = url
                }
                if (targetTab.id == activeTabId && !targetTab.isStartPage) {
                    if (!binding.addressBar.hasFocus()) {
                        binding.addressBar.setText(url)
                    }
                    binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
                    if (!loading) {
                        binding.progressBar.progress = 100
                    }
                }
                updateTabStrip()
                if (targetTab.id == activeTabId) {
                    updatePinnedBar()
                    updateFavoriteButton()
                }
            }
        }

        override fun onProgressChanged(source: EnginePage, progress: Int) {
            runOnUiThread {
                val tab = currentTabOrNull() ?: return@runOnUiThread
                if (tab.page !== source || tab.isStartPage) return@runOnUiThread
                binding.progressBar.progress = progress
                binding.progressBar.visibility = if (progress >= 100) View.GONE else View.VISIBLE
            }
        }

        override fun onFavicon(source: EnginePage, icon: Bitmap) {
            runOnUiThread {
                tabs.find { it.page === source }?.favicon = icon
                updateTabStrip()
            }
        }

        override fun onRendererGone(source: EnginePage) {
            runOnUiThread {
                if (source === soundcloudPage) {
                    if (::binding.isInitialized) {
                        runCatching { (source.view.parent as? ViewGroup)?.removeView(source.view) }
                    }
                    runCatching { source.destroy() }
                    soundcloudPage = null
                    if (::binding.isInitialized && binding.soundcloudPanel.visibility == View.VISIBLE) {
                        showSoundCloudPanel()
                    }
                } else {
                    handleRendererGone(source)
                }
            }
        }

        override fun createPopupPage(source: EnginePage, url: String): EnginePage? {
            return showPopup(source, url)
        }

        override fun onPopupCloseRequested(source: EnginePage) {
            runOnUiThread { if (popupPage === source) closePopup() }
        }

        override fun pickFiles(
            mimeTypes: List<String>,
            multiple: Boolean,
            onResult: (List<Uri>) -> Unit
        ): Boolean {
            val cleanTypes = mimeTypes
                .map { it.substringBefore(';').trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                if (cleanTypes.isEmpty()) {
                    type = "*/*"
                } else if (cleanTypes.size == 1) {
                    type = cleanTypes[0]
                } else {
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, cleanTypes.toTypedArray())
                }
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            pendingFilePickerCallback = onResult
            return runCatching {
                filePickerLauncher.launch(intent)
                true
            }.getOrElse {
                pendingFilePickerCallback = null
                false
            }
        }

        override fun onXpiDownload(source: EnginePage, url: String, fileName: String): Boolean {
            if (!isGeckoMode()) return false
            runOnUiThread { showGeckoXpiInstallPrompt(url, fileName) }
            return true
        }
    }

    private val xpiFilePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            installXpiFromUri(uri)
        }
    }

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = pendingFilePickerCallback
        pendingFilePickerCallback = null
        if (callback == null) return@registerForActivityResult
        val uris = mutableListOf<Uri>()
        if (result.resultCode == RESULT_OK) {
            val data = result.data
            val clip = data?.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i)?.uri?.let { uris.add(it) }
                }
            } else {
                data?.data?.let { uris.add(it) }
            }
        }
        callback(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this) // must run before setContentView
        appliedThemeName = ThemeManager.getSavedTheme(this).name
        appliedEngineName = SettingsManager.getBrowserEngine(this).name
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        TvFocus.install(binding.root)

        AdBlockManager.ensureLoaded(this)
        ExtensionManager.ensureLoaded(this)
        applyRemoteDebugging()
        TaskManager.ensureSeeded(this)
        SpeedDialManager.ensureSeeded(this)

        setupAddressBar()
        setupNavButtons()
        setupExtensionButton()
        setupMenuButton()
        setupSidebar()
        setupSidePanel()
        applySidebarVisibility()
        setupStartPage()
        setupTaskPanel()
        if (isTelevision) {
            binding.tabScroll.isFocusable = false
            listOf(
                binding.backButton,
                binding.forwardButton,
                binding.reloadButton,
                binding.addressBar,
                binding.tabAddButton,
                binding.extensionButton,
                binding.favoriteButton,
                binding.menuButton,
                binding.aiButton
            ).forEach { it.nextFocusDownId = R.id.sidebarTasksButton }
            binding.backButton.nextFocusRightId = R.id.forwardButton
            binding.forwardButton.nextFocusRightId = R.id.reloadButton
            binding.reloadButton.nextFocusRightId = R.id.addressBar
            binding.tabBarAddButton.nextFocusDownId = R.id.addressBar
            binding.tabBarAddButton.nextFocusRightId = R.id.extensionButton
            binding.tabAddButton.nextFocusRightId = R.id.extensionButton
            binding.extensionButton.nextFocusRightId = R.id.favoriteButton
            binding.favoriteButton.nextFocusRightId = R.id.menuButton
            binding.menuButton.nextFocusRightId = R.id.aiButton
        }

        val restoredUrls = savedInstanceState?.getStringArrayList(STATE_TAB_URLS)
        if (!restoredUrls.isNullOrEmpty()) {
            val restoredDesktop = savedInstanceState.getBooleanArray(STATE_TAB_DESKTOP)
            suppressTaskSave = true
            restoredUrls.forEachIndexed { index, url ->
                openNewTab(url, desktopOverride = restoredDesktop?.getOrNull(index))
            }
            suppressTaskSave = false
            val activeIndex = savedInstanceState.getInt(STATE_ACTIVE_INDEX, 0)
            tabs.getOrNull(activeIndex)?.let { showTab(it.id) }
            saveCurrentTabsToActiveTask()
        } else {
            val initialUrl = intent?.dataString?.takeIf { it.isNotBlank() }
            if (initialUrl != null) openNewTab(initialUrl) else restoreActiveTaskTabs()
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_EXTENSIONS, false) == true) {
            showExtensionsDialog()
        }
        scheduleTvHomeFocus(1500)
        scheduleTvHomeFocus(4000)
    }

    /** On Android TV the default focus lands on the tab strip; move it to a visible sidebar button. */
    private fun scheduleTvHomeFocus(delayMs: Long) {
        if (!isTelevision) return
        binding.root.postDelayed({
            if (!isTelevision) return@postDelayed
            val focused = currentFocus
            if (focused == null || focused === binding.tabScroll || focused === binding.tabBarAddButton || focused === binding.root) {
                binding.sidebarHomeButton.requestFocus()
            }
        }, delayMs)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) scheduleTvHomeFocus(1000)
    }

    /** D-pad on Android TV: LEFT leaves the web page, RIGHT enters it from the sidebar. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isTelevision && event.action == KeyEvent.ACTION_DOWN) {
            val focused = currentFocus
            val pageView = currentTabOrNull()?.takeIf { !it.isStartPage }?.page?.view
            if (extensionPopupOverlay != null) {
                val popupView = extensionPopupView
                val popupClose = extensionPopupClose
                if (event.keyCode == KeyEvent.KEYCODE_BACK &&
                    (popupView?.hasFocus() == true || popupClose?.hasFocus() == true)
                ) {
                    GeckoExtensions.closePopup()
                    return true
                }
                if (popupView != null && popupView.hasFocus()) {
                    // Web content in the popup is navigated with Tab, Shift+Tab and Enter.
                    val meta = when (event.keyCode) {
                        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT -> 0
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT -> KeyEvent.META_SHIFT_ON
                        else -> -1
                    }
                    when {
                        meta >= 0 -> {
                            sendSyntheticKey(popupView, KeyEvent.KEYCODE_TAB, meta)
                            return true
                        }
                        event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER -> {
                            sendSyntheticKey(popupView, KeyEvent.KEYCODE_ENTER, 0)
                            return true
                        }
                    }
                } else if (popupView != null && popupClose?.hasFocus() == true) {
                    if (event.keyCode in TV_DIRECTION_KEYS) {
                        popupView.requestFocus()
                        return true
                    }
                } else if (popupView != null) {
                    if (!popupView.requestFocus()) popupClose?.requestFocus()
                    return true
                }
            }
            if (focused == null && event.keyCode in TV_DIRECTION_KEYS) {
                binding.sidebarHomeButton.requestFocus()
                return true
            }
            if (focused === binding.addressBar) {
                if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT &&
                    binding.addressBar.selectionEnd >= binding.addressBar.text.length - 1
                ) {
                    val target = if (binding.extensionButton.visibility == View.VISIBLE) {
                        binding.extensionButton
                    } else {
                        binding.favoriteButton
                    }
                    target.requestFocus()
                    return true
                }
                if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT &&
                    binding.addressBar.selectionStart <= 0
                ) {
                    binding.reloadButton.requestFocus()
                    return true
                }
            }
            if (pageView != null) {
                if (focused === pageView && event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    binding.sidebarHomeButton.requestFocus()
                    return true
                }
                if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && focused !== pageView && isInsideSidebar(focused)) {
                    pageView.requestFocus()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun sendSyntheticKey(target: View, keyCode: Int, metaState: Int) {
        val now = android.os.SystemClock.uptimeMillis()
        target.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, metaState))
        target.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, metaState))
    }

    private fun isInsideSidebar(view: View?): Boolean {
        var current = view
        while (current != null) {
            if (current === binding.sidebar) return true
            current = current.parent as? View
        }
        return false
    }

    private fun focusIfLost(fallback: View) {
        if (!isTelevision) return
        fallback.post {
            val focused = currentFocus
            if (focused == null || !focused.isShown) fallback.requestFocus()
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent?.dataString?.takeIf { it.isNotBlank() }?.let { url ->
            openNewTab(url)
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_EXTENSIONS, false) == true) {
            showExtensionsDialog()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val urls = ArrayList<String>()
        val desktopFlags = BooleanArray(tabs.size)
        var activeIndex = 0
        tabs.forEachIndexed { index, tab ->
            val url = if (tab.isStartPage) SettingsManager.START_PAGE_URL else (tab.page.currentUrl ?: tab.url)
            urls.add(url.takeIf { it.isNotBlank() && !it.startsWith("about:") } ?: SettingsManager.START_PAGE_URL)
            desktopFlags[index] = tab.isDesktopMode
            if (tab.id == activeTabId) activeIndex = index
        }
        outState.putStringArrayList(STATE_TAB_URLS, urls)
        outState.putBooleanArray(STATE_TAB_DESKTOP, desktopFlags)
        outState.putInt(STATE_ACTIVE_INDEX, activeIndex)
    }

    override fun onPause() {
        super.onPause()
        saveCurrentTabsToActiveTask()
        tabs.forEach { tab -> runCatching { tab.page.pause() } }
        popupPage?.let { page -> runCatching { page.pause() } }
        soundcloudPage?.let { page ->
            // Keep SoundCloud playing in the background. The SoundCloud page is not paused.
            SoundCloudPlaybackService.start(this)
            runCatching { page.resume() }
            (page as? GeckoEnginePage)?.setBackgroundKeepAlive(true)
        }
        CookieManager.getInstance().flush()
    }

    override fun onResume() {
        super.onResume()
        if (appliedThemeName != ThemeManager.getSavedTheme(this).name) {
            recreate()
            return
        }
        if (appliedEngineName != SettingsManager.getBrowserEngine(this).name) {
            recreate()
            return
        }
        val jsEnabled = SettingsManager.isJavaScriptEnabled(this)
        val domEnabled = SettingsManager.isDomStorageEnabled(this)
        val pageZoom = SettingsManager.getPageZoom(this)
        tabs.forEach { tab ->
            runCatching {
                tab.page.resume()
                tab.page.setJavaScriptEnabled(jsEnabled)
                tab.page.setDomStorageEnabled(domEnabled)
                tab.page.setPageZoom(pageZoom)
            }
        }
        popupPage?.let { popup ->
            runCatching {
                popup.resume()
                popup.setJavaScriptEnabled(jsEnabled)
                popup.setDomStorageEnabled(domEnabled)
                popup.setPageZoom(pageZoom)
            }
        }
        soundcloudPage?.let { page ->
            (page as? GeckoEnginePage)?.setBackgroundKeepAlive(false)
            runCatching {
                page.resume()
                page.setJavaScriptEnabled(jsEnabled)
                page.setDomStorageEnabled(domEnabled)
            }
        }
        SoundCloudPlaybackService.stop(this)
        if (SettingsManager.pendingWebViewCacheClear) {
            SettingsManager.pendingWebViewCacheClear = false
            tabs.forEach { tab ->
                runCatching { tab.page.clearCacheAndHistory() }
            }
            CookieManager.getInstance().flush()
            updateTabCountBadge()
        }
        startPageController?.refresh()
        applySidebarVisibility()
        updatePinnedBar()
        updateExtensionButton()
    }

    override fun onDestroy() {
        GeckoExtensions.closePopup()
        hideExtensionPopup()
        closePopup()
        soundcloudPage?.let { page ->
            (page as? GeckoEnginePage)?.setBackgroundKeepAlive(false)
            if (::binding.isInitialized) {
                runCatching { (page.view.parent as? ViewGroup)?.removeView(page.view) }
            }
            runCatching { page.destroy() }
        }
        soundcloudPage = null
        SoundCloudPlaybackService.stop(this)
        tabs.forEach { tab ->
            if (::binding.isInitialized) {
                runCatching { binding.webViewContainer.removeView(tab.page.view) }
            }
            runCatching { tab.page.destroy() }
        }
        tabs.clear()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (GeckoExtensions.isPopupOpen() || extensionPopupOverlay != null) {
            GeckoExtensions.closePopup()
            hideExtensionPopup()
            return
        }
        if (popupPage != null) {
            closePopup()
            return
        }
        if (::binding.isInitialized && binding.buffyPanel.visibility == View.VISIBLE) {
            hideBuffyPanel()
            return
        }
        if (sidePanelController?.isOpen == true) {
            sidePanelController?.close()
            focusIfLost(binding.sidebarSettingsButton)
            return
        }
        if (::binding.isInitialized && binding.soundcloudPanel.visibility == View.VISIBLE) {
            hideSoundCloudPanel()
            return
        }
        if (taskPanelController?.isOpen == true) {
            taskPanelController?.close()
            focusIfLost(binding.sidebarTasksButton)
            return
        }
        val tab = currentTabOrNull()
        val page = currentPageOrNull()
        if (tab != null && !tab.isStartPage && page != null && page.canGoBack()) {
            page.goBack()
        } else {
            super.onBackPressed()
        }
    }

    // ---------- Tabs ----------

    private fun openNewTab(
        startUrl: String,
        uaMode: UserAgentMode? = null,
        desktopOverride: Boolean? = null,
        restoreTitle: String? = null
    ): BrowserTab {
        val defaultDesktop = desktopOverride ?: SettingsManager.isDefaultDesktopSite(this)
        val tabUaMode = uaMode ?: SettingsManager.getDefaultUserAgentMode(this)
        val page = createEnginePage(isDesktop = defaultDesktop, uaMode = tabUaMode)
        val isStart = startUrl.isBlank() || startUrl == SettingsManager.START_PAGE_URL
        val tab = BrowserTab(
            id = nextTabId++,
            page = page,
            title = restoreTitle?.takeIf { it.isNotBlank() } ?: "Neuer Tab",
            url = if (isStart) SettingsManager.START_PAGE_URL else startUrl,
            isDesktopMode = defaultDesktop,
            uaMode = tabUaMode,
            isStartPage = isStart
        )
        tabs.add(tab)
        showTab(tab.id)
        if (!isStart) {
            applyTabUserAgent(tab, startUrl, reload = false)
            page.loadUrl(startUrl)
        } else {
            page.visibility = View.GONE
        }
        saveCurrentTabsToActiveTask()
        taskPanelController?.refreshIfOpen()
        updateExtensionButton()
        return tab
    }

    // ---------- Tasks (workspaces) ----------

    private fun restoreActiveTaskTabs() {
        val task = TaskManager.getActiveTask(this)
        if (task != null && task.tabs.isNotEmpty()) {
            loadTaskTabs(task)
        } else {
            openNewTab(SettingsManager.getHomePage(this))
        }
    }

    private fun loadTaskTabs(task: BrowserTask) {
        suppressTaskSave = true
        if (task.tabs.isNotEmpty()) {
            task.tabs.forEach { saved ->
                val url = saved.url.takeIf { it.isNotBlank() } ?: SettingsManager.START_PAGE_URL
                openNewTab(
                    url,
                    uaMode = UserAgentMode.fromId(saved.uaModeId),
                    desktopOverride = saved.isDesktop,
                    restoreTitle = saved.title
                )
            }
            tabs.getOrNull(task.activeTabIndex.coerceIn(0, tabs.lastIndex))?.let { showTab(it.id) }
        } else {
            openNewTab(SettingsManager.getHomePage(this))
        }
        suppressTaskSave = false
    }

    private fun saveCurrentTabsToActiveTask() {
        if (suppressTaskSave || activeTabId == -1L) return
        val taskId = TaskManager.getActiveTaskId(this)
        if (taskId.isBlank()) return
        val savedTabs = tabs.map { tab ->
            val url = if (tab.isStartPage) {
                SettingsManager.START_PAGE_URL
            } else {
                tab.page.currentUrl?.takeIf { it.isNotBlank() && !it.startsWith("about:") } ?: tab.url
            }
            TaskTab(
                url = url,
                title = tab.title,
                isDesktop = tab.isDesktopMode,
                uaModeId = tab.uaMode.id
            )
        }
        val activeIndex = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
        TaskManager.saveTabs(this, taskId, savedTabs, activeIndex)
    }

    private fun switchTask(taskId: String) {
        if (taskId == TaskManager.getActiveTaskId(this)) return
        saveCurrentTabsToActiveTask()
        TaskManager.setActiveTaskId(this, taskId)
        destroyAllTabs()
        val task = TaskManager.getActiveTask(this)
        if (task != null) loadTaskTabs(task) else openNewTab(SettingsManager.getHomePage(this))
        saveCurrentTabsToActiveTask()
        updateTabCountBadge()
        updateFavoriteButton()
        taskPanelController?.refresh()
        Toast.makeText(this, "Task: ${task?.name ?: "Task"}", Toast.LENGTH_SHORT).show()
    }

    private fun createAndSwitchTask(name: String) {
        val task = TaskManager.createTask(this, name)
        switchTask(task.id)
        taskPanelController?.refresh()
    }

    private fun renameTask(taskId: String, name: String) {
        TaskManager.renameTask(this, taskId, name)
        updatePinnedBar()
        taskPanelController?.refresh()
    }

    private fun deleteTask(taskId: String) {
        val wasActive = taskId == TaskManager.getActiveTaskId(this)
        if (!TaskManager.deleteTask(this, taskId)) {
            Toast.makeText(this, "Mindestens ein Task muss bleiben", Toast.LENGTH_SHORT).show()
            return
        }
        if (wasActive) {
            destroyAllTabs()
            val fallback = TaskManager.getActiveTask(this)
            if (fallback != null) loadTaskTabs(fallback) else openNewTab(SettingsManager.getHomePage(this))
            saveCurrentTabsToActiveTask()
            updateTabCountBadge()
            updateFavoriteButton()
        }
        updatePinnedBar()
        taskPanelController?.refresh()
    }

    private fun destroyAllTabs() {
        closePopup()
        tabs.forEach { tab ->
            runCatching { binding.webViewContainer.removeView(tab.page.view) }
            runCatching { tab.page.destroy() }
        }
        tabs.clear()
        activeTabId = -1
    }

    private fun showPopup(source: EnginePage, url: String): EnginePage? {
        closePopup()
        val sourceTab = tabs.find { it.page === source }
        val desktop = sourceTab?.isDesktopMode ?: SettingsManager.isDefaultDesktopSite(this)
        val uaMode = sourceTab?.uaMode ?: SettingsManager.getDefaultUserAgentMode(this)
        val popup = createEnginePage(isDesktop = desktop, uaMode = uaMode, deferGeckoOpen = true)
        val contentRoot = findViewById<ViewGroup>(android.R.id.content)
        if (contentRoot == null) {
            runCatching { popup.destroy() }
            return null
        }
        popup.visibility = View.VISIBLE

        val chromeColor = MaterialColors.getColor(this, R.attr.gravityChrome, Color.DKGRAY)
        val contentColor = MaterialColors.getColor(this, R.attr.gravityContent, Color.BLACK)
        val textColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)

        val overlay = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(contentColor)
            isClickable = true
            elevation = dp(16).toFloat()
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(4), 0)
            setBackgroundColor(chromeColor)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)
            )
        }
        val title = TextView(this).apply {
            text = "Pop-up"
            textSize = 15f
            setTextColor(textColor)
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeButton = ImageButton(this).apply {
            setImageResource(R.drawable.ic_close)
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Pop-up schließen"
            setOnClickListener { closePopup() }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
        }
        header.addView(title)
        header.addView(closeButton)

        val content = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        content.addView(
            popup.view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        column.addView(header)
        column.addView(content)
        overlay.addView(column)
        contentRoot.addView(overlay)

        popupPage = popup
        popupOverlay = overlay
        return popup
    }

    private fun closePopup() {
        val page = popupPage
        val overlay = popupOverlay
        popupPage = null
        popupOverlay = null
        if (page != null) {
            runCatching { (page.view.parent as? ViewGroup)?.removeView(page.view) }
            runCatching { page.destroy() }
        }
        if (overlay != null) {
            runCatching { (overlay.parent as? ViewGroup)?.removeView(overlay) }
        }
    }

    private fun createEnginePage(
        isDesktop: Boolean,
        uaMode: UserAgentMode,
        deferGeckoOpen: Boolean = false,
        keepActiveInBackground: Boolean = false
    ): EnginePage {
        val effectiveUa = UserAgentManager.getEffectiveUserAgent(uaMode, null, isDesktop)
        val initialZoom = if (keepActiveInBackground) 100 else SettingsManager.getPageZoom(this)
        if (SettingsManager.getBrowserEngine(this) == BrowserEngine.GECKO && !geckoUnavailable) {
            try {
                return GeckoEnginePage(
                    this,
                    engineCallbacks,
                    isDesktop,
                    effectiveUa,
                    openImmediately = !deferGeckoOpen,
                    keepActiveInBackground = keepActiveInBackground,
                    initialZoomPercent = initialZoom
                )
            } catch (t: Throwable) {
                geckoUnavailable = true
                Toast.makeText(
                    this,
                    "Gecko nicht verfügbar – System-WebView wird genutzt",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        return WebViewEnginePage(
            this,
            engineCallbacks,
            effectiveUa,
            isDesktop,
            initialZoom
        ) { url, userAgent, contentDisposition, mimetype ->
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimetype)
            if (fileName.endsWith(".xpi", ignoreCase = true) ||
                mimetype == "application/x-xpinstall" ||
                url.endsWith(".xpi", ignoreCase = true)
            ) {
                showXpiDownloadOptionsDialog(url, userAgent, contentDisposition, mimetype, fileName)
            } else {
                DownloadsManager.enqueueDownload(this, url, userAgent, contentDisposition, mimetype)
            }
        }
    }

    private fun showTab(tabId: Long) {
        activeTabId = tabId
        val active = tabs.find { it.id == tabId }
        tabs.forEach { tab ->
            val show = tab.id == tabId && !tab.isStartPage
            if (show) {
                val parent = tab.page.view.parent as? ViewGroup
                if (parent !== binding.webViewContainer) {
                    parent?.removeView(tab.page.view)
                    binding.webViewContainer.addView(
                        tab.page.view,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                }
            }
            tab.page.visibility = if (show) View.VISIBLE else View.GONE
        }
        binding.startPageContainer.root.visibility = if (active?.isStartPage == true) View.VISIBLE else View.GONE
        if (active?.isStartPage == true) {
            binding.progressBar.visibility = View.GONE
            binding.addressBar.setText("")
            startPageController?.refresh()
        } else if (active != null) {
            val url = active.page.currentUrl ?: active.url
            if (!binding.addressBar.hasFocus()) {
                binding.addressBar.setText(url)
            }
        } else {
            binding.addressBar.setText("")
        }
        updateTabCountBadge()
        updateFavoriteButton()
        if (!suppressTaskSave) saveCurrentTabsToActiveTask()
        taskPanelController?.refreshIfOpen()
    }

    private fun closeTab(tabId: Long) {
        val tab = tabs.find { it.id == tabId } ?: return
        binding.webViewContainer.removeView(tab.page.view)
        tab.page.destroy()
        tabs.remove(tab)
        if (tabs.isEmpty()) {
            activeTabId = -1
            openNewTab(SettingsManager.getHomePage(this))
        } else if (activeTabId == tabId) {
            showTab(tabs.last().id)
        }
        updateTabCountBadge()
        saveCurrentTabsToActiveTask()
        taskPanelController?.refreshIfOpen()
    }

    /** Recreates a tab when its engine process crashed, instead of crashing the app. */
    private fun handleRendererGone(crashedPage: EnginePage) {
        val tab = tabs.find { it.page === crashedPage } ?: return
        val wasActive = tab.id == activeTabId
        val fallbackUrl = (crashedPage.currentUrl ?: tab.url).let { url ->
            if (url.isBlank() || url.startsWith("about:")) SettingsManager.getHomePage(this) else url
        }
        if (::binding.isInitialized) {
            runCatching { binding.webViewContainer.removeView(crashedPage.view) }
        }
        runCatching { crashedPage.destroy() }
        tabs.remove(tab)
        if (wasActive) {
            openNewTab(fallbackUrl, uaMode = tab.uaMode, desktopOverride = tab.isDesktopMode)
            Toast.makeText(this, "Seite wurde wiederhergestellt", Toast.LENGTH_SHORT).show()
        } else if (tabs.isEmpty()) {
            openNewTab(SettingsManager.getHomePage(this))
        } else {
            updateTabCountBadge()
        }
        saveCurrentTabsToActiveTask()
        taskPanelController?.refreshIfOpen()
    }

    private fun currentTabOrNull(): BrowserTab? = tabs.find { it.id == activeTabId }

    private fun currentPageOrNull(): EnginePage? = currentTabOrNull()?.page

    private fun updateTabCountBadge() {
        if (!::binding.isInitialized) return
        renderTabStrip()
        updatePinnedBar()
    }

    private fun updateTabStrip() {
        if (::binding.isInitialized) renderTabStrip()
    }

    private fun renderTabStrip() {
        val strip = binding.tabStrip
        strip.removeAllViews()
        val onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
        val primary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.CYAN)
        var activeView: View? = null
        tabs.forEach { tab ->
            val isActive = tab.id == activeTabId
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), 0, dp(6), 0)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    dp(34)
                ).apply {
                    gravity = Gravity.BOTTOM
                    marginEnd = dp(2)
                }
                setBackgroundResource(if (isActive) R.drawable.bg_tab_active else 0)
                isClickable = true
                setOnClickListener { showTab(tab.id) }
            }
            val favicon = tab.favicon
            if (favicon != null) {
                pill.addView(ImageView(this).apply {
                    setImageBitmap(favicon)
                    layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(6) }
                })
            } else if (isActive) {
                pill.addView(View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(primary)
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(6), dp(6)).apply { marginEnd = dp(6) }
                })
            }
            pill.addView(TextView(this).apply {
                text = if (tab.isStartPage) "Neuer Tab" else tab.title.ifBlank { tab.url }
                textSize = 12f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(120)
                setTextColor(onSurface)
                alpha = if (isActive) 1f else 0.65f
            })
            if (tabs.size > 1) {
                pill.addView(TextView(this).apply {
                    text = "✕"
                    textSize = 10f
                    setTextColor(onSurface)
                    alpha = 0.6f
                    setPadding(dp(7), dp(4), dp(2), dp(4))
                    setOnClickListener { closeTab(tab.id) }
                })
            }
            strip.addView(pill)
            if (isActive) activeView = pill
        }
        val target = activeView
        if (target != null) {
            binding.tabScroll.post {
                binding.tabScroll.smoothScrollTo((target.left - dp(16)).coerceAtLeast(0), 0)
            }
        }
    }

    private fun updatePinnedBar() {
        if (!::binding.isInitialized) return
        val task = TaskManager.getActiveTask(this)
        val tab = currentTabOrNull()
        binding.taskBarTitle.text = task?.name ?: "Allgemein"
        binding.taskBarPage.text = when {
            tab == null -> "Speed Dial"
            tab.isStartPage -> "Speed Dial"
            else -> tab.title.ifBlank { tab.url }
        }
    }

    private fun updateFavoriteButton() {
        if (!::binding.isInitialized) return
        val tab = currentTabOrNull()
        val url = if (tab == null || tab.isStartPage) "" else (tab.page.currentUrl ?: tab.url)
        val isFav = url.isNotBlank() && FavoritesManager.isFavorite(this, url)
        val pink = MaterialColors.getColor(this, R.attr.gravityPink, Color.RED)
        val onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
        binding.favoriteButton.setImageTintList(ColorStateList.valueOf(if (isFav) pink else onSurface))
    }

    private fun showTabSwitcher() {
        val names = tabs.map { "${it.title} — ${it.url}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Tabs (${tabs.size})")
            .setItems(names) { _, which -> showTab(tabs[which].id) }
            .setNeutralButton("Tab schließen") { _, _ ->
                currentTabOrNull()?.let { closeTab(it.id) }
            }
            .setPositiveButton("Neuer Tab") { _, _ -> openNewTab(SettingsManager.getHomePage(this)) }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    // ---------- Address bar / navigation ----------

    private fun setupAddressBar() {
        binding.addressBar.setOnEditorActionListener { _, actionId, event ->
            val isGo = actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER)
            if (isGo) {
                navigateTo(binding.addressBar.text.toString())
                true
            } else false
        }
    }

    private fun navigateTo(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return
        val tab = currentTabOrNull() ?: return
        if (trimmed == SettingsManager.START_PAGE_URL) {
            tab.isStartPage = true
            tab.url = SettingsManager.START_PAGE_URL
            tab.title = "Neuer Tab"
            showTab(tab.id)
            return
        }
        val url = normalizeToUrl(trimmed)
        val wasStartPage = tab.isStartPage
        tab.isStartPage = false
        tab.url = url
        applyTabUserAgent(tab, url, reload = false)
        if (wasStartPage) {
            showTab(tab.id)
            binding.addressBar.setText(url)
        }
        tab.page.loadUrl(url)
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
        currentFocus?.let { imm?.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    private fun normalizeToUrl(input: String): String {
        val trimmed = input.trim()
        val looksLikeUrl = trimmed.contains(".") && !trimmed.contains(" ")
        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            looksLikeUrl -> "https://$trimmed"
            else -> SettingsManager.buildSearchUrl(this, trimmed)
        }
    }

    private fun setupNavButtons() {
        binding.backButton.setOnClickListener {
            currentPageOrNull()?.let { if (it.canGoBack()) it.goBack() }
        }
        binding.forwardButton.setOnClickListener {
            currentPageOrNull()?.let { if (it.canGoForward()) it.goForward() }
        }
        binding.reloadButton.setOnClickListener {
            currentPageOrNull()?.reload()
        }
        binding.tabAddButton.setOnClickListener {
            openNewTab(SettingsManager.getHomePage(this))
        }
        binding.tabBarAddButton.setOnClickListener {
            openNewTab(SettingsManager.getHomePage(this))
        }
        binding.favoriteButton.setOnClickListener {
            toggleCurrentFavorite()
            updateFavoriteButton()
        }
    }

    private fun setupSidebar() {
        binding.sidebarTasksButton.setOnClickListener { toggleTaskPanel() }
        binding.sidebarHomeButton.setOnClickListener { openStartPageTab() }
        binding.sidebarSoundcloudButton.setOnClickListener { toggleSoundCloudPanel() }
        binding.soundcloudCloseButton.setOnClickListener { hideSoundCloudPanel() }
        buffyChat = BuffyChatController(
            activity = this,
            panel = binding.buffyPanel,
            messagesLayout = binding.buffyMessages,
            scrollView = binding.buffyMessagesScroll,
            inputField = binding.buffyInput,
            sendButton = binding.buffySendButton,
            closeButton = binding.buffyCloseButton,
            newChatButton = binding.buffyNewChatButton,
            statusView = binding.buffyStatus,
            suggestionsLayout = binding.buffySuggestions,
            pageContext = {
                val tab = currentTabOrNull()
                val url = tab?.page?.currentUrl ?: tab?.url.orEmpty()
                val title = tab?.page?.currentTitle ?: tab?.title.orEmpty()
                when {
                    tab == null || tab.isStartPage || url.isBlank() -> ""
                    title.isBlank() -> url
                    else -> "$title ($url)"
                }
            },
            onClose = { hideBuffyPanel() }
        )
        binding.sidebarBuffyButton.setOnClickListener { toggleBuffyPanel() }
        binding.aiButton.setOnClickListener { toggleBuffyPanel() }
        binding.sidebarFavoritesButton.setOnClickListener { showFavoritesDialog() }
        binding.sidebarHistoryButton.setOnClickListener { showHistoryDialog() }
        binding.sidebarExtensionsButton.setOnClickListener { showExtensionsDialog() }
        binding.sidebarSettingsButton.setOnClickListener {
            toggleSidePanel(SidebarPanelController.Page.SETTINGS)
        }
        binding.sidebarSettingsButton.setOnLongClickListener {
            toggleSidePanel(SidebarPanelController.Page.SETUP)
            true
        }
        binding.sidebarMenuButton.setOnClickListener { showChromeMenu() }
        // D-pad right from the sidebar goes to the first Speed Dial tile on the start page.
        listOf(
            binding.sidebarTasksButton,
            binding.sidebarHomeButton,
            binding.sidebarSoundcloudButton,
            binding.sidebarBuffyButton,
            binding.sidebarFavoritesButton,
            binding.sidebarHistoryButton,
            binding.sidebarExtensionsButton,
            binding.sidebarSettingsButton,
            binding.sidebarMenuButton
        ).forEach { it.nextFocusRightId = R.id.speedDialFirstTile }
    }

    private enum class Panel { BUFFY, TASKS, SOUNDCLOUD, SIDE }

    /** Only one side panel is open at a time. */
    private fun closeAllPanels(keep: Panel? = null) {
        if (keep != Panel.BUFFY) hideBuffyPanel()
        if (keep != Panel.TASKS) taskPanelController?.close()
        if (keep != Panel.SOUNDCLOUD && binding.soundcloudPanel.visibility == View.VISIBLE) {
            hideSoundCloudPanel()
        }
        if (keep != Panel.SIDE) sidePanelController?.close()
    }

    private fun toggleTaskPanel() {
        val controller = taskPanelController ?: return
        if (controller.isOpen) {
            controller.close()
            focusIfLost(binding.sidebarTasksButton)
            return
        }
        closeAllPanels(Panel.TASKS)
        controller.open()
        if (isTelevision) {
            binding.taskPanelCloseButton.post { binding.taskPanelCloseButton.requestFocus() }
        }
    }

    private fun toggleSidePanel(page: SidebarPanelController.Page) {
        val controller = sidePanelController ?: return
        if (controller.currentPage == page) {
            controller.close()
            focusIfLost(binding.sidebarSettingsButton)
            return
        }
        closeAllPanels(Panel.SIDE)
        controller.open(page)
        if (isTelevision) {
            binding.sidePanelCloseButton.post { binding.sidePanelCloseButton.requestFocus() }
        }
    }

    private fun setupSidePanel() {
        sidePanelController = SidebarPanelController(
            activity = this,
            scrim = binding.sidePanelScrim,
            panel = binding.sidePanel,
            titleView = binding.sidePanelTitle,
            content = binding.sidePanelContent,
            closeButton = binding.sidePanelCloseButton,
            callbacks = object : SidebarPanelController.Callbacks {
                override fun applySidebar() = applySidebarVisibility()
                override fun openAllSettings() {
                    startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                }
                override fun openExtensions() = showExtensionsDialog()
                override fun openBuffy() = showBuffyPanel()
                override fun setAdBlockEnabled(enabled: Boolean) {
                    AdBlockManager.isEnabled = enabled
                    currentPageOrNull()?.reload()
                }
                override fun isAdBlockEnabled(): Boolean = AdBlockManager.isEnabled
                override fun setVpnEnabled(enabled: Boolean) {
                    if (enabled != vpnActive) toggleSystemVpn()
                }
                override fun isVpnActive(): Boolean = vpnActive
                override fun clearBrowsingData() = clearAllBrowsingData()
                override fun selectTheme(theme: AppTheme) {
                    ThemeManager.selectTheme(this@MainActivity, theme)
                }
            }
        )
    }

    private fun applySidebarVisibility() {
        val sidebarVisible = SettingsManager.isSidebarVisible(this)
        binding.sidebar.visibility = if (sidebarVisible) View.VISIBLE else View.GONE
        val tools = listOf(
            "tasks" to binding.sidebarTasksButton,
            "home" to binding.sidebarHomeButton,
            "soundcloud" to binding.sidebarSoundcloudButton,
            "buffy" to binding.sidebarBuffyButton,
            "favorites" to binding.sidebarFavoritesButton,
            "history" to binding.sidebarHistoryButton,
            "extensions" to binding.sidebarExtensionsButton,
            "settings" to binding.sidebarSettingsButton
        )
        tools.forEach { (id, view) ->
            view.visibility = if (sidebarVisible && SettingsManager.isSidebarToolVisible(this, id)) {
                View.VISIBLE
            } else {
                View.GONE
            }
        }
    }

    private fun clearAllBrowsingData() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        GeckoEngine.clearDataIfRunning()
        HistoryManager.clear(this)
        SettingsManager.pendingWebViewCacheClear = true
        Toast.makeText(this, R.string.settings_clear_data_success, Toast.LENGTH_SHORT).show()
    }

    private fun toggleBuffyPanel() {
        if (binding.buffyPanel.visibility == View.VISIBLE) hideBuffyPanel() else showBuffyPanel()
    }

    /** Docks a side panel next to the sidebar rail and gives it the full body width. */
    private fun setDockPanel(panel: View, open: Boolean) {
        panel.visibility = if (open) View.VISIBLE else View.GONE
        val panelParams = panel.layoutParams as LinearLayout.LayoutParams
        panelParams.weight = if (open) 1f else 0f
        panel.layoutParams = panelParams
        val contentParams = binding.contentFrame.layoutParams as LinearLayout.LayoutParams
        contentParams.weight = if (open) 0f else 1f
        binding.contentFrame.layoutParams = contentParams
    }

    private fun showBuffyPanel() {
        closeAllPanels(Panel.BUFFY)
        setDockPanel(binding.buffyPanel, true)
        buffyChat?.onShown()
        if (isTelevision) {
            binding.buffyInput.post { binding.buffyInput.requestFocus() }
        }
    }

    private fun hideBuffyPanel() {
        setDockPanel(binding.buffyPanel, false)
        focusIfLost(binding.sidebarBuffyButton)
    }

    private fun openStartPageTab() {
        val current = currentTabOrNull()
        if (current != null && current.isStartPage) {
            startPageController?.scrollToTop()
            return
        }
        openNewTab(SettingsManager.START_PAGE_URL)
    }

    private fun toggleSoundCloudPanel() {
        if (binding.soundcloudPanel.visibility == View.VISIBLE) {
            hideSoundCloudPanel()
        } else {
            showSoundCloudPanel()
        }
    }

    private fun showSoundCloudPanel() {
        closeAllPanels(Panel.SOUNDCLOUD)
        var page = soundcloudPage
        if (page == null) {
            // Use the real browser engine (Gecko), so Google sign-in and pop-ups work.
            page = createEnginePage(
                isDesktop = false,
                uaMode = SettingsManager.getDefaultUserAgentMode(this),
                keepActiveInBackground = true
            )
            // The GeckoView lives directly in bodyContainer (behind the UI), so hiding
            // the SoundCloud panel does not detach it or destroy its surface. That keeps
            // Gecko's session active and JavaScript (the SoundCloud player) running.
            val hostParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            // Dark background behind the SoundCloud page (visible while loading and around content).
            page.view.setBackgroundColor(android.graphics.Color.rgb(18, 18, 18))
            page.view.isFocusable = true
            page.view.isFocusableInTouchMode = true
            binding.bodyContainer.addView(page.view, 0, hostParams)
            // Follow the real panel area: depends on sidebar visibility and header height.
            binding.soundcloudWebContainer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                if (binding.soundcloudPanel.visibility == View.VISIBLE) {
                    updateSoundCloudHostBounds(page)
                }
            }
            soundcloudPage = page
            page.loadUrl("https://soundcloud.com")
        }
        setDockPanel(binding.soundcloudPanel, true)
        page.view.post { updateSoundCloudHostBounds(page) }
        page.view.alpha = 1f
        page.view.setOnTouchListener(null)
        page.view.isFocusable = true
        page.view.isFocusableInTouchMode = true
        page.visibility = View.VISIBLE
        page.resume()
        if (isTelevision) {
            binding.soundcloudCloseButton.post { binding.soundcloudCloseButton.requestFocus() }
        }
    }

    /** Places the SoundCloud view exactly over the panel's page area (below header, right of sidebar). */
    private fun updateSoundCloudHostBounds(page: EnginePage) {
        val container = binding.soundcloudWebContainer
        if (container.width <= 0 || container.height <= 0) return
        val containerLoc = IntArray(2)
        val hostLoc = IntArray(2)
        container.getLocationInWindow(containerLoc)
        binding.bodyContainer.getLocationInWindow(hostLoc)
        val params = page.view.layoutParams as? FrameLayout.LayoutParams ?: return
        val left = (containerLoc[0] - hostLoc[0]).coerceAtLeast(0)
        val top = (containerLoc[1] - hostLoc[1]).coerceAtLeast(0)
        if (params.leftMargin != left || params.topMargin != top) {
            params.leftMargin = left
            params.topMargin = top
            page.view.layoutParams = params
        }
    }

    private fun hideSoundCloudPanel() {
        // Only hide the panel. The GeckoView stays attached, visible and full-size behind
        // the UI (transparent, no touch), so its surface is never destroyed and SoundCloud
        // playback continues after collapsing the sidebar.
        setDockPanel(binding.soundcloudPanel, false)
        soundcloudPage?.let { page ->
            page.view.alpha = 0f
            page.view.setOnTouchListener { _, _ -> true }
            page.view.isFocusable = false
            page.view.isFocusableInTouchMode = false
            runCatching { page.resume() }
        }
        focusIfLost(binding.sidebarSoundcloudButton)
    }

    private fun setupStartPage() {
        startPageController = StartPageController(this, binding.root) { input ->
            navigateTo(input)
        }
    }

    private fun setupTaskPanel() {
        taskPanelController = TaskPanelController(
            this,
            binding.taskPanelScrim,
            binding.taskPanel,
            binding.taskPanelContent,
            binding.taskPanelCloseButton,
            object : TaskPanelController.Callbacks {
                override fun getActiveTaskId(): String = TaskManager.getActiveTaskId(this@MainActivity)
                override fun getCurrentTabs(): List<Pair<String, String>> = tabs.map { tab ->
                    val url = if (tab.isStartPage) {
                        SettingsManager.START_PAGE_URL
                    } else {
                        tab.page.currentUrl?.takeIf { it.isNotBlank() } ?: tab.url
                    }
                    tab.title.ifBlank { url } to url
                }
                override fun getActiveTabIndex(): Int =
                    tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
                override fun onSwitchTask(taskId: String) { switchTask(taskId) }
                override fun onCreateTask(name: String) { createAndSwitchTask(name) }
                override fun onRenameTask(taskId: String, name: String) { renameTask(taskId, name) }
                override fun onDeleteTask(taskId: String) { deleteTask(taskId) }
                override fun onSelectTab(index: Int) {
                    tabs.getOrNull(index)?.let { showTab(it.id) }
                    taskPanelController?.close()
                }
            }
        )
        binding.taskPanelCloseButton.setOnClickListener { taskPanelController?.close() }
        binding.taskPanelScrim.setOnClickListener { taskPanelController?.close() }
    }

    private fun toggleCurrentFavorite() {
        val currentTab = currentTabOrNull() ?: return
        val url = currentTab.page.currentUrl ?: currentTab.url
        if (currentTab.isStartPage || url.isBlank() || url.startsWith("about:")) {
            Toast.makeText(this, "Keine gültige Seite zum Speichern", Toast.LENGTH_SHORT).show()
            return
        }
        val title = currentTab.page.currentTitle ?: currentTab.title
        if (FavoritesManager.isFavorite(this, url)) {
            FavoritesManager.removeByUrl(this, url)
            Toast.makeText(this, R.string.favorites_removed, Toast.LENGTH_SHORT).show()
        } else {
            FavoritesManager.add(this, title, url)
            Toast.makeText(this, R.string.favorites_added, Toast.LENGTH_SHORT).show()
        }
    }

    private fun translateCurrentPage() {
        val tab = currentTabOrNull() ?: return
        val currentUrl = tab.page.currentUrl ?: tab.url
        if (tab.isStartPage || currentUrl.isBlank() || currentUrl.startsWith("about:")) {
            Toast.makeText(this, "Keine Seite zum Übersetzen geöffnet", Toast.LENGTH_SHORT).show()
            return
        }
        if (currentUrl.contains("translate.google.com")) {
            tab.page.reload()
            return
        }
        val translateUrl = "https://translate.google.com/translate?sl=auto&tl=de&u=${Uri.encode(currentUrl)}"
        applyTabUserAgent(tab, translateUrl, reload = false)
        tab.page.loadUrl(translateUrl)
        Toast.makeText(this, "Seite wird auf Deutsch übersetzt…", Toast.LENGTH_SHORT).show()
    }

    private fun openCurrentUrlWithExternalApp() {
        val tab = currentTabOrNull() ?: return
        val currentUrl = tab.page.currentUrl ?: tab.url
        if (tab.isStartPage || currentUrl.isBlank() || currentUrl.startsWith("about:")) {
            Toast.makeText(this, "Keine gültige URL zum Öffnen", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching {
            startActivity(Intent.createChooser(intent, "Seite öffnen mit…"))
        }.onFailure {
            Toast.makeText(this, "Keine passende App gefunden", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- User-Agent handling ----------

    private fun applyTabUserAgent(tab: BrowserTab, targetUrl: String? = null, reload: Boolean = false) {
        val url = targetUrl ?: tab.page.currentUrl ?: tab.url
        val effectiveUa = UserAgentManager.getEffectiveUserAgent(tab.uaMode, url, tab.isDesktopMode)
        tab.page.applyUserAgent(effectiveUa, tab.isDesktopMode)
        if (reload) {
            tab.page.reload()
        }
    }

    private fun toggleDesktopMode() {
        val tab = currentTabOrNull() ?: return
        tab.isDesktopMode = !tab.isDesktopMode
        applyTabUserAgent(tab, reload = true)
        val msg = if (tab.isDesktopMode) "Desktop-Website aktiviert" else "Mobile Website aktiviert"
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    // ---------- Page zoom ----------

    private fun showPageZoomPicker() {
        val options = SettingsManager.PAGE_ZOOM_OPTIONS
        val labels = options.map { "$it %" }.toTypedArray()
        val current = options.indexOf(SettingsManager.getPageZoom(this)).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Seitenzoom (Auflösung)")
            .setSingleChoiceItems(labels, current) { dialog, which ->
                applyPageZoom(options[which])
                dialog.dismiss()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun applyPageZoom(percent: Int) {
        SettingsManager.setPageZoom(this, percent)
        tabs.forEach { tab -> runCatching { tab.page.setPageZoom(percent) } }
        popupPage?.let { page -> runCatching { page.setPageZoom(percent) } }
        Toast.makeText(this, "Seitenzoom $percent %", Toast.LENGTH_SHORT).show()
    }

    // ---------- Chrome-style overflow menu (bottom sheet) ----------

    private fun setupMenuButton() {
        binding.menuButton.setOnClickListener { showChromeMenu() }
    }

    private fun showChromeMenu() {
        val sheetBinding = DialogBrowserMenuBinding.inflate(layoutInflater)
        val dialog: Dialog = if (isTelevision) {
            // A bottom sheet is hard to scroll with a remote; use a full-screen scrollable menu on TV.
            sheetBinding.root.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen).apply {
                setContentView(sheetBinding.root)
            }
        } else {
            BottomSheetDialog(this).apply { setContentView(sheetBinding.root) }
        }
        val container = sheetBinding.menuContainer

        val currentTab = currentTabOrNull()
        val currentUrl = currentTab?.page?.currentUrl ?: currentTab?.url.orEmpty()

        fun closeThen(action: () -> Unit) {
            dialog.dismiss()
            action()
        }

        addMenuAction(container, R.drawable.ic_add, "Neuer Tab") {
            closeThen { openNewTab(SettingsManager.getHomePage(this)) }
        }
        addMenuAction(container, R.drawable.ic_layers, "Tasks & Arbeitsbereiche") {
            closeThen { toggleTaskPanel() }
        }
        addMenuAction(container, R.drawable.ic_buffy, "Buffy KI-Chat") {
            closeThen { showBuffyPanel() }
        }
        addMenuAction(container, R.drawable.ic_tabs, "Seitenleiste einrichten") {
            closeThen { toggleSidePanel(SidebarPanelController.Page.SETUP) }
        }
        addMenuAction(container, R.drawable.ic_settings, "Schnelleinstellungen") {
            closeThen { toggleSidePanel(SidebarPanelController.Page.SETTINGS) }
        }
        addMenuAction(container, R.drawable.ic_home, "Speed Dial") {
            closeThen { openStartPageTab() }
        }
        if (currentUrl.lowercase().contains("addons.mozilla.org")) {
            addMenuAction(container, R.drawable.ic_extension, "Auf Firefox-Erkennung schalten") {
                closeThen {
                    currentTab?.uaMode = UserAgentMode.FIREFOX_DESKTOP
                    currentTab?.let { applyTabUserAgent(it, reload = true) }
                    Toast.makeText(this, "Firefox User-Agent aktiv", Toast.LENGTH_SHORT).show()
                }
            }
        }
        addMenuAction(container, R.drawable.ic_history, getString(R.string.menu_history)) {
            closeThen { showHistoryDialog() }
        }
        addMenuAction(container, R.drawable.ic_download, getString(R.string.menu_downloads)) {
            closeThen { showDownloadsDialog() }
        }
        addMenuAction(container, R.drawable.ic_star, getString(R.string.menu_favorites)) {
            closeThen { showFavoritesDialog() }
        }
        addMenuAction(container, R.drawable.ic_extension, getString(R.string.menu_extensions)) {
            closeThen { showExtensionsDialog() }
        }
        addMenuAction(container, R.drawable.ic_tabs, "${getString(R.string.menu_tabs)} (${tabs.size})") {
            closeThen { showTabSwitcher() }
        }
        addMenuAction(container, R.drawable.ic_translate, "Seite übersetzen") {
            closeThen { translateCurrentPage() }
        }
        addMenuAction(container, R.drawable.ic_arrow_forward, getString(R.string.action_forward)) {
            closeThen {
                currentPageOrNull()?.let { if (it.canGoForward()) it.goForward() }
            }
        }
        addMenuAction(container, R.drawable.ic_open_in_new, getString(R.string.menu_open_with)) {
            closeThen { openCurrentUrlWithExternalApp() }
        }

        addMenuDivider(container)

        val isDesktop = currentTab?.isDesktopMode == true
        addMenuSwitch(container, R.drawable.ic_desktop, getString(R.string.menu_desktop_site), isDesktop) { checked ->
            closeThen { if (checked != (currentTab?.isDesktopMode == true)) toggleDesktopMode() }
        }
        addMenuAction(container, R.drawable.ic_search, "Seitenzoom (${SettingsManager.getPageZoom(this)} %)") {
            closeThen { showPageZoomPicker() }
        }
        addMenuSwitch(container, R.drawable.ic_shield, "Werbeblocker (im Browser)", AdBlockManager.isEnabled) { checked ->
            closeThen { if (checked != AdBlockManager.isEnabled) toggleInPageAdBlock() }
        }
        addMenuSwitch(container, R.drawable.ic_shield, "System-VPN Ad-Block", vpnActive) { checked ->
            closeThen { if (checked != vpnActive) toggleSystemVpn() }
        }

        addMenuDivider(container)

        addMenuAction(container, R.drawable.ic_code, getString(R.string.menu_devtools)) {
            closeThen { showDevToolsDialog() }
        }
        addMenuAction(container, R.drawable.ic_palette, "Design wählen") {
            closeThen { showThemePicker() }
        }
        addMenuAction(container, R.drawable.ic_settings, getString(R.string.menu_settings)) {
            closeThen { startActivity(Intent(this, SettingsActivity::class.java)) }
        }

        dialog.show()
        if (isTelevision) {
            dialog.window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            dialog.window?.setBackgroundDrawableResource(android.R.color.black)
        }
        dialog.window?.let { TvFocus.install(it.decorView) }
    }

    private fun addMenuAction(container: LinearLayout, iconRes: Int, label: String, onClick: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(20), dp(8), dp(20), dp(8))
            isClickable = true
            isFocusable = true
            setBackgroundResource(selectableBackgroundRes())
            setOnClickListener { onClick() }
        }
        row.addView(menuIcon(iconRes))
        row.addView(TextView(this).apply {
            text = label
            textSize = 16f
            setTextColor(onSurfaceColor())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        container.addView(row)
    }

    private fun addMenuSwitch(
        container: LinearLayout,
        iconRes: Int,
        label: String,
        checked: Boolean,
        onChange: (Boolean) -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        row.addView(menuIcon(iconRes))
        row.addView(TextView(this).apply {
            text = label
            textSize = 16f
            setTextColor(onSurfaceColor())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val sw = SwitchMaterial(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, value -> onChange(value) }
        }
        row.addView(sw)
        container.addView(row)
    }

    private fun menuIcon(iconRes: Int): ImageView = ImageView(this).apply {
        setImageResource(iconRes)
        layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(20) }
    }

    private fun addMenuDivider(container: LinearLayout) {
        val divider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(6)
                bottomMargin = dp(6)
            }
            setBackgroundColor(ColorUtils.setAlphaComponent(onSurfaceColor(), 32))
        }
        container.addView(divider)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun onSurfaceColor(): Int =
        MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.DKGRAY)

    private fun selectableBackgroundRes(): Int {
        val tv = android.util.TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        return tv.resourceId
    }

    // ---------- Firefox-style Extension Details & Options Dialog ----------

    private fun showExtensionDetailDialog(ext: InstalledXpiExtension) {
        val detailBinding = DialogExtensionDetailsBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setView(detailBinding.root)
            .setPositiveButton("Schließen", null)
            .create()

        detailBinding.detailExtName.text = ext.name
        detailBinding.detailExtVersion.text = "v${ext.version}"
        detailBinding.detailExtAuthor.text = "von ${ext.author}"
        detailBinding.detailExtDescription.text = ext.description.ifBlank { "Firefox WebExtension Add-on" }
        detailBinding.detailSwitchEnabled.isChecked = ext.enabled

        detailBinding.detailSwitchEnabled.setOnCheckedChangeListener { _, isChecked ->
            XpiManager.setEnabled(this, ext.id, isChecked)
            currentPageOrNull()?.reload()
        }

        // Popup Button (e.g. Proton Pass Login / Vault)
        val extDir = File(filesDir, "xpi_extensions/${ext.id}")
        val popupFile = ext.popupPagePath?.let { File(it) } ?: File(extDir, "popup.html").takeIf { it.exists() }
        if (popupFile != null && popupFile.exists()) {
            detailBinding.btnOpenExtPopup.visibility = View.VISIBLE
            detailBinding.btnOpenExtPopup.setOnClickListener {
                showExtensionHtmlPage("${ext.name} (Popup)", popupFile.absolutePath, ext)
            }
        } else {
            detailBinding.btnOpenExtPopup.visibility = View.GONE
        }

        // Options UI button (e.g. AdGuard options / filter rules)
        val optionsFile = ext.optionsPagePath?.let { File(it) } ?: File(extDir, "options.html").takeIf { it.exists() } ?: File(extDir, "settings.html").takeIf { it.exists() }
        if (optionsFile != null && optionsFile.exists()) {
            detailBinding.btnOpenExtOptionsUi.visibility = View.VISIBLE
            detailBinding.btnOpenExtOptionsUi.setOnClickListener {
                showExtensionHtmlPage("${ext.name} (Einstellungen)", optionsFile.absolutePath, ext)
            }
        } else {
            detailBinding.btnOpenExtOptionsUi.visibility = View.GONE
        }

        // Matches / Website Access
        val matchesText = if (ext.matches.any { it == "*" || it == "<all_urls>" }) {
            "● Auf allen Webseiten aktiv"
        } else {
            "● Aktiv auf: ${ext.matches.joinToString(", ")}"
        }
        detailBinding.detailExtMatches.text = matchesText

        // Permissions
        if (ext.permissions.isNotEmpty()) {
            detailBinding.detailExtPermissions.text = ext.permissions.joinToString("\n") { "• $it" }
        } else {
            detailBinding.detailExtPermissions.text = "Keine speziellen Berechtigungen erforderlich"
        }

        // Uninstall
        detailBinding.btnDetailUninstall.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Erweiterung deinstallieren")
                .setMessage("Möchten Sie \"${ext.name}\" wirklich entfernen?")
                .setPositiveButton("Deinstallieren") { _, _ ->
                    XpiManager.uninstall(this, ext.id)
                    dialog.dismiss()
                    Toast.makeText(this, "Erweiterung \"${ext.name}\" deinstalliert", Toast.LENGTH_SHORT).show()
                    currentPageOrNull()?.reload()
                }
                .setNegativeButton("Abbrechen", null)
                .show()
        }

        dialog.show()
    }

    // ---------- Interactive Extension WebView Runner (Proton Pass / AdGuard) ----------

    private fun showExtensionHtmlPage(title: String, filePath: String, ext: InstalledXpiExtension) {
        val file = File(filePath)
        if (!file.exists()) {
            Toast.makeText(this, "Erweiterungs-Datei nicht gefunden: ${file.name}", Toast.LENGTH_SHORT).show()
            return
        }

        val pageBinding = DialogExtensionWebviewBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setView(pageBinding.root)
            .create()

        pageBinding.textExtWebviewTitle.text = title
        pageBinding.btnCloseExtWebview.setOnClickListener {
            dialog.dismiss()
            currentPageOrNull()?.reload()
        }

        val extWebView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.allowFileAccessFromFileURLs = true
            settings.allowUniversalAccessFromFileURLs = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false

            // Bridge providing WebExtensions API (browser.storage.local, browser.runtime, etc.)
            addJavascriptInterface(WebExtensionBridge(this@MainActivity, ext) { openUrl ->
                runOnUiThread {
                    dialog.dismiss()
                    openNewTab(openUrl)
                }
            }, "AndroidWebExt")

            val currentPageUrl = currentPageOrNull()?.currentUrl.orEmpty()
            val baseUrl = "file://${file.parentFile?.absolutePath}/"
            val bridgeJs = WebExtensionBridge.getBridgeScript(
                this@MainActivity,
                ext,
                currentPageUrl,
                baseUrl
            )

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    pageBinding.progressExtWebview.visibility = View.VISIBLE
                    view.evaluateJavascript(bridgeJs, null)
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    pageBinding.progressExtWebview.visibility = View.GONE
                    view.evaluateJavascript(bridgeJs, null)
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                    DevToolsManager.addConsoleMessage(
                        ConsoleMessageItem(
                            level = "[Ext:${ext.name}] " + consoleMessage.messageLevel().name,
                            message = consoleMessage.message(),
                            source = "${consoleMessage.sourceId()}:${consoleMessage.lineNumber()}"
                        )
                    )
                    return super.onConsoleMessage(consoleMessage)
                }

                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    pageBinding.progressExtWebview.progress = newProgress
                }
            }

            loadUrl("file://${file.absolutePath}")
        }

        pageBinding.extWebviewContainer.addView(
            extWebView,
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        dialog.setOnDismissListener {
            runCatching { pageBinding.extWebviewContainer.removeView(extWebView) }
            runCatching { extWebView.destroy() }
        }

        dialog.show()
    }

    // ---------- Favorites dialog ----------

    private fun showFavoritesDialog() {
        val dialogBinding = DialogFavoritesBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.favorites_title)
            .setView(dialogBinding.root)
            .setPositiveButton("Schließen", null)
            .create()

        fun refreshList() {
            val list = FavoritesManager.getAll(this)
            dialogBinding.favoritesListContainer.removeAllViews()
            dialogBinding.textFavoritesEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE

            list.forEach { fav ->
                val itemView = createFavoriteItemRow(
                    fav,
                    onClick = {
                        dialog.dismiss()
                        val tab = currentTabOrNull()
                        if (tab != null) {
                            applyTabUserAgent(tab, fav.url, reload = false)
                            tab.page.loadUrl(fav.url)
                        } else {
                            openNewTab(fav.url)
                        }
                    },
                    onDelete = {
                        FavoritesManager.remove(this, fav.id)
                        refreshList()
                        updateTabCountBadge()
                        Toast.makeText(this, R.string.favorites_removed, Toast.LENGTH_SHORT).show()
                    }
                )
                dialogBinding.favoritesListContainer.addView(itemView)
            }
        }

        dialogBinding.btnSaveCurrentFavorite.setOnClickListener {
            val currentTab = currentTabOrNull()
            val url = currentTab?.page?.currentUrl ?: currentTab?.url.orEmpty()
            val title = currentTab?.page?.currentTitle ?: currentTab?.title.orEmpty()
            if (url.isNotBlank() && !url.startsWith("about:")) {
                FavoritesManager.add(this, title, url)
                refreshList()
                updateTabCountBadge()
                Toast.makeText(this, R.string.favorites_added, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Keine gültige Seite zum Speichern", Toast.LENGTH_SHORT).show()
            }
        }

        refreshList()
        dialog.show()
    }

    private fun createFavoriteItemRow(
        fav: FavoriteItem,
        onClick: () -> Unit,
        onDelete: () -> Unit
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 12, 8, 12)
            setBackgroundResource(android.R.drawable.list_selector_background)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

        val textContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleView = TextView(this).apply {
            text = fav.title
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val urlView = TextView(this).apply {
            text = fav.url
            textSize = 12f
            setTextColor(getColor(android.R.color.darker_gray))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        textContainer.addView(titleView)
        textContainer.addView(urlView)

        val deleteButton = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_delete)
            setBackgroundResource(0)
            setPadding(12, 12, 12, 12)
            setOnClickListener { onDelete() }
        }

        row.addView(textContainer)
        row.addView(deleteButton)
        return row
    }

    // ---------- History dialog ----------

    private fun showHistoryDialog() {
        val dialogBinding = DialogHistoryBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.history_title)
            .setView(dialogBinding.root)
            .setPositiveButton("Schließen", null)
            .create()

        val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())

        fun refreshList() {
            val list = HistoryManager.getAll(this)
            dialogBinding.historyListContainer.removeAllViews()
            dialogBinding.textHistoryEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE

            list.forEach { item ->
                val itemView = createHistoryItemRow(
                    item,
                    dateFormat,
                    onClick = {
                        dialog.dismiss()
                        val tab = currentTabOrNull()
                        if (tab != null) {
                            applyTabUserAgent(tab, item.url, reload = false)
                            tab.page.loadUrl(item.url)
                        } else {
                            openNewTab(item.url)
                        }
                    },
                    onDelete = {
                        HistoryManager.remove(this, item.id)
                        refreshList()
                    }
                )
                dialogBinding.historyListContainer.addView(itemView)
            }
        }

        dialogBinding.btnClearHistory.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(R.string.history_clear)
                .setMessage("Möchten Sie den gesamten Verlauf wirklich leeren?")
                .setPositiveButton("Löschen") { _, _ ->
                    HistoryManager.clear(this)
                    refreshList()
                    Toast.makeText(this, R.string.history_cleared, Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Abbrechen", null)
                .show()
        }

        refreshList()
        dialog.show()
    }

    private fun createHistoryItemRow(
        item: HistoryItem,
        dateFormat: SimpleDateFormat,
        onClick: () -> Unit,
        onDelete: () -> Unit
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 12, 8, 12)
            setBackgroundResource(android.R.drawable.list_selector_background)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

        val textContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleView = TextView(this).apply {
            text = item.title
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val urlView = TextView(this).apply {
            text = item.url
            textSize = 12f
            setTextColor(getColor(android.R.color.darker_gray))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val dateView = TextView(this).apply {
            text = dateFormat.format(Date(item.timestamp))
            textSize = 10f
            setTextColor(getColor(android.R.color.darker_gray))
        }

        textContainer.addView(titleView)
        textContainer.addView(urlView)
        textContainer.addView(dateView)

        val deleteButton = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_delete)
            setBackgroundResource(0)
            setPadding(12, 12, 12, 12)
            setOnClickListener { onDelete() }
        }

        row.addView(textContainer)
        row.addView(deleteButton)
        return row
    }

    // ---------- Downloads dialog ----------

    private fun showDownloadsDialog() {
        val dialogBinding = DialogDownloadsBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.downloads_title)
            .setView(dialogBinding.root)
            .setPositiveButton("Schließen", null)
            .create()

        val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())

        fun refreshList() {
            val list = DownloadsManager.getAll(this)
            dialogBinding.downloadsListContainer.removeAllViews()
            dialogBinding.textDownloadsEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE

            list.forEach { record ->
                val itemView = createDownloadItemRow(record, dateFormat) {
                    DownloadsManager.removeRecord(this, record.id)
                    refreshList()
                }
                dialogBinding.downloadsListContainer.addView(itemView)
            }
        }

        dialogBinding.btnOpenDownloadsFolder.setOnClickListener {
            DownloadsManager.openSystemDownloads(this)
        }

        dialogBinding.btnClearDownloads.setOnClickListener {
            DownloadsManager.clear(this)
            refreshList()
        }

        refreshList()
        dialog.show()
    }

    private fun createDownloadItemRow(
        record: DownloadRecord,
        dateFormat: SimpleDateFormat,
        onDelete: () -> Unit
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 12, 8, 12)
            setBackgroundResource(android.R.drawable.list_selector_background)
            isClickable = true
            isFocusable = true
            setOnClickListener { DownloadsManager.openSystemDownloads(context) }
        }

        val textContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val nameView = TextView(this).apply {
            text = record.fileName
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val dateView = TextView(this).apply {
            text = dateFormat.format(Date(record.timestamp))
            textSize = 11f
            setTextColor(getColor(android.R.color.darker_gray))
        }

        textContainer.addView(nameView)
        textContainer.addView(dateView)

        val deleteButton = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_delete)
            setBackgroundResource(0)
            setPadding(12, 12, 12, 12)
            setOnClickListener { onDelete() }
        }

        row.addView(textContainer)
        row.addView(deleteButton)
        return row
    }

    // ---------- Firefox WebExtensions (GeckoView runtime) ----------

    private fun isGeckoMode(): Boolean =
        SettingsManager.getBrowserEngine(this) == BrowserEngine.GECKO && !geckoUnavailable

    private fun setupExtensionButton() {
        binding.extensionButton.isFocusable = true
        binding.extensionButton.isClickable = true
        binding.extensionButton.setOnClickListener { onExtensionButtonClicked() }
        if (!isGeckoMode()) {
            binding.extensionButton.visibility = View.GONE
            return
        }
        GeckoExtensions.onStateChanged = {
            runOnUiThread { updateExtensionButton() }
        }
        GeckoExtensions.onPopupRequested = { ext, view ->
            runOnUiThread { showExtensionPopup(ext, view) }
        }
        GeckoExtensions.onPopupClosed = {
            runOnUiThread { hideExtensionPopup() }
        }
        GeckoExtensions.newTabHandler = { url ->
            val target = url?.takeIf { it.isNotBlank() } ?: SettingsManager.START_PAGE_URL
            val tab = openNewTab(target)
            (tab.page as? GeckoEnginePage)?.geckoSession
        }
        GeckoExtensions.closeTabHandler = { session ->
            closeTabBySession(session)
        }
        GeckoExtensions.ensureInitialized(this)
        updateExtensionButton()
    }

    private fun closeTabBySession(session: org.mozilla.geckoview.GeckoSession) {
        val tab = tabs.find { (it.page as? GeckoEnginePage)?.geckoSession === session } ?: return
        closeTab(tab.id)
    }

    private fun updateExtensionButton() {
        if (!::binding.isInitialized) return
        val entries = if (isGeckoMode()) GeckoExtensions.actionEntries() else emptyList()
        if (entries.isEmpty()) {
            binding.extensionButton.visibility = View.GONE
        } else {
            binding.extensionButton.visibility = View.VISIBLE
            binding.extensionButton.contentDescription =
                "Erweiterungen: " + entries.joinToString(", ") { it.name }
        }
    }

    private fun onExtensionButtonClicked() {
        if (!isGeckoMode()) {
            showExtensionsDialog()
            return
        }
        val entries = GeckoExtensions.actionEntries()
        if (entries.isEmpty()) {
            showExtensionsDialog()
            return
        }
        if (entries.size == 1) {
            GeckoExtensions.clickAction(entries[0])
            return
        }
        val labels = entries.map { entry ->
            if (GeckoExtensions.isPopupOpenFor(entry.extension.id)) "${entry.title} (schließen)" else entry.title
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Erweiterungen")
            .setItems(labels) { _, which -> GeckoExtensions.clickAction(entries[which]) }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showExtensionPopup(ext: WebExtension, geckoView: GeckoView) {
        hideExtensionPopup()
        val contentRoot = findViewById<ViewGroup>(android.R.id.content) ?: return
        val metrics = resources.displayMetrics
        val screenWidth = metrics.widthPixels
        val screenHeight = metrics.heightPixels
        val margin = dp(8)
        val surfaceColor = MaterialColors.getColor(
            this,
            com.google.android.material.R.attr.colorSurface,
            Color.DKGRAY
        )
        val onSurfaceColor = MaterialColors.getColor(
            this,
            com.google.android.material.R.attr.colorOnSurface,
            Color.WHITE
        )

        val overlay = FrameLayout(this).apply {
            setBackgroundColor(0x99000000.toInt())
            isClickable = true
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            setOnClickListener { GeckoExtensions.closePopup() }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(surfaceColor)
                cornerRadius = dp(12).toFloat()
            }
            isClickable = true
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            elevation = dp(8).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(6), dp(6), dp(6))
        }
        val titleView = TextView(this).apply {
            text = ext.metaData?.name ?: "Erweiterung"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(onSurfaceColor)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeButton = ImageButton(this).apply {
            setImageResource(R.drawable.ic_close)
            background = null
            contentDescription = "Popup schließen"
            isFocusable = true
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            setOnClickListener { GeckoExtensions.closePopup() }
        }
        header.addView(titleView)
        header.addView(closeButton)

        geckoView.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1f
        )
        card.addView(header)
        card.addView(geckoView)

        val extName = ext.metaData?.name ?: ""
        val isProtonPass = ext.id.contains("proton", ignoreCase = true) ||
            extName.contains("Proton Pass", ignoreCase = true)
        // Proton Pass popup is a fixed 600x430 desktop popup without a viewport meta tag.
        // Gecko lays it out in a 600px viewport (see GeckoEngine), so it fills the card width.
        val popupScale = 1f
        val headerHeight = dp(50)
        val maxCardWidth = screenWidth - 2 * margin
        val maxCardHeight = screenHeight - 2 * margin
        val cardWidth = if (isProtonPass) {
            // Fit the 600x430 popup as large as the screen allows.
            minOf(maxCardWidth, ((maxCardHeight - headerHeight) * 600f / 430f).toInt())
        } else if (isTelevision) {
            minOf(dp(560), maxCardWidth)
        } else {
            minOf(dp(380), maxCardWidth)
        }
        val cardHeight = if (isProtonPass) {
            minOf(headerHeight + (cardWidth * 430f / 600f).toInt(), maxCardHeight)
        } else if (isTelevision) {
            screenHeight - 2 * margin
        } else {
            minOf((screenHeight * 0.72f).toInt(), screenHeight - 2 * margin)
        }
        val cardParams = FrameLayout.LayoutParams(cardWidth, cardHeight, Gravity.TOP or Gravity.END).apply {
            setMargins(margin, if (isTelevision) margin else dp(56), margin, margin)
        }
        overlay.addView(card, cardParams)
        contentRoot.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        extensionPopupOverlay = overlay
        extensionPopupView = geckoView
        extensionPopupClose = closeButton
        TvFocus.install(overlay)
        if (isTelevision) {
            geckoView.isFocusable = true
            geckoView.isFocusableInTouchMode = true
            closeButton.isFocusable = true
            closeButton.isFocusableInTouchMode = true
            geckoView.post {
                if (!geckoView.requestFocus()) closeButton.requestFocus()
            }
            geckoView.postDelayed({
                if (extensionPopupOverlay != null && !geckoView.hasFocus() && !closeButton.hasFocus()) {
                    if (!geckoView.requestFocus()) closeButton.requestFocus()
                }
            }, 500)
        }
    }

    private fun hideExtensionPopup() {
        val overlay = extensionPopupOverlay ?: return
        extensionPopupOverlay = null
        extensionPopupView = null
        extensionPopupClose = null
        runCatching { (overlay.parent as? ViewGroup)?.removeView(overlay) }
    }

    private fun openGeckoExtension(ext: WebExtension) {
        val name = ext.metaData?.name ?: ext.id
        val action = GeckoExtensions.getActionFor(ext)
        if (action != null) {
            GeckoExtensions.clickAction(
                GeckoExtensions.ActionEntry(ext, action, name, action.title ?: name)
            )
            return
        }
        val options = ext.metaData?.optionsPageUrl
        if (!options.isNullOrBlank()) {
            openNewTab(options)
        } else {
            Toast.makeText(this, "Diese Erweiterung hat kein Popup", Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmUninstallGeckoExtension(ext: WebExtension, refresh: () -> Unit) {
        val name = ext.metaData?.name ?: ext.id
        AlertDialog.Builder(this)
            .setTitle("Erweiterung deinstallieren")
            .setMessage("Möchten Sie \"$name\" wirklich entfernen?")
            .setPositiveButton("Deinstallieren") { _, _ ->
                GeckoExtensions.uninstall(this, ext) { res ->
                    val msg = if (res.isSuccess) "Erweiterung \"$name\" deinstalliert" else "Fehler: ${res.exceptionOrNull()?.message}"
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    refresh()
                    updateExtensionButton()
                }
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun addGeckoExtensionRow(
        container: LinearLayout,
        ext: WebExtension,
        onOpen: (WebExtension) -> Unit,
        refresh: () -> Unit
    ) {
        val meta = ext.metaData
        val name = meta?.name ?: ext.id
        val version = meta?.version.orEmpty()
        val desc = meta?.description?.takeIf { it.isNotBlank() } ?: "Firefox-Erweiterung"
        val enabled = meta?.enabled ?: true

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(6))
        }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(android.R.drawable.list_selector_background)
            isClickable = true
            isFocusable = true
            setOnClickListener { onOpen(ext) }
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_extension)
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(12) }
        }
        val loadedIcon = meta?.icon
        if (loadedIcon != null) {
            runCatching {
                loadedIcon.getBitmap(dp(72)).accept({ bitmap ->
                    if (bitmap != null) runOnUiThread {
                        icon.setImageBitmap(bitmap)
                        icon.scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                }, {})
            }
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val nameView = TextView(this).apply {
            text = if (version.isBlank()) name else "$name (v$version)"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        val descView = TextView(this).apply {
            text = desc
            textSize = 12f
            setTextColor(getColor(android.R.color.darker_gray))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        textCol.addView(nameView)
        textCol.addView(descView)
        val switch = SwitchMaterial(this).apply {
            isChecked = enabled
            setOnCheckedChangeListener { _, isChecked ->
                GeckoExtensions.setEnabled(this@MainActivity, ext, isChecked) {
                    refresh()
                    updateExtensionButton()
                }
            }
        }
        topRow.addView(icon)
        topRow.addView(textCol)
        topRow.addView(switch)
        row.addView(topRow)

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(48), 0, 0, 0)
        }
        val action = GeckoExtensions.getActionFor(ext)
        if (action != null) {
            val openView = TextView(this).apply {
                text = "ÖFFNEN"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorPrimary, Color.CYAN))
                setPadding(dp(6), dp(8), dp(12), dp(8))
                isClickable = true
                isFocusable = true
                setOnClickListener { onOpen(ext) }
            }
            actionsRow.addView(openView)
        }
        actionsRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val removeButton = ImageButton(this).apply {
            setImageResource(R.drawable.ic_delete)
            background = null
            contentDescription = "Deinstallieren"
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            setOnClickListener { confirmUninstallGeckoExtension(ext, refresh) }
        }
        actionsRow.addView(removeButton)
        row.addView(actionsRow)
        container.addView(row)
    }

    private fun showGeckoXpiInstallPrompt(url: String, fileName: String) {
        AlertDialog.Builder(this)
            .setTitle("Firefox-Erweiterung (.xpi)")
            .setMessage("Datei: $fileName\n\nMöchten Sie diese Erweiterung in Gravity installieren?")
            .setPositiveButton("Installieren") { _, _ -> installXpiFromUrl(url, null, fileName) }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    // ---------- XPI Extension Installation (.xpi Dateien) ----------

    private fun showXpiDownloadOptionsDialog(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimetype: String?,
        fileName: String
    ) {
        AlertDialog.Builder(this)
            .setTitle("Firefox-Erweiterung (.xpi)")
            .setMessage("Datei: $fileName\n\nMöchten Sie diese Firefox-Erweiterung direkt in Gravity installieren oder mit einer externen App öffnen?")
            .setPositiveButton("Im Browser installieren") { _, _ ->
                installXpiFromUrl(url, userAgent, fileName)
            }
            .setNeutralButton("Öffnen mit…") { _, _ ->
                DownloadsManager.enqueueDownload(this, url, userAgent, contentDisposition, mimetype)
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                runCatching {
                    startActivity(Intent.createChooser(intent, "Erweiterung öffnen mit…"))
                }
            }
            .setNegativeButton("Nur herunterladen") { _, _ ->
                DownloadsManager.enqueueDownload(this, url, userAgent, contentDisposition, mimetype)
            }
            .show()
    }

    private fun installXpiFromUrl(url: String, userAgent: String?, fileName: String) {
        if (isGeckoMode()) {
            Toast.makeText(this, "Erweiterung wird installiert…", Toast.LENGTH_SHORT).show()
            GeckoExtensions.installFromUrl(this, url) { res ->
                val msg = res.fold(
                    { ext -> "Erweiterung \"${ext.metaData?.name ?: fileName}\" installiert" },
                    { err -> "Installationsfehler: ${err.message}" }
                )
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                updateExtensionButton()
                currentPageOrNull()?.reload()
            }
            return
        }
        Toast.makeText(this, "Erweiterung wird heruntergeladen und installiert…", Toast.LENGTH_SHORT).show()
        Thread {
            runCatching {
                val connection = URL(url).openConnection() as HttpURLConnection
                if (!userAgent.isNullOrBlank()) {
                    connection.setRequestProperty("User-Agent", userAgent)
                }
                val cookies = CookieManager.getInstance().getCookie(url)
                if (!cookies.isNullOrBlank()) {
                    connection.setRequestProperty("Cookie", cookies)
                }
                connection.connect()
                val result = XpiManager.installFromStream(this, connection.inputStream, fileName)
                runOnUiThread {
                    result.onSuccess { ext ->
                        Toast.makeText(this, "Erweiterung \"${ext.name}\" erfolgreich installiert!", Toast.LENGTH_LONG).show()
                        currentPageOrNull()?.reload()
                    }.onFailure { err ->
                        Toast.makeText(this, "Installationsfehler: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }.onFailure { err ->
                runOnUiThread {
                    Toast.makeText(this, "Download-Fehler: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun installXpiFromUri(uri: Uri) {
        if (isGeckoMode()) {
            Toast.makeText(this, "Erweiterung wird installiert…", Toast.LENGTH_SHORT).show()
            Thread {
                val file = runCatching {
                    val dir = File(filesDir, "xpi_repo").apply { mkdirs() }
                    val out = File(dir, "import_${System.currentTimeMillis()}.xpi")
                    val input = contentResolver.openInputStream(uri)
                        ?: error("Datei konnte nicht geöffnet werden.")
                    input.use { source -> out.outputStream().use { target -> source.copyTo(target, 64 * 1024) } }
                    out
                }.getOrNull()
                runOnUiThread {
                    if (file == null) {
                        Toast.makeText(this, "Fehler beim Lesen der Datei", Toast.LENGTH_LONG).show()
                        return@runOnUiThread
                    }
                    GeckoExtensions.installFromFile(this, file) { res ->
                        val msg = res.fold(
                            { ext -> "Erweiterung \"${ext.metaData?.name ?: file.name}\" installiert" },
                            { err -> "Installationsfehler: ${err.message}" }
                        )
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                        updateExtensionButton()
                        currentPageOrNull()?.reload()
                    }
                }
            }.start()
            return
        }
        Toast.makeText(this, "Erweiterung wird installiert…", Toast.LENGTH_SHORT).show()
        Thread {
            runCatching {
                contentResolver.openInputStream(uri)?.use { stream ->
                    val result = XpiManager.installFromStream(this, stream, "Firefox-Erweiterung")
                    runOnUiThread {
                        result.onSuccess { ext ->
                            Toast.makeText(this, "Erweiterung \"${ext.name}\" erfolgreich installiert!", Toast.LENGTH_LONG).show()
                            currentPageOrNull()?.reload()
                        }.onFailure { err ->
                            Toast.makeText(this, "Installationsfehler: ${err.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                } ?: error("Datei konnte nicht geöffnet werden.")
            }.onFailure { err ->
                runOnUiThread {
                    Toast.makeText(this, "Fehler beim Lesen: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    // ---------- Extensions dialog (Firefox Add-ons Manager) ----------

    private fun showExtensionsDialog() {
        val dialogBinding = DialogExtensionsBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.extensions_title)
            .setView(dialogBinding.root)
            .setPositiveButton("Fertig") { _, _ ->
                updateExtensionButton()
                currentPageOrNull()?.reload()
            }
            .create()

        // Mozilla Add-ons launcher
        dialogBinding.btnOpenFirefoxAddonsExt.setOnClickListener {
            dialog.dismiss()
            openNewTab("https://addons.mozilla.org", UserAgentMode.FIREFOX_DESKTOP)
            Toast.makeText(this, "Mozilla Add-ons geöffnet", Toast.LENGTH_SHORT).show()
        }

        // Install XPI from storage button
        dialogBinding.btnInstallXpiFile.setOnClickListener {
            xpiFilePickerLauncher.launch("*/*")
        }

        fun refreshXpiList() {
            dialogBinding.xpiExtensionsListContainer.removeAllViews()
            if (isGeckoMode()) {
                GeckoExtensions.ensureInitialized(this@MainActivity)
                val geoList = GeckoExtensions.getExtensions()
                dialogBinding.textNoXpiInstalled.visibility = if (geoList.isEmpty()) View.VISIBLE else View.GONE
                geoList.forEach { ext ->
                    addGeckoExtensionRow(
                        dialogBinding.xpiExtensionsListContainer,
                        ext,
                        { target ->
                            // Open the popup after the dialog is gone, so it is not hidden behind it.
                            dialog.dismiss()
                            openGeckoExtension(target)
                        },
                        ::refreshXpiList
                    )
                }
                return
            }
            val xpiList = XpiManager.getInstalledExtensions(this)
            dialogBinding.textNoXpiInstalled.visibility = if (xpiList.isEmpty()) View.VISIBLE else View.GONE

            xpiList.forEach { xpi ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(8, 12, 8, 12)
                    setBackgroundResource(android.R.drawable.list_selector_background)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        showExtensionDetailDialog(xpi)
                    }
                }

                val icon = ImageView(this).apply {
                    setImageResource(R.drawable.ic_extension)
                    layoutParams = LinearLayout.LayoutParams(28, 28).apply { marginEnd = 12 }
                }

                val textCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }

                val nameView = TextView(this).apply {
                    text = "${xpi.name} (v${xpi.version})"
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                }

                val descView = TextView(this).apply {
                    text = xpi.description.ifBlank { "Firefox WebExtension" }
                    textSize = 12f
                    setTextColor(getColor(android.R.color.darker_gray))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }

                textCol.addView(nameView)
                textCol.addView(descView)

                val switch = SwitchMaterial(this).apply {
                    isChecked = xpi.enabled
                    setOnCheckedChangeListener { _, isChecked ->
                        XpiManager.setEnabled(this@MainActivity, xpi.id, isChecked)
                        currentPageOrNull()?.reload()
                    }
                }

                row.addView(icon)
                row.addView(textCol)
                row.addView(switch)
                dialogBinding.xpiExtensionsListContainer.addView(row)
            }
        }
        refreshXpiList()

        // Built-in scripts
        val extensions = ExtensionManager.all()
        dialogBinding.extensionsListContainer.removeAllViews()
        extensions.forEach { ext ->
            val switch = SwitchMaterial(this).apply {
                text = "${ext.name}\n${ext.description}"
                isChecked = ext.enabled
                setPadding(0, 8, 0, 8)
                setOnCheckedChangeListener { _, isChecked ->
                    ExtensionManager.setEnabled(this@MainActivity, ext.id, isChecked)
                    currentPageOrNull()?.reload()
                }
            }
            dialogBinding.extensionsListContainer.addView(switch)
        }

        dialog.show()
        dialog.window?.let { window ->
            TvFocus.install(window.decorView)
            if (isTelevision) {
                window.decorView.post { dialogBinding.btnOpenFirefoxAddonsExt.requestFocus() }
            }
        }
    }

    // ---------- Developer Tools dialog ----------

    private fun showDevToolsDialog() {
        val dialogBinding = DialogDevtoolsBinding.inflate(layoutInflater)
        val currentTab = currentTabOrNull()
        val currentPage = currentTab?.page

        // User-Agent Switcher
        val currentUaMode = currentTab?.uaMode ?: UserAgentMode.AUTO
        when (currentUaMode) {
            UserAgentMode.AUTO -> dialogBinding.rbUaAuto.isChecked = true
            UserAgentMode.FIREFOX_DESKTOP -> dialogBinding.rbUaFirefox.isChecked = true
            UserAgentMode.FIREFOX_MOBILE -> dialogBinding.rbUaFirefoxMobile.isChecked = true
            UserAgentMode.DEFAULT_MOBILE -> dialogBinding.rbUaMobile.isChecked = true
            UserAgentMode.DESKTOP -> dialogBinding.rbUaDesktop.isChecked = true
        }

        dialogBinding.btnApplyUa.setOnClickListener {
            val selectedMode = when (dialogBinding.rgUserAgent.checkedRadioButtonId) {
                dialogBinding.rbUaFirefox.id -> UserAgentMode.FIREFOX_DESKTOP
                dialogBinding.rbUaFirefoxMobile.id -> UserAgentMode.FIREFOX_MOBILE
                dialogBinding.rbUaMobile.id -> UserAgentMode.DEFAULT_MOBILE
                dialogBinding.rbUaDesktop.id -> UserAgentMode.DESKTOP
                else -> UserAgentMode.AUTO
            }
            if (currentTab != null) {
                currentTab.uaMode = selectedMode
                applyTabUserAgent(currentTab, reload = true)
                Toast.makeText(this, "User-Agent auf ${selectedMode.displayName} gesetzt", Toast.LENGTH_SHORT).show()
            }
        }

        dialogBinding.btnOpenFirefoxAddons.setOnClickListener {
            openNewTab("https://addons.mozilla.org", UserAgentMode.FIREFOX_DESKTOP)
        }

        // Open with external app
        dialogBinding.btnOpenWith.setOnClickListener {
            openCurrentUrlWithExternalApp()
        }

        // Install XPI file
        dialogBinding.btnInstallXpi.setOnClickListener {
            xpiFilePickerLauncher.launch("*/*")
        }

        // Console Logs
        fun updateConsoleView() {
            val logs = DevToolsManager.getLogs()
            if (logs.isEmpty()) {
                dialogBinding.textConsoleLogs.text = getString(R.string.devtools_no_logs)
            } else {
                val sb = java.lang.StringBuilder()
                val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                logs.take(50).forEach { item ->
                    sb.append("[${timeFormat.format(Date(item.timestamp))}] [${item.level}] ${item.message}\n(${item.source})\n\n")
                }
                dialogBinding.textConsoleLogs.text = sb.toString()
            }
        }
        updateConsoleView()

        dialogBinding.btnClearConsole.setOnClickListener {
            DevToolsManager.clearLogs()
            updateConsoleView()
        }

        // Execute JavaScript
        dialogBinding.btnRunJs.setOnClickListener {
            val code = dialogBinding.editJsCommand.text.toString().trim()
            if (code.isBlank() || currentPage == null) return@setOnClickListener
            if (!currentPage.supportsJavascriptEvaluation) {
                dialogBinding.textJsResult.visibility = View.VISIBLE
                dialogBinding.textJsResult.text =
                    "Die JS-Konsole ist nur mit der System-WebView-Engine verfügbar. In Gecko läuft Seiten-JavaScript über SpiderMonkey."
                return@setOnClickListener
            }
            currentPage.evaluateJavascript(code) { result ->
                dialogBinding.textJsResult.visibility = View.VISIBLE
                dialogBinding.textJsResult.text = "Ergebnis: $result"
            }
        }

        // View Source
        dialogBinding.btnViewHtmlSource.setOnClickListener {
            if (currentPage == null) return@setOnClickListener
            currentPage.fetchSource { html ->
                val source = html?.takeIf { it.isNotBlank() } ?: "Kein Quelltext verfügbar"
                val viewerBinding = DialogSourceViewerBinding.inflate(layoutInflater)
                viewerBinding.textHtmlSource.text = source
                AlertDialog.Builder(this)
                    .setTitle("HTML Quelltext")
                    .setView(viewerBinding.root)
                    .setPositiveButton("Schließen", null)
                    .show()
            }
        }

        // External debugging (USB & WLAN)
        dialogBinding.switchRemoteDebugging.isChecked = SettingsManager.isRemoteDebuggingEnabled(this)
        dialogBinding.textRemoteDebuggingInfo.text = remoteDebuggingInfoText()
        dialogBinding.switchRemoteDebugging.setOnCheckedChangeListener { _, checked ->
            SettingsManager.setRemoteDebuggingEnabled(this, checked)
            applyRemoteDebugging()
            dialogBinding.textRemoteDebuggingInfo.text = remoteDebuggingInfoText()
            val msg = if (checked) "Externes Debugging aktiviert" else "Externes Debugging deaktiviert"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        // Page info
        val currentUrl = currentPage?.currentUrl.orEmpty()
        val activeUa = currentPage?.userAgent?.takeIf { it.isNotBlank() } ?: "Standard"
        val cookiesActive = if (currentPage is WebViewEnginePage) {
            !CookieManager.getInstance().getCookie(currentUrl).isNullOrBlank()
        } else {
            currentPage != null
        }
        dialogBinding.textPageInfo.text =
            "URL: $currentUrl\n\nUser-Agent:\n$activeUa\n\nCookies aktiv: $cookiesActive\n\nEngine: ${currentPage?.engineName ?: "–"}"

        AlertDialog.Builder(this)
            .setTitle(R.string.devtools_title)
            .setView(dialogBinding.root)
            .setPositiveButton("Schließen", null)
            .show()
    }

    // ---------- External debugging (USB & WLAN) ----------

    private fun applyRemoteDebugging() {
        val enabled = SettingsManager.isRemoteDebuggingEnabled(this)
        WebView.setWebContentsDebuggingEnabled(enabled)
        GeckoEngine.setRemoteDebuggingEnabled(enabled)
    }

    private fun remoteDebuggingInfoText(): String {
        val ip = localIpv4Address() ?: "IP-Adresse unbekannt"
        val status = if (SettingsManager.isRemoteDebuggingEnabled(this)) "aktiv" else "aus"
        return buildString {
            append("Webseiten dieses Browsers am PC mit Entwicklertools prüfen.\n\n")
            append("USB:\n")
            append("1. Handy per USB verbinden und USB-Debugging einschalten.\n")
            append("2. Am PC in Chrome/Edge: chrome://inspect öffnen (System-WebView).\n")
            append("3. Für Gecko: Firefox am PC → about:debugging → USB-Geräte.\n\n")
            append("WLAN:\n")
            append("1. In den Android-Entwickleroptionen „Drahtloses Debugging“ einschalten und den Port notieren.\n")
            append("2. Am PC: adb connect $ip:<Port>\n")
            append("3. Danach wie bei USB verbinden.\n\n")
            append("Geräte-IP: $ip\nStatus: $status")
        }
    }

    private fun localIpv4Address(): String? = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is java.net.Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
    }.getOrNull()

    private fun toggleInPageAdBlock() {
        AdBlockManager.isEnabled = !AdBlockManager.isEnabled
        currentPageOrNull()?.reload()
    }

    private fun toggleSystemVpn() {
        if (vpnActive) {
            startService(Intent(this, AdBlockVpnService::class.java).setAction(AdBlockVpnService.ACTION_STOP))
            vpnActive = false
            return
        }
        val consent = VpnService.prepare(this)
        if (consent != null) {
            startActivityForResult(consent, REQUEST_VPN_PERMISSION)
        } else {
            onVpnPermissionGranted()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_VPN_PERMISSION && resultCode == RESULT_OK) {
            onVpnPermissionGranted()
        }
    }

    private fun onVpnPermissionGranted() {
        startService(Intent(this, AdBlockVpnService::class.java))
        vpnActive = true
    }

    private fun showThemePicker() {
        val themes = AppTheme.values()
        val names = themes.map { it.displayName }.toTypedArray()
        val current = ThemeManager.getSavedTheme(this)
        AlertDialog.Builder(this)
            .setTitle("Design wählen")
            .setSingleChoiceItems(names, themes.indexOf(current)) { dialog, which ->
                ThemeManager.selectTheme(this, themes[which])
                dialog.dismiss()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    companion object {
        private const val REQUEST_VPN_PERMISSION = 100
        private const val STATE_TAB_URLS = "state_tab_urls"
        private const val STATE_TAB_DESKTOP = "state_tab_desktop"
        private const val STATE_ACTIVE_INDEX = "state_active_index"
        const val EXTRA_OPEN_EXTENSIONS = "open_extensions"
        val TV_DIRECTION_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT
        )
    }
}
