package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [parseAamvaDriverLicense] reads the PDF417 of a US or Canadian driver's license (AAMVA Card
 * Design Standard). Every value is synthetic AAMVA-style sample data; no real person is used.
 */
class AamvaDriverLicenseTest {

    /** A payload with one "DL" subfile, with correct offsets. [elements] are "ID+value" strings. */
    private fun aamva(
        vararg elements: String,
        version: String = "09",
        jurisdictionVersion: String = "00",
        subfileType: String = "DL",
    ): String {
        val subfile = subfileType + elements.joinToString("") { it + "\n" }.dropLast(1) + "\r"
        val prefix = "@\n\u001e\rANSI 636000" + version + jurisdictionVersion + "01"
        val offset = prefix.length + 10
        val designator = subfileType + offset.toString().padStart(4, '0') + subfile.length.toString().padStart(4, '0')
        return prefix + designator + subfile
    }

    private val us = aamva(
        "DAQT64235789", "DCSSAMPLE", "DACMICHAEL", "DADJOHN", "DBB06221991", "DBD06222017", "DBA06222025",
        "DBC1", "DAG2300 WEST BROAD STREET", "DAIRICHMOND", "DAJVA", "DAK232690000", "DCGUSA",
    )

    @Test
    fun `a US license is read with every field and its MMDDCCYY dates`() {
        val license = assertNotNull(parseAamvaDriverLicense(us))

        assertEquals("MICHAEL", license.firstName)
        assertEquals("JOHN", license.middleName)
        assertEquals("SAMPLE", license.lastName)
        assertEquals("M", license.sex)
        assertEquals("T64235789", license.licenseNumber)
        assertEquals(Gs1Date(1991, 6, 22), license.birthDate)
        assertEquals(Gs1Date(2017, 6, 22), license.issueDate)
        assertEquals(Gs1Date(2025, 6, 22), license.expiryDate)
        assertEquals("2300 WEST BROAD STREET, RICHMOND, VA 232690000", license.address)
        assertEquals("VA", license.issuer)
        assertEquals("USA", license.country)
    }

    @Test
    fun `a Canadian license writes its dates CCYYMMDD`() {
        val canada = aamva(
            "DAQ123456789", "DCSTREMBLAY", "DACLOUISE", "DBB19850314", "DBD20200101", "DBA20300101",
            "DBC2", "DAJQC", "DCGCAN",
        )

        val license = assertNotNull(parseAamvaDriverLicense(canada))

        assertEquals(Gs1Date(1985, 3, 14), license.birthDate)
        assertEquals(Gs1Date(2020, 1, 1), license.issueDate)
        assertEquals(Gs1Date(2030, 1, 1), license.expiryDate)
        assertEquals("F", license.sex)
        assertEquals("CAN", license.country)
    }

    @Test
    fun `a license with no country code is read as US - and an unreal date is dropped - not guessed`() {
        val noCountry = aamva("DCSSAMPLE", "DACJANE", "DBB13221991", "DBD06222017", "DBC9")

        val license = assertNotNull(parseAamvaDriverLicense(noCountry))

        assertNull(license.birthDate)
        assertEquals(Gs1Date(2017, 6, 22), license.issueDate)
        assertEquals("X", license.sex)
    }

    @Test
    fun `a version 1 header has no jurisdiction version field`() {
        val subfile = "DLDCSSAMPLE\nDACJANE\r"
        val prefix = "@\n\u001e\rANSI 636000" + "01" + "01"
        val payload = prefix + "DL" + (prefix.length + 10).toString().padStart(4, '0') + subfile.length.toString().padStart(4, '0') + subfile

        assertEquals("SAMPLE", assertNotNull(parseAamvaDriverLicense(payload)).lastName)
    }

    @Test
    fun `an ID card subfile is read too`() {
        assertEquals("SAMPLE", assertNotNull(parseAamvaDriverLicense(aamva("DCSSAMPLE", "DACJANE", subfileType = "ID"))).lastName)
    }

    @Test
    fun `the value is redacted when printed`() {
        assertEquals("DriverLicense(redacted)", assertNotNull(parseAamvaDriverLicense(us)).toString())
    }

    @Test
    fun `values are capped and trimmed`() {
        val long = aamva("DCS" + "A".repeat(MAX_CONTENT_VALUE_LENGTH + 20), "DAC  JANE  ")

        val license = assertNotNull(parseAamvaDriverLicense(long))

        assertEquals(MAX_CONTENT_VALUE_LENGTH, license.lastName?.length)
        assertEquals("JANE", license.firstName)
    }

