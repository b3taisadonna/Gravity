package com.blockbrowser.app.ui

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import com.blockbrowser.app.R
import com.blockbrowser.app.browser.AdBlockManager
import com.blockbrowser.app.settings.SettingsManager
import com.blockbrowser.app.theme.AppTheme
import com.blockbrowser.app.theme.ThemeManager
import com.google.android.material.color.MaterialColors
import com.google.android.material.switchmaterial.SwitchMaterial

/**
 * Side panel with two pages, built like the browser sidebar setup:
 *  - SETUP: show/hide sidebar tools and the sidebar itself.
 *  - SETTINGS: quick settings (theme, layout, privacy, AI chat).
 */
class SidebarPanelController(
    private val activity: AppCompatActivity,
    private val scrim: View,
    private val panel: View,
    private val titleView: TextView,
    private val content: LinearLayout,
    private val closeButton: View,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun applySidebar()
        fun openAllSettings()
        fun openExtensions()
        fun openBuffy()
        fun setAdBlockEnabled(enabled: Boolean)
        fun isAdBlockEnabled(): Boolean
        fun setVpnEnabled(enabled: Boolean)
        fun isVpnActive(): Boolean
        fun clearBrowsingData()
        fun selectTheme(theme: AppTheme)
    }

    enum class Page { SETUP, SETTINGS }

    var currentPage: Page? = null
        private set

    val isOpen: Boolean
        get() = currentPage != null

    init {
        closeButton.setOnClickListener { close() }
        scrim.setOnClickListener { close() }
    }

    fun open(page: Page) {
        currentPage = page
        scrim.visibility = View.VISIBLE
        panel.visibility = View.VISIBLE
        render()
    }

    fun close() {
        currentPage = null
        scrim.visibility = View.GONE
        panel.visibility = View.GONE
    }

    // ---------- Rendering ----------

    private fun render() {
        content.removeAllViews()
        when (currentPage) {
            Page.SETUP -> renderSetup()
            Page.SETTINGS -> renderSettings()
            null -> Unit
        }
    }

    private fun renderSetup() {
        titleView.text = "Seitenleiste einrichten"

        addSection("Werkzeuge")
        val tools = listOf(
            Triple("tasks", "Tasks", R.drawable.ic_layers),
            Triple("home", "Startseite", R.drawable.ic_home),
            Triple("soundcloud", "SoundCloud", R.drawable.ic_soundcloud),
            Triple("buffy", "Buffy KI-Chat", R.drawable.ic_buffy),
            Triple("favorites", "Favoriten", R.drawable.ic_heart),
            Triple("history", "Verlauf", R.drawable.ic_history),
            Triple("extensions", "Erweiterungen", R.drawable.ic_extension),
            Triple("settings", "Einstellungen", R.drawable.ic_settings)
        )
        tools.forEach { (id, label, icon) ->
            addSwitchRow(icon, label, SettingsManager.isSidebarToolVisible(activity, id)) { checked ->
                SettingsManager.setSidebarToolVisible(activity, id, checked)
                callbacks.applySidebar()
            }
        }

        addSection("Seitenleiste")
        addSwitchRow(
            R.drawable.ic_tabs,
            "Seitenleiste anzeigen",
            SettingsManager.isSidebarVisible(activity)
        ) { checked ->
            SettingsManager.setSidebarVisible(activity, checked)
            callbacks.applySidebar()
        }
        addActionRow(R.drawable.ic_extension, "Erweiterungen verwalten", "Add-ons und Skripte") {
            close()
            callbacks.openExtensions()
        }

        addSection("KI")
        addActionRow(R.drawable.ic_buffy, "Buffy KI-Chat", "Kostenlos, ohne API-Schlüssel") {
            close()
            callbacks.openBuffy()
        }
    }

    private fun renderSettings() {
        titleView.text = "Einstellungen"

        addActionRow(R.drawable.ic_settings, "Alle Einstellungen öffnen", "Suche, Startseite, KI-Chat und mehr") {
            close()
            callbacks.openAllSettings()
        }

        addSection("Design")
        addThemeRow()

        addSection("Layout")
        addSwitchRow(
            R.drawable.ic_tabs,
            "Seitenleiste anzeigen",
            SettingsManager.isSidebarVisible(activity)
        ) { checked ->
            SettingsManager.setSidebarVisible(activity, checked)
            callbacks.applySidebar()
            render()
        }
        addActionRow(R.drawable.ic_tabs, "Seitenleiste einrichten", "Werkzeuge ein- und ausblenden") {
            open(Page.SETUP)
        }
        addSwitchRow(
            R.drawable.ic_desktop,
            "Desktop-Website",
            SettingsManager.isDefaultDesktopSite(activity)
        ) { checked ->
            SettingsManager.setDefaultDesktopSite(activity, checked)
        }

        addSection("Startseite")
        val home = SettingsManager.getHomePage(activity)
        val homeLabel = if (home == SettingsManager.START_PAGE_URL) "Speed Dial (Standard)" else home
        addActionRow(R.drawable.ic_home, "Startseite", homeLabel) {
            close()
            callbacks.openAllSettings()
        }

        addSection("Datenschutz & Sicherheit")
        addSwitchRow(
            R.drawable.ic_shield,
            "Werbeblocker",
            callbacks.isAdBlockEnabled()
        ) { checked ->
            callbacks.setAdBlockEnabled(checked)
        }
        addSwitchRow(
            R.drawable.ic_code,
            "JavaScript",
            SettingsManager.isJavaScriptEnabled(activity)
        ) { checked ->
            SettingsManager.setJavaScriptEnabled(activity, checked)
        }
        addSwitchRow(
            R.drawable.ic_tabs,
            "DOM-Speicher",
            SettingsManager.isDomStorageEnabled(activity)
        ) { checked ->
            SettingsManager.setDomStorageEnabled(activity, checked)
        }
        addSwitchRow(
            R.drawable.ic_lock,
            "System-VPN Ad-Block",
            callbacks.isVpnActive()
        ) { checked ->
            callbacks.setVpnEnabled(checked)
        }
        addActionRow(R.drawable.ic_delete, "Browserdaten löschen", "Cache, Verlauf und Cookies") {
            confirmClearData()
        }
    }

    // ---------- Rows ----------

    private fun addSection(title: String) {
        content.addView(TextView(activity).apply {
            text = title
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.04f
            setTextColor(primaryColor())
            setPadding(dp(12), dp(16), dp(12), dp(4))
        })
    }

    private fun addActionRow(iconRes: Int, title: String, summary: String, onClick: () -> Unit) {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            isClickable = true
            isFocusable = true
            setBackgroundResource(selectableBackground())
            setOnClickListener { onClick() }
        }
        row.addView(iconCircle(iconRes))
        row.addView(textColumn(title, summary))
        row.addView(ImageView(activity).apply {
            setImageResource(R.drawable.ic_chevron_right)
            alpha = 0.6f
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
        })
        content.addView(row)
    }

    private fun addSwitchRow(iconRes: Int, title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        row.addView(iconCircle(iconRes))
        row.addView(textColumn(title, null))
        row.addView(SwitchMaterial(activity).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, value -> onChange(value) }
        })
        content.addView(row)
    }

    private fun addThemeRow() {
        val themes = listOf(
            AppTheme.NEON to "Neon",
            AppTheme.LIGHT to "Hell",
            AppTheme.DARK to "Dunkel",
            AppTheme.MIDNIGHT_BLUE to "Blau",
            AppTheme.FOREST to "Wald",
            AppTheme.HIGH_CONTRAST to "Kontrast"
        )
        val current = ThemeManager.getSavedTheme(activity)
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        themes.forEach { (theme, label) ->
            val selected = theme == current
            val column = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                isClickable = true
                isFocusable = true
                setPadding(dp(2), dp(4), dp(2), dp(4))
                setOnClickListener { callbacks.selectTheme(theme) }
            }
            val color = when (theme) {
                AppTheme.NEON -> Color.parseColor("#1F6FEB")
                AppTheme.LIGHT -> Color.parseColor("#ECEFF1")
                AppTheme.DARK -> Color.parseColor("#121212")
                AppTheme.MIDNIGHT_BLUE -> Color.parseColor("#0D47A1")
                AppTheme.FOREST -> Color.parseColor("#2E7D32")
                AppTheme.HIGH_CONTRAST -> Color.parseColor("#FFD600")
            }
            val circle = View(activity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    if (selected) {
                        setStroke(dp(2), primaryColor())
                    } else {
                        setStroke(dp(1), ColorUtils.setAlphaComponent(onSurfaceColor(), 80))
                    }
                }
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { bottomMargin = dp(4) }
            }
            column.addView(circle)
            column.addView(TextView(activity).apply {
                text = label
                textSize = 9f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(onSurfaceColor())
                alpha = if (selected) 1f else 0.7f
            })
            row.addView(column)
        }
        content.addView(row)
    }

    private fun textColumn(title: String, summary: String?): LinearLayout {
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(activity).apply {
            text = title
            textSize = 14f
            setTextColor(onSurfaceColor())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (!summary.isNullOrBlank()) {
            col.addView(TextView(activity).apply {
                text = summary
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(ColorUtils.setAlphaComponent(onSurfaceColor(), 150))
            })
        }
        return col
    }

    private fun iconCircle(iconRes: Int): FrameLayout {
        val size = dp(34)
        val frame = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(10) }
            setBackgroundResource(R.drawable.bg_icon_circle)
        }
        frame.addView(ImageView(activity).apply {
            setImageResource(iconRes)
            layoutParams = FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
        })
        return frame
    }

    private fun confirmClearData() {
        AlertDialog.Builder(activity)
            .setTitle("Browserdaten löschen")
            .setMessage("Möchten Sie Verlauf, Cache und Cookies wirklich löschen?")
            .setPositiveButton("Löschen") { _, _ ->
                callbacks.clearBrowsingData()
                close()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    // ---------- Helpers ----------

    private fun dp(value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()

    private fun onSurfaceColor(): Int =
        MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)

    private fun primaryColor(): Int =
        MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.BLUE)

    private fun selectableBackground(): Int {
        val tv = TypedValue()
        activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        return tv.resourceId
    }
}
