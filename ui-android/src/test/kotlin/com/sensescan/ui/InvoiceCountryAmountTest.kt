package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatInvoiceAmount
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 1.5.2 I4b: in Spanish an invoice total uses the separators of the invoice's own country (the phones
 * run es-US, but an Argentine invoice prints "36.856,37"). Other payment amounts and English keep the app locale.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InvoiceCountryAmountTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources
    private val date = Gs1Date(2024, 9, 8)

    private val arca = ScannedContent.ArcaInvoice(date, "30000000007", "1234567.5", "PES", "10", "1", "94", "https://www.afip.gob.ar/fe/qr/?p=e30=")
    private val spain = ScannedContent.SpainInvoice("89890001K", "12345678-G33", date, "1234.56", "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K")
    private val chile = ScannedContent.ChileTaxStamp("97975000-5", "39", "27", date, "502946", "Cajon AFECTO")
    private val swiss = ScannedContent.SwissQrBill("Robert Schneider AG", "CH4431999123000889012", "1949.75", "CHF", null, null)
    private val epc = ScannedContent.EpcPayment("Red Cross Sample", "DE89370400440532013000", "1234.56", "EUR", null)

    private fun both(content: ScannedContent): List<String> = listOf(
        contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        detailLinesFor(resources, content, BarcodeFormatName.QR_CODE).joinToString("\n"),
    )

    private fun assertAll(expected: String, content: ScannedContent) =
        both(content).forEach { assertTrue(it.contains(expected), "expected <$expected> in <$it>") }

    @Config(qualifiers = "es-rUS")
    @Test
    fun `an ARCA amount keeps Argentine separators under es-US`() = assertAll("1.234.567,50 pesos", arca)

    @Config(qualifiers = "es")
    @Test
    fun `an ARCA amount keeps Argentine separators under es`() = assertAll("1.234.567,50 pesos", arca)

    @Config(qualifiers = "es-rAR")
    @Test
    fun `an ARCA amount keeps Argentine separators under es-AR`() = assertAll("1.234.567,50 pesos", arca)

    @Config(qualifiers = "es-rUS")
    @Test
    fun `a Spanish invoice amount uses dot grouping and a decimal comma under es-US`() = assertAll("1.234,56 euros", spain)

    @Config(qualifiers = "es-rUS")
    @Test
    fun `a Chilean amount uses dot grouping under es-US`() = assertAll("502.946 pesos chilenos", chile)

    @Config(qualifiers = "es-rUS")
    @Test
    fun `Swiss and EPC amounts keep the app locale under es-US`() {
        val us = Locale("es", "US")
        assertAll("${formatInvoiceAmount("1949.75", us)} francos suizos", swiss)
        assertAll("${formatInvoiceAmount("1234.56", us)} euros", epc)
    }

    @Config(qualifiers = "en")
    @Test
    fun `English keeps the app locale for an ARCA amount`() = assertAll("1,234,567.50 pesos", arca)
}
