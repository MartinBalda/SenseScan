package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * [parseArgentineDni] reads only the current front-of-card layout, strictly. Every value
 * here is synthetic: no real person's data is used anywhere in this file.
 */
class ArgentineDniTest {

    private val eightFields = "00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@01/02/1990@03/04/2020"
    private val nineFields = "$eightFields@123"

    private fun withField(index: Int, value: String, fields: String = nineFields): String =
        fields.split('@').toMutableList().also { it[index] = value }.joinToString("@")

    @Test
    fun `an eight field value is read as a DNI with every field and no CUIL fragment`() {
        val dni = assertNotNull(parseArgentineDni(eightFields))

        assertEquals("00000000001", dni.procedureNumber)
        assertEquals("PEREZ GOMEZ", dni.surnames)
        assertEquals("ANA LUCIA", dni.givenNames)
        assertEquals("F", dni.sex)
        assertEquals("10000001", dni.documentNumber)
        assertEquals("A", dni.copyLetter)
        assertEquals(Gs1Date(1990, 2, 1), dni.birthDate)
        assertEquals(Gs1Date(2020, 4, 3), dni.issueDate)
        assertNull(dni.cuilFragment)
    }

    @Test
    fun `a nine field value keeps the CUIL fragment`() {
        val dni = assertNotNull(parseArgentineDni(nineFields))

        assertEquals("123", dni.cuilFragment)
        assertEquals("10000001", dni.documentNumber)
    }

    @Test
    fun `sex X - a seven digit document number and a two letter copy are accepted`() {
        val value = withField(3, "X").let { withField(4, "1000001", it) }.let { withField(5, "AB", it) }

        val dni = assertNotNull(parseArgentineDni(value))

        assertEquals("X", dni.sex)
        assertEquals("1000001", dni.documentNumber)
        assertEquals("AB", dni.copyLetter)
    }

    @Test
    fun `names are kept exactly as read - odd spellings included`() {
        val dni = assertNotNull(parseArgentineDni(withField(1, "MUXXOZ")))

        assertEquals("MUXXOZ", dni.surnames)
    }

    @Test
    fun `toString never exposes a field`() {
        val text = assertNotNull(parseArgentineDni(nineFields)).toString()

        listOf("PEREZ", "ANA", "10000001", "00000000001", "1990", "123").forEach { secret ->
            assertFalse(text.contains(secret), "toString leaked $secret")
        }
    }

    @Test
    fun `the year bounds are inclusive and follow the given current year`() {
        val edge = withField(6, "01/01/1900").let { withField(7, "01/01/1990", it) }
        assertNotNull(parseArgentineDni(edge, currentYear = 2026))
        assertNotNull(parseArgentineDni(withField(7, "31/12/2027"), currentYear = 2026))
        assertNull(parseArgentineDni(withField(7, "01/01/2028"), currentYear = 2026))
    }

    @Test
    fun `near misses are not a DNI`() {
        val nearMisses = mapOf(
            "Julian-only leap day 29/02/1500" to withField(6, "29/02/1500"),
            "year 0000" to withField(6, "01/01/0000"),
            "birth before 1900" to withField(6, "01/01/1899"),
            "issue before 1990" to withField(7, "01/01/1989"),
            "far future issue year" to withField(7, "01/01/2999"),
            "seven fields" to eightFields.substringBeforeLast('@'),
            "ten fields" to "$nineFields@123",
            "leading at sign" to "@$eightFields",
            "letters in the document number" to withField(4, "1000000A"),
            "six digit document number" to withField(4, "100000"),
            "nine digit document number" to withField(4, "100000012"),
            "short procedure number" to withField(0, "00000001"),
            "long procedure number" to withField(0, "0000000000001"),
            "letters in the procedure number" to withField(0, "0000000000A"),
            "bad sex" to withField(3, "Z"),
            "lowercase sex" to withField(3, "f"),
            "empty sex" to withField(3, ""),
            "impossible date 31/02" to withField(6, "31/02/1990"),
            "impossible month" to withField(7, "03/13/2020"),
            "date without slashes" to withField(6, "01021990"),
            "two digit year" to withField(6, "01/02/90"),
            "birth after issue" to withField(6, "04/04/2020"),
            "birth equal to issue" to withField(6, "03/04/2020"),
            "empty surnames" to withField(1, ""),
            "blank given names" to withField(2, "  "),
            "empty copy" to withField(5, ""),
            "three letter copy" to withField(5, "ABC"),
            "lowercase copy" to withField(5, "a"),
            "digit copy" to withField(5, "1"),
            "empty ninth field" to withField(8, ""),
            "two digit ninth field" to withField(8, "12"),
            "four digit ninth field" to withField(8, "1234"),
            "letters in the ninth field" to withField(8, "12A"),
            "old seventeen field layout" to "@${List(16) { "x" }.joinToString("@")}",
            "empty text" to "",
            "plain text" to "hello world",
        )

        nearMisses.forEach { (name, value) ->
            assertNull(parseArgentineDni(value), "$name must stay plain text")
        }
    }
}
