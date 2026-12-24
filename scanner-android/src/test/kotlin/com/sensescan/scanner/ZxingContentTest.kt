package com.sensescan.scanner

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [scannedContentFromZxingText] is the ZXing-only counterpart to [scannedContentOf]: ZXing
 * gives no typed fields, so the content comes from the raw decoded text's own well-known
 * prefix. Exercised directly on literal strings (no QR encoding needed) so every prefix
 * and fallback is covered cheaply; [ZxingReaderTest] covers the real encode-then-decode
 * round trip for the formats the tester's real images used.
 */
class ZxingContentTest {

    @Test
    fun `a vCard becomes a contact with its formatted name, accents kept`() {
        val vcard = "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Martín Ñandú\r\nEND:VCARD\r\n"

        assertEquals(ScannedContent.Contact("Martín Ñandú"), scannedContentFromZxingText(vcard))
    }

    @Test
    fun `a bare VEVENT becomes a calendar event with its summary and start time`() {
        val event = "BEGIN:VEVENT\r\nSUMMARY:Congreso de accesibilidad\r\nDTSTART:20260101T100000\r\nEND:VEVENT\r\n"

        assertEquals(
            ScannedContent.CalendarEvent(
                summary = "Congreso de accesibilidad",
                start = ScannedContent.EventTime(year = 2026, month = 1, day = 1, hour = 10, minute = 0),
            ),
            scannedContentFromZxingText(event),
        )
    }

    @Test
    fun `a VCALENDAR wrapping an event becomes a calendar event, summary unescaped`() {
        val calendar = "BEGIN:VCALENDAR\nVERSION:2.0\nBEGIN:VEVENT\nSUMMARY;LANGUAGE=es:Charla\\, taller\nEND:VEVENT\nEND:VCALENDAR"

        assertEquals(ScannedContent.CalendarEvent("Charla, taller"), scannedContentFromZxingText(calendar))
    }

    @Test
    fun `an event with no summary is a nameless event, not plain text`() {
        assertEquals(ScannedContent.CalendarEvent(null), scannedContentFromZxingText("BEGIN:VEVENT\nEND:VEVENT"))
    }

    @Test
    fun `a vCard with an escaped comma and semicolon in its name is unescaped`() {
        val vcard = "BEGIN:VCARD\r\nFN:Doe\\, Jr.\\;Esq.\r\nEND:VCARD\r\n"

        assertEquals(ScannedContent.Contact("Doe, Jr.;Esq."), scannedContentFromZxingText(vcard))
    }

    @Test
    fun `a vCard with no FN line is a nameless contact, not plain text`() {
        val vcard = "BEGIN:VCARD\r\nVERSION:3.0\r\nEND:VCARD\r\n"

        assertEquals(ScannedContent.Contact(null), scannedContentFromZxingText(vcard))
    }

    @Test
    fun `a MeCard becomes a contact from its N field, first name first, TEL kept too`() {
        val mecard = "MECARD:N:Ñandú,Martín;TEL:+541122334455;;"

        assertEquals(
            ScannedContent.Contact(name = "Martín Ñandú", phones = listOf("+541122334455")),
            scannedContentFromZxingText(mecard),
        )
    }

    @Test
    fun `a MeCard with no N field is a nameless contact, not plain text`() {
        val mecard = "MECARD:TEL:+541122334455;;"

        assertEquals(
            ScannedContent.Contact(name = null, phones = listOf("+541122334455")),
            scannedContentFromZxingText(mecard),
        )
    }

    @Test
    fun `a WIFI code with a password reports having one, never the password itself`() {
        val wifi = "WIFI:T:WPA;S:CasaMartin;P:s3cr3tPass;;"

        assertEquals(
            ScannedContent.Wifi(ssid = "CasaMartin", security = ScannedContent.WifiSecurity.WPA, hasPassword = true),
            scannedContentFromZxingText(wifi),
        )
    }

