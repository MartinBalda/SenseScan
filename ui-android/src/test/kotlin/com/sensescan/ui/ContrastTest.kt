package com.sensescan.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ContrastTest {

    @Test
    fun `black on white is 21 to 1`() {
        assertEquals(21.0, Contrast.ratio(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.001)
    }

    @Test
    fun `the ratio is symmetric and 1 for equal colours`() {
        assertEquals(1.0, Contrast.ratio(0xFF0B5FA5.toInt(), 0xFF0B5FA5.toInt()), 0.0001)
        assertEquals(Contrast.ratio(0xFF0B5FA5.toInt(), 0xFFFFFFFF.toInt()), Contrast.ratio(0xFFFFFFFF.toInt(), 0xFF0B5FA5.toInt()), 0.0001)
    }

    @Test
    fun `the toolbar blue with white text is 6 point 57 to 1`() {
        assertEquals(6.57, Contrast.ratio(0xFF0B5FA5.toInt(), 0xFFFFFFFF.toInt()), 0.005)
    }
}
