package com.sensescan.ui

import android.content.Context
import java.util.Locale

/**
 * Picks the [Locale] SenseScan's voice speaks in: the language of the strings actually
 * shown, not the phone's own language.
 *
 * The app ships English (default `values/`) and Spanish (`values-es/`). A phone set to
 * Portuguese or French shows the English strings, so speaking them with a Portuguese or
 * French voice would be wrong. `sensescan_speech_language` carries the language tag of
 * whichever strings the context resolves ("en" or "es"); when the context's own locale
 * already speaks that language it is kept, so its region (es-AR, en-GB) still picks the
 * right voice.
 */
object SpeechLanguage {

    /** The speech [Locale] for [context], which must be the one the screen's text comes from. */
    fun localeFor(context: Context): Locale = resolve(
        stringsLanguage = context.getString(R.string.sensescan_speech_language),
        contextLocale = context.resources.configuration.locales[0],
    )

    internal fun resolve(stringsLanguage: String, contextLocale: Locale): Locale =
        if (contextLocale.language.equals(stringsLanguage, ignoreCase = true)) {
            contextLocale
        } else {
            Locale.forLanguageTag(stringsLanguage)
        }
}
