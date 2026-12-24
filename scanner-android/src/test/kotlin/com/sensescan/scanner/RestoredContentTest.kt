package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [scannedContentForRestored] rebuilds the typed content of a code after a screen rotation. It must
 * give what the live camera gave for the same code, because the typed content is not saved.
 */
class RestoredContentTest {

    private val digits = "7790895000997"

    @Test
    fun `each retail product format maps to a product number`() {
        listOf(BarcodeFormatName.EAN_13, BarcodeFormatName.EAN_8, BarcodeFormatName.UPC_A, BarcodeFormatName.UPC_E)
            .forEach { format ->
                assertEquals(ScannedContent.ProductNumber(digits), scannedContentForRestored(digits, format), "format $format")
            }
    }

    @Test
    fun `an ISBN-prefixed EAN-13 maps the way the live path maps an ISBN`() {
        val isbn = "9780306406157"
        val live = scannedContentOf(isbn, BarcodeTypedFields(valueType = Barcode.TYPE_ISBN))

        assertEquals(ScannedContent.ProductNumber(isbn), live)
        assertEquals(live, scannedContentForRestored(isbn, BarcodeFormatName.EAN_13))
    }

    @Test
    fun `a missing format falls back to the ZXing text classification`() {
        val url = "https://example.test/a"

        assertEquals(scannedContentFromZxingText(url), scannedContentForRestored(url, null))
        assertEquals(scannedContentFromZxingText(digits), scannedContentForRestored(digits, null))
    }

    @Test
    fun `a non-product format falls back to the ZXing text classification`() {
        val url = "https://example.test/a"

        assertEquals(scannedContentFromZxingText(url), scannedContentForRestored(url, BarcodeFormatName.QR_CODE))
        assertEquals(ScannedContent.PlainText(digits), scannedContentForRestored(digits, BarcodeFormatName.QR_CODE))
    }

    @Test
    fun `a restored UPC-E keeps its mark, an EAN-8 with the same digits does not have it`() {
        assertEquals(ScannedContent.ProductNumber("01234565", upcE = true), scannedContentForRestored("01234565", BarcodeFormatName.UPC_E))
        assertEquals(ScannedContent.ProductNumber("01234565"), scannedContentForRestored("01234565", BarcodeFormatName.EAN_8))
    }
}
