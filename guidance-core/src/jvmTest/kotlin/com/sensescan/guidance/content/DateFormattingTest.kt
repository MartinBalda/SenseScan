package com.sensescan.guidance.content

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [formatEventTime] and [formatBirthday] present the dates and times the result
 * screen shows for a [ScannedContent.CalendarEvent] and a [ScannedContent.Contact]'s
 * birthday. Expected strings are this JVM's own `java.text.DateFormat` output for
 * `Locale.US` and `Locale("es", "AR")` (MEDIUM date, SHORT time), captured once so a
 * regression in the formatting logic itself -- not a JDK locale-data change -- is what
 * these tests catch.
 */
class DateFormattingTest {

    private val spanish = Locale("es", "AR")

    @Test
    fun `a date-only event has no time part`() {
        val time = ScannedContent.EventTime(year = 2026, month = 1, day = 15)
        assertEquals("Jan 15, 2026", formatEventTime(time, Locale.US))
    }

    @Test
    fun `a date-only event is localised for Spanish`() {
        val time = ScannedContent.EventTime(year = 2026, month = 1, day = 15)
        assertEquals("15 ene 2026", formatEventTime(time, spanish))
    }

    @Test
    fun `an event with a floating time keeps its digits and is not marked UTC`() {
        val time = ScannedContent.EventTime(year = 2026, month = 1, day = 15, hour = 14, minute = 30)
        assertEquals("Jan 15, 2026 2:30\u202FPM", formatEventTime(time, Locale.US))
    }

    @Test
    fun `an event with a floating time is localised for Spanish`() {
        val time = ScannedContent.EventTime(year = 2026, month = 1, day = 15, hour = 14, minute = 30)
        assertEquals("15 ene 2026 14:30", formatEventTime(time, spanish))
    }

    @Test
    fun `a UTC event keeps its raw digits and is marked UTC, not converted to the local zone`() {
        val time = ScannedContent.EventTime(year = 2026, month = 1, day = 15, hour = 14, minute = 30, isUtc = true)
        assertEquals("Jan 15, 2026 2:30\u202FPM UTC", formatEventTime(time, Locale.US))
    }

    @Test
    fun `a plain YYYYMMDD birthday is formatted`() {
        assertEquals("Jan 1, 1980", formatBirthday("19800101", Locale.US))
    }

    @Test
    fun `a plain YYYYMMDD birthday is localised for Spanish`() {
        assertEquals("1 ene 1980", formatBirthday("19800101", spanish))
    }

    @Test
    fun `a dashed ISO birthday is formatted the same as the plain form`() {
        assertEquals("Jan 1, 1980", formatBirthday("1980-01-01", Locale.US))
    }

    @Test
    fun `an unparseable birthday is returned unchanged rather than guessed at`() {
        assertEquals("--0101", formatBirthday("--0101", Locale.US))
    }

    @Test
    fun `a birthday with an out-of-range month is returned unchanged`() {
        assertEquals("19801301", formatBirthday("19801301", Locale.US))
    }

    @Test
    fun `February 30 is not a real date and is returned unchanged rather than rolled over to March`() {
        assertEquals("19800230", formatBirthday("19800230", Locale.US))
    }

    @Test
    fun `February 29 on a leap year is a real birthday and is formatted`() {
        assertEquals("Feb 29, 2024", formatBirthday("20240229", Locale.US))
    }

    @Test
    fun `February 29 on a non-leap year is not a real date and is returned unchanged`() {
        assertEquals("20230229", formatBirthday("20230229", Locale.US))
    }

    @Test
    fun `a birthday with day zero is not a real date and is returned unchanged`() {
        assertEquals("19800100", formatBirthday("19800100", Locale.US))
    }

    @Test
    fun `an event on February 30 is not rolled over to March, its raw digits are shown instead`() {
        val time = ScannedContent.EventTime(year = 2026, month = 2, day = 30)
        assertEquals("20260230", formatEventTime(time, Locale.US))
    }

    @Test
    fun `an event on February 29 of a leap year is a real date and is formatted`() {
        val time = ScannedContent.EventTime(year = 2024, month = 2, day = 29)
        assertEquals("Feb 29, 2024", formatEventTime(time, Locale.US))
    }

    @Test
    fun `an event on February 29 of a non-leap year is not rolled over, its raw digits are shown instead`() {
        val time = ScannedContent.EventTime(year = 2023, month = 2, day = 29)
        assertEquals("20230229", formatEventTime(time, Locale.US))
    }

    @Test
    fun `an event with month 13 is not a real date and its raw digits are shown instead`() {
        val time = ScannedContent.EventTime(year = 2026, month = 13, day = 1)
        assertEquals("20261301", formatEventTime(time, Locale.US))
    }

    @Test
    fun `an event with day zero is not a real date and its raw digits are shown instead`() {
        val time = ScannedContent.EventTime(year = 2026, month = 1, day = 0)
        assertEquals("20260100", formatEventTime(time, Locale.US))
    }

    @Test
    fun `an event with hour 24 is not a real time and its raw digits are shown instead`() {
        val time = ScannedContent.EventTime(year = 2026, month = 1, day = 15, hour = 24, minute = 0)
        assertEquals("20260115T2400", formatEventTime(time, Locale.US))
    }

    @Test
    fun `an event with minute 60 is not a real time and its raw digits are shown instead`() {
        val time = ScannedContent.EventTime(year = 2026, month = 1, day = 15, hour = 10, minute = 60)
        assertEquals("20260115T1060", formatEventTime(time, Locale.US))
    }
}
