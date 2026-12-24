package com.sensescan.guidance.cue

import com.sensescan.guidance.geometry.NormalizedRect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Contract for turning a detection into the three continuous values the feedback
 * layer renders, and for keeping those values steady enough to act on.
 *
 * The sensory mapping is deliberate: horizontal offset drives stereo pan, vertical
 * offset drives pitch, and closeness drives the haptic rate. Three independent
 * percepts can be followed simultaneously, whereas speech is serial and far too slow
 * for real-time guidance.
 *
 * Smoothing is a separate concern from the state machine's hysteresis. Hysteresis
 * stabilises a discrete state; it cannot help a continuous value, which needs a filter.
 */
class GuidanceCueTest {

    private val tolerance = 1e-4f

    private fun rect(centerX: Float, centerY: Float, size: Float) = NormalizedRect(
        left = centerX - size / 2f,
        top = centerY - size / 2f,
        right = centerX + size / 2f,
        bottom = centerY + size / 2f,
    )

    // ---------------------------------------------------------------------
    // Pan: the horizontal axis
    // ---------------------------------------------------------------------

    @Test
    fun `a centred code produces no pan`() {
        assertEquals(0f, computeCue(rect(0.5f, 0.5f, 0.5f)).pan, tolerance)
    }

    @Test
    fun `a code to the left pans left and one to the right pans right`() {
        // Sign convention: negative is the user's left. Inverting this would send the
        // user away from the code, so it is pinned down explicitly.
        assertTrue(computeCue(rect(0.25f, 0.5f, 0.2f)).pan < 0f, "a left-hand code must pan left")
        assertTrue(computeCue(rect(0.75f, 0.5f, 0.2f)).pan > 0f, "a right-hand code must pan right")
    }

    @Test
    fun `pan spans the full range across the frame`() {
        assertEquals(-1f, computeCue(rect(0f, 0.5f, 0.2f)).pan, tolerance)
        assertEquals(1f, computeCue(rect(1f, 0.5f, 0.2f)).pan, tolerance)
    }

    @Test
    fun `pan is clamped for a code that runs outside the frame`() {
        // Partially visible codes legitimately report centres beyond the frame, and an
        // unclamped pan would be meaningless to an audio renderer.
        assertEquals(-1f, computeCue(rect(-0.4f, 0.5f, 0.2f)).pan, tolerance)
        assertEquals(1f, computeCue(rect(1.4f, 0.5f, 0.2f)).pan, tolerance)
    }

    // ---------------------------------------------------------------------
    // Pitch: the vertical axis
    // ---------------------------------------------------------------------

    @Test
    fun `a code higher in the frame produces a higher pitch`() {
        val high = computeCue(rect(0.5f, 0.25f, 0.2f)).pitch
        val centre = computeCue(rect(0.5f, 0.5f, 0.2f)).pitch
        val low = computeCue(rect(0.5f, 0.75f, 0.2f)).pitch
        assertTrue(high > centre, "a code above centre must sound higher")
        assertTrue(centre > low, "a code below centre must sound lower")
    }

    @Test
    fun `pitch is centred at one half and spans the frame`() {
        assertEquals(0.5f, computeCue(rect(0.5f, 0.5f, 0.2f)).pitch, tolerance)
        assertEquals(1f, computeCue(rect(0.5f, 0f, 0.2f)).pitch, tolerance)
        assertEquals(0f, computeCue(rect(0.5f, 1f, 0.2f)).pitch, tolerance)
    }

    @Test
    fun `pitch is clamped for a code that runs outside the frame`() {
        assertEquals(1f, computeCue(rect(0.5f, -0.3f, 0.2f)).pitch, tolerance)
        assertEquals(0f, computeCue(rect(0.5f, 1.3f, 0.2f)).pitch, tolerance)
    }

    // ---------------------------------------------------------------------
    // Proximity: how close the code is to being readable
    // ---------------------------------------------------------------------

    @Test
    fun `proximity grows as the code fills more of the frame`() {
        val far = computeCue(rect(0.5f, 0.5f, 0.1f), targetCoverage = 0.5f).proximity
        val near = computeCue(rect(0.5f, 0.5f, 0.3f), targetCoverage = 0.5f).proximity
        assertTrue(near > far, "a larger code must read as closer")
    }

    @Test
    fun `proximity reaches one at the target coverage and is clamped beyond it`() {
        assertEquals(1f, computeCue(rect(0.5f, 0.5f, 0.5f), targetCoverage = 0.5f).proximity, tolerance)
        assertEquals(1f, computeCue(rect(0.5f, 0.5f, 0.9f), targetCoverage = 0.5f).proximity, tolerance)
    }

