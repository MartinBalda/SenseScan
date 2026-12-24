package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalendarDatesTest {

    @Test
    fun `february has 29 days only in a leap year`() {
        assertEquals(29, daysInMonth(2024, 2))
        assertEquals(28, daysInMonth(2025, 2))
        assertEquals(28, daysInMonth(1900, 2))
        assertEquals(29, daysInMonth(2000, 2))
    }

    @Test
    fun `months have their usual lengths`() {
        assertEquals(listOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31), (1..12).map { daysInMonth(2026, it) })
    }

    @Test
    fun `a real date gives the date`() {
        assertEquals(Gs1Date(2024, 2, 29), gregorianDateOf(2024, 2, 29))
    }

    @Test
    fun `an impossible date gives null`() {
        assertNull(gregorianDateOf(2025, 2, 29))
        assertNull(gregorianDateOf(2026, 4, 31))
        assertNull(gregorianDateOf(2026, 13, 1))
        assertNull(gregorianDateOf(2026, 0, 1))
        assertNull(gregorianDateOf(2026, 1, 0))
    }

    @Test
    fun `year zero is a date like java time accepts it`() {
        assertEquals(Gs1Date(0, 1, 1), gregorianDateOf(0, 1, 1))
    }

    @Test
    fun `a real calendar date needs year one or later`() {
        assertTrue(isRealCalendarDate(2024, 2, 29))
        assertFalse(isRealCalendarDate(2025, 2, 29))
        assertFalse(isRealCalendarDate(0, 1, 1))
    }
}
