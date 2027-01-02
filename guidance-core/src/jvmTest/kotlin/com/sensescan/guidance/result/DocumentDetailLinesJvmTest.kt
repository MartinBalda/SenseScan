package com.sensescan.guidance.result

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The literal dates and invoice amounts of the document detail lines, copied from
 * `ArcaInvoiceResultTest`, `ChileTaxStampResultTest`, `SpainInvoiceResultTest` and `CopyNumericDatesTest`
 * in `:ui-android`. Month names and separators are JDK locale data, which Android shares, so they are
 * pinned on the JVM only. Robolectric's `es` has no region, hence `("es", "")`. The numeric patterns are
 * the ones Android's `getBestDateTimePattern(locale, "ddMMyyyy")` gives for en-US and es-AR.
 */
class DocumentDetailLinesJvmTest {

    private val today = Gs1Date(2026, 11, 25)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", ""), today)
    private val argentina = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", "AR"), today)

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
    private val product = ScannedContent.Gs1Product(gtin = "07790001000012", expiry = Gs1Date(2020, 4, 3), bestBefore = Gs1Date(2099, 12, 31), batch = "L1")

    @Test
    fun `invoice amounts keep their separators in English and Spanish`() {
        assertEquals("Amount: 12,100 US dollars", arcaInvoiceDetailLines(english, arca)[2])
        val pesos = arca.copy(amount = "1234567.5", currency = "PES")
        assertTrue(arcaInvoiceDetailLines(spanish, pesos).contains("Monto: 1.234.567,50 pesos"))
        assertTrue(arcaInvoiceDetailLines(english, pesos).contains("Amount: 1,234,567.50 pesos"))
        val receipt = ScannedContent.ChileTaxStamp(
            issuerRut = "97975000-5",
            documentType = "39",
            folio = "27",
            date = Gs1Date(2024, 9, 8),
            amount = "502946",
            firstItem = "Cajon AFECTO",
        )
        assertEquals("Amount: 502,946 Chilean pesos", chileTaxStampDetailLines(english, receipt)[4])
        val spain = ScannedContent.SpainInvoice(
            issuerNif = "89890001K",
            invoiceNumber = "12345678-G33",
            date = Gs1Date(2024, 9, 1),
            amount = "241.40",
            url = "https://example.es/",
        )
        assertEquals("Amount: 241.40 euros", spainInvoiceDetailLines(english, spain)[3])
    }

    @Test
    fun `the screen keeps the long and medium dates`() {
        assertEquals("Date: October 13, 2020", arcaInvoiceDetailLines(english, arca)[0])
        assertEquals("Fecha: 13 de octubre de 2020", arcaInvoiceDetailLines(spanish, arca)[0])
        assertTrue(contactDetailLines(english, ScannedContent.Contact(name = "Ana", birthday = "1990-02-01")).contains("Birthday: Feb 1, 1990"))
        assertTrue(gs1ProductDetailLines(english, product).contains("Best before: December 31, 2099"))
    }

    @Test
    fun `a numeric date pattern replaces every date and keeps the expired mark`() {
        val lines = gs1ProductDetailLines(english, product, datePattern = "MM/dd/yyyy")
        assertEquals(listOf("Product code: 07790001000012", "Expires: 04/03/2020, expired", "Best before: 12/31/2099", "Batch: L1"), lines)
        assertTrue(contactDetailLines(english, ScannedContent.Contact(name = "Ana", birthday = "1990-02-01"), "MM/dd/yyyy").contains("Birthday: 02/01/1990"))
        assertTrue(gs1ProductDetailLines(argentina, product, datePattern = "dd/MM/yyyy").contains("Vence: 03/04/2020, vencido"))
        assertTrue(contactDetailLines(argentina, ScannedContent.Contact(name = "Ana", birthday = "1990-02-01"), "dd/MM/yyyy").contains("Cumpleaños: 01/02/1990"))
    }
}
