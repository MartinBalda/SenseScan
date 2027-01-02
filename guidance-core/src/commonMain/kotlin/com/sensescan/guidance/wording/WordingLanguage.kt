package com.sensescan.guidance.wording

import com.sensescan.guidance.content.PlatformLocale
import com.sensescan.guidance.content.languageOf

/** Which plural form a count takes. Only the categories SenseScan's wording defines. */
enum class PluralCategory { ONE, OTHER }

/**
 * A language SenseScan announces its wording in. Adding a language is one more entry here, one
 * more folder of texts beside `english` and `spanish`, and its [WordingTable] in
 * [SenseScanWording.catalog]; [WordingCatalog.problems] then lists every phrase the new table
 * still lacks.
 *
 * Resolution mirrors the Android resources today: `values-es` serves any Spanish locale and the
 * default `values` (English) serves every other one, which is also what
 * `sensescan_speech_language` ("en" or "es") tells `SpeechLanguage` in `:ui-android`.
 */
enum class WordingLanguage(
    /** The BCP 47 language subtag, lowercase. */
    val tag: String,
) {
    ENGLISH("en"),
    SPANISH("es"),
    ;

    /**
     * The plural form for [count], as Android's `getQuantityString` picks it from the `one` and
     * `other` items these languages define.
     *
     * CLDR's rules: English `one` is `i = 1 and v = 0`, Spanish `one` is `n = 1`; both use the
     * absolute value, so for whole counts only 1 and -1 are `one`. Newer CLDR (ICU on newer
     * Android) also gives Spanish a `many` category for counts such as 1000000, but Android's
     * `ResourcesImpl.getQuantityText` falls back to `other` when a plurals resource has no item
     * for the selected category, and SenseScan's resources define only `one` and `other`. So
     * `many` always reads as `other`, on API 30 and 31 as on later versions.
     */
    fun pluralCategoryOf(count: Int): PluralCategory = when (this) {
        ENGLISH, SPANISH -> if (count == 1 || count == -1) PluralCategory.ONE else PluralCategory.OTHER
    }

    companion object {
        /** The language used when the locale's language has no table. */
        val FALLBACK: WordingLanguage = ENGLISH

        /**
         * The language for a BCP 47 tag such as "es-AR" or "en": its primary subtag decides,
         * ignoring case, and an unknown or empty one falls back to [FALLBACK]. An underscore
         * separator ("es_MX") is accepted too.
         */
        fun fromLanguageTag(tag: String): WordingLanguage {
            val language = tag.substringBefore('-').substringBefore('_').lowercase()
            return entries.firstOrNull { it.tag == language } ?: FALLBACK
        }

        /** The language for [locale], by its language code. */
        fun of(locale: PlatformLocale): WordingLanguage = fromLanguageTag(languageOf(locale))
    }
}
