package com.sensescan.guidance.content

/**
 * [time] as epoch milliseconds, for `CalendarContract`'s `EXTRA_EVENT_BEGIN_TIME` /
 * `EXTRA_EVENT_END_TIME` (`:ui-android`'s "Add to calendar" action). A
 * [ScannedContent.EventTime.isUtc] instant is computed in UTC, exactly like
 * [formatEventTime] renders it; a date-only event ([ScannedContent.EventTime.hour]
 * null, so `EXTRA_EVENT_ALL_DAY` is set alongside this) is computed in UTC too --
 * the calendar provider's own documented convention for all-day events -- and
 * anything else in the device's own default zone. The platform calendar is strict, the
 * same defence [formatEventTime] uses against attacker-controlled digits that do not
 * form a real date or time: such a combination returns null rather than being rolled
 * over to a different, plausible instant.
 */
expect fun epochMillisOf(time: ScannedContent.EventTime): Long?
