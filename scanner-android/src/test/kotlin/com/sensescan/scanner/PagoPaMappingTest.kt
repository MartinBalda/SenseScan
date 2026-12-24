package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertIs

/** pagoPA payment notices (Italy) through the scanner. Every value is invented. */
class PagoPaMappingTest {

    private val notice = "PAGOPA|002|301000000000012345|80012345678|9999"

    @Test
    fun `an ML Kit text read, a ZXing read and a restored QR are a pagoPA notice`() {
        assertIs<ScannedContent.PagoPaNotice>(scannedContentOf(notice, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
        assertIs<ScannedContent.PagoPaNotice>(scannedContentFromZxingText(notice))
        assertIs<ScannedContent.PagoPaNotice>(scannedContentForRestored(notice, BarcodeFormatName.QR_CODE))
    }
}
