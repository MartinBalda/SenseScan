package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [parseEpcPayment] reads the EPC "Quick Response Code" for a SEPA credit transfer (EPC069-12).
 * The IBANs are well-known published test numbers; names and texts are synthetic.
 */
class EpcPaymentTest {

    private fun payload(
        version: String = "002",
        bic: String = "COBADEFFXXX",
        name: String = "Red Cross Sample",
        iban: String = "DE89370400440532013000",
        amount: String = "EUR12.34",
        purpose: String = "",
        structured: String = "",
        text: String = "Invoice 42",
        extra: List<String> = emptyList(),
        separator: String = "\n",
        charset: String = "1",
    ): String = (listOf("BCD", version, charset, "SCT", bic, name, iban, amount, purpose, structured, text) + extra).joinToString(separator)

    @Test
    fun `a full payload is read`() {
        val payment = assertNotNull(parseEpcPayment(payload()))

        assertEquals("Red Cross Sample", payment.beneficiary)
        assertEquals("DE89370400440532013000", payment.iban)
        assertEquals("12.34", payment.amount)
        assertEquals("EUR", payment.currency)
        assertEquals("Invoice 42", payment.remittance)
    }

    @Test
    fun `the amount and the remittance are optional - trailing lines may be absent`() {
        val minimal = "BCD\n002\n1\nSCT\n\nRed Cross Sample\nBE68539007547034"

        val payment = assertNotNull(parseEpcPayment(minimal))

        assertNull(payment.amount)
        assertNull(payment.remittance)
        assertEquals("BE68539007547034", payment.iban)
    }

    @Test
    fun `CRLF separators - spaces in the IBAN and a structured reference are accepted`() {
        val payment = assertNotNull(
            parseEpcPayment(payload(iban = "DE89 3704 0044 0532 0130 00", structured = "RF18539007547034", text = "", separator = "\r\n")),
        )

        assertEquals("DE89370400440532013000", payment.iban)
        assertEquals("RF18539007547034", payment.remittance)
    }

    @Test
    fun `version 001 needs a BIC and version 002 does not`() {
        assertNotNull(parseEpcPayment(payload(version = "001")))
        assertNull(parseEpcPayment(payload(version = "001", bic = "")))
        assertNotNull(parseEpcPayment(payload(version = "002", bic = "")))
    }

    @Test
    fun `a malformed payload is rejected and never throws`() {
        val malformed = listOf(
            "",
            "BCD",
            "BCD\n002\n1\nSCT",
            payload().replaceFirst("BCD", "BCX"),
            payload(version = "003"),
            payload(version = "2"),
            payload().replaceFirst("SCT", "INST"),
            payload(name = ""),
            payload(name = "N".repeat(71)),
            payload(iban = "DE89370400440532013001"),
            payload(iban = "DE8937040044053201300"),
            payload(iban = "1234"),
            payload(amount = "EUR0.00"),
            payload(amount = "USD12.34"),
            payload(amount = "EUR12,34"),
            payload(amount = "EUR1.234"),
            payload(amount = "EUR-5.00"),
            payload(amount = "12.34"),
            payload(bic = "COBA"),
            payload(structured = "RF18539007547034", text = "Invoice 42"),
            payload(text = "T".repeat(141)),
            payload(extra = listOf("info", "one too many")),
            payload(purpose = "TOOLONG"),
        )

        malformed.forEach { assertNull(parseEpcPayment(it), it) }
    }

    @Test
    fun `a trailing LF or CRLF after the last line is ignored`() {
        listOf("\n", "\r\n", "\n\n").forEach { ending ->
            val withEnding = payload() + ending
            assertEquals("Invoice 42", assertNotNull(parseEpcPayment(withEnding), withEnding).remittance)
        }
        val minimal = "BCD\r\n002\r\n1\r\nSCT\r\n\r\nRed Cross Sample\r\nBE68539007547034\r\n"
        assertNotNull(parseEpcPayment(minimal))
    }

    @Test
    fun `control characters in the name - the remittance or the additional information are rejected`() {
        val tab = "\t"
        listOf(
            payload(name = "Red${tab}Cross"),
            payload(name = "Red\u0007Cross"),
            payload(text = "Invoice${tab}42"),
            payload(text = "Invoice\u0000 42"),
            payload(structured = "RF18\u001B539007547034", text = ""),
            payload(extra = listOf("note\u0008")),
            payload(extra = listOf("note\u007F")),
        ).forEach { assertNull(parseEpcPayment(it), it) }
    }

    @Test
    fun `a whitespace-only remittance is no remittance - but the payment is still read`() {
        listOf("   ", " ").forEach { blank ->
            val payment = assertNotNull(parseEpcPayment(payload(text = blank)), blank)
            assertNull(payment.remittance)
        }
        assertNull(assertNotNull(parseEpcPayment(payload(structured = "  ", text = ""))).remittance)
    }

    @Test
    fun `text is read by the declared character set - UTF-8 first`() {
        // 1 = UTF-8: text the scanner already decoded properly is kept, and UTF-8 bytes the
        // scanner decoded as ISO-8859-1 (mojibake) are repaired.
        assertEquals("Müller €", assertNotNull(parseEpcPayment(payload(charset = "1", name = "Müller €"))).beneficiary)
        assertEquals("Müller", assertNotNull(parseEpcPayment(payload(charset = "1", name = "MÃ¼ller"))).beneficiary)
        assertEquals("Café", assertNotNull(parseEpcPayment(payload(charset = "1", text = "CafÃ©"))).remittance)
        // 2 = ISO-8859-1 is what the scanner already gives for those bytes.
        assertEquals("Müller", assertNotNull(parseEpcPayment(payload(charset = "2", name = "Müller"))).beneficiary)
        // 3 = ISO-8859-2: the bytes 0xA3 and 0xBC arrive as U+00A3 and U+00BC and mean "L-stroke" and "z-acute".
        assertEquals("Łódź", assertNotNull(parseEpcPayment(payload(charset = "3", name = "£ód¼"))).beneficiary)
        // 8 = ISO-8859-15: the byte 0xA4 is the euro sign.
        assertEquals("€ 5", assertNotNull(parseEpcPayment(payload(charset = "8", text = "¤ 5"))).remittance)
    }

    @Test
    fun `a character set whose mapping is not implemented rejects non-ASCII text but not ASCII`() {
        // 7 = ISO-8859-10 is not in every runtime and is not hand-mapped: reject rather than guess.
        assertNotNull(parseEpcPayment(payload(charset = "7")))
        assertNull(parseEpcPayment(payload(charset = "7", name = "Müller")))
        assertNull(parseEpcPayment(payload(charset = "7", text = "é")))
    }

    @Test
    fun `a replacement character from a lossy scanner decoding is rejected`() {
        assertNull(parseEpcPayment(payload(charset = "1", name = "M�ller")))
        assertNull(parseEpcPayment(payload(charset = "2", text = "Caf�")))
    }

    @Test
    fun `an ordinary text is not a payment request`() {
        assertNull(parseEpcPayment("hello"))
        assertNull(parseEpcPayment("BCD is not a payment"))
    }

    @Test
    fun `the IBAN check accepts valid numbers and rejects the rest`() {
        assertTrue(isValidIban("DE89370400440532013000"))
        assertTrue(isValidIban("GB82WEST12345698765432"))
        assertTrue(isValidIban("CH9300762011623852957"))
        assertFalse(isValidIban("DE89370400440532013001"))
        assertFalse(isValidIban("DE89"))
        assertFalse(isValidIban("de89370400440532013000"))
        assertFalse(isValidIban("DE89 3704"))
    }
}
