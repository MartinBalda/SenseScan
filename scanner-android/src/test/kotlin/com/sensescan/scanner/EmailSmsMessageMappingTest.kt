package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.MAX_CONTENT_VALUE_LENGTH
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals

/** The subject and body of an email code, and the message of an SMS code, are kept. */
class EmailSmsMessageMappingTest {

    @Test
    fun `an ML Kit email keeps its subject and body`() {
        val fields = BarcodeTypedFields(
            valueType = Barcode.TYPE_EMAIL,
            emailAddress = "ana@example.test",
            emailSubject = "Reunion",
            emailBody = "Nos vemos a las 10",
        )

        assertEquals(
            ScannedContent.Email("ana@example.test", subject = "Reunion", body = "Nos vemos a las 10"),
            scannedContentOf("mailto:ana@example.test", fields),
        )
    }

    @Test
    fun `a blank subject and body are dropped, a long body is capped`() {
        val fields = BarcodeTypedFields(
            valueType = Barcode.TYPE_EMAIL,
            emailAddress = "ana@example.test",
            emailSubject = "   ",
            emailBody = "x".repeat(MAX_CONTENT_VALUE_LENGTH + 50),
        )

        val email = scannedContentOf("mailto:ana@example.test", fields) as ScannedContent.Email

        assertEquals(null, email.subject)
        assertEquals(MAX_CONTENT_VALUE_LENGTH, email.body?.length)
    }

    @Test
    fun `an ML Kit SMS keeps its message`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_SMS, smsPhoneNumber = "+541122334455", smsMessage = "Hola")

        assertEquals(ScannedContent.Sms("+541122334455", message = "Hola"), scannedContentOf("smsto:+541122334455:Hola", fields))
    }

    @Test
    fun `a ZXing mailto keeps its decoded subject and body`() {
        assertEquals(
            ScannedContent.Email("juan@example.test", subject = "Hola mundo", body = "Linea 1 & 2"),
            scannedContentFromZxingText("mailto:juan@example.test?subject=Hola%20mundo&body=Linea%201%20%26%202"),
        )
    }

    @Test
    fun `a ZXing mailto with a broken escape keeps the address and never throws`() {
        assertEquals(
            ScannedContent.Email("juan@example.test", subject = null, body = null),
            scannedContentFromZxingText("mailto:juan@example.test?subject=%zz&body=%"),
        )
    }

    @Test
    fun `a ZXing SMSTO keeps its message, colons included`() {
        assertEquals(
            ScannedContent.Sms("+541122334455", message = "Hora: 10:30"),
            scannedContentFromZxingText("SMSTO:+541122334455:Hora: 10:30"),
        )
    }

    @Test
    fun `a ZXing sms link keeps its decoded body`() {
        assertEquals(
            ScannedContent.Sms("+541122334455", message = "Hi there"),
            scannedContentFromZxingText("sms:+541122334455?body=Hi%20there"),
        )
    }

    @Test
    fun `an email or SMS without a message keeps its old shape`() {
        assertEquals(ScannedContent.Email("juan@example.test"), scannedContentFromZxingText("mailto:juan@example.test"))
        assertEquals(ScannedContent.Sms("+541122334455"), scannedContentFromZxingText("smsto:+541122334455"))
    }
}
