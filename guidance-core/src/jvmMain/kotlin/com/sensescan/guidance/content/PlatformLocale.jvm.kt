package com.sensescan.guidance.content

import java.text.DecimalFormatSymbols
import java.util.Locale

actual typealias PlatformLocale = Locale

internal actual fun decimalSeparatorOf(locale: PlatformLocale): Char = DecimalFormatSymbols.getInstance(locale).decimalSeparator

internal actual fun groupingSeparatorOf(locale: PlatformLocale): Char = DecimalFormatSymbols.getInstance(locale).groupingSeparator

internal actual fun languageOf(locale: PlatformLocale): String = locale.language

actual fun platformLocaleOf(language: String, country: String): PlatformLocale = Locale(language, country)
