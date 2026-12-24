package com.sensescan.guidance.audio

import com.sensescan.guidance.cue.GuidanceCue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Contract for turning a cue into concrete synthesis parameters.
 *
 * The target device has a single loudspeaker, so stereo panning is not degraded
 * through it — it is absent. The horizontal axis therefore has two encodings: real
 * stereo gain when headphones are present, and a single-speaker encoding otherwise.
 *
 * The mono encoding is a considered default rather than a proven one. It is judged by
 * the tester's ear on the device; these tests only pin down that it is coherent,
 * directional and symmetric.
 */
class AudioCuePlanTest {

    private val tolerance = 1e-3f
    private val tuning = AudioTuning(
        minFrequencyHz = 220f,
        maxFrequencyHz = 880f,
        maxPulseHz = 8f,
        glideDeadZone = 0.05f,
    )

    private fun cue(pan: Float = 0f, pitch: Float = 0.5f, proximity: Float = 0.5f) =
        GuidanceCue(pan = pan, pitch = pitch, proximity = proximity)

    private fun stereo(pan: Float = 0f, pitch: Float = 0.5f) =
        planAudioCue(cue(pan, pitch), AudioOutputMode.STEREO, tuning)

    private fun mono(pan: Float = 0f, pitch: Float = 0.5f) =
        planAudioCue(cue(pan, pitch), AudioOutputMode.MONO, tuning)

    // ---------------------------------------------------------------------
    // The vertical axis is the same in both modes
    // ---------------------------------------------------------------------

    @Test
    fun `pitch spans the configured frequency range`() {
        assertEquals(220f, stereo(pitch = 0f).frequencyHz, tolerance)
        assertEquals(880f, stereo(pitch = 1f).frequencyHz, tolerance)
    }

    @Test
    fun `the frequency mapping is geometric so it sounds evenly spaced`() {
        // Pitch is perceived logarithmically. A linear map would bunch all the useful
        // resolution at the top of the range, where it is least useful.
        assertEquals(440f, stereo(pitch = 0.5f).frequencyHz, tolerance)
    }

    @Test
    fun `the vertical axis behaves identically in mono`() {
        assertEquals(stereo(pitch = 0.25f).frequencyHz, mono(pitch = 0.25f).frequencyHz, tolerance)
        assertEquals(stereo(pitch = 0.75f).frequencyHz, mono(pitch = 0.75f).frequencyHz, tolerance)
    }

    // ---------------------------------------------------------------------
    // Stereo: the horizontal axis is gain
    // ---------------------------------------------------------------------

    @Test
    fun `a centred code is balanced between the channels`() {
        val plan = stereo(pan = 0f)
        assertEquals(plan.leftGain, plan.rightGain, tolerance)
    }

    @Test
    fun `panning hard left silences the right channel and vice versa`() {
        assertEquals(0f, stereo(pan = -1f).rightGain, tolerance)
        assertEquals(0f, stereo(pan = 1f).leftGain, tolerance)
        assertTrue(stereo(pan = -1f).leftGain > 0.9f)
        assertTrue(stereo(pan = 1f).rightGain > 0.9f)
    }

    @Test
    fun `panning holds constant power so the tone does not dip in the middle`() {
        // Linear gain panning loses about 3 dB at the centre, which reads as the code
        // getting further away exactly when the user has centred it.
        for (pan in listOf(-1f, -0.5f, 0f, 0.5f, 1f)) {
            val plan = stereo(pan = pan)
            val power = plan.leftGain * plan.leftGain + plan.rightGain * plan.rightGain
            assertEquals(1f, power, tolerance, "power at pan $pan")
        }
    }

    @Test
    fun `stereo mode does not pulse or glide`() {
        for (pan in listOf(-1f, -0.3f, 0f, 0.3f, 1f)) {
            val plan = stereo(pan = pan)
            assertEquals(0f, plan.pulseHz, tolerance, "pulse at pan $pan")
            assertEquals(GlideDirection.NONE, plan.glide, "glide at pan $pan")
        }
    }

    // ---------------------------------------------------------------------
    // Mono: the horizontal axis becomes rate and glide
    // ---------------------------------------------------------------------

    @Test
    fun `mono mode feeds both channels equally because the device sums them`() {
        for (pan in listOf(-1f, 0f, 1f)) {
            val plan = mono(pan = pan)
            assertEquals(plan.leftGain, plan.rightGain, tolerance, "gains at pan $pan")
            assertTrue(plan.leftGain > 0f, "the tone must be audible at pan $pan")
        }
    }

    @Test
    fun `a centred code in mono is a steady tone with no glide`() {
        val plan = mono(pan = 0f)
        assertEquals(0f, plan.pulseHz, tolerance)
        assertEquals(GlideDirection.NONE, plan.glide)
    }

    @Test
    fun `mono glide points the way the user must move`() {
        // A code to the right means the camera must swing right, which is signalled by
        // a rising glide. Inverting this sends the user away from the code.
        assertEquals(GlideDirection.UP, mono(pan = 0.5f).glide, "a right-hand code must glide up")
        assertEquals(GlideDirection.DOWN, mono(pan = -0.5f).glide, "a left-hand code must glide down")
    }

    @Test
    fun `a nearly centred code in mono does not glide`() {
        // Without a dead zone the glide would flip back and forth on jitter alone,
        // which is the audible equivalent of a flapping state.
        assertEquals(GlideDirection.NONE, mono(pan = 0.02f).glide)
        assertEquals(GlideDirection.NONE, mono(pan = -0.02f).glide)
    }

    @Test
    fun `mono pulse rate grows with distance from centre`() {
        assertTrue(mono(pan = 0.8f).pulseHz > mono(pan = 0.3f).pulseHz)
        assertEquals(8f, mono(pan = 1f).pulseHz, tolerance)
    }

    @Test
    fun `mono pulse rate is symmetric so only the glide carries the side`() {
        for (magnitude in listOf(0.2f, 0.5f, 1f)) {
            assertEquals(
                mono(pan = magnitude).pulseHz,
                mono(pan = -magnitude).pulseHz,
                tolerance,
                "pulse rate at magnitude $magnitude",
            )
        }
    }

    // ---------------------------------------------------------------------
    // Tuning
    // ---------------------------------------------------------------------

    @Test
    fun `an inverted frequency range is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            AudioTuning(minFrequencyHz = 880f, maxFrequencyHz = 220f)
        }
    }

    @Test
    fun `a non-positive frequency is rejected because the mapping is geometric`() {
        assertFailsWith<IllegalArgumentException> { AudioTuning(minFrequencyHz = 0f) }
    }

    @Test
    fun `a non-positive maximum pulse rate is rejected`() {
        assertFailsWith<IllegalArgumentException> { AudioTuning(maxPulseHz = 0f) }
    }

    @Test
    fun `a negative glide dead zone is rejected`() {
        assertFailsWith<IllegalArgumentException> { AudioTuning(glideDeadZone = -0.1f) }
    }
}
