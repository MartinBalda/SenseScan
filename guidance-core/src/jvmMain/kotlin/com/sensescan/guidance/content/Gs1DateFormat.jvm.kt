package com.sensescan.guidance.content

import java.text.DateFormat
import java.util.Calendar

/** The JVM side of [formatGs1Date]: `DateFormat.LONG` over a non-lenient [Calendar]. */
actual fun formatGs1Date(date: Gs1Date, locale: PlatformLocale, datePattern: String?): String {
    val calendar = Calendar.getInstance(locale).apply {
        isLenient = false
        clear()
        set(date.year, date.month - 1, date.day)
    }
    return dateFormatFor(datePattern, DateFormat.LONG, locale).format(calendar.time)
}
