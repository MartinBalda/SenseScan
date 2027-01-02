package com.sensescan.guidance.result

import com.sensescan.guidance.content.CryptoNetwork
import com.sensescan.guidance.content.CryptoRequest
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatAmount
import com.sensescan.guidance.content.formatInvoiceAmount
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The amount wording shared by the result sentence and the details. Separators are platform
 * locale data, so these pins compose the amount with the core formatter and hold on every
 * platform; the literal English and Spanish amounts are pinned on the JVM by
 * `PaymentAmountsJvmTest`, and the full Android sentences stay pinned in `:ui-android`.
 */
class PaymentAmountsTest {

    private val today = Gs1Date(2026, 11, 25)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", "US"), today)
    private val date = Gs1Date(2024, 9, 8)

    private val arca = ScannedContent.ArcaInvoice(date, "30000000007", "1234567.5", "PES", "10", "1", "94", "https://www.afip.gob.ar/fe/qr/?p=e30=")
    private val spain = ScannedContent.SpainInvoice("89890001K", "12345678-G33", date, "1234.56", "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K")
    private val chile = ScannedContent.ChileTaxStamp("97975000-5", "39", "27", date, "502946", "Cajon AFECTO")
    private val swiss = ScannedContent.SwissQrBill("Robert Schneider AG", "CH4431999123000889012", "1949.75", "CHF", null, null)

    private val upi = ScannedContent.UpiPayment(payeeName = "Chai Point", amount = "120.50", currency = "INR", note = "Order 1234")
    private val pagoPa = ScannedContent.PagoPaNotice(noticeCode = "301000000000012345", creditorTaxCode = "80012345678", amount = "99.99")
    private val btc = ScannedContent.CryptoPayment(
        network = CryptoNetwork.BITCOIN,
        request = CryptoRequest.PAYMENT,
        address = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
        addressValid = true,
        amount = "0.001",
        label = "Cafe Luna",
        message = "Order 12",
        requestHost = null,
    )

    private fun invoice(wording: ResultWording, amount: String) = formatInvoiceAmount(amount, wording.locale)!!

    private fun plain(wording: ResultWording, amount: String) = formatAmount(amount, wording.locale)!!

    @Test
    fun `each known invoice currency is named in English and an unknown code follows the amount`() {
        val shown = invoice(english, "12100")
        assertEquals("$shown pesos", invoiceAmountText(english, "12100", "PES"))
        assertEquals("$shown US dollars", invoiceAmountText(english, "12100", "DOL"))
        assertEquals("$shown euros", invoiceAmountText(english, "12100", "EUR"))
        assertEquals("$shown Swiss francs", invoiceAmountText(english, "12100", "CHF"))
        assertEquals("$shown Chilean pesos", invoiceAmountText(english, "12100", "CLP"))
        assertEquals("$shown 060", invoiceAmountText(english, "12100", "060"))
    }

    @Test
    fun `each known invoice currency is named in Spanish`() {
        val shown = invoice(spanish, "1500.50")
        assertEquals("$shown pesos", invoiceAmountText(spanish, "1500.50", "PES"))
        assertEquals("$shown dólares estadounidenses", invoiceAmountText(spanish, "1500.50", "DOL"))
        assertEquals("$shown euros", invoiceAmountText(spanish, "1500.50", "EUR"))
        assertEquals("$shown francos suizos", invoiceAmountText(spanish, "1500.50", "CHF"))
        assertEquals("$shown pesos chilenos", invoiceAmountText(spanish, "1500.50", "CLP"))
        assertEquals("$shown 060", invoiceAmountText(spanish, "1500.50", "060"))
    }

    @Test
    fun `an invoice amount that does not parse is shown as given`() {
        assertEquals("abc pesos", invoiceAmountText(english, "abc", "PES"))
    }

    @Test
    fun `an explicit locale sets the invoice separators`() {
        val argentina = platformLocaleOf("es", "AR")
        assertEquals("${formatInvoiceAmount("1234567.5", argentina)} pesos", invoiceAmountText(spanish, "1234567.5", "PES", argentina))
    }

    @Test
    fun `in Spanish an invoice uses its own country separators`() {
        assertEquals(formatInvoiceAmount("1234567.5", platformLocaleOf("es", "AR")), formatInvoiceAmount("1234567.5", invoiceAmountLocale(spanish, arca)))
        assertEquals(formatInvoiceAmount("1234.56", platformLocaleOf("es", "ES")), formatInvoiceAmount("1234.56", invoiceAmountLocale(spanish, spain)))
        assertEquals(formatInvoiceAmount("502946", platformLocaleOf("es", "CL")), formatInvoiceAmount("502946", invoiceAmountLocale(spanish, chile)))
    }

    @Test
    fun `other payments and English keep the wording locale`() {
        assertEquals(spanish.locale, invoiceAmountLocale(spanish, swiss))
        assertEquals(english.locale, invoiceAmountLocale(english, arca))
    }

    @Test
    fun `an EMV amount names pesos reais and US dollars and leaves other codes alone`() {
        assertEquals("25.50 pesos", emvAmountText(WordingLanguage.ENGLISH, "25.50", "032"))
        assertEquals("25.50 Brazilian reais", emvAmountText(WordingLanguage.ENGLISH, "25.50", "986"))
        assertEquals("42.50 US dollars", emvAmountText(WordingLanguage.ENGLISH, "42.50", "840"))
        assertEquals("25,50 reales", emvAmountText(WordingLanguage.SPANISH, "25,50", "986"))
        assertEquals("25.50", emvAmountText(WordingLanguage.ENGLISH, "25.50", "978"))
        assertEquals("25.50", emvAmountText(WordingLanguage.ENGLISH, "25.50", null))
    }

    @Test
    fun `a UPI amount names Indian rupees and any other code follows the amount`() {
        assertEquals("${plain(english, "120.50")} Indian rupees", upiAmountText(english, upi))
        assertEquals("${plain(spanish, "120.50")} rupias indias", upiAmountText(spanish, upi))
        assertEquals("${plain(english, "120.50")} USD", upiAmountText(english, upi.copy(currency = "USD")))
        assertNull(upiAmountText(english, upi.copy(amount = null)))
    }

    @Test
    fun `a pagoPA amount is in euros`() {
        assertEquals("${plain(english, "99.99")} euros", pagoPaAmountText(english, pagoPa))
        assertEquals("${plain(spanish, "99.99")} euros", pagoPaAmountText(spanish, pagoPa))
    }

    @Test
    fun `a crypto amount carries the ticker except on another chain`() {
        assertEquals("${plain(english, "0.001")} BTC", cryptoAmountText(english, btc))
        assertEquals("${plain(spanish, "0.001")} BTC", cryptoAmountText(spanish, btc))
        assertEquals(plain(english, "1"), cryptoAmountText(english, btc.copy(network = CryptoNetwork.ETHEREUM, amount = "1", chainId = "137")))
        assertNull(cryptoAmountText(english, btc.copy(amount = null)))
    }

    @Test
    fun `every crypto network has its spoken name`() {
        assertEquals(
            listOf("Bitcoin", "Litecoin", "Dogecoin", "Ethereum", "Solana"),
            listOf(CryptoNetwork.BITCOIN, CryptoNetwork.LITECOIN, CryptoNetwork.DOGECOIN, CryptoNetwork.ETHEREUM, CryptoNetwork.SOLANA)
                .map(::cryptoNetworkName),
        )
    }
}
