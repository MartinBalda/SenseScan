package com.sensescan.guidance.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PackageTextOrientationTest {

    private fun line(text: String, confidence: Float? = null) =
        RecognizedLine(text = text, height = 20, top = 0, left = 0, confidence = confidence)

    private val readable = listOf(line("DOVE"), line("Jabon de tocador"), line("Hidratante suave"))
    private val garbage = listOf(line("ll I1"), line("Il lI"), line("t- 1"))

    // -- score ------------------------------------------------------------------------------

    @Test
    fun `plausible words count their letters`() {
        // DOVE 4, Jabon 5, tocador 7 ("de" is too short), Hidratante 10, suave 5.
        assertEquals(31, textScore(readable))
    }

    @Test
    fun `no lines score nothing`() {
        assertEquals(0, textScore(emptyList()))
    }

    @Test
    fun `fragments with no vowel or fewer than three letters are noise`() {
        assertEquals(0, textScore(garbage))
        assertEquals(0, textScore(listOf(line("100 g"), line("12/05"), line("ml"))))
    }

    @Test
    fun `accented letters and vowels in Spanish words count`() {
        assertEquals("Información".length, textScore(listOf(line("Información"))))
    }

    @Test
    fun `a line the recognizer doubts is ignored`() {
        assertEquals(0, textScore(listOf(line("Jabon de tocador", confidence = 0.1f))))
        assertEquals("Jabon".length + "tocador".length, textScore(listOf(line("Jabon de tocador", confidence = 0.9f))))
    }

    @Test
    fun `a line with no confidence still counts`() {
        assertTrue(textScore(listOf(line("Jabon", confidence = null))) > 0)
    }

    // -- when the upright reading is enough -------------------------------------------------

    @Test
    fun `a good upright reading needs no rotated attempt`() {
        assertTrue(uprightReadsWell(readable))
    }

    @Test
    fun `nothing or noise upright asks for rotated attempts`() {
        assertFalse(uprightReadsWell(emptyList()))
        assertFalse(uprightReadsWell(garbage))
    }

    @Test
    fun `a single short word is not enough`() {
        assertFalse(uprightReadsWell(listOf(line("DOVE"))))
    }

    // -- direction --------------------------------------------------------------------------

    @Test
    fun `the rotation that reads gives the turn of the product`() {
        // Rotating the picture clockwise by the angle that reads is the same turn the product needs, seen from the front.
        assertEquals(TextOrientation.UPRIGHT, TextOrientation.fromRotation(0))
        assertEquals(TextOrientation.QUARTER_TURN_RIGHT, TextOrientation.fromRotation(90))
        assertEquals(TextOrientation.UPSIDE_DOWN, TextOrientation.fromRotation(180))
        assertEquals(TextOrientation.QUARTER_TURN_LEFT, TextOrientation.fromRotation(270))
    }

    @Test
    fun `degrees are normalized`() {
        assertEquals(TextOrientation.QUARTER_TURN_LEFT, TextOrientation.fromRotation(-90))
        assertEquals(TextOrientation.UPRIGHT, TextOrientation.fromRotation(360))
    }

    @Test
    fun `degrees that are not a quarter turn have no orientation`() {
        assertEquals(null, TextOrientation.fromRotation(45))
    }

    @Test
    fun `each orientation carries the rotation to read it`() {
        assertEquals(listOf(0, 90, 180, 270), TextOrientation.entries.map { it.rotationDegrees })
    }

    // -- choice -----------------------------------------------------------------------------

    @Test
    fun `a clearly better rotation wins and gives its lines`() {
        val rotated = listOf(line("Ibuprofeno"), line("Comprimidos recubiertos"))

        val reading = chooseOrientation(
            upright = garbage,
            rotated = mapOf(
                TextOrientation.QUARTER_TURN_RIGHT to garbage,
                TextOrientation.UPSIDE_DOWN to rotated,
                TextOrientation.QUARTER_TURN_LEFT to emptyList(),
            ),
        )

        assertEquals(TextOrientation.UPSIDE_DOWN, reading.orientation)
        assertEquals(rotated, reading.lines)
    }

    @Test
    fun `a good upright reading stays upright even if a rotation reads some words`() {
        val reading = chooseOrientation(
            upright = readable,
            rotated = mapOf(TextOrientation.UPSIDE_DOWN to listOf(line("Ibuprofeno"), line("Comprimidos"))),
        )

        assertEquals(TextOrientation.UPRIGHT, reading.orientation)
        assertEquals(readable, reading.lines)
    }

    @Test
    fun `a tie keeps the upright reading`() {
        val same = listOf(line("Ibuprofeno"), line("Comprimidos"))

        val reading = chooseOrientation(upright = same, rotated = mapOf(TextOrientation.UPSIDE_DOWN to same))

        assertEquals(TextOrientation.UPRIGHT, reading.orientation)
    }

    @Test
    fun `two rotations that read alike are not a clear winner`() {
        val one = listOf(line("Ibuprofeno"), line("Comprimidos"))

        val reading = chooseOrientation(
            upright = emptyList(),
            rotated = mapOf(TextOrientation.QUARTER_TURN_RIGHT to one, TextOrientation.QUARTER_TURN_LEFT to one),
        )

        assertEquals(TextOrientation.UPRIGHT, reading.orientation)
        assertTrue(reading.lines.isEmpty())
    }

    @Test
    fun `a rotation that reads only a little is noise and does not win`() {
        val reading = chooseOrientation(
            upright = emptyList(),
            rotated = mapOf(TextOrientation.UPSIDE_DOWN to listOf(line("Hola"))),
        )

        assertEquals(TextOrientation.UPRIGHT, reading.orientation)
        assertTrue(reading.lines.isEmpty())
    }

    @Test
    fun `an upright reading of noise is kept when no rotation wins`() {
        val reading = chooseOrientation(upright = garbage, rotated = mapOf(TextOrientation.UPSIDE_DOWN to garbage))

        assertEquals(TextOrientation.UPRIGHT, reading.orientation)
        assertEquals(garbage, reading.lines)
    }

    @Test
    fun `everything empty gives nothing`() {
        val reading = chooseOrientation(
            upright = emptyList(),
            rotated = TextOrientation.entries.filter { it != TextOrientation.UPRIGHT }.associateWith { emptyList<RecognizedLine>() },
        )

        assertEquals(TextOrientation.UPRIGHT, reading.orientation)
        assertTrue(reading.lines.isEmpty())
    }

    @Test
    fun `no rotated attempts keeps the upright reading`() {
        val reading = chooseOrientation(upright = readable, rotated = emptyMap())

        assertEquals(TextOrientation.UPRIGHT, reading.orientation)
        assertEquals(readable, reading.lines)
    }

    @Test
    fun `an UPRIGHT entry in the rotated map is ignored`() {
        val reading = chooseOrientation(upright = emptyList(), rotated = mapOf(TextOrientation.UPRIGHT to readable))

        assertTrue(reading.lines.isEmpty())
    }

    // -- when to try rotations on the live camera -------------------------------------------

    @Test
    fun `the first poor frame tries every rotation`() {
        val policy = RotationAttemptPolicy(intervalMillis = 1500)

        assertEquals(
            listOf(TextOrientation.QUARTER_TURN_RIGHT, TextOrientation.UPSIDE_DOWN, TextOrientation.QUARTER_TURN_LEFT),
            policy.rotationsToTry(nowMillis = 10_000),
        )
    }

    @Test
    fun `a full cycle is not repeated within the interval`() {
        val policy = RotationAttemptPolicy(intervalMillis = 1500)
        policy.rotationsToTry(10_000)
        policy.record(TextOrientation.UPRIGHT)

        assertTrue(policy.rotationsToTry(10_000 + 1499).isEmpty())
        assertEquals(3, policy.rotationsToTry(10_000 + 1500).size)
    }

    @Test
    fun `after a rotation won only that rotation is tried on the next frames`() {
        val policy = RotationAttemptPolicy(intervalMillis = 1500)
        policy.rotationsToTry(10_000)
        policy.record(TextOrientation.UPSIDE_DOWN)

        assertEquals(listOf(TextOrientation.UPSIDE_DOWN), policy.rotationsToTry(10_200))
        assertEquals(listOf(TextOrientation.UPSIDE_DOWN), policy.rotationsToTry(10_400))
    }

    @Test
    fun `when the remembered rotation stops winning the single attempts end`() {
        val policy = RotationAttemptPolicy(intervalMillis = 1500)
        policy.rotationsToTry(10_000)
        policy.record(TextOrientation.UPSIDE_DOWN)
        policy.record(TextOrientation.UPRIGHT)

        assertTrue(policy.rotationsToTry(10_200).isEmpty())
    }

    @Test
    fun `reset forgets the remembered rotation and the interval`() {
        val policy = RotationAttemptPolicy(intervalMillis = 1500)
        policy.rotationsToTry(10_000)
        policy.record(TextOrientation.UPSIDE_DOWN)
        policy.reset()

        assertEquals(3, policy.rotationsToTry(10_100).size)
    }
}
