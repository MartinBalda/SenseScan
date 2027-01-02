package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The literal dates and invoice amounts of the whole result sentence, copied from
 * `ScannedContentWordingTest`, `ArcaInvoiceResultTest`, `ChileTaxStampResultTest`, `SpainInvoiceResultTest`
 * and `ScannedContentWordingTest` in `:ui-android`. Month names and separators are JDK locale data, which
 * Android shares, so they are pinned on the JVM only. Robolectric's `es` has no region, hence `("es", "")`.
 */
class ContentDescriptionJvmTest {

    private val today = Gs1Date(2026, 11, 25)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", ""), today)

    private val arca = ScannedContent.ArcaInvoice(
        date = Gs1Date(2020, 10, 13),
        issuerCuit = "30000000007",
        amount = "12100",
        currency = "DOL",
        pointOfSale = "10",
        voucherType = "1",
        voucherNumber = "94",
        url = "https://www.arca.gob.ar/fe/qr/?p=abc",
    )
    private val receipt = ScannedContent.ChileTaxStamp(
        issuerRut = "97975000-5",
        documentType = "39",
        folio = "27",
        date = Gs1Date(2024, 9, 8),
        amount = "502946",
        firstItem = "Cajon AFECTO",
    )
    private val spain = ScannedContent.SpainInvoice(
        issuerNif = "89890001K",
        invoiceNumber = "12345678-G33",
        date = Gs1Date(2024, 9, 1),
        amount = "241.40",
        url = "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K",
    )

    @Test
    fun `ARCA invoice sentences in English and Spanish`() {
        assertEquals(
            "Electronic invoice, October 13, 2020, total 12,100 US dollars, issuer CUIT 30-00000000-7, QR code",
            contentDescriptionFor(english, arca, BarcodeFormat.QR_CODE),
        )
        assertEquals(
            "Factura electrónica, 13 de octubre de 2020, total 1.500,50 pesos, CUIT del emisor 30-00000000-7, código QR",
            contentDescriptionFor(spanish, arca.copy(amount = "1500.50", currency = "PES"), BarcodeFormat.QR_CODE),
        )
    }

    @Test
    fun `Chilean receipt sentences in English and Spanish`() {
        assertEquals(
            "Chilean electronic receipt, September 8, 2024, total 502,946 Chilean pesos, issuer RUT 97975000-5, PDF417 code",
            contentDescriptionFor(english, receipt, BarcodeFormat.PDF417),
        )
        assertEquals(
            "Boleta electrónica chilena, 8 de septiembre de 2024, total 502.946 pesos chilenos, RUT del emisor 97975000-5, código PDF417",
            contentDescriptionFor(spanish, receipt, BarcodeFormat.PDF417),
        )
    }

    @Test
    fun `Spanish invoice sentences in English and Spanish`() {
        assertEquals(
            "Spanish invoice, September 1, 2024, total 241.40 euros, issuer NIF 89890001K, QR code",
            contentDescriptionFor(english, spain, BarcodeFormat.QR_CODE),
        )
        assertEquals(
            "Factura española, 1 de septiembre de 2024, total 241,40 euros, NIF del emisor 89890001K, código QR",
            contentDescriptionFor(spanish, spain, BarcodeFormat.QR_CODE),
        )
    }

    @Test
    fun `GS1 product sentences with dates in English and Spanish`() {
        assertEquals(
            "Product, expired on January 1, 2020, QR code",
            contentDescriptionFor(english, ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2020, 1, 1)), BarcodeFormat.QR_CODE),
        )
        assertEquals(
            "Producto, vence el 31 de agosto de 2027, lote L2309A, código Data Matrix",
            contentDescriptionFor(
                spanish,
                ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2027, 8, 31), batch = "L2309A"),
                BarcodeFormat.DATA_MATRIX,
            ),
        )
    }

    @Test
    fun `EMV payment sentences with named currencies`() {
        assertEquals(
            "Payment to Corner Store, Springfield for 42.50 US dollars, QR code",
            contentDescriptionFor(
                english,
                ScannedContent.Payment(merchantName = "Corner Store", city = "Springfield", amount = "42.50", currencyCode = "840"),
                BarcodeFormat.QR_CODE,
            ),
        )
        assertEquals(
            "Pago Pix a Padaria Central, Sao Paulo por 25,50 reales, código QR",
            contentDescriptionFor(
                spanish,
                ScannedContent.Payment(merchantName = "Padaria Central", city = "Sao Paulo", amount = "25.50", currencyCode = "986", pix = true),
                BarcodeFormat.QR_CODE,
            ),
        )
    }
}
