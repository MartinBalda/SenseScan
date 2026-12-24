package com.sensescan.ui

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists the "Read details after the result" switch in [SharedPreferences], like
 * [LookupSettingsStore]. Off by default: the voice says the one-sentence summary, and the
 * "Read details" button speaks the details on request.
 */
internal class DetailsReadingStore(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = preferences.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "details_reading_settings"
        const val KEY_ENABLED = "enabled"
    }
}

/**
 * The Details section as one text to speak: every line in screen order, one sentence each. These
 * are the lines the screen shows, so what is heard is what is written; a Wi-Fi password is never
 * among them (it is reachable only through "Show password").
 */
internal fun ResultDetailLines.spokenText(): String = all.joinToString(". ") { it.trimEnd('.', ' ') }
