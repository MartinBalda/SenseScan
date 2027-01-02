package com.sensescan.ui

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * SenseScan's own language choice, independent of the host app's and the phone's.
 * Persisted by [LanguageSettingsStore]; applied per screen through [wrap].
 *
 * `:ui-android` is a library meant to be independent of any host application, so this deliberately does not use
 * [androidx.appcompat.app.AppCompatDelegate.setApplicationLocales] or Android's own
 * per-app language mechanism (`locales_config.xml`, `android:localeConfig`): either
 * would change the whole host app's language, not just SenseScan's own screens and
 * voice.
 */
enum class SenseScanLanguage {

    /**
     * The default: SenseScan follows the host app's own current locale, exactly
     * today's behaviour. [wrap] leaves the context unchanged for this choice.
     */
    SYSTEM,
    ENGLISH,
    SPANISH,
    ;

    /**
     * The [Locale] SenseScan's screens and voice use for this choice, given [baseLocale]
     * -- the host app's own current locale (typically the phone's system locale, unless
     * the host itself already overrides it).
     *
     * [SYSTEM] returns [baseLocale] unchanged. [ENGLISH] and [SPANISH] each resolve to
     * their own bare language locale *unless* [baseLocale] already speaks that language,
     * in which case [baseLocale] itself is kept so its region survives: a phone set to
     * Spanish (Mexico) with SenseScan's own choice set to SPANISH keeps "es-MX" rather
     * than falling back to a bare "es", so number and date formatting
     * ([java.text.NumberFormat] in [ChannelSettingsActivity], the `:guidance-core`
     * formatters `ScannedContentDetails` calls) stays consistent with what the phone
     * would already show without this feature. A phone in English choosing SPANISH, or
     * a phone in Spanish choosing ENGLISH, has no matching region to preserve, so it
     * gets the bare language locale instead.
     */
    fun effectiveLocale(baseLocale: Locale): Locale = when (this) {
        SYSTEM -> baseLocale

        ENGLISH -> if (baseLocale.language.equals(Locale.ENGLISH.language, ignoreCase = true)) {
            baseLocale
        } else {
            Locale.ENGLISH
        }

        SPANISH -> if (baseLocale.language.equals(SPANISH_LANGUAGE_TAG, ignoreCase = true)) {
            baseLocale
        } else {
            Locale.forLanguageTag(SPANISH_LANGUAGE_TAG)
        }
    }

    companion object {
        private const val SPANISH_LANGUAGE_TAG = "es"

        /**
         * Wraps [base] in a configuration context carrying the effective [Locale] for
         * the choice stored in [LanguageSettingsStore], read from [base] itself. Every
         * `:ui-android` activity that shows text calls this from `attachBaseContext`
         * (see [ChannelSettingsActivity.attachBaseContext]'s KDoc), so its resources --
         * and any locale it later reads from
         * `resources.configuration.locales[0]` to pass to `:guidance-core`'s formatters,
         * or to construct [com.sensescan.feedback.speech.SpeechRenderer] -- reflect the
         * chosen language rather than the host app's own.
         *
         * Returns [base] unchanged for [SYSTEM]: today's behaviour, exactly -- no new
         * configuration context is created at all, so nothing about the host app's own
         * locale handling changes for the default choice.
         */
        fun wrap(base: Context): Context = wrapWith(base, LanguageSettingsStore(base).load())

        /** [wrap] for a [choice] already read, so the context and the remembered choice come from one read. */
        private fun wrapWith(base: Context, choice: SenseScanLanguage): Context {
            if (choice == SYSTEM) return base
            val baseLocale = base.resources.configuration.locales[0]
            val locale = choice.effectiveLocale(baseLocale)
            val configuration = Configuration(base.resources.configuration)
            configuration.setLocale(locale)
            return base.createConfigurationContext(configuration)
        }

        /**
         * [wrap], but also reports which [SenseScanLanguage] choice it resolved [base]
         * with, so the caller can remember it (see [AppliedLanguage]) and later ask
         * [isStale] without ever reading a [android.content.res.Configuration] again --
         * an activity calls this from `attachBaseContext` and keeps the returned
         * [AppliedLanguage.choice] in a field for the [isStale] check in `onResume`.
         */
        fun wrapAndRemember(base: Context): AppliedLanguage {
            val choice = LanguageSettingsStore(base).load()
            return AppliedLanguage(wrapWith(base, choice), choice)
        }

        /**
         * True when [applied] -- the [SenseScanLanguage] choice a screen resolved through
         * [wrapAndRemember] when it was created (or last recreated) -- no longer matches
         * what [LanguageSettingsStore] holds for [context] today: the user changed it in
         * [ChannelSettingsActivity] while the screen sat in the back stack. The caller
         * recreates itself from `onResume` when this is true.
         *
         * Deliberately never reads a [android.content.res.Configuration] or any locale at
         * all, unlike the `isStale(screen: Context)` this replaces:
         * that one compared `screen.resources.configuration.locales[0]` against
         * `wrap(screen.applicationContext)`'s locale, which stayed permanently -- and
         * wrongly -- "stale" whenever a host applied its own locale at the activity level
         * without that override ever reaching the application context (AppCompat's
         * per-app language on API 26-32, for instance): [ScanActivity.onResume] and the
         * sample `MainActivity.onResume` call [android.app.Activity.recreate] on every
         * `isStale` true, so a comparison that can never agree again is an infinite
         * recreate loop. Comparing [applied] against [LanguageSettingsStore] instead is
         * immune to any locale a host -- or anything else -- happens to be showing:
         * the only thing that can make this true is SenseScan's own choice actually
         * changing.
         */
        fun isStale(applied: SenseScanLanguage, context: Context): Boolean {
            val current = LanguageSettingsStore(context.applicationContext).load()
            return current != applied
        }
    }
}

/**
 * What [SenseScanLanguage.wrapAndRemember] resolved for one screen: the [context] to use
 * from `attachBaseContext` onward, and the [choice] that produced it -- kept by the caller
 * (an activity field) so a later [SenseScanLanguage.isStale] call never needs to read a
 * [android.content.res.Configuration] at all, only compare [choice] against whatever
 * [LanguageSettingsStore] holds by then.
 */
data class AppliedLanguage(val context: Context, val choice: SenseScanLanguage)
