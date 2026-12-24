package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A binary payload through the scanner: never plain text, never logged. Every value is synthetic. */
class BinaryDataMappingTest {

    private val ticket = "#UT02" + String(ByteArray(120) { ((it * 37 + 11) % 256).toByte() }, Charsets.ISO_8859_1)

    @Test
    fun `a ZXing read of a binary ticket is a transport ticket, and a restored one too`() {
        assertEquals(ScannedContent.BinaryData(transportTicket = true), scannedContentFromZxingText(ticket))
        assertIs<ScannedContent.BinaryData>(scannedContentForRestored(ticket, BarcodeFormatName.AZTEC))
    }

    @Test
    fun `an ML Kit text value that is binary is binary data`() {
        assertIs<ScannedContent.BinaryData>(scannedContentOf(ticket, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
    }

    @Test
    fun `GS1 data with separators is still GS1, not binary`() {
        val gs1 = "0109501101530003\u001d17251231\u001d10ABC"
        assertTrue(scannedContentFromZxingText(gs1) !is ScannedContent.BinaryData, scannedContentFromZxingText(gs1).toString())
    }

    @Test
    fun `binary data is logged as personal data`() {
        assertEquals("personalData", valueDiagnostic(ticket))
    }
}