    @Test
    fun `anything malformed is rejected and never throws`() {
        val malformed = listOf(
            "",
            "hello",
            "@\n\u001e\rANSI ",
            "@\n\u001e\rANSI 63600009000201DL0041",
            "@\n\u001e\rANSI 63600009000201DL99990010DLDCSX\r",
            "@\n\u001e\rANSI 6360AB09000201DL00310010DLDCSX\r",
            "ANSI 636000090002",
            // A header with the right shape but no name.
            aamva("DAQT64235789", "DBB06221991"),
            // The subfile designator points at something that is not a "DL" subfile.
            aamva("DCSSAMPLE", "DACJANE").replace("DLDCS", "XXDCS"),
            // Not a number of entries.
            us.replace("ANSI 636000090001", "ANSI 63600009XX01"),
        )

        malformed.forEach { assertNull(parseAamvaDriverLicense(it), it) }
    }

    @Test
    fun `given names are read from DCT in versions 2 and 3 when DAC is missing`() {
        listOf("02", "03").forEach { version ->
            val license = assertNotNull(parseAamvaDriverLicense(aamva("DCSSAMPLE", "DCTMICHAEL,JOHN", "DBB06221991", version = version)), version)

            assertEquals("MICHAEL", license.firstName, version)
            assertEquals("JOHN", license.middleName, version)
            assertEquals("SAMPLE", license.lastName, version)
        }
        assertEquals("JANE", assertNotNull(parseAamvaDriverLicense(aamva("DCSSAMPLE", "DCTJANE", version = "03"))).firstName)
    }

    @Test
    fun `DCT never replaces DAC and is not read in version 1`() {
        val both = assertNotNull(parseAamvaDriverLicense(aamva("DCSSAMPLE", "DACMICHAEL", "DCTOTHER,NAME", version = "03")))
        assertEquals("MICHAEL", both.firstName)
        assertEquals(null, both.middleName)

        val one = assertNotNull(parseAamvaDriverLicense(aamva("DCSSAMPLE", "DCTJANE", version = "01", jurisdictionVersion = "")))
        assertEquals(null, one.firstName)
    }

    @Test
    fun `a subfile offset inside the designator table is rejected`() {
        val real = "DLDAQT64235789\nDCSSAMPLE\nDACMICHAEL\rx"
        val prefix = "@\n\u001e\rANSI 6360000900" + "02"
        val tableEnd = prefix.length + 2 * 10
        // The first designator points at the second designator itself, which also starts with "DL".
        val inside = prefix + "DL" + (prefix.length + 10).toString().padStart(4, '0') + (10 + real.length).toString().padStart(4, '0') +
            "DL" + tableEnd.toString().padStart(4, '0') + real.length.toString().padStart(4, '0') + real
        assertNull(parseAamvaDriverLicense(inside), inside)

        // The same payload with the subfile after the table is read.
        val after = prefix + "DL" + tableEnd.toString().padStart(4, '0') + real.length.toString().padStart(4, '0') +
            "ID" + tableEnd.toString().padStart(4, '0') + real.length.toString().padStart(4, '0') + real
        assertNotNull(parseAamvaDriverLicense(after), after)
    }

    @Test
    fun `an ordinary payload is not a license`() {
        assertNull(parseAamvaDriverLicense("00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@01/02/1990@03/04/2020"))
        assertNull(parseAamvaDriverLicense("https://example.test/ANSI 636000"))
    }

    @Test
    fun `the header check recognises a license-shaped payload even when it does not parse`() {
        assertTrue(looksLikeAamvaLicense(us))
        assertTrue(looksLikeAamvaLicense("@\n\u001e\rANSI 636000090002DLgarbage"))
        assertTrue(looksLikeAamvaLicense("@\n\u001e\rAAMVA636000090002DLgarbage"))
        assertFalse(looksLikeAamvaLicense("hello ANSI x"))
        assertFalse(looksLikeAamvaLicense(""))
    }

    @Test
    fun `fields from the typed ML Kit mapping build the same model for both countries`() {
        val usLicense = assertNotNull(
            driverLicenseOf(
                firstName = "MICHAEL",
                lastName = "SAMPLE",
                gender = "1",
                licenseNumber = "T64235789",
                birthDate = "06221991",
                issueDate = "06222017",
                expiryDate = "06222025",
                country = "USA",
            ),
        )
        val canadianLicense = assertNotNull(
            driverLicenseOf(firstName = "LOUISE", lastName = "TREMBLAY", gender = "2", birthDate = "19850314", country = "CAN"),
        )

        assertEquals(Gs1Date(1991, 6, 22), usLicense.birthDate)
        assertEquals(Gs1Date(2025, 6, 22), usLicense.expiryDate)
        assertEquals(Gs1Date(1985, 3, 14), canadianLicense.birthDate)
        assertEquals("F", canadianLicense.sex)
        assertNull(driverLicenseOf(licenseNumber = "T64235789"))
    }
}
