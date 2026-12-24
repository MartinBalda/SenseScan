package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The announcement, details and Copy of binary data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BinaryDataResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources
    private val ticket = ScannedContent.BinaryData(transportTicket = true)
    private val other = ScannedContent.BinaryData(transportTicket = false)

    @Test
    fun `the sentence says what it is and that it cannot be read as text, in English`() {
        assertEquals("Transport ticket; its data cannot be read as text, Aztec code", contentDescriptionFor(resources, ticket, BarcodeFormatName.AZTEC))
        assertEquals("Binary data that cannot be read as text, QR code", contentDescriptionFor(resources, other, BarcodeFormatName.QR_CODE))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish`() {
        assertEquals("Boleto de transporte; sus datos no se pueden leer como texto, código Aztec", contentDescriptionFor(resources, ticket, BarcodeFormatName.AZTEC))
        assertEquals("Datos binarios que no se pueden leer como texto, código QR", contentDescriptionFor(resources, other, BarcodeFormatName.QR_CODE))
    }

    @Test
    fun `the details hold only the format`() {
        assertEquals(listOf("Format: Aztec code"), detailLinesFor(resources, ticket, BarcodeFormatName.AZTEC))
    }

    @Test
    fun `Copy is marked sensitive and never carries the raw value`() {
        val lines = detailLinesFor(resources, ticket, BarcodeFormatName.AZTEC)
        val copied = copyableResult(resources, contentDescriptionFor(resources, ticket, BarcodeFormatName.AZTEC), lines, ticket, "#UT02\u0001\u0002secret")

        assertTrue(copied.sensitive)
        assertFalse(copied.text.contains("#UT02") || copied.text.contains("secret"), copied.text)
    }
}
