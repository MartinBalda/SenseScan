package com.sensescan.guidance.content

/** Whether [year] is a leap year in the proleptic Gregorian calendar (the one `java.time` uses). */
internal fun isLeapYear(year: Int): Boolean = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

/** The number of days in [month] (1..12) of [year], in the proleptic Gregorian calendar. */
internal fun daysInMonth(year: Int, month: Int): Int = when (month) {
    2 -> if (isLeapYear(year)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}

/**
 * [year]-[month]-[day] as a [Gs1Date] when it is a real proleptic Gregorian date, or null.
 * Accepts the same dates as the JDK's `LocalDate.of` for the four-digit years codes carry,
 * year 0 included; callers apply their own year limits.
 */
internal fun gregorianDateOf(year: Int, month: Int, day: Int): Gs1Date? =
    if (month in 1..12 && day in 1..daysInMonth(year, month)) Gs1Date(year, month, day) else null

/** Whether [year]-[month]-[day] is a real date of year 1 or later. */
internal fun isRealCalendarDate(year: Int, month: Int, day: Int): Boolean =
    year >= 1 && gregorianDateOf(year, month, day) != null
