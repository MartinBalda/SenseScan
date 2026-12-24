package com.sensescan.ui

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists [SenseScanTheme] across restarts in [SharedPreferences].
 *
 * Mirrors [LanguageSettingsStore]. Defaults to [SenseScanTheme.SYSTEM]; a stored value
 * that no longer names an enum constant also falls back to [SenseScanTheme.SYSTEM]
 * rather than crashing the settings screen.
 */
internal class ThemeSettingsStore(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): SenseScanTheme {
        val stored = preferences.getString(KEY_THEME, null) ?: return SenseScanTheme.SYSTEM
        return runCatching { SenseScanTheme.valueOf(stored) }.getOrDefault(SenseScanTheme.SYSTEM)
    }

    fun save(theme: SenseScanTheme) {
        preferences.edit().putString(KEY_THEME, theme.name).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "theme_settings"
        const val KEY_THEME = "theme"
    }
}
