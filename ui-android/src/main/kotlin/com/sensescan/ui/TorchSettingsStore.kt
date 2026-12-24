package com.sensescan.ui

import android.content.Context
import android.content.SharedPreferences
import com.sensescan.guidance.torch.TorchMode

/**
 * Persists the user's [TorchMode] choice across restarts in [SharedPreferences].
 *
 * Mirrors [ChannelSettingsStore]'s shape but for a single value rather than four
 * independent switches -- kept as its own store, rather than folded into
 * [ChannelSettingsStore], since torch mode is not a [com.sensescan.guidance.channels.Channel]
 * and has its own default and unknown-value fallback.
 *
 * Defaults to [TorchMode.AUTOMATIC]. A stored value that no longer names an enum
 * constant -- an older or newer build's name, or a preferences file edited outside the
 * app -- also falls back to [TorchMode.AUTOMATIC] rather than crashing the settings
 * screen.
 */
internal class TorchSettingsStore(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): TorchMode {
        val stored = preferences.getString(KEY_MODE, null) ?: return TorchMode.AUTOMATIC
        return runCatching { TorchMode.valueOf(stored) }.getOrDefault(TorchMode.AUTOMATIC)
    }

    fun save(mode: TorchMode) {
        preferences.edit().putString(KEY_MODE, mode.name).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "torch_settings"
        const val KEY_MODE = "torch_mode"
    }
}
