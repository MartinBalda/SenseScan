package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.Gs1Decimal
import com.sensescan.guidance.content.Gs1Price
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.content.webLinkOf
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The whole result sentence, kind by kind, then its tail (format name, notes, opens-in and
 * warnings). Expectations are copied from `ScannedContentWordingTest`, `LinkOpensInAppTest`,
 * `LinkOpensInAppFollowUpTest` and the `*ResultTest` classes in `:ui-android`. Dates and invoice
 * amounts are platform locale data, so they are composed here with the core formatters; the literal
 * values are pinned on the JVM by `ContentDescriptionJvmTest`.
 */
class ContentDescriptionTest {

    private val today = Gs1Date(2026, 11, 25)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", "US"), today)

    private fun en(content: ScannedContent, format: BarcodeFormat? = BarcodeFormat.QR_CODE, productName: String? = null, opensIn: String? = null) =
        contentDescriptionFor(english, content, format, productName, opensIn)

    private fun es(content: ScannedContent, format: BarcodeFormat? = BarcodeFormat.QR_CODE, productName: String? = null, opensIn: String? = null) =
        contentDescriptionFor(spanish, content, format, productName, opensIn)

    private val secureLink = ScannedContent.WebLink(host = "example.com", secure = true, url = "https://example.com")
    private val lookalike = ScannedContent.WebLink(host = "mercadopaago.example", secure = true, url = "https://mercadopaago.example/")
    private val lookalikeOnPort = ScannedContent.WebLink(host = "mercadopaago.example", secure = false, url = "http://mercadopaago.example:8080/")

    // -- Links -----------------------------------------------------------------------------

    @Test
    fun `a link names its host or registrable domain then its warnings in English`() {
        assertEquals("Link to example.com, QR code", en(secureLink))
        assertEquals(
            "Unsecured link to example.com, QR code. Attention: It does not use a secure connection.",
            en(ScannedContent.WebLink(host = "example.com", secure = false, url = "http://example.com")),
        )
        assertEquals(
            "Link to sitiotrucho.com, QR code. Attention: Its name includes another domain, mercadopago.com.ar, before the real one.",
            en(
                ScannedContent.WebLink(
                    host = "mercadopago.com.ar.sitiotrucho.com",
                    secure = true,
                    url = "https://mercadopago.com.ar.sitiotrucho.com",
                    registrableDomain = "sitiotrucho.com",
                ),
            ),
        )
        assertEquals(
            "Link to 192.168.0.1, QR code. Attention: It uses an IP address instead of a name.",
            en(ScannedContent.WebLink(host = "192.168.0.1", secure = true, url = "https://192.168.0.1")),
        )
    }

    @Test
    fun `several link warnings follow one another in the details order`() {
        assertEquals(
            "Link to mercadopaago.example, QR code. Attention: Its name looks like Mercado Pago, but it is not its official site.",
            en(lookalike),
        )
        assertEquals(
            "Unsecured link to mercadopaago.example, QR code. Attention: " +
                "It does not use a secure connection. It uses an unusual port. " +
                "Its name looks like Mercado Pago, but it is not its official site.",
            en(lookalikeOnPort),
        )
    }

    @Test
    fun `a link and its warnings in Spanish`() {
        assertEquals("Enlace a example.com, código QR", es(secureLink))
        assertEquals(
            "Enlace a mercadopaago.example, código QR. Atención: El nombre se parece a Mercado Pago, pero no es su sitio oficial.",
            es(lookalike),
        )
        assertEquals(
            "Enlace no seguro a mercadopaago.example, código QR. Atención: " +
                "No usa una conexión segura. Usa un puerto inusual. " +
                "El nombre se parece a Mercado Pago, pero no es su sitio oficial.",
            es(lookalikeOnPort),
        )
    }

    @Test
    fun `a link that opens in an app names it before the format`() {
        val appLink = webLinkOf("https://www.mercadolibre.com.ar/ofertas") as ScannedContent.WebLink
        assertEquals("Link to mercadolibre.com.ar, opens in Mercado Libre, QR code", en(appLink, opensIn = "Mercado Libre"))
        assertEquals("Link to mercadolibre.com.ar, QR code", en(appLink))
        assertEquals("Enlace a mercadolibre.com.ar, se abre en Mercado Libre, código QR", es(appLink, opensIn = "Mercado Libre"))
        val unsecured = webLinkOf("http://wa.me/5491112345678") as ScannedContent.WebLink
        val sentence = en(unsecured, opensIn = "WhatsApp")
        assertTrue(sentence.startsWith("Unsecured link to wa.me, opens in WhatsApp, QR code"), sentence)
    }

