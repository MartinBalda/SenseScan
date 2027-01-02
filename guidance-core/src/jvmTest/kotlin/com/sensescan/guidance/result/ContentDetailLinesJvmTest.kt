package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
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
 * The literal amounts of the payment detail lines, copied from `EpcPaymentResultTest`,
 * `SwissQrBillResultTest`, `CryptoResultTest` and `PagoPaResultTest` in `:ui-android`. Separators are
 * JDK locale data, which Android shares, so they are pinned on the JVM only. Robolectric's `es` has
 * no region, hence `("es", "")`.
 */
class ContentDetailLinesJvmTest {

    private val today = Gs1Date(2026, 11, 25)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", ""), today)

    @Test
    fun `payment request amounts keep their separators in English and Spanish`() {
        val epc = ScannedContent.EpcPayment(
            beneficiary = "Red Cross Sample",
            iban = "DE89370400440532013000",
            amount = "12.34",
            currency = "EUR",
            remittance = "Invoice 42",
        )
        val bill = ScannedContent.SwissQrBill(
            creditorName = "Robert Schneider AG",
            iban = "CH4431999123000889012",
            amount = "1949.75",
            currency = "CHF",
            reference = "210000000003139471430009017",
            additionalInfo = "Instruction of 03.04.2019",
        )

        assertEquals("Amount: 12.34 euros", detailLinesFor(english, epc, BarcodeFormat.QR_CODE)[3])
        assertEquals("Monto: 12,34 euros", detailLinesFor(spanish, epc, BarcodeFormat.QR_CODE)[3])
        assertEquals("Amount: 1,949.75 Swiss francs", detailLinesFor(english, bill, BarcodeFormat.QR_CODE)[3])
    }

    @Test
    fun `crypto and pagoPA amounts keep their separators`() {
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
        val notice = ScannedContent.PagoPaNotice(noticeCode = "301000000000012345", creditorTaxCode = "80012345678", amount = "99.99")

        assertEquals("Amount: 0.001 BTC", detailLinesFor(english, btc, BarcodeFormat.QR_CODE)[3])
        assertEquals("Monto: 99,99 euros", detailLinesFor(spanish, notice, BarcodeFormat.QR_CODE)[1])
    }
}
