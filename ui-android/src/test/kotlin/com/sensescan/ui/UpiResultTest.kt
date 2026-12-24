package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatAmount
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * A UPI payment (India): announced with the payee name and the amount in Indian
 * rupees, followed by the payment notice; the UPI address is never shown. Every value is invented.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class UpiResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val upi = ScannedContent.UpiPayment(payeeName = "Chai Point", amount = "120.50", currency = "INR", note = "Order 1234")
    private val raw = "upi://pay?pa=chaipoint@okhdfc&pn=Chai%20Point&am=120.50&cu=INR&tn=Order+1234"

    private fun sentence(content: ScannedContent) = contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE)

    @Test
    fun `the sentence names UPI, the payee and the amount in Indian rupees`() {
        assertEquals("UPI payment to Chai Point for 120.50 Indian rupees, QR code", sentence(upi))
        assertEquals("UPI payment to Chai Point, QR code", sentence(upi.copy(amount = null)))
        assertEquals("UPI payment for 120.50 Indian rupees, QR code", sentence(upi.copy(payeeName = null)))
        assertEquals("UPI payment to Chai Point for 120.50 USD, QR code", sentence(upi.copy(currency = "USD")))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish`() {
        assertEquals("Pago UPI a Chai Point por 120,50 rupias indias, código QR", sentence(upi))
        assertEquals("Pago UPI por 120,50 rupias indias, código QR", sentence(upi.copy(payeeName = null)))
    }

    @Test
    fun `the details are the payee, the amount and the note`() {
        assertEquals(
            listOf(
                "Format: QR code",
                "Merchant: Chai Point",
                "Amount: ${formatAmount("120.50", Locale.US)} Indian rupees",
                "Message: Order 1234",
            ),
            detailLinesFor(resources, upi, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a UPI payment gets the payment notice, and Copy never carries the UPI address`() {
        val notice = paymentNoticeFor(resources, upi)
        val copied = copyableResult(resources, sentence(upi), detailLinesFor(resources, upi, BarcodeFormatName.QR_CODE), upi, raw)

        assertEquals(resources.wordingText(OutcomeKeys.paymentNotice), notice)
        assertFalse(copied.text.contains("okhdfc"), copied.text)
        assertFalse(sentence(upi).contains("okhdfc"))
    }
}
