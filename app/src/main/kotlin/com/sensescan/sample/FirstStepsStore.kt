package com.sensescan.sample

import android.content.Context
import android.content.SharedPreferences

/**
 * Remembers that the "First steps" guide was opened on its own, in [SharedPreferences], so a
 * fresh install gets it once and never again.
 *
 * The preferences file and its first two keys come from earlier versions, which suggested the
 * guide with a card on home and one spoken line. An install that already has either of those
 * set has met the guide, so it never gets the onboarding either: that is why this store keeps
 * the old file name and reads the old keys.
 */
internal class FirstStepsStore(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    /** Whether the onboarding was opened on its own before: by this version, or, as the old card and spoken line, by an earlier one. */
    fun isShown(): Boolean =
        preferences.getBoolean(KEY_SHOWN, false) ||
            preferences.getBoolean(KEY_LEGACY_SUGGESTED, false) ||
            preferences.getBoolean(KEY_LEGACY_CARD_DISMISSED, false)

    /** Marks the onboarding as shown. Called as soon as it opens, so killing the app never opens it twice. */
    fun markShown() {
        preferences.edit().putBoolean(KEY_SHOWN, true).apply()
    }

    /** True exactly once on a fresh install: asks whether it is due and, if so, marks it shown in the same step. */
    fun claimFirstLaunch(): Boolean {
        if (isShown()) return false
        markShown()
        return true
    }

    private companion object {
        const val PREFERENCES_NAME = "guide_suggestion"
        const val KEY_SHOWN = "first_steps_shown"

        // Set by earlier versions (the spoken suggestion and the first-use card).
        const val KEY_LEGACY_SUGGESTED = "suggested"
        const val KEY_LEGACY_CARD_DISMISSED = "card_dismissed"
    }
}
