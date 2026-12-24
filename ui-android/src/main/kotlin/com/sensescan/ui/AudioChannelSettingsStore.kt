package com.sensescan.ui

import android.content.Context
import android.content.SharedPreferences
import com.sensescan.guidance.audio.AudioChannel

/**
 * Persists the user's [AudioChannel] choice («Canal de audio») across restarts, in the
 * same shape as [TorchSettingsStore]: one value, its own default and unknown-value
 * fallback.
 *
 * Defaults to [AudioChannel.DEFAULT] (accessibility). A stored value that no longer names
 * a channel also falls back to it rather than crashing a screen.
 */
internal class AudioChannelSettingsStore(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): AudioChannel {
        val stored = preferences.getString(KEY_CHANNEL, null) ?: return AudioChannel.DEFAULT
        return runCatching { AudioChannel.valueOf(stored) }.getOrDefault(AudioChannel.DEFAULT)
    }

    fun save(channel: AudioChannel) {
        preferences.edit().putString(KEY_CHANNEL, channel.name).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "audio_channel_settings"
        const val KEY_CHANNEL = "audio_channel"
    }
}
