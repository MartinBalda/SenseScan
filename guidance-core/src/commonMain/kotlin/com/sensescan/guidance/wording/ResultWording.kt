package com.sensescan.guidance.wording

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.PlatformLocale

/**
 * What the result wording needs from the device: the catalog [language] the phrases are read in,
 * the platform [locale] amounts and dates are formatted with, and [today] for "expired" checks.
 *
 * Language and locale are separate on purpose. The language follows the app's translated
 * resources and falls back to English, while formatting follows the device's full locale,
 * region included: a French phone hears English phrases with French separators and month names,
 * exactly as Android announces them today. Folding both into one value would change that output.
 */
class ResultWording(
    val language: WordingLanguage,
    val locale: PlatformLocale,
    val today: Gs1Date,
) {
    /** The catalog phrase for [key] in [language], with [args] in its placeholders. */
    fun text(key: PhraseKey, vararg args: Any?): String = SenseScanWording.catalog.text(key, language, *args)

    /**
     * The catalog form of [key] for [count] in [language], with [args] in its placeholders; as with
     * `getQuantityString`, pass [count] in [args] too when the form prints it.
     */
    fun quantityText(key: PluralKey, count: Int, vararg args: Any?): String =
        SenseScanWording.catalog.quantityText(key, language, count, *args)
}
