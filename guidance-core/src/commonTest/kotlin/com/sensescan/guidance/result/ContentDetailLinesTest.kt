package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.CryptoNetwork
import com.sensescan.guidance.content.CryptoRequest
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatAmount
import com.sensescan.guidance.content.formatInvoiceAmount
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.content.webLinkOf
import com.sensescan.guidance.wording.LinkWarningKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [detailLinesFor], the Format line plus each kind's own lines, for the kinds the
 * dispatcher builds itself (Wi-Fi, links, payments, messages and plain text). Expectations are
 * copied from `ScannedContentDetailsTest`, `LinkOpensInAppTest` and the `*ResultTest` classes in
 * `:ui-android`. Amounts are platform locale data, so they are composed here with the core
 * formatters; the literal amounts are pinned on the JVM by `ContentDetailLinesJvmTest`.
 */
class ContentDetailLinesTest {

    private val today = Gs1Date(2026, 11, 25)
    private val enLocale = platformLocaleOf("en", "US")
    private val esLocale = platformLocaleOf("es", "US")
    private val english = ResultWording(WordingLanguage.ENGLISH, enLocale, today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, esLocale, today)

    private fun en(content: ScannedContent, format: BarcodeFormat? = BarcodeFormat.QR_CODE, opensIn: String? = null) =
        detailLinesFor(english, content, format, opensIn)

    private fun es(content: ScannedContent, format: BarcodeFormat? = BarcodeFormat.QR_CODE, opensIn: String? = null) =
        detailLinesFor(spanish, content, format, opensIn)

    private fun line(label: String, value: String) = "$label: $value"

    private fun warning(key: PhraseKey, vararg args: Any) = line("Warning", english.text(key, *args))

    @Test
    fun `every kind's details start with a Format line`() {
        assertEquals(line("Format", "EAN-13 barcode"), en(ScannedContent.PlainText("x"), BarcodeFormat.EAN_13).first())
    }

    // -- Wi-Fi -----------------------------------------------------------------------------

    @Test
    fun `a wpa Wi-Fi network's details show the network name and security and never a password`() {
        val wifi = ScannedContent.Wifi(ssid = "CafeNet", security = ScannedContent.WifiSecurity.WPA, hasPassword = true)

        val lines = en(wifi)

        assertEquals(listOf(line("Format", "QR code"), line("Network", "CafeNet"), line("Security", "WPA")), lines)
        assertTrue(lines.none { it.contains("hunter2") })
    }

    @Test
    fun `every Wi-Fi security type gets its own label`() {
        val cases = mapOf(
            ScannedContent.WifiSecurity.OPEN to "Open",
            ScannedContent.WifiSecurity.WPA to "WPA",
            ScannedContent.WifiSecurity.WEP to "WEP",
            ScannedContent.WifiSecurity.UNKNOWN to "Unknown",
        )
        cases.forEach { (security, label) ->
            val wifi = ScannedContent.Wifi(ssid = "Net", security = security, hasPassword = false)
            assertEquals(line("Security", label), en(wifi).last(), "security=$security")
        }
    }

    @Test
    fun `a Wi-Fi network's details are labelled in Spanish`() {
        val wifi = ScannedContent.Wifi(ssid = "CafeNet", security = ScannedContent.WifiSecurity.WPA, hasPassword = true)

        assertEquals(listOf(line("Formato", "Código QR"), line("Red", "CafeNet"), line("Seguridad", "WPA")), es(wifi))
    }

    // -- Links -----------------------------------------------------------------------------

    @Test
    fun `a secure link's details show domain and address with no warning`() {
        val link = ScannedContent.WebLink(host = "example.com", secure = true, url = "https://example.com/path")

        assertEquals(
            listOf(line("Format", "QR code"), line("Domain", "example.com"), line("Address", "https://example.com/path")),
            en(link),
        )
    }

