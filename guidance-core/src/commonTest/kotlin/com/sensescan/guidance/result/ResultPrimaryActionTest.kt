package com.sensescan.guidance.result

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The primary rule, a pure function of what was scanned. The first content action is the
 * primary one; with none, scanning again is. Common code, no platform.
 */
class ResultPrimaryActionTest {

    private fun primary(content: ScannedContent) = primaryActionFor(content)

    @Test
    fun `a web link makes Open link primary`() {
        assertEquals(PrimaryResultAction.OPEN_LINK, primary(ScannedContent.WebLink("example.com", secure = true, url = "https://example.com")))
    }

    @Test
    fun `a GS1 product with a link makes Open link primary one without makes scanning again primary`() {
        assertEquals(
            PrimaryResultAction.OPEN_LINK,
            primary(ScannedContent.Gs1Product(gtin = "07790895000997", link = "https://id.gs1.org/01/07790895000997")),
        )
        assertEquals(PrimaryResultAction.SCAN_AGAIN, primary(ScannedContent.Gs1Product(gtin = "07790895000997", batch = "L123")))
    }

    @Test
    fun `Wi-Fi makes Connect primary with or without a password`() {
        assertEquals(PrimaryResultAction.CONNECT_WIFI, primary(ScannedContent.Wifi("Home", ScannedContent.WifiSecurity.WPA, hasPassword = true)))
        assertEquals(PrimaryResultAction.CONNECT_WIFI, primary(ScannedContent.Wifi("Cafe", ScannedContent.WifiSecurity.OPEN, hasPassword = false)))
    }

    @Test
    fun `a contact makes Add to contacts primary never WhatsApp`() {
        assertEquals(PrimaryResultAction.ADD_CONTACT, primary(ScannedContent.Contact(name = "Ana", phones = listOf("+5491155551234"))))
    }

    @Test
    fun `a calendar event makes Add to calendar primary`() {
        assertEquals(PrimaryResultAction.ADD_CALENDAR, primary(ScannedContent.CalendarEvent(summary = "Party")))
    }

    @Test
    fun `a phone number makes Call primary`() {
        assertEquals(PrimaryResultAction.CALL, primary(ScannedContent.Phone("+5491155551234")))
    }

    @Test
    fun `a passkey sign-in code makes signing in primary and offers nothing else`() {
        assertEquals(PrimaryResultAction.SIGN_IN_WITH_PASSKEY, primary(ScannedContent.PasskeySignIn))
        assertEquals(listOf(ResultActionKind.SIGN_IN_WITH_PASSKEY), contentActionKindsFor(ScannedContent.PasskeySignIn))
    }

    @Test
    fun `an invoice with an official page makes Open link primary`() {
        assertEquals(
            PrimaryResultAction.OPEN_LINK,
            primary(ScannedContent.SpainInvoice("89890001K", "12345678-G33", Gs1Date(2025, 5, 1), "241.40", "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K")),
        )
    }

    @Test
    fun `content with no action makes scanning again primary`() {
        val noAction = listOf(
            ScannedContent.PlainText("hello"),
            ScannedContent.ProductNumber("7790895000997"),
            ScannedContent.Gs1Unreadable("0107790895000997"),
            ScannedContent.Email("a@b.com"),
            ScannedContent.Sms("+5491155551234"),
            ScannedContent.GeoPoint(1.0, 2.0),
            ScannedContent.ArgentineDni(
                procedureNumber = "00000000001",
                surnames = "PEREZ",
                givenNames = "ANA",
                sex = "F",
                documentNumber = "10000001",
                copyLetter = "A",
                birthDate = Gs1Date(1990, 2, 1),
                issueDate = Gs1Date(2020, 4, 3),
                cuilFragment = "123",
            ),
        )
        noAction.forEach { assertEquals(PrimaryResultAction.SCAN_AGAIN, primary(it), "for $it") }
    }

    @Test
    fun `the content actions keep their order the second action never becomes the primary one`() {
        val wifi = ScannedContent.Wifi("Home", ScannedContent.WifiSecurity.WPA, hasPassword = true)
        assertEquals(
            listOf(ResultActionKind.CONNECT_WIFI, ResultActionKind.SHOW_WIFI_PASSWORD),
            contentActionKindsFor(wifi, wifiPasswordAvailable = true),
        )
        val contact = ScannedContent.Contact(name = "Ana", phones = listOf("+5491155551234"))
        assertEquals(
            listOf(ResultActionKind.ADD_CONTACT, ResultActionKind.MESSAGE_WHATSAPP),
            contentActionKindsFor(contact, whatsAppAvailable = true),
        )
        assertEquals(emptyList(), contentActionKindsFor(ScannedContent.PlainText("hello")))
    }
}
