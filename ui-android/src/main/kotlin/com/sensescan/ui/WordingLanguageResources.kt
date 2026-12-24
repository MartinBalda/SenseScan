package com.sensescan.ui

import android.content.res.Resources
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.guidance.wording.PluralKey
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.SenseScanWording
import com.sensescan.guidance.wording.WordingLanguage

/**
 * The language these resources speak, for reading the shared wording catalog.
 *
 * It resolves through the `sensescan_speech_language` marker ("en" in `values`, "es" in
 * `values-es`), so it follows exactly the resource set these [Resources] would pick for any
 * other string: a Spanish-wrapped context reads Spanish, and a locale with no translation
 * falls back to English, as the default resource set does. `SpeechLanguage` reads the same
 * marker.
 */
fun Resources.wordingLanguage(): WordingLanguage =
    WordingLanguage.fromLanguageTag(getString(R.string.sensescan_speech_language))

/** The catalog phrase for [key], in the language of these resources, with [args] in its placeholders. */
fun Resources.wordingText(key: PhraseKey, vararg args: Any?): String =
    SenseScanWording.catalog.text(key, wordingLanguage(), *args)

/**
 * The catalog form of [key] for [count], in the language of these resources, with [args] in its
 * placeholders, as `getQuantityString(id, count, args)` gives it: pass [count] in [args] too when
 * the form prints it.
 */
fun Resources.wordingQuantityText(key: PluralKey, count: Int, vararg args: Any?): String =
    SenseScanWording.catalog.quantityText(key, wordingLanguage(), count, *args)

/**
 * The core result-wording context for these resources: the catalog language from
 * [wordingLanguage], the formatting locale from the configuration's first locale (region
 * included, which can differ from the wording language), and [today] for expiry checks.
 */
internal fun Resources.resultWording(today: Gs1Date = todayAsGs1Date()): ResultWording =
    ResultWording(wordingLanguage(), configuration.locales[0], today)
