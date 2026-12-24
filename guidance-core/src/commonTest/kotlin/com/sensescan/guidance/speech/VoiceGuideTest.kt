package com.sensescan.guidance.speech

import com.sensescan.guidance.cue.GuidanceCue
import com.sensescan.guidance.state.GuidanceState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class VoiceGuideTest {

    private fun guide() = VoiceGuide(
        centerDeadZone = 0.15f,
        closeEnough = 0.8f,
        minGapMillis = 1_200L,
        repeatMillis = 2_500L,
    )

    private fun VoiceGuide.direction(state: GuidanceState, cue: GuidanceCue, nowMillis: Long) =
        onCue(state, cue, nowMillis)?.direction

    private fun cue(pan: Float = 0f, pitch: Float = 0.5f, proximity: Float = 0.5f) =
        GuidanceCue(pan = pan, pitch = pitch, proximity = proximity)

    @Test
    fun `nothing is said unless a code is sighted`() {
        val guide = guide()

        assertNull(guide.onCue(GuidanceState.SEARCHING, cue(pan = 0.8f), nowMillis = 0L))
        assertNull(guide.onCue(GuidanceState.ALIGNED, cue(pan = 0.8f), nowMillis = 5_000L))
        assertNull(guide.onCue(GuidanceState.DECODED, cue(pan = 0.8f), nowMillis = 10_000L))
    }

    @Test
    fun `a code to the right asks to move right`() {
        assertEquals(VoiceDirection.RIGHT, guide().direction(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 0L))
    }

    @Test
    fun `a code to the left asks to move left`() {
        assertEquals(VoiceDirection.LEFT, guide().direction(GuidanceState.SIGHTED, cue(pan = -0.6f), nowMillis = 0L))
    }

    @Test
    fun `a code near the top asks to move up`() {
        assertEquals(VoiceDirection.UP, guide().direction(GuidanceState.SIGHTED, cue(pitch = 0.9f), nowMillis = 0L))
    }

    @Test
    fun `a code near the bottom asks to move down`() {
        assertEquals(VoiceDirection.DOWN, guide().direction(GuidanceState.SIGHTED, cue(pitch = 0.1f), nowMillis = 0L))
    }

    @Test
    fun `the larger error is corrected first`() {
        val direction = guide().direction(GuidanceState.SIGHTED, cue(pan = 0.4f, pitch = 0.95f), nowMillis = 0L)

        assertEquals(VoiceDirection.UP, direction)
    }

    @Test
    fun `a centred but distant code asks to come closer`() {
        assertEquals(VoiceDirection.CLOSER, guide().direction(GuidanceState.SIGHTED, cue(proximity = 0.3f), nowMillis = 0L))
    }

    @Test
    fun `a centred and close code needs no instruction`() {
        assertNull(guide().onCue(GuidanceState.SIGHTED, cue(proximity = 0.9f), nowMillis = 0L))
    }

    @Test
    fun `small offsets inside the dead zone are not corrected`() {
        assertNull(guide().onCue(GuidanceState.SIGHTED, cue(pan = 0.1f, pitch = 0.55f, proximity = 0.9f), nowMillis = 0L))
    }

    @Test
    fun `nothing is said again before the minimum gap`() {
        val guide = guide()
        guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 0L)

        assertNull(guide.onCue(GuidanceState.SIGHTED, cue(pan = -0.6f), nowMillis = 1_199L))
        assertEquals(VoiceDirection.LEFT, guide.direction(GuidanceState.SIGHTED, cue(pan = -0.6f), nowMillis = 1_200L))
    }

    @Test
    fun `the same instruction is not repeated before the repeat interval`() {
        val guide = guide()
        guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 0L)

        assertNull(guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 2_000L))
        assertEquals(VoiceDirection.RIGHT, guide.direction(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 2_500L))
    }

    @Test
    fun `other speech also holds instructions back`() {
        val guide = guide()
        guide.onSpeech(nowMillis = 0L)

        assertNull(guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 1_000L))
        assertEquals(VoiceDirection.RIGHT, guide.direction(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 1_200L))
    }

    @Test
    fun `reset forgets what was said`() {
        val guide = guide()
        guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 0L)
        guide.reset()

        assertEquals(VoiceDirection.RIGHT, guide.direction(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 100L))
    }

    @Test
    fun `invalid tuning is rejected`() {
        assertFailsWith<IllegalArgumentException> { VoiceGuide(centerDeadZone = 0f) }
        assertFailsWith<IllegalArgumentException> { VoiceGuide(closeEnough = 1.5f) }
        assertFailsWith<IllegalArgumentException> { VoiceGuide(minGapMillis = -1L) }
        assertFailsWith<IllegalArgumentException> { VoiceGuide(minGapMillis = 3_000L, repeatMillis = 1_000L) }
    }

    @Test
    fun `closer is suppressed after the too-close hint`() {
        val guide = guide()
        guide.suppressCloser()

        assertNull(guide.onCue(GuidanceState.SIGHTED, cue(proximity = 0.3f), nowMillis = 0L))
    }

    @Test
    fun `losing the code lifts the closer suppression`() {
        val guide = guide()
        guide.suppressCloser()
        guide.onCodeLost()

        assertEquals(VoiceDirection.CLOSER, guide.direction(GuidanceState.SIGHTED, cue(proximity = 0.3f), nowMillis = 0L))
    }

    @Test
    fun `reset lifts the closer suppression`() {
        val guide = guide()
        guide.suppressCloser()
        guide.reset()

        assertEquals(VoiceDirection.CLOSER, guide.direction(GuidanceState.SIGHTED, cue(proximity = 0.3f), nowMillis = 0L))
    }

    @Test
    fun `suppressing closer does not silence pan and pitch corrections`() {
        val guide = guide()
        guide.suppressCloser()

        assertEquals(VoiceDirection.RIGHT, guide.direction(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 0L))
    }

    @Test
    fun `the first direction of a scan names the phone`() {
        val first = guide().onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 0L)

        assertEquals(VoiceInstruction(VoiceDirection.RIGHT, namesPhone = true), first)
    }

    @Test
    fun `later directions of the same scan are the short word`() {
        val guide = guide()
        guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 0L)

        assertEquals(
            VoiceInstruction(VoiceDirection.LEFT, namesPhone = false),
            guide.onCue(GuidanceState.SIGHTED, cue(pan = -0.6f), nowMillis = 1_200L),
        )
        assertEquals(
            VoiceInstruction(VoiceDirection.RIGHT, namesPhone = false),
            guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 2_400L),
        )
    }

    @Test
    fun `losing the code does not start a new scan`() {
        val guide = guide()
        guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 0L)
        guide.onCodeLost()

        assertEquals(
            VoiceInstruction(VoiceDirection.RIGHT, namesPhone = false),
            guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 2_500L),
        )
    }

    @Test
    fun `reset makes the next direction name the phone again`() {
        val guide = guide()
        guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 0L)
        guide.reset()

        assertEquals(
            VoiceInstruction(VoiceDirection.RIGHT, namesPhone = true),
            guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 100L),
        )
    }

    @Test
    fun `a first instruction that is held back keeps the full phrase for the next one`() {
        val guide = guide()
        guide.onSpeech(nowMillis = 0L)

        assertNull(guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 1_000L))
        assertEquals(
            VoiceInstruction(VoiceDirection.RIGHT, namesPhone = true),
            guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 1_200L),
        )
    }

    @Test
    fun `a full phrase cut off by an announcement is said in full again`() {
        val guide = guide()
        guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 0L)
        // "Code detected" is spoken in the same frame and flushes the phrase.
        guide.onSpeech(nowMillis = 0L)

        assertEquals(
            VoiceInstruction(VoiceDirection.RIGHT, namesPhone = true),
            guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 1_200L),
        )
    }

    @Test
    fun `an announcement after the full phrase has had time to finish does not repeat it`() {
        val guide = guide()
        guide.onCue(GuidanceState.SIGHTED, cue(pan = 0.6f), nowMillis = 0L)
        guide.onSpeech(nowMillis = 3_000L)

        assertEquals(
            VoiceInstruction(VoiceDirection.LEFT, namesPhone = false),
            guide.onCue(GuidanceState.SIGHTED, cue(pan = -0.6f), nowMillis = 4_200L),
        )
    }

    @Test
    fun `coming closer also names the phone when it is the first direction`() {
        val first = guide().onCue(GuidanceState.SIGHTED, cue(proximity = 0.3f), nowMillis = 0L)

        assertEquals(VoiceInstruction(VoiceDirection.CLOSER, namesPhone = true), first)
    }
}
