package com.sensescan.guidance.read

import com.sensescan.guidance.read.CodeGatherer.Outcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CodeGathererTest {

    private val qr = 256
    private val ean = 32
    private val a = GatheredCode(qr, "A")
    private val b = GatheredCode(ean, "B")
    private val c = GatheredCode(qr, "C")

    private fun gatherer() = CodeGatherer(requiredFrames = 2, windowMillis = 1_000L)

    @Test
    fun `frames with one code or none never start a window`() {
        val gatherer = gatherer()

        assertEquals(Outcome.Idle, gatherer.onFrame(emptyList(), 0L))
        assertEquals(Outcome.Idle, gatherer.onFrame(listOf(a), 100L))
        assertEquals(Outcome.Idle, gatherer.onFrame(listOf(a), 200L))
        assertFalse(gatherer.isGathering)
    }

    @Test
    fun `two different codes in one frame start the window`() {
        val gatherer = gatherer()

        assertEquals(Outcome.Gathering, gatherer.onFrame(listOf(a, b), 0L))
        assertTrue(gatherer.isGathering)
    }

    @Test
    fun `the same code twice in a frame is one code`() {
        val gatherer = gatherer()

        assertEquals(Outcome.Idle, gatherer.onFrame(listOf(a, a), 0L))
    }

    @Test
    fun `the same value in two formats is two codes`() {
        val gatherer = gatherer()

        assertEquals(Outcome.Gathering, gatherer.onFrame(listOf(GatheredCode(qr, "1"), GatheredCode(ean, "1")), 0L))
    }

    @Test
    fun `it keeps gathering until the window has passed - including for frames with one code or none`() {
        val gatherer = gatherer()
        gatherer.onFrame(listOf(a, b), 0L)

        assertEquals(Outcome.Gathering, gatherer.onFrame(listOf(a), 200L))
        assertEquals(Outcome.Gathering, gatherer.onFrame(emptyList(), 600L))
        assertEquals(Outcome.Gathering, gatherer.onFrame(listOf(a, b), 999L))
    }

    @Test
    fun `at the end of the window every code seen in enough frames is reported - in the order first seen`() {
        val gatherer = gatherer()
        gatherer.onFrame(listOf(a, b), 0L)
        gatherer.onFrame(listOf(b, a), 300L)

        assertEquals(Outcome.Several(listOf(a, b)), gatherer.onFrame(listOf(a), 1_000L))
    }

    @Test
    fun `a code seen in a single frame is not reported`() {
        val gatherer = gatherer()
        gatherer.onFrame(listOf(a, b, c), 0L)
        gatherer.onFrame(listOf(a, b), 300L)

        assertEquals(Outcome.Several(listOf(a, b)), gatherer.onFrame(emptyList(), 1_200L))
    }

    @Test
    fun `the frame that ends the window still counts`() {
        val gatherer = gatherer()
        gatherer.onFrame(listOf(a, b), 0L)

        assertEquals(Outcome.Several(listOf(a, b)), gatherer.onFrame(listOf(a, b), 1_000L))
    }

    @Test
    fun `when only one code was confirmed it is that code alone`() {
        val gatherer = gatherer()
        gatherer.onFrame(listOf(a, b), 0L)
        gatherer.onFrame(listOf(a), 400L)

        assertEquals(Outcome.One(a), gatherer.onFrame(listOf(a), 1_100L))
    }

    @Test
    fun `when nothing was seen twice nothing is reported and the window is over`() {
        val gatherer = gatherer()
        gatherer.onFrame(listOf(a, b), 0L)

        assertEquals(Outcome.Nothing, gatherer.onFrame(emptyList(), 1_000L))
        assertFalse(gatherer.isGathering)
    }

    @Test
    fun `after a verdict the next sighting of two codes starts a fresh window with fresh counts`() {
        val gatherer = gatherer()
        gatherer.onFrame(listOf(a, b), 0L)
        gatherer.onFrame(listOf(a, b), 100L)
        gatherer.onFrame(emptyList(), 1_000L)

        assertEquals(Outcome.Gathering, gatherer.onFrame(listOf(a, b), 2_000L))
        assertEquals(Outcome.Nothing, gatherer.onFrame(emptyList(), 3_000L))
    }

    @Test
    fun `reset drops a window in progress`() {
        val gatherer = gatherer()
        gatherer.onFrame(listOf(a, b), 0L)
        gatherer.onFrame(listOf(a, b), 100L)

        gatherer.reset()

        assertFalse(gatherer.isGathering)
        assertEquals(Outcome.Idle, gatherer.onFrame(listOf(a), 1_100L))
    }

    @Test
    fun `the number of frames a code needs follows the configuration`() {
        val gatherer = CodeGatherer(requiredFrames = 3, windowMillis = 1_000L)
        gatherer.onFrame(listOf(a, b), 0L)
        gatherer.onFrame(listOf(a, b), 100L)
        gatherer.onFrame(listOf(a), 200L)

        assertEquals(Outcome.One(a), gatherer.onFrame(emptyList(), 1_000L))
    }

    @Test
    fun `the configuration must make sense`() {
        assertFailsWith<IllegalArgumentException> { CodeGatherer(requiredFrames = 0) }
        assertFailsWith<IllegalArgumentException> { CodeGatherer(windowMillis = 0L) }
    }
}
