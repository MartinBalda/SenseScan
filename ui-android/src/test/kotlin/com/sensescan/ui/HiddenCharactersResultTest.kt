package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Hidden characters are warned about in the sentence and named in the
 * details; an EMV-shaped payment code SenseScan cannot read is announced as such, never dictated.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class HiddenCharactersResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private fun sentence(content: ScannedContent) = contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE)

    @Test
    fun `invisible characters add a warning and are named in the details`() {
        val text = ScannedContent.PlainText("pay​pal")

        assertEquals("pay​pal, QR code. Attention: the text has hidden characters.", sentence(text))
        assertEquals(listOf("Format: QR code", "Content: pay[invisible space]pal"), detailLinesFor(resources, text, BarcodeFormatName.QR_CODE))
    }

    @Test
    fun `a direction change gets the stronger warning and its own name`() {
        val text = ScannedContent.PlainText("invoice‮txt.exe")

        assertEquals(
            "invoice‮txt.exe, QR code. Attention: the text has hidden characters that can disguise what you read.",
            sentence(text),
        )
        assertEquals("Content: invoice[direction change]txt.exe", detailLinesFor(resources, text, BarcodeFormatName.QR_CODE).last())
    }

    @Config(qualifiers = "es")
    @Test
    fun `the warnings and names are in Spanish`() {
        val text = ScannedContent.PlainText("pay​pal")

        assertEquals("pay​pal, código QR. Atención: el texto tiene caracteres ocultos.", sentence(text))
        assertEquals("Contenido: pay[espacio invisible]pal", detailLinesFor(resources, text, BarcodeFormatName.QR_CODE).last())
    }

    @Test
    fun `ordinary text is unchanged`() {
        assertEquals("hello, QR code", sentence(ScannedContent.PlainText("hello")))
    }

    @Test
    fun `an unreadable payment code says so, names nobody and gets the payment notice`() {
        assertEquals(
            "Payment code SenseScan cannot read; it is not known who the money goes to, QR code",
            sentence(ScannedContent.UnreadablePayment),
        )
        assertEquals(listOf("Format: QR code"), detailLinesFor(resources, ScannedContent.UnreadablePayment, BarcodeFormatName.QR_CODE))
        assertEquals(resources.wordingText(OutcomeKeys.paymentNotice), paymentNoticeFor(resources, ScannedContent.UnreadablePayment))
    }

    @Config(qualifiers = "es")
    @Test
    fun `an unreadable payment code is announced in Spanish`() {
        assertEquals(
            "Código de pago que SenseScan no puede leer; no se sabe a quién va el dinero, código QR",
            sentence(ScannedContent.UnreadablePayment),
        )
    }
}
