package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * GS1 DataBar and MaxiCode come only from ZXing, which ML Kit has no constants for, so the
 * app carries its own format constants. They must never collide with an ML Kit one.
 */
class ExtraBarcodeFormatsTest {

    private val mlKitFormats = listOf(
        Barcode.FORMAT_UNKNOWN, Barcode.FORMAT_ALL_FORMATS, Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39,
        Barcode.FORMAT_CODE_93, Barcode.FORMAT_CODABAR, Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8,
        Barcode.FORMAT_ITF, Barcode.FORMAT_QR_CODE, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E,
        Barcode.FORMAT_PDF417, Barcode.FORMAT_AZTEC, Barcode.FORMAT_DATA_MATRIX,
    )

    @Test
    fun `the own constants are distinct and never collide with an ML Kit format`() {
        val own = listOf(ExtraBarcodeFormats.GS1_DATABAR, ExtraBarcodeFormats.GS1_DATABAR_EXPANDED, ExtraBarcodeFormats.MAXICODE)

        assertEquals(own.size, own.toSet().size)
        own.forEach { assertFalse(it in mlKitFormats, "$it") }
        own.forEach { assertTrue(it > Barcode.FORMAT_AZTEC, "$it") }
    }

    @Test
    fun `each own constant has its own format name`() {
        assertEquals(BarcodeFormatName.GS1_DATABAR, barcodeFormatNameFor(ExtraBarcodeFormats.GS1_DATABAR))
        assertEquals(BarcodeFormatName.GS1_DATABAR_EXPANDED, barcodeFormatNameFor(ExtraBarcodeFormats.GS1_DATABAR_EXPANDED))
        assertEquals(BarcodeFormatName.MAXICODE, barcodeFormatNameFor(ExtraBarcodeFormats.MAXICODE))
    }

    @Test
    fun `ZXing is asked for the three formats and maps them onto the own constants`() {
        assertTrue(BarcodeFormat.RSS_14 in ZXING_POSSIBLE_FORMATS)
        assertTrue(BarcodeFormat.RSS_EXPANDED in ZXING_POSSIBLE_FORMATS)
        assertTrue(BarcodeFormat.MAXICODE in ZXING_POSSIBLE_FORMATS)
        assertEquals(ExtraBarcodeFormats.GS1_DATABAR, mlKitFormatFor(BarcodeFormat.RSS_14))
        assertEquals(ExtraBarcodeFormats.GS1_DATABAR_EXPANDED, mlKitFormatFor(BarcodeFormat.RSS_EXPANDED))
        assertEquals(ExtraBarcodeFormats.MAXICODE, mlKitFormatFor(BarcodeFormat.MAXICODE))
    }

    @Test
    fun `a GS1 DataBar Expanded element string is read by the GS1 parser`() {
        val content = zxingContentFor(BarcodeFormat.RSS_EXPANDED, "(01)09501101530003(17)261231(10)LOT1", currentYear = 2026)

        assertEquals(
            ScannedContent.Gs1Product(gtin = "09501101530003", expiry = Gs1Date(2026, 12, 31), batch = "LOT1"),
            content,
        )
    }

    @Test
    fun `a GS1 DataBar 14 digit GTIN is a product number`() {
        assertEquals(
            ScannedContent.ProductNumber("09501101530003"),
            zxingContentFor(BarcodeFormat.RSS_14, "09501101530003", currentYear = 2026),
        )
    }

    @Test
    fun `a DataBar text that is not a GTIN stays plain text and never throws`() {
        assertEquals(ScannedContent.PlainText("12ab"), zxingContentFor(BarcodeFormat.RSS_14, "12ab", currentYear = 2026))
        assertEquals(ScannedContent.PlainText("(99)zz"), zxingContentFor(BarcodeFormat.RSS_EXPANDED, "(99)zz", currentYear = 2026))
    }
}
