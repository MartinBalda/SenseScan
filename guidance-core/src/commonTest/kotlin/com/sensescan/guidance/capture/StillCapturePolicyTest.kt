package com.sensescan.guidance.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** When the camera takes a high-resolution still of a code it sees but cannot read. */
class StillCapturePolicyTest {

    /** Feeds frames that see the code every 100 ms, like a camera, and returns the times a still was due. */
    private fun StillCapturePolicy.seen(fromMillis: Long, toMillis: Long): List<Long> =
        (fromMillis..toMillis step 100L).filter { onFrame(seenUnread = true, nowMillis = it) }

    @Test
    fun `the defaults are one second seen and then one still every two seconds`() {
        assertEquals(1_000L, StillCapturePolicy.DEFAULT_AFTER_MILLIS)
        assertEquals(2_000L, StillCapturePolicy.DEFAULT_EVERY_MILLIS)
        assertEquals(500L, StillCapturePolicy.DEFAULT_GAP_MILLIS)
    }

    @Test
    fun `a still is due once a code has been seen and not read for one second`() {
        val policy = StillCapturePolicy()
        assertEquals(listOf(11_000L), policy.seen(10_000L, 11_000L))
    }

    @Test
    fun `after a still the next one waits two seconds`() {
        val policy = StillCapturePolicy()
        assertEquals(listOf(1_000L, 3_000L, 5_000L), policy.seen(0L, 5_900L))
    }

    @Test
    fun `nothing seen never asks for a still`() {
        val policy = StillCapturePolicy()
        for (now in 0L..10_000L step 100L) assertFalse(policy.onFrame(seenUnread = false, nowMillis = now))
    }

    @Test
    fun `a short gap in the sighting keeps the clock`() {
        val policy = StillCapturePolicy()
        policy.onFrame(seenUnread = true, nowMillis = 0L)
        assertFalse(policy.onFrame(seenUnread = false, nowMillis = 300L))
        assertFalse(policy.onFrame(seenUnread = true, nowMillis = 400L))
        assertFalse(policy.onFrame(seenUnread = false, nowMillis = 600L))
        assertFalse(policy.onFrame(seenUnread = true, nowMillis = 800L))
        assertTrue(policy.onFrame(seenUnread = true, nowMillis = 1_000L))
    }

    @Test
    fun `a gap longer than half a second starts the clock over`() {
        val policy = StillCapturePolicy()
        policy.onFrame(seenUnread = true, nowMillis = 0L)
        assertFalse(policy.onFrame(seenUnread = true, nowMillis = 200L))
        assertFalse(policy.onFrame(seenUnread = true, nowMillis = 900L))
        assertFalse(policy.onFrame(seenUnread = true, nowMillis = 1_000L))
        assertFalse(policy.onFrame(seenUnread = true, nowMillis = 1_400L))
        assertFalse(policy.onFrame(seenUnread = true, nowMillis = 1_800L))
        assertTrue(policy.onFrame(seenUnread = true, nowMillis = 1_900L))
    }

    @Test
    fun `losing the code does not shorten the wait for the next still`() {
        val policy = StillCapturePolicy()
        assertEquals(listOf(1_000L), policy.seen(0L, 1_000L))
        assertEquals(listOf(3_000L), policy.seen(1_600L, 3_000L))
    }

    @Test
    fun `reset forgets the clock and the last still`() {
        val policy = StillCapturePolicy()
        assertEquals(listOf(1_000L), policy.seen(0L, 1_000L))
        policy.reset()
        assertEquals(listOf(2_100L), policy.seen(1_100L, 2_100L))
    }

    @Test
    fun `times must be positive`() {
        assertFailsWith<IllegalArgumentException> { StillCapturePolicy(afterMillis = 0L) }
        assertFailsWith<IllegalArgumentException> { StillCapturePolicy(everyMillis = 0L) }
        assertFailsWith<IllegalArgumentException> { StillCapturePolicy(gapMillis = 0L) }
    }
}
