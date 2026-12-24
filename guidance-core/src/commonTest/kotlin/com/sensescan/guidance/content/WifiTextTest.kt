package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [parseWifiContent] classifies a `WIFI:...;;` text's security and whether it has a
 * password, never the password itself. [wifiPasswordOf] is the one place that password is
 * ever read, exercised separately including its escaping.
 */
class WifiTextTest {

    @Test
    fun `a WPA network with a password is reported as WPA with a password`() {
        val wifi = "WIFI:T:WPA;S:CasaMartin;P:s3cr3tPass;;"

        assertEquals(
            ScannedContent.Wifi(ssid = "CasaMartin", security = ScannedContent.WifiSecurity.WPA, hasPassword = true),
            parseWifiContent(wifi),
        )
    }

    @Test
    fun `a WEP network is reported as WEP`() {
        val wifi = "WIFI:T:WEP;S:OldRouter;P:12345;;"

        assertEquals(ScannedContent.WifiSecurity.WEP, parseWifiContent(wifi)?.security)
    }

    @Test
    fun `T nopass is open - even with a stray password field`() {
        val wifi = "WIFI:T:nopass;S:CafeGuest;P:stray;;"

        assertEquals(
            ScannedContent.Wifi(ssid = "CafeGuest", security = ScannedContent.WifiSecurity.OPEN, hasPassword = false),
            parseWifiContent(wifi),
        )
    }

    @Test
    fun `no T field and no password is open`() {
        val wifi = "WIFI:S:CafeGuest;;"

        assertEquals(
            ScannedContent.Wifi(ssid = "CafeGuest", security = ScannedContent.WifiSecurity.OPEN, hasPassword = false),
            parseWifiContent(wifi),
        )
    }

    @Test
    fun `an unrecognised security type is UNKNOWN`() {
        val wifi = "WIFI:T:SAE;S:NewRouter;P:s3cr3t;;"

        assertEquals(ScannedContent.WifiSecurity.UNKNOWN, parseWifiContent(wifi)?.security)
    }

    @Test
    fun `no ssid is null - the caller falls back`() {
        val wifi = "WIFI:T:WPA;P:s3cr3t;;"

        assertNull(parseWifiContent(wifi))
    }

    @Test
    fun `malformed text never throws`() {
        assertNull(parseWifiContent("not a wifi code"))
    }

    @Test
    fun `wifiPasswordOf reads the password when present`() {
        assertEquals("s3cr3tPass", wifiPasswordOf("WIFI:T:WPA;S:CasaMartin;P:s3cr3tPass;;"))
    }

    @Test
    fun `wifiPasswordOf is null when there is no password field`() {
        assertNull(wifiPasswordOf("WIFI:T:nopass;S:CafeGuest;;"))
    }

    @Test
    fun `wifiPasswordOf unescapes an escaped semicolon - colon and backslash`() {
        val wifi = "WIFI:T:WPA;S:Home;P:pa\\;ss\\:wo\\\\rd;;"

        assertEquals("pa;ss:wo\\rd", wifiPasswordOf(wifi))
    }

    @Test
    fun `a hidden network is recognised by its flag`() {
        assertTrue(wifiIsHidden("WIFI:T:WPA;S:Casa;P:clave;H:true;;"))
        assertTrue(wifiIsHidden("WIFI:H:TRUE;S:Casa;;"))
        assertFalse(wifiIsHidden("WIFI:T:WPA;S:Casa;P:clave;H:false;;"))
        assertFalse(wifiIsHidden("WIFI:T:WPA;S:Casa;P:clave;H:;;"))
        assertFalse(wifiIsHidden("WIFI:T:WPA;S:H\\:true;P:clave;;"))
    }
}
