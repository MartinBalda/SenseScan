package com.sensescan.ui

import android.content.Context
import android.content.SharedPreferences
import com.sensescan.guidance.speech.SpeechSettings

/**
 * Persists [SpeechSettings] across restarts in [SharedPreferences].
 *
 * Public: the host app's own tuning screen (`MainActivity` in `:app`) reads
 * and applies the same speech settings [ChannelSettingsActivity] writes, so the two
 * screens agree on voice, rate and volume without the host reimplementing storage.
 *
 * Mirrors [ChannelSettingsStore]'s shape. Loading goes through
 * [SpeechSettings.fromStored], which clamps rate and volume rather than rejecting them,
 * so a preferences file written by an older build (or edited outside the app) cannot
 * crash the settings screen or, worse, silence speech entirely.
 */
class SpeechSettingsStore(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): SpeechSettings = SpeechSettings.fromStored(
        voiceName = preferences.getString(KEY_VOICE_NAME, null),
        rateHundredths = preferences.getInt(KEY_RATE_HUNDREDTHS, SpeechSettings.MIN_RATE_HUNDREDTHS),
        volumeTenths = preferences.getInt(KEY_VOLUME_TENTHS, SpeechSettings.MAX_VOLUME_TENTHS),
        voiceEngine = preferences.getString(KEY_VOICE_ENGINE, null),
    )

    fun save(settings: SpeechSettings) {
        preferences.edit()
            .putString(KEY_VOICE_NAME, settings.voiceName)
            .putString(KEY_VOICE_ENGINE, settings.voiceEngine)
            .putInt(KEY_RATE_HUNDREDTHS, settings.rateHundredths)
            .putInt(KEY_VOLUME_TENTHS, settings.volumeTenths)
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "speech_settings"
        const val KEY_VOICE_NAME = "voice_name"
        const val KEY_VOICE_ENGINE = "voice_engine"

        // A new key rather than reusing "rate_tenths": the rate unit changed from tenths
        // to hundredths, and reading an old tenths value as hundredths would clamp it to
        // normal speed at best. The old key is simply ignored, so the rate restarts at 1x.
        const val KEY_RATE_HUNDREDTHS = "rate_hundredths"
        const val KEY_VOLUME_TENTHS = "volume_tenths"
    }
}
