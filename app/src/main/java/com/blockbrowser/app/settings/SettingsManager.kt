package com.blockbrowser.app.settings

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.blockbrowser.app.devtools.UserAgentManager
import com.blockbrowser.app.devtools.UserAgentMode

enum class SearchEngine(val displayName: String, val searchUrl: String) {
    GOOGLE("Google", "https://www.google.com/search?q="),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    BING("Bing", "https://www.bing.com/search?q="),
    ECOSIA("Ecosia", "https://www.ecosia.org/search?q=");

    fun buildQueryUrl(query: String): String = "$searchUrl${Uri.encode(query)}"

    companion object {
        fun fromName(name: String?): SearchEngine =
            values().firstOrNull { it.name == name } ?: GOOGLE
    }
}

/** Browser engine used for HTML/CSS rendering and JavaScript execution. */
enum class BrowserEngine(
    val id: String,
    val displayName: String,
    val summary: String,
    val htmlEngine: String,
    val jsEngine: String
) {
    GECKO("gecko", "Gecko + SpiderMonkey", "HTML: Gecko · JavaScript: SpiderMonkey", "Gecko", "SpiderMonkey"),
    WEBVIEW("webview", "System-WebView (Blink + V8)", "HTML: Blink · JavaScript: V8", "Blink", "V8");

    companion object {
        fun fromId(id: String?): BrowserEngine =
            values().firstOrNull { it.id == id } ?: GECKO
    }
}

object SettingsManager {
    private const val PREFS = "block_browser_settings"
    private const val KEY_BROWSER_ENGINE = "browser_engine"
    private const val KEY_DEFAULT_DESKTOP_SITE = "default_desktop_site"
    private const val KEY_DEFAULT_UA_MODE = "default_ua_mode"
    private const val KEY_SEARCH_ENGINE = "search_engine"
    private const val KEY_JAVASCRIPT_ENABLED = "javascript_enabled"
    private const val KEY_DOM_STORAGE_ENABLED = "dom_storage_enabled"
    private const val KEY_HOME_PAGE = "home_page"
    private const val KEY_BUFFY_API_URL = "buffy_api_url"
    private const val KEY_BUFFY_MODEL = "buffy_model"
    private const val KEY_BUFFY_API_KEY = "buffy_api_key"
    private const val KEY_BUFFY_WEB_URL = "buffy_web_url"
    private const val KEY_SIDEBAR_VISIBLE = "sidebar_visible"
    private const val KEY_SIDEBAR_TOOL_PREFIX = "sidebar_tool_"
    private const val KEY_PAGE_ZOOM = "page_zoom"
    private const val KEY_REMOTE_DEBUGGING = "remote_debugging"

    /** Selectable page zoom values in percent. */
    val PAGE_ZOOM_OPTIONS = intArrayOf(50, 67, 75, 80, 90, 100, 110, 125, 150, 175, 200)

    // Free AI chat without account or API key (OpenAI-compatible gateway).
    const val DEFAULT_BUFFY_API_URL = "https://ai-gateway.kilo.ai/api/v1/chat/completions"
    const val DEFAULT_BUFFY_MODEL = "kilo-auto/free"
    // Second keyless service, used when the first one is busy or rate-limited.
    const val FALLBACK_BUFFY_API_URL = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions"
    const val FALLBACK_BUFFY_MODEL = "gpt-oss-120b"
    // Old defaults from versions that needed an OpenAI API key.
    private const val LEGACY_BUFFY_API_URL = "https://api.openai.com/v1/chat/completions"
    private const val LEGACY_BUFFY_MODEL = "gpt-4o-mini"
    const val DEFAULT_BUFFY_WEB_URL = "https://duckduckgo.com/?q=DuckDuckGo+AI+Chat&ia=chat"

    /** Internal URL that shows the local Speed Dial start page instead of loading a website. */
    const val START_PAGE_URL = "gravity://start"

    const val DESKTOP_USER_AGENT = UserAgentManager.UA_FIREFOX_DESKTOP

    /** Set by the settings screen when cached web content should be cleared on the next resume. */
    @Volatile
    var pendingWebViewCacheClear: Boolean = false

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isDefaultDesktopSite(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DEFAULT_DESKTOP_SITE, false)

