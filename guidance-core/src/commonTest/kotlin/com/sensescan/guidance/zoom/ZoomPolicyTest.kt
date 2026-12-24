package com.sensescan.guidance.zoom

import com.sensescan.guidance.geometry.NormalizedRect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ZoomPolicyTest {

    private fun policy(maxRatio: Float = 10f) = ZoomPolicy(maxRatio = maxRatio)

    /** A box of the given size centred on ([cx], [cy]). */
    private fun box(width: Float, height: Float, cx: Float = 0.5f, cy: Float = 0.5f) =
        NormalizedRect(cx - width / 2f, cy - height / 2f, cx + width / 2f, cy + height / 2f)

    private fun assertRatio(expected: Float, actual: Float) = assertEquals(expected, actual, 0.001f)

    @Test
    fun `starts at the normal view`() {
        assertRatio(1f, policy().ratio)
    }

    @Test
    fun `a small centred code zooms in until its longer side reaches the target`() {
        val zoom = policy()

        val step = assertNotNull(zoom.onFrame(box(0.16f, 0.05f), nowMillis = 0L))

        assertEquals(ZoomStep.Change.ZOOM_IN, step.change)
        assertRatio(2.5f, step.ratio)
        assertRatio(2.5f, zoom.ratio)
    }

    @Test
    fun `a code already large enough does not zoom`() {
        val zoom = policy()

        assertNull(zoom.onFrame(box(0.30f, 0.10f), nowMillis = 0L))
        assertRatio(1f, zoom.ratio)
    }

    @Test
    fun `the ratio never passes the ceiling`() {
        val zoom = policy()

        val step = assertNotNull(zoom.onFrame(box(0.05f, 0.02f), nowMillis = 0L))

        assertRatio(ZoomPolicy.CEILING_RATIO, step.ratio)
    }

    @Test
    fun `the ratio never passes what the camera supports`() {
        val zoom = policy(maxRatio = 2f)

        val step = assertNotNull(zoom.onFrame(box(0.10f, 0.03f), nowMillis = 0L))

        assertRatio(2f, step.ratio)
    }

    @Test
    fun `an off centre code zooms only as far as keeps it in view`() {
        val zoom = policy()

        // Right edge at 0.7 plus a 0.05 margin is 0.25 from the centre; 0.5 / 0.25 is 2.
        val step = assertNotNull(zoom.onFrame(box(0.10f, 0.03f, cx = 0.65f), nowMillis = 0L))

        assertRatio(2f, step.ratio)
    }

    @Test
    fun `a code near the edge does not zoom at all`() {
        val zoom = policy()

        assertNull(zoom.onFrame(box(0.12f, 0.04f, cx = 0.85f), nowMillis = 0L))
        assertRatio(1f, zoom.ratio)
    }

    @Test
    fun `a second step waits for the camera to settle`() {
        val zoom = policy()
        assertNotNull(zoom.onFrame(box(0.08f, 0.03f), nowMillis = 0L))
        assertRatio(3f, zoom.ratio)
        // At 3x the same code is 0.24 wide, still small, but the zoom is at its ceiling.
        assertNull(zoom.onFrame(box(0.24f, 0.09f), nowMillis = 2_000L))

        val other = policy()
        assertNotNull(other.onFrame(box(0.16f, 0.05f, cx = 0.62f), nowMillis = 0L))
        // Kept in view: the right edge at 0.70 plus the margin allows 2x.
        assertRatio(2f, other.ratio)
        assertNull(other.onFrame(box(0.16f, 0.05f), nowMillis = 999L))

        val second = assertNotNull(other.onFrame(box(0.16f, 0.05f), nowMillis = 1_000L))
        assertEquals(ZoomStep.Change.ZOOM_IN, second.change)
        assertRatio(3f, second.ratio)
    }

    @Test
    fun `a code lost long enough goes back to the normal view`() {
        val zoom = policy()
        assertNotNull(zoom.onFrame(box(0.16f, 0.05f), nowMillis = 0L))

        assertNull(zoom.onFrame(null, nowMillis = 2_999L))
        val step = assertNotNull(zoom.onFrame(null, nowMillis = 3_000L))

        assertEquals(ZoomStep.Change.BACK_TO_NORMAL, step.change)
        assertRatio(1f, step.ratio)
        assertRatio(1f, zoom.ratio)
        assertNull(zoom.onFrame(null, nowMillis = 9_000L))
    }

    @Test
    fun `a code seen again keeps the zoom`() {
        val zoom = policy()
        assertNotNull(zoom.onFrame(box(0.16f, 0.05f), nowMillis = 0L))
        assertNull(zoom.onFrame(box(0.40f, 0.12f), nowMillis = 2_500L))

        assertNull(zoom.onFrame(null, nowMillis = 5_000L))
        assertRatio(2.5f, zoom.ratio)
    }

    @Test
    fun `no code at the normal view never reports a change`() {
        val zoom = policy()

        assertNull(zoom.onFrame(null, nowMillis = 0L))
        assertNull(zoom.onFrame(null, nowMillis = 60_000L))
    }

    @Test
    fun `reset returns to the normal view and starts fresh`() {
        val zoom = policy()
        assertNotNull(zoom.onFrame(box(0.16f, 0.05f), nowMillis = 0L))

        zoom.reset()

        assertRatio(1f, zoom.ratio)
        assertNull(zoom.onFrame(null, nowMillis = 10_000L))
        val step = assertNotNull(zoom.onFrame(box(0.16f, 0.05f), nowMillis = 10_100L))
        assertRatio(2.5f, step.ratio)
    }

    @Test
    fun `the camera limit must allow the normal view`() {
        assertFailsWith<IllegalArgumentException> { ZoomPolicy(maxRatio = 0.5f) }
    }
}
