package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [parseItalianTaxCode] reads an Italian codice fiscale, as on the back of the CIE and the
 * health card. Every code is synthetic, built with a correct check character.
 */
class ItalianTaxCodeTest {

    private val year = 2026

    @Test
    fun `a valid code is read with its birth date and sex`() {
        assertEquals(
            ScannedContent.ItalianTaxCode(code = "RSSMRA80A01H501U", birthDate = Gs1Date(1980, 1, 1), sex = "M"),
            parseItalianTaxCode("RSSMRA80A01H501U", year),
        )
    }

    @Test
    fun `a day above 40 is a woman's - 40 less`() {
        val code = assertNotNull(parseItalianTaxCode("RSSMRA80A41H501Y", year))

        assertEquals("F", code.sex)
        assertEquals(Gs1Date(1980, 1, 1), code.birthDate)
    }

    @Test
    fun `a two-digit year not after this year is this century - otherwise the last one`() {
        assertEquals(Gs1Date(2005, 8, 12), parseItalianTaxCode("BNCLRA05M52Z600I", year)?.birthDate)
        assertEquals(1980, parseItalianTaxCode("RSSMRA80A01H501U", year)?.birthDate?.year)
    }

    @Test
    fun `a code with letters in place of digits - as given to namesakes - is read`() {
        assertEquals(Gs1Date(1980, 1, 1), parseItalianTaxCode("RSSMRA80A01H50MM", year)?.birthDate)
    }

    @Test
    fun `surrounding spaces are ignored`() {
        assertEquals("RSSMRA80A01H501U", parseItalianTaxCode("  RSSMRA80A01H501U ", year)?.code)
    }

    @Test
    fun `a code in any doubt is not read`() {
        assertNull(parseItalianTaxCode("RSSMRA80A01H501A", year), "wrong check character")
        assertNull(parseItalianTaxCode("RSSMRA80B30H501X", year), "30 February")
        assertNull(parseItalianTaxCode("RSSMRA80F01H501U", year), "F is not a month letter")
        assertNull(parseItalianTaxCode("rssmra80a01h501u", year), "lower case")
        assertNull(parseItalianTaxCode("RSSMRA80A01H501", year), "too short")
        assertNull(parseItalianTaxCode("XRSSMRA80A01H501U", year), "too long")
        assertNull(parseItalianTaxCode("ABC123", year), "free text")
    }

    @Test
    fun `a code is recognized by its shape - whether or not it parses`() {
        assertTrue(looksLikeItalianTaxCode("RSSMRA80A01H501A"))
        assertFalse(looksLikeItalianTaxCode("B02537460881221"))
    }

    @Test
    fun `a tax code never prints its value`() {
        assertEquals("ItalianTaxCode(redacted)", parseItalianTaxCode("RSSMRA80A01H501U", year).toString())
    }
}
