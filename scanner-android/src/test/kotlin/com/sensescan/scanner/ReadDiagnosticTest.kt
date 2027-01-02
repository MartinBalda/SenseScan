package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReadDiagnosticTest {

    @Test
    fun `a dropped read is logged by format, value state, byte count and box size`() {
        val read = RawRead(rawValue = null, format = Barcode.FORMAT_PDF417, rawBytesLength = 911, box = PixelBox(10, 20, 109, 49))

        assertEquals("PDF417 value=null bytes=911 box=100x30", droppedReadDiagnostic(read))
    }

    @Test
    fun `a dropped read never logs its value, only whether one came`() {
        assertEquals("UNKNOWN value=blank bytes=null box=none", droppedReadDiagnostic(RawRead("", Barcode.FORMAT_UNKNOWN)))

        val line = droppedReadDiagnostic(RawRead("@ON HC01.1 secret", Barcode.FORMAT_UNKNOWN, rawBytesLength = 17))

        assertEquals("UNKNOWN value=present bytes=17 box=none", line)
    }

    @Test
    fun `an ordinary read is logged as a hash and a length, as before`() {
        val read = DecodedBarcode("hello", Barcode.FORMAT_QR_CODE, ScannedContent.PlainText("hello"))

        assertEquals("valueHash=${Integer.toHexString("hello".hashCode())} valueLength=5", readDiagnostic(read))
    }

    @Test
    fun `a DNI is logged as personal data, with no hash and no length`() {
        val raw = "00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@01/02/1990@03/04/2020"
        val dni = ScannedContent.ArgentineDni(
            "00000000001",
            "PEREZ GOMEZ",
            "ANA LUCIA",
            "F",
            "10000001",
            "A",
            Gs1Date(1990, 2, 1),
            Gs1Date(2020, 4, 3),
        )

        val line = readDiagnostic(DecodedBarcode(raw, Barcode.FORMAT_PDF417, dni))

        assertEquals("personalData", line)
        assertFalse(line.contains("valueHash") || line.contains("valueLength"), line)
    }

    @Test
    fun `a payload shaped like a DNI but not read as one is still logged as personal data`() {
        val nearMisses = listOf(
            // An impossible date: not parsed, yet it carries a name and a document number.
            "00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@31/02/1990@03/04/2020",
            // The older back-of-card layout, which SenseScan reads as plain text.
            "@10000001    @A@1@PEREZ@ANA@ARGENTINA@01/02/1990@F@03/04/2020@00000000001@0000@04/04/2035@000@@0000@",
        )

        nearMisses.forEach { raw ->
            val line = readDiagnostic(DecodedBarcode(raw, Barcode.FORMAT_PDF417, ScannedContent.PlainText(raw)))
            assertEquals("personalData", line, raw)
        }
    }

    @Test
    fun `a license built from ML Kit typed fields is personal data whatever its raw shape`() {
        val raw = "not an aamva header, the typed fields carried the license"
        val license = ScannedContent.DriverLicense(firstName = "MICHAEL", lastName = "SAMPLE", licenseNumber = "T64235789")

        val line = readDiagnostic(DecodedBarcode(raw, Barcode.FORMAT_PDF417, license))

        assertEquals("personalData", line)
    }

    @Test
    fun `a live frame of ML Kit driver license type is personal data whatever its raw shape`() {
        val raw = "something that does not look like a license"

        assertEquals("personalData", valueDiagnostic(raw, Barcode.TYPE_DRIVER_LICENSE))
        assertTrue(valueDiagnostic(raw, Barcode.TYPE_TEXT).startsWith("valueHash="))
    }

    @Test
    fun `five at signs keep the hash and length, six are personal data`() {
        assertTrue(valueDiagnostic("a@b@c@d@e@f").startsWith("valueHash="), valueDiagnostic("a@b@c@d@e@f"))
        assertEquals("personalData", valueDiagnostic("a@b@c@d@e@f@g"))
    }

    @Test
    fun `an address with an at sign keeps its hash and length`() {
        val raw = "mailto:ana@example.com"

        assertTrue(valueDiagnostic(raw).startsWith("valueHash="), valueDiagnostic(raw))
    }
}
