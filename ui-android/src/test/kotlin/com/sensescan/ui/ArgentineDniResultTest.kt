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

/**
 * The announcement and the labelled detail lines of a current Argentine DNI, under
 * Robolectric with the real `values` / `values-es` resources. All values are synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArgentineDniResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val birth = Gs1Date(1990, 2, 1)
    private val issue = Gs1Date(2020, 4, 3)

    private val dni = ScannedContent.ArgentineDni(
        procedureNumber = "00000000001",
        surnames = "PEREZ GOMEZ",
        givenNames = "ANA LUCIA",
        sex = "F",
        documentNumber = "10000001",
        copyLetter = "A",
        birthDate = birth,
        issueDate = issue,
        cuilFragment = "123",
    )

    @Test
    fun `the sentence names the type and the names as read, then the format, in English`() {
        assertEquals(
            "Argentine DNI, Perez Gomez Ana Lucia, PDF417 code",
            contentDescriptionFor(resources, dni, BarcodeFormatName.PDF417),
        )
    }

    @Test
    @Config(sdk = [35], qualifiers = "es")
    fun `the sentence is in Spanish`() {
        assertEquals(
            "DNI argentino, Perez Gomez Ana Lucia, código PDF417",
            contentDescriptionFor(resources, dni, BarcodeFormatName.PDF417),
        )
    }

    @Test
    fun `the sentence never speaks a number, a date, the sex or the CUIL fragment`() {
        val sentence = contentDescriptionFor(resources, dni, BarcodeFormatName.PDF417)

        listOf("10000001", "00000000001", "1990", "2020", "123").forEach { assertFalse(sentence.contains(it), sentence) }
    }

    @Test
    fun `the details are one labelled line per field, in order, with dates in the app language`() {
        val locale = Locale.US

        assertEquals(
            listOf(
                "Format: PDF417 code",
                "Procedure number: 00000000001",
                "Surnames: Perez Gomez",
                "Given names: Ana Lucia",
                "Sex: F",
                "Document number: 10000001",
                "Copy: A",
                "Date of birth: ${formatGs1Date(birth, locale)}",
                "Issue date: ${formatGs1Date(issue, locale)}",
            ),
            detailLinesFor(resources, dni, BarcodeFormatName.PDF417),
        )
    }

    @Test
    @Config(sdk = [35], qualifiers = "es")
    fun `the details are labelled in Spanish`() {
        val locale = Locale("es")

        assertEquals(
            listOf(
                "Formato: Código PDF417",
                "Número de trámite: 00000000001",
                "Apellidos: Perez Gomez",
                "Nombres: Ana Lucia",
                "Sexo: F",
                "Número de documento: 10000001",
                "Ejemplar: A",
                "Fecha de nacimiento: ${formatGs1Date(birth, locale)}",
                "Fecha de emisión: ${formatGs1Date(issue, locale)}",
            ),
            detailLinesFor(resources, dni, BarcodeFormatName.PDF417),
        )
    }

    @Test
    fun `the CUIL fragment is not shown`() {
        val lines = detailLinesFor(resources, dni, BarcodeFormatName.PDF417)

        assertFalse(lines.any { it.contains("123") || it.contains("CUIL") }, "$lines")
    }
}
