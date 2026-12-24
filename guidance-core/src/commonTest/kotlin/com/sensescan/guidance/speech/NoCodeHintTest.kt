package com.sensescan.guidance.speech

import com.sensescan.guidance.state.GuidanceState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NoCodeHintTest {

    private val searching = GuidanceState.SEARCHING

    @Test
    fun `the default is about ten seconds`() {
        assertEquals(10_000L, NoCodeHint.DEFAULT_AFTER_MILLIS)
    }

    @Test
    fun `it is due once the search has gone ten seconds with no code`() {
        val hint = NoCodeHint()
        assertFalse(hint.onState(searching, 1_000L))
        assertFalse(hint.onState(searching, 10_999L))
        assertTrue(hint.onState(searching, 11_000L))
    }

    @Test
    fun `it is due only once per scan`() {
        val hint = NoCodeHint()
        hint.onState(searching, 0L)
        assertTrue(hint.onState(searching, 15_000L))

        assertFalse(hint.onState(searching, 15_100L))
        assertFalse(hint.onState(searching, 60_000L))
    }

    @Test
    fun `the clock starts at the first searching frame - not at construction`() {
        val hint = NoCodeHint()

        assertFalse(hint.onState(searching, 100_000L))
        assertFalse(hint.onState(searching, 109_999L))
        assertTrue(hint.onState(searching, 110_000L))
    }

    @Test
    fun `a new scan can be told again after reset`() {
        val hint = NoCodeHint()
        hint.onState(searching, 0L)
        assertTrue(hint.onState(searching, 15_000L))

        hint.reset()

        assertFalse(hint.onState(searching, 20_000L))
        assertFalse(hint.onState(searching, 29_999L))
        assertTrue(hint.onState(searching, 30_000L))
    }

    @Test
    fun `a code sighted before the limit restarts the count when the search loses it`() {
        val hint = NoCodeHint()
        hint.onState(searching, 0L)
        assertFalse(hint.onState(GuidanceState.SIGHTED, 9_000L))

        assertFalse(hint.onState(searching, 11_000L))
        assertFalse(hint.onState(searching, 20_999L))
        assertTrue(hint.onState(searching, 21_000L))
    }

    @Test
    fun `a person who loses the code later still gets the hint once`() {
        val hint = NoCodeHint()
        hint.onState(GuidanceState.SIGHTED, 0L)
        hint.onState(GuidanceState.ALIGNED, 5_000L)

        assertFalse(hint.onState(searching, 40_000L))
        assertTrue(hint.onState(searching, 55_000L))
        assertFalse(hint.onState(searching, 80_000L))
    }

    @Test
    fun `time spent following a code never counts as searching`() {
        val hint = NoCodeHint()
        repeat(20) { step -> assertFalse(hint.onState(GuidanceState.SIGHTED, step * 5_000L)) }
    }

    @Test
    fun `a decoded code is never followed by the hint`() {
        val hint = NoCodeHint()
        hint.onState(searching, 0L)
        assertFalse(hint.onState(GuidanceState.DECODED, 14_000L))

        assertFalse(hint.onState(GuidanceState.DECODED, 40_000L))
    }

    @Test
    fun `a custom delay is honoured and must be positive`() {
        val hint = NoCodeHint(afterMillis = 2_000L)
        hint.onState(searching, 0L)
        assertFalse(hint.onState(searching, 1_999L))
        assertTrue(hint.onState(searching, 2_000L))

        assertFailsWith<IllegalArgumentException> { NoCodeHint(afterMillis = 0L) }
    }
}
