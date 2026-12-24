package com.sensescan.guidance.content

import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterLongStyle
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSDateFormatterStyle
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.defaultTimeZone
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.timeZoneWithName

// The iOS side of the date functions. Unlike the JVM, which uses the locale's own calendar, these
// always read the fields in the Gregorian calendar, and reject a combination that is not a real
// date or time up front (the JVM's non-lenient Calendar throws on the same combinations).

private fun utcZone(): NSTimeZone = NSTimeZone.timeZoneWithName("UTC") ?: NSTimeZone.defaultTimeZone

private fun strictDateOf(year: Int, month: Int, day: Int, hour: Int, minute: Int, zone: NSTimeZone): NSDate? {
    if (!isRealCalendarDate(year, month, day) || hour !in 0..23 || minute !in 0..59) return null
    val calendar = NSCalendar.calendarWithIdentifier(NSCalendarIdentifierGregorian) ?: return null
    calendar.timeZone = zone
    val components = NSDateComponents()
    components.year = year.toLong()
    components.month = month.toLong()
    components.day = day.toLong()
    components.hour = hour.toLong()
    components.minute = minute.toLong()
    components.second = 0L
    return calendar.dateFromComponents(components)
}

private fun formatter(locale: PlatformLocale, zone: NSTimeZone, pattern: String?, dateStyle: NSDateFormatterStyle, timeStyle: NSDateFormatterStyle): NSDateFormatter {
    val formatter = NSDateFormatter()
    formatter.locale = locale
    formatter.timeZone = zone
    if (pattern != null) {
        formatter.dateFormat = pattern
    } else {
        formatter.dateStyle = dateStyle
        formatter.timeStyle = timeStyle
    }
    return formatter
}

actual fun formatEventTime(time: ScannedContent.EventTime, locale: PlatformLocale, datePattern: String?): String {
    val zone = if (time.isUtc) utcZone() else NSTimeZone.defaultTimeZone
    val instant = strictDateOf(time.year, time.month, time.day, time.hour ?: 0, time.minute ?: 0, zone)
        ?: return rawDigitsRendering(time)
    val datePart = formatter(locale, zone, datePattern, NSDateFormatterMediumStyle, NSDateFormatterNoStyle).stringFromDate(instant)
    if (time.hour == null) return datePart

    val timePart = formatter(locale, zone, null, NSDateFormatterNoStyle, NSDateFormatterShortStyle).stringFromDate(instant)
    return if (time.isUtc) "$datePart $timePart UTC" else "$datePart $timePart"
}

internal actual fun formatMediumDateOrNull(year: Int, month: Int, day: Int, locale: PlatformLocale, datePattern: String?): String? {
    val zone = NSTimeZone.defaultTimeZone
    val instant = strictDateOf(year, month, day, 0, 0, zone) ?: return null
    return formatter(locale, zone, datePattern, NSDateFormatterMediumStyle, NSDateFormatterNoStyle).stringFromDate(instant)
}

actual fun formatGs1Date(date: Gs1Date, locale: PlatformLocale, datePattern: String?): String {
    val zone = NSTimeZone.defaultTimeZone
    val instant = strictDateOf(date.year, date.month, date.day, 0, 0, zone)
        ?: throw IllegalArgumentException("Not a real date: $date")
    return formatter(locale, zone, datePattern, NSDateFormatterLongStyle, NSDateFormatterNoStyle).stringFromDate(instant)
}

actual fun epochMillisOf(time: ScannedContent.EventTime): Long? {
    val zone = if (time.hour == null || time.isUtc) utcZone() else NSTimeZone.defaultTimeZone
    val instant = strictDateOf(time.year, time.month, time.day, time.hour ?: 0, time.minute ?: 0, zone) ?: return null
    return (instant.timeIntervalSince1970 * 1000).toLong()
}

internal actual fun currentCalendarYear(): Int =
    NSCalendar.currentCalendar.component(NSCalendarUnitYear, fromDate = NSDate()).toInt()

actual fun formatLongDate(epochMillis: Long, timeZone: String, locale: PlatformLocale): String {
    val zone = NSTimeZone.timeZoneWithName(timeZone) ?: NSTimeZone.defaultTimeZone
    val instant = NSDate.dateWithTimeIntervalSince1970(epochMillis / 1000.0)
    return formatter(locale, zone, null, NSDateFormatterLongStyle, NSDateFormatterNoStyle).stringFromDate(instant)
}
