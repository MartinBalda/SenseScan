package com.sensescan.guidance.content

import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

/** The JVM side of [formatEventTime]: a non-lenient [Calendar], so an invalid combination throws and falls back to [rawDigitsRendering]. */
actual fun formatEventTime(time: ScannedContent.EventTime, locale: PlatformLocale, datePattern: String?): String {
    val zone = if (time.isUtc) TimeZone.getTimeZone("UTC") else TimeZone.getDefault()
    val calendar = Calendar.getInstance(zone, locale).apply {
        isLenient = false
        clear()
        set(time.year, time.month - 1, time.day, time.hour ?: 0, time.minute ?: 0, 0)
    }
    val instant = try {
        calendar.time
    } catch (error: IllegalArgumentException) {
        return rawDigitsRendering(time)
    }
    val dateFormat = dateFormatFor(datePattern, DateFormat.MEDIUM, locale).apply { timeZone = zone }
    val datePart = dateFormat.format(instant)
    if (time.hour == null) return datePart

    val timeFormat = DateFormat.getTimeInstance(DateFormat.SHORT, locale).apply { timeZone = zone }
    val timePart = timeFormat.format(instant)
    return if (time.isUtc) "$datePart $timePart UTC" else "$datePart $timePart"
}

/** The JVM side of [formatMediumDateOrNull]: [Calendar.isLenient] off, so an invalid date throws and becomes null. */
internal actual fun formatMediumDateOrNull(year: Int, month: Int, day: Int, locale: PlatformLocale, datePattern: String?): String? {
    val calendar = Calendar.getInstance(locale).apply {
        isLenient = false
        clear()
        set(year, month - 1, day)
    }
    return try {
        dateFormatFor(datePattern, DateFormat.MEDIUM, locale).format(calendar.time)
    } catch (error: IllegalArgumentException) {
        null
    }
}

/**
 * The date format for [locale]: [datePattern] when a caller gives one (Copy passes the locale's
 * numeric day, month and four-digit year pattern), otherwise the platform's [style].
 */
internal fun dateFormatFor(datePattern: String?, style: Int, locale: PlatformLocale): DateFormat =
    if (datePattern != null) SimpleDateFormat(datePattern, locale) else DateFormat.getDateInstance(style, locale)

/** The JVM side of [formatLongDate]: [DateFormat.LONG] for [locale], in the named [TimeZone]. */
actual fun formatLongDate(epochMillis: Long, timeZone: String, locale: PlatformLocale): String {
    val format = DateFormat.getDateInstance(DateFormat.LONG, locale)
    format.timeZone = TimeZone.getTimeZone(timeZone)
    return format.format(Date(epochMillis))
}
