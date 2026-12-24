package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [parseSwissQrBill] reads the payload of a Swiss QR-bill (Swiss Payment Standards,
 * Implementation Guidelines QR-bill). The sample follows the published example of the guidelines
 * (QR-IBAN CH44 3199 9123 0008 8901 2, reference 21 00000 00003 13947 14300 09017); the second
 * IBAN and the SCOR reference are well-known valid test numbers.
 */
class SwissQrBillTest {

    private fun lines(
        iban: String = "CH4431999123000889012",
        name: String = "Robert Schneider AG",
        amount: String = "1949.75",
        currency: String = "CHF",
        refType: String = "QRR",
        reference: String = "210000000003139471430009017",
        info: String = "Instruction of 03.04.2019",
        ultimateCreditor: List<String> = List(7) { "" },
        trailer: String = "EPD",
        version: String = "0200",
        creditorType: String = "S",
        country: String = "CH",
        extra: List<String> = listOf("//S1/10/10201409/11/190512"),
    ): List<String> = listOf("SPC", version, "1", iban, creditorType, name, "Rue du Lac", "1268", "2501", "Biel", country) +
        ultimateCreditor +
        listOf(amount, currency, "S", "Pia-Maria Rutschmann-Schnyder", "Grosse Marktgasse", "28", "9400", "Rorschach", "CH") +
        listOf(refType, reference, info, trailer) + extra

    private fun payload(l: List<String> = lines(), separator: String = "\r\n") = l.joinToString(separator)

    @Test
    fun `the published example is read`() {
        val bill = assertNotNull(parseSwissQrBill(payload()))

        assertEquals("Robert Schneider AG", bill.creditorName)
        assertEquals("CH4431999123000889012", bill.iban)
        assertEquals("1949.75", bill.amount)
        assertEquals("CHF", bill.currency)
        assertEquals("210000000003139471430009017", bill.reference)
        assertEquals("Instruction of 03.04.2019", bill.additionalInfo)
    }

    @Test
    fun `LF separators and the optional trailing lines are accepted`() {
        assertNotNull(parseSwissQrBill(payload(separator = "\n")))
        assertNotNull(parseSwissQrBill(payload(lines(extra = emptyList()))))
    }

    @Test
    fun `the amount is optional and a euro bill with a creditor reference is read`() {
        val bill = assertNotNull(
            parseSwissQrBill(
                payload(lines(iban = "CH9300762011623852957", amount = "", currency = "EUR", refType = "SCOR", reference = "RF18539007547034")),
            ),
        )

        assertNull(bill.amount)
        assertEquals("EUR", bill.currency)
        assertEquals("RF18539007547034", bill.reference)
    }

    @Test
    fun `a bill with no reference is read when it uses a normal IBAN`() {
        val bill = assertNotNull(parseSwissQrBill(payload(lines(iban = "CH9300762011623852957", refType = "NON", reference = ""))))

        assertNull(bill.reference)
    }

    @Test
    fun `a combined address and a Liechtenstein IBAN are read`() {
        assertNotNull(parseSwissQrBill(payload(lines(creditorType = "K", iban = "LI21088100002324013AA", refType = "NON", reference = ""))))
    }

    @Test
    fun `a malformed payload is rejected and never throws`() {
        val malformed = listOf(
            "",
            "SPC",
            "SPC\r\n0200\r\n1",
            payload(lines(version = "0100")),
            payload(lines(version = "0201")),
            payload(lines(iban = "CH4431999123000889013")),
            payload(lines(iban = "DE89370400440532013000")),
            payload(lines(name = "")),
            payload(lines(name = "N".repeat(71))),
            payload(lines(creditorType = "X")),
            payload(lines(country = "Switzerland")),
            payload(lines(ultimateCreditor = List(7) { "x" })),
            payload(lines(amount = "0.00")),
            payload(lines(amount = "12,50")),
            payload(lines(amount = "-5.00")),
            payload(lines(amount = "1234567890.00")),
            payload(lines(currency = "USD")),
            payload(lines(refType = "XYZ")),
            payload(lines(reference = "210000000003139471430009018")),
            payload(lines(reference = "2100")),
            payload(lines(iban = "CH9300762011623852957")),
            payload(lines(refType = "NON", reference = "")),
            payload(lines(refType = "SCOR", reference = "RF18539007547034")),
            payload(lines(refType = "SCOR", reference = "RF19539007547034", iban = "CH9300762011623852957")),
            payload(lines(refType = "NON", reference = "123", iban = "CH9300762011623852957")),
            payload(lines(info = "I".repeat(141))),
            payload(lines(trailer = "XXX")),
        )

        malformed.forEach { assertNull(parseSwissQrBill(it), it) }
    }

    @Test
    fun `an ordinary text is not a QR-bill`() {
        assertNull(parseSwissQrBill("hello"))
        assertNull(parseSwissQrBill("SPC is not a payment"))
    }

    @Test
    fun `the QR reference check follows the recursive modulo 10`() {
        assertTrue(isValidQrReference("210000000003139471430009017"))
        assertFalse(isValidQrReference("210000000003139471430009018"))
        assertFalse(isValidQrReference("21000000000313947143000901"))
        assertFalse(isValidQrReference("21000000000313947143000901A"))
    }

    @Test
    fun `the creditor reference check follows ISO 11649`() {
        assertTrue(isValidCreditorReference("RF18539007547034"))
        assertTrue(isValidCreditorReference("RF03" + "18"))
        assertFalse(isValidCreditorReference("RF19539007547034"))
        assertFalse(isValidCreditorReference("XX18539007547034"))
        assertFalse(isValidCreditorReference("RF18"))
    }

    @Test
    fun `a QR reference prints in groups`() {
        assertEquals("21 00000 00003 13947 14300 09017", formatQrReference("210000000003139471430009017"))
        assertEquals("RF18539007547034", formatQrReference("RF18539007547034"))
    }
}
