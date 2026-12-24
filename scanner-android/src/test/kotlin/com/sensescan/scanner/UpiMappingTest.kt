package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** UPI payment links (India) through the scanner. Every value is invented. */
class UpiMappingTest {

    private val upi = "upi://pay?pa=chaipoint@okhdfc&pn=Chai%20Point&am=120.50&cu=INR"

    @Test
    fun `an ML Kit URL or text read of a UPI link is a UPI payment`() {
        assertIs<ScannedContent.UpiPayment>(scannedContentOf(upi, BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = upi)))
        assertIs<ScannedContent.UpiPayment>(scannedContentOf(upi, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
    }

    @Test
    fun `a ZXing read and a restored QR are a UPI payment too`() {
        assertIs<ScannedContent.UpiPayment>(scannedContentFromZxingText(upi))
        assertIs<ScannedContent.UpiPayment>(scannedContentForRestored(upi, BarcodeFormatName.QR_CODE))
    }

    @Test
    fun `an unreadable upi text is a UPI payment on every path, never plain text`() {
        val mandate = "upi://mandate?pa=9876543210@upi"

        assertIs<ScannedContent.UpiPayment>(scannedContentOf(mandate, BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = mandate)))
        assertIs<ScannedContent.UpiPayment>(scannedContentOf(mandate, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
        assertIs<ScannedContent.UpiPayment>(scannedContentFromZxingText(mandate))
    }

    @Test
    fun `a UPI link is logged as personal data`() {
        assertEquals("personalData", valueDiagnostic(upi))
        assertEquals("personalData", valueDiagnostic("upi://pay?pa=9876543210@upi"))
    }
}
