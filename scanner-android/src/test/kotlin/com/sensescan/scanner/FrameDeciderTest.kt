package com.sensescan.scanner

import com.sensescan.guidance.read.CodeGatherer
import com.sensescan.guidance.read.FrameDecider
import com.sensescan.guidance.read.GatheredCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The per-frame decision of [CodeScanner], driven with fake codes and a fake clock: no ML Kit, no CameraX. */
class FrameDeciderTest {

    /** [id] tells two sightings of the same code apart; it plays no part in the code's identity. */
    private data class Fake(val format: Int, val value: String, val id: Int = 0)

    private val a = Fake(1, "A")
    private val b = Fake(2, "B")
    private val none = FrameDecider.Decision.None

    private fun decider(windowMillis: Long = CodeGatherer.DEFAULT_WINDOW_MILLIS) = FrameDecider<Fake>(
        codeOf = { GatheredCode(it.format, it.value) },
        gatherer = CodeGatherer(windowMillis = windowMillis),
    )

    @Test
    fun `one code is confirmed by the single-code path on its second frame`() {
        val decider = decider()

        assertEquals(none, decider.onFrame(listOf(a), target = a, nowMillis = 0L))
        assertEquals(
            FrameDecider.Decision.Single(a, fromGathering = false),
            decider.onFrame(listOf(a), target = a, nowMillis = 100L),
        )
    }

    @Test
    fun `an unread target never decides`() {
        val decider = decider()

        assertEquals(none, decider.onFrame(emptyList(), target = null, nowMillis = 0L))
        assertEquals(none, decider.onFrame(emptyList(), target = null, nowMillis = 100L))
    }

    @Test
    fun `the single-code path is held back while a window is open`() {
        val decider = decider()

        assertEquals(none, decider.onFrame(listOf(a, b), target = a, nowMillis = 0L))
        assertEquals(none, decider.onFrame(listOf(a, b), target = a, nowMillis = 100L))
        assertEquals(none, decider.onFrame(listOf(a, b), target = a, nowMillis = 200L))
    }

    @Test
    fun `a window forgets the read the single-code path was waiting to confirm`() {
        val decider = decider(windowMillis = 300L)

        assertEquals(none, decider.onFrame(listOf(a), target = a, nowMillis = 0L))
        assertEquals(none, decider.onFrame(listOf(a, b), target = a, nowMillis = 100L))
        // Closes with each code seen once: nothing confirmed.
        assertEquals(none, decider.onFrame(emptyList(), target = null, nowMillis = 400L))
        // Had the first read survived the window this would be its second, inside the confirmer's window.
        assertEquals(none, decider.onFrame(listOf(a), target = a, nowMillis = 450L))
    }

    @Test
    fun `two codes repeated in the window end in a list in first-seen order`() {
        val decider = decider()

        decider.onFrame(listOf(a, b), target = a, nowMillis = 0L)
        decider.onFrame(listOf(b, a), target = b, nowMillis = 500L)

        assertEquals(
            FrameDecider.Decision.Several(listOf(a, b)),
            decider.onFrame(listOf(a, b), target = a, nowMillis = 1_000L),
        )
    }

    @Test
    fun `the closing frame may no longer show a code and its earlier sighting is delivered`() {
        val decider = decider()
        val firstA = Fake(1, "A", id = 1)
        val laterB = Fake(2, "B", id = 2)

        decider.onFrame(listOf(firstA, Fake(2, "B", id = 9)), target = firstA, nowMillis = 0L)
        decider.onFrame(listOf(Fake(1, "A", id = 5), laterB), target = null, nowMillis = 500L)

        val decision = decider.onFrame(emptyList(), target = null, nowMillis = 1_000L)

        val several = decision as FrameDecider.Decision.Several<Fake>
        assertEquals(listOf(Fake(1, "A"), Fake(2, "B")), several.barcodes.map { it.copy(id = 0) })
        assertSame(laterB, several.barcodes[1], "the latest sighting of each code is the one delivered")
    }

    @Test
    fun `one repeated code in the window is read as a single result`() {
        val decider = decider()

        decider.onFrame(listOf(a, b), target = a, nowMillis = 0L)
        decider.onFrame(listOf(a), target = a, nowMillis = 500L)

        assertEquals(
            FrameDecider.Decision.Single(a, fromGathering = true),
            decider.onFrame(listOf(a), target = a, nowMillis = 1_000L),
        )
    }

    @Test
    fun `no code repeating in the window decides nothing and the decider is idle again`() {
        val decider = decider()

        decider.onFrame(listOf(a, b), target = a, nowMillis = 0L)
        assertEquals(none, decider.onFrame(emptyList(), target = null, nowMillis = 1_000L))

        assertEquals(none, decider.onFrame(listOf(a), target = a, nowMillis = 1_100L))
        assertEquals(
            FrameDecider.Decision.Single(a, fromGathering = false),
            decider.onFrame(listOf(a), target = a, nowMillis = 1_200L),
        )
    }

    @Test
    fun `a live ZXing read just before a window does not combine with one just after it`() {
        val decider = decider(windowMillis = 300L)

        // The first read of "Z", then a window opens on a following frame.
        assertFalse(decider.acceptLiveZxing(format = 3, rawValue = "Z", nowMillis = 0L))
        assertEquals(none, decider.onFrame(listOf(a, b), target = a, nowMillis = 50L))
        assertEquals(none, decider.onFrame(listOf(a, b), target = a, nowMillis = 200L))

        // The window closes with both codes seen twice.
        assertEquals(
            FrameDecider.Decision.Several(listOf(a, b)),
            decider.onFrame(listOf(a, b), target = a, nowMillis = 350L),
        )

        // Still inside the confirmer's own 1 s window of the first read, yet it is only a first read again.
        assertFalse(decider.acceptLiveZxing(format = 3, rawValue = "Z", nowMillis = 400L))
        assertTrue(decider.acceptLiveZxing(format = 3, rawValue = "Z", nowMillis = 450L))
    }

    @Test
    fun `a live ZXing read is refused while a window is open`() {
        val decider = decider()
        decider.onFrame(listOf(a, b), target = a, nowMillis = 0L)

        assertFalse(decider.acceptLiveZxing(format = 3, rawValue = "Z", nowMillis = 100L))
        assertFalse(decider.acceptLiveZxing(format = 3, rawValue = "Z", nowMillis = 200L))
        assertFalse(decider.acceptLiveZxing(format = 3, rawValue = "Z", nowMillis = 300L))
    }

    @Test
    fun `a live ZXing read arriving after the window closed is judged on its own`() {
        val decider = decider()
        decider.onFrame(listOf(a, b), target = a, nowMillis = 0L)
        decider.onFrame(listOf(a, b), target = a, nowMillis = 1_000L)

        assertFalse(decider.acceptLiveZxing(format = 3, rawValue = "Z", nowMillis = 1_050L))
        assertTrue(decider.acceptLiveZxing(format = 3, rawValue = "Z", nowMillis = 1_100L))
    }

    @Test
    fun `reset drops a window in progress`() {
        val decider = decider()
        decider.onFrame(listOf(a, b), target = a, nowMillis = 0L)

        decider.reset()

        assertFalse(decider.acceptLiveZxing(format = 3, rawValue = "Z", nowMillis = 100L))
        assertTrue(decider.acceptLiveZxing(format = 3, rawValue = "Z", nowMillis = 200L))
    }
}
