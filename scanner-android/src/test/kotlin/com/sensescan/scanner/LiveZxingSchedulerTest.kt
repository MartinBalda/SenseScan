package com.sensescan.scanner

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [LiveZxingScheduler] in isolation, with fake `nowMillis` values -- no clock, no
 * threads, no Android. Mirrors the style of `guidance-core`'s `ReadConfirmerTest`.
 *
 * [LiveZxingScheduler.onFrame] returns a [LiveZxingScheduler.SightingGeneration]
 * (non-null) exactly where earlier versions of this test asserted `true`, and null where
 * they asserted `false`; [LiveZxingScheduler.onAttemptFinished] takes that generation
 * back, so most tests capture it in a local and assert on its nullness before using it.
 */
class LiveZxingSchedulerTest {

    @Test
    fun `no target never attempts`() {
        val scheduler = LiveZxingScheduler()

        assertNull(scheduler.onFrame(seenButUnreadable = false, nowMillis = 0L))
        assertNull(scheduler.onFrame(seenButUnreadable = false, nowMillis = 5_000L))
    }

    @Test
    fun `a fresh sighting waits out the start delay before attempting`() {
        val scheduler = LiveZxingScheduler(startDelayMillis = 1_000L)

        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 0L))
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 999L))
        assertNotNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 1_000L))
    }

    @Test
    fun `a frame with no target resets the sighting clock`() {
        val scheduler = LiveZxingScheduler(startDelayMillis = 1_000L)

        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 0L))
        assertNull(scheduler.onFrame(seenButUnreadable = false, nowMillis = 500L))
        // The sighting restarted at 500, not 0 -- 1000ms after the ORIGINAL start would
        // have been due already.
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 500L))
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 1_499L))
        assertNotNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 1_500L))
    }

    @Test
    fun `a successful ML Kit read resets the sighting clock`() {
        val scheduler = LiveZxingScheduler(startDelayMillis = 1_000L)

        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 0L))
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 900L))
        // ML Kit read it this frame -- seenButUnreadable is false even though a target exists.
        assertNull(scheduler.onFrame(seenButUnreadable = false, nowMillis = 950L))
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 951L))
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 1_950L))
        assertNotNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 1_951L))
    }

    @Test
    fun `only one decode may be in flight at a time`() {
        val scheduler = LiveZxingScheduler(startDelayMillis = 0L, backoffMultiplier = 0L, minGapMillis = 0L)

        val generation = scheduler.onFrame(seenButUnreadable = true, nowMillis = 0L)
        assertNotNull(generation)
        // Busy: further frames are dropped, not queued, no matter how much time passes.
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 1L))
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 10_000L))

        scheduler.onAttemptFinished(generation, durationMillis = 50L, endMillis = 10_001L)

        assertNotNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 10_001L))
    }

    @Test
    fun `the next attempt waits out the adaptive backoff after one finishes`() {
        val scheduler = LiveZxingScheduler(startDelayMillis = 0L, backoffMultiplier = 4L, minGapMillis = 0L)

        val generation = scheduler.onFrame(seenButUnreadable = true, nowMillis = 1_000L)
        assertNotNull(generation)
        assertFalse(scheduler.onAttemptFinished(generation, durationMillis = 100L, endMillis = 1_100L))

        // next earliest = end (1100) + 4 * duration (100) = 1500
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 1_499L))
        assertNotNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 1_500L))
    }

    @Test
    fun `a minimum gap floors the backoff after a very fast attempt`() {
        val scheduler = LiveZxingScheduler(startDelayMillis = 0L, backoffMultiplier = 4L, minGapMillis = 150L)

        val generation = scheduler.onFrame(seenButUnreadable = true, nowMillis = 0L)
        assertNotNull(generation)
        // duration 10ms * 4 = 40, well under the 150ms floor.
        scheduler.onAttemptFinished(generation, durationMillis = 10L, endMillis = 10L)

        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 159L))
        assertNotNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 160L))
    }

    @Test
    fun `an attempt slower than the ceiling disables the rest of the sighting`() {
        val scheduler = LiveZxingScheduler(startDelayMillis = 0L, minGapMillis = 0L, durationCeilingMillis = 600L)

        val generation = scheduler.onFrame(seenButUnreadable = true, nowMillis = 0L)
        assertNotNull(generation)
        assertTrue(scheduler.onAttemptFinished(generation, durationMillis = 700L, endMillis = 700L))

        // Same sighting, arbitrarily later: still disabled.
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 100_000L))

        // Losing and reacquiring the target starts a new sighting, re-enabling it
        // immediately (startDelayMillis is 0 here).
        assertNull(scheduler.onFrame(seenButUnreadable = false, nowMillis = 100_001L))
        assertNotNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 100_002L))
    }

    @Test
    fun `the per-sighting attempt cap eventually gives up`() {
        val scheduler = LiveZxingScheduler(
            startDelayMillis = 0L,
            backoffMultiplier = 0L,
            minGapMillis = 0L,
            maxAttemptsPerSighting = 2,
        )

        var now = 0L
        val first = scheduler.onFrame(seenButUnreadable = true, nowMillis = now)
        assertNotNull(first)
        scheduler.onAttemptFinished(first, durationMillis = 1L, endMillis = now)

        now += 1
        val second = scheduler.onFrame(seenButUnreadable = true, nowMillis = now)
        assertNotNull(second)
        scheduler.onAttemptFinished(second, durationMillis = 1L, endMillis = now)

        // Cap of 2 reached: a third attempt in the same sighting never fires, no matter
        // how much later.
        now += 1_000_000
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = now))

        // A new sighting resets the count and re-enables attempts immediately.
        assertNull(scheduler.onFrame(seenButUnreadable = false, nowMillis = now))
        assertNotNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = now + 1))
    }

    @Test
    fun `invalid tuning is rejected`() {
        assertFailsWith<IllegalArgumentException> { LiveZxingScheduler(startDelayMillis = -1L) }
        assertFailsWith<IllegalArgumentException> { LiveZxingScheduler(backoffMultiplier = -1L) }
        assertFailsWith<IllegalArgumentException> { LiveZxingScheduler(minGapMillis = -1L) }
        assertFailsWith<IllegalArgumentException> { LiveZxingScheduler(durationCeilingMillis = 0L) }
        assertFailsWith<IllegalArgumentException> { LiveZxingScheduler(maxAttemptsPerSighting = 0) }
    }

    // ---------------------------------------------------------------------
    // A review follow-up: a stale attempt -- one reserved by a sighting
    // that has since ended -- must only affect the sighting it actually belonged to,
    // not whichever sighting happens to be current when it finally reports back.
    // ---------------------------------------------------------------------

    @Test
    fun `a stale attempt finishing after its sighting ended does not disable the sighting that replaced it`() {
        val scheduler = LiveZxingScheduler(startDelayMillis = 0L, minGapMillis = 0L, durationCeilingMillis = 600L)

        // Sighting 1 reserves the only in-flight attempt.
        val staleGeneration = scheduler.onFrame(seenButUnreadable = true, nowMillis = 0L)
        assertNotNull(staleGeneration)

        // Sighting 1 ends (target lost, or ML Kit read it) while that attempt is still
        // in flight -- busy is deliberately left alone by rule 2.
        assertNull(scheduler.onFrame(seenButUnreadable = false, nowMillis = 50L))

        // Sighting 2 begins, but the single in-flight attempt is still busy, so nothing
        // is reserved for it yet.
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 51L))

        // The stale attempt (sighting 1's) now finishes, over the ceiling -- it must not
        // disable sighting 2, which never got a chance to attempt anything.
        val disabledSomething = scheduler.onAttemptFinished(staleGeneration, durationMillis = 700L, endMillis = 700L)
        assertFalse(disabledSomething, "a stale attempt must not report having disabled anything")

        // Sighting 2 is unaffected by the stale attempt's ceiling breach: it still gets
        // its own attempt once busy is released.
        assertNotNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 701L))
    }

    @Test
    fun `a stale attempt still releases busy and still feeds the adaptive backoff for whichever sighting is current`() {
        // Decision (see the class KDoc, rule 3): the backoff paces the single shared
        // background executor, not a specific sighting, so a stale attempt's measured
        // duration still counts even though it belongs to an ended sighting.
        val scheduler = LiveZxingScheduler(startDelayMillis = 0L, backoffMultiplier = 4L, minGapMillis = 0L)

        val staleGeneration = scheduler.onFrame(seenButUnreadable = true, nowMillis = 0L)
        assertNotNull(staleGeneration)
        assertNull(scheduler.onFrame(seenButUnreadable = false, nowMillis = 10L))
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 11L)) // sighting 2, still busy

        scheduler.onAttemptFinished(staleGeneration, durationMillis = 100L, endMillis = 1_100L)

        // Busy released by the stale finish, and its measured duration still paces the
        // next attempt for sighting 2: next earliest = 1100 + 4*100 = 1500.
        assertNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 1_499L))
        assertNotNull(scheduler.onFrame(seenButUnreadable = true, nowMillis = 1_500L))
    }
}
