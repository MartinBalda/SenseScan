package com.sensescan.ui

import android.content.Context
import android.content.SharedPreferences

/**
 * Remembers whether the scan screen's first-time hint (H4) has already been spoken, in
 * [SharedPreferences], so it is said once and never on a later open.
 *
 * Only set by the caller after the hint was actually handed to the speech engine: a hint
 * dropped because the engine was not ready yet must stay unseen, or a first-time user
 * would never hear it.
 */
internal class FirstTimeHintStore(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun isSeen(): Boolean = preferences.getBoolean(KEY_SEEN, false)

    fun markSeen() {
        preferences.edit().putBoolean(KEY_SEEN, true).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "first_time_hint"
        const val KEY_SEEN = "scan_hint_seen"
    }
}
