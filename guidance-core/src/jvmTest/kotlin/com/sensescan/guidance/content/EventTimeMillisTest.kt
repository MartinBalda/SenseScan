package com.sensescan.guidance.content

import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * [epochMillisOf] turns a [ScannedContent.EventTime] into the epoch milliseconds
 * `CalendarContract`'s `EXTRA_EVENT_BEGIN_TIME`/`EXTRA_EVENT_END_TIME` need
 * (`:ui-android`'s "Add to calendar" action). A UTC time is computed in UTC, a
 * date-only (all-day) time is computed in UTC too -- the calendar provider's own
 * convention for `EXTRA_EVENT_ALL_DAY` -- and anything else in the device's default
 * zone, fixed here to a known offset so the test is deterministic.
 */
class EventTimeMillisTest {

    private lateinit var originalDefault: TimeZone

    @BeforeTest
    fun fixDefaultZone() {
        originalDefault = TimeZone.getDefault()
        // UTC-3, no daylight saving, so the "local" case below has a known, fixed offset.
        TimeZone.setDefault(TimeZone.getTimeZone("America/Argentina/Buenos_Aires"))
    }

    @AfterTest
    fun restoreDefaultZone() {
        TimeZone.setDefault(originalDefault)
    }

    @Test
    fun `a utc time is computed in utc`() {
        val time = ScannedContent.EventTime(year = 2026, month = 1, day = 15, hour = 14, minute = 30, isUtc = true)
        assertEquals(1768487400000L, epochMillisOf(time))
    }

    @Test
    fun `a floating local time is computed in the device default zone`() {
        val time = ScannedContent.EventTime(year = 2026, month = 1, day = 15, hour = 14, minute = 30)
        // 14:30 in UTC-3 is 17:30 UTC.
        assertEquals(1768498200000L, epochMillisOf(time))
    }

    @Test
    fun `a date-only event is computed at utc midnight regardless of the default zone`() {
        val time = ScannedContent.EventTime(year = 2026, month = 1, day = 15)
        assertEquals(1768435200000L, epochMillisOf(time))
    }

    @Test
    fun `an impossible date is null rather than rolled over`() {
        val time = ScannedContent.EventTime(year = 2026, month = 2, day = 30)
        assertNull(epochMillisOf(time))
    }
}
