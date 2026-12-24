package com.sensescan.feedback.audio

import com.sensescan.guidance.audio.AudioCuePlan
import com.sensescan.guidance.audio.GlideDirection
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * «Grave»: the search sound can be a recorded sample
 * looped in place of the synthesized tone, until the next plan replaces it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ToneRendererSampleTest {

    @Test
    fun `a looped sample is not silent`() {
        val renderer = ToneRenderer()

        renderer.loopSample(ShortArray(4) { 1000 })

        assertTrue(renderer.isLoopingSample)
        assertFalse(renderer.isSilent)
    }

    @Test
    fun `the next plan ends the sample`() {
        val renderer = ToneRenderer()
        renderer.loopSample(ShortArray(4) { 1000 })

        renderer.update(AudioCuePlan(frequencyHz = 440f, leftGain = 0f, rightGain = 0f, pulseHz = 0f, glide = GlideDirection.NONE))

        assertFalse(renderer.isLoopingSample)
        assertTrue(renderer.isSilent)
    }

    @Test
    fun `an empty sample is refused`() {
        // An empty loop reported a sound while the last plan played.
        kotlin.test.assertFailsWith<IllegalArgumentException> { ToneRenderer().loopSample(ShortArray(0)) }
    }
}
