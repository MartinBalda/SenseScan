package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * [parseICalendarEvent] covers the iCalendar basics: `SUMMARY`, `DTSTART`/`DTEND` in their
 * date-only, local and UTC forms, `LOCATION`, `DESCRIPTION`, a bare `VEVENT` or one inside
 * a `VCALENDAR`, folding and escaping. Test data is invented, never real personal data.
 */
class ICalendarParserTest {

    @Test
    fun `a bare VEVENT keeps its summary`() {
        val event = "BEGIN:VEVENT\r\nSUMMARY:Congreso de accesibilidad\r\nEND:VEVENT\r\n"

        assertEquals("Congreso de accesibilidad", parseICalendarEvent(event).summary)
    }

    @Test
    fun `a VEVENT wrapped in a VCALENDAR is still read`() {
        val calendar = "BEGIN:VCALENDAR\nVERSION:2.0\nBEGIN:VEVENT\nSUMMARY:Charla\nEND:VEVENT\nEND:VCALENDAR"

        assertEquals("Charla", parseICalendarEvent(calendar).summary)
    }

    @Test
    fun `no SUMMARY is a nameless event`() {
        assertEquals(null, parseICalendarEvent("BEGIN:VEVENT\nEND:VEVENT").summary)
    }

    @Test
    fun `a date-only DTSTART has no hour or minute`() {
        val event = "BEGIN:VEVENT\r\nSUMMARY:Charla\r\nDTSTART;VALUE=DATE:20260101\r\nEND:VEVENT\r\n"

        assertEquals(ScannedContent.EventTime(year = 2026, month = 1, day = 1), parseICalendarEvent(event).start)
    }

    @Test
    fun `a local DTSTART with a time carries hour and minute - not utc`() {
        val event = "BEGIN:VEVENT\r\nSUMMARY:Charla\r\nDTSTART;TZID=America/Argentina/Buenos_Aires:20260101T100000\r\nEND:VEVENT\r\n"

        assertEquals(
            ScannedContent.EventTime(year = 2026, month = 1, day = 1, hour = 10, minute = 0, isUtc = false),
            parseICalendarEvent(event).start,
        )
    }

    @Test
    fun `a UTC DTSTART and DTEND are both read`() {
        val event = "BEGIN:VEVENT\r\nSUMMARY:Charla\r\nDTSTART:20260101T100000Z\r\nDTEND:20260101T113000Z\r\nEND:VEVENT\r\n"

        val parsed = parseICalendarEvent(event)
        assertEquals(ScannedContent.EventTime(2026, 1, 1, 10, 0, isUtc = true), parsed.start)
        assertEquals(ScannedContent.EventTime(2026, 1, 1, 11, 30, isUtc = true), parsed.end)
    }

    @Test
    fun `LOCATION and DESCRIPTION are kept - unescaped`() {
        val event = "BEGIN:VEVENT\r\nSUMMARY:Charla\r\nLOCATION:Salón Principal\r\nDESCRIPTION:Sesión\\, con preguntas\r\nEND:VEVENT\r\n"

        val parsed = parseICalendarEvent(event)
        assertEquals("Salón Principal", parsed.location)
        assertEquals("Sesión, con preguntas", parsed.description)
    }

    @Test
    fun `a folded SUMMARY line is joined back`() {
        // RFC 5545 folding inserts CRLF plus one new whitespace octet that unfolding
        // discards, so the line the encoder actually breaks keeps the real space that
        // belongs to the text (here, right after "de").
        val event = "BEGIN:VEVENT\r\nSUMMARY:Congreso de \r\n accesibilidad\r\nEND:VEVENT\r\n"

        assertEquals("Congreso de accesibilidad", parseICalendarEvent(event).summary)
    }

    @Test
    fun `a summary with an escaped comma is unescaped`() {
        val calendar = "BEGIN:VCALENDAR\nVERSION:2.0\nBEGIN:VEVENT\nSUMMARY;LANGUAGE=es:Charla\\, taller\nEND:VEVENT\nEND:VCALENDAR"

        assertEquals("Charla, taller", parseICalendarEvent(calendar).summary)
    }

    @Test
    fun `a malformed date value never throws and leaves the time null`() {
        val event = "BEGIN:VEVENT\r\nSUMMARY:Charla\r\nDTSTART:not-a-date\r\nEND:VEVENT\r\n"

        assertNull(parseICalendarEvent(event).start)
    }

    @Test
    fun `malformed text never throws and yields a nameless event`() {
        assertEquals(ScannedContent.CalendarEvent(null), parseICalendarEvent("garbage, no structure at all"))
    }

    @Test
    fun `a quoted TZID parameter containing a colon does not break DTSTART parsing`() {
        val event = "BEGIN:VEVENT\r\nSUMMARY:Charla\r\n" +
            "DTSTART;TZID=\"America/Argentina:Buenos_Aires\":20260101T100000\r\n" +
            "END:VEVENT\r\n"

        assertEquals(
            ScannedContent.EventTime(year = 2026, month = 1, day = 1, hour = 10, minute = 0, isUtc = false),
            parseICalendarEvent(event).start,
        )
    }
}
