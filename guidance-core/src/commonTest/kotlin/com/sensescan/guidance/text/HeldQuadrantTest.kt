package com.sensescan.guidance.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HeldQuadrantTest {

    @Test
    fun `the first reading snaps to the nearest quarter turn`() {
        assertEquals(0, HeldQuadrant().update(10))
        assertEquals(90, HeldQuadrant().update(80))
        assertEquals(180, HeldQuadrant().update(185))
        assertEquals(270, HeldQuadrant().update(265))
    }

    @Test
    fun `359 degrees is upright`() {
        assertEquals(0, HeldQuadrant().update(359))
        assertEquals(0, HeldQuadrant().update(350))
    }

    @Test
    fun `unknown and out of range readings change nothing`() {
        val held = HeldQuadrant()
        assertNull(held.update(-1))
        assertNull(held.quadrant)
        held.update(90)
        assertNull(held.update(-1))
        assertNull(held.update(400))
        assertEquals(90, held.quadrant)
    }

    @Test
    fun `a repeated reading in the same quadrant reports no change`() {
        val held = HeldQuadrant()
        assertEquals(0, held.update(0))
        assertNull(held.update(5))
        assertNull(held.update(359))
    }

    @Test
    fun `hysteresis keeps the quadrant around the 45 degree boundary`() {
        val held = HeldQuadrant()
        held.update(0)
        assertNull(held.update(44))
        assertNull(held.update(46))
        assertNull(held.update(59))
        assertEquals(0, held.quadrant)
        // Within 30 degrees of 90: switches.
        assertEquals(90, held.update(60))
        // Back across 45 stays at 90 until within 30 of 0.
        assertNull(held.update(46))
        assertNull(held.update(31))
        assertEquals(0, held.update(30))
    }

    @Test
    fun `hysteresis works across the wrap from 0 to 270`() {
        val held = HeldQuadrant()
        held.update(0)
        assertNull(held.update(301))
        assertEquals(270, held.update(300))
        assertNull(held.update(329))
        assertEquals(0, held.update(330))
    }

    @Test
    fun `a half turn switches at once`() {
        val held = HeldQuadrant()
        held.update(0)
        assertEquals(180, held.update(180))
        assertEquals(90, held.update(90))
        assertEquals(270, held.update(270))
    }
}
