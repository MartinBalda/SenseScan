package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * [contentFromText] and [contentForRead]: the raw value → [ScannedContent] dispatch every platform
 * shares. The pins are copied from `:scanner-android`'s `ZxingContentTest`, `RestoredContentTest`
 * and the `*MappingTest` files, which keep exercising the same rules through their Android adapters.
 */
class ContentForReadTest {

    private val year = 2026

    private fun read(text: String) = contentFromText(text, year)

    // Contacts, events and Wi-Fi.

    @Test
    fun `a vCard becomes a contact with its formatted name and accents kept`() {
        assertEquals(ScannedContent.Contact("Martín Ñandú"), read("BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Martín Ñandú\r\nEND:VCARD\r\n"))
    }

    @Test
    fun `a vCard with phone email organization and title is fully mapped`() {
        val vcard = "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:José Ñandú\r\nTEL:+541122334455\r\nEMAIL:jose@example.test\r\n" +
            "ORG:Panadería Ñandú\r\nTITLE:Panadero\r\nEND:VCARD\r\n"

        assertEquals(
            ScannedContent.Contact(
                name = "José Ñandú",
                phones = listOf("+541122334455"),
                emails = listOf("jose@example.test"),
                organization = "Panadería Ñandú",
                title = "Panadero",
            ),
            read(vcard),
        )
    }

    @Test
    fun `a vCard with no FN line is a nameless contact and not plain text`() {
        assertEquals(ScannedContent.Contact(null), read("BEGIN:VCARD\r\nVERSION:3.0\r\nEND:VCARD\r\n"))
    }

    @Test
    fun `a MeCard becomes a contact from its N field with first name first and TEL kept`() {
        assertEquals(
            ScannedContent.Contact(name = "Martín Ñandú", phones = listOf("+541122334455")),
            read("MECARD:N:Ñandú,Martín;TEL:+541122334455;;"),
        )
    }

    @Test
    fun `a bare VEVENT becomes a calendar event with its summary and start time`() {
        val event = "BEGIN:VEVENT\r\nSUMMARY:Congreso de accesibilidad\r\nDTSTART:20260101T100000\r\nEND:VEVENT\r\n"

        assertEquals(
            ScannedContent.CalendarEvent(
                summary = "Congreso de accesibilidad",
                start = ScannedContent.EventTime(year = 2026, month = 1, day = 1, hour = 10, minute = 0),
            ),
            read(event),
        )
    }

    @Test
    fun `a VCALENDAR wrapping an event becomes a calendar event with its summary unescaped`() {
        val calendar = "BEGIN:VCALENDAR\nVERSION:2.0\nBEGIN:VEVENT\nSUMMARY;LANGUAGE=es:Charla\\, taller\nEND:VEVENT\nEND:VCALENDAR"

        assertEquals(ScannedContent.CalendarEvent("Charla, taller"), read(calendar))
    }

    @Test
    fun `an event with no summary is a nameless event and not plain text`() {
        assertEquals(ScannedContent.CalendarEvent(null), read("BEGIN:VEVENT\nEND:VEVENT"))
    }

    @Test
    fun `a WIFI code with a password reports having one and never the password itself`() {
        assertEquals(
            ScannedContent.Wifi(ssid = "CasaMartin", security = ScannedContent.WifiSecurity.WPA, hasPassword = true),
            read("WIFI:T:WPA;S:CasaMartin;P:s3cr3tPass;;"),
        )
    }

    @Test
    fun `a WIFI code with T nopass reports no password even with a stray P field`() {
        assertEquals(
            ScannedContent.Wifi(ssid = "CafeGuest", security = ScannedContent.WifiSecurity.OPEN, hasPassword = false),
            read("WIFI:T:nopass;S:CafeGuest;P:stray;;"),
        )
    }

    @Test
    fun `a WIFI code with no ssid falls back to plain text rather than throwing`() {
        val wifi = "WIFI:T:WPA;P:s3cr3t;;"

        assertEquals(ScannedContent.PlainText(wifi), read(wifi))
    }

