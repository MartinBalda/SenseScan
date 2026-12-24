package com.sensescan.guidance.content

/**
 * Parses one iCalendar `VEVENT` (bare, or the first one inside a `VCALENDAR`) into a
 * [ScannedContent.CalendarEvent]. Covers the basics: `SUMMARY`, `DTSTART`/`DTEND` (the
 * `20260101`, `20260101T100000` and `20260101T100000Z` forms; a `;TZID=...` or
 * `;VALUE=DATE` parameter sits before the ':' and is simply not part of the parsed value),
 * `LOCATION`, `DESCRIPTION`, folded lines and escaping. Never throws on malformed or
 * attacker-controlled text.
 */
fun parseICalendarEvent(text: String): ScannedContent.CalendarEvent {
    val lines = unfoldLines(text)
    val beginIndex = lines.indexOfFirst { it.trim().equals("BEGIN:VEVENT", ignoreCase = true) }
    val eventLines = if (beginIndex == -1) {
        lines
    } else {
        val afterBegin = lines.drop(beginIndex + 1)
        val endOffset = afterBegin.indexOfFirst { it.trim().equals("END:VEVENT", ignoreCase = true) }
        if (endOffset == -1) afterBegin else afterBegin.subList(0, endOffset)
    }

    var summary: String? = null
    var location: String? = null
    var description: String? = null
    var start: ScannedContent.EventTime? = null
    var end: ScannedContent.EventTime? = null

    for (rawLine in eventLines) {
        val line = parseTextRecordLine(rawLine) ?: continue
        when (line.name) {
            "SUMMARY" -> if (summary == null) summary = unescapeToken(line.rawValue)
            "LOCATION" -> if (location == null) location = unescapeToken(line.rawValue)
            "DESCRIPTION" -> if (description == null) description = unescapeToken(line.rawValue)
            "DTSTART" -> if (start == null) start = eventTimeOf(line.rawValue)
            "DTEND" -> if (end == null) end = eventTimeOf(line.rawValue)
        }
    }

    return ScannedContent.CalendarEvent(
        summary = capped(summary),
        start = start,
        end = end,
        location = capped(location),
        description = capped(description),
    )
}

private val DATE_TIME_VALUE = Regex("""^(\d{4})(\d{2})(\d{2})(?:T(\d{2})(\d{2})(\d{2})(Z)?)?$""")

/** Parses a DTSTART/DTEND value into an [ScannedContent.EventTime], or null when it matches none of the accepted forms. */
private fun eventTimeOf(rawValue: String): ScannedContent.EventTime? {
    val match = DATE_TIME_VALUE.find(rawValue.trim()) ?: return null
    val groups = match.groupValues
    return ScannedContent.EventTime(
        year = groups[1].toInt(),
        month = groups[2].toInt(),
        day = groups[3].toInt(),
        hour = groups[4].ifEmpty { null }?.toIntOrNull(),
        minute = groups[5].ifEmpty { null }?.toIntOrNull(),
        isUtc = groups[7] == "Z",
    )
}
