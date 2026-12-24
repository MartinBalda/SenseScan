package com.sensescan.guidance.content

/** A calendar date read from a GS1 AI (17/15), already resolved: GS1 day `00` (end of month) is
 *  turned into a real [day] by [gs1DateOf], so a caller never has to special-case it again. */
data class Gs1Date(val year: Int, val month: Int, val day: Int)

/**
 * Parses a GS1 `YYMMDD` date field (AI 17/15) into a [Gs1Date], or null on any doubt: not six
 * digits, an out-of-range month, a day that is not a real day of that month (day `00` means the
 * last day of the month instead), including February 29 outside a leap year. The century is
 * resolved from [currentYear] by the GS1 General Specifications sliding window: the two-digit
 * difference `YY - currentYear` is 51 or more for the previous century, -50 or less for the next
 * one, and the current century otherwise.
 *
 * Never guesses: this is announced confidently to a blind user, so a date the code did not
 * actually carry must never be invented -- see the feature's safety rule.
 */
fun gs1DateOf(yymmdd: String, currentYear: Int): Gs1Date? {
    if (yymmdd.length != 6 || !yymmdd.all { it in '0'..'9' }) return null

    val yy = yymmdd.substring(0, 2).toInt()
    val month = yymmdd.substring(2, 4).toInt()
    val dayField = yymmdd.substring(4, 6).toInt()
    if (month !in 1..12) return null

    val currentCentury = (currentYear / 100) * 100
    val currentTwoDigit = currentYear % 100
    val diff = yy - currentTwoDigit
    val century = when {
        diff >= 51 -> currentCentury - 100
        diff <= -50 -> currentCentury + 100
        else -> currentCentury
    }
    val year = century + yy

    val day = if (dayField == 0) daysInMonth(year, month) else dayField
    if (!isRealCalendarDate(year, month, day)) return null
    return Gs1Date(year, month, day)
}

/** Whether [date] is strictly before [today] -- a scanned expiry that has already passed. */
fun isExpired(date: Gs1Date, today: Gs1Date): Boolean {
    if (date.year != today.year) return date.year < today.year
    if (date.month != today.month) return date.month < today.month
    return date.day < today.day
}