    // Links and URI schemes.

    @Test
    fun `an http link becomes a web link with its real host`() {
        val url = "https://mercadopago.com.ar/pay/123"

        assertEquals(
            ScannedContent.WebLink(host = "mercadopago.com.ar", secure = true, url = url, registrableDomain = "mercadopago.com.ar"),
            read(url),
        )
    }

    @Test
    fun `a phishing-shaped host still gets a registrable domain naming the real owner`() {
        assertEquals("example.net", assertIs<ScannedContent.WebLink>(read("https://mercadopago.com.ar.example.net/pay")).registrableDomain)
    }

    @Test
    fun `a GS1 Digital Link URL is read as GS1 product data and not a plain web link`() {
        val url = "https://id.example.com/01/07799999000124/10/L2309A/21/SN0001234567?17=270831"

        assertEquals(
            ScannedContent.Gs1Product(
                gtin = "07799999000124",
                expiry = Gs1Date(2027, 8, 31),
                batch = "L2309A",
                serial = "SN0001234567",
                link = url,
            ),
            read(url),
        )
    }

    @Test
    fun `an ARCA invoice URL becomes an invoice and a damaged one stays a web link`() {
        val official =
            "https://www.afip.gob.ar/fe/qr/?p=eyJ2ZXIiOjEsImZlY2hhIjoiMjAyMC0xMC0xMyIsImN1aXQiOjMwMDAwMDAwMDA3LCJwdG9WdGEiOjEwLCJ0aXBvQ21wIjoxLCJucm9DbXAiOjk0LCJpbXBvcnRlIjoxMjEwMCwibW9uZWRhIjoiRE9MIiwiY3R6Ijo2NSwidGlwb0RvY1JlYyI6ODAsIm5yb0RvY1JlYyI6MjAwMDAwMDAwMDEsInRpcG9Db2RBdXQiOiJFIiwiY29kQXV0Ijo3MDQxNzA1NDM2NzQ3Nn0="

        assertIs<ScannedContent.ArcaInvoice>(read(official))
        assertIs<ScannedContent.WebLink>(read(official.dropLast(8)))
    }

    @Test
    fun `a Spanish invoice URL becomes an invoice and a damaged one stays a web link`() {
        val url = "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K&numserie=12345678-G33&fecha=01-09-2024&importe=241.40"

        assertIs<ScannedContent.SpainInvoice>(read(url))
        assertIs<ScannedContent.WebLink>(read(url.replace("241.40", "241,40")))
    }

    @Test
    fun `tel mailto and sms links become a phone an email and a text message`() {
        assertEquals(ScannedContent.Phone("+541122334455"), read("tel:+541122334455"))
        assertEquals(ScannedContent.Email("juan@example.test", subject = "Hi"), read("mailto:juan@example.test?subject=Hi"))
        assertEquals(ScannedContent.Sms("+541122334455", message = "Hello"), read("SMSTO:+541122334455:Hello"))
        assertEquals(ScannedContent.Sms("+541122334455", message = "Hi"), read("sms:+541122334455?body=Hi"))
        assertEquals(ScannedContent.Email("juan@example.test"), read("mailto:juan@example.test"))
        assertEquals(ScannedContent.Sms("+541122334455"), read("smsto:+541122334455"))
    }

    @Test
    fun `message fields are percent-decoded and an SMSTO message keeps its colons`() {
        assertEquals(
            ScannedContent.Email("juan@example.test", subject = "Hola mundo", body = "Linea 1 & 2"),
            read("mailto:juan@example.test?subject=Hola%20mundo&body=Linea%201%20%26%202"),
        )
        assertEquals(ScannedContent.Sms("+541122334455", message = "Hora: 10:30"), read("SMSTO:+541122334455:Hora: 10:30"))
        assertEquals(ScannedContent.Sms("+541122334455", message = "Hi there"), read("sms:+541122334455?body=Hi%20there"))
    }

