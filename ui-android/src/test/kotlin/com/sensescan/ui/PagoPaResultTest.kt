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

/**
 * A pagoPA payment notice (Italy): announced as a pagoPA notice with the amount in
 * euros, then the payment notice; the details hold the amount, the notice code and the creditor's tax code.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class PagoPaResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val notice = ScannedContent.PagoPaNotice(noticeCode = "301000000000012345", creditorTaxCode = "80012345678", amount = "99.99")

    private fun sentence(content: ScannedContent) = contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE)

    @Test
    fun `the sentence names a pagoPA notice and the amount in euros`() {
        assertEquals("pagoPA payment notice for 99.99 euros, QR code", sentence(notice))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish`() {
        assertEquals("Aviso de pago pagoPA por 99,99 euros, código QR", sentence(notice))
    }

    @Test
    fun `the details are the amount, the notice code and the creditor tax code`() {
        assertEquals(
            listOf(
                "Format: QR code",
                "Amount: ${formatAmount("99.99", Locale.US)} euros",
                "Notice code: 301000000000012345",
                "Creditor tax code: 80012345678",
            ),
            detailLinesFor(resources, notice, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the details are labelled in Spanish`() {
        assertEquals(
            listOf(
                "Formato: Código QR",
                "Monto: 99,99 euros",
                "Código de aviso: 301000000000012345",
                "Código fiscal del ente: 80012345678",
            ),
            detailLinesFor(resources, notice, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a pagoPA notice gets the payment notice`() {
        assertEquals(resources.wordingText(OutcomeKeys.paymentNotice), paymentNoticeFor(resources, notice))
    }
}
