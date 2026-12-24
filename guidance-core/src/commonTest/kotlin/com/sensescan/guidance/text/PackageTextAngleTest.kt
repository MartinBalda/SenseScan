package com.sensescan.guidance.text

import kotlin.test.Test
import kotlin.test.assertEquals

class PackageTextAngleTest {

    private fun line(text: String, angle: Float?, height: Int = 30, confidence: Float? = 0.9f) =
        RecognizedLine(text = text, height = height, top = 0, left = 0, confidence = confidence, angle = angle)

    private fun lines(angle: Float?) = listOf(line("Ibuprofeno", angle), line("Comprimidos recubiertos", angle), line("Caja con 20", angle))

    @Test
    fun `lines at zero degrees are upright`() {
        assertEquals(TextOrientation.UPRIGHT, orientationFromAngles(lines(0f)))
    }

    @Test
    fun `lines at about 180 degrees are upside down on either side of the wrap`() {
        assertEquals(TextOrientation.UPSIDE_DOWN, orientationFromAngles(lines(180f)))
        assertEquals(TextOrientation.UPSIDE_DOWN, orientationFromAngles(lines(-178f)))
        assertEquals(TextOrientation.UPSIDE_DOWN, orientationFromAngles(lines(175f)))
    }

    @Test
    fun `lines reading upward at minus 90 need the product turned a quarter to the right`() {
        // Clockwise-positive angle: -90 means the text runs upward, letter tops point left, so the picture
        // needs +90 clockwise (see TextOrientation).
        assertEquals(TextOrientation.QUARTER_TURN_RIGHT, orientationFromAngles(lines(-90f)))
        assertEquals(TextOrientation.QUARTER_TURN_RIGHT, orientationFromAngles(lines(270f)))
    }

    @Test
    fun `lines reading downward at plus 90 need the product turned a quarter to the left`() {
        assertEquals(TextOrientation.QUARTER_TURN_LEFT, orientationFromAngles(lines(90f)))
    }

    @Test
    fun `a slight tilt is still the same orientation`() {
        assertEquals(TextOrientation.UPRIGHT, orientationFromAngles(lines(12f)))
        assertEquals(TextOrientation.UPRIGHT, orientationFromAngles(lines(-25f)))
        assertEquals(TextOrientation.QUARTER_TURN_LEFT, orientationFromAngles(lines(70f)))
        assertEquals(TextOrientation.QUARTER_TURN_RIGHT, orientationFromAngles(lines(-110f)))
    }

    @Test
    fun `angles near the boundary between two orientations give no hint`() {
        assertEquals(TextOrientation.UPRIGHT, orientationFromAngles(lines(45f)))
        assertEquals(TextOrientation.UPRIGHT, orientationFromAngles(lines(-135f)))
        assertEquals(TextOrientation.UPRIGHT, orientationFromAngles(lines(35f)))
    }

    @Test
    fun `lines without an angle give no hint`() {
        assertEquals(TextOrientation.UPRIGHT, orientationFromAngles(lines(null)))
        assertEquals(TextOrientation.UPRIGHT, orientationFromAngles(emptyList()))
    }

    @Test
    fun `a sideways side panel does not turn a box whose main text is upright`() {
        val mixed = listOf(
            line("Ibuprofeno", 0f, height = 60),
            line("Comprimidos recubiertos", 1f, height = 40),
            line("Industria Argentina", 90f, height = 12),
            line("Lote y vencimiento", -90f, height = 12),
        )
        assertEquals(TextOrientation.UPRIGHT, orientationFromAngles(mixed))
    }

    @Test
    fun `sideways main text wins over small upright print`() {
        val mixed = listOf(
            line("Ibuprofeno", -90f, height = 60),
            line("Comprimidos recubiertos", -88f, height = 40),
            line("Industria Argentina", 0f, height = 12),
        )
        assertEquals(TextOrientation.QUARTER_TURN_RIGHT, orientationFromAngles(mixed))
    }

    @Test
    fun `two directions of similar weight give no hint`() {
        val split = listOf(line("Ibuprofeno", 0f), line("Comprimidos", 180f))
        assertEquals(TextOrientation.UPRIGHT, orientationFromAngles(split))
    }

    @Test
    fun `tiny fragments and doubted lines are ignored`() {
        val noise = listOf(
            line("Ibuprofeno", 180f),
            line("Comprimidos", 180f),
            line("ab", 0f, height = 60),
            line("Xyz abc", 0f, height = 60, confidence = 0.1f),
            line("Tiny text", 0f, height = 3),
        )
        assertEquals(TextOrientation.UPSIDE_DOWN, orientationFromAngles(noise))
    }

    @Test
    fun `too little text gives no hint`() {
        assertEquals(TextOrientation.UPRIGHT, orientationFromAngles(listOf(line("Hola", 180f))))
    }
}