    @Test
    fun `a derived link says where it opens before the format`() {
        val gs1 = ScannedContent.Gs1Product(gtin = "07790895000997", link = "https://id.gs1.org/01/07790895000997")
        assertEquals("Product, opens in WhatsApp, QR code", en(gs1, opensIn = "WhatsApp"))
        assertEquals("Producto, se abre en WhatsApp, código QR", es(gs1, opensIn = "WhatsApp"))
        assertEquals("Product, QR code", en(gs1))

        val date = Gs1Date(2020, 10, 13)
        val arca = ScannedContent.ArcaInvoice(date, "30000000007", "12100", "DOL", "10", "1", "94", "https://www.afip.gob.ar/fe/qr/?p=abc")
        val arcaSentence = en(arca, opensIn = "WhatsApp")
        assertTrue(arcaSentence.startsWith("Electronic invoice, "), arcaSentence)
        assertTrue(arcaSentence.endsWith(", issuer CUIT 30-00000000-7, opens in WhatsApp, QR code"), arcaSentence)
        val spain = ScannedContent.SpainInvoice(
            "89890001K",
            "12345678-G33",
            date,
            "241.40",
            "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K",
        )
        val spainSentence = en(spain, opensIn = "WhatsApp")
        assertTrue(spainSentence.startsWith("Spanish invoice, "), spainSentence)
        assertTrue(spainSentence.endsWith(", issuer NIF 89890001K, opens in WhatsApp, QR code"), spainSentence)
    }

    @Test
    fun `a GS1 Digital Link appends its link warnings too`() {
        val product = ScannedContent.Gs1Product(gtin = "07622300123456", link = "https://mercadopaago.example/01/07622300123456")
        assertEquals("Product, QR code. Attention: Its name looks like Mercado Pago, but it is not its official site.", en(product))
    }

    // -- Network, messages, contacts and events --------------------------------------------

    @Test
    fun `Wi-Fi phone email SMS and map location in English`() {
        val secured = ScannedContent.Wifi(ssid = "CafeNet", security = ScannedContent.WifiSecurity.WPA, hasPassword = true)
        assertEquals("Wi-Fi network CafeNet, with password, QR code", en(secured))
        assertEquals(
            "Wi-Fi network CafeGuest, open, QR code",
            en(ScannedContent.Wifi(ssid = "CafeGuest", security = ScannedContent.WifiSecurity.OPEN, hasPassword = false)),
        )
        assertEquals("Phone number +54 11 2233 4455, QR code", en(ScannedContent.Phone("+54 11 2233 4455")))
        assertEquals("Email address ana@example.com, QR code", en(ScannedContent.Email("ana@example.com")))
        assertEquals(
            "Email address ana@example.com, subject Meeting, message See you at 10, QR code",
            en(ScannedContent.Email("ana@example.com", subject = "Meeting", body = "See you at 10")),
        )
        assertEquals("Text message to +5491122334455, QR code", en(ScannedContent.Sms("+5491122334455")))
        assertEquals(
            "Text message to +5491122334455, message On my way, QR code",
            en(ScannedContent.Sms("+5491122334455", message = "On my way")),
        )
        assertEquals("Map location, QR code", en(ScannedContent.GeoPoint(-34.6, -58.4)))
    }

    @Test
    fun `Wi-Fi email and SMS in Spanish`() {
        val secured = ScannedContent.Wifi(ssid = "CafeNet", security = ScannedContent.WifiSecurity.WPA, hasPassword = true)
        assertEquals("Red Wi-Fi CafeNet, con contraseña, código QR", es(secured))
        assertEquals(
            "Correo electrónico ana@example.com, asunto Meeting, mensaje See you at 10, código QR",
            es(ScannedContent.Email("ana@example.com", subject = "Meeting", body = "See you at 10")),
        )
        assertEquals(
            "Mensaje de texto a +5491122334455, mensaje On my way, código QR",
            es(ScannedContent.Sms("+5491122334455", message = "On my way")),
        )
    }

