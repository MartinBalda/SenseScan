package com.sensescan.guidance.content

/**
 * Formats a calendar event's date, and its clock time when [time] carries one, for
 * [locale]. A UTC instant ([ScannedContent.EventTime.isUtc]) is never silently
 * converted to the device's own time zone: doing so could show a different time than
 * the code actually carries, so its digits are kept exactly as scanned and the result
 * is marked "UTC" instead, rather than pretending it is a local time.
 *
 * A time-of-day is intentionally rendered in that same zone (default or UTC), never
 * reinterpreted in the other: the digits scanned are what gets shown, plus the "UTC"
 * marker when they need one.
 *
 * [time]'s year/month/day/hour/minute is attacker-controlled -- it comes straight off a
 * scanned code -- and a combination that is not a real date or time (day 30 in February,
 * hour 24, minute 60, February 29 outside a leap year) is never rolled over to a
 * different, plausible date by a lenient calendar: the platform calendar is strict, and
 * an invalid combination is rendered instead as its own raw digits ([rawDigitsRendering])
 * rather than shown as a date the code never actually carried.
 */
expect fun formatEventTime(time: ScannedContent.EventTime, locale: PlatformLocale, datePattern: String? = null): String

/**
 * Renders [time]'s own digits (`YYYYMMDD`, or `YYYYMMDDTHHMM` plus a trailing `Z` for a
 * UTC instant) when they do not form a real date or time -- the same shape a raw
 * iCalendar `DTSTART` uses, reconstructed from the already-parsed fields since the
 * original text is not kept here. Never guesses at what the code "probably" meant.
 */
internal fun rawDigitsRendering(time: ScannedContent.EventTime): String {
    val date = time.year.padded(4) + time.month.padded(2) + time.day.padded(2)
    val hour = time.hour
    val timePart = if (hour != null) "T" + hour.padded(2) + (time.minute ?: 0).padded(2) else ""
    val utcMarker = if (time.isUtc) "Z" else ""
    return date + timePart + utcMarker
}

/** `YYYYMMDD` or `YYYY-MM-DD`, the only two forms [VCardParser] and [MeCardParser] keep for `BDAY`. */
private val BIRTHDAY_VALUE = Regex("""^(\d{4})-?(\d{2})-?(\d{2})$""")

/**
 * Formats a vCard/MeCard `BDAY` value for [locale]. Only [BIRTHDAY_VALUE]'s two forms
 * are recognised; anything else -- including a year-less `--MMDD` value, a month or day
 * outside its calendar range, or a month/day combination that is not a real day in that
 * month (February 30, or February 29 outside a leap year) -- is returned unchanged
 * rather than guessed at, since the source is attacker-controlled. The platform calendar
 * is strict ([formatMediumDateOrNull]), so such a combination is rejected instead of
 * silently rolled over to a different, plausible date.
 */
fun formatBirthday(raw: String, locale: PlatformLocale, datePattern: String? = null): String {
    val match = BIRTHDAY_VALUE.find(raw.trim()) ?: return raw
    val (yearText, monthText, dayText) = match.destructured
    val month = monthText.toInt()
    val day = dayText.toInt()
    if (month !in 1..12 || day !in 1..31) return raw

    return formatMediumDateOrNull(yearText.toInt(), month, day, locale, datePattern) ?: raw
}

/**
 * [year]-[month]-[day] in the platform's medium date style for [locale] ([datePattern] when a
 * caller gives one), read by a strict calendar in the device's default zone; null when the
 * fields are not a real date or the pattern is not valid.
 */
internal expect fun formatMediumDateOrNull(year: Int, month: Int, day: Int, locale: PlatformLocale, datePattern: String?): String?

/** [this] in decimal, left-padded with zeros to [width] digits (`7.padded(2)` is "07"). */
private fun Int.padded(width: Int): String = toString().padStart(width, '0')

/**
 * The calendar day of the instant [epochMillis] in the platform's long date style for [locale],
 * read in the [timeZone] named by its IANA id ("Europe/Madrid"), so the day is the one that zone
 * means: "July 19, 2025", "19 de julio de 2025".
 */
expect fun formatLongDate(epochMillis: Long, timeZone: String, locale: PlatformLocale): String
