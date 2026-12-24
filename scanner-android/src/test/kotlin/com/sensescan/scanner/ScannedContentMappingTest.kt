package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.crc16CcittFalse
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [scannedContentOf] maps ML Kit's value type and typed fields to the pure
 * [ScannedContent] model `:guidance-core` announces. It never takes an ML Kit `Barcode`
 * itself -- [BarcodeTypedFields] is what the adapter ([CodeScanner], [ImageCodeReader])
 * fills from one -- so this stays a plain JVM test, no Robolectric or device needed.
 *
 * A missing or blank typed field for the reported type must fall back safely (to
 * [com.sensescan.guidance.content.parseEmvPayment] and then plain text), never throw:
 * the payload is attacker-controlled, and a type without its matching field is exactly
 * what a corrupted or hostile code produces.
 */
class ScannedContentMappingTest {

    private fun tlv(tag: String, value: String): String = tag + value.length.toString().padStart(2, '0') + value

    /** A minimal, valid EMVCo merchant-presented payload (see EmvPaymentTest in :guidance-core). */
    private fun emvPayload(merchantName: String = "Kiosco Juan"): String {
        val body = tlv("00", "01") + tlv("59", merchantName) + "6304"
        val crc = crc16CcittFalse(body.toByteArray(Charsets.UTF_8))
        return body + "%04X".format(crc)
    }

    @Test
    fun `a URL type becomes a web link with its real host, not a user-info spoof`() {
        val raw = "https://mercadopago.com.ar@evil.example"
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = raw)