    @Test
    fun `contacts and calendar events are named or generic`() {
        assertEquals("Contact Martín, QR code", en(ScannedContent.Contact(name = "Martín")))
        assertEquals("Contact card, QR code", en(ScannedContent.Contact(name = null)))
        assertEquals("Contact card, QR code", en(ScannedContent.Contact(name = "   ")))
        assertEquals("Calendar event Team sync, QR code", en(ScannedContent.CalendarEvent(summary = "Team sync")))
        assertEquals("Calendar event, QR code", en(ScannedContent.CalendarEvent(summary = null)))
    }

    // -- Payments and invoices -------------------------------------------------------------

    @Test
    fun `a payment and an unreadable payment`() {
        assertEquals(
            "Payment to Corner Store, Springfield for 42.50, QR code",
            en(ScannedContent.Payment(merchantName = "Corner Store", city = "Springfield", amount = "42.50", currencyCode = "124")),
        )
        assertEquals(
            "Payment to Corner Store, QR code. Attention: the amount in this code is not valid. Check it with whoever is charging you before you pay.",
            en(ScannedContent.Payment(merchantName = "Corner Store", city = null, amount = "not-a-number", currencyCode = "840")),
        )
        assertEquals(
            "Pago UPI a Kiosco Prueba, código QR. Atención: el monto de este código no es válido. Confírmalo con quien cobra antes de pagar.",
            es(ScannedContent.UpiPayment(payeeName = "Kiosco Prueba", amount = "1e999999999", currency = "INR", note = null)),
        )
        assertEquals(
            "Payment code SenseScan cannot read; it is not known who the money goes to, QR code",
            en(ScannedContent.UnreadablePayment),
        )
        assertEquals(
            "Código de pago que SenseScan no puede leer; no se sabe a quién va el dinero, código QR",
            es(ScannedContent.UnreadablePayment),
        )
    }

    @Test
    fun `Chilean Spanish and ARCA invoices name the document date total and issuer`() {
        val chileDate = Gs1Date(2024, 9, 8)
        val receipt = ScannedContent.ChileTaxStamp(
            issuerRut = "97975000-5",
            documentType = "39",
            folio = "27",
            date = chileDate,
            amount = "502946",
            firstItem = "Cajon AFECTO",
        )
        val chileTotal = invoiceAmountText(english, "502946", "CLP", invoiceAmountLocale(english, receipt))
        assertEquals(
            "Chilean electronic receipt, ${formatGs1Date(chileDate, english.locale)}, total $chileTotal, issuer RUT 97975000-5, PDF417 code",
            en(receipt, BarcodeFormat.PDF417),
        )
        assertTrue(en(receipt.copy(documentType = "33"), BarcodeFormat.PDF417).startsWith("Chilean electronic invoice, "))
        assertTrue(en(receipt.copy(documentType = "61"), BarcodeFormat.PDF417).startsWith("Chilean electronic tax document, "))
        assertTrue(es(receipt, BarcodeFormat.PDF417).startsWith("Boleta electrónica chilena, "))
        assertTrue(es(receipt.copy(documentType = "33"), BarcodeFormat.PDF417).startsWith("Factura electrónica chilena, "))
        assertTrue(es(receipt.copy(documentType = "61"), BarcodeFormat.PDF417).startsWith("Documento tributario electrónico chileno, "))

        val spainDate = Gs1Date(2024, 9, 1)
        val spain = ScannedContent.SpainInvoice(
            issuerNif = "89890001K",
            invoiceNumber = "12345678-G33",
            date = spainDate,
            amount = "241.40",
            url = "https://example.es/",
        )
        val spainTotal = invoiceAmountText(spanish, "241.40", "EUR", invoiceAmountLocale(spanish, spain))
        assertEquals(
            "Factura española, ${formatGs1Date(spainDate, spanish.locale)}, total $spainTotal, NIF del emisor 89890001K, código QR",
            es(spain),
        )

        val arcaDate = Gs1Date(2020, 10, 13)
        val arca = ScannedContent.ArcaInvoice(
            date = arcaDate,
            issuerCuit = "30000000007",
            amount = "12100",
            currency = "DOL",
            pointOfSale = "10",
            voucherType = "1",
            voucherNumber = "94",
            url = "https://www.arca.gob.ar/fe/qr/?p=abc",
        )
        val arcaTotal = invoiceAmountText(english, "12100", "DOL", invoiceAmountLocale(english, arca))
        assertEquals(
            "Electronic invoice, ${formatGs1Date(arcaDate, english.locale)}, total $arcaTotal, issuer CUIT 30-00000000-7, QR code",
            en(arca),
        )
    }

