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
import kotlin.test.assertNotNull

/** The announcement, details and link of a Spanish invoice verification QR. Synthetic values. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpainInvoiceResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val date = Gs1Date(2024, 9, 1)
    private val url = "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K&numserie=1&fecha=01-09-2024&importe=241.40"

    private val invoice = ScannedContent.SpainInvoice(
        issuerNif = "89890001K",
        invoiceNumber = "12345678-G33",
        date = date,
        amount = "241.40",
        url = url,
    )

    @Test
    fun `the sentence names the invoice, date, total and issuer NIF in English`() {
        assertEquals(
            "Spanish invoice, ${formatGs1Date(date, Locale.US)}, total 241.40 euros, issuer NIF 89890001K, QR code",
            contentDescriptionFor(resources, invoice, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish`() {
        assertEquals(
            "Factura española, ${formatGs1Date(date, Locale("es"))}, total 241,40 euros, NIF del emisor 89890001K, código QR",
            contentDescriptionFor(resources, invoice, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `the details are labelled`() {
        assertEquals(
            listOf(
                "Format: QR code",
                "Date: ${formatGs1Date(date, Locale.US)}",
                "Issuer NIF: 89890001K",
                "Invoice number: 12345678-G33",
                "Amount: 241.40 euros",
                "Address: $url",
            ),
            detailLinesFor(resources, invoice, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `the copied date is numeric`() {
        val lines = detailLinesFor(resources, invoice, BarcodeFormatName.QR_CODE)
        val copied = copyableResult(resources, contentDescriptionFor(resources, invoice, BarcodeFormatName.QR_CODE), lines, invoice, url)

        assertEquals(true, copied.text.contains("Date: 09/01/2024"), copied.text)
    }

    @Test
    fun `the invoice keeps an Open link action`() {
        val link = assertNotNull(ContentActions.invoiceLinkAsWebLink(invoice))

        assertEquals("www2.agenciatributaria.gob.es", link.host)
    }
}
