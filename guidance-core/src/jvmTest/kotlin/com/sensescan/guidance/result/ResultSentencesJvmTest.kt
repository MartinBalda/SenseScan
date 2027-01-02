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
 * The literal amounts and dates Android announces in the moved sentences, copied from
 * `ScannedContentWordingTest`, `EpcPaymentResultTest`, `SwissQrBillResultTest`, `UpiResultTest`,
 * `PagoPaResultTest` and `CryptoResultTest` without the format name. Separators and month names
 * are JDK locale data, which Android shares, so they are pinned on the JVM only.
 */
class ResultSentencesJvmTest {

    private val today = Gs1Date(2026, 11, 25)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", ""), today)

    @Test
    fun `EMV payment amounts in English and Spanish`() {
        val dollars = ScannedContent.Payment(merchantName = "Corner Store", city = "Springfield", amount = "42.50", currencyCode = "840")
        val pix = ScannedContent.Payment(merchantName = "Padaria Central", city = "Sao Paulo", amount = "25.50", currencyCode = "986", pix = true)
        val pesos = ScannedContent.Payment(merchantName = "Kiosco de Prueba", city = "Buenos Aires", amount = "1500.50", currencyCode = "032")
        assertEquals("Payment to Corner Store, Springfield for 42.50 US dollars", paymentSentence(english, dollars))
        assertEquals("Pago Pix a Padaria Central, Sao Paulo por 25,50 reales", paymentSentence(spanish, pix))
        assertEquals("Pago a Corner Store por 42,50 dólares estadounidenses", paymentSentence(spanish, dollars.copy(city = null)))
        assertEquals("Pago a Kiosco de Prueba, Buenos Aires por 1500,50 pesos", paymentSentence(spanish, pesos))
    }

    @Test
    fun `payment request UPI pagoPA and crypto amounts in English and Spanish`() {
        assertEquals("Payment request to Red Cross Sample, for 12.34 euros", paymentRequestSentence(english, "Red Cross Sample", "12.34", "EUR"))
        assertEquals("Solicitud de pago a Red Cross Sample, por 12,34 euros", paymentRequestSentence(spanish, "Red Cross Sample", "12.34", "EUR"))
        assertEquals("Payment request to Robert Schneider AG, for 1,949.75 Swiss francs", paymentRequestSentence(english, "Robert Schneider AG", "1949.75", "CHF"))
        assertEquals("Solicitud de pago a Robert Schneider AG, por 1.949,75 francos suizos", paymentRequestSentence(spanish, "Robert Schneider AG", "1949.75", "CHF"))

        val upi = ScannedContent.UpiPayment(payeeName = "Chai Point", amount = "120.50", currency = "INR", note = null)
        assertEquals("UPI payment to Chai Point for 120.50 Indian rupees", upiPaymentSentence(english, upi))
        assertEquals("Pago UPI por 120,50 rupias indias", upiPaymentSentence(spanish, upi.copy(payeeName = null)))

        val notice = ScannedContent.PagoPaNotice(noticeCode = "301000000000012345", creditorTaxCode = "80012345678", amount = "99.99")
        assertEquals("pagoPA payment notice for 99.99 euros", pagoPaSentence(english, notice))
        assertEquals("Aviso de pago pagoPA por 99,99 euros", pagoPaSentence(spanish, notice))

        val btc = ScannedContent.CryptoPayment(
            network = CryptoNetwork.BITCOIN,
            request = CryptoRequest.PAYMENT,
            address = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
            addressValid = true,
            amount = "0.001",
            label = "Cafe Luna",
            message = "Order 12",
            requestHost = null,
        )
        assertEquals("Bitcoin payment to Cafe Luna for 0.001 BTC, address ending in 5mdq", cryptoSentence(english, btc))
        assertEquals("Pago en Bitcoin a Cafe Luna por 0,001 BTC, dirección terminada en 5mdq", cryptoSentence(spanish, btc))
    }

    @Test
    fun `GS1 dates in English and Spanish`() {
        val expired = ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2020, 1, 1))
        val future = ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2027, 8, 31), batch = "L2309A")
        assertEquals("Product, expired on January 1, 2020", gs1ProductSentence(english, expired, null))
        assertEquals("Producto, vence el 31 de agosto de 2027, lote L2309A", gs1ProductSentence(spanish, future, null))
    }
}
