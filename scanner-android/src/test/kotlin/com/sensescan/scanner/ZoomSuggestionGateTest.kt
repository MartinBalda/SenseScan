package com.sensescan.scanner

import com.sensescan.guidance.speech.ZoomChange
import kotlin.test.Test
import kotlin.test.assertEquals

/** Z1b: a zoom suggestion from before "Scan again" must not zoom or speak on the new scan. */
class ZoomSuggestionGateTest {

    private val applied = mutableListOf<Float>()
    private val reported = mutableListOf<ZoomChange>()
    private val queue = ArrayDeque<Runnable>()
    private val gate = ZoomSuggestionGate(
        applyZoom = { applied += it },
        post = { queue.addLast(it) },
        onChange = { reported += it },
    )

    private fun drain() {
        while (queue.isNotEmpty()) queue.removeFirst().run()
    }

    @Test
    fun `a suggestion zooms the camera and reports the change`() {
        gate.suggest(2f)
        drain()
        assertEquals(listOf(2f), applied)
        assertEquals(listOf(ZoomChange.ZOOM_IN), reported)
    }

    @Test
    fun `a suggestion queued before a reset is dropped, neither zooming nor reporting`() {
        gate.suggest(2f)
        gate.reset()
        drain()
        assertEquals(listOf(1f), applied)
        assertEquals(emptyList(), reported)
        assertEquals(1f, gate.currentRatio)
    }

    @Test
    fun `a stale suggestion does not use up the classifier for the new scan`() {
        gate.suggest(2f)
        gate.reset()
        drain()
        gate.suggest(2f)
        drain()
        assertEquals(listOf(ZoomChange.ZOOM_IN), reported)
        assertEquals(listOf(1f, 2f), applied)
    }

    @Test
    fun `reset puts the camera at 1x silently`() {
        gate.suggest(3f)
        drain()
        reported.clear()
        gate.reset()
        drain()
        assertEquals(1f, gate.currentRatio)
        assertEquals(1, gate.resetCount)
        assertEquals(1f, applied.last())
        assertEquals(emptyList(), reported)
    }
}
