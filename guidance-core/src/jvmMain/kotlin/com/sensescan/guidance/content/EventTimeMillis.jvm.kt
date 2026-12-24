package com.sensescan.guidance.content

import java.util.Calendar
import java.util.TimeZone

/** The JVM side of [epochMillisOf]: a non-lenient [Calendar], so an invalid combination throws and becomes null. */
actual fun epochMillisOf(time: ScannedContent.EventTime): Long? {
    val zone = if (time.hour == null || time.isUtc) TimeZone.getTimeZone("UTC") else TimeZone.getDefault()
    val calendar = Calendar.getInstance(zone).apply {
        isLenient = false
        clear()
        set(time.year, time.month - 1, time.day, time.hour ?: 0, time.minute ?: 0, 0)
    }
    return try {
        calendar.timeInMillis
    } catch (error: IllegalArgumentException) {
        null
    }
}