        assertEquals(
            ScannedContent.WebLink(host = "evil.example", secure = true, url = raw, registrableDomain = "evil.example"),
            scannedContentOf(raw, fields),
        )
    }

    @Test
    fun `a URL type with no url field falls back to the raw value`() {
        val raw = "https://sensescan.test/path"
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = null)

        assertEquals(
            ScannedContent.WebLink(host = "sensescan.test", secure = true, url = raw, registrableDomain = "sensescan.test"),
            scannedContentOf(raw, fields),
        )
    }

    @Test
    fun `a URL type with a blank url field falls back to the raw value rather than an empty link`() {
        val raw = "https://sensescan.test/path"
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = "   ")

        assertEquals(
            ScannedContent.WebLink(host = "sensescan.test", secure = true, url = raw, registrableDomain = "sensescan.test"),
            scannedContentOf(raw, fields),
        )
    }

    @Test
    fun `a URL type fills registrableDomain, naming the real owner behind a phishing-shaped host`() {
        val raw = "https://mercadopago.com.ar.example.net/pay"
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = raw)

        val content = scannedContentOf(raw, fields)

        assertEquals("example.net", (content as ScannedContent.WebLink).registrableDomain)
    }

    @Test
    fun `an open Wi-Fi network reports no password`() {
        val fields = BarcodeTypedFields(
            valueType = Barcode.TYPE_WIFI,
            wifiSsid = "CafeGuest",
            wifiHasPassword = false,
            wifiSecurity = ScannedContent.WifiSecurity.OPEN,
        )

        val content = scannedContentOf("WIFI:S:CafeGuest;T:nopass;;", fields)

        assertEquals(
            ScannedContent.Wifi(ssid = "CafeGuest", security = ScannedContent.WifiSecurity.OPEN, hasPassword = false),
            content,
        )
    }

    @Test
    fun `an open network with a stray non-empty password field is still reported as open`() {
        // A malformed or unusual code could report TYPE_OPEN alongside a non-empty
        // password field; the security, not just the field's emptiness, decides.
        val fields = BarcodeTypedFields(
            valueType = Barcode.TYPE_WIFI,
            wifiSsid = "CafeGuest",
            wifiHasPassword = true,
            wifiSecurity = ScannedContent.WifiSecurity.OPEN,
        )

        val content = scannedContentOf("WIFI:S:CafeGuest;T:nopass;;", fields)

        assertEquals(
            ScannedContent.Wifi(ssid = "CafeGuest", security = ScannedContent.WifiSecurity.OPEN, hasPassword = false),
            content,
        )
    }

    @Test
    fun `a protected Wi-Fi network reports having a password`() {
        val fields = BarcodeTypedFields(
            valueType = Barcode.TYPE_WIFI,
            wifiSsid = "HomeNet",
            wifiHasPassword = true,
            wifiSecurity = ScannedContent.WifiSecurity.WPA,
        )

        val content = scannedContentOf("WIFI:S:HomeNet;T:WPA;P:s3cr3t;;", fields)

        assertEquals(
            ScannedContent.Wifi(ssid = "HomeNet", security = ScannedContent.WifiSecurity.WPA, hasPassword = true),
            content,
        )
    }

    @Test
    fun `a Wi-Fi network whose security is unknown but has a password is still reported as having one`() {
        val fields = BarcodeTypedFields(
            valueType = Barcode.TYPE_WIFI,
            wifiSsid = "HomeNet",
            wifiHasPassword = true,
            wifiSecurity = ScannedContent.WifiSecurity.UNKNOWN,
        )

        val content = scannedContentOf("WIFI:S:HomeNet;;", fields)

        assertEquals(
            ScannedContent.Wifi(ssid = "HomeNet", security = ScannedContent.WifiSecurity.UNKNOWN, hasPassword = true),
            content,
        )
    }

    @Test
    fun `a Wi-Fi type missing its ssid falls back rather than throwing`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_WIFI, wifiSsid = null)

        assertEquals(ScannedContent.PlainText("garbled wifi payload"), scannedContentOf("garbled wifi payload", fields))
    }

    @Test
    fun `blank typed fields fall back to plain text instead of an empty sentence`() {
        val blanks = listOf(
            BarcodeTypedFields(valueType = Barcode.TYPE_WIFI, wifiSsid = " ", wifiHasPassword = true),
            BarcodeTypedFields(valueType = Barcode.TYPE_PHONE, phoneNumber = ""),
            BarcodeTypedFields(valueType = Barcode.TYPE_EMAIL, emailAddress = " "),
            BarcodeTypedFields(valueType = Barcode.TYPE_SMS, smsPhoneNumber = ""),
        )

        blanks.forEach { fields ->
            assertEquals(ScannedContent.PlainText("raw"), scannedContentOf("raw", fields), "$fields")
        }
    }

    @Test
    fun `a text or unknown type holding a strict DNI value becomes an Argentine DNI`() {
        val raw = "00000000001@PEREZ GOMEZ@ANA LUCIA@M@10000001@B@01/02/1990@03/04/2020"

        listOf(Barcode.TYPE_TEXT, Barcode.TYPE_UNKNOWN).forEach { type ->
            val content = scannedContentOf(raw, BarcodeTypedFields(valueType = type))

            assertEquals("10000001", (content as ScannedContent.ArgentineDni).documentNumber)
            assertEquals("M", content.sex)
        }
    }

    @Test
    fun `a text type holding an at-separated value that is not a strict DNI stays plain text`() {
        val raw = "00000000001@PEREZ GOMEZ@ANA LUCIA@M@1000000@B@31/02/1990@03/04/2020"

        assertEquals(ScannedContent.PlainText(raw), scannedContentOf(raw, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
    }

    @Test
    fun `a phone type becomes a phone number`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_PHONE, phoneNumber = "+541122334455")

        assertEquals(ScannedContent.Phone("+541122334455"), scannedContentOf("tel:+541122334455", fields))
    }

    @Test
    fun `a phone type missing its number falls back rather than throwing`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_PHONE, phoneNumber = null)

        assertEquals(ScannedContent.PlainText("tel:"), scannedContentOf("tel:", fields))
    }

    @Test
    fun `an email type becomes an email address`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_EMAIL, emailAddress = "juan@example.test")

        assertEquals(ScannedContent.Email("juan@example.test"), scannedContentOf("mailto:juan@example.test", fields))
    }

    @Test
    fun `an SMS type becomes a text message number`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_SMS, smsPhoneNumber = "+541122334455")

        assertEquals(ScannedContent.Sms("+541122334455"), scannedContentOf("smsto:+541122334455", fields))
    }

    @Test
    fun `a geo type becomes a map point`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_GEO, geoLat = -34.6037, geoLng = -58.3816)

        assertEquals(ScannedContent.GeoPoint(-34.6037, -58.3816), scannedContentOf("geo:-34.6037,-58.3816", fields))
    }

    @Test
    fun `a geo type missing a coordinate falls back rather than throwing`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_GEO, geoLat = -34.6037, geoLng = null)

        assertEquals(ScannedContent.PlainText("geo:"), scannedContentOf("geo:", fields))
    }

    @Test
    fun `a contact type keeps the formatted name`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_CONTACT_INFO, contactFormattedName = "Juan Perez")

        assertEquals(ScannedContent.Contact("Juan Perez"), scannedContentOf("MECARD:N:Perez,Juan;;", fields))
    }

    @Test
    fun `a contact type with no name is a nameless contact, not plain text`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_CONTACT_INFO, contactFormattedName = null)

        assertEquals(ScannedContent.Contact(null), scannedContentOf("MECARD:;;", fields))
    }

    @Test
    fun `a contact type carries its phones, emails, urls, addresses, organization and title`() {
        val fields = BarcodeTypedFields(
            valueType = Barcode.TYPE_CONTACT_INFO,
            contactFormattedName = "José Ñandú",
            contactPhones = listOf("+541100000001", "+541100000002"),
            contactEmails = listOf("jose@example.test"),
            contactUrls = listOf("https://example.test/jose"),
            contactAddresses = listOf("Calle Falsa 123, Springfield"),
            contactOrganization = "Panadería Ñandú",
            contactTitle = "Panadero",
        )

        assertEquals(
            ScannedContent.Contact(
                name = "José Ñandú",
                phones = listOf("+541100000001", "+541100000002"),
                emails = listOf("jose@example.test"),
                organization = "Panadería Ñandú",
                title = "Panadero",
                addresses = listOf("Calle Falsa 123, Springfield"),
                urls = listOf("https://example.test/jose"),
            ),
            scannedContentOf("BEGIN:VCARD...", fields),
        )
    }

    @Test
    fun `a contact type has no birthday, ML Kit exposes none`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_CONTACT_INFO, contactFormattedName = "José Ñandú")

        assertEquals(null, scannedContentOf("BEGIN:VCARD...", fields).let { (it as ScannedContent.Contact).birthday })
    }

    @Test
    fun `an oversized contact phone list is capped`() {
        val manyPhones = (1..15).map { "+54110000000$it" }
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_CONTACT_INFO, contactPhones = manyPhones)

        val content = scannedContentOf("BEGIN:VCARD...", fields) as ScannedContent.Contact
        assertEquals(10, content.phones.size)
    }

    @Test
    fun `a calendar event type keeps the summary`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_CALENDAR_EVENT, calendarSummary = "Team lunch")

        assertEquals(ScannedContent.CalendarEvent("Team lunch"), scannedContentOf("BEGIN:VEVENT...", fields))
    }

    @Test
    fun `a calendar event type with a blank summary is nameless`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_CALENDAR_EVENT, calendarSummary = "   ")

        assertEquals(ScannedContent.CalendarEvent(null), scannedContentOf("BEGIN:VEVENT...", fields))
    }

    @Test
    fun `a calendar event type carries its start, end, location and description`() {
        val start = ScannedContent.EventTime(year = 2026, month = 1, day = 1, hour = 10, minute = 0)
        val end = ScannedContent.EventTime(year = 2026, month = 1, day = 1, hour = 11, minute = 30)
        val fields = BarcodeTypedFields(
            valueType = Barcode.TYPE_CALENDAR_EVENT,
            calendarSummary = "Team lunch",
            calendarStart = start,
            calendarEnd = end,
            calendarLocation = "Kiosco Juan",
            calendarDescription = "Bring your own mate",
        )

        assertEquals(
            ScannedContent.CalendarEvent(
                summary = "Team lunch",
                start = start,
                end = end,
                location = "Kiosco Juan",
                description = "Bring your own mate",
            ),
            scannedContentOf("BEGIN:VEVENT...", fields),
        )
    }

    @Test
    fun `an ISBN type becomes a product number`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_ISBN)

        assertEquals(ScannedContent.ProductNumber("9780134685991"), scannedContentOf("9780134685991", fields))
    }

    @Test
    fun `a product type becomes a product number`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_PRODUCT)

        assertEquals(ScannedContent.ProductNumber("012345678905"), scannedContentOf("012345678905", fields))
    }

    @Test
    fun `an EMVCo payment payload under TYPE_TEXT is parsed as a payment`() {
        val payload = emvPayload()
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)

        assertEquals(ScannedContent.Payment("Kiosco Juan", null, null, null), scannedContentOf(payload, fields))
    }

    @Test
    fun `a malformed EMVCo-looking payload under TYPE_TEXT falls back to plain text`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)

        val content = scannedContentOf("not an EMV payload", fields)

        assertEquals(ScannedContent.PlainText("not an EMV payload"), content)
    }

    @Test
    fun `TYPE_UNKNOWN falls back to plain text`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_UNKNOWN)

        assertEquals(ScannedContent.PlainText("random text"), scannedContentOf("random text", fields))
    }

    @Test
    fun `eventTimeOf carries a valid date and time as-is`() {
        assertEquals(
            ScannedContent.EventTime(year = 2026, month = 1, day = 15, hour = 10, minute = 30, isUtc = false),
            eventTimeOf(year = 2026, month = 1, day = 15, hours = 10, minutes = 30, isUtc = false),
        )
    }

    @Test
    fun `eventTimeOf maps ML Kit's negative hour sentinel to a null hour, not literally -1`() {
        assertEquals(
            ScannedContent.EventTime(year = 2026, month = 1, day = 15, hour = null, minute = null),
            eventTimeOf(year = 2026, month = 1, day = 15, hours = -1, minutes = -1, isUtc = false),
        )
    }

    @Test
    fun `eventTimeOf treats a valid hour with a negative minute as date-only, never fabricating a minute`() {
        assertEquals(
            ScannedContent.EventTime(year = 2026, month = 1, day = 15, hour = null, minute = null),
            eventTimeOf(year = 2026, month = 1, day = 15, hours = 10, minutes = -1, isUtc = false),
        )
    }

    @Test
    fun `eventTimeOf treats a negative hour with a valid minute as date-only, never fabricating an hour`() {
        assertEquals(
            ScannedContent.EventTime(year = 2026, month = 1, day = 15, hour = null, minute = null),
            eventTimeOf(year = 2026, month = 1, day = 15, hours = -1, minutes = 30, isUtc = false),
        )
    }

    @Test
    fun `eventTimeOf rejects a date that is not real, such as February 30`() {
        assertEquals(null, eventTimeOf(year = 2026, month = 2, day = 30, hours = -1, minutes = -1, isUtc = false))
    }

    @Test
    fun `eventTimeOf rejects an out-of-range month`() {
        assertEquals(null, eventTimeOf(year = 2026, month = 13, day = 1, hours = -1, minutes = -1, isUtc = false))
    }

    @Test
    fun `eventTimeOf accepts February 29 on a leap year`() {
        assertEquals(
            ScannedContent.EventTime(year = 2024, month = 2, day = 29, hour = null, minute = null),
            eventTimeOf(year = 2024, month = 2, day = 29, hours = -1, minutes = -1, isUtc = false),
        )
    }

    // GS1 product data, tried before the plain web-link mapping (a GS1 Digital Link
    // is a URL too) and before the EMVCo/plain-text fallback. The parsing rules
    // themselves are covered in :guidance-core's Gs1ElementStringTest/Gs1DigitalLinkTest;
    // these only check the dispatch order and the currentYear plumbing.

    @Test
    fun `a URL type carrying a GS1 Digital Link is read as GS1 product data, not a plain web link`() {
        val url = "https://id.example.com/01/07799999000124/10/L2309A/21/SN0001234567?17=270831"
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = url)

        assertEquals(
            ScannedContent.Gs1Product(
                gtin = "07799999000124",
                expiry = Gs1Date(2027, 8, 31),
                batch = "L2309A",
                serial = "SN0001234567",
                link = url,
            ),
            scannedContentOf(url, fields, currentYear = 2026),
        )
    }

    @Test
    fun `a URL type that is not a GS1 Digital Link still becomes a plain web link`() {
        val url = "https://mercadopago.com.ar/pay/123"
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = url)

        assertEquals(
            ScannedContent.WebLink(host = "mercadopago.com.ar", secure = true, url = url, registrableDomain = "mercadopago.com.ar"),
            scannedContentOf(url, fields, currentYear = 2026),
        )
    }

    @Test
    fun `a TYPE_TEXT GS1 element string is read as GS1 product data before EMVCo`() {
        val raw = "01077999990001241727083110L2309A${'\u001D'}21SN0001234567"
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)

        assertEquals(
            ScannedContent.Gs1Product(
                gtin = "07799999000124",
                expiry = Gs1Date(2027, 8, 31),
                batch = "L2309A",
                serial = "SN0001234567",
            ),
            scannedContentOf(raw, fields, currentYear = 2026),
        )
    }

    @Test
    fun `TYPE_UNKNOWN still falls back to plain text when it is neither GS1 nor EMVCo`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_UNKNOWN)

        assertEquals(ScannedContent.PlainText("random text"), scannedContentOf("random text", fields, currentYear = 2026))
    }

    @Test
    fun `a GS1-looking string that fails validation is announced as unreadable, not plain text`() {
        // "01" + gtin + "10ABC17270831": the expiry gets silently swallowed into the batch
        // with no separator, so :guidance-core's parseGs1ElementString rejects it (see
        // Gs1ElementStringTest) -- but it still looks GS1-shaped, so it must not fall
        // through to plain text either.
        val raw = "0107799999000124" + "10ABC17270831"
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)

        assertEquals(ScannedContent.Gs1Unreadable(raw), scannedContentOf(raw, fields, currentYear = 2026))
    }
}
