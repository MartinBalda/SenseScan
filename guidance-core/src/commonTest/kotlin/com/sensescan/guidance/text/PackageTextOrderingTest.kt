package com.sensescan.guidance.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PackageTextOrderingTest {

    private fun line(text: String, height: Int = 20, top: Int = 0, left: Int = 0, confidence: Float? = null) =
        RecognizedLine(text = text, height = height, top = top, left = left, confidence = confidence)

    private fun texts(lines: List<RecognizedLine>) = lines.map { it.text }

    @Test
    fun `the tallest line comes first`() {
        val ordered = orderPackageLines(listOf(line("small", 10), line("BIG", 50), line("medium", 30)))

        assertEquals(listOf("BIG", "medium", "small"), texts(ordered))
    }

    @Test
    fun `equal heights go top to bottom`() {
        val ordered = orderPackageLines(listOf(line("low", 20, top = 200), line("high", 20, top = 10)))

        assertEquals(listOf("high", "low"), texts(ordered))
    }

    @Test
    fun `equal heights on the same row go left to right`() {
        val ordered = orderPackageLines(listOf(line("right", 20, top = 10, left = 300), line("left", 20, top = 10, left = 5)))

        assertEquals(listOf("left", "right"), texts(ordered))
    }

    @Test
    fun `empty and whitespace-only lines are dropped`() {
        val ordered = orderPackageLines(listOf(line(""), line("   "), line("\t\n"), line("Leche")))

        assertEquals(listOf("Leche"), texts(ordered))
    }

    @Test
    fun `lines that are only punctuation are dropped`() {
        val ordered = orderPackageLines(listOf(line("---"), line("..."), line("* * *"), line("|"), line("Arroz")))

        assertEquals(listOf("Arroz"), texts(ordered))
    }

    @Test
    fun `a line with a digit or a letter is kept even with punctuation around it`() {
        val ordered = orderPackageLines(listOf(line("(500 g)"), line("-A-")))

        assertEquals(setOf("(500 g)", "-A-"), texts(ordered).toSet())
    }

    @Test
    fun `accented letters count as letters`() {
        assertEquals(listOf("Ñandú"), texts(orderPackageLines(listOf(line("Ñandú")))))
    }

    @Test
    fun `text is trimmed and inner whitespace collapsed`() {
        val ordered = orderPackageLines(listOf(line("  Dulce   de \n leche  ")))

        assertEquals(listOf("Dulce de leche"), texts(ordered))
    }

    @Test
    fun `exact duplicates merge and keep the largest occurrence`() {
        val ordered = orderPackageLines(listOf(line("Yerba", 10, top = 5), line("Yerba", 40, top = 90), line("Mate", 20)))

        assertEquals(listOf("Yerba", "Mate"), texts(ordered))
        assertEquals(40, ordered.first().height)
    }

    @Test
    fun `duplicates that differ in case are not merged`() {
        val ordered = orderPackageLines(listOf(line("Sal", 10), line("SAL", 12)))

        assertEquals(2, ordered.size)
    }

    @Test
    fun `no more than thirty lines are returned and they are the biggest`() {
        val lines = (1..45).map { line("line $it", height = it) }

        val ordered = orderPackageLines(lines)

        assertEquals(30, ordered.size)
        assertEquals("line 45", ordered.first().text)
        assertEquals("line 16", ordered.last().text)
    }

    @Test
    fun `the cap can be changed`() {
        val ordered = orderPackageLines((1..10).map { line("l$it", it) }, maxLines = 3)

        assertEquals(3, ordered.size)
    }

    @Test
    fun `nothing in gives nothing out`() {
        assertTrue(orderPackageLines(emptyList()).isEmpty())
    }

    @Test
    fun `confidence is carried through`() {
        val ordered = orderPackageLines(listOf(line("Te", confidence = 0.8f)))

        assertEquals(0.8f, ordered.single().confidence)
    }
}