    @Test
    fun `a WIFI code with T nopass reports no password even with a stray P field`() {
        val wifi = "WIFI:T:nopass;S:CafeGuest;P:stray;;"

        assertEquals(
            ScannedContent.Wifi(ssid = "CafeGuest", security = ScannedContent.WifiSecurity.OPEN, hasPassword = false),
            scannedContentFromZxingText(wifi),
        )
    }

    @Test
    fun `a WIFI code with no encryption type and no password is open`() {
        val wifi = "WIFI:S:CafeGuest;;"

        assertEquals(
            ScannedContent.Wifi(ssid = "CafeGuest", security = ScannedContent.WifiSecurity.OPEN, hasPassword = false),
            scannedContentFromZxingText(wifi),
        )
    }

    @Test
    fun `a WIFI code with WEP is reported as WEP`() {
        val wifi = "WIFI:T:WEP;S:OldRouter;P:12345;;"

        assertEquals(ScannedContent.WifiSecurity.WEP, (scannedContentFromZxingText(wifi) as ScannedContent.Wifi).security)
    }

    @Test
    fun `a vCard with phone, email, organization and title is fully mapped`() {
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
            scannedContentFromZxingText(vcard),
        )
    }

    @Test
    fun `a WIFI code with no ssid falls back rather than throwing`() {
        val wifi = "WIFI:T:WPA;P:s3cr3t;;"

        assertEquals(ScannedContent.PlainText(wifi), scannedContentFromZxingText(wifi))
    }

    @Test
    fun `an http link becomes a web link with its real host`() {
        val url = "https://mercadopago.com.ar/pay/123"
        assertEquals(
            ScannedContent.WebLink(host = "mercadopago.com.ar", secure = true, url = url, registrableDomain = "mercadopago.com.ar"),
            scannedContentFromZxingText(url),
        )
    }

    @Test
    fun `a tel link becomes a phone number`() {
        assertEquals(ScannedContent.Phone("+541122334455"), scannedContentFromZxingText("tel:+541122334455"))
    }

    @Test
    fun `a blank tel link falls back rather than producing an empty phone`() {
        assertEquals(ScannedContent.PlainText("tel:"), scannedContentFromZxingText("tel:"))
    }

    @Test
    fun `a mailto link becomes an email address with its subject`() {
        assertEquals(
            ScannedContent.Email("juan@example.test", subject = "Hi"),
            scannedContentFromZxingText("mailto:juan@example.test?subject=Hi"),
        )
    }

    @Test
    fun `raw emoji and accented text in a mailto subject and body are kept`() {
        assertEquals(
            ScannedContent.Email("juan@example.test", subject = "Café 😀", body = "Señor 😀🎉"),
            scannedContentFromZxingText("mailto:juan@example.test?subject=Café 😀&body=Señor 😀🎉"),
        )
    }

    @Test
    fun `raw emoji and accented text in an sms body are kept`() {
        assertEquals(
            ScannedContent.Sms("+541122334455", message = "Hola 😀 mañana"),
            scannedContentFromZxingText("sms:+541122334455?body=Hola 😀 mañana"),
        )
    }

    @Test
    fun `a fullwidth-digit escape in a mailto subject drops that field`() {
        assertEquals(
            ScannedContent.Email("juan@example.test", subject = null),
            scannedContentFromZxingText("mailto:juan@example.test?subject=%４１"),
        )
    }

    @Test
    fun `an SMSTO code becomes a text message number with its message`() {
        assertEquals(ScannedContent.Sms("+541122334455", message = "Hello"), scannedContentFromZxingText("SMSTO:+541122334455:Hello"))
    }

    @Test
    fun `an sms link becomes a text message number with its body`() {
        assertEquals(ScannedContent.Sms("+541122334455", message = "Hi"), scannedContentFromZxingText("sms:+541122334455?body=Hi"))
    }

    @Test
    fun `an EMVCo payload with no known prefix is parsed as a payment`() {
        val body = "00" + "01".length.toString().padStart(2, '0') + "01" +
            "59" + "Kiosco Juan".length.toString().padStart(2, '0') + "Kiosco Juan" + "6304"
        val crc = com.sensescan.guidance.content.crc16CcittFalse(body.toByteArray(Charsets.UTF_8))
        val payload = body + "%04X".format(crc)

        assertEquals(ScannedContent.Payment("Kiosco Juan", null, null, null), scannedContentFromZxingText(payload))
    }

    @Test
    fun `plain text with no known prefix and no EMVCo shape stays plain text`() {
        assertEquals(ScannedContent.PlainText("just some text"), scannedContentFromZxingText("just some text"))
    }

    @Test
    fun `a current front-of-card DNI barcode is read as an Argentine DNI`() {
        val text = "00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@01/02/1990@03/04/2020@123"

        val content = scannedContentFromZxingText(text)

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
            content,
        )
    }

    @Test
    fun `an at-separated text that is not a strict DNI stays plain text`() {
        val text = "00000000001@PEREZ GOMEZ@ANA LUCIA@Z@10000001@A@01/02/1990@03/04/2020"

        assertEquals(ScannedContent.PlainText(text), scannedContentFromZxingText(text))
    }

    // GS1 product data, tried before the EMVCo/plain-text fallback (plain text) and
    // before the plain web-link mapping (a Digital Link is a URL too). The parsing rules
    // themselves are covered in :guidance-core's Gs1ElementStringTest/Gs1DigitalLinkTest;
    // these only check the dispatch order.

    @Test
    fun `a GS1 Digital Link URL is read as GS1 product data, not a plain web link`() {
        val url = "https://id.example.com/01/07799999000124/10/L2309A/21/SN0001234567?17=270831"

        assertEquals(
            ScannedContent.Gs1Product(
                gtin = "07799999000124",
                expiry = Gs1Date(2027, 8, 31),
                batch = "L2309A",
                serial = "SN0001234567",
                link = url,
            ),
            scannedContentFromZxingText(url, currentYear = 2026),
        )
    }

    @Test
    fun `a URL that is not a GS1 Digital Link still becomes a plain web link`() {
        val url = "https://mercadopago.com.ar/pay/123"

        assertEquals(
            ScannedContent.WebLink(host = "mercadopago.com.ar", secure = true, url = url, registrableDomain = "mercadopago.com.ar"),
            scannedContentFromZxingText(url, currentYear = 2026),
        )
    }

    @Test
    fun `a phishing-shaped host still gets a registrableDomain naming the real owner`() {
        val url = "https://mercadopago.com.ar.example.net/pay"

        val content = scannedContentFromZxingText(url, currentYear = 2026)

        assertEquals("example.net", (content as ScannedContent.WebLink).registrableDomain)
    }

    @Test
    fun `a GS1 element string with no known prefix is read as GS1 product data before EMVCo`() {
        val raw = "01077999990001241727083110L2309A${'\u001D'}21SN0001234567"

        assertEquals(
            ScannedContent.Gs1Product(
                gtin = "07799999000124",
                expiry = Gs1Date(2027, 8, 31),
                batch = "L2309A",
                serial = "SN0001234567",
            ),
            scannedContentFromZxingText(raw, currentYear = 2026),
        )
    }

    @Test
    fun `a GS1-looking string that fails validation is announced as unreadable, not plain text`() {
        // "01" + gtin + "10ABC17270831": the expiry gets silently swallowed into the batch
        // with no separator, so :guidance-core's parseGs1ElementString rejects it (see
        // Gs1ElementStringTest) -- but it still looks GS1-shaped, so it must not fall
        // through to plain text either.
        val raw = "0107799999000124" + "10ABC17270831"

        assertEquals(ScannedContent.Gs1Unreadable(raw), scannedContentFromZxingText(raw, currentYear = 2026))
    }

    @Test
    fun `plain text that merely starts with digits stays plain text, not GS1-unreadable`() {
        assertEquals(ScannedContent.PlainText("12345 not gs1 at all"), scannedContentFromZxingText("12345 not gs1 at all"))
    }
}
