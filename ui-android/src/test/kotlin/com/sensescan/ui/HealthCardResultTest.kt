package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.ScannedContent.HealthCardIssuer
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The announcement, details and Copy of an Ontario or Quebec health card. All values are synthetic. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HealthCardResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val birth = Gs1Date(1990, 1, 2)
    private val issue = Gs1Date(2020, 3, 4)
    private val expiry = Gs1Date(2025, 1, 2)

    private val ontario = ScannedContent.HealthCard(
        issuer = HealthCardIssuer.ONTARIO,
        name = "ANA PEREZ",
        healthNumber = "1234-567-897-XY",
        cardNumber = "AB1234567",
        birthDate = birth,
        issueDate = issue,
        expiryDate = expiry,
    )

    private val quebec = ScannedContent.HealthCard(
        issuer = HealthCardIssuer.QUEBEC,
        name = "ANA PEREZ",
        healthNumber = "PERA 9001 0212",
        sex = "F",
        birthDate = birth,
        expiryDate = Gs1Date(2027, 10, 31),
    )

    @Test
    fun `the sentence names the province's card and the name, then the format, in English`() {
        assertEquals("Ontario health card, Ana Perez, PDF417 code", contentDescriptionFor(resources, ontario, BarcodeFormatName.PDF417))
        assertEquals("Quebec health card, Ana Perez, PDF417 code", contentDescriptionFor(resources, quebec, BarcodeFormatName.PDF417))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish`() {
        assertEquals("Tarjeta de salud de Ontario, Ana Perez, código PDF417", contentDescriptionFor(resources, ontario, BarcodeFormatName.PDF417))
        assertEquals("Tarjeta de salud de Quebec, Ana Perez, código PDF417", contentDescriptionFor(resources, quebec, BarcodeFormatName.PDF417))
    }

    @Test
    fun `the sentence never speaks a number, a date or the sex`() {
        listOf(ontario, quebec).forEach { card ->
            val sentence = contentDescriptionFor(resources, card, BarcodeFormatName.PDF417)
            listOf("1234", "PERA", "AB1234567", "1990", "2020", "2025", "2027", ", F").forEach { assertFalse(sentence.contains(it), sentence) }
        }
    }

    @Test
    fun `the details are one labelled line per field`() {
        val locale = Locale.US

        assertEquals(
            listOf(
                "Format: PDF417 code",
                "Name: Ana Perez",
                "Health number: 1234-567-897-XY",
                "Card number: AB1234567",
                "Date of birth: ${formatGs1Date(birth, locale)}",
                "Issue date: ${formatGs1Date(issue, locale)}",
                "Expiration date: ${formatGs1Date(expiry, locale)}",
                "Province: Ontario",
            ),
            detailLinesFor(resources, ontario, BarcodeFormatName.PDF417),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the details are labelled in Spanish and skip missing fields`() {
        val locale = Locale("es")

        assertEquals(
            listOf(
                "Formato: Código PDF417",
                "Nombre: Ana Perez",
                "Número de salud: PERA 9001 0212",
                "Sexo: F",
                "Fecha de nacimiento: ${formatGs1Date(birth, locale)}",
                "Fecha de vencimiento: ${formatGs1Date(Gs1Date(2027, 10, 31), locale)}",
                "Provincia: Quebec",
            ),
            detailLinesFor(resources, quebec, BarcodeFormatName.PDF417),
        )
    }

    @Test
    fun `Copy is marked sensitive and carries the dates in numeric form`() {
        val lines = detailLinesFor(resources, ontario, BarcodeFormatName.PDF417)
        val copied = copyableResult(resources, contentDescriptionFor(resources, ontario, BarcodeFormatName.PDF417), lines, ontario, "raw")

        assertTrue(copied.sensitive)
        assertTrue(copied.text.contains("Date of birth: 01/02/1990"), copied.text)
    }

    @Test
    fun `a health card gives the host no typed field`() {
        assertNull(scanDniOf(ontario))
    }
}
