package com.sensescan.guidance.text

import com.sensescan.guidance.content.PlatformLocale
import java.text.Normalizer
import java.util.Calendar

internal actual fun canonicalDecompositionOf(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)

internal actual fun longMonthNameOf(year: Int, month: Int, locale: PlatformLocale): String =
    Calendar.getInstance(locale).apply {
        clear()
        set(year, month - 1, 1)
    }.getDisplayName(Calendar.MONTH, Calendar.LONG_FORMAT, locale).orEmpty()
