package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** The EPC QR is plain text to ML Kit, so it is tried with the other text parsers. */
class EpcPaymentMappingTest {

    private val epc = "BCD\n002\n1\nSCT\nCOBADEFFXXX\nRed Cross Sample\nDE89370400440532013000\nEUR12.34\n\n\nInvoice 42"

    @Test
    fun `ML Kit text that is an EPC code becomes a payment request`() {
        val content = scannedContentOf(epc, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT))

        assertEquals(
            ScannedContent.EpcPayment("Red Cross Sample", "DE89370400440532013000", "12.34", "EUR", "Invoice 42"),
            content,
        )
    }

    @Test
    fun `a ZXing read of an EPC code becomes a payment request`() {
        assertIs<ScannedContent.EpcPayment>(scannedContentFromZxingText(epc))
    }

    @Test
    fun `a damaged EPC code stays plain text`() {
        val damaged = epc.replace("DE89370400440532013000", "DE89370400440532013001")

        assertEquals(ScannedContent.PlainText(damaged), scannedContentOf(damaged, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
        assertEquals(ScannedContent.PlainText(damaged), scannedContentFromZxingText(damaged))
    }
}
