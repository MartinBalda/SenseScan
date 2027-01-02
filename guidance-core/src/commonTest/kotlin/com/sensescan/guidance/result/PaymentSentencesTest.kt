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

/**
 * The payment, payment-request, UPI, pagoPA and crypto sentences, before the format name the
 * result sentence appends. Expectations come from `ScannedContentWordingTest`, `EpcPaymentResultTest`,
 * `SwissQrBillResultTest`, `UpiResultTest`, `PagoPaResultTest` and `CryptoResultTest` in `:ui-android`.
 * Separators are platform locale data, so amounts are composed with the core formatters here; the
 * literal amounts are pinned on the JVM by `PaymentSentencesJvmTest`.
 */
class PaymentSentencesTest {

    private val today = Gs1Date(2026, 11, 25)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", "US"), today)

    private fun plain(wording: ResultWording, amount: String) = formatAmount(amount, wording.locale)!!

    private fun invoice(wording: ResultWording, amount: String) = formatInvoiceAmount(amount, wording.locale)!!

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
    private val eth = btc.copy(
        network = CryptoNetwork.ETHEREUM,
        address = "0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAed",
        label = null,
        amount = null,
        message = null,
    )

    @Test
    fun `an EMV payment names the merchant the city and a named or unnamed currency`() {
        val dollars = ScannedContent.Payment(merchantName = "Corner Store", city = "Springfield", amount = "42.50", currencyCode = "840")
        val amount = plain(english, "42.50")
        assertEquals("Payment to Corner Store, Springfield for $amount US dollars", paymentSentence(english, dollars))
        assertEquals("Payment to Corner Store, Springfield for $amount", paymentSentence(english, dollars.copy(currencyCode = "124")))
        assertEquals("Payment to Corner Store", paymentSentence(english, dollars.copy(city = null, amount = "not-a-number")))
    }

    @Test
    fun `a Pix payment says Pix in English and Spanish`() {
        val pix = ScannedContent.Payment(merchantName = "Padaria Central", city = "Sao Paulo", amount = "25.50", currencyCode = "986", pix = true)
        assertEquals("Pix payment to Padaria Central, Sao Paulo for ${plain(english, "25.50")} Brazilian reais", paymentSentence(english, pix))
        assertEquals("Pago Pix a Padaria Central, Sao Paulo por ${plain(spanish, "25.50")} reales", paymentSentence(spanish, pix))
    }

    @Test
    fun `a payment request names who is paid and the amount only with a currency`() {
        assertEquals(
            "Payment request to Red Cross Sample, for ${invoice(english, "12.34")} euros",
            paymentRequestSentence(english, "Red Cross Sample", "12.34", "EUR"),
        )
        assertEquals(
            "Solicitud de pago a Robert Schneider AG, por ${invoice(spanish, "1949.75")} francos suizos",
            paymentRequestSentence(spanish, "Robert Schneider AG", "1949.75", "CHF"),
        )
        assertEquals("Payment request to Red Cross Sample", paymentRequestSentence(english, "Red Cross Sample", null, "EUR"))
        assertEquals("Payment request to Red Cross Sample", paymentRequestSentence(english, "Red Cross Sample", "12.34", null))
    }

    @Test
    fun `a UPI payment names the payee and the amount when present`() {
        val upi = ScannedContent.UpiPayment(payeeName = "Chai Point", amount = "120.50", currency = "INR", note = "Order 1234")
        val amount = plain(english, "120.50")
        assertEquals("UPI payment to Chai Point for $amount Indian rupees", upiPaymentSentence(english, upi))
        assertEquals("UPI payment to Chai Point", upiPaymentSentence(english, upi.copy(amount = null)))
        assertEquals("UPI payment for $amount Indian rupees", upiPaymentSentence(english, upi.copy(payeeName = null)))
        assertEquals("UPI payment to Chai Point for $amount USD", upiPaymentSentence(english, upi.copy(currency = "USD")))
        assertEquals("Pago UPI a Chai Point por ${plain(spanish, "120.50")} rupias indias", upiPaymentSentence(spanish, upi))
    }

    @Test
    fun `a pagoPA notice names the amount in euros`() {
        val notice = ScannedContent.PagoPaNotice(noticeCode = "301000000000012345", creditorTaxCode = "80012345678", amount = "99.99")
        assertEquals("pagoPA payment notice for ${plain(english, "99.99")} euros", pagoPaSentence(english, notice))
        assertEquals("Aviso de pago pagoPA por ${plain(spanish, "99.99")} euros", pagoPaSentence(spanish, notice))
    }

    @Test
    fun `a crypto payment names the network the label the amount and the last four characters`() {
        val amount = plain(english, "0.001")
        assertEquals("Bitcoin payment to Cafe Luna for $amount BTC, address ending in 5mdq", cryptoSentence(english, btc))
        assertEquals("Bitcoin payment, address ending in 5mdq", cryptoSentence(english, btc.copy(label = null, amount = null)))
        assertEquals(
            "Bitcoin payment to Cafe Luna for $amount BTC, invalid address ending in 5mdq",
            cryptoSentence(english, btc.copy(addressValid = false)),
        )
        assertEquals(
            "Pago en Bitcoin a Cafe Luna por ${plain(spanish, "0.001")} BTC, dirección terminada en 5mdq",
            cryptoSentence(spanish, btc),
        )
    }

    @Test
    fun `token transfers contract calls other chains and names say what they are`() {
        assertEquals("Ethereum token transfer, address ending in eAed", cryptoSentence(english, eth.copy(request = CryptoRequest.TOKEN_TRANSFER)))
        assertEquals(
            "Ethereum link that asks to authorize a contract, not a payment, contract ending in eAed",
            cryptoSentence(english, eth.copy(request = CryptoRequest.CONTRACT_AUTHORIZATION)),
        )
        assertEquals(
            "Ethereum link that asks to authorize a contract, not a payment, invalid contract ending in eAed",
            cryptoSentence(english, eth.copy(request = CryptoRequest.CONTRACT_AUTHORIZATION, addressValid = false)),
        )
        assertEquals(
            "Ethereum link that calls a contract, not a payment, contract ending in eAed",
            cryptoSentence(english, eth.copy(request = CryptoRequest.CONTRACT_CALL)),
        )
        assertEquals(
            "Payment on Ethereum-compatible chain 137 for ${plain(english, "1")}, address ending in eAed",
            cryptoSentence(english, eth.copy(amount = "1", chainId = "137")),
        )
        assertEquals(
            "Ethereum payment for ${plain(english, "1")} ETH, name shop.eth",
            cryptoSentence(english, eth.copy(amount = "1", address = "shop.eth")),
        )
    }

    @Test
    fun `a website transaction request names the website`() {
        val website = btc.copy(
            network = CryptoNetwork.SOLANA,
            request = CryptoRequest.TRANSACTION_REQUEST,
            address = null,
            addressValid = false,
            amount = null,
            label = null,
            message = null,
            requestHost = "pay.example.com",
        )
        assertEquals("Solana payment built by the website pay.example.com", cryptoSentence(english, website))
    }
}
