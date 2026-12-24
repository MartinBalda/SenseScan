package com.sensescan.guidance.content

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [gs1DateOf] resolves a GS1 `YYMMDD` date field (AI 17/15) with the GS1 sliding-window
 * century rule; [isExpired] and [formatGs1Date] are what the result screen and speech
 * use to announce it. Every rejection here is a deliberate "announce nothing rather
 * than guess" -- see the feature's safety rule.
 */
class Gs1DateTest {

    private val currentYear = 2026 // two-digit "26"

    @Test
    fun `a plain date resolves to the current century`() {
        assertEquals(Gs1Date(2027, 8, 31), gs1DateOf("270831", currentYear))
    }

    @Test
    fun `day 00 means the last day of the month`() {
        assertEquals(Gs1Date(2027, 8, 31), gs1DateOf("270800", currentYear))
    }

    @Test
    fun `day 00 in a 30-day month means the 30th`() {
        assertEquals(Gs1Date(2027, 4, 30), gs1DateOf("270400", currentYear))
    }

    @Test
    fun `day 00 in February of a leap year means the 29th`() {
        assertEquals(Gs1Date(2028, 2, 29), gs1DateOf("280200", currentYear))
    }

    @Test
    fun `February 29 on a leap year is a real date`() {
        assertEquals(Gs1Date(2028, 2, 29), gs1DateOf("280229", currentYear))
    }

    @Test
    fun `February 29 on a non-leap year is rejected`() {
        assertNull(gs1DateOf("270229", currentYear))
    }

    @Test
    fun `month 13 is rejected`() {
        assertNull(gs1DateOf("271301", currentYear))
    }

    @Test
    fun `month 00 is rejected`() {
        assertNull(gs1DateOf("270001", currentYear))
    }

    @Test
    fun `a day beyond the month's real range is rejected`() {
        assertNull(gs1DateOf("270431", currentYear)) // April has 30 days
    }

    @Test
    fun `fewer than six digits is rejected`() {
        assertNull(gs1DateOf("27083", currentYear))
    }

    @Test
    fun `more than six digits is rejected`() {
        assertNull(gs1DateOf("2708311", currentYear))
    }

    @Test
    fun `a non-digit character is rejected`() {
        assertNull(gs1DateOf("27083X", currentYear))
    }

    @Test
    fun `a difference of exactly 51 rolls back to the previous century`() {
        // currentYear two-digit is 26; YY = 77 -> diff 51 -> previous century (1900s).
        assertEquals(Gs1Date(1977, 1, 1), gs1DateOf("770101", currentYear))
    }

    @Test
    fun `a difference of exactly 50 stays in the current century`() {
        // YY = 76 -> diff 50, below the 51 threshold -> current century (2000s).
        assertEquals(Gs1Date(2076, 1, 1), gs1DateOf("760101", currentYear))
    }

    @Test
    fun `a difference of exactly -50 rolls forward to the next century`() {
        // currentYear two-digit 50: YY = 00 -> diff -50 -> next century (2100s).
        assertEquals(Gs1Date(2100, 1, 1), gs1DateOf("000101", 2050))
    }

    @Test
    fun `a difference of exactly -49 stays in the current century`() {
        // currentYear two-digit 50: YY = 01 -> diff -49, above the -50 threshold -> current century.
        assertEquals(Gs1Date(2001, 1, 1), gs1DateOf("010101", 2050))
    }

    @Test
    fun `an earlier date is expired relative to a later today`() {
        assertTrue(isExpired(Gs1Date(2026, 1, 1), today = Gs1Date(2026, 1, 2)))
    }

    @Test
    fun `the same date is not expired`() {
        assertFalse(isExpired(Gs1Date(2026, 1, 1), today = Gs1Date(2026, 1, 1)))
    }

    @Test
    fun `a later date is not expired`() {
        assertFalse(isExpired(Gs1Date(2026, 1, 2), today = Gs1Date(2026, 1, 1)))
    }

    @Test
    fun `a date in an earlier year is expired regardless of month or day`() {
        assertTrue(isExpired(Gs1Date(2025, 12, 31), today = Gs1Date(2026, 1, 1)))
    }

    @Test
    fun `formatGs1Date uses a full month name for English`() {
        assertEquals("August 31, 2027", formatGs1Date(Gs1Date(2027, 8, 31), Locale.US))
    }

    @Test
    fun `formatGs1Date uses a full month name for Spanish`() {
        assertEquals("31 de agosto de 2027", formatGs1Date(Gs1Date(2027, 8, 31), Locale("es", "AR")))
    }
}
