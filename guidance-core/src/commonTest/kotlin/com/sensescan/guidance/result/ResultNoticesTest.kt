package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.CryptoNetwork
import com.sensescan.guidance.content.CryptoRequest
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The payment notice, the ARCA voucher type names, the hidden-character warnings and
 * markers, and the invoice payment barcode rule. Expectations are copied from the `:ui-android`
 * tests that pin the same output (`PaymentNoticeTest`, `ArcaInvoiceResultTest`,
 * `HiddenCharactersResultTest`, `ScannedContentWordingTest`).
 */
class ResultNoticesTest {

    private val en = WordingLanguage.ENGLISH
    private val es = WordingLanguage.SPANISH

    private val notice = "SenseScan does not make payments or transfers. " +
        "To pay, open your bank or wallet app and scan the code from there."
    private val noticeEs = "SenseScan no hace pagos ni transferencias. " +
        "Para pagar, abre la app de tu banco o billetera y escanea el código desde ahí."

    private val emv = ScannedContent.Payment(merchantName = "Corner Store", city = null, amount = "42.50", currencyCode = "840")
    private val epc = ScannedContent.EpcPayment("Red Cross Sample", "DE89370400440532013000", "12.34", "EUR", "Invoice 42")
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

    @Test
    fun `the notice exists only for payment kinds`() {
        listOf(emv, epc, swiss, upi, pagoPa, btc, ScannedContent.UnreadablePayment).forEach { assertEquals(notice, paymentNoticeFor(en, it)) }
        assertNull(paymentNoticeFor(en, ScannedContent.PlainText("hi")))
        assertNull(paymentNoticeFor(en, ScannedContent.ProductNumber("7790895000997")))
    }

    @Test
    fun `the notice is in Spanish when the wording is`() {
        assertEquals(noticeEs, paymentNoticeFor(es, emv))
    }

    @Test
    fun `the notice follows a payment text after a period and leaves other text alone`() {
        assertEquals("Payment request to Red Cross Sample. $notice", withPaymentNotice(en, "Payment request to Red Cross Sample", epc))
        assertEquals("hello", withPaymentNotice(en, "hello", ScannedContent.PlainText("hello")))
        assertEquals("hello", withPaymentNotice(en, "hello", null))
    }

    @Test
    fun `the voucher type is named from its code in English`() {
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
        expected.forEach { (code, name) -> assertEquals(name, arcaVoucherTypeText(en, code), code) }
        assertEquals("999", arcaVoucherTypeText(en, "999"))
    }

    @Test
    fun `the voucher type is named in Spanish`() {
        assertEquals("Factura B", arcaVoucherTypeText(es, "6"))
        assertEquals("Nota de crédito A", arcaVoucherTypeText(es, "3"))
        assertEquals("Factura de crédito electrónica MiPyME B", arcaVoucherTypeText(es, "206"))
        assertEquals("777", arcaVoucherTypeText(es, "777"))
    }

    @Test
    fun `hidden characters get a warning and their spoken names`() {
        val invisible = ScannedContent.PlainText("pay​pal")
        val direction = ScannedContent.PlainText("invoice‮txt.exe")
        assertEquals("the text has hidden characters.", hiddenCharactersWarning(en, invisible))
        assertEquals("the text has hidden characters that can disguise what you read.", hiddenCharactersWarning(en, direction))
        assertEquals("el texto tiene caracteres ocultos.", hiddenCharactersWarning(es, invisible))
        assertEquals("pay[invisible space]pal", namedHiddenCharacters(en, invisible.value))
        assertEquals("invoice[direction change]txt.exe", namedHiddenCharacters(en, direction.value))
        assertEquals("pay[espacio invisible]pal", namedHiddenCharacters(es, invisible.value))
    }

    @Test
    fun `an amount that cannot be read gets a warning on a payment and a UPI code`() {
        val english = "the amount in this code is not valid. Check it with whoever is charging you before you pay."
        val spanish = "el monto de este código no es válido. Confírmalo con quien cobra antes de pagar."
        for (amount in listOf("1e999999999", "not-a-number", "12,50")) {
            assertEquals(english, paymentAmountWarning(en, emv.copy(amount = amount)), amount)
            assertEquals(spanish, paymentAmountWarning(es, upi.copy(amount = amount)), amount)
        }
    }

    @Test
    fun `a readable or missing amount and other kinds have no amount warning`() {
        listOf(
            emv, upi, emv.copy(amount = null), upi.copy(amount = null), emv.copy(amount = " "), emv.copy(amount = "0"),
            epc, swiss, pagoPa, btc, ScannedContent.UnreadablePayment, ScannedContent.PlainText("1e999999999"),
        ).forEach { assertNull(paymentAmountWarning(en, it), it.toString()) }
    }

    @Test
    fun `the notice after a text that already ends in a period adds no second one`() {
        assertEquals("Attention: check it. $notice", withPaymentNotice(en, "Attention: check it.", emv))
    }

    @Test
    fun `ordinary text and other kinds have no hidden character warning`() {
        assertNull(hiddenCharactersWarning(en, ScannedContent.PlainText("hello")))
        assertNull(hiddenCharactersWarning(en, ScannedContent.ProductNumber("7790895000997")))
        assertEquals("hello", namedHiddenCharacters(en, "hello"))
    }

    @Test
    fun `a long digit ITF that is not a GTIN-14 and a long Code 128 are invoice payment codes`() {
        assertTrue(isInvoicePaymentBarcode(BarcodeFormat.ITF, "12345678901234"))
        assertTrue(isInvoicePaymentBarcode(BarcodeFormat.ITF, "12345678901234567890123456789012345678901234567890"))
        assertTrue(isInvoicePaymentBarcode(BarcodeFormat.CODE_128, "123456789012345678901234567890123456789012345678"))
    }

    @Test
    fun `a GTIN-14 a short ITF a shipping Code 128 and other formats are not`() {
        assertFalse(isInvoicePaymentBarcode(BarcodeFormat.ITF, "12345678901231"))
        assertFalse(isInvoicePaymentBarcode(BarcodeFormat.ITF, "1234567890"))
        assertFalse(isInvoicePaymentBarcode(BarcodeFormat.CODE_128, "1234567890123456789012345678901234"))
        assertFalse(isInvoicePaymentBarcode(BarcodeFormat.CODE_39, "12345678901234567890123456789012345678901234567890"))
        assertFalse(isInvoicePaymentBarcode(BarcodeFormat.ITF, "1234567890123A"))
        assertFalse(isInvoicePaymentBarcode(null, "12345678901234"))
    }
}
