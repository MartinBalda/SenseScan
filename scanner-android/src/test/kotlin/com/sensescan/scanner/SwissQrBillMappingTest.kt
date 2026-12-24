package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** The Swiss QR-bill is plain text to ML Kit, so it is tried with the other text parsers. */
class SwissQrBillMappingTest {

    private val bill = listOf(
        "SPC", "0200", "1", "CH4431999123000889012", "S", "Robert Schneider AG", "Rue du Lac", "1268", "2501", "Biel", "CH",
        "", "", "", "", "", "", "",
        "1949.75", "CHF", "S", "Pia-Maria Rutschmann-Schnyder", "Grosse Marktgasse", "28", "9400", "Rorschach", "CH",
        "QRR", "210000000003139471430009017", "Instruction of 03.04.2019", "EPD",
    ).joinToString("\r\n")

    @Test
    fun `ML Kit text that is a QR-bill becomes a payment request`() {
        val content = assertIs<ScannedContent.SwissQrBill>(scannedContentOf(bill, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))

        assertEquals("Robert Schneider AG", content.creditorName)
    }

    @Test
    fun `a ZXing read of a QR-bill becomes a payment request`() {
        assertIs<ScannedContent.SwissQrBill>(scannedContentFromZxingText(bill))
    }

    @Test
    fun `a damaged QR-bill stays plain text`() {
        val damaged = bill.replace("1949.75", "19x9.75")

        assertEquals(ScannedContent.PlainText(damaged), scannedContentOf(damaged, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
        assertEquals(ScannedContent.PlainText(damaged), scannedContentFromZxingText(damaged))
    }
}
