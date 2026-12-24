package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * [parseEmvPayment] reads an EMVCo merchant-presented QR (EMV QRCPS-MPM), the format
 * behind Mercado Pago counter codes. It is accepted only when the trailing CRC checks
 * out over the exact bytes scanned; anything else falls back to plain text (quishing
 * defence: a tampered payload must never be announced as a trustworthy payment).
 */
class EmvPaymentTest {

    private fun tlv(tag: String, value: String): String =
        tag + value.length.toString().padStart(2, '0') + value

    /** Appends "6304" and the correct CRC-16/CCITT-FALSE over everything up to and including it. */
    private fun withCrc(body: String): String {
        val prefix = body + "6304"
        val crc = crc16CcittFalse(prefix.toByteArray(Charsets.UTF_8))
        return prefix + "%04X".format(crc)
    }

    private fun validPayload(
        merchantName: String = "Kiosco Juan",
        city: String? = "Buenos Aires",
        amount: String? = "150.00",
        currencyCode: String? = "032",
    ): String {
        var body = tlv("00", "01") + tlv("59", merchantName)
        if (city != null) body += tlv("60", city)
        if (amount != null) body += tlv("54", amount)
        if (currencyCode != null) body += tlv("53", currencyCode)
        return withCrc(body)
    }

    @Test
    fun `a Pix payload is marked as Pix and keeps its key out of the model`() {
        val account = tlv("00", "br.gov.bcb.pix") + tlv("01", "123e4567-e12b-12d1-a456-426655440000")
        val payload = withCrc(
            tlv("00", "01") + tlv("26", account) + tlv("52", "0000") + tlv("53", "986") + tlv("54", "25.50") +
                tlv("58", "BR") + tlv("59", "Padaria Central") + tlv("60", "Sao Paulo") + tlv("62", tlv("05", "***")),
        )

        val payment = parseEmvPayment(payload)

        assertEquals(ScannedContent.Payment("Padaria Central", "Sao Paulo", "25.50", "986", pix = true), payment)
        assertFalse(payment.toString().contains("123e4567"))
    }

    @Test
    fun `the Pix identifier is recognised in any case and in any merchant account template`() {
        val payload = withCrc(tlv("00", "01") + tlv("27", tlv("00", "BR.GOV.BCB.PIX") + tlv("01", "+5511999999999")) + tlv("59", "Loja"))

        assertEquals(true, parseEmvPayment(payload)?.pix)
    }

    @Test
    fun `a malformed merchant account template is simply not Pix and never throws`() {
        listOf("00AXbr.gov.bcb.pix", "0099br.gov.bcb.pix", "0136123e4567", "00").forEach { template ->
            val payload = withCrc(tlv("00", "01") + tlv("26", template) + tlv("59", "Loja"))

            assertEquals(false, parseEmvPayment(payload)?.pix, template)
        }
    }

    @Test
    fun `a payload with another merchant account is not Pix`() {
        val payload = withCrc(tlv("00", "01") + tlv("26", tlv("00", "com.mercadolibre") + tlv("01", "abc")) + tlv("59", "Kiosco Juan"))

        assertEquals(false, parseEmvPayment(payload)?.pix)
        assertEquals(false, parseEmvPayment(validPayload())?.pix)
    }

    @Test
    fun `crc16CcittFalse matches the standard check value`() {
        val crc = crc16CcittFalse("123456789".toByteArray(Charsets.US_ASCII))

        assertEquals(0x29B1, crc)
    }

    @Test
    fun `a valid payload yields merchant name, city, amount and currency`() {
        val payment = parseEmvPayment(validPayload())

        assertEquals(
            ScannedContent.Payment(
                merchantName = "Kiosco Juan",
                city = "Buenos Aires",
                amount = "150.00",
                currencyCode = "032",
            ),
            payment,
        )
    }

    @Test
    fun `city, amount and currency are optional`() {
        val payment = parseEmvPayment(validPayload(city = null, amount = null, currencyCode = null))

        assertEquals(ScannedContent.Payment("Kiosco Juan", null, null, null), payment)
    }

    @Test
    fun `a payload not starting with tag 00 value 01 is rejected`() {
        val body = tlv("01", "01") + tlv("59", "Kiosco Juan")

        assertNull(parseEmvPayment(withCrc(body)))
    }

    @Test
    fun `a blank merchant name is rejected`() {
        val body = tlv("00", "01") + tlv("59", "")

        assertNull(parseEmvPayment(withCrc(body)))
    }

    @Test
    fun `a missing merchant name is rejected`() {
        val body = tlv("00", "01")

        assertNull(parseEmvPayment(withCrc(body)))
    }

    @Test
    fun `a wrong CRC is rejected`() {
        val payload = validPayload()
        val tampered = payload.dropLast(4) + "0000"

        assertNull(parseEmvPayment(tampered))
    }

    @Test
    fun `a truncated payload is rejected`() {
        val payload = validPayload()

        assertNull(parseEmvPayment(payload.dropLast(6)))
    }

    @Test
    fun `a length that overruns the remaining payload is rejected`() {
        // Tag 59 claims 10 characters but only 4 remain: malformed length, not a crash.
        val payload = tlv("00", "01") + "5910" + "Juan"

        assertNull(parseEmvPayment(payload))
    }

    @Test
    fun `a non-numeric length is rejected`() {
        val payload = tlv("00", "01") + "59XX" + "Juan"

        assertNull(parseEmvPayment(payload))
    }

    @Test
    fun `tag 63 must be the last tag`() {
        // Valid CRC field followed by trailing junk after it: no longer "last".
        val payload = validPayload() + "9902ZZ"

        assertNull(parseEmvPayment(payload))
    }

    @Test
    fun `tag 63 must have length 04`() {
        val body = tlv("00", "01") + tlv("59", "Kiosco Juan")
        val prefixWithWrongLength = body + "6305"
        val crc = crc16CcittFalse((body + "6304").toByteArray(Charsets.US_ASCII))
        val payload = prefixWithWrongLength + "%04X".format(crc) + "X"

        assertNull(parseEmvPayment(payload))
    }

    @Test
    fun `a payload without a CRC tag is rejected`() {
        val body = tlv("00", "01") + tlv("59", "Kiosco Juan")

        assertNull(parseEmvPayment(body))
    }

    @Test
    fun `an empty payload is rejected`() {
        assertNull(parseEmvPayment(""))
    }

    @Test
    fun `a signed length is rejected instead of throwing`() {
        assertNull(parseEmvPayment(withCrc(tlv("00", "01") + "59-1Kiosco")))
        assertNull(parseEmvPayment(withCrc(tlv("00", "01") + "59+6Kiosco")))
    }

    @Test
    fun `a repeated tag is rejected`() {
        val body = tlv("00", "01") + tlv("59", "Kiosco Juan") + tlv("59", "Mercado Pago")

        assertNull(parseEmvPayment(withCrc(body)))
    }

    @Test
    fun `a merchant name with accents is accepted when its CRC is over UTF-8 bytes`() {
        val payment = parseEmvPayment(validPayload(merchantName = "Panadería Ñandú"))

        assertEquals("Panadería Ñandú", payment?.merchantName)
    }
}
