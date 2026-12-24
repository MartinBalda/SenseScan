package com.sensescan.guidance.text

import com.sensescan.guidance.content.PlatformLocale
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSString
import platform.Foundation.decomposedStringWithCanonicalMapping

internal actual fun canonicalDecompositionOf(text: String): String {
    @Suppress("CAST_NEVER_SUCCEEDS")
    return (text as NSString).decomposedStringWithCanonicalMapping
}

internal actual fun longMonthNameOf(year: Int, month: Int, locale: PlatformLocale): String {
    val formatter = NSDateFormatter()
    formatter.locale = locale
    return formatter.monthSymbols?.getOrNull(month - 1) as? String ?: ""
}
