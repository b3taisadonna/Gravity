package com.blockbrowser.app.browser

import android.graphics.Bitmap
import com.blockbrowser.app.devtools.UserAgentMode

data class BrowserTab(
    val id: Long,
    val page: EnginePage,
    var title: String = "Neuer Tab",
    var url: String = "about:blank",
    var isDesktopMode: Boolean = false,
    var uaMode: UserAgentMode = UserAgentMode.AUTO,
    var isStartPage: Boolean = false,
    var favicon: Bitmap? = null
)