    // -- GS1 -------------------------------------------------------------------------------

    @Test
    fun `GS1 products and unreadable GS1 data`() {
        val expired = ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2020, 1, 1))
        assertEquals("Product, expired on ${formatGs1Date(Gs1Date(2020, 1, 1), english.locale)}, QR code", en(expired))
        assertEquals("Product data could not be read safely, QR code", en(ScannedContent.Gs1Unreadable(raw = "01-invalid")))
        assertEquals(
            "No se pudieron leer los datos del producto con seguridad, código Data Matrix",
            es(ScannedContent.Gs1Unreadable(raw = "01-invalid"), BarcodeFormat.DATA_MATRIX),
        )
    }

    // -- Identity documents ----------------------------------------------------------------

    @Test
    fun `identity documents name only the type and the names`() {
        val dni = ScannedContent.ArgentineDni(
            procedureNumber = "00000000001", surnames = "PEREZ GOMEZ", givenNames = "ANA LUCIA", sex = "F",
            documentNumber = "10000001", copyLetter = "A", birthDate = Gs1Date(1990, 2, 1), issueDate = Gs1Date(2020, 4, 3),
            cuilFragment = "123",
        )
        assertEquals("Argentine DNI, Perez Gomez Ana Lucia, PDF417 code", en(dni, BarcodeFormat.PDF417))
        assertEquals("DNI argentino, Perez Gomez Ana Lucia, código PDF417", es(dni, BarcodeFormat.PDF417))

        val license = ScannedContent.DriverLicense(
            firstName = "MICHAEL", middleName = "JOHN", lastName = "SAMPLE", sex = "M", licenseNumber = "T64235789",
            birthDate = Gs1Date(1991, 6, 22), issueDate = Gs1Date(2017, 6, 22), expiryDate = Gs1Date(2025, 6, 22),
            address = "2300 WEST BROAD STREET, RICHMOND, VA 232690000", issuer = "VA", country = "USA",
        )
        assertEquals("Driver's license, Michael Sample, PDF417 code", en(license, BarcodeFormat.PDF417))
        assertEquals("Licencia de conducir, Michael Sample, código PDF417", es(license, BarcodeFormat.PDF417))
        assertEquals("Driver's license, Sample, PDF417 code", en(ScannedContent.DriverLicense(lastName = "SAMPLE"), BarcodeFormat.PDF417))

        val ontario = ScannedContent.HealthCard(
            issuer = ScannedContent.HealthCardIssuer.ONTARIO,
            name = "ANA PEREZ",
            healthNumber = "1234-567-897-XY",
            cardNumber = "AB1234567",
            birthDate = Gs1Date(1990, 1, 2),
            issueDate = Gs1Date(2020, 3, 4),
            expiryDate = Gs1Date(2025, 1, 2),
        )
        val quebec = ScannedContent.HealthCard(
            issuer = ScannedContent.HealthCardIssuer.QUEBEC,
            name = "ANA PEREZ",
            healthNumber = "PERA 9001 0212",
            sex = "F",
            birthDate = Gs1Date(1990, 1, 2),
            expiryDate = Gs1Date(2027, 10, 31),
        )
        assertEquals("Ontario health card, Ana Perez, PDF417 code", en(ontario, BarcodeFormat.PDF417))
        assertEquals("Quebec health card, Ana Perez, PDF417 code", en(quebec, BarcodeFormat.PDF417))
        assertEquals("Tarjeta de salud de Ontario, Ana Perez, código PDF417", es(ontario, BarcodeFormat.PDF417))
        assertEquals("Tarjeta de salud de Quebec, Ana Perez, código PDF417", es(quebec, BarcodeFormat.PDF417))

        val taxCode = ScannedContent.ItalianTaxCode(code = "RSSMRA80A01H501U", birthDate = Gs1Date(1980, 1, 1), sex = "M")
        assertEquals("Italian tax code, Code 39 barcode", en(taxCode, BarcodeFormat.CODE_39))
        assertEquals("Código fiscal italiano, código de barras Code 39", es(taxCode, BarcodeFormat.CODE_39))
    }

    // -- Two-factor, binary data, product numbers and plain text ---------------------------

    @Test
    fun `a WhatsApp or Telegram link says whose chat it opens and its message`() {
        assertEquals("WhatsApp chat with +5491112345678, QR code", en(webLinkOf("https://wa.me/5491112345678")))
        assertEquals("Chat de WhatsApp con +5491112345678, código QR", es(webLinkOf("https://wa.me/5491112345678")))
        assertEquals(
            "Chat de WhatsApp con +5491112345678, mensaje Hola, quiero información, código QR",
            es(webLinkOf("https://wa.me/5491112345678?text=Hola%2C%20quiero%20informaci%C3%B3n")),
        )
        assertEquals("Chat de WhatsApp, código QR", es(webLinkOf("https://wa.me/message/ABCDEFGHIJ1")))
        assertEquals("Invitación a un grupo de WhatsApp, código QR", es(webLinkOf("https://chat.whatsapp.com/AbCdEf123456")))
        assertEquals("Chat de Telegram con @panaderia_lola, código QR", es(webLinkOf("https://t.me/panaderia_lola")))
        assertEquals("Telegram chat with @panaderia_lola, QR code", en(webLinkOf("https://t.me/panaderia_lola")))
        assertEquals("Invitación a un grupo de Telegram, código QR", es(webLinkOf("https://t.me/+AbCdEf123456")))
    }

    @Test
    fun `a recognized link no longer says which app opens it but other links still do`() {
        assertEquals("Chat de WhatsApp con +5491112345678, código QR", es(webLinkOf("https://wa.me/5491112345678"), opensIn = "WhatsApp"))
        assertEquals("Enlace a example.com, se abre en Ejemplo, código QR", es(webLinkOf("https://www.example.com/x"), opensIn = "Ejemplo"))
    }

    @Test
    fun `a social network link says whose profile page or channel it is`() {
        assertEquals("Perfil de Instagram @panaderia.lola, código QR", es(webLinkOf("https://www.instagram.com/panaderia.lola/")))
        assertEquals("Instagram profile @panaderia.lola, QR code", en(webLinkOf("https://www.instagram.com/panaderia.lola/")))
        assertEquals("Página de Facebook panaderialola, código QR", es(webLinkOf("https://www.facebook.com/panaderialola")))
        assertEquals("Facebook page panaderialola, QR code", en(webLinkOf("https://www.facebook.com/panaderialola")))
        assertEquals("Perfil de TikTok @panaderia.lola, código QR", es(webLinkOf("https://www.tiktok.com/@panaderia.lola")))
        assertEquals("Perfil de X @lola_pan, código QR", es(webLinkOf("https://x.com/lola_pan")))
        assertEquals("Perfil de LinkedIn, código QR", es(webLinkOf("https://www.linkedin.com/in/lola-perez-1234/")))
        assertEquals("LinkedIn profile, QR code", en(webLinkOf("https://www.linkedin.com/in/lola-perez-1234/")))
        assertEquals("Página de LinkedIn, código QR", es(webLinkOf("https://www.linkedin.com/company/panaderia-lola")))
        assertEquals("Canal de YouTube @panaderialola, código QR", es(webLinkOf("https://www.youtube.com/@panaderialola")))
        assertEquals("YouTube channel @panaderialola, QR code", en(webLinkOf("https://www.youtube.com/@panaderialola")))
        assertEquals("Video de YouTube, código QR", es(webLinkOf("https://youtu.be/abcdefghijk")))
        assertEquals("YouTube video, QR code", en(webLinkOf("https://youtu.be/abcdefghijk")))
    }

    @Test
    fun `a look-alike or insecure social link keeps its plain link sentence`() {
        assertEquals("Enlace no seguro a wa.me, código QR", es(webLinkOf("http://wa.me/5491112345678")).substringBefore(". Atención"))
        assertEquals("Enlace a example.com, código QR", es(webLinkOf("https://wa.me.example.com/5491112345678")).substringBefore(". Atención"))
    }

    @Test
    fun `a passkey sign-in code says what it is and what it is for and never its digits`() {
        assertEquals(
            "Passkey sign-in code. It lets you sign in to an account on a computer using your phone. " +
                "It works only once and expires in a few minutes, QR code",
            en(ScannedContent.PasskeySignIn),
        )
        assertEquals(
            "Código de inicio de sesión con clave de paso. Sirve para entrar a una cuenta en una computadora " +
                "usando tu teléfono. Se usa una sola vez y vence en pocos minutos, código QR",
            es(ScannedContent.PasskeySignIn),
        )
    }

    @Test
    fun `a two-factor export and binary data say nothing of their payload`() {
        assertEquals("Google Authenticator export; its keys are not shown, QR code", en(ScannedContent.TwoFactorExport))
        assertEquals("Exportación de Google Authenticator; sus claves no se muestran, código QR", es(ScannedContent.TwoFactorExport))
        assertEquals(
            "Transport ticket; its data cannot be read as text, Aztec code",
            en(ScannedContent.BinaryData(transportTicket = true), BarcodeFormat.AZTEC),
        )
        assertEquals("Binary data that cannot be read as text, QR code", en(ScannedContent.BinaryData(transportTicket = false)))
        assertEquals(
            "Boleto de transporte; sus datos no se pueden leer como texto, código Aztec",
            es(ScannedContent.BinaryData(transportTicket = true), BarcodeFormat.AZTEC),
        )
        assertEquals("Datos binarios que no se pueden leer como texto, código QR", es(ScannedContent.BinaryData(transportTicket = false)))
    }

    @Test
    fun `a product number is its digits or its known name and plain text is its value`() {
        assertEquals("0012345678905, EAN-13 barcode", en(ScannedContent.ProductNumber("0012345678905"), BarcodeFormat.EAN_13))
        assertEquals("Dove soap, EAN-13 barcode", en(ScannedContent.ProductNumber("0012345678905"), BarcodeFormat.EAN_13, productName = "Dove soap"))
        assertEquals("just some text, QR code", en(ScannedContent.PlainText("just some text")))
    }

    // -- The tail: notes and warnings ------------------------------------------------------

    private val textBarcodeNote = "This code does not identify a product. It is usually a serial number or an internal code."
    private val itf50 = "12345678901234567890123456789012345678901234567890"
    private val code128Payment48 = "123456789012345678901234567890123456789012345678"
    private val encodedToken = "eyJ0b2tlbiI6IkFCQ0RFRjEyMzQ1Njc4OTBhYmNkZWYiLCJleHAiOjE3NjAwMDAwMDB9Zm9vYmFy="

    @Test
    fun `plain text in a one-dimensional text barcode gets the note in English and Spanish`() {
        assertEquals("MXNCL6605H, Code 128 barcode. $textBarcodeNote", en(ScannedContent.PlainText("MXNCL6605H"), BarcodeFormat.CODE_128))
        assertEquals(
            "MXNCL6605H, código de barras Code 128. Este código no identifica un producto. " +
                "Suele ser un número de serie o un código interno.",
            es(ScannedContent.PlainText("MXNCL6605H"), BarcodeFormat.CODE_128),
        )
        listOf(BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.CODE_93, BarcodeFormat.CODABAR, BarcodeFormat.ITF).forEach { format ->
            val sentence = en(ScannedContent.PlainText("AB12"), format)
            assertTrue(sentence.endsWith(textBarcodeNote), sentence)
        }
        listOf(BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.PDF417, BarcodeFormat.AZTEC, BarcodeFormat.UNKNOWN, null).forEach { format ->
            val sentence = en(ScannedContent.PlainText("hello"), format)
            assertFalse(sentence.contains("does not identify a product"), sentence)
        }
        assertFalse(en(ScannedContent.ProductNumber("7790895000997"), BarcodeFormat.EAN_13).contains("does not identify a product"))
        assertFalse(en(ScannedContent.Phone("+5491122334455"), BarcodeFormat.CODE_128).contains("does not identify a product"))
    }

    @Test
    fun `a long digit ITF or Code 128 says it is the payment code`() {
        assertEquals("12345678901234, ITF barcode. On invoices, it is usually the payment code.", en(ScannedContent.PlainText("12345678901234"), BarcodeFormat.ITF))
        assertEquals("$itf50, ITF barcode. On invoices, it is usually the payment code.", en(ScannedContent.PlainText(itf50), BarcodeFormat.ITF))
        assertEquals(
            "$itf50, código de barras ITF. En facturas, suele ser el código para pagar.",
            es(ScannedContent.PlainText(itf50), BarcodeFormat.ITF),
        )
        assertEquals("12345678901231, ITF barcode. $textBarcodeNote", en(ScannedContent.PlainText("12345678901231"), BarcodeFormat.ITF))
        assertEquals(
            "$code128Payment48, Code 128 barcode. On invoices, it is usually the payment code.",
            en(ScannedContent.PlainText(code128Payment48), BarcodeFormat.CODE_128),
        )
        assertEquals(
            "$code128Payment48, código de barras Code 128. En facturas, suele ser el código para pagar.",
            es(ScannedContent.PlainText(code128Payment48), BarcodeFormat.CODE_128),
        )
        assertTrue(en(ScannedContent.PlainText(itf50), BarcodeFormat.CODE_39).endsWith(textBarcodeNote))
        assertTrue(en(ScannedContent.PlainText("1234567890123456789012345678901234"), BarcodeFormat.CODE_128).endsWith(textBarcodeNote))
    }

    @Test
    fun `encoded plain text is announced not dictated and its note replaces the text barcode note`() {
        assertEquals(
            "Encoded data, no text to read, QR code. It is usually meant for the app of whoever created it, for example to sign in.",
            en(ScannedContent.PlainText(encodedToken)),
        )
        assertEquals(
            "Datos codificados, sin texto para leer, código QR. Suele ser para la app de quien lo creó, por ejemplo para iniciar sesión.",
            es(ScannedContent.PlainText(encodedToken)),
        )
        assertEquals(
            "Encoded data, no text to read, Code 128 barcode. It is usually meant for the app of whoever created it, for example to sign in.",
            en(ScannedContent.PlainText(encodedToken), BarcodeFormat.CODE_128),
        )
    }

    @Test
    fun `hidden characters add a warning after the format`() {
        assertEquals("pay​pal, QR code. Attention: the text has hidden characters.", en(ScannedContent.PlainText("pay​pal")))
        assertEquals(
            "invoice‮txt.exe, QR code. Attention: the text has hidden characters that can disguise what you read.",
            en(ScannedContent.PlainText("invoice‮txt.exe")),
        )
        assertEquals("pay​pal, código QR. Atención: el texto tiene caracteres ocultos.", es(ScannedContent.PlainText("pay​pal")))
        assertEquals("hello, QR code", en(ScannedContent.PlainText("hello")))
    }

    @Test
    fun `net weight and price close the product sentence for the iPhone too`() {
        // databar-weight-price.md S4 and T4: the same sentence the G9 and A21s were checked with.
        val weighed = ScannedContent.Gs1Product(
            gtin = "09521234543213",
            bestBefore = Gs1Date(2026, 12, 15),
            netWeightKg = Gs1Decimal("000750", 3),
            price = Gs1Price(Gs1Decimal("123450", 2)),
        )
        // An Argentine phone: comma decimals and dot thousands.
        val argentina = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", "AR"), today)
        assertEquals(
            "Producto, consumir preferentemente antes del 15 de diciembre de 2026, peso neto 0,750 kg, precio 1.234,50, código de barras GS1 DataBar Expanded",
            contentDescriptionFor(argentina, weighed, BarcodeFormat.GS1_DATABAR_EXPANDED),
        )
    }

    @Test
    fun `a net weight keeps every decimal the code wrote`() {
        // Review of the port, R3-002 and R3-003: "012000" with three decimals is 12,000 kg, not 12.
        val argentina = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", "AR"), today)
        val product = ScannedContent.Gs1Product(gtin = "09521234543213", netWeightKg = Gs1Decimal("012000", 3))
        assertEquals(
            "Producto, peso neto 12,000 kg, código de barras GS1 DataBar Expanded",
            contentDescriptionFor(argentina, product, BarcodeFormat.GS1_DATABAR_EXPANDED),
        )
        assertEquals("0.00012", Gs1Decimal("12", 5).toPlainString())
    }
}