    fun setDefaultDesktopSite(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DEFAULT_DESKTOP_SITE, enabled).apply()
    }

    fun getDefaultUserAgentMode(context: Context): UserAgentMode {
        val id = prefs(context).getString(KEY_DEFAULT_UA_MODE, UserAgentMode.AUTO.id)
        return UserAgentMode.fromId(id)
    }

    fun setDefaultUserAgentMode(context: Context, mode: UserAgentMode) {
        prefs(context).edit().putString(KEY_DEFAULT_UA_MODE, mode.id).apply()
    }

    fun getSearchEngine(context: Context): SearchEngine {
        val name = prefs(context).getString(KEY_SEARCH_ENGINE, SearchEngine.GOOGLE.name)
        return SearchEngine.fromName(name)
    }

    fun setSearchEngine(context: Context, engine: SearchEngine) {
        prefs(context).edit().putString(KEY_SEARCH_ENGINE, engine.name).apply()
    }

    fun isJavaScriptEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_JAVASCRIPT_ENABLED, true)

    fun setJavaScriptEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_JAVASCRIPT_ENABLED, enabled).apply()
    }

    fun isDomStorageEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DOM_STORAGE_ENABLED, true)

    fun setDomStorageEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DOM_STORAGE_ENABLED, enabled).apply()
    }

    fun getBrowserEngine(context: Context): BrowserEngine =
        BrowserEngine.fromId(prefs(context).getString(KEY_BROWSER_ENGINE, BrowserEngine.GECKO.id))

    fun setBrowserEngine(context: Context, engine: BrowserEngine) {
        prefs(context).edit().putString(KEY_BROWSER_ENGINE, engine.id).apply()
    }

    fun getHomePage(context: Context): String =
        prefs(context).getString(KEY_HOME_PAGE, START_PAGE_URL) ?: START_PAGE_URL

    fun setHomePage(context: Context, url: String) {
        prefs(context).edit().putString(KEY_HOME_PAGE, url).apply()
    }

    fun getBuffyApiUrl(context: Context): String {
        val stored = prefs(context).getString(KEY_BUFFY_API_URL, DEFAULT_BUFFY_API_URL) ?: DEFAULT_BUFFY_API_URL
        // Users without a key keep the old OpenAI address after the update: switch to the free service.
        return if (stored.isBlank() || (stored == LEGACY_BUFFY_API_URL && getBuffyApiKey(context).isBlank())) {
            DEFAULT_BUFFY_API_URL
        } else {
            stored
        }
    }

    fun setBuffyApiUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_BUFFY_API_URL, url).apply()
    }

    fun getBuffyModel(context: Context): String {
        val stored = prefs(context).getString(KEY_BUFFY_MODEL, DEFAULT_BUFFY_MODEL) ?: DEFAULT_BUFFY_MODEL
        val isFreeDefault = getBuffyApiUrl(context) == DEFAULT_BUFFY_API_URL
        return if (stored.isBlank() || (stored == LEGACY_BUFFY_MODEL && isFreeDefault)) {
            DEFAULT_BUFFY_MODEL
        } else {
            stored
        }
    }

    fun setBuffyModel(context: Context, model: String) {
        prefs(context).edit().putString(KEY_BUFFY_MODEL, model).apply()
    }

    fun getBuffyApiKey(context: Context): String =
        prefs(context).getString(KEY_BUFFY_API_KEY, "") ?: ""

    fun setBuffyApiKey(context: Context, key: String) {
        prefs(context).edit().putString(KEY_BUFFY_API_KEY, key).apply()
    }

    fun getBuffyWebUrl(context: Context): String =
        prefs(context).getString(KEY_BUFFY_WEB_URL, DEFAULT_BUFFY_WEB_URL) ?: DEFAULT_BUFFY_WEB_URL

    fun setBuffyWebUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_BUFFY_WEB_URL, url).apply()
    }

    /** Enables external web debugging (Chrome DevTools / Firefox about:debugging) over USB and Wi-Fi. */
    fun isRemoteDebuggingEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_REMOTE_DEBUGGING, false)

    fun setRemoteDebuggingEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_REMOTE_DEBUGGING, enabled).apply()
    }

    fun getPageZoom(context: Context): Int =
        prefs(context).getInt(KEY_PAGE_ZOOM, 100).coerceIn(50, 200)

    fun setPageZoom(context: Context, percent: Int) {
        prefs(context).edit().putInt(KEY_PAGE_ZOOM, percent.coerceIn(50, 200)).apply()
    }

    fun isSidebarVisible(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SIDEBAR_VISIBLE, true)

    fun setSidebarVisible(context: Context, visible: Boolean) {
        prefs(context).edit().putBoolean(KEY_SIDEBAR_VISIBLE, visible).apply()
    }

    fun isSidebarToolVisible(context: Context, toolId: String): Boolean =
        prefs(context).getBoolean(KEY_SIDEBAR_TOOL_PREFIX + toolId, true)

    fun setSidebarToolVisible(context: Context, toolId: String, visible: Boolean) {
        prefs(context).edit().putBoolean(KEY_SIDEBAR_TOOL_PREFIX + toolId, visible).apply()
    }

    fun buildSearchUrl(context: Context, query: String): String =
        getSearchEngine(context).buildQueryUrl(query)
}
