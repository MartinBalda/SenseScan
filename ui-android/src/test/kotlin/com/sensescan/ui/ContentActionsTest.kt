package com.sensescan.ui

import android.app.Activity
import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.net.wifi.WifiNetworkSuggestion
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.epochMillisOf
import com.sensescan.guidance.content.webLinkOf
import com.sensescan.guidance.wording.LinkWarningKeys
import com.sensescan.guidance.wording.OutcomeKeys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * JVM tests for [ContentActions], the T11 Android glue that shipped with device
 * validation only -- no test source set existed for it at the time (see the feature
 * document's T11/T15 entries). Robolectric supplies a real `android.content.Intent`,
 * `Resources` and `WifiNetworkSuggestion` so these assertions read the actual extras a
 * device would see, rather than a hand-rolled fake of the Android SDK.
 *
 * Every test here builds its own [ScannedContent] rather than going through a parser,
 * since the mapping from raw text to content is already covered where it happens
 * (`:guidance-core`, `:scanner-android`): this file is only about what [ContentActions]
 * itself does with an already-typed [ScannedContent].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContentActionsTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    // -- Link ------------------------------------------------------------------------

    @Test
    fun `openInBrowserIntent is ACTION_VIEW, browsable, with the exact url`() {
        val url = "https://example.com/path?x=1"

        val intent = ContentActions.openInBrowserIntent(url)

        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertTrue(intent.categories.orEmpty().contains(Intent.CATEGORY_BROWSABLE))
        assertEquals(url.toUri(), intent.data)
    }

    @Test
    fun `link warning dialog names the real host behind a user-info spoof, never the look-alike`() {
        val spoofed = "https://mercadopago.com.ar@evil.example"
        val link = webLinkOf(spoofed) as ScannedContent.WebLink
        assertEquals("evil.example", link.host) // sanity: this is the bug T1 fixed, not what this file re-tests.

        val message = ContentActions.openLinkDialogMessage(resources, link)

        assertTrue(message.contains("evil.example"), "message should name the real host: $message")
        assertFalse(
            message.contains("mercadopago.com.ar"),
            "the look-alike user-info prefix must never be announced as the destination: $message",
        )
        assertTrue(
            message.contains(resources.wordingText(LinkWarningKeys.userInfo)),
            "message should include the user-info warning sentence: $message",
        )
    }

    @Test
    fun `link warning dialog lists every warning for a suspicious link, in linkWarningsOf's order`() {
        // http (not https), an IP address, an unusual port: three warnings on one url.
        val link = ScannedContent.WebLink(host = "192.168.0.1", secure = false, url = "http://192.168.0.1:8080/pay")

        val message = ContentActions.openLinkDialogMessage(resources, link)

        assertTrue(message.contains(resources.wordingText(LinkWarningKeys.notHttps)))
        assertTrue(message.contains(resources.wordingText(LinkWarningKeys.ipAddress)))
        assertTrue(message.contains(resources.wordingText(LinkWarningKeys.unusualPort)))
    }

    @Test
    fun `link warning dialog has no warning sentence for a plain secure link`() {
        val link = ScannedContent.WebLink(host = "example.com", secure = true, url = "https://example.com")

        val message = ContentActions.openLinkDialogMessage(resources, link)

        assertEquals(resources.getString(R.string.sensescan_open_link_message, "example.com"), message)
    }

    @Test
    fun `link warning dialog names the brand a look-alike domain imitates`() {
        val url = "https://mercadopag0.com/pagar"
        val link = webLinkOf(url) as ScannedContent.WebLink

        val message = ContentActions.openLinkDialogMessage(resources, link)

        assertTrue(
            message.contains(resources.wordingText(LinkWarningKeys.lookalikeBrand, "Mercado Pago")),
            "message should name the brand the look-alike domain imitates: $message",
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `link warning dialog names the brand in Spanish`() {
        val url = "https://paypa1.com/"
        val link = webLinkOf(url) as ScannedContent.WebLink

        val message = ContentActions.openLinkDialogMessage(resources, link)

        assertTrue(
            message.contains(resources.wordingText(LinkWarningKeys.lookalikeBrand, "PayPal")),
            "Spanish message should name the brand: $message",
        )
    }

    @Test
    fun `an official brand domain's open link dialog has no lookalike brand sentence`() {
        val url = "https://mercadopago.com.ar/pagar"
        val link = webLinkOf(url) as ScannedContent.WebLink

        val message = ContentActions.openLinkDialogMessage(resources, link)

        assertFalse(message.contains("Mercado Pago"), "an official domain must never be worded as a look-alike: $message")
    }

    @Test
    fun `link warning dialog names the registrable domain, not the full phishing-shaped host`() {
        val url = "https://mercadopago.com.ar.example.net/pay"
        val link = webLinkOf(url) as ScannedContent.WebLink
        assertEquals("example.net", link.registrableDomain) // sanity: :guidance-core already covers this.

        val message = ContentActions.openLinkDialogMessage(resources, link)

        assertTrue(
            message.startsWith(resources.getString(R.string.sensescan_open_link_message, "example.net")),
            "message should open by naming the registrable domain, not the full host: $message",
        )
        assertTrue(
            message.contains(resources.wordingText(LinkWarningKeys.embeddedDomain, "mercadopago.com.ar")),
            "message should name the embedded domain it found: $message",
        )
    }

    // -- Wi-Fi -------------------------------------------------------------------------

    @Config(sdk = [30, 31, 32, 33, 34, 35])
    @Test
    fun `a wpa network whose password was extracted suggests one network, the password reaching only the suggestion`() {
        val raw = "WIFI:S:MyNetwork;T:WPA;P:Sup3rSecret;;"
        val wifi = ScannedContent.Wifi(ssid = "MyNetwork", security = ScannedContent.WifiSecurity.WPA, hasPassword = true)

        val intent = ContentActions.wifiAddNetworkIntent(wifi, raw)

        assertNotNull(intent)
        assertEquals(Settings.ACTION_WIFI_ADD_NETWORKS, intent.action)
        // Exactly one extra: the suggestion list. If the password had leaked anywhere
        // else on the intent, it would show up as a second extra key here.
        assertEquals(setOf(Settings.EXTRA_WIFI_NETWORK_LIST), intent.extras?.keySet())
        @Suppress("DEPRECATION")
        val suggestions = intent.getParcelableArrayListExtra<WifiNetworkSuggestion>(Settings.EXTRA_WIFI_NETWORK_LIST)
        assertNotNull(suggestions)
        assertEquals(1, suggestions.size)
        assertEquals("MyNetwork", suggestions[0].ssid)
        // The suggestion must carry the password: without it Android would be offered
        // a WPA network as an open one.
        assertEquals("Sup3rSecret", suggestions[0].passphrase)
    }

    @Config(sdk = [30, 31, 32, 33, 34, 35])
    @Test
    fun `an open network suggests one network with no passphrase`() {
        val raw = "WIFI:S:CafeGuest;T:nopass;;"
        val wifi = ScannedContent.Wifi(ssid = "CafeGuest", security = ScannedContent.WifiSecurity.OPEN, hasPassword = false)

        val intent = ContentActions.wifiAddNetworkIntent(wifi, raw)

        assertNotNull(intent)
        assertEquals(Settings.ACTION_WIFI_ADD_NETWORKS, intent.action)
        @Suppress("DEPRECATION")
        val suggestions = intent.getParcelableArrayListExtra<WifiNetworkSuggestion>(Settings.EXTRA_WIFI_NETWORK_LIST)
        assertNotNull(suggestions)
        assertEquals(1, suggestions.size)
        assertEquals("CafeGuest", suggestions[0].ssid)
        assertNull(suggestions[0].passphrase)
    }

    @Config(sdk = [30, 31, 32, 33, 34, 35])
    @Test
    fun `a wpa network whose password could not be extracted from the raw text falls back to settings, never an open suggestion`() {
        // ML Kit's typed field claims a password, but the raw WIFI text carries none --
        // exactly the T14 (recorded in the parent feature's Delivery slice 4) bug: this
        // must never be offered to the system as if it were open.
        val raw = "WIFI:S:MyNetwork;T:WPA;;"
        val wifi = ScannedContent.Wifi(ssid = "MyNetwork", security = ScannedContent.WifiSecurity.WPA, hasPassword = true)

        val intent = ContentActions.wifiAddNetworkIntent(wifi, raw)

        assertNull(intent)
    }

    @Config(sdk = [30, 31, 32, 33, 34, 35])
    @Test
    fun `wep falls back to settings, suggestions cannot express it`() {
        val raw = "WIFI:S:OldRouter;T:WEP;P:12345;;"
        val wifi = ScannedContent.Wifi(ssid = "OldRouter", security = ScannedContent.WifiSecurity.WEP, hasPassword = true)

        assertFalse(ContentActions.canSuggestWifiNetwork(wifi.security))
        assertNull(ContentActions.wifiAddNetworkIntent(wifi, raw))
    }

    @Config(sdk = [29])
    @Test
    fun `API 29 falls back to settings even for a wpa network with an extractable password`() {
        val raw = "WIFI:S:MyNetwork;T:WPA;P:Sup3rSecret;;"
        val wifi = ScannedContent.Wifi(ssid = "MyNetwork", security = ScannedContent.WifiSecurity.WPA, hasPassword = true)

        assertFalse(ContentActions.canSuggestWifiNetwork(wifi.security))
        assertNull(ContentActions.wifiAddNetworkIntent(wifi, raw))
    }

    @Test
    fun `wifiSettingsIntent opens plain Wi-Fi settings`() {
        assertEquals(Settings.ACTION_WIFI_SETTINGS, ContentActions.wifiSettingsIntent().action)
    }

    // -- Dial ----------------------------------------------------------------------

    @Test
    fun `dialIntent uses ACTION_DIAL with a tel uri, never ACTION_CALL`() {
        val intent = ContentActions.dialIntent("+541122334455")

        assertEquals(Intent.ACTION_DIAL, intent.action)
        assertNotEquals(Intent.ACTION_CALL, intent.action)
        assertEquals("tel:+541122334455".toUri(), intent.data)
    }

    // -- WhatsApp --------------------------------------------------------------------

    @Test
    fun `whatsAppIntentFor picks the first phone with enough digits, not just the first in the list`() {
        // The first phone is too short to plausibly be real (landline extension, or a
        // truncated number); the second is a genuine mobile number -- see 4f142d5.
        val contact = ScannedContent.Contact(name = "Ana", phones = listOf("123", "+54 9 11 2233-4455"))

        val intent = ContentActions.whatsAppIntentFor(contact)

        assertNotNull(intent)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://wa.me/5491122334455".toUri(), intent.data)
    }

    @Test
    fun `whatsAppIntentFor is null when no phone has enough digits`() {
        val contact = ScannedContent.Contact(name = "Ana", phones = listOf("123", "45"))

        assertNull(ContentActions.whatsAppIntentFor(contact))
    }

    @Test
    fun `whatsAppIntentFor is null for a contact with no phones at all`() {
        assertNull(ContentActions.whatsAppIntentFor(ScannedContent.Contact(name = "Ana")))
    }

    // -- Calendar ----------------------------------------------------------------------

    @Test
    fun `calendarInsertIntent carries title, location, description and begin-end millis for a UTC time`() {
        val start = ScannedContent.EventTime(2027, 8, 31, 14, 0, isUtc = true)
        val end = ScannedContent.EventTime(2027, 8, 31, 15, 0, isUtc = true)
        val event = ScannedContent.CalendarEvent(
            summary = "Team sync",
            start = start,
            end = end,
            location = "Room 4",
            description = "Quarterly review",
        )

        val intent = ContentActions.calendarInsertIntent(event)

        assertEquals(Intent.ACTION_INSERT, intent.action)
        assertEquals(CalendarContract.Events.CONTENT_URI, intent.data)
        assertEquals("Team sync", intent.getStringExtra(CalendarContract.Events.TITLE))
        assertEquals("Room 4", intent.getStringExtra(CalendarContract.Events.EVENT_LOCATION))
        assertEquals("Quarterly review", intent.getStringExtra(CalendarContract.Events.DESCRIPTION))
        assertFalse(intent.hasExtra(CalendarContract.EXTRA_EVENT_ALL_DAY))
        assertEquals(epochMillisOf(start), intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1))
        assertEquals(epochMillisOf(end), intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1))
    }

    @Test
    fun `calendarInsertIntent computes begin time in the device zone for a local (non-UTC) time`() {
        val local = ScannedContent.EventTime(2027, 3, 15, 9, 30, isUtc = false)
        val event = ScannedContent.CalendarEvent(summary = "Local meeting", start = local)

        val intent = ContentActions.calendarInsertIntent(event)

        // epochMillisOf itself picks the zone (device default for a non-UTC time); this
        // only checks the intent carries exactly what that function computes, not the
        // zone math again (already covered by EventTimeMillisTest in :guidance-core).
        assertEquals(epochMillisOf(local), intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1))
    }

    @Test
    fun `an all-day (date-only) event sets EXTRA_EVENT_ALL_DAY`() {
        val start = ScannedContent.EventTime(2027, 12, 25, hour = null)
        val event = ScannedContent.CalendarEvent(summary = "Holiday", start = start)

        val intent = ContentActions.calendarInsertIntent(event)

        assertTrue(intent.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false))
        assertEquals(epochMillisOf(start), intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1))
    }

    @Test
    fun `an event with no start or end carries no time extras at all`() {
        val event = ScannedContent.CalendarEvent(summary = "Bare event")

        val intent = ContentActions.calendarInsertIntent(event)

        assertFalse(intent.hasExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME))
        assertFalse(intent.hasExtra(CalendarContract.EXTRA_EVENT_END_TIME))
        assertFalse(intent.hasExtra(CalendarContract.EXTRA_EVENT_ALL_DAY))
    }

    // -- Contact ------------------------------------------------------------------------

    @Test
    fun `contactInsertIntent carries name, up to three phones and emails, organization, title and note`() {
        val contact = ScannedContent.Contact(
            name = "Martín",
            phones = listOf("1", "2", "3", "4"),
            emails = listOf("a@x.com", "b@x.com"),
            organization = "Acme",
            title = "Engineer",
            note = "met at a conference",
        )

        val intent = ContentActions.contactInsertIntent(contact)

        assertEquals(ContactsContract.Intents.Insert.ACTION, intent.action)
        assertEquals(ContactsContract.RawContacts.CONTENT_TYPE, intent.type)
        assertEquals("Martín", intent.getStringExtra(ContactsContract.Intents.Insert.NAME))
        assertEquals("1", intent.getStringExtra(ContactsContract.Intents.Insert.PHONE))
        assertEquals("2", intent.getStringExtra(ContactsContract.Intents.Insert.SECONDARY_PHONE))
        assertEquals("3", intent.getStringExtra(ContactsContract.Intents.Insert.TERTIARY_PHONE))
        // The fourth phone has no dedicated extra and is left out -- never dropping the
        // first three to make room for it.
        assertEquals("a@x.com", intent.getStringExtra(ContactsContract.Intents.Insert.EMAIL))
        assertEquals("b@x.com", intent.getStringExtra(ContactsContract.Intents.Insert.SECONDARY_EMAIL))
        assertEquals("Acme", intent.getStringExtra(ContactsContract.Intents.Insert.COMPANY))
        assertEquals("Engineer", intent.getStringExtra(ContactsContract.Intents.Insert.JOB_TITLE))
        assertEquals("met at a conference", intent.getStringExtra(ContactsContract.Intents.Insert.NOTES))
    }

    @Test
    fun `contactInsertIntent carries a url as a website data row and a birthday as an event data row`() {
        val contact = ScannedContent.Contact(name = "Ana", urls = listOf("https://ana.example"), birthday = "1990-05-20")

        val intent = ContentActions.contactInsertIntent(contact)

        @Suppress("DEPRECATION")
        val dataRows = intent.getParcelableArrayListExtra<ContentValues>(ContactsContract.Intents.Insert.DATA)
        assertNotNull(dataRows)
        val website = dataRows.first { it.getAsString(ContactsContract.Data.MIMETYPE) == ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE }
        assertEquals("https://ana.example", website.getAsString(ContactsContract.CommonDataKinds.Website.URL))
        val birthdayRow = dataRows.first { it.getAsString(ContactsContract.Data.MIMETYPE) == ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE }
        assertEquals("1990-05-20", birthdayRow.getAsString(ContactsContract.CommonDataKinds.Event.START_DATE))
    }

    @Test
    fun `contactInsertIntent has no DATA extra at all for a contact with no urls or birthday`() {
        val intent = ContentActions.contactInsertIntent(ScannedContent.Contact(name = "Ana"))

        assertFalse(intent.hasExtra(ContactsContract.Intents.Insert.DATA))
    }

    // -- Wi-Fi add-network result ------------------------------------------------------

    private fun wifiResult(vararg codes: Int) =
        Intent().putIntegerArrayListExtra(Settings.EXTRA_WIFI_NETWORK_RESULT_LIST, arrayListOf(*codes.toTypedArray()))

    @Config(sdk = [30, 35])
    @Test
    fun `an already-saved network gets the already-saved message`() {
        val message = ContentActions.wifiAddResultMessage(
            resources,
            Activity.RESULT_OK,
            wifiResult(Settings.ADD_WIFI_RESULT_ALREADY_EXISTS),
        )

        assertEquals(resources.wordingText(OutcomeKeys.wifiAlreadySaved), message)
    }

    @Config(sdk = [30, 35])
    @Test
    fun `a failed add gets the failure message`() {
        val message = ContentActions.wifiAddResultMessage(
            resources,
            Activity.RESULT_OK,
            wifiResult(Settings.ADD_WIFI_RESULT_ADD_OR_UPDATE_FAILED),
        )

        assertEquals(resources.wordingText(OutcomeKeys.wifiAddFailed), message)
    }

    @Config(sdk = [30, 35])
    @Test
    fun `an added network says nothing, since Android's own dialog already did`() {
        val message = ContentActions.wifiAddResultMessage(
            resources,
            Activity.RESULT_OK,
            wifiResult(Settings.ADD_WIFI_RESULT_SUCCESS),
        )

        assertNull(message)
    }

    @Config(sdk = [30, 35])
    @Test
    fun `a cancelled dialog, or one with no result data, says nothing`() {
        assertNull(ContentActions.wifiAddResultMessage(resources, Activity.RESULT_CANCELED, null))
        assertNull(ContentActions.wifiAddResultMessage(resources, Activity.RESULT_OK, null))
    }
}