    @Test
    fun `an embedded domain gets its own warning line naming it right after the registrable domain`() {
        val url = "https://mercadopago.com.ar.sitiotrucho.com/"
        val link = ScannedContent.WebLink(
            host = "mercadopago.com.ar.sitiotrucho.com",
            secure = true,
            url = url,
            registrableDomain = "sitiotrucho.com",
        )

        assertEquals(
            listOf(
                line("Format", "QR code"),
                line("Domain", "sitiotrucho.com"),
                warning(LinkWarningKeys.embeddedDomain, "mercadopago.com.ar"),
                line("Address", url),
            ),
            en(link),
        )
    }

    @Test
    fun `every link warning gets its own line in the order the open-link confirmation names them`() {
        val link = ScannedContent.WebLink(host = "192.0.2.10", secure = false, url = "http://192.0.2.10:8080/")

        assertEquals(
            listOf(
                line("Format", "QR code"),
                line("Domain", "192.0.2.10"),
                warning(LinkWarningKeys.notHttps),
                warning(LinkWarningKeys.unusualPort),
                warning(LinkWarningKeys.ipAddress),
                line("Address", "http://192.0.2.10:8080/"),
            ),
            en(link),
        )
    }

    @Test
    fun `the details add an Opens in line after the domain`() {
        val waUrl = "https://wa.me/5491112345678"
        val link = webLinkOf(waUrl) as ScannedContent.WebLink

        assertEquals(listOf("Format: QR code", "Domain: wa.me", "Opens in: WhatsApp", "Address: $waUrl"), en(link, opensIn = "WhatsApp"))
        assertTrue(es(link, opensIn = "WhatsApp").contains("Se abre en: WhatsApp"))
    }

    @Test
    fun `a link's warnings are labelled Aviso in Spanish`() {
        val ip = ScannedContent.WebLink(host = "192.0.2.10", secure = true, url = "https://192.0.2.10/pago")
        val brand = ScannedContent.WebLink(host = "mercadopag0.com", secure = true, url = "https://mercadopag0.com/pagar", registrableDomain = "mercadopag0.com")

        assertEquals(line("Aviso", "Usa una dirección IP en lugar de un nombre."), es(ip)[2])
        assertEquals(line("Aviso", "El nombre se parece a Mercado Pago, pero no es su sitio oficial."), es(brand)[2])
    }

    // -- Payments --------------------------------------------------------------------------

    @Test
    fun `a payment's details show merchant and city and name pesos reais and US dollars`() {
        val payment = ScannedContent.Payment(merchantName = "Kiosco de Prueba", city = "Buenos Aires", amount = "1500.50", currencyCode = "032")
        val pix = ScannedContent.Payment(merchantName = "Padaria Central", city = null, amount = "25.50", currencyCode = "986", pix = true)
        val dollars = ScannedContent.Payment(merchantName = "Corner Store", city = null, amount = "42.50", currencyCode = "840")
        val other = ScannedContent.Payment(merchantName = "Corner Store", city = null, amount = "42.50", currencyCode = "124")

        assertEquals(
            listOf(
                line("Format", "QR code"),
                line("Merchant", "Kiosco de Prueba"),
                line("City", "Buenos Aires"),
                line("Amount", formatAmount("1500.50", enLocale)!! + " pesos"),
            ),
            en(payment),
        )
        assertEquals(line("Amount", formatAmount("25.50", enLocale)!! + " Brazilian reais"), en(pix).last())
        assertEquals(line("Amount", formatAmount("42.50", enLocale)!! + " US dollars"), en(dollars).last())
        assertEquals(line("Amount", formatAmount("42.50", enLocale)!!), en(other).last())
    }

    @Test
    fun `an EPC payment request shows beneficiary IBAN in groups amount and reference`() {
        val payment = ScannedContent.EpcPayment(
            beneficiary = "Red Cross Sample",
            iban = "DE89370400440532013000",
            amount = "12.34",
            currency = "EUR",
            remittance = "Invoice 42",
        )

        assertEquals(
            listOf(
                "Format: QR code",
                "Beneficiary: Red Cross Sample",
                "IBAN: DE89 3704 0044 0532 0130 00",
                "Amount: ${formatInvoiceAmount("12.34", enLocale)} euros",
                "Reference: Invoice 42",
            ),
            en(payment),
        )
        assertEquals(
            listOf(
                "Formato: Código QR",
                "Beneficiario: Red Cross Sample",
                "IBAN: DE89 3704 0044 0532 0130 00",
                "Monto: ${formatInvoiceAmount("12.34", esLocale)} euros",
                "Referencia: Invoice 42",
            ),
            es(payment),
        )
    }

