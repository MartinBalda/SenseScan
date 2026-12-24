package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals

/** An EMV-shaped payload with a bad CRC is an unreadable payment, never plain text. */
class UnreadablePaymentMappingTest {

    private val broken = "00020101021152040000530303254052500.005802AR5913Kiosco Juan6304FFFF"

    @Test
    fun `ML Kit and ZXing reads of a broken EMV payload are an unreadable payment`() {
        assertEquals(ScannedContent.UnreadablePayment, scannedContentOf(broken, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
        assertEquals(ScannedContent.UnreadablePayment, scannedContentFromZxingText(broken))
    }
}
