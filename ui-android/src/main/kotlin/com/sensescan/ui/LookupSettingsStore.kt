package com.sensescan.ui

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists the product-lookup switch across restarts in [SharedPreferences], exactly
 * like [TorchSettingsStore] persists a single value. Off by default -- acceptance
 * criterion 1 ("with the switch off, nothing is sent, and behaviour is today's").
 */
internal class LookupSettingsStore(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = preferences.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "product_lookup_settings"
        const val KEY_ENABLED = "enabled"
    }
}