    @Test
    fun `a Swiss QR-bill adds its message and skips missing fields`() {
        val bill = ScannedContent.SwissQrBill(
            creditorName = "Robert Schneider AG",
            iban = "CH4431999123000889012",
            amount = "1949.75",
            currency = "CHF",
            reference = "210000000003139471430009017",
            additionalInfo = "Instruction of 03.04.2019",
        )

        assertEquals(
            listOf(
                "Format: QR code",
                "Beneficiary: Robert Schneider AG",
                "IBAN: CH44 3199 9123 0008 8901 2",
                "Amount: ${formatInvoiceAmount("1949.75", enLocale)} Swiss francs",
                "Reference: 21 00000 00003 13947 14300 09017",
                "Message: Instruction of 03.04.2019",
            ),
            en(bill),
        )
        assertEquals(
            listOf("Formato: Código QR", "Beneficiario: Robert Schneider AG", "IBAN: CH44 3199 9123 0008 8901 2"),
            es(bill.copy(amount = null, reference = null, additionalInfo = null)),
        )
    }

    @Test
    fun `a crypto link shows network address amount name and message`() {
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

        assertEquals(
            listOf(
                "Format: QR code",
                "Network: Bitcoin",
                "Address: bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
                "Amount: ${formatAmount("0.001", enLocale)} BTC",
                "Name: Cafe Luna",
                "Message: Order 12",
            ),
            en(btc),
        )
        assertTrue(en(btc.copy(addressValid = false)).contains("Address: bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq (invalid)"))
    }

    @Test
    fun `a pagoPA notice shows the amount the notice code and the creditor tax code`() {
        val notice = ScannedContent.PagoPaNotice(noticeCode = "301000000000012345", creditorTaxCode = "80012345678", amount = "99.99")

        assertEquals(
            listOf(
                "Format: QR code",
                "Amount: ${formatAmount("99.99", enLocale)} euros",
                "Notice code: 301000000000012345",
                "Creditor tax code: 80012345678",
            ),
            en(notice),
        )
        assertEquals(
            listOf(
                "Formato: Código QR",
                "Monto: ${formatAmount("99.99", esLocale)} euros",
                "Código de aviso: 301000000000012345",
                "Código fiscal del ente: 80012345678",
            ),
            es(notice),
        )
    }

    @Test
    fun `an amount that cannot be read is a warning line where the amount would be`() {
        val emv = ScannedContent.Payment(merchantName = "Corner Store", city = "Springfield", amount = "1e999999999", currencyCode = "032")
        val upi = ScannedContent.UpiPayment(payeeName = "Chai Point", amount = "1e999999999", currency = "INR", note = "Order 1234")
        val warning = "Warning: the amount in this code is not valid. Check it with whoever is charging you before you pay."

        assertEquals(listOf("Format: QR code", "Merchant: Corner Store", "City: Springfield", warning), en(emv))
        assertEquals(listOf("Format: QR code", "Merchant: Chai Point", warning, "Message: Order 1234"), en(upi))
        assertEquals("Aviso: el monto de este código no es válido. Confírmalo con quien cobra antes de pagar.", es(emv).last())
    }

    @Test
    fun `a UPI payment shows the payee the amount in rupees and the note`() {
        val upi = ScannedContent.UpiPayment(payeeName = "Chai Point", amount = "120.50", currency = "INR", note = "Order 1234")

        assertEquals(
            listOf(
                "Format: QR code",
                "Merchant: Chai Point",
                "Amount: ${formatAmount("120.50", enLocale)} Indian rupees",
                "Message: Order 1234",
            ),
            en(upi),
        )
    }

    // -- Two-factor, messages and text -----------------------------------------------------

