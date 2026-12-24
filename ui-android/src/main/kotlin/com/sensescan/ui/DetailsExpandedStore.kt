package com.sensescan.ui

import android.content.Context
import android.content.SharedPreferences

/**
 * Remembers whether the person left the result's Details expanded or collapsed, in
 * [SharedPreferences] like [DetailsReadingStore]. Expanded until they choose otherwise. One
 * choice serves the camera and the image screen, every later result, rotations and restarts.
 */
internal class DetailsExpandedStore(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun isExpanded(): Boolean = preferences.getBoolean(KEY_EXPANDED, true)

    fun setExpanded(expanded: Boolean) {
        preferences.edit().putBoolean(KEY_EXPANDED, expanded).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "details_expanded_state"
        const val KEY_EXPANDED = "expanded"
    }
}