    @Test
    fun `raw emoji and accents in message fields are kept and a fullwidth escape drops its field`() {
        assertEquals(
            ScannedContent.Email("juan@example.test", subject = "Café 😀", body = "Señor 😀🎉"),
            read("mailto:juan@example.test?subject=Café 😀&body=Señor 😀🎉"),
        )
        assertEquals(ScannedContent.Sms("+541122334455", message = "Hola 😀 mañana"), read("sms:+541122334455?body=Hola 😀 mañana"))
        assertEquals(ScannedContent.Email("juan@example.test", subject = null), read("mailto:juan@example.test?subject=%４１"))
    }

    @Test
    fun `a blank tel link falls back to plain text rather than an empty phone`() {
        assertEquals(ScannedContent.PlainText("tel:"), read("tel:"))
    }

    // Payments.

    @Test
    fun `an EMVCo payload with no known prefix is parsed as a payment`() {
        val body = "00" + "02" + "01" + "59" + "11" + "Kiosco Juan" + "6304"
        val crc = crc16CcittFalse(body.encodeToByteArray()).toString(16).uppercase().padStart(4, '0')

        assertEquals(ScannedContent.Payment("Kiosco Juan", null, null, null), read(body + crc))
    }

    @Test
    fun `a broken EMV payload is an unreadable payment`() {
        assertEquals(ScannedContent.UnreadablePayment, read("00020101021152040000530303254052500.005802AR5913Kiosco Juan6304FFFF"))
    }

    @Test
    fun `an EPC code is a payment request and a damaged one stays plain text`() {
        val epc = "BCD\n002\n1\nSCT\nCOBADEFFXXX\nRed Cross Sample\nDE89370400440532013000\nEUR12.34\n\n\nInvoice 42"
        val damaged = epc.replace("DE89370400440532013000", "DE89370400440532013001")

        assertEquals(ScannedContent.EpcPayment("Red Cross Sample", "DE89370400440532013000", "12.34", "EUR", "Invoice 42"), read(epc))
        assertEquals(ScannedContent.PlainText(damaged), read(damaged))
    }

    @Test
    fun `a Swiss QR-bill is a payment request and a damaged one stays plain text`() {
        val bill = listOf(
            "SPC", "0200", "1", "CH4431999123000889012", "S", "Robert Schneider AG", "Rue du Lac", "1268", "2501", "Biel", "CH",
            "", "", "", "", "", "", "",
            "1949.75", "CHF", "S", "Pia-Maria Rutschmann-Schnyder", "Grosse Marktgasse", "28", "9400", "Rorschach", "CH",
            "QRR", "210000000003139471430009017", "Instruction of 03.04.2019", "EPD",
        ).joinToString("\r\n")
        val damaged = bill.replace("1949.75", "19x9.75")

        assertEquals("Robert Schneider AG", assertIs<ScannedContent.SwissQrBill>(read(bill)).creditorName)
        assertEquals(ScannedContent.PlainText(damaged), read(damaged))
    }

    @Test
    fun `a pagoPA notice and UPI and crypto links are recognized`() {
        assertIs<ScannedContent.PagoPaNotice>(read("PAGOPA|002|301000000000012345|80012345678|9999"))
        assertIs<ScannedContent.UpiPayment>(read("upi://pay?pa=chaipoint@okhdfc&pn=Chai%20Point&am=120.50&cu=INR"))
        assertIs<ScannedContent.UpiPayment>(read("upi://mandate?pa=9876543210@upi"))
        listOf(
            "bitcoin:bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq?amount=0.001",
            "ethereum:0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAed?value=1e18",
            "solana:So11111111111111111111111111111111111111112?amount=1",
        ).forEach { assertIs<ScannedContent.CryptoPayment>(read(it), it) }
    }

