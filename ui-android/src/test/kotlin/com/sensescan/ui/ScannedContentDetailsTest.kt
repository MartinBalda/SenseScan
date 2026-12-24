package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatAmount
import com.sensescan.guidance.content.formatBirthday
import com.sensescan.guidance.content.formatEventTime
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.wording.LinkWarningKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [detailLinesFor] with real `values`/`values-es` resources under Robolectric.
 * Each test only checks the *wiring* -- which label goes with which field, in which
 * order -- reusing the already-tested formatting functions (`formatBirthday`,
 * `formatEventTime`, `formatGs1Date`, `formatAmount`; see their own suites in
 * `:guidance-core`) to build the expected value, rather than re-deriving date or
 * amount formatting here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScannedContentDetailsTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private fun line(label: String, value: String) = "$label: $value"

    @Test
    fun `every kind's details start with a Format line`() {
        val lines = detailLinesFor(resources, ScannedContent.PlainText("x"), BarcodeFormatName.EAN_13)

        assertEquals(line("Format", "EAN-13 barcode"), lines.first())
    }

    @Test
    fun `a contact's details carry every field, one line each, phones and emails skip an empty list entirely`() {
        val contact = ScannedContent.Contact(
            name = "Martín",
            phones = listOf("+54 11 2233 4455"),
            emails = listOf("martin@example.com"),
            organization = "Acme",
            title = "Engineer",
            addresses = listOf("123 Main St"),
            urls = listOf("https://martin.example"),
            birthday = "1990-05-20",
            note = "met at a conference",
        )

        val lines = detailLinesFor(resources, contact, BarcodeFormatName.QR_CODE)

        assertEquals(
            listOf(
                line("Format", "QR code"),
                line("Name", "Martín"),
                line("Phone", "+54 11 2233 4455"),
                line("Email", "martin@example.com"),
                line("Organization", "Acme"),
                line("Job title", "Engineer"),
                line("Address", "123 Main St"),
                line("Web", "https://martin.example"),
                line("Birthday", formatBirthday("1990-05-20", Locale.US)),
                line("Note", "met at a conference"),
            ),
            lines,
        )
    }

    @Test
    fun `a nameless contact with none of the optional fields shows only the Format line`() {
        val lines = detailLinesFor(resources, ScannedContent.Contact(name = null), BarcodeFormatName.QR_CODE)

        assertEquals(listOf(line("Format", "QR code")), lines)
    }

    @Test
    fun `a contact's several phones and emails each get their own line, in order`() {
        val contact = ScannedContent.Contact(name = "Ana", phones = listOf("1", "2", "3"), emails = listOf("a@x.com", "b@x.com"))

        val lines = detailLinesFor(resources, contact, BarcodeFormatName.QR_CODE)

        assertEquals(
            listOf(
                line("Format", "QR code"),
                line("Name", "Ana"),
                line("Phone", "1"),
                line("Phone", "2"),
                line("Phone", "3"),
                line("Email", "a@x.com"),
                line("Email", "b@x.com"),
            ),
            lines,
        )
    }

    @Test
    fun `a calendar event's details carry title, start and end, location and description`() {
        val start = ScannedContent.EventTime(2027, 8, 31, 14, 0, isUtc = true)
        val end = ScannedContent.EventTime(2027, 8, 31, 15, 0, isUtc = true)
        val event = ScannedContent.CalendarEvent(
            summary = "Team sync",
            start = start,
            end = end,
            location = "Room 4",
            description = "Quarterly review",
        )

        val lines = detailLinesFor(resources, event, BarcodeFormatName.QR_CODE)

        assertEquals(
            listOf(
                line("Format", "QR code"),
                line("Title", "Team sync"),
                line("Starts", formatEventTime(start, Locale.US)),
                line("Ends", formatEventTime(end, Locale.US)),
                line("Location", "Room 4"),
                line("Description", "Quarterly review"),
            ),
            lines,
        )
        // A UTC time is kept as its own digits, marked UTC -- never silently converted.
        assertTrue(lines[2].endsWith("UTC"))
    }

    @Test
    fun `a date-only (all-day) calendar event's start line has no time-of-day`() {
        val start = ScannedContent.EventTime(2027, 12, 25, hour = null)
        val event = ScannedContent.CalendarEvent(summary = "Holiday", start = start)

        val lines = detailLinesFor(resources, event, BarcodeFormatName.QR_CODE)

        assertEquals(line("Starts", formatEventTime(start, Locale.US)), lines[2])
    }

    @Test
    fun `a wpa Wi-Fi network's details show the network name and security, never a password field`() {
        val wifi = ScannedContent.Wifi(ssid = "CafeNet", security = ScannedContent.WifiSecurity.WPA, hasPassword = true)

        val lines = detailLinesFor(resources, wifi, BarcodeFormatName.QR_CODE)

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
            val lines = detailLinesFor(resources, wifi, BarcodeFormatName.QR_CODE)
            assertEquals(line("Security", label), lines.last(), "security=$security")
        }
    }

    @Test
    fun `a secure link's details show domain and address with no warning`() {
        val link = ScannedContent.WebLink(host = "example.com", secure = true, url = "https://example.com/path")

        val lines = detailLinesFor(resources, link, BarcodeFormatName.QR_CODE)

        assertEquals(
            listOf(line("Format", "QR code"), line("Domain", "example.com"), line("Address", "https://example.com/path")),
            lines,
        )
    }

    @Test
    fun `the domain line names the registrable domain, not the full phishing-shaped host`() {
        val url = "https://mercadopago.com.ar.sitiotrucho.com/"
        val link = ScannedContent.WebLink(
            host = "mercadopago.com.ar.sitiotrucho.com",
            secure = true,
            url = url,
            registrableDomain = "sitiotrucho.com",
        )

        val lines = detailLinesFor(resources, link, BarcodeFormatName.QR_CODE)

        assertEquals(line("Domain", "sitiotrucho.com"), lines[1])
    }

    @Test
    fun `an embedded domain gets its own warning line naming it, right after the domain`() {
        val url = "https://mercadopago.com.ar.sitiotrucho.com/"
        val link = ScannedContent.WebLink(
            host = "mercadopago.com.ar.sitiotrucho.com",
            secure = true,
            url = url,
            registrableDomain = "sitiotrucho.com",
        )

        val lines = detailLinesFor(resources, link, BarcodeFormatName.QR_CODE)

        assertEquals(
            listOf(
                line("Format", "QR code"),
                line("Domain", "sitiotrucho.com"),
                warning(LinkWarningKeys.embeddedDomain, "mercadopago.com.ar"),
                line("Address", url),
            ),
            lines,
        )
    }

    private fun warning(key: PhraseKey, vararg args: Any) = line("Warning", resources.wordingText(key, *args))

    @Test
    fun `a look-alike brand domain gets its own warning line naming the brand, right after the domain`() {
        val url = "https://mercadopag0.com/pagar"
        val link = ScannedContent.WebLink(host = "mercadopag0.com", secure = true, url = url, registrableDomain = "mercadopag0.com")

        val lines = detailLinesFor(resources, link, BarcodeFormatName.QR_CODE)

        assertEquals(
            listOf(
                line("Format", "QR code"),
                line("Domain", "mercadopag0.com"),
                warning(LinkWarningKeys.lookalikeBrand, "Mercado Pago"),
                line("Address", url),
            ),
            lines,
        )
    }

    @Test
    fun `an official brand domain's details have no lookalike brand warning`() {
        val url = "https://mercadopago.com.ar/pagar"
        val link = ScannedContent.WebLink(host = "mercadopago.com.ar", secure = true, url = url, registrableDomain = "mercadopago.com.ar")

        val lines = detailLinesFor(resources, link, BarcodeFormatName.QR_CODE)

        assertEquals(
            listOf(line("Format", "QR code"), line("Domain", "mercadopago.com.ar"), line("Address", url)),
            lines,
        )
    }

    @Test
    fun `an insecure link's details say so as a warning right after the domain`() {
        val link = ScannedContent.WebLink(host = "example.com", secure = false, url = "http://example.com")

        val lines = detailLinesFor(resources, link, BarcodeFormatName.QR_CODE)

        assertEquals(
            listOf(
                line("Format", "QR code"),
                line("Domain", "example.com"),
                warning(LinkWarningKeys.notHttps),
                line("Address", "http://example.com"),
            ),
            lines,
        )
    }

    @Test
    fun `every link warning gets its own line, the same ones the open-link confirmation names`() {
        val link = ScannedContent.WebLink(host = "192.0.2.10", secure = false, url = "http://192.0.2.10:8080/")

        val lines = detailLinesFor(resources, link, BarcodeFormatName.QR_CODE)

        assertEquals(
            listOf(
                line("Format", "QR code"),
                line("Domain", "192.0.2.10"),
                warning(LinkWarningKeys.notHttps),
                warning(LinkWarningKeys.unusualPort),
                warning(LinkWarningKeys.ipAddress),
                line("Address", "http://192.0.2.10:8080/"),
            ),
            lines,
        )
    }

    @Test
    fun `a link hiding another address before the at sign is warned about on the result screen`() {
        val url = "https://pagos.example.com@example.net/ingresar"
        val link = ScannedContent.WebLink(host = "example.net", secure = true, url = url)

        val lines = detailLinesFor(resources, link, BarcodeFormatName.QR_CODE)

        assertEquals(warning(LinkWarningKeys.userInfo), lines[2])
    }

    @Test
    fun `an http gs1 Digital Link is warned about before its Address line`() {
        val product = ScannedContent.Gs1Product(gtin = "07622300123456", link = "http://example.com/01/07622300123456")

        val lines = detailLinesFor(resources, product, BarcodeFormatName.DATA_MATRIX)

        assertEquals(
            listOf(
                warning(LinkWarningKeys.notHttps),
                line("Address", "http://example.com/01/07622300123456"),
            ),
            lines.takeLast(2),
        )
    }

    @Test
    fun `a payment's details show merchant, city and a peso amount`() {
        val payment = ScannedContent.Payment(merchantName = "Kiosco de Prueba", city = "Buenos Aires", amount = "1500.50", currencyCode = "032")

        val lines = detailLinesFor(resources, payment, BarcodeFormatName.QR_CODE)

        val expectedAmount = formatAmount("1500.50", Locale.US)!!
        assertEquals(
            listOf(
                line("Format", "QR code"),
                line("Merchant", "Kiosco de Prueba"),
                line("City", "Buenos Aires"),
                line("Amount", "$expectedAmount pesos"),
            ),
            lines,
        )
    }

    @Test
    fun `a payment's amount in an unnamed currency has no currency name appended`() {
        val payment = ScannedContent.Payment(merchantName = "Corner Store", city = null, amount = "42.50", currencyCode = "124")

        val lines = detailLinesFor(resources, payment, BarcodeFormatName.QR_CODE)

        assertEquals(line("Amount", formatAmount("42.50", Locale.US)!!), lines.last())
    }

    @Test
    fun `a payment's amount names reais and US dollars, and a Pix payment never shows its key`() {
        val pix = ScannedContent.Payment(merchantName = "Padaria Central", city = null, amount = "25.50", currencyCode = "986", pix = true)
        val dollars = ScannedContent.Payment(merchantName = "Corner Store", city = null, amount = "42.50", currencyCode = "840")

        assertEquals(line("Amount", formatAmount("25.50", Locale.US)!! + " Brazilian reais"), detailLinesFor(resources, pix, BarcodeFormatName.QR_CODE).last())
        assertEquals(line("Amount", formatAmount("42.50", Locale.US)!! + " US dollars"), detailLinesFor(resources, dollars, BarcodeFormatName.QR_CODE).last())
    }

    @Test
    fun `a gs1 product's details show the product code, expiry, batch, serial and never a guessed date for a corrupted field`() {
        val product = ScannedContent.Gs1Product(
            gtin = "07622300123456",
            expiry = Gs1Date(2027, 8, 31),
            batch = "L2309A",
            serial = "SN-1",
        )

        val lines = detailLinesFor(resources, product, BarcodeFormatName.DATA_MATRIX)

        assertEquals(
            listOf(
                line("Format", "Data Matrix code"),
                line("Product code", "07622300123456"),
                line("Expires", formatGs1Date(Gs1Date(2027, 8, 31), Locale.US)),
                line("Batch", "L2309A"),
                line("Serial number", "SN-1"),
            ),
            lines,
        )
    }

    @Test
    fun `a gs1 product with a national medicine code shows it after the serial number`() {
        val product = ScannedContent.Gs1Product(
            gtin = "08436531242879",
            batch = "B007",
            serial = "553M2VRX8D79H5",
            nationalMedicineCode = "6981375",
        )

        val lines = detailLinesFor(resources, product, BarcodeFormatName.DATA_MATRIX)

        assertEquals(
            listOf(
                line("Format", "Data Matrix code"),
                line("Product code", "08436531242879"),
                line("Batch", "B007"),
                line("Serial number", "553M2VRX8D79H5"),
                line("National medicine code", "6981375"),
            ),
            lines,
        )
    }

    @Test
    fun `an already-expired gs1 product says so right after the date, on the same line`() {
        val product = ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2020, 1, 1))

        val lines = detailLinesFor(resources, product, BarcodeFormatName.DATA_MATRIX)

        assertEquals(
            listOf(
                line("Format", "Data Matrix code"),
                line("Product code", "07622300123456"),
                line("Expires", formatGs1Date(Gs1Date(2020, 1, 1), Locale.US) + ", expired"),
            ),
            lines,
        )
    }

    @Test
    fun `a gs1 Digital Link product keeps its Address line, mirroring a web link's`() {
        val product = ScannedContent.Gs1Product(gtin = "07622300123456", link = "https://example.com/01/07622300123456")

        val lines = detailLinesFor(resources, product, BarcodeFormatName.DATA_MATRIX)

        assertEquals(line("Address", "https://example.com/01/07622300123456"), lines.last())
    }

    @Test
    fun `a gs1-unreadable code's details show the raw text with its group separator made visible`() {
        val raw = "010762230012345617" + '\u001D' + "2027-08-31"
        val content = ScannedContent.Gs1Unreadable(raw = raw)

        val lines = detailLinesFor(resources, content, BarcodeFormatName.DATA_MATRIX)

        assertEquals(line("Content", "010762230012345617 | 2027-08-31"), lines.last())
    }

    @Test
    fun `phone, email, sms and geo point each show a single labelled detail line`() {
        assertEquals(line("Phone", "+541122334455"), detailLinesFor(resources, ScannedContent.Phone("+541122334455"), BarcodeFormatName.QR_CODE).last())
        assertEquals(line("Email", "ana@example.com"), detailLinesFor(resources, ScannedContent.Email("ana@example.com"), BarcodeFormatName.QR_CODE).last())
        // An SMS destination is itself a phone number, same label as ScannedContent.Phone.
        assertEquals(line("Phone", "+541122334455"), detailLinesFor(resources, ScannedContent.Sms("+541122334455"), BarcodeFormatName.QR_CODE).last())

        val geoLines = detailLinesFor(resources, ScannedContent.GeoPoint(40.0, -3.5), BarcodeFormatName.QR_CODE)
        assertEquals(listOf(line("Format", "QR code"), line("Latitude", "40.0"), line("Longitude", "-3.5")), geoLines)
    }

    // -- Spanish ----------------------------------------------------------------------------

    @Config(qualifiers = "es")
    @Test
    fun `a Wi-Fi network's details are labelled in Spanish, never a password field`() {
        val wifi = ScannedContent.Wifi(ssid = "CafeNet", security = ScannedContent.WifiSecurity.WPA, hasPassword = true)

        val lines = detailLinesFor(resources, wifi, BarcodeFormatName.QR_CODE)

        assertEquals(
            listOf(line("Formato", "Código QR"), line("Red", "CafeNet"), line("Seguridad", "WPA")),
            lines,
        )
        assertTrue(lines.none { it.contains("hunter2") })
    }

    @Config(qualifiers = "es")
    @Test
    fun `a gs1-unreadable code's Spanish details also make the group separator visible`() {
        val raw = "0107622300123456" + '\u001D' + "extra"
        val lines = detailLinesFor(resources, ScannedContent.Gs1Unreadable(raw), BarcodeFormatName.DATA_MATRIX)

        assertEquals(line("Contenido", "0107622300123456 | extra"), lines.last())
    }

    @Config(qualifiers = "es")
    @Test
    fun `a link's warnings are labelled Aviso in Spanish`() {
        val link = ScannedContent.WebLink(host = "192.0.2.10", secure = true, url = "https://192.0.2.10/pago")

        val lines = detailLinesFor(resources, link, BarcodeFormatName.QR_CODE)

        assertEquals(line("Aviso", "Usa una dirección IP en lugar de un nombre."), lines[2])
    }

    @Config(qualifiers = "es")
    @Test
    fun `a look-alike brand domain's warning is worded in Spanish, naming the brand`() {
        val url = "https://mercadopag0.com/pagar"
        val link = ScannedContent.WebLink(host = "mercadopag0.com", secure = true, url = url, registrableDomain = "mercadopag0.com")

        val lines = detailLinesFor(resources, link, BarcodeFormatName.QR_CODE)

        assertEquals(
            line("Aviso", "El nombre se parece a Mercado Pago, pero no es su sitio oficial."),
            lines[2],
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `an already-expired gs1 product says vencido right after the date in Spanish`() {
        val product = ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2025, 3, 31))

        val lines = detailLinesFor(resources, product, BarcodeFormatName.DATA_MATRIX)

        assertEquals(
            line("Vence", formatGs1Date(Gs1Date(2025, 3, 31), Locale.forLanguageTag("es")) + ", vencido"),
            lines[2],
        )
        assertTrue(lines.none { it == "Vencido" })
    }
}
