package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** The announcement and details of an email and an SMS that carry a message. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EmailSmsMessageResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val email = ScannedContent.Email("ana@example.com", subject = "Meeting", body = "See you at 10")
    private val sms = ScannedContent.Sms("+5491122334455", message = "On my way")

    @Test
    fun `the email sentence names the subject and the message in English`() {
        assertEquals(
            "Email address ana@example.com, subject Meeting, message See you at 10, QR code",
            contentDescriptionFor(resources, email, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `the SMS sentence names the message in English`() {
        assertEquals(
            "Text message to +5491122334455, message On my way, QR code",
            contentDescriptionFor(resources, sms, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentences are in Spanish`() {
        assertEquals(
            "Correo electrónico ana@example.com, asunto Meeting, mensaje See you at 10, código QR",
            contentDescriptionFor(resources, email, BarcodeFormatName.QR_CODE),
        )
        assertEquals(
            "Mensaje de texto a +5491122334455, mensaje On my way, código QR",
            contentDescriptionFor(resources, sms, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a sentence without a message is unchanged`() {
        assertEquals(
            "Email address ana@example.com, QR code",
            contentDescriptionFor(resources, ScannedContent.Email("ana@example.com"), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `the details show the subject and the message as labelled lines`() {
        assertEquals(
            listOf("Format: QR code", "Email: ana@example.com", "Subject: Meeting", "Message: See you at 10"),
            detailLinesFor(resources, email, BarcodeFormatName.QR_CODE),
        )
        assertEquals(
            listOf("Format: QR code", "Phone: +5491122334455", "Message: On my way"),
            detailLinesFor(resources, sms, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the details are labelled in Spanish`() {
        assertEquals(
            listOf("Formato: Código QR", "Correo electrónico: ana@example.com", "Asunto: Meeting", "Mensaje: See you at 10"),
            detailLinesFor(resources, email, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `copy carries the message lines`() {
        val lines = detailLinesFor(resources, email, BarcodeFormatName.QR_CODE)
        val copied = copyableResult(resources, contentDescriptionFor(resources, email, BarcodeFormatName.QR_CODE), lines, email, "mailto:x")

        assertEquals(false, copied.sensitive)
        assertEquals(true, copied.text.contains("Subject: Meeting") && copied.text.contains("Message: See you at 10"))
    }
}
