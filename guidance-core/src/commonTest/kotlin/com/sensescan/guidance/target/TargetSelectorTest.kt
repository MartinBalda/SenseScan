package com.sensescan.guidance.target

import com.sensescan.guidance.geometry.NormalizedRect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class TargetSelectorTest {

    /** A 0.1-wide square centred on ([x], [y]). */
    private fun box(x: Float, y: Float) = NormalizedRect(x - 0.05f, y - 0.05f, x + 0.05f, y + 0.05f)

    @Test
    fun `nothing in view selects nothing`() {
        assertNull(TargetSelector().select(emptyList()))
    }

    @Test
    fun `a single code is selected`() {
        assertEquals(0, TargetSelector().select(listOf(box(0.2f, 0.8f))))
    }

    @Test
    fun `without a lock the code nearest the centre is selected`() {
        val boxes = listOf(box(0.1f, 0.1f), box(0.55f, 0.5f), box(0.9f, 0.5f))

        assertEquals(1, TargetSelector().select(boxes))
    }

    @Test
    fun `a locked code is kept even when another is nearer the centre`() {
        val selector = TargetSelector(lockRadius = 0.15f)
        selector.select(listOf(box(0.2f, 0.5f)))

        assertEquals(0, selector.select(listOf(box(0.22f, 0.5f), box(0.5f, 0.5f))))
    }

    @Test
    fun `the lock follows the code as it moves`() {
        val selector = TargetSelector(lockRadius = 0.15f)
        selector.select(listOf(box(0.2f, 0.5f)))
        selector.select(listOf(box(0.3f, 0.5f), box(0.5f, 0.5f)))

        assertEquals(0, selector.select(listOf(box(0.4f, 0.5f), box(0.5f, 0.5f))))
    }

    @Test
    fun `the lock prefers the candidate nearest the previous target`() {
        val selector = TargetSelector(lockRadius = 0.15f)
        selector.select(listOf(box(0.3f, 0.5f)))

        assertEquals(1, selector.select(listOf(box(0.4f, 0.5f), box(0.32f, 0.5f))))
    }

    @Test
    fun `when the locked code leaves - the one nearest the centre is acquired`() {
        val selector = TargetSelector(lockRadius = 0.15f)
        selector.select(listOf(box(0.1f, 0.5f)))

        assertEquals(1, selector.select(listOf(box(0.9f, 0.9f), box(0.6f, 0.5f))))
    }

    @Test
    fun `a frame with nothing in view keeps the lock`() {
        val selector = TargetSelector(lockRadius = 0.15f)
        selector.select(listOf(box(0.2f, 0.5f)))
        selector.select(emptyList())

        assertEquals(0, selector.select(listOf(box(0.2f, 0.5f), box(0.5f, 0.5f))))
    }

    @Test
    fun `reset drops the lock`() {
        val selector = TargetSelector(lockRadius = 0.15f)
        selector.select(listOf(box(0.2f, 0.5f)))
        selector.reset()

        assertEquals(1, selector.select(listOf(box(0.2f, 0.5f), box(0.5f, 0.5f))))
    }

    @Test
    fun `non-positive lock radius is rejected`() {
        assertFailsWith<IllegalArgumentException> { TargetSelector(lockRadius = 0f) }
    }
}
