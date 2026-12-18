package com.blockbrowser.app.theme

import android.app.Activity
import android.content.Context
import com.blockbrowser.app.R

/**
 * Theme ("Design") switcher. Each theme maps to a style in themes.xml.
 * Switching requires an Activity recreate() to apply (standard Android pattern
 * for runtime theme changes).
 */
enum class AppTheme(val styleRes: Int, val displayName: String) {
    NEON(R.style.Theme_Gravity_Neon, "Neon (Standard)"),
    LIGHT(R.style.Theme_Gravity, "Hell"),
    DARK(R.style.Theme_Gravity_Dark, "Dunkel"),
    MIDNIGHT_BLUE(R.style.Theme_Gravity_MidnightBlue, "Mitternachtsblau"),
    FOREST(R.style.Theme_Gravity_Forest, "Wald"),
    HIGH_CONTRAST(R.style.Theme_Gravity_HighContrast, "Hoher Kontrast");

    companion object {
        fun fromName(name: String?): AppTheme =
            values().firstOrNull { it.name == name } ?: NEON
    }
}

object ThemeManager {
    private const val PREFS = "gravity_browser_prefs"
    private const val KEY_THEME = "selected_theme"
    private const val KEY_NEON_MIGRATED = "neon_migrated_v1"

    /**
     * Returns the saved theme. The old default "Hell" is migrated once to the new
     * Neon theme, so existing installs get the redesigned surface after the update.
     */
    fun getSavedTheme(context: Context): AppTheme {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_NEON_MIGRATED, false)) {
            val stored = prefs.getString(KEY_THEME, null)
            val editor = prefs.edit().putBoolean(KEY_NEON_MIGRATED, true)
            if (stored == null || stored == AppTheme.LIGHT.name) {
                editor.putString(KEY_THEME, AppTheme.NEON.name)
            }
            editor.apply()
        }
        return AppTheme.fromName(prefs.getString(KEY_THEME, AppTheme.NEON.name))
    }

    fun applyTheme(activity: Activity) {
        activity.setTheme(getSavedTheme(activity).styleRes)
    }

    /** Persist the choice and recreate the activity so the new style takes effect. */
    fun selectTheme(activity: Activity, theme: AppTheme) {
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_THEME, theme.name)
            .putBoolean(KEY_NEON_MIGRATED, true)
            .apply()
        activity.recreate()
    }
}
