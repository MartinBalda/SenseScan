package com.sensescan.ui

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists [SenseScanLanguage] across restarts in [SharedPreferences].
 *
 * Mirrors [TorchSettingsStore]'s shape. Defaults to [SenseScanLanguage.SYSTEM]; a stored
 * value that no longer names an enum constant -- an older or newer build's name, or a
 * preferences file edited outside the app -- also falls back to
 * [SenseScanLanguage.SYSTEM] rather than crashing the settings screen.
 */
internal class LanguageSettingsStore(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): SenseScanLanguage {
        val stored = preferences.getString(KEY_LANGUAGE, null) ?: return SenseScanLanguage.SYSTEM
        return runCatching { SenseScanLanguage.valueOf(stored) }.getOrDefault(SenseScanLanguage.SYSTEM)
    }

    fun save(language: SenseScanLanguage) {
        preferences.edit().putString(KEY_LANGUAGE, language.name).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "language_settings"
        const val KEY_LANGUAGE = "language"
    }
}
