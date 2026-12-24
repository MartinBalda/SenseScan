package com.sensescan.guidance.haptics

import com.sensescan.guidance.state.GuidanceState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HapticSequencerTest {

    private val repeating = HapticPlan(timingsMillis = listOf(655L, 45L), repeatIndex = 0)
    private val oneShot = HapticPlan(timingsMillis = listOf(0L, 150L, 80L, 250L), repeatIndex = NO_REPEAT)

    @Test
    fun `the first pattern plays without a gap`() {
        val sequencer = HapticSequencer(gapMillis = 150L)

        assertEquals(repeating, sequencer.next(GuidanceState.SEARCHING, repeating))
    }

    @Test
    fun `an update within the same state plays without a gap`() {
        val sequencer = HapticSequencer(gapMillis = 150L)
        sequencer.next(GuidanceState.SIGHTED, repeating)
        val faster = HapticPlan(timingsMillis = listOf(200L, 45L), repeatIndex = 0)

        assertEquals(faster, sequencer.next(GuidanceState.SIGHTED, faster))
    }

    @Test
    fun `a state change prefixes a one-shot pattern with the gap`() {
        val sequencer = HapticSequencer(gapMillis = 150L)
        sequencer.next(GuidanceState.ALIGNED, repeating)

        assertEquals(
            HapticPlan(timingsMillis = listOf(150L, 150L, 80L, 250L), repeatIndex = NO_REPEAT),
            sequencer.next(GuidanceState.DECODED, oneShot),
        )
    }

    @Test
    fun `a state change delays only the first cycle of a repeating pattern`() {
        val sequencer = HapticSequencer(gapMillis = 150L)
        sequencer.next(GuidanceState.SEARCHING, repeating)
        val sighted = HapticPlan(timingsMillis = listOf(200L, 45L), repeatIndex = 0)

        assertEquals(
            HapticPlan(timingsMillis = listOf(350L, 45L, 200L, 45L), repeatIndex = 2),
            sequencer.next(GuidanceState.SIGHTED, sighted),
        )
    }

    @Test
    fun `the repeated cycles keep the original rhythm`() {
        val sequencer = HapticSequencer(gapMillis = 150L)
        sequencer.next(GuidanceState.SEARCHING, repeating)
        val sighted = HapticPlan(timingsMillis = listOf(200L, 45L), repeatIndex = 0)

        val played = sequencer.next(GuidanceState.SIGHTED, sighted)
        val loop = played.timingsMillis.drop(played.repeatIndex)

        assertEquals(sighted.timingsMillis, loop)
    }

    @Test
    fun `the loop of an odd-length pattern still starts on an off entry`() {
        val sequencer = HapticSequencer(gapMillis = 150L)
        sequencer.next(GuidanceState.SEARCHING, repeating)
        val oddLength = HapticPlan(timingsMillis = listOf(100L, 45L, 30L), repeatIndex = 0)

        val played = sequencer.next(GuidanceState.SIGHTED, oddLength)

        assertEquals(0, played.repeatIndex % 2)
        assertEquals(oddLength.timingsMillis, played.timingsMillis.drop(played.repeatIndex))
    }

    @Test
    fun `a state change leaves a non-leading loop start in place`() {
        val sequencer = HapticSequencer(gapMillis = 150L)
        sequencer.next(GuidanceState.SEARCHING, repeating)
        val introThenLoop = HapticPlan(timingsMillis = listOf(0L, 300L, 200L, 45L), repeatIndex = 2)

        assertEquals(
            HapticPlan(timingsMillis = listOf(150L, 300L, 200L, 45L), repeatIndex = 2),
            sequencer.next(GuidanceState.ALIGNED, introThenLoop),
        )
    }

    @Test
    fun `a zero gap leaves every pattern untouched`() {
        val sequencer = HapticSequencer(gapMillis = 0L)
        sequencer.next(GuidanceState.ALIGNED, repeating)

        assertEquals(oneShot, sequencer.next(GuidanceState.DECODED, oneShot))
    }

    @Test
    fun `reset makes the next pattern play without a gap`() {
        val sequencer = HapticSequencer(gapMillis = 150L)
        sequencer.next(GuidanceState.ALIGNED, repeating)
        sequencer.reset()

        assertEquals(oneShot, sequencer.next(GuidanceState.DECODED, oneShot))
    }

    @Test
    fun `negative gap is rejected`() {
        assertFailsWith<IllegalArgumentException> { HapticSequencer(gapMillis = -1L) }
    }
}
