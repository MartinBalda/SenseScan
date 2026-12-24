package com.sensescan.guidance.content

/**
 * The platform's own locale, as the host app passes it in: the JDK's `Locale` on the JVM and
 * Android (a type alias, so Android callers keep passing a `Locale` unchanged), `NSLocale` on iOS.
 * Formatting reads separators, language and month names from the platform's locale data, so a
 * number or date reads the way the rest of the device writes it.
 */
expect class PlatformLocale

/** [locale]'s decimal separator ('.' for English, ',' for Spanish). */
internal expect fun decimalSeparatorOf(locale: PlatformLocale): Char

/** [locale]'s grouping (thousands) separator. */
internal expect fun groupingSeparatorOf(locale: PlatformLocale): Char

/** [locale]'s ISO 639 language code, lowercase ("es", "en"). */
internal expect fun languageOf(locale: PlatformLocale): String

/**
 * The platform locale for an ISO 639 [language] and ISO 3166 [country] ("es", "AR"), for a host
 * or test that has the codes rather than a locale object.
 */
expect fun platformLocaleOf(language: String, country: String): PlatformLocale
