package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * [parseGs1DigitalLink] reads a GS1 Digital Link URL offline. The resolver host
 * is irrelevant by design; only the path (`01/<gtin>` plus optional qualifiers in GS1
 * order) and the query (`17=`, `15=`) matter, and any doubt rejects the whole link to
 * plain text.
 */
class Gs1DigitalLinkTest {

    private val currentYear = 2026
    private val gtin = "07799999000124" // valid check digit, see Gs1GtinTest

    @Test
    fun `the tester's Digital Link example yields gtin - expiry - batch and serial - and keeps the link`() {
        val url = "https://id.example.com/01/$gtin/10/L2309A/21/SN0001234567?17=270831"

        assertEquals(
            ScannedContent.Gs1Product(
                gtin = gtin,
                expiry = Gs1Date(2027, 8, 31),
                bestBefore = null,
                batch = "L2309A",
                serial = "SN0001234567",
                link = url,
            ),
            parseGs1DigitalLink(url, currentYear),
        )
    }

    @Test
    fun `any resolver host is accepted - GS1 Digital Link is host-agnostic`() {
        val url = "https://example.com.ar/01/$gtin"

        assertEquals(gtin, parseGs1DigitalLink(url, currentYear)?.gtin)
    }

    @Test
    fun `a percent-encoded batch is decoded`() {
        // A literal '%' in a path segment must itself be percent-encoded as %25.
        val url = "https://id.example.com/01/$gtin/10/AB%25CD"

        assertEquals("AB%CD", parseGs1DigitalLink(url, currentYear)?.batch)
    }

    @Test
    fun `an 8-digit GTIN is validated and normalised to 14 digits`() {
        val url = "https://id.example.com/01/40170725" // valid EAN-8, see Gs1GtinTest

        assertEquals("00000040170725", parseGs1DigitalLink(url, currentYear)?.gtin)
    }

    @Test
    fun `an invalid GTIN check digit is rejected`() {
        val badGtin = gtin.dropLast(1) + ((gtin.last() - '0' + 1) % 10)
        assertNull(parseGs1DigitalLink("https://id.example.com/01/$badGtin", currentYear))
    }

    @Test
    fun `a bad expiry date in the query is rejected`() {
        assertNull(parseGs1DigitalLink("https://id.example.com/01/$gtin?17=271301", currentYear)) // month 13
    }

    @Test
    fun `an extra unknown path segment is rejected`() {
        assertNull(parseGs1DigitalLink("https://id.example.com/01/$gtin/99/foo", currentYear))
    }

    @Test
    fun `qualifiers out of GS1 order are rejected`() {
        assertNull(parseGs1DigitalLink("https://id.example.com/01/$gtin/21/SN1/10/L1", currentYear))
    }

    @Test
    fun `a non-GS1 URL with no 01 path segment is rejected`() {
        assertNull(parseGs1DigitalLink("https://example.com/about", currentYear))
    }

    @Test
    fun `a scheme other than http and https is rejected`() {
        assertNull(parseGs1DigitalLink("ftp://id.example.com/01/$gtin", currentYear))
    }

    @Test
    fun `an empty host is rejected - so a link this function returns is never one webLinkOf refuses`() {
        assertNull(parseGs1DigitalLink("https:///01/$gtin", currentYear))
    }

    @Test
    fun `an authority made only of user-info or only of a port has no host either and is rejected`() {
        assertNull(parseGs1DigitalLink("https://@/01/$gtin", currentYear))
        assertNull(parseGs1DigitalLink("https://user@/01/$gtin", currentYear))
        assertNull(parseGs1DigitalLink("https://:8080/01/$gtin", currentYear))
        assertNull(parseGs1DigitalLink("https://user@:8080/01/$gtin", currentYear))
    }

    @Test
    fun `a real host after user-info or before a port is still accepted`() {
        assertNotNull(parseGs1DigitalLink("https://id.example.com:8443/01/$gtin", currentYear))
        assertNotNull(parseGs1DigitalLink("https://user@id.example.com/01/$gtin", currentYear))
    }

    @Test
    fun `other query keys are ignored`() {
        val url = "https://id.example.com/01/$gtin?utm_source=poster&17=270831"

        assertEquals(Gs1Date(2027, 8, 31), parseGs1DigitalLink(url, currentYear)?.expiry)
    }

    @Test
    fun `a best-before query value is parsed`() {
        val url = "https://id.example.com/01/$gtin?15=270831"

        assertEquals(Gs1Date(2027, 8, 31), parseGs1DigitalLink(url, currentYear)?.bestBefore)
    }

    @Test
    fun `just the GTIN with no qualifiers or query is accepted`() {
        val url = "https://id.example.com/01/$gtin"

        assertEquals(ScannedContent.Gs1Product(gtin = gtin, link = url), parseGs1DigitalLink(url, currentYear))
    }
}
