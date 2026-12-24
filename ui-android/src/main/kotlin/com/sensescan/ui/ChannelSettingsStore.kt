package com.sensescan.ui

import android.content.Context
import android.content.SharedPreferences
import com.sensescan.guidance.channels.GuidanceChannels
import com.sensescan.guidance.channels.GuidanceSounds

/**
 * Persists [GuidanceChannels] across restarts in [SharedPreferences].
 *
 * Defaults to every guidance channel on, voice guidance included (T16; see
 * [GuidanceChannels]'s own KDoc for why). [GuidanceChannels]'s own constructor refuses a
 * configuration with guidance tones, haptics and voice guidance all off; if the stored
 * values would produce one (for example, a preferences file edited or corrupted
 * outside the app), [load] falls back to the all-on default instead of crashing on
 * that `require`.
 */
internal class ChannelSettingsStore(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): GuidanceChannels {
        val tones = preferences.getBoolean(KEY_GUIDANCE_TONES, true)
        val ping = preferences.getBoolean(KEY_SEARCH_PING, true)
        val haptics = preferences.getBoolean(KEY_HAPTICS, true)
        val voiceGuidance = preferences.getBoolean(KEY_VOICE_GUIDANCE, true)
        return try {
            GuidanceChannels(
                guidanceTones = tones,
                searchPing = ping,
                haptics = haptics,
                voiceGuidance = voiceGuidance,
            )
        } catch (e: IllegalArgumentException) {
            GuidanceChannels()
        }
    }

    /**
     * Saves [channels]. A save with a sound on forgets what the scan screen's switch
     * silenced, so a stale memory is never restored.
     */
    fun save(channels: GuidanceChannels) {
        editorFor(channels).apply()
    }

    private fun editorFor(channels: GuidanceChannels): SharedPreferences.Editor {
        val editor = preferences.edit()
            .putBoolean(KEY_GUIDANCE_TONES, channels.guidanceTones)
            .putBoolean(KEY_SEARCH_PING, channels.searchPing)
            .putBoolean(KEY_HAPTICS, channels.haptics)
            .putBoolean(KEY_VOICE_GUIDANCE, channels.voiceGuidance)
        if (channels.soundsOn) editor.remove(KEY_SILENCED_GUIDANCE_TONES).remove(KEY_SILENCED_SEARCH_PING)
        return editor
    }

    /**
     * The scan screen's «Sounds» switch ([GuidanceChannels.withSounds]): off remembers which
     * sounds were on, on restores them. Saves and returns the result; null, with nothing
     * saved, when the change would leave no guidance.
     */
    fun applySounds(current: GuidanceChannels, enabled: Boolean): GuidanceChannels? {
        val updated = current.withSounds(enabled, restore = if (enabled) silenced() else null) ?: return null
        // One edit, so the channels and the memory are never written apart.
        val editor = editorFor(updated)
        if (!enabled) {
            editor.putBoolean(KEY_SILENCED_GUIDANCE_TONES, current.guidanceTones)
                .putBoolean(KEY_SILENCED_SEARCH_PING, current.searchPing)
        }
        editor.apply()
        return updated
    }

    private fun silenced(): GuidanceSounds? {
        if (!preferences.contains(KEY_SILENCED_GUIDANCE_TONES)) return null
        return GuidanceSounds(
            guidanceTones = preferences.getBoolean(KEY_SILENCED_GUIDANCE_TONES, false),
            searchPing = preferences.getBoolean(KEY_SILENCED_SEARCH_PING, false),
        )
    }

    private companion object {
        const val PREFERENCES_NAME = "channel_settings"
        const val KEY_GUIDANCE_TONES = "guidance_tones"
        const val KEY_SEARCH_PING = "search_ping"
        const val KEY_HAPTICS = "haptics"
        const val KEY_VOICE_GUIDANCE = "voice_guidance"
        const val KEY_SILENCED_GUIDANCE_TONES = "silenced_guidance_tones"
        const val KEY_SILENCED_SEARCH_PING = "silenced_search_ping"
    }
}
