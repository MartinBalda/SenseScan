package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * [parseUpiPayment] reads a UPI payment link (India, NPCI), `upi://pay?pa=...&pn=...&am=...`.
 * The payee address (`pa`) is required but never kept. Every value is invented.
 */
class UpiPaymentTest {

    @Test
    fun `a UPI link is read with its payee name - amount - currency and note`() {
        assertEquals(
            ScannedContent.UpiPayment(payeeName = "Chai Point", amount = "120.50", currency = "INR", note = "Order 1234"),
            parseUpiPayment("upi://pay?pa=chaipoint@okhdfc&pn=Chai%20Point&am=120.50&cu=INR&tn=Order+1234"),
        )
    }

    @Test
    fun `the currency is INR when absent - and name - amount and note are optional`() {
        assertEquals(
            ScannedContent.UpiPayment(payeeName = null, amount = null, currency = "INR", note = null),
            parseUpiPayment("upi://pay?pa=9876543210@upi"),
        )
    }

    @Test
    fun `scheme and host are read in any case - and parameter names too`() {
        assertEquals("Chai Point", parseUpiPayment("UPI://PAY?PA=chaipoint@okhdfc&PN=Chai+Point")?.payeeName)
    }

    @Test
    fun `the payee address never reaches the model`() {
        val payment = parseUpiPayment("upi://pay?pa=9876543210@upi&pn=Ravi")!!

        assertFalse(payment.toString().contains("9876543210"))
    }

    @Test
    fun `anything else is not a UPI payment`() {
        listOf(
            "upi://pay?pn=Chai%20Point",
            "upi://pay?pa=no-at-sign",
            "upi://mandate?pa=chaipoint@okhdfc",
            "https://example.com/?pa=chaipoint@okhdfc",
            "hello",
        ).forEach { assertNull(parseUpiPayment(it), it) }
    }

    @Test
    fun `any other upi text is still a UPI payment that names nothing`() {
        listOf("upi://mandate?pa=9876543210@upi&pn=Ravi", "upi://pay?pa=9876543210", "UPI:pay?pa=x@y").forEach { raw ->
            assertEquals(ScannedContent.UpiPayment(payeeName = null, amount = null, currency = "INR", note = null), parseUpiContent(raw), raw)
        }
        assertNull(parseUpiContent("https://upi.example.com"))
    }

    @Test
    fun `any upi text looks like a UPI code for diagnostics`() {
        assertEquals(true, looksLikeUpiCode("upi://pay?pa=x@y"))
        assertEquals(true, looksLikeUpiCode(" UPI://mandate?pa=x@y"))
        assertEquals(false, looksLikeUpiCode("https://upi.example.com"))
    }
}