    @Test
    fun `proximity uses the larger extent so wide barcodes are not under-reported`() {
        // A 1D barcode is wide and short. Judging it by its height would claim it is
        // far away when it already fills the frame horizontally.
        val barcode = NormalizedRect(left = 0.1f, top = 0.45f, right = 0.9f, bottom = 0.55f)
        assertEquals(1f, computeCue(barcode, targetCoverage = 0.5f).proximity, tolerance)
    }

    @Test
    fun `a non-positive target coverage is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            computeCue(rect(0.5f, 0.5f, 0.2f), targetCoverage = 0f)
        }
    }

    // ---------------------------------------------------------------------
    // Smoothing: the reason the smoother exists
    // ---------------------------------------------------------------------

    @Test
    fun `the first cue passes through untouched`() {
        // Starting from zero would drag the very first cue towards the frame centre and
        // briefly point the user the wrong way.
        val smoother = CueSmoother(smoothingFactor = 0.35f)
        val first = GuidanceCue(pan = 0.8f, pitch = 0.2f, proximity = 0.6f)
        val result = smoother.smooth(first)
        assertEquals(0.8f, result.pan, tolerance)
        assertEquals(0.2f, result.pitch, tolerance)
        assertEquals(0.6f, result.proximity, tolerance)
    }

    @Test
    fun `jitter is damped to a fraction of its input spread`() {
        // The bounding box wobbles by several percent between frames even when the
        // device is still. Rendering that raw produces an audible warble the user
        // cannot distinguish from real movement.
        val smoother = CueSmoother(smoothingFactor = 0.35f)
        val jitter = listOf(0.1f, -0.1f)
        var index = 0
        val outputs = mutableListOf<Float>()
        repeat(40) {
            val cue = GuidanceCue(pan = jitter[index % jitter.size], pitch = 0.5f, proximity = 0.5f)
            val smoothed = smoother.smooth(cue)
            if (index >= 20) outputs += smoothed.pan // ignore the warm-up
            index++
        }
        val inputSpread = 0.2f
        val outputSpread = outputs.max() - outputs.min()
        assertTrue(
            outputSpread < inputSpread / 2f,
            "smoothed spread $outputSpread should be far below the input spread $inputSpread",
        )
    }

    @Test
    fun `a step change moves partway rather than jumping`() {
        val smoother = CueSmoother(smoothingFactor = 0.35f)
        smoother.smooth(GuidanceCue(pan = 0f, pitch = 0.5f, proximity = 0.5f))
        val stepped = smoother.smooth(GuidanceCue(pan = 1f, pitch = 0.5f, proximity = 0.5f)).pan
        assertTrue(stepped > 0f, "the cue must respond to real movement")
        assertTrue(stepped < 1f, "the cue must not jump straight to the new value")
    }

    @Test
    fun `sustained movement converges on the new value`() {
        // Damping must not turn into permanent lag: if the user really has moved, the
        // cue has to arrive.
        val smoother = CueSmoother(smoothingFactor = 0.35f)
        smoother.smooth(GuidanceCue(pan = 0f, pitch = 0.5f, proximity = 0.5f))
        var last = 0f
        repeat(20) {
            last = smoother.smooth(GuidanceCue(pan = 1f, pitch = 0.5f, proximity = 0.5f)).pan
        }
        assertTrue(last > 0.99f, "sustained movement should converge, reached $last")
    }

    @Test
    fun `every channel is smoothed not just pan`() {
        val smoother = CueSmoother(smoothingFactor = 0.35f)
        smoother.smooth(GuidanceCue(pan = 0f, pitch = 0f, proximity = 0f))
        val stepped = smoother.smooth(GuidanceCue(pan = 1f, pitch = 1f, proximity = 1f))
        assertTrue(stepped.pitch > 0f && stepped.pitch < 1f, "pitch must be smoothed")
        assertTrue(stepped.proximity > 0f && stepped.proximity < 1f, "proximity must be smoothed")
    }

    @Test
    fun `reset makes the next cue pass through again`() {
        val smoother = CueSmoother(smoothingFactor = 0.35f)
        smoother.smooth(GuidanceCue(pan = -1f, pitch = 0f, proximity = 0f))
        smoother.reset()
        assertEquals(0.7f, smoother.smooth(GuidanceCue(0.7f, 0.5f, 0.5f)).pan, tolerance)
    }

    @Test
    fun `a smoothing factor outside the open unit range is rejected`() {
        // Zero would freeze the cue at its first value; anything above one overshoots.
        assertFailsWith<IllegalArgumentException> { CueSmoother(smoothingFactor = 0f) }
        assertFailsWith<IllegalArgumentException> { CueSmoother(smoothingFactor = -0.1f) }
        assertFailsWith<IllegalArgumentException> { CueSmoother(smoothingFactor = 1.1f) }
    }
}
