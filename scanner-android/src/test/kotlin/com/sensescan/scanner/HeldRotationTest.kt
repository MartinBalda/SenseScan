package com.sensescan.scanner

import android.view.Surface
import kotlin.test.Test
import kotlin.test.assertEquals

class HeldRotationTest {

    private val applied = mutableListOf<Int>()
    private val held = HeldRotation { applied += it }

    @Test
    fun `device quarter turns map to the opposite surface rotation`() {
        assertEquals(Surface.ROTATION_0, surfaceRotationFor(0))
        assertEquals(Surface.ROTATION_270, surfaceRotationFor(90))
        assertEquals(Surface.ROTATION_180, surfaceRotationFor(180))
        assertEquals(Surface.ROTATION_90, surfaceRotationFor(270))
    }

    @Test
    fun `a new quadrant applies a new target rotation`() {
        held.onOrientation(2)
        held.onOrientation(92)
        held.onOrientation(268)
        assertEquals(listOf(Surface.ROTATION_0, Surface.ROTATION_270, Surface.ROTATION_90), applied)
    }

    @Test
    fun `readings in the same quadrant or near a boundary apply nothing more`() {
        held.onOrientation(0)
        held.onOrientation(44)
        held.onOrientation(46)
        held.onOrientation(350)
        assertEquals(listOf(Surface.ROTATION_0), applied)
    }

    @Test
    fun `lying flat keeps the last rotation and before any reading applies nothing`() {
        held.onOrientation(-1)
        assertEquals(emptyList(), applied)
        held.onOrientation(180)
        held.onOrientation(-1)
        assertEquals(listOf(Surface.ROTATION_180), applied)
    }
}
