package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** The Chilean stamp is plain text to ML Kit, so it is tried with the other text parsers. */
class ChileTaxStampMappingTest {

    private val stamp =
        "<TED version=\"1.0\"><DD><RE>97975000-5</RE><TD>39</TD><F>27</F><FE>2024-09-08</FE><RR>8414240-9</RR>" +
            "<RSR>JORGE GONZALEZ LTDA</RSR><MNT>502946</MNT><IT1>Cajon AFECTO</IT1></DD><FRMT algoritmo=\"SHA1withRSA\">abc=</FRMT></TED>"

    @Test
    fun `ML Kit text that is a stamp becomes a Chilean document`() {
        assertIs<ScannedContent.ChileTaxStamp>(scannedContentOf(stamp, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
    }

    @Test
    fun `a ZXing read of a stamp becomes a Chilean document, and so does a restored one`() {
        assertIs<ScannedContent.ChileTaxStamp>(scannedContentFromZxingText(stamp))
        assertIs<ScannedContent.ChileTaxStamp>(scannedContentForRestored(stamp, BarcodeFormatName.PDF417))
    }

    @Test
    fun `a damaged stamp stays plain text`() {
        val damaged = stamp.replace("97975000-5", "97975000-6")

        assertEquals(ScannedContent.PlainText(damaged), scannedContentOf(damaged, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
        assertEquals(ScannedContent.PlainText(damaged), scannedContentFromZxingText(damaged))
    }

    @Test
    fun `a stamp is logged as personal data, parsed or not`() {
        assertEquals("personalData", valueDiagnostic(stamp))
        assertEquals("personalData", valueDiagnostic(stamp.replace("97975000-5", "97975000-6")))
    }
}
