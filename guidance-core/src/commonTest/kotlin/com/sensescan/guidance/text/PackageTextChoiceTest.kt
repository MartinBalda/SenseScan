package com.sensescan.guidance.text

import com.sensescan.guidance.wording.PackageTextKeys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The package text screen's rules both apps share. */
class PackageTextChoiceTest {

    @Test
    fun `the checked lines in list order trimmed and joined with one space make the name`() {
        val lines = listOf(" Jabón ", "Dove", "90 g")
        assertEquals("Jabón 90 g", packageTextName(lines, setOf(2, 0)))
        assertEquals("Dove", packageTextName(lines, setOf(1)))
    }

    @Test
    fun `no checked line or only blank ones give no name`() {
        assertNull(packageTextName(listOf("Jabón"), emptySet()))
        assertNull(packageTextName(listOf("  ", "Jabón"), setOf(0)))
        assertEquals("Jabón Dove", packageTextName(listOf("Jabón", " ", "Dove"), setOf(0, 1, 2)))
        assertEquals("Jabón", packageTextName(listOf("Jabón"), setOf(0, 5)))
    }

    @Test
    fun `the hint names the turn to make and upright text needs none`() {
        assertNull(packageTextHintKey(TextOrientation.UPRIGHT))
        assertEquals(PackageTextKeys.upsideDown, packageTextHintKey(TextOrientation.UPSIDE_DOWN))
        assertEquals(PackageTextKeys.turnClockwise, packageTextHintKey(TextOrientation.QUARTER_TURN_RIGHT))
        assertEquals(PackageTextKeys.turnCounterclockwise, packageTextHintKey(TextOrientation.QUARTER_TURN_LEFT))
    }
}
