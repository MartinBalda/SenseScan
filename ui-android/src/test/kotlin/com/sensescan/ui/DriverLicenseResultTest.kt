package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The announcement, details and Copy of a driver's license. All values are synthetic. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DriverLicenseResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val birth = Gs1Date(1991, 6, 22)
    private val issue = Gs1Date(2017, 6, 22)
    private val expiry = Gs1Date(2025, 6, 22)

    private val license = ScannedContent.DriverLicense(
        firstName = "MICHAEL",
        middleName = "JOHN",
        lastName = "SAMPLE",
        sex = "M",
        licenseNumber = "T64235789",
        birthDate = birth,
        issueDate = issue,
        expiryDate = expiry,
        address = "2300 WEST BROAD STREET, RICHMOND, VA 232690000",
        issuer = "VA",
        country = "USA",
    )

    @Test
    fun `the sentence names the type and the name, then the format, in English`() {
        assertEquals(
            "Driver's license, Michael Sample, PDF417 code",
            contentDescriptionFor(resources, license, BarcodeFormatName.PDF417),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish`() {
        assertEquals(
            "Licencia de conducir, Michael Sample, código PDF417",
            contentDescriptionFor(resources, license, BarcodeFormatName.PDF417),
        )
    }

    @Test
    fun `the sentence never speaks a number, a date, the sex or the address`() {
        val sentence = contentDescriptionFor(resources, license, BarcodeFormatName.PDF417)

        listOf("T64235789", "1991", "2017", "2025", "BROAD", "VA").forEach { assertFalse(sentence.contains(it), sentence) }
    }

    @Test
    fun `a license with only one name still reads well`() {
        assertEquals(
            "Driver's license, Sample, PDF417 code",
            contentDescriptionFor(resources, ScannedContent.DriverLicense(lastName = "SAMPLE"), BarcodeFormatName.PDF417),
        )
    }

    @Test
    fun `the details are one labelled line per field`() {
        val locale = Locale.US

        assertEquals(
            listOf(
                "Format: PDF417 code",
                "Last name: Sample",
                "First name: Michael",
                "Middle name: John",
                "Sex: M",
                "License number: T64235789",
                "Date of birth: ${formatGs1Date(birth, locale)}",
                "Issue date: ${formatGs1Date(issue, locale)}",
                "Expiration date: ${formatGs1Date(expiry, locale)}",
                "Address: 2300 WEST BROAD STREET, RICHMOND, VA 232690000",
                "State or province: VA",
                "Country: USA",
            ),
            detailLinesFor(resources, license, BarcodeFormatName.PDF417),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the details are labelled in Spanish and skip missing fields`() {
        val locale = Locale("es")
        val partial = ScannedContent.DriverLicense(lastName = "SAMPLE", firstName = "MICHAEL", birthDate = birth)

        assertEquals(
            listOf(
                "Formato: Código PDF417",
                "Apellido: Sample",
                "Nombre: Michael",
                "Fecha de nacimiento: ${formatGs1Date(birth, locale)}",
            ),
            detailLinesFor(resources, partial, BarcodeFormatName.PDF417),
        )
    }

    @Test
    fun `Copy is marked sensitive and carries the dates in numeric form`() {
        val lines = detailLinesFor(resources, license, BarcodeFormatName.PDF417)
        val copied = copyableResult(resources, contentDescriptionFor(resources, license, BarcodeFormatName.PDF417), lines, license, "raw")

        assertTrue(copied.sensitive)
        assertTrue(copied.text.contains("Date of birth: 06/22/1991"), copied.text)
    }

    @Test
    fun `a license gives the host no typed field`() {
        assertEquals(null, scanDniOf(license))
    }
}
