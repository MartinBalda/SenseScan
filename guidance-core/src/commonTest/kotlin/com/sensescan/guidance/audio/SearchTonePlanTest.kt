package com.sensescan.guidance.audio

import com.sensescan.guidance.haptics.HapticTuning
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SearchTonePlanTest {

    @Test
    fun `the search ping sits above every guidance tone`() {
        val guidance = AudioTuning()

        assertTrue(planSearchTone(guidance).frequencyHz > guidance.maxFrequencyHz)
    }

    @Test
    fun `the search ping stays above a retuned guidance range`() {
        val guidance = AudioTuning(minFrequencyHz = 300f, maxFrequencyHz = 1500f)

        assertTrue(planSearchTone(guidance).frequencyHz > guidance.maxFrequencyHz)
    }

    @Test
    fun `the search ping is softer than guidance`() {
        val plan = planSearchTone(AudioTuning())

        assertTrue(plan.leftGain < 1f)
        assertTrue(plan.leftGain > 0f)
    }

    @Test
    fun `the search ping carries no direction`() {
        val plan = planSearchTone(AudioTuning())

        assertEquals(plan.leftGain, plan.rightGain)
        assertEquals(GlideDirection.NONE, plan.glide)
    }

    @Test
    fun `the search ping pulses in step with the searching vibration`() {
        val haptics = HapticTuning(maxPeriodMillis = 700L)

        assertEquals(1000f / 700f, planSearchTone(AudioTuning(), haptics).pulseHz, 0.0001f)
    }

    @Test
    fun `the search ping is never a continuous tone`() {
        assertTrue(planSearchTone(AudioTuning()).pulseHz > 0f)
    }

    @Test
    fun `a gain outside the open unit interval is rejected`() {
        assertFailsWith<IllegalArgumentException> { SearchToneTuning(gain = 0f) }
        assertFailsWith<IllegalArgumentException> { SearchToneTuning(gain = 1f) }
    }

    @Test
    fun `a ping ratio that does not raise the pitch is rejected`() {
        assertFailsWith<IllegalArgumentException> { SearchToneTuning(pitchAboveGuidance = 1f) }
    }
}
