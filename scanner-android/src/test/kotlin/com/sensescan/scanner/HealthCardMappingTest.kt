package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** An Ontario or Quebec health card PDF417 through the scanner. All values are synthetic. */
class HealthCardMappingTest {

    private val ontario = "@ON HC01.10AB12345671234567897" + "ANA PEREZ".padEnd(28, '\u0000') +
        "19900102" + "1" + "20200304" + "20250102" + "01" + "XY" + "\u0000ÿ©"
    private val ontarioBytes = ontario.toByteArray(Charsets.ISO_8859_1)
    private val quebec = "\nCNAMPERA90010212\nCPRNANA\nCNOMPEREZ\nCEXP2027-10\nCDTN1990-01-02\nCSEXF"

    @Test
    fun `a binary Ontario PDF417 with no text value is read from its bytes`() {
        val value = readValueOf(rawValue = null, format = Barcode.FORMAT_PDF417, rawBytes = ontarioBytes)

        assertTrue(isDecoded(value, Barcode.FORMAT_PDF417))
        assertEquals("ANA PEREZ", assertIs<ScannedContent.HealthCard>(scannedContentOf(value!!, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT))).name)
    }

    @Test
    fun `only a PDF417 with no text value and Ontario bytes is read from its bytes`() {
        assertEquals("hello", readValueOf("hello", Barcode.FORMAT_PDF417, ontarioBytes), "a text value wins")
        assertNull(readValueOf(null, Barcode.FORMAT_QR_CODE, ontarioBytes), "another format")
        assertNull(readValueOf(null, Barcode.FORMAT_PDF417, byteArrayOf(1, 2, 3)), "other bytes")
        assertNull(readValueOf(null, Barcode.FORMAT_PDF417, null), "no bytes")
        assertEquals("", readValueOf("", Barcode.FORMAT_UNKNOWN, null), "a potential barcode stays as it was")
    }

    @Test
    fun `an image read keeps a binary Ontario card`() {
        val value = readValueOf(null, Barcode.FORMAT_PDF417, ontarioBytes)

        val reads = usableReads(listOf(RawRead(value, Barcode.FORMAT_PDF417, rawBytesLength = ontarioBytes.size)))

        assertIs<ScannedContent.HealthCard>(reads.single().content)
    }

    @Test
    fun `a Quebec card from ML Kit or ZXing is a health card, and a restored one`() {
        assertIs<ScannedContent.HealthCard>(scannedContentOf(quebec, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
        assertIs<ScannedContent.HealthCard>(scannedContentFromZxingText(quebec))
        assertIs<ScannedContent.HealthCard>(scannedContentForRestored(quebec, BarcodeFormatName.PDF417))
    }

    @Test
    fun `an Ontario card read by ZXing in full, or restored from the kept value, is a health card`() {
        assertIs<ScannedContent.HealthCard>(scannedContentFromZxingText(ontario))
        val kept = readValueOf(null, Barcode.FORMAT_PDF417, ontarioBytes)!!
        assertIs<ScannedContent.HealthCard>(scannedContentForRestored(kept, BarcodeFormatName.PDF417))
    }

    @Test
    fun `a health card is logged as personal data, parsed or not`() {
        assertEquals("personalData", valueDiagnostic(ontario))
        assertEquals("personalData", valueDiagnostic(quebec))
        assertEquals("personalData", valueDiagnostic("@ON HC99 garbage"))
        assertEquals("personalData", valueDiagnostic("\nCNAMgarbage"))
        assertTrue(valueDiagnostic("ON HC hello").startsWith("valueHash="))
    }
}
