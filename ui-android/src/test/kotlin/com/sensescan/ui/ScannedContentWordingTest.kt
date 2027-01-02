package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [contentDescriptionFor] with real `values`/`values-es` resources under
 * Robolectric, rather than a hand-rolled fake of [android.content.res.Resources]. T13's
 * trailing format name uses [BarcodeFormatName.QR_CODE] throughout except where the
 * Spanish sentences below name a different format, since "QR code"/"Código QR" is
 * unambiguous either side of [midSentence] and keeps these assertions focused on the
 * per-kind sentence, not the format-name suffix (already covered by FormatWordingTest
 * in `:guidance-core`).
 *
 * A [ScannedContent.Wifi]'s password never enters this model at all (see its own
 * KDoc), so "never speaks the password" is checked here by construction: there is no
 * password field to accidentally wire in, but the sentence is still asserted not to
 * contain an example password, as a regression net against a future field addition.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScannedContentWordingTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    // -- English --------------------------------------------------------------------------

    @Test
    fun `a secure link names its host in English`() {
        val content = ScannedContent.WebLink(host = "example.com", secure = true, url = "https://example.com")

        assertEquals(
            "Link to example.com, QR code",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `an insecure link is announced as unsecured in English`() {
        val content = ScannedContent.WebLink(host = "example.com", secure = false, url = "http://example.com")

        assertEquals(
            "Unsecured link to example.com, QR code. Attention: It does not use a secure connection.",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a link names its registrable domain instead of the full phishing-shaped host`() {
        val content = ScannedContent.WebLink(
            host = "mercadopago.com.ar.sitiotrucho.com",
            secure = true,
            url = "https://mercadopago.com.ar.sitiotrucho.com",
            registrableDomain = "sitiotrucho.com",
        )

        assertEquals(
            "Link to sitiotrucho.com, QR code. Attention: Its name includes another domain, mercadopago.com.ar, before the real one.",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a link with no known registrable domain still names its host, then its warning`() {
        val content = ScannedContent.WebLink(host = "192.168.0.1", secure = true, url = "https://192.168.0.1")

        assertEquals(
            "Link to 192.168.0.1, QR code. Attention: It uses an IP address instead of a name.",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a secured Wi-Fi network names the ssid and that it has a password, never the password itself`() {
        val content = ScannedContent.Wifi(ssid = "CafeNet", security = ScannedContent.WifiSecurity.WPA, hasPassword = true)

        val sentence = contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE)

        assertEquals("Wi-Fi network CafeNet, with password, QR code", sentence)
        assertFalse(sentence.contains("hunter2"))
    }

    @Test
    fun `an open Wi-Fi network is announced as open`() {
        val content = ScannedContent.Wifi(ssid = "CafeGuest", security = ScannedContent.WifiSecurity.OPEN, hasPassword = false)

        assertEquals(
            "Wi-Fi network CafeGuest, open, QR code",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a phone number is announced by its digits`() {
        assertEquals(
            "Phone number +54 11 2233 4455, QR code",
            contentDescriptionFor(resources, ScannedContent.Phone("+54 11 2233 4455"), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `an email address is announced`() {
        assertEquals(
            "Email address ana@example.com, QR code",
            contentDescriptionFor(resources, ScannedContent.Email("ana@example.com"), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `an sms destination is announced`() {
        assertEquals(
            "Text message to +5491122334455, QR code",
            contentDescriptionFor(resources, ScannedContent.Sms("+5491122334455"), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a geo point is announced generically, never spoken coordinates`() {
        assertEquals(
            "Map location, QR code",
            contentDescriptionFor(resources, ScannedContent.GeoPoint(-34.6, -58.4), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a named contact is announced by name`() {
        assertEquals(
            "Contact Martín, QR code",
            contentDescriptionFor(resources, ScannedContent.Contact(name = "Martín"), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a nameless contact card is announced generically`() {
        assertEquals(
            "Contact card, QR code",
            contentDescriptionFor(resources, ScannedContent.Contact(name = null), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a blank contact name is treated as nameless, not spoken as a blank name`() {
        assertEquals(
            "Contact card, QR code",
            contentDescriptionFor(resources, ScannedContent.Contact(name = "   "), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a named calendar event is announced by its summary`() {
        assertEquals(
            "Calendar event Team sync, QR code",
            contentDescriptionFor(resources, ScannedContent.CalendarEvent(summary = "Team sync"), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a nameless calendar event is announced generically`() {
        assertEquals(
            "Calendar event, QR code",
            contentDescriptionFor(resources, ScannedContent.CalendarEvent(summary = null), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a payment names the merchant, city and an amount in an unnamed currency with no currency name`() {
        val content = ScannedContent.Payment(merchantName = "Corner Store", city = "Springfield", amount = "42.50", currencyCode = "124")

        assertEquals(
            "Payment to Corner Store, Springfield for 42.50, QR code",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a payment with a malformed amount warns about it rather than speaking garbage`() {
        val content = ScannedContent.Payment(merchantName = "Corner Store", city = null, amount = "not-a-number", currencyCode = "840")

        assertEquals(
            "Payment to Corner Store, QR code. Attention: the amount in this code is not valid. Check it with whoever is charging you before you pay.",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a gs1-looking code that failed the safety checks announces the generic warning, never a guessed date`() {
        assertEquals(
            "Product data could not be read safely, QR code",
            contentDescriptionFor(resources, ScannedContent.Gs1Unreadable(raw = "01-invalid"), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `an expired gs1 product says expired, not expires`() {
        val content = ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2020, 1, 1))

        val sentence = contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE)

        assertEquals("Product, expired on January 1, 2020, QR code", sentence)
    }

    @Test
    fun `a product number is spoken as its raw digits, the format is what tells it apart`() {
        assertEquals(
            "0012345678905, EAN-13 barcode",
            contentDescriptionFor(resources, ScannedContent.ProductNumber("0012345678905"), BarcodeFormatName.EAN_13),
        )
    }

    @Test
    fun `plain text is spoken as its raw value`() {
        assertEquals(
            "just some text, QR code",
            contentDescriptionFor(resources, ScannedContent.PlainText("just some text"), BarcodeFormatName.QR_CODE),
        )
    }

    // -- Spanish, the sentences the tester approved --------------------------

    @Config(qualifiers = "es")
    @Test
    fun `a link is announced in Spanish`() {
        val content = ScannedContent.WebLink(host = "example.com", secure = true, url = "https://example.com")

        assertEquals(
            "Enlace a example.com, código QR",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a payment in US dollars names the currency`() {
        val content = ScannedContent.Payment(merchantName = "Corner Store", city = "Springfield", amount = "42.50", currencyCode = "840")

        assertEquals("Payment to Corner Store, Springfield for 42.50 US dollars, QR code", contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE))
    }

    @Test
    fun `a Pix payment says Pix and names the reais`() {
        val content = ScannedContent.Payment(merchantName = "Padaria Central", city = "Sao Paulo", amount = "25.50", currencyCode = "986", pix = true)

        assertEquals("Pix payment to Padaria Central, Sao Paulo for 25.50 Brazilian reais, QR code", contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE))
    }

    @Config(qualifiers = "es")
    @Test
    fun `a Pix payment and a dollar payment are announced in Spanish`() {
        val pix = ScannedContent.Payment(merchantName = "Padaria Central", city = "Sao Paulo", amount = "25.50", currencyCode = "986", pix = true)
        val dollars = ScannedContent.Payment(merchantName = "Corner Store", city = null, amount = "42.50", currencyCode = "840")

        assertEquals("Pago Pix a Padaria Central, Sao Paulo por 25,50 reales, código QR", contentDescriptionFor(resources, pix, BarcodeFormatName.QR_CODE))
        assertEquals("Pago a Corner Store por 42,50 dólares estadounidenses, código QR", contentDescriptionFor(resources, dollars, BarcodeFormatName.QR_CODE))
    }

    @Config(qualifiers = "es")
    @Test
    fun `a payment with a peso amount is announced in Spanish`() {
        val content = ScannedContent.Payment(
            merchantName = "Kiosco de Prueba",
            city = "Buenos Aires",
            amount = "1500.50",
            currencyCode = "032",
        )

        assertEquals(
            "Pago a Kiosco de Prueba, Buenos Aires por 1500,50 pesos, código QR",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `a gs1 product with an expiry and a batch is announced in Spanish, gtin never spoken`() {
        val content = ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2027, 8, 31), batch = "L2309A")

        val sentence = contentDescriptionFor(resources, content, BarcodeFormatName.DATA_MATRIX)

        assertEquals("Producto, vence el 31 de agosto de 2027, lote L2309A, código Data Matrix", sentence)
        assertFalse(sentence.contains("07622300123456"), "the GTIN is shown in details only, never spoken")
    }

    @Config(qualifiers = "es")
    @Test
    fun `a gs1-looking code that failed validation is announced generically in Spanish`() {
        assertEquals(
            "No se pudieron leer los datos del producto con seguridad, código Data Matrix",
            contentDescriptionFor(resources, ScannedContent.Gs1Unreadable(raw = "01-invalid"), BarcodeFormatName.DATA_MATRIX),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `a Wi-Fi network is announced in Spanish, never the password`() {
        val content = ScannedContent.Wifi(ssid = "CafeNet", security = ScannedContent.WifiSecurity.WPA, hasPassword = true)

        val sentence = contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE)

        assertEquals("Red Wi-Fi CafeNet, con contraseña, código QR", sentence)
        assertFalse(sentence.contains("hunter2"))
    }

    // -- Link warnings are part of the sentence --------------------------------

    @Test
    fun `a look-alike link appends its warning after the format, in English`() {
        val content = ScannedContent.WebLink(host = "mercadopaago.example", secure = true, url = "https://mercadopaago.example/")

        assertEquals(
            "Link to mercadopaago.example, QR code. Attention: Its name looks like Mercado Pago, but it is not its official site.",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `several warnings follow one another in the details order, with no doubled period`() {
        val content = ScannedContent.WebLink(host = "mercadopaago.example", secure = false, url = "http://mercadopaago.example:8080/")

        val sentence = contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE)

        assertEquals(
            "Unsecured link to mercadopaago.example, QR code. Attention: " +
                "It does not use a secure connection. It uses an unusual port. " +
                "Its name looks like Mercado Pago, but it is not its official site.",
            sentence,
        )
        assertFalse(sentence.contains(".."), "no doubled period: $sentence")
    }

    @Test
    fun `a link with no warning keeps its sentence unchanged`() {
        val content = ScannedContent.WebLink(host = "example.com", secure = true, url = "https://example.com/")

        assertEquals("Link to example.com, QR code", contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE))
    }

    @Test
    fun `a GS1 Digital Link appends its link warnings too`() {
        val content = ScannedContent.Gs1Product(
            gtin = "07622300123456",
            link = "https://mercadopaago.example/01/07622300123456",
        )

        assertEquals(
            "Product, QR code. Attention: Its name looks like Mercado Pago, but it is not its official site.",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `a look-alike link appends its warning in Spanish`() {
        val content = ScannedContent.WebLink(host = "mercadopaago.example", secure = true, url = "https://mercadopaago.example/")

        assertEquals(
            "Enlace a mercadopaago.example, código QR. Atención: El nombre se parece a Mercado Pago, pero no es su sitio oficial.",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `several warnings are joined in Spanish`() {
        val content = ScannedContent.WebLink(host = "mercadopaago.example", secure = false, url = "http://mercadopaago.example:8080/")

        assertEquals(
            "Enlace no seguro a mercadopaago.example, código QR. Atención: " +
                "No usa una conexión segura. Usa un puerto inusual. " +
                "El nombre se parece a Mercado Pago, pero no es su sitio oficial.",
            contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE),
        )
    }

    // -- scanWarningsFor: the same sentences, as data -----------------------------------------

    @Test
    fun `scan warnings carry a kind and the exact spoken sentence for each link warning`() {
        val content = ScannedContent.WebLink(host = "mercadopaago.example", secure = false, url = "http://mercadopaago.example:8080/")

        assertEquals(
            listOf(
                ScanWarning(ScanWarningKind.NOT_HTTPS, "It does not use a secure connection."),
                ScanWarning(ScanWarningKind.UNUSUAL_PORT, "It uses an unusual port."),
                ScanWarning(ScanWarningKind.LOOKALIKE_BRAND, "Its name looks like Mercado Pago, but it is not its official site."),
            ),
            scanWarningsFor(resources, content),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `scan warning messages are in the SenseScan language`() {
        val content = ScannedContent.WebLink(host = "mercadopaago.example", secure = true, url = "https://mercadopaago.example/")

        assertEquals(
            listOf(ScanWarning(ScanWarningKind.LOOKALIKE_BRAND, "El nombre se parece a Mercado Pago, pero no es su sitio oficial.")),
            scanWarningsFor(resources, content),
        )
    }

    @Test
    fun `scan warnings cover a GS1 Digital Link and are empty for everything else`() {
        val product = ScannedContent.Gs1Product(gtin = "07622300123456", link = "http://example.com/01/07622300123456")

        assertEquals(listOf(ScanWarningKind.NOT_HTTPS), scanWarningsFor(resources, product).map { it.kind })
        assertEquals(emptyList(), scanWarningsFor(resources, ScannedContent.PlainText("hola")))
        assertEquals(emptyList(), scanWarningsFor(resources, ScannedContent.Gs1Product(gtin = "07622300123456")))
    }

    // -- S1: a one-dimensional barcode that holds only text ------------------------------------

    @Test
    fun `plain text in a Code 128 barcode says it does not identify a product, in English`() {
        assertEquals(
            "MXNCL6605H, Code 128 barcode. This code does not identify a product. " +
                "It is usually a serial number or an internal code.",
            contentDescriptionFor(resources, ScannedContent.PlainText("MXNCL6605H"), BarcodeFormatName.CODE_128),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `plain text in a Code 128 barcode says it does not identify a product, in Spanish`() {
        assertEquals(
            "MXNCL6605H, código de barras Code 128. Este código no identifica un producto. " +
                "Suele ser un número de serie o un código interno.",
            contentDescriptionFor(resources, ScannedContent.PlainText("MXNCL6605H"), BarcodeFormatName.CODE_128),
        )
    }

    // -- I3: an ITF of 14 digits or more that is not a GTIN-14 is usually an invoice's cash payment code ----

    // 12345678901231 is a valid GTIN-14 (GS1 mod-10); 12345678901234 is the same body with a wrong check digit.
    private val validGtin14 = "12345678901231"
    private val invalidCheck14 = "12345678901234"
    private val itf50 = "12345678901234567890123456789012345678901234567890"

    @Test
    fun `an ITF of 14 digits with a wrong GTIN check digit says it is the payment code, in English`() {
        assertEquals(
            "$invalidCheck14, ITF barcode. On invoices, it is usually the payment code.",
            contentDescriptionFor(resources, ScannedContent.PlainText(invalidCheck14), BarcodeFormatName.ITF),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `an ITF of 14 digits with a wrong GTIN check digit says it is the payment code, in Spanish`() {
        assertEquals(
            "$invalidCheck14, código de barras ITF. En facturas, suele ser el código para pagar.",
            contentDescriptionFor(resources, ScannedContent.PlainText(invalidCheck14), BarcodeFormatName.ITF),
        )
    }

    @Test
    fun `a 50-digit ITF says it is the payment code, in English`() {
        assertEquals(
            "$itf50, ITF barcode. On invoices, it is usually the payment code.",
            contentDescriptionFor(resources, ScannedContent.PlainText(itf50), BarcodeFormatName.ITF),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `a 50-digit ITF says it is the payment code, in Spanish`() {
        assertEquals(
            "$itf50, código de barras ITF. En facturas, suele ser el código para pagar.",
            contentDescriptionFor(resources, ScannedContent.PlainText(itf50), BarcodeFormatName.ITF),
        )
    }

    @Test
    fun `an ITF-14 that is a valid GTIN-14 keeps the generic note`() {
        assertEquals(
            "$validGtin14, ITF barcode. This code does not identify a product. It is usually a serial number or an internal code.",
            contentDescriptionFor(resources, ScannedContent.PlainText(validGtin14), BarcodeFormatName.ITF),
        )
    }

    @Test
    fun `a short ITF keeps the generic note`() {
        assertEquals(
            "1234567890, ITF barcode. This code does not identify a product. It is usually a serial number or an internal code.",
            contentDescriptionFor(resources, ScannedContent.PlainText("1234567890"), BarcodeFormatName.ITF),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `a valid GTIN-14 and a short ITF keep the generic note in Spanish`() {
        listOf(validGtin14, "1234567890").forEach { digits ->
            assertEquals(
                "$digits, código de barras ITF. Este código no identifica un producto. Suele ser un número de serie o un código interno.",
                contentDescriptionFor(resources, ScannedContent.PlainText(digits), BarcodeFormatName.ITF),
            )
        }
    }

    @Test
    fun `a long digit string in another one-dimensional format keeps the generic note`() {
        val sentence = contentDescriptionFor(resources, ScannedContent.PlainText(itf50), BarcodeFormatName.CODE_39)
        assertTrue(sentence.endsWith("This code does not identify a product. It is usually a serial number or an internal code."), sentence)
    }

    // -- I7: a Code 128 of 36 digits or more is usually an invoice's payment code ---------------

    // AySA and ABL Vicente López print a 48-digit Code 128; a FedEx label carries up to 34 digits.
    private val code128Payment48 = "123456789012345678901234567890123456789012345678"
    private val code128Shipping34 = "1234567890123456789012345678901234"

    @Test
    fun `a 48-digit Code 128 says it is the payment code, in English`() {
        assertEquals(
            "$code128Payment48, Code 128 barcode. On invoices, it is usually the payment code.",
            contentDescriptionFor(resources, ScannedContent.PlainText(code128Payment48), BarcodeFormatName.CODE_128),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `a 48-digit Code 128 says it is the payment code, in Spanish`() {
        assertEquals(
            "$code128Payment48, código de barras Code 128. En facturas, suele ser el código para pagar.",
            contentDescriptionFor(resources, ScannedContent.PlainText(code128Payment48), BarcodeFormatName.CODE_128),
        )
    }

    @Test
    fun `a Code 128 of exactly 36 digits says it is the payment code`() {
        val sentence = contentDescriptionFor(resources, ScannedContent.PlainText(code128Payment48.take(36)), BarcodeFormatName.CODE_128)
        assertTrue(sentence.endsWith("On invoices, it is usually the payment code."), sentence)
    }

    @Test
    fun `a 34-digit Code 128 such as a shipping label keeps the generic note`() {
        val sentence = contentDescriptionFor(resources, ScannedContent.PlainText(code128Shipping34), BarcodeFormatName.CODE_128)
        assertTrue(sentence.endsWith("This code does not identify a product. It is usually a serial number or an internal code."), sentence)
    }

    @Test
    fun `a long Code 128 with letters does not say it is the payment code`() {
        val sentence = contentDescriptionFor(resources, ScannedContent.PlainText("AR" + code128Payment48), BarcodeFormatName.CODE_128)
        assertTrue(!sentence.contains("payment code"), sentence)
    }

    // -- opaque encoded text is announced, not dictated ---------------------------------

    private val encodedToken = "eyJ0b2tlbiI6IkFCQ0RFRjEyMzQ1Njc4OTBhYmNkZWYiLCJleHAiOjE3NjAwMDAwMDB9Zm9vYmFy="

    @Test
    fun `encoded plain text says it holds encoded data instead of dictating it, in English`() {
        assertEquals(
            "Encoded data, no text to read, QR code. " +
                "It is usually meant for the app of whoever created it, for example to sign in.",
            contentDescriptionFor(resources, ScannedContent.PlainText(encodedToken), BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `encoded plain text says it holds encoded data instead of dictating it, in Spanish`() {
        assertEquals(
            "Datos codificados, sin texto para leer, código QR. " +
                "Suele ser para la app de quien lo creó, por ejemplo para iniciar sesión.",
            contentDescriptionFor(resources, ScannedContent.PlainText(encodedToken), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `the encoded note replaces the text barcode note in a one-dimensional code`() {
        assertEquals(
            "Encoded data, no text to read, Code 128 barcode. " +
                "It is usually meant for the app of whoever created it, for example to sign in.",
            contentDescriptionFor(resources, ScannedContent.PlainText(encodedToken), BarcodeFormatName.CODE_128),
        )
    }

    @Test
    fun `every one-dimensional text barcode gets the note`() {
        listOf(
            BarcodeFormatName.CODE_128,
            BarcodeFormatName.CODE_39,
            BarcodeFormatName.CODE_93,
            BarcodeFormatName.CODABAR,
            BarcodeFormatName.ITF,
        ).forEach { format ->
            val sentence = contentDescriptionFor(resources, ScannedContent.PlainText("AB12"), format)
            assertTrue(sentence.endsWith("This code does not identify a product. It is usually a serial number or an internal code."), sentence)
        }
    }

    @Test
    fun `plain text in a two-dimensional code or an unknown format gets no note`() {
        listOf(BarcodeFormatName.QR_CODE, BarcodeFormatName.DATA_MATRIX, BarcodeFormatName.PDF417, BarcodeFormatName.AZTEC, BarcodeFormatName.UNKNOWN, null)
            .forEach { format ->
                val sentence = contentDescriptionFor(resources, ScannedContent.PlainText("hello"), format)
                assertFalse(sentence.contains("does not identify a product"), sentence)
            }
    }

    @Test
    fun `a product number and a typed kind in a one-dimensional barcode get no note`() {
        assertFalse(
            contentDescriptionFor(resources, ScannedContent.ProductNumber("7790895000997"), BarcodeFormatName.EAN_13)
                .contains("does not identify a product"),
        )
        assertFalse(
            contentDescriptionFor(resources, ScannedContent.Phone("+5491122334455"), BarcodeFormatName.CODE_128)
                .contains("does not identify a product"),
        )
    }

    // -- scanErrorFor: the ready-made message of each reason ----------------------------------

    @Test
    fun `each error reason has its message in English`() {
        assertEquals(
            listOf(
                "Camera permission was denied. Open this app's system settings and allow the camera to use live guidance.",
                "This device has no back camera. You can read codes from an image.",
                "The camera could not be started. Try again.",
                "Could not open the image.",
                "No code found in the image.",
            ),
            listOf(
                ScanErrorReason.CAMERA_PERMISSION_DENIED,
                ScanErrorReason.NO_CAMERA,
                ScanErrorReason.CAMERA_FAILED,
                ScanErrorReason.IMAGE_UNREADABLE,
                ScanErrorReason.NO_CODE_FOUND,
            ).map { scanErrorFor(resources, it).message },
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `each error reason has its message in Spanish`() {
        assertEquals(
            listOf(
                "Se denegó el permiso de cámara. Abre los ajustes del sistema de esta app y permite la cámara para usar la guía en vivo.",
                "Este dispositivo no tiene cámara trasera. Puedes leer códigos desde una imagen.",
                "No se pudo iniciar la cámara. Inténtalo de nuevo.",
                "No se pudo abrir la imagen.",
                "No se encontró ningún código en la imagen.",
            ),
            ScanErrorReason.values().map { scanErrorFor(resources, it).message },
        )
    }
}
