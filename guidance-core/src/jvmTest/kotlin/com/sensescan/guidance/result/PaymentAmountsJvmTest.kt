package com.sensescan.guidance.result

import com.sensescan.guidance.content.CryptoNetwork
import com.sensescan.guidance.content.CryptoRequest
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The literal amounts Android announces, copied from `InvoiceAmountTextTest`,
 * `InvoiceCountryAmountTest`, `UpiResultTest`, `PagoPaResultTest` and `CryptoResultTest`.
 * Separators are JDK locale data, which Android shares, so they are pinned on the JVM only.
 */
class PaymentAmountsJvmTest {

    private val today = Gs1Date(2026, 11, 25)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", ""), today)
    private val spanishUs = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", "US"), today)
    private val date = Gs1Date(2024, 9, 8)

    private val arca = ScannedContent.ArcaInvoice(date, "30000000007", "1234567.5", "PES", "10", "1", "94", "https://www.afip.gob.ar/fe/qr/?p=e30=")
    private val chile = ScannedContent.ChileTaxStamp("97975000-5", "39", "27", date, "502946", "Cajon AFECTO")

    private fun countryAmount(wording: ResultWording, content: ScannedContent, amount: String, currency: String) =
        invoiceAmountText(wording, amount, currency, invoiceAmountLocale(wording, content))

    @Test
    fun `English groups thousands and pads decimals`() {
        assertEquals("12,100 pesos", invoiceAmountText(english, "12100", "PES"))
        assertEquals("1,234,567.50 pesos", invoiceAmountText(english, "1234567.5", "PES"))
        assertEquals("999.90 pesos", invoiceAmountText(english, "999.9", "PES"))
    }

    @Test
    fun `Spanish groups thousands with dots`() {
        assertEquals("1.500,50 dólares estadounidenses", invoiceAmountText(spanish, "1500.50", "DOL"))
        assertEquals("1.234.567,50 pesos", invoiceAmountText(spanish, "1234567.5", "PES"))
        assertEquals("12.100 pesos", invoiceAmountText(spanish, "12100", "PES"))
    }

    @Test
    fun `invoices keep their country separators under es-US and English keeps its own`() {
        assertEquals("1.234.567,50 pesos", countryAmount(spanishUs, arca, "1234567.5", "PES"))
        assertEquals("502.946 pesos chilenos", countryAmount(spanishUs, chile, "502946", "CLP"))
        assertEquals("1,234,567.50 pesos", countryAmount(english, arca, "1234567.5", "PES"))
    }

    @Test
    fun `UPI pagoPA and crypto amounts in English and Spanish`() {
        val upi = ScannedContent.UpiPayment(payeeName = "Chai Point", amount = "120.50", currency = "INR", note = null)
        val pagoPa = ScannedContent.PagoPaNotice(noticeCode = "301000000000012345", creditorTaxCode = "80012345678", amount = "99.99")
        val btc = ScannedContent.CryptoPayment(
            network = CryptoNetwork.BITCOIN,
            request = CryptoRequest.PAYMENT,
            address = null,
            addressValid = true,
            amount = "0.001",
            label = null,
            message = null,
            requestHost = null,
        )
        assertEquals("120.50 Indian rupees", upiAmountText(english, upi))
        assertEquals("120,50 rupias indias", upiAmountText(spanish, upi))
        assertEquals("99.99 euros", pagoPaAmountText(english, pagoPa))
        assertEquals("99,99 euros", pagoPaAmountText(spanish, pagoPa))
        assertEquals("0.001 BTC", cryptoAmountText(english, btc))
        assertEquals("0,001 BTC", cryptoAmountText(spanish, btc))
    }
}
