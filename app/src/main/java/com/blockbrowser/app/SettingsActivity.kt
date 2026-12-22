package com.blockbrowser.app

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import com.blockbrowser.app.browser.GeckoEngine
import com.blockbrowser.app.data.HistoryManager
import com.blockbrowser.app.databinding.ActivitySettingsBinding
import com.blockbrowser.app.settings.BrowserEngine
import com.blockbrowser.app.settings.SearchEngine
import com.blockbrowser.app.settings.SettingsManager
import com.blockbrowser.app.theme.AppTheme
import com.blockbrowser.app.theme.ThemeManager
import com.google.android.material.color.MaterialColors
import com.google.android.material.switchmaterial.SwitchMaterial

/** Chrome-style full-screen settings screen. */
class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.settingsBackButton.setOnClickListener { finish() }
        buildSettings()
    }

    private fun buildSettings() {
        binding.settingsContainer.removeAllViews()

        addSection("Browser-Engine (HTML & JavaScript)")
        addSettingRow(
            R.drawable.ic_code,
            "Browser-Engine",
            SettingsManager.getBrowserEngine(this).displayName
        ) { showEnginePicker() }

        addSection("Suche und Startseite")
        addSettingRow(
            R.drawable.ic_search,
            "Suchmaschine",
            SettingsManager.getSearchEngine(this).displayName
        ) { showSearchEnginePicker() }
        addSettingRow(
            R.drawable.ic_home,
            "Startseite",
            displayHomePage()
        ) { showHomePageEditor() }

        addSection("Darstellung")
        addSwitchRow(
            R.drawable.ic_desktop,
            "Desktop-Website",
            "Neue Tabs standardmäßig im Desktop-Modus öffnen",
            SettingsManager.isDefaultDesktopSite(this)
        ) { checked ->
            SettingsManager.setDefaultDesktopSite(this, checked)
        }
        addSettingRow(
            R.drawable.ic_search,
            "Seitenzoom (Auflösung)",
            "${SettingsManager.getPageZoom(this)} %"
        ) { showPageZoomPicker() }
        addSettingRow(
            R.drawable.ic_palette,
            "Design",
            ThemeManager.getSavedTheme(this).displayName
        ) { showThemePicker() }

        addSection("Datenschutz und Sicherheit")
        addSwitchRow(
            R.drawable.ic_code,
            "JavaScript",
            "Interaktive Funktionen und Skripte auf Webseiten erlauben",
            SettingsManager.isJavaScriptEnabled(this)
        ) { checked ->
            SettingsManager.setJavaScriptEnabled(this, checked)
        }
        addSwitchRow(
            R.drawable.ic_tabs,
            "DOM-Speicher",
            "Webseiten dürfen Daten lokal speichern (HTML5)",
            SettingsManager.isDomStorageEnabled(this)
        ) { checked ->
            SettingsManager.setDomStorageEnabled(this, checked)
        }
        addSettingRow(
            R.drawable.ic_delete,
            "Browserdaten löschen",
            "Cache, Verlauf und Cookies entfernen"
        ) { confirmClearBrowserData() }

        addSection("Erweiterungen")
        addSettingRow(
            R.drawable.ic_extension,
            "Erweiterungen verwalten",
            "Firefox-Add-ons und integrierte Skripte"
        ) { openExtensionManager() }

        addSection("Buffy (KI-Chat)")
        addSettingRow(
            R.drawable.ic_buffy,
            "API-Schlüssel (optional)",
            if (SettingsManager.getBuffyApiKey(this).isBlank()) "Nicht gesetzt – Chat läuft kostenlos ohne Schlüssel" else "Gesetzt"
        ) {
            showBuffyFieldEditor(
                title = "API-Schlüssel (optional)",
                current = SettingsManager.getBuffyApiKey(this),
                hint = "Leer lassen für den kostenlosen Chat",
                secret = true
            ) { value -> SettingsManager.setBuffyApiKey(this, value) }
        }
        addSettingRow(
            R.drawable.ic_buffy,
            "API-Adresse",
            SettingsManager.getBuffyApiUrl(this)
        ) {
            showBuffyFieldEditor(
                title = "API-Adresse",
                current = SettingsManager.getBuffyApiUrl(this),
                hint = "https://…/chat/completions",
                secret = false
            ) { value ->
                val url = value.ifBlank { SettingsManager.DEFAULT_BUFFY_API_URL }
                SettingsManager.setBuffyApiUrl(
                    this,
                    if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                )
            }
        }
        addSettingRow(
            R.drawable.ic_buffy,
            "Modell",
            SettingsManager.getBuffyModel(this)
        ) {
            showBuffyFieldEditor(
                title = "Modell",
                current = SettingsManager.getBuffyModel(this),
                hint = "z. B. kilo-auto/free",
                secret = false
            ) { value ->
                SettingsManager.setBuffyModel(this, value.ifBlank { SettingsManager.DEFAULT_BUFFY_MODEL })
            }
        }
        addSettingRow(
            R.drawable.ic_buffy,
            "KI-Webseite",
            SettingsManager.getBuffyWebUrl(this)
        ) {
            showBuffyFieldEditor(
                title = "KI-Webseite",
                current = SettingsManager.getBuffyWebUrl(this),
                hint = "https://…",
                secret = false
            ) { value ->
                val url = value.ifBlank { SettingsManager.DEFAULT_BUFFY_WEB_URL }
                SettingsManager.setBuffyWebUrl(
                    this,
                    if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                )
            }
        }

        addSection("Info")
        addSettingRow(
            R.drawable.ic_info,
            "Über Gravity",
            "Version ${appVersionName()}"
        ) { showAboutDialog() }
    }

    // ---------- Chrome-style row builders ----------

    private fun addSection(title: String) {
        val header = TextView(this).apply {
            text = title
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themeColor(com.google.android.material.R.attr.colorPrimary, Color.BLUE))
            setPadding(dp(16), dp(20), dp(16), dp(6))
        }
        binding.settingsContainer.addView(header)
    }

    private fun addSettingRow(
        iconRes: Int,
        title: String,
        summary: String?,
        onClick: () -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(60)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            isClickable = true
            isFocusable = true
            setBackgroundResource(selectableBackground())
            setOnClickListener { onClick() }
        }
        row.addView(iconCircle(iconRes))
        row.addView(textColumn(title, summary, 1f))
        row.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_chevron_right)
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
        })
        binding.settingsContainer.addView(row)
    }

    private fun addSwitchRow(
        iconRes: Int,
        title: String,
        summary: String?,
        checked: Boolean,
        onChange: (Boolean) -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(60)
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        row.addView(iconCircle(iconRes))
        row.addView(textColumn(title, summary, 1f))
        val switch = SwitchMaterial(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, value -> onChange(value) }
        }
        row.addView(switch)
        binding.settingsContainer.addView(row)
    }

    private fun textColumn(title: String, summary: String?, weight: Float): LinearLayout {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
        }
        col.addView(TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(themeColor(com.google.android.material.R.attr.colorOnSurface, Color.DKGRAY))
        })
        if (!summary.isNullOrBlank()) {
            col.addView(TextView(this).apply {
                text = summary
                textSize = 13f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(
                    ColorUtils.setAlphaComponent(
                        themeColor(com.google.android.material.R.attr.colorOnSurface, Color.DKGRAY),
                        150
                    )
                )
            })
        }
        return col
    }

    private fun iconCircle(iconRes: Int): FrameLayout {
        val size = dp(40)
        val frame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(16) }
            setBackgroundResource(R.drawable.bg_icon_circle)
        }
        frame.addView(ImageView(this).apply {
            setImageResource(iconRes)
            layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
        })
        return frame
    }

    // ---------- Setting actions ----------

    private fun showSearchEnginePicker() {
        val engines = SearchEngine.values()
        val names = engines.map { it.displayName }.toTypedArray()
        val current = engines.indexOf(SettingsManager.getSearchEngine(this))
        AlertDialog.Builder(this)
            .setTitle("Suchmaschine")
            .setSingleChoiceItems(names, current) { dialog, which ->
                SettingsManager.setSearchEngine(this, engines[which])
                dialog.dismiss()
                buildSettings()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun displayHomePage(): String {
        val home = SettingsManager.getHomePage(this)
        return if (home == SettingsManager.START_PAGE_URL) "Speed Dial (Standard)" else home
    }

    private fun showHomePageEditor() {
        val current = SettingsManager.getHomePage(this)
        val input = EditText(this).apply {
            if (current != SettingsManager.START_PAGE_URL) {
                setText(current)
                setSelection(text.length)
            }
            hint = "Leer = Speed Dial"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        val container = FrameLayout(this).apply {
            val pad = dp(20)
            setPadding(pad, dp(8), pad, 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("Startseite")
            .setMessage("Leer lassen für die Speed-Dial-Startseite. Oder eine eigene Web-Adresse eingeben.")
            .setView(container)
            .setPositiveButton("Speichern") { _, _ ->
                val url = input.text.toString().trim()
                if (url.isBlank()) {
                    SettingsManager.setHomePage(this, SettingsManager.START_PAGE_URL)
                } else {
                    val validUrl = if (!url.startsWith("http://") && !url.startsWith("https://")) {
                        "https://$url"
                    } else {
                        url
                    }
                    SettingsManager.setHomePage(this, validUrl)
                }
                buildSettings()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showBuffyFieldEditor(
        title: String,
        current: String,
        hint: String,
        secret: Boolean,
        onSave: (String) -> Unit
    ) {
        val input = EditText(this).apply {
            setText(current)
            setSelection(text.length)
            this.hint = hint
            inputType = if (secret) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            }
            setSingleLine(true)
        }
        val container = FrameLayout(this).apply {
            val pad = dp(20)
            setPadding(pad, dp(8), pad, 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(container)
            .setPositiveButton("Speichern") { _, _ ->
                onSave(input.text.toString().trim())
                buildSettings()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showPageZoomPicker() {
        val options = SettingsManager.PAGE_ZOOM_OPTIONS
        val labels = options.map { "$it %" }.toTypedArray()
        val current = options.indexOf(SettingsManager.getPageZoom(this)).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Seitenzoom (Auflösung)")
            .setSingleChoiceItems(labels, current) { dialog, which ->
                SettingsManager.setPageZoom(this, options[which])
                dialog.dismiss()
                buildSettings()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showEnginePicker() {
        val engines = BrowserEngine.values()
        val names = engines.map { "${it.displayName}\n${it.summary}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Browser-Engine wählen")
            .setSingleChoiceItems(names, engines.indexOf(SettingsManager.getBrowserEngine(this))) { dialog, which ->
                SettingsManager.setBrowserEngine(this, engines[which])
                dialog.dismiss()
                buildSettings()
                Toast.makeText(this, "Engine geändert – Tabs werden neu geladen", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showThemePicker() {
        val themes = AppTheme.values()
        val names = themes.map { it.displayName }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Design wählen")
            .setSingleChoiceItems(names, themes.indexOf(ThemeManager.getSavedTheme(this))) { dialog, which ->
                dialog.dismiss()
                ThemeManager.selectTheme(this, themes[which])
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun confirmClearBrowserData() {
        AlertDialog.Builder(this)
            .setTitle("Browserdaten löschen")
            .setMessage("Möchten Sie Verlauf, Cache und Cookies wirklich löschen?")
            .setPositiveButton("Löschen") { _, _ -> clearBrowserData() }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun clearBrowserData() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        GeckoEngine.clearDataIfRunning()
        HistoryManager.clear(this)
        SettingsManager.pendingWebViewCacheClear = true
        Toast.makeText(this, R.string.settings_clear_data_success, Toast.LENGTH_SHORT).show()
    }

    private fun openExtensionManager() {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(MainActivity.EXTRA_OPEN_EXTENSIONS, true)
            }
        )
    }

    private fun showAboutDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(24), dp(24), dp(8))
        }
        container.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_gravity_logo)
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(72))
        })
        container.addView(TextView(this).apply {
            text = "Gravity"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(themeColor(com.google.android.material.R.attr.colorOnSurface, Color.DKGRAY))
            setPadding(0, dp(12), 0, 0)
        })
        container.addView(TextView(this).apply {
            text = "Version ${appVersionName()}"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(
                ColorUtils.setAlphaComponent(
                    themeColor(com.google.android.material.R.attr.colorOnSurface, Color.DKGRAY),
                    150
                )
            )
            setPadding(0, dp(4), 0, dp(8))
        })
        container.addView(TextView(this).apply {
            text = "Schneller, moderner Android-Browser mit Firefox-Erweiterungen, Werbeblocker und lokalem DNS-VPN."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(
                ColorUtils.setAlphaComponent(
                    themeColor(com.google.android.material.R.attr.colorOnSurface, Color.DKGRAY),
                    180
                )
            )
        })
        AlertDialog.Builder(this)
            .setView(container)
            .setPositiveButton("Schließen", null)
            .show()
    }

    // ---------- Helpers ----------

    private fun appVersionName(): String {
        return runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull() ?: "0.1.1"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun themeColor(attrRes: Int, fallback: Int): Int =
        MaterialColors.getColor(this, attrRes, fallback)

    private fun selectableBackground(): Int {
        val tv = android.util.TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        return tv.resourceId
    }
}
