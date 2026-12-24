package com.sensescan.scanner

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** M6: the averaged per-frame analysis cost the parent reads in logcat to judge low-end phones. */
class FramePerfMeterTest {

    private val millis = 1_000_000L

    @Test
    fun `nothing is reported before the thirtieth frame`() {
        val meter = FramePerfMeter()

        repeat(29) { assertNull(meter.record(1280, 960, 10 * millis)) }
    }

    @Test
    fun `the thirtieth frame reports the frame size and the average analysis time in ms`() {
        val meter = FramePerfMeter()
        repeat(29) { meter.record(1280, 960, 10 * millis) }

        assertEquals("analysis 1280x960 avgMs=10.0 frames=30", meter.record(1280, 960, 10 * millis))
    }

    @Test
    fun `the average mixes fast and slow frames`() {
        val meter = FramePerfMeter(framesPerReport = 4)
        meter.record(640, 480, 10 * millis)
        meter.record(640, 480, 20 * millis)
        meter.record(640, 480, 30 * millis)

        assertEquals("analysis 640x480 avgMs=25.0 frames=4", meter.record(640, 480, 40 * millis))
    }

    @Test
    fun `each report starts a fresh average`() {
        val meter = FramePerfMeter(framesPerReport = 2)
        meter.record(1280, 960, 100 * millis)
        meter.record(1280, 960, 100 * millis)

        assertNull(meter.record(1280, 960, 10 * millis))
        assertEquals("analysis 1280x960 avgMs=10.0 frames=2", meter.record(1280, 960, 10 * millis))
    }

    @Test
    fun `a new frame size starts a fresh window, so sizes are never averaged together`() {
        val meter = FramePerfMeter(framesPerReport = 2)
        meter.record(640, 480, 5 * millis)

        assertNull(meter.record(1280, 960, 40 * millis))
        assertEquals("analysis 1280x960 avgMs=40.0 frames=2", meter.record(1280, 960, 40 * millis))
    }
}
