package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A US or Canadian driver's license (AAMVA PDF417). All values are synthetic sample data. */
class DriverLicenseMappingTest {

    private val subfile = "DLDAQT64235789\nDCSSAMPLE\nDACMICHAEL\nDBB06221991\nDBD06222017\nDBA06222025\nDBC1\nDAJVA\nDCGUSA\r"
    private val prefix = "@\n\u001e\rANSI 636000090001"
    private val raw = prefix + "DL" + (prefix.length + 10).toString().padStart(4, '0') + subfile.length.toString().padStart(4, '0') + subfile

    @Test
    fun `an ML Kit driver license type is read from its raw payload`() {
        val content = scannedContentOf(raw, BarcodeTypedFields(valueType = Barcode.TYPE_DRIVER_LICENSE))

        val license = assertIs<ScannedContent.DriverLicense>(content)
        assertEquals("SAMPLE", license.lastName)
        assertEquals(Gs1Date(1991, 6, 22), license.birthDate)
    }

    @Test
    fun `when the raw payload does not parse the typed fields build a US license`() {
        val fields = BarcodeTypedFields(
            valueType = Barcode.TYPE_DRIVER_LICENSE,
            driverLicense = DriverLicenseFields(
                firstName = "MICHAEL",
                lastName = "SAMPLE",
                gender = "1",
                licenseNumber = "T64235789",
                birthDate = "06221991",
                issueDate = "06222017",
                expiryDate = "06222025",
                issuingCountry = "USA",
            ),
        )

        val license = assertIs<ScannedContent.DriverLicense>(scannedContentOf("not aamva", fields))

        assertEquals(Gs1Date(1991, 6, 22), license.birthDate)
        assertEquals(Gs1Date(2025, 6, 22), license.expiryDate)
    }

    @Test
    fun `the typed fields of a Canadian license use CCYYMMDD dates`() {
        val fields = BarcodeTypedFields(
            valueType = Barcode.TYPE_DRIVER_LICENSE,
            driverLicense = DriverLicenseFields(firstName = "LOUISE", lastName = "TREMBLAY", birthDate = "19850314", issuingCountry = "CAN"),
        )

        val license = assertIs<ScannedContent.DriverLicense>(scannedContentOf("not aamva", fields))

        assertEquals(Gs1Date(1985, 3, 14), license.birthDate)
    }

    @Test
    fun `a driver license type with nothing usable falls back to plain text and never throws`() {
        assertEquals(ScannedContent.PlainText("junk"), scannedContentOf("junk", BarcodeTypedFields(valueType = Barcode.TYPE_DRIVER_LICENSE)))
        assertEquals(
            ScannedContent.PlainText("junk"),
            scannedContentOf("junk", BarcodeTypedFields(valueType = Barcode.TYPE_DRIVER_LICENSE, driverLicense = DriverLicenseFields())),
        )
    }

    @Test
    fun `a ZXing read of the raw payload is a license too, and a restored one`() {
        assertIs<ScannedContent.DriverLicense>(scannedContentFromZxingText(raw))
        assertIs<ScannedContent.DriverLicense>(scannedContentForRestored(raw, BarcodeFormatName.PDF417))
    }

    @Test
    fun `typed fields never show their values when printed`() {
        val fields = BarcodeTypedFields(
            valueType = Barcode.TYPE_DRIVER_LICENSE,
            driverLicense = DriverLicenseFields(lastName = "SAMPLE", licenseNumber = "T64235789"),
        )

        assertFalse(fields.toString().contains("SAMPLE") || fields.toString().contains("T64235789"), fields.toString())
    }

    @Test
    fun `a license is logged as personal data, parsed or not`() {
        assertEquals("personalData", valueDiagnostic(raw))
        assertEquals("personalData", valueDiagnostic("@\n\u001e\rANSI 636000090002DLgarbage"))
        assertTrue(valueDiagnostic("ANSI hello").startsWith("valueHash="))
    }
}