    @Test
    fun `a Chilean tax stamp is a Chilean document and a damaged one stays plain text`() {
        val stamp =
            "<TED version=\"1.0\"><DD><RE>97975000-5</RE><TD>39</TD><F>27</F><FE>2024-09-08</FE><RR>8414240-9</RR>" +
                "<RSR>JORGE GONZALEZ LTDA</RSR><MNT>502946</MNT><IT1>Cajon AFECTO</IT1></DD><FRMT algoritmo=\"SHA1withRSA\">abc=</FRMT></TED>"
        val damaged = stamp.replace("97975000-5", "97975000-6")

        assertIs<ScannedContent.ChileTaxStamp>(read(stamp))
        assertEquals(ScannedContent.PlainText(damaged), read(damaged))
    }

    @Test
    fun `two-step verification setup and export codes never become plain text`() {
        assertEquals(
            ScannedContent.TwoFactorSetup(issuer = "Google", account = "ana@example.com", hasSecret = true),
            read("otpauth://totp/Google:ana%40example.com?secret=JBSWY3DPEHPK3PXP&issuer=Google"),
        )
        assertEquals(ScannedContent.TwoFactorExport, read("otpauth-migration://offline?data=CjEKCkhlbGxvIQ%3D%3D"))
    }

    // Identity documents.

    @Test
    fun `a current front-of-card DNI barcode is read as an Argentine DNI`() {
        assertEquals(
            ScannedContent.ArgentineDni(
                procedureNumber = "00000000001",
                surnames = "PEREZ GOMEZ",
                givenNames = "ANA LUCIA",
                sex = "F",
                documentNumber = "10000001",
                copyLetter = "A",
                birthDate = Gs1Date(1990, 2, 1),
                issueDate = Gs1Date(2020, 4, 3),
                cuilFragment = "123",
            ),
            read("00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@01/02/1990@03/04/2020@123"),
        )
    }

    @Test
    fun `an at-separated text that is not a strict DNI stays plain text`() {
        val text = "00000000001@PEREZ GOMEZ@ANA LUCIA@Z@10000001@A@01/02/1990@03/04/2020"

        assertEquals(ScannedContent.PlainText(text), read(text))
    }

    @Test
    fun `a raw AAMVA payload is a driver license`() {
        val subfile = "DLDAQT64235789\nDCSSAMPLE\nDACMICHAEL\nDBB06221991\nDBD06222017\nDBA06222025\nDBC1\nDAJVA\nDCGUSA\r"
        val prefix = "@\n\u001e\rANSI 636000090001"
        val raw = prefix + "DL" + (prefix.length + 10).toString().padStart(4, '0') + subfile.length.toString().padStart(4, '0') + subfile

        assertEquals("SAMPLE", assertIs<ScannedContent.DriverLicense>(read(raw)).lastName)
        assertIs<ScannedContent.DriverLicense>(contentForRead(raw, BarcodeFormat.PDF417, year))
    }

    @Test
    fun `Quebec and Ontario health cards and an Italian tax code are recognized`() {
        val ontario = "@ON HC01.10AB12345671234567897" + "ANA PEREZ".padEnd(28, '\u0000') +
            "19900102" + "1" + "20200304" + "20250102" + "01" + "XY" + "\u0000ÿ©"

        assertIs<ScannedContent.HealthCard>(read("\nCNAMPERA90010212\nCPRNANA\nCNOMPEREZ\nCEXP2027-10\nCDTN1990-01-02\nCSEXF"))
        assertIs<ScannedContent.HealthCard>(read(ontario))
        assertIs<ScannedContent.ItalianTaxCode>(read("RSSMRA80A01H501U"))
        assertIs<ScannedContent.ItalianTaxCode>(contentForRead("RSSMRA80A01H501U", BarcodeFormat.CODE_39, year))
    }

    // GS1, binary and plain text.

