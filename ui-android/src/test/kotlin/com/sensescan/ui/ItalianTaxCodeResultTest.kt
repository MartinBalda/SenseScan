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

/** The announcement, details and Copy of an Italian tax code. The code is synthetic. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ItalianTaxCodeResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val birth = Gs1Date(1980, 1, 1)
    private val taxCode = ScannedContent.ItalianTaxCode(code = "RSSMRA80A01H501U", birthDate = birth, sex = "M")

    @Test
    fun `the sentence names the type and the format, with no serial-number note, in English`() {
        assertEquals("Italian tax code, Code 39 barcode", contentDescriptionFor(resources, taxCode, BarcodeFormatName.CODE_39))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish`() {
        assertEquals("Código fiscal italiano, código de barras Code 39", contentDescriptionFor(resources, taxCode, BarcodeFormatName.CODE_39))
    }

    @Test
    fun `the sentence never speaks the code, the date or the sex`() {
        val sentence = contentDescriptionFor(resources, taxCode, BarcodeFormatName.CODE_39)

        listOf("RSSMRA", "1980", "serial").forEach { assertFalse(sentence.contains(it), sentence) }
    }

    @Test
    fun `the details are the code, the birth date and the sex`() {
        assertEquals(
            listOf(
                "Format: Code 39 barcode",
                "Tax code: RSSMRA80A01H501U",
                "Date of birth: ${formatGs1Date(birth, Locale.US)}",
                "Sex: M",
            ),
            detailLinesFor(resources, taxCode, BarcodeFormatName.CODE_39),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the details are labelled in Spanish`() {
        assertEquals(
            listOf(
                "Formato: Código de barras Code 39",
                "Código fiscal: RSSMRA80A01H501U",
                "Fecha de nacimiento: ${formatGs1Date(birth, Locale("es"))}",
                "Sexo: M",
            ),
            detailLinesFor(resources, taxCode, BarcodeFormatName.CODE_39),
        )
    }

    @Test
    fun `Copy is marked sensitive and carries the date in numeric form`() {
        val lines = detailLinesFor(resources, taxCode, BarcodeFormatName.CODE_39)
        val copied = copyableResult(resources, contentDescriptionFor(resources, taxCode, BarcodeFormatName.CODE_39), lines, taxCode, "raw")

        assertTrue(copied.sensitive)
        assertTrue(copied.text.contains("Date of birth: 01/01/1980"), copied.text)
    }
}
