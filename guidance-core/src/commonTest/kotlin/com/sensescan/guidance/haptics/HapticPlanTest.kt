package com.sensescan.guidance.haptics

import com.sensescan.guidance.state.GuidanceState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Contract for the haptic pattern, which on the target device is all timing.
 *
 * The Galaxy A21s reports no composition primitives, no predefined effects and no
 * amplitude control, so `VibrationEffect.startComposition()` would play silence and the
 * amplitude array handed to `createWaveform()` is ignored. The only expressive
 * dimension left is when the motor is on and when it is off.
 *
 * Its ERM motor also takes roughly 50 ms to spin up and the same to stop, which sets
 * hard floors: a pulse shorter than that is never felt, and a period below about an
 * eighth of a second blurs into an undifferentiated buzz. Those floors are enforced
 * here rather than left to a caller to remember.
 */
class HapticPlanTest {

    private val tuning = HapticTuning(
        minOnMillis = 45L,
        minPeriodMillis = 120L,
        maxPeriodMillis = 700L,
    )

    private fun plan(state: GuidanceState, proximity: Float = 0.5f) =
        planHaptics(state, proximity, tuning)

    private fun HapticPlan.period(): Long = timingsMillis.sum()

    // ---------------------------------------------------------------------
    // Every state must feel different
    // ---------------------------------------------------------------------

    @Test
    fun `each state produces a distinguishable pattern`() {
        val patterns = GuidanceState.entries.map { plan(it).timingsMillis }
        assertEquals(
            patterns.size,
            patterns.distinct().size,
            "two states produced the same pattern, so the user cannot tell them apart",
        )
    }

    @Test
    fun `a decode plays once rather than repeating`() {
        // The task is finished. A repeating buzz afterwards would be nagging rather
        // than informative.
        assertEquals(NO_REPEAT, plan(GuidanceState.DECODED).repeatIndex)
    }

    @Test
    fun `the guidance states repeat so the feedback is continuous`() {
        for (state in listOf(GuidanceState.SEARCHING, GuidanceState.SIGHTED, GuidanceState.ALIGNED)) {
            assertTrue(
                plan(state).repeatIndex >= 0,
                "$state must repeat, otherwise guidance stops after one pulse",
            )
        }
    }

    // ---------------------------------------------------------------------
    // Proximity drives the rate while sighted
    // ---------------------------------------------------------------------

    @Test
    fun `getting closer shortens the pulse period`() {
        val far = plan(GuidanceState.SIGHTED, proximity = 0f).period()
        val middling = plan(GuidanceState.SIGHTED, proximity = 0.5f).period()
        val near = plan(GuidanceState.SIGHTED, proximity = 1f).period()
        assertTrue(middling < far, "closing in must speed the pulse up: $far then $middling")
        assertTrue(near < middling, "closing in must speed the pulse up: $middling then $near")
    }

    @Test
    fun `the period stays within the range the motor can actually follow`() {
        // Outside these bounds the pattern is either imperceptible or an undifferentiated
        // buzz, so clamping is a hardware fact rather than defensive coding.
        for (proximity in listOf(-0.5f, 0f, 0.25f, 0.5f, 0.75f, 1f, 1.5f)) {
            val period = plan(GuidanceState.SIGHTED, proximity).period()
            assertTrue(
                period in tuning.minPeriodMillis..tuning.maxPeriodMillis,
                "period $period at proximity $proximity is outside the usable range",
            )
        }
    }

    @Test
    fun `proximity outside the unit range is clamped rather than rejected`() {
        assertEquals(
            plan(GuidanceState.SIGHTED, proximity = 0f).timingsMillis,
            plan(GuidanceState.SIGHTED, proximity = -0.5f).timingsMillis,
        )
        assertEquals(
            plan(GuidanceState.SIGHTED, proximity = 1f).timingsMillis,
            plan(GuidanceState.SIGHTED, proximity = 1.5f).timingsMillis,
        )
    }

    // ---------------------------------------------------------------------
    // Floors the motor imposes
    // ---------------------------------------------------------------------

    @Test
    fun `every on-pulse is long enough for the motor to spin up`() {
        // An ERM motor that is switched off before it has spun up produces nothing at
        // all, which would read as the haptics being broken.
        for (state in GuidanceState.entries) {
            for (proximity in listOf(0f, 0.5f, 1f)) {
                planHaptics(state, proximity, tuning).onDurations().forEach { on ->
                    assertTrue(
                        on >= tuning.minOnMillis,
                        "$state produced a ${on}ms pulse, below the ${tuning.minOnMillis}ms floor",
                    )
                }
            }
        }
    }

    @Test
    fun `no timing is ever negative and no pattern is empty`() {
        for (state in GuidanceState.entries) {
            val timings = plan(state).timingsMillis
            assertTrue(timings.isNotEmpty(), "$state produced an empty pattern")
            assertTrue(timings.all { it >= 0L }, "$state produced a negative timing: $timings")
        }
    }

    @Test
    fun `patterns start with an off entry as the platform expects`() {
        // VibrationEffect.createWaveform reads the first entry as a delay. Getting this
        // wrong shifts every pulse and inverts the on/off duty cycle.
        for (state in GuidanceState.entries) {
            assertTrue(
                plan(state).timingsMillis.size % 2 == 0,
                "$state produced an odd-length pattern, so off and on entries do not pair up",
            )
        }
    }

    // ---------------------------------------------------------------------
    // Tuning
    // ---------------------------------------------------------------------

    @Test
    fun `an inverted period range is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            HapticTuning(minPeriodMillis = 700L, maxPeriodMillis = 120L)
        }
    }

    @Test
    fun `a period floor shorter than the pulse floor is rejected`() {
        // The motor cannot be on for longer than the whole cycle.
        assertFailsWith<IllegalArgumentException> {
            HapticTuning(minOnMillis = 200L, minPeriodMillis = 120L, maxPeriodMillis = 700L)
        }
    }

    @Test
    fun `a non-positive pulse floor is rejected`() {
        assertFailsWith<IllegalArgumentException> { HapticTuning(minOnMillis = 0L) }
    }
}
