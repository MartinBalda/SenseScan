package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MedicineIdentifierTest {

    private val enalapril = ScannedContent.Gs1Product(
        gtin = "08470006773819",
        expiry = Gs1Date(2028, 5, 31),
        batch = "BA2588",
        serial = "12L9MP6SF",
    )

    @Test
    fun `the Enalapril pack is a medicine by its serial number and by its Spanish GTIN`() {
        assertTrue(isMedicineIdentifier(enalapril))
        assertTrue(isMedicineIdentifier(enalapril.copy(serial = null)))
    }

    @Test
    fun `a serial number alone makes a GS1 product a medicine`() {
        assertTrue(isMedicineIdentifier(ScannedContent.Gs1Product(gtin = "07799999000124", serial = "S1")))
    }

    @Test
    fun `a national medicine code alone makes a GS1 product a medicine`() {
        assertTrue(isMedicineIdentifier(ScannedContent.Gs1Product(gtin = "07799999000124", nationalMedicineCode = "123")))
    }

    @Test
    fun `a GS1 product with only a food-like GTIN - lot and expiry is not a medicine`() {
        assertFalse(
            isMedicineIdentifier(
                ScannedContent.Gs1Product(gtin = "07622300123456", batch = "L1", expiry = Gs1Date(2027, 1, 1)),
            ),
        )
    }

    @Test
    fun `a plain EAN-13 in the Spanish medicine range is a medicine`() {
        assertTrue(isMedicineIdentifier(ScannedContent.ProductNumber("8470006773819")))
    }

    @Test
    fun `a normal food EAN-13 is not a medicine`() {
        assertFalse(isMedicineIdentifier(ScannedContent.ProductNumber("8480013219019")))
    }

    @Test
    fun `the German PZN and French CIP ranges are medicines in any GTIN length`() {
        assertTrue(isMedicineGtin("4150123456789")) // 4150 + 9 digits (NTIN as GTIN-13)
        assertTrue(isMedicineGtin("04150123456789"))
        assertTrue(isMedicineGtin("3400912345678"))
        assertTrue(isMedicineGtin("03400912345678"))
        assertTrue(isMedicineGtin("13400912345678")) // GTIN-14 with a packaging indicator
    }

    @Test
    fun `short codes and other prefixes are not medicines`() {
        assertFalse(isMedicineGtin("12345670"))
        assertFalse(isMedicineGtin("036000291452"))
        assertFalse(isMedicineGtin("8470016773819"))
        assertFalse(isMedicineGtin("847000"))
        assertFalse(isMedicineGtin("84700067738190000"))
        assertFalse(isMedicineGtin(""))
    }

    @Test
    fun `other kinds of content are never medicines`() {
        assertFalse(isMedicineIdentifier(ScannedContent.PlainText("8470006773819")))
        assertFalse(isMedicineIdentifier(ScannedContent.Gs1Unreadable("0184700067738190")))
    }

    @Test
    fun `a GS1 code that is a medicine only by its serial is serial only`() {
        assertTrue(isMedicineBySerialOnly(ScannedContent.Gs1Product(gtin = "07790895000997", serial = "S1")))
    }

    @Test
    fun `a serial with a national medicine code is not serial only`() {
        assertFalse(
            isMedicineBySerialOnly(
                ScannedContent.Gs1Product(gtin = "07790895000997", serial = "S1", nationalMedicineCode = "677381", nationalMedicineAi = "713"),
            ),
        )
    }

    @Test
    fun `a serial with a medicine GTIN is not serial only`() {
        assertFalse(isMedicineBySerialOnly(ScannedContent.Gs1Product(gtin = "08470006773819", serial = "S1")))
        assertFalse(isMedicineBySerialOnly(ScannedContent.Gs1Product(gtin = "04150123456785", serial = "S1")))
    }

    @Test
    fun `without a serial nothing is serial only`() {
        assertFalse(isMedicineBySerialOnly(ScannedContent.Gs1Product(gtin = "07790895000997")))
        assertFalse(isMedicineBySerialOnly(ScannedContent.ProductNumber("7790895000997")))
        assertFalse(isMedicineBySerialOnly(ScannedContent.PlainText("hola")))
    }
}
