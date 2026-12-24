package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [parseChileTaxStamp] reads the SII electronic stamp (Timbre Electronico, the PDF417 on a boleta
 * or factura): the TED XML, of which only the DD fields are read and the signature is not
 * checked. The field meanings are from memory, not from an official document. Every value is
 * synthetic; the RUTs have valid check digits.
 */
class ChileTaxStampTest {

    private fun ted(
        issuer: String = "97975000-5",
        type: String = "39",
        folio: String = "27",
        date: String = "2024-09-08",
        receiver: String = "8414240-9",
        amount: String = "502946",
        item: String = "Cajon AFECTO",
        extraInDd: String = "<RSR>JORGE GONZALEZ LTDA</RSR>",
    ): String =
        "<TED version=\"1.0\"><DD><RE>$issuer</RE><TD>$type</TD><F>$folio</F><FE>$date</FE><RR>$receiver</RR>$extraInDd" +
            "<MNT>$amount</MNT><IT1>$item</IT1><CAF version=\"1.0\"><DA><RE>$issuer</RE></DA></CAF><TSTED>2024-09-08T12:28:31</TSTED></DD>" +
            "<FRMT algoritmo=\"SHA1withRSA\">abc=</FRMT></TED>"

    @Test
    fun `a stamp is read from its DD fields`() {
        val stamp = assertNotNull(parseChileTaxStamp(ted()))

        assertEquals("97975000-5", stamp.issuerRut)
        assertEquals("39", stamp.documentType)
        assertEquals("27", stamp.folio)
        assertEquals(Gs1Date(2024, 9, 8), stamp.date)
        assertEquals("502946", stamp.amount)
        assertEquals("Cajon AFECTO", stamp.firstItem)
    }

    @Test
    fun `the receiver is never kept`() {
        val stamp = assertNotNull(parseChileTaxStamp(ted()))

        assertFalse(stamp.toString().contains("8414240") || stamp.toString().contains("GONZALEZ"), stamp.toString())
    }

    @Test
    fun `an XML declaration - whitespace - a K check digit and escaped item text are accepted`() {
        val withDeclaration = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?>\n  " + ted(item = "Pan &amp; Cafe")

        val stamp = assertNotNull(parseChileTaxStamp(withDeclaration))

        assertEquals("Pan & Cafe", stamp.firstItem)
    }

    @Test
    fun `the item is optional`() {
        val without = ted().replace("<IT1>Cajon AFECTO</IT1>", "")

        assertNull(assertNotNull(parseChileTaxStamp(without)).firstItem)
    }

    @Test
    fun `a malformed stamp is rejected and never throws`() {
        val malformed = listOf(
            "",
            "<TED",
            "hello",
            "<TED version=\"1.0\"></TED>",
            ted().replace("<DD>", "").replace("</DD>", ""),
            ted(issuer = "97975000-6"),
            ted(issuer = "97975000"),
            ted(issuer = "9797500000-5"),
            ted(type = "abc"),
            ted(type = ""),
            ted(folio = "0x1"),
            ted(folio = ""),
            ted(date = "08-09-2024"),
            ted(date = "2024-02-30"),
            ted(amount = "12.50"),
            ted(amount = "-5"),
            ted(amount = ""),
            ted().replace("<MNT>502946</MNT>", ""),
            ted().replace("<RE>97975000-5</RE><TD>", "<RE>97975000-5</RE><RE>97975000-5</RE><TD>"),
            ted(item = "Pan &unknown; Cafe"),
            ted(item = "<![CDATA[x]]>"),
            "<!DOCTYPE x [<!ENTITY a \"b\">]>" + ted(),
            ted().dropLast(8),
            ted() + ted(),
            ted(item = "I".repeat(5000)),
        )

        malformed.forEach { assertNull(parseChileTaxStamp(it), it.take(80)) }
    }

    @Test
    fun `the RUT check follows modulo 11`() {
        assertTrue(isValidRut("97975000-5"))
        assertTrue(isValidRut("8414240-9"))
        assertTrue(isValidRut("12345678-5"))
        assertTrue(isValidRut("76123456-0"))
        assertFalse(isValidRut("12345678-4"))
        assertFalse(isValidRut("12345678"))
        assertFalse(isValidRut("-5"))
        assertFalse(isValidRut("12.345.678-5"))
    }

    @Test
    fun `a payload with the stamp tag is recognised even when it does not parse`() {
        assertTrue(looksLikeChileTaxStamp(ted()))
        assertTrue(looksLikeChileTaxStamp("  <TED version=\"1.0\"><DD>"))
        assertFalse(looksLikeChileTaxStamp("<html>"))
        assertFalse(looksLikeChileTaxStamp("hello <TED>"))
    }
}
