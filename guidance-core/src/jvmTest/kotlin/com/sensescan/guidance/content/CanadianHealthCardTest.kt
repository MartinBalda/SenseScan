package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [parseCanadianHealthCard] reads the PDF417 on the back of an Ontario or Quebec health card.
 * Every value is synthetic; no real person is used.
 */
class CanadianHealthCardTest {

    /** The fixed-width Ontario block, then a few binary bytes as the real card carries. */
    private fun ontario(
        header: String = "@ON HC01.1",
        cardNumber: String = "AB1234567",
        healthNumber: String = "1234567897",
        name: String = "ANA PEREZ",
        birth: String = "19900102",
        issue: String = "20200304",
        expiry: String = "20250102",
        version: String = "XY",
    ): String = header + "0" + cardNumber + healthNumber + name.padEnd(28, '\u0000') +
        birth + "1" + issue + expiry + "01" + version + "\u0000\u0000ÿ©\u0012"

    private fun quebec(vararg lines: String = QUEBEC_LINES): String = "\n" + lines.joinToString("\n")

    @Test
    fun `an Ontario card is read with its name, numbers and dates`() {
        val card = assertNotNull(parseCanadianHealthCard(ontario()))

        assertEquals(
            ScannedContent.HealthCard(
                issuer = ScannedContent.HealthCardIssuer.ONTARIO,
                name = "ANA PEREZ",
                healthNumber = "1234-567-897-XY",
                cardNumber = "AB1234567",
                birthDate = Gs1Date(1990, 1, 2),
                issueDate = Gs1Date(2020, 3, 4),
                expiryDate = Gs1Date(2025, 1, 2),
            ),
            card,
        )
    }

    @Test
    fun `an Ontario card is read from the raw bytes ML Kit returns`() {
        val bytes = ontario().toByteArray(Charsets.ISO_8859_1)

        val text = assertNotNull(ontarioHealthCardTextOf(bytes))

        assertEquals("ANA PEREZ", parseCanadianHealthCard(text)?.name)
        assertFalse(text.contains('ÿ'), "the binary tail is not kept")
    }

    @Test
    fun `bytes that are not an Ontario card are not turned into text`() {
        assertNull(ontarioHealthCardTextOf("@ON HC01".toByteArray(Charsets.ISO_8859_1)))
        assertNull(ontarioHealthCardTextOf(ontario(header = "@QC HC01.1").toByteArray(Charsets.ISO_8859_1)))
        assertNull(ontarioHealthCardTextOf(byteArrayOf(0, 1, 2)))
    }

    @Test
    fun `Ontario bytes that do not parse are not turned into text, so nothing of them is ever spoken`() {
        assertNull(ontarioHealthCardTextOf(ontario(healthNumber = "12345678A7").toByteArray(Charsets.ISO_8859_1)), "bad number")
        assertNull(ontarioHealthCardTextOf(ontario(name = "").toByteArray(Charsets.ISO_8859_1)), "no name")
        assertNull(ontarioHealthCardTextOf(ontario(header = "@ON HC01.2").toByteArray(Charsets.ISO_8859_1)), "another layout")
    }

    @Test
    fun `only the observed Ontario layout is read, never another version with the same offsets`() {
        assertNull(parseCanadianHealthCard(ontario(header = "@ON HC01.2")))
        assertNull(parseCanadianHealthCard(ontario(header = "@ON HC02.1")))
    }

    @Test
    fun `an Ontario payload in any doubt is not read`() {
        assertNull(parseCanadianHealthCard(ontario(header = "@ON XX01.1")), "header")
        assertNull(parseCanadianHealthCard(ontario(healthNumber = "12345678A7")), "health number")
        assertNull(parseCanadianHealthCard(ontario(cardNumber = "AB12345X7")), "card number")
        assertNull(parseCanadianHealthCard(ontario(version = "1Y")), "version code")
        assertNull(parseCanadianHealthCard(ontario(name = "")), "name")
        assertNull(parseCanadianHealthCard(ontario().take(60)), "too short")
    }

    @Test
    fun `an Ontario date that is not real is left out, never repaired`() {
        val card = assertNotNull(parseCanadianHealthCard(ontario(birth = "19901302", expiry = "2025AB02")))

        assertNull(card.birthDate)
        assertNull(card.expiryDate)
        assertEquals(Gs1Date(2020, 3, 4), card.issueDate)
    }

    @Test
    fun `a Quebec card is read with its name, number, sex and dates`() {
        val card = assertNotNull(parseCanadianHealthCard(quebec()))

        assertEquals(
            ScannedContent.HealthCard(
                issuer = ScannedContent.HealthCardIssuer.QUEBEC,
                name = "ANA PEREZ",
                healthNumber = "PERA 9001 0212",
                sex = "F",
                birthDate = Gs1Date(1990, 1, 2),
                expiryDate = Gs1Date(2027, 10, 31),
            ),
            card,
        )
    }

    @Test
    fun `a Quebec payload in any doubt is not read`() {
        assertNull(parseCanadianHealthCard(quebec(*QUEBEC_LINES.filterNot { it.startsWith("CNAM") }.toTypedArray())), "no number")
        assertNull(parseCanadianHealthCard(quebec("CNAMPER90010212", "CPRNANA", "CNOMPEREZ")), "number shape")
        assertNull(parseCanadianHealthCard(quebec("CNAMPERA90010212", "CEXP2027-10")), "no name")
        assertNull(parseCanadianHealthCard("CNAMPERA90010212 is my number"), "free text")
    }

    @Test
    fun `a Quebec date that is not real is left out`() {
        val card = assertNotNull(parseCanadianHealthCard(quebec("CNAMPERA90010212", "CPRNANA", "CDTN1990-02-30", "CEXP2027-13")))

        assertNull(card.birthDate)
        assertNull(card.expiryDate)
    }

    @Test
    fun `either card is recognized by its start, whether or not it parses`() {
        assertTrue(looksLikeCanadianHealthCard(ontario(name = "")))
        assertTrue(looksLikeCanadianHealthCard("\nCNAMXXXX"))
        assertFalse(looksLikeCanadianHealthCard("hello"))
        assertFalse(looksLikeCanadianHealthCard("The CNAM tag"))
    }

    @Test
    fun `a health card never prints its data`() {
        val card = assertNotNull(parseCanadianHealthCard(quebec()))

        assertEquals("HealthCard(redacted)", card.toString())
    }

    private companion object {
        val QUEBEC_LINES = arrayOf(
            "CNAMPERA90010212", "CPRNANA", "CNOMPEREZ", "CEPO", "CSEQ01",
            "CEXP2027-10", "CDTN1990-01-02", "CSEXF", "ZQBR12345678-01",
        )
    }
}
