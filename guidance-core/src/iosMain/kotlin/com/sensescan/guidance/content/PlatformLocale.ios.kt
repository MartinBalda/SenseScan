package com.sensescan.guidance.content

import platform.Foundation.NSLocale
import platform.Foundation.decimalSeparator
import platform.Foundation.groupingSeparator
import platform.Foundation.languageCode

actual typealias PlatformLocale = NSLocale

internal actual fun decimalSeparatorOf(locale: PlatformLocale): Char = locale.decimalSeparator.firstOrNull() ?: '.'

internal actual fun groupingSeparatorOf(locale: PlatformLocale): Char = locale.groupingSeparator.firstOrNull() ?: ','

internal actual fun languageOf(locale: PlatformLocale): String = locale.languageCode

actual fun platformLocaleOf(language: String, country: String): PlatformLocale = NSLocale(localeIdentifier = "${language}_$country")
