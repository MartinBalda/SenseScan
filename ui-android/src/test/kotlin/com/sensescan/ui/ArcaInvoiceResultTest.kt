package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.content.parseArcaInvoice
import java.util.Base64
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The announcement, details and link of an ARCA electronic invoice. Synthetic values. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArcaInvoiceResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val date = Gs1Date(2020, 10, 13)
    private val url = "https://www.arca.gob.ar/fe/qr/?p=abc"

    private val officialUrl =
        "https://www.afip.gob.ar/fe/qr/?p=eyJ2ZXIiOjEsImZlY2hhIjoiMjAyMC0xMC0xMyIsImN1aXQiOjMwMDAwMDAwMDA3LCJwdG9WdGEiOjEwLCJ0aXBvQ21wIjoxLCJucm9DbXAiOjk0LCJpbXBvcnRlIjoxMjEwMCwibW9uZWRhIjoiRE9MIiwiY3R6Ijo2NSwidGlwb0RvY1JlYyI6ODAsIm5yb0RvY1JlYyI6MjAwMDAwMDAwMDEsInRpcG9Db2RBdXQiOiJFIiwiY29kQXV0Ijo3MDQxNzA1NDM2NzQ3Nn0="

    private val invoice = ScannedContent.ArcaInvoice(
        date = date,
        issuerCuit = "30000000007",
        amount = "12100",
        currency = "DOL",
        pointOfSale = "10",
        voucherType = "1",
        voucherNumber = "94",
        url = url,
    )

    @Test
    fun `the sentence names the invoice, date, total with currency and issuer, in English`() {
        val locale = Locale.US

        assertEquals(
            "Electronic invoice, ${formatGs1Date(date, locale)}, total 12,100 US dollars, issuer CUIT 30-00000000-7, QR code",
            contentDescriptionFor(resources, invoice, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish, with the amount in the local decimal form`() {
        val pesos = invoice.copy(amount = "1500.50", currency = "PES")

        assertEquals(
            "Factura electrónica, ${formatGs1Date(date, Locale("es"))}, total 1.500,50 pesos, CUIT del emisor 30-00000000-7, código QR",
            contentDescriptionFor(resources, pesos, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `another currency shows its code`() {
        assertTrue(
            contentDescriptionFor(resources, invoice.copy(currency = "060"), BarcodeFormatName.QR_CODE).contains("total 12,100 060"),
        )
    }

    @Test
    fun `the details are labelled and never hold the receiver`() {
        val locale = Locale.US
        val lines = detailLinesFor(resources, invoice, BarcodeFormatName.QR_CODE)

        assertEquals(
            listOf(
                "Format: QR code",
                "Date: ${formatGs1Date(date, locale)}",
                "Issuer CUIT: 30-00000000-7",
                "Amount: 12,100 US dollars",
                "Voucher type: Invoice A",
                "Point of sale: 10",
                "Number: 94",
                "Address: www.arca.gob.ar",
            ),
            lines,
        )
        assertFalse(lines.any { it.contains("20000000001") })
    }

    @Test
    fun `neither the screen lines nor the copied text carry the address, so the receiver document stays out`() {
        val real = assertNotNull(parseArcaInvoice(officialUrl))
        val lines = detailLinesFor(resources, real, BarcodeFormatName.QR_CODE)
        val description = contentDescriptionFor(resources, real, BarcodeFormatName.QR_CODE)
        val copied = copyableResult(resources, description, lines, real, officialUrl)

        (lines + description + copied.text).forEach { text ->
            assertFalse(text.contains("?p="), text)
            assertFalse(text.contains("20000000001"), text)
            Regex("[A-Za-z0-9+/=_-]{16,}").findAll(text).forEach { token ->
                val decoded = runCatching { String(Base64.getMimeDecoder().decode(token.value)) }.getOrDefault("")
                assertFalse(decoded.contains("20000000001"), token.value)
            }
        }
    }

    @Test
    fun `the copied date is numeric and the clip is not sensitive`() {
        val lines = detailLinesFor(resources, invoice, BarcodeFormatName.QR_CODE)
        val copied = copyableResult(resources, contentDescriptionFor(resources, invoice, BarcodeFormatName.QR_CODE), lines, invoice, url)

        assertTrue(copied.text.contains("Date: 10/13/2020"), copied.text)
        assertFalse(copied.sensitive)
    }

    @Test
    fun `the invoice keeps an Open link action through its address`() {
        val link = assertNotNull(ContentActions.invoiceLinkAsWebLink(invoice))

        assertEquals("www.arca.gob.ar", link.host)
        assertEquals(url, link.url)
    }

    @Test
    fun `the voucher type is named from its code, in English`() {
        val expected = mapOf(
            "1" to "Invoice A", "2" to "Debit note A", "3" to "Credit note A", "4" to "Receipt A",
            "6" to "Invoice B", "7" to "Debit note B", "8" to "Credit note B", "9" to "Receipt B",
            "11" to "Invoice C", "12" to "Debit note C", "13" to "Credit note C", "15" to "Receipt C",
            "19" to "Export invoice E", "20" to "Debit note E", "21" to "Credit note E",
            "51" to "Invoice M", "52" to "Debit note M", "53" to "Credit note M", "54" to "Receipt M",
            "201" to "Electronic credit invoice for SMEs A",
            "202" to "Debit note for electronic credit invoice for SMEs A",
            "203" to "Credit note for electronic credit invoice for SMEs A",
            "206" to "Electronic credit invoice for SMEs B",
            "211" to "Electronic credit invoice for SMEs C",
            "213" to "Credit note for electronic credit invoice for SMEs C",
        )
        expected.forEach { (code, name) -> assertEquals(name, arcaVoucherTypeText(resources, code), code) }
    }

    @Test
    fun `an unknown voucher type code is shown as it is`() {
        assertEquals("999", arcaVoucherTypeText(resources, "999"))
        assertTrue(detailLinesFor(resources, invoice.copy(voucherType = "999"), BarcodeFormatName.QR_CODE).contains("Voucher type: 999"))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the voucher type is named in Spanish and shown in the details`() {
        assertEquals("Factura B", arcaVoucherTypeText(resources, "6"))
        assertEquals("Nota de crédito A", arcaVoucherTypeText(resources, "3"))
        assertEquals("Factura de crédito electrónica MiPyME B", arcaVoucherTypeText(resources, "206"))
        assertEquals("777", arcaVoucherTypeText(resources, "777"))
        assertTrue(detailLinesFor(resources, invoice.copy(voucherType = "6"), BarcodeFormatName.QR_CODE).contains("Tipo de comprobante: Factura B"))
    }

    @Config(qualifiers = "es")
    @Test
    fun `a Spanish pesos total reaches the sentence and the details grouped with a decimal comma`() {
        val pesos = invoice.copy(amount = "1234567.5", currency = "PES")

        assertTrue(contentDescriptionFor(resources, pesos, BarcodeFormatName.QR_CODE).contains("total 1.234.567,50 pesos"))
        assertTrue(detailLinesFor(resources, pesos, BarcodeFormatName.QR_CODE).contains("Monto: 1.234.567,50 pesos"))
    }

    @Test
    fun `an English pesos total is grouped with commas in the sentence and the details`() {
        val pesos = invoice.copy(amount = "1234567.5", currency = "PES")

        assertTrue(contentDescriptionFor(resources, pesos, BarcodeFormatName.QR_CODE).contains("total 1,234,567.50 pesos"))
        assertTrue(detailLinesFor(resources, pesos, BarcodeFormatName.QR_CODE).contains("Amount: 1,234,567.50 pesos"))
    }
}
