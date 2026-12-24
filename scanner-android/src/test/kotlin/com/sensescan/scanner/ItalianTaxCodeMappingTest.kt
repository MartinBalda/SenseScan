package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** An Italian tax code (CIE or health card Code 39) through the scanner. The code is synthetic. */
class ItalianTaxCodeMappingTest {

    private val code = "RSSMRA80A01H501U"

    @Test
    fun `an ML Kit text read of a tax code is a tax code, not plain text`() {
        assertIs<ScannedContent.ItalianTaxCode>(scannedContentOf(code, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
    }

    @Test
    fun `a ZXing read and a restored Code 39 are a tax code too`() {
        assertIs<ScannedContent.ItalianTaxCode>(scannedContentFromZxingText(code))
        assertIs<ScannedContent.ItalianTaxCode>(scannedContentForRestored(code, BarcodeFormatName.CODE_39))
    }

    @Test
    fun `a Code 39 serial number stays plain text`() {
        assertEquals(ScannedContent.PlainText("B02537460881221"), scannedContentOf("B02537460881221", BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
    }

    @Test
    fun `a tax code is logged as personal data, valid or not`() {
        assertEquals("personalData", valueDiagnostic(code))
        assertEquals("personalData", valueDiagnostic("RSSMRA80A01H501A"))
        assertTrue(valueDiagnostic("B02537460881221").startsWith("valueHash="))
    }
}
