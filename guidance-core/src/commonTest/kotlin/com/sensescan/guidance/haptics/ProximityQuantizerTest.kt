package com.sensescan.guidance.haptics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Contract for rounding a continuous proximity value into a small number of evenly
 * spaced buckets before it reaches [planHaptics].
 *
 * The entire reason [quantizeProximity] exists is that raw, per-frame proximity is
 * never exactly equal from one analysed frame to the next, so feeding it straight to
 * [planHaptics] makes every [HapticPlan] compare unequal to the last one played --
 * defeating the whole point of only replaying the vibration when the plan actually
 * changes, and on an ERM motor turning what should be distinct pulses into one
 * continuous buzz. The property test at the bottom of this class is that reason,
 * expressed directly: two nearby but unequal raw values must land on the same bucket.
 */
class ProximityQuantizerTest {

    // ---------------------------------------------------------------------
    // Default steps = 5: buckets at 0, 0.25, 0.5, 0.75, 1
    // ---------------------------------------------------------------------

    @Test
    fun `values snap to the five evenly spaced default buckets`() {
        assertEquals(0f, quantizeProximity(0f))
        assertEquals(0f, quantizeProximity(0.1f))
        assertEquals(0.25f, quantizeProximity(0.2f))
        assertEquals(0.5f, quantizeProximity(0.5f))
        assertEquals(1f, quantizeProximity(0.9f))
        assertEquals(1f, quantizeProximity(1f))
    }

    @Test
    fun `a value exactly halfway between two buckets rounds up to the higher bucket`() {
        // 0.125 sits exactly between the 0 and 0.25 buckets; 0.375 sits exactly between
        // the 0.25 and 0.5 buckets. Both are ties, and the tie-break direction only
        // matters for reproducibility, not correctness -- but it must be pinned down so
        // a future change to the rounding function cannot silently flip it.
        assertEquals(0.25f, quantizeProximity(0.125f))
        assertEquals(0.5f, quantizeProximity(0.375f))
    }

    // ---------------------------------------------------------------------
    // Clamping
    // ---------------------------------------------------------------------

    @Test
    fun `a value below zero is clamped before quantizing`() {
        assertEquals(0f, quantizeProximity(-0.5f))
    }

    @Test
    fun `a value above one is clamped before quantizing`() {
        assertEquals(1f, quantizeProximity(1.5f))
    }

    // ---------------------------------------------------------------------
    // Degenerate step counts
    // ---------------------------------------------------------------------

    @Test
    fun `steps of 2 quantizes to only the two extremes`() {
        assertEquals(0f, quantizeProximity(0.4f, steps = 2))
        assertEquals(1f, quantizeProximity(0.5f, steps = 2))
        assertEquals(1f, quantizeProximity(0.6f, steps = 2))
    }

    @Test
    fun `steps of 1 or fewer is rejected`() {
        assertFailsWith<IllegalArgumentException> { quantizeProximity(0.5f, steps = 1) }
        assertFailsWith<IllegalArgumentException> { quantizeProximity(0.5f, steps = 0) }
        assertFailsWith<IllegalArgumentException> { quantizeProximity(0.5f, steps = -1) }
    }

    // ---------------------------------------------------------------------
    // The property that actually matters
    // ---------------------------------------------------------------------

    @Test
    fun `two nearby but unequal raw proximity values land on the same bucket`() {
        // This is the exact jitter this function is meant to absorb: two readings a
        // fraction of a percent apart, both close to the 0.5 bucket, must quantize to
        // the identical Float so the haptic plan does not compare unequal every frame.
        assertEquals(quantizeProximity(0.498f), quantizeProximity(0.502f))
        assertEquals(quantizeProximity(0.5001f), quantizeProximity(0.5049f))
    }
}
