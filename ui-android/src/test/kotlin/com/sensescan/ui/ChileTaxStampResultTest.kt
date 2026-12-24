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

/** The announcement and details of a Chilean electronic stamp. Synthetic values. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChileTaxStampResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val date = Gs1Date(2024, 9, 8)

    private val receipt = ScannedContent.ChileTaxStamp(
        issuerRut = "97975000-5",
        documentType = "39",
        folio = "27",
        date = date,
        amount = "502946",
        firstItem = "Cajon AFECTO",
    )

    @Test
    fun `a receipt is announced with its date, total and issuer in English`() {
        assertEquals(
            "Chilean electronic receipt, ${formatGs1Date(date, Locale.US)}, total 502,946 Chilean pesos, issuer RUT 97975000-5, PDF417 code",
            contentDescriptionFor(resources, receipt, BarcodeFormatName.PDF417),
        )
    }

    @Test
    fun `an invoice and any other document type are named accordingly`() {
        assertEquals(
            true,
            contentDescriptionFor(resources, receipt.copy(documentType = "33"), BarcodeFormatName.PDF417)
                .startsWith("Chilean electronic invoice, "),
        )
        assertEquals(
            true,
            contentDescriptionFor(resources, receipt.copy(documentType = "61"), BarcodeFormatName.PDF417)
                .startsWith("Chilean electronic tax document, "),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentences are in Spanish`() {
        val locale = Locale("es")

        assertEquals(
            "Boleta electrónica chilena, ${formatGs1Date(date, locale)}, total 502.946 pesos chilenos, RUT del emisor 97975000-5, código PDF417",
            contentDescriptionFor(resources, receipt, BarcodeFormatName.PDF417),
        )
        assertEquals(
            true,
            contentDescriptionFor(resources, receipt.copy(documentType = "33"), BarcodeFormatName.PDF417).startsWith("Factura electrónica chilena, "),
        )
        assertEquals(
            true,
            contentDescriptionFor(resources, receipt.copy(documentType = "61"), BarcodeFormatName.PDF417)
                .startsWith("Documento tributario electrónico chileno, "),
        )
    }

    @Test
    fun `the details are labelled and never hold the receiver`() {
        val lines = detailLinesFor(resources, receipt, BarcodeFormatName.PDF417)

        assertEquals(
            listOf(
                "Format: PDF417 code",
                "Date: ${formatGs1Date(date, Locale.US)}",
                "Issuer RUT: 97975000-5",
                "Document type: 39",
                "Folio: 27",
                "Amount: 502,946 Chilean pesos",
                "Item: Cajon AFECTO",
            ),
            lines,
        )
        assertFalse(lines.any { it.contains("8414240") })
    }
}