    @Test
    fun `a GS1 element string with no known prefix is read as GS1 product data before EMVCo`() {
        assertEquals(
            ScannedContent.Gs1Product(gtin = "07799999000124", expiry = Gs1Date(2027, 8, 31), batch = "L2309A", serial = "SN0001234567"),
            read("01077999990001241727083110L2309A\u001D21SN0001234567"),
        )
    }

    @Test
    fun `a GS1-looking string that fails validation is unreadable GS1 and not plain text`() {
        val raw = "0107799999000124" + "10ABC17270831"

        assertEquals(ScannedContent.Gs1Unreadable(raw), read(raw))
    }

    @Test
    fun `a binary ticket is a transport ticket and GS1 data with separators is not binary`() {
        val ticket = "#UT02" + latin1StringOf(ByteArray(120) { ((it * 37 + 11) % 256).toByte() })
        val gs1 = "0109501101530003\u001d17251231\u001d10ABC"

        assertEquals(ScannedContent.BinaryData(transportTicket = true), read(ticket))
        assertIs<ScannedContent.BinaryData>(contentForRead(ticket, BarcodeFormat.AZTEC, year))
        assertTrue(read(gs1) !is ScannedContent.BinaryData, read(gs1).toString())
    }

    @Test
    fun `plain text stays plain text even when it starts with digits`() {
        assertEquals(ScannedContent.PlainText("just some text"), read("just some text"))
        assertEquals(ScannedContent.PlainText("12345 not gs1 at all"), read("12345 not gs1 at all"))
    }

    @Test
    fun `untyped text uses the same fallback as text with no known prefix`() {
        assertEquals(ScannedContent.PlainText("tel:"), contentFromUntypedText("tel:", year))
        assertIs<ScannedContent.ItalianTaxCode>(contentFromUntypedText("RSSMRA80A01H501U", year))
        assertEquals(ScannedContent.PlainText("B02537460881221"), contentFromUntypedText("B02537460881221", year))
    }

    // The format decides for retail products.

    @Test
    fun `each retail product format maps to a product number`() {
        val digits = "7790895000997"
        listOf(BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E).forEach { format ->
            assertEquals(ScannedContent.ProductNumber(digits), contentForRead(digits, format, year), "format $format")
        }
        assertEquals(ScannedContent.ProductNumber("9780306406157"), contentForRead("9780306406157", BarcodeFormat.EAN_13, year))
    }

    @Test
    fun `a UPC-E keeps its mark and an EAN-8 with the same digits does not have it`() {
        assertEquals(ScannedContent.ProductNumber("01234565", upcE = true), contentForRead("01234565", BarcodeFormat.UPC_E, year))
        assertEquals(ScannedContent.ProductNumber("01234565"), contentForRead("01234565", BarcodeFormat.EAN_8, year))
    }

    @Test
    fun `a missing or non-product format falls back to the text classification`() {
        val url = "https://example.test/a"

        assertEquals(read(url), contentForRead(url, null, year))
        assertEquals(read(url), contentForRead(url, BarcodeFormat.QR_CODE, year))
        assertEquals(ScannedContent.PlainText("7790895000997"), contentForRead("7790895000997", BarcodeFormat.QR_CODE, year))
        assertEquals(read("7790895000997"), contentForRead("7790895000997", null, year))
    }

    @Test
    fun `the UPC-E mark applies only to an eight-digit product number`() {
        assertEquals(ScannedContent.ProductNumber("01234565", upcE = true), withUpcEMark(ScannedContent.ProductNumber("01234565"), upcE = true))
        assertEquals(ScannedContent.ProductNumber("7790895000997"), withUpcEMark(ScannedContent.ProductNumber("7790895000997"), upcE = true))
        assertEquals(ScannedContent.ProductNumber("01234565"), withUpcEMark(ScannedContent.ProductNumber("01234565"), upcE = false))
        assertEquals(ScannedContent.PlainText("01234565"), withUpcEMark(ScannedContent.PlainText("01234565"), upcE = true))
    }
}
