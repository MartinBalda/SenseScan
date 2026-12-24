package com.sensescan.ui

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate

/**
 * SenseScan's own appearance choice, independent of the host app's and the phone's.
 * Persisted by [ThemeSettingsStore]; applied per screen through [applyTo].
 *
 * Applied with AppCompat's per-activity local night mode
 * (`AppCompatDelegate.localNightMode`), never `AppCompatDelegate.setDefaultNightMode`:
 * the latter changes every activity of the host app. Local night mode is used instead
 * of folding night bits into the configuration context [SenseScanLanguage.wrap] builds
 * because AppCompat re-derives `uiMode` from its own night mode in `attachBaseContext`
 * and would override such a fold; the delegate is the supported way to set it.
 */
enum class SenseScanTheme(internal val nightMode: Int) {

    /** The default: follows the phone, exactly today's behaviour. */
    SYSTEM(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM),
    DARK(AppCompatDelegate.MODE_NIGHT_YES),
    LIGHT(AppCompatDelegate.MODE_NIGHT_NO),
    ;

    companion object {
        /**
         * Applies the stored choice to [activity] only, and returns it so the caller can
         * remember it for [isStale]. Call it from `onCreate` before `super.onCreate`.
         */
        fun applyTo(activity: AppCompatActivity): SenseScanTheme {
            val choice = ThemeSettingsStore(activity.applicationContext).load()
            activity.delegate.localNightMode = choice.nightMode
            return choice
        }

        /**
         * True when [applied] -- the choice a screen resolved through [applyTo] -- no
         * longer matches what [ThemeSettingsStore] holds: the user changed it in
         * [ChannelSettingsActivity] while the screen sat in the back stack.
         */
        fun isStale(applied: SenseScanTheme, context: Context): Boolean =
            ThemeSettingsStore(context.applicationContext).load() != applied
    }
}