    @Test
    fun `a two-factor setup shows the service and the account and an export only the format`() {
        val google = ScannedContent.TwoFactorSetup(issuer = "Google", account = "ana@example.com", hasSecret = true)

        assertEquals(listOf("Format: QR code", "Service: Google", "Account: ana@example.com"), en(google))
        assertEquals(listOf("Format: QR code"), en(google.copy(issuer = null, account = null)))
        assertEquals(listOf("Formato: Código QR", "Servicio: Google", "Cuenta: ana@example.com"), es(google))
        assertEquals(listOf("Format: QR code"), en(ScannedContent.TwoFactorExport))
        assertEquals(listOf("Format: QR code"), en(ScannedContent.PasskeySignIn))
    }

    @Test
    fun `binary data and an unreadable payment hold only the format`() {
        assertEquals(listOf("Format: Aztec code"), en(ScannedContent.BinaryData(transportTicket = true), BarcodeFormat.AZTEC))
        assertEquals(listOf("Format: QR code"), en(ScannedContent.UnreadablePayment))
    }

    @Test
    fun `phone email sms and geo point each show labelled detail lines`() {
        assertEquals(line("Phone", "+541122334455"), en(ScannedContent.Phone("+541122334455")).last())
        assertEquals(line("Email", "ana@example.com"), en(ScannedContent.Email("ana@example.com")).last())
        // An SMS destination is itself a phone number, same label as ScannedContent.Phone.
        assertEquals(line("Phone", "+541122334455"), en(ScannedContent.Sms("+541122334455")).last())
        assertEquals(listOf(line("Format", "QR code"), line("Latitude", "40.0"), line("Longitude", "-3.5")), en(ScannedContent.GeoPoint(40.0, -3.5)))
    }

    @Test
    fun `an email and an sms show the subject and the message`() {
        val email = ScannedContent.Email("ana@example.com", subject = "Meeting", body = "See you at 10")
        val sms = ScannedContent.Sms("+5491122334455", message = "On my way")

        assertEquals(listOf("Format: QR code", "Email: ana@example.com", "Subject: Meeting", "Message: See you at 10"), en(email))
        assertEquals(listOf("Format: QR code", "Phone: +5491122334455", "Message: On my way"), en(sms))
        assertEquals(listOf("Formato: Código QR", "Correo electrónico: ana@example.com", "Asunto: Meeting", "Mensaje: See you at 10"), es(email))
    }

    @Test
    fun `a product number shows its digits as the content`() {
        assertEquals(listOf("Format: EAN-13 barcode", "Content: 7790895000997"), en(ScannedContent.ProductNumber("7790895000997"), BarcodeFormat.EAN_13))
    }

    @Test
    fun `plain text names its hidden characters`() {
        assertEquals(listOf("Format: QR code", "Content: pay[invisible space]pal"), en(ScannedContent.PlainText("pay​pal")))
        assertEquals("Content: invoice[direction change]txt.exe", en(ScannedContent.PlainText("invoice‮txt.exe")).last())
        assertEquals("Contenido: pay[espacio invisible]pal", es(ScannedContent.PlainText("pay​pal")).last())
    }

    @Test
    fun `a gs1-unreadable code shows the raw text with its group separator made visible`() {
        val raw = "010762230012345617" + '\u001D' + "2027-08-31"

        assertEquals(line("Content", "010762230012345617 | 2027-08-31"), en(ScannedContent.Gs1Unreadable(raw), BarcodeFormat.DATA_MATRIX).last())
        assertEquals(line("Contenido", "0107622300123456 | extra"), es(ScannedContent.Gs1Unreadable("0107622300123456\u001Dextra"), BarcodeFormat.DATA_MATRIX).last())
    }

    @Test
    fun `the document kinds go through the dispatcher after the Format line`() {
        val dni = ScannedContent.ArgentineDni(
            procedureNumber = "00000000001", surnames = "PEREZ GOMEZ", givenNames = "ANA LUCIA", sex = "F",
            documentNumber = "10000001", copyLetter = "A", birthDate = Gs1Date(1990, 2, 1), issueDate = Gs1Date(2020, 4, 3), cuilFragment = "123",
        )

        val format = line("Format", formatNameFor(WordingLanguage.ENGLISH, BarcodeFormat.PDF417))
        assertEquals(listOf(format) + argentineDniDetailLines(english, dni), en(dni, BarcodeFormat.PDF417))
    }
}
