package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [ScannedContent.linkHostOf] returns the host a browser would actually navigate to,
 * so a look-alike host planted in the user-info, fragment or query never gets announced
 * as if it were the destination (quishing defence).
 */
class ScannedContentTest {

    @Test
    fun `plain host is lowercased`() {
        assertEquals("example.com", linkHostOf("https://example.com/path"))
    }

    @Test
    fun `only http and https are links`() {
        assertNull(linkHostOf("mailto:someone@example.com"))
        assertNull(linkHostOf("ftp://example.com/file"))
        assertNull(linkHostOf("javascript:alert(1)"))
    }

    @Test
    fun `scheme is case-insensitive`() {
        assertEquals("example.com", linkHostOf("HTTP://example.com"))
    }

    @Test
    fun `user-info before the last at sign is never the host`() {
        assertEquals(
            "evil.example",
            linkHostOf("https://mercadopago.com.ar@evil.example/x"),
        )
    }

    @Test
    fun `credentials with both user and password are stripped`() {
        assertEquals("host", linkHostOf("http://user:pass@host:8080/p"))
    }

    @Test
    fun `an at sign only inside the fragment does not become the host`() {
        assertEquals("evil.example", linkHostOf("https://evil.example#@mercadopago.com.ar"))
    }

    @Test
    fun `an at sign only inside the query does not become the host`() {
        assertEquals("evil.example", linkHostOf("https://evil.example?@mercadopago.com.ar"))
    }

    @Test
    fun `a percent-encoded at sign is not decoded into a real separator`() {
        val host = linkHostOf("https://a.com%40b.com")
        assertEquals("a.com%40b.com", host)
        assertTrue(host != "b.com")
    }

    @Test
    fun `port is stripped from the host`() {
        assertEquals("example.com", linkHostOf("https://example.com:443/path"))
    }

    @Test
    fun `a single trailing dot is removed`() {
        assertEquals("example.com", linkHostOf("HTTPS://Example.COM."))
    }

    @Test
    fun `an ipv4 literal is kept as the host`() {
        assertEquals("192.168.1.1", linkHostOf("http://192.168.1.1:8080/"))
    }

    @Test
    fun `a bracketed ipv6 literal is kept with its brackets`() {
        assertEquals("[::1]", linkHostOf("http://[::1]:8080/"))
    }

    @Test
    fun `punycode labels are kept verbatim - never decoded`() {
        assertEquals("xn--80ak6aa92e.com", linkHostOf("https://xn--80ak6aa92e.com/"))
    }

    @Test
    fun `backslashes are treated as path delimiters - like a browser does for http s`() {
        assertEquals(
            "evil.example",
            linkHostOf("https://evil.example\\@mercadopago.com.ar"),
        )
    }

    @Test
    fun `a missing host is null`() {
        assertNull(linkHostOf("https:///path"))
    }

    @Test
    fun `an empty string is null`() {
        assertNull(linkHostOf(""))
    }

    @Test
    fun `webLinkOf yields a WebLink when a host is found`() {
        val content = webLinkOf("https://example.com/path")

        assertTrue(content is ScannedContent.WebLink)
        assertEquals("example.com", (content as ScannedContent.WebLink).host)
        assertTrue(content.secure)
        assertEquals("https://example.com/path", content.url)
    }

    @Test
    fun `webLinkOf marks http as not secure`() {
        val content = webLinkOf("http://example.com/path")

        assertTrue(content is ScannedContent.WebLink)
        assertEquals(false, (content as ScannedContent.WebLink).secure)
    }

    @Test
    fun `webLinkOf falls back to PlainText when there is no host`() {
        val content = webLinkOf("not a url at all")

        assertTrue(content is ScannedContent.PlainText)
        assertEquals("not a url at all", (content as ScannedContent.PlainText).value)
    }

    @Test
    fun `webLinkOf falls back to PlainText for a look-alike scheme trick with no real host`() {
        val content = webLinkOf("mailto:someone@example.com")

        assertTrue(content is ScannedContent.PlainText)
    }

    @Test
    fun `webLinkOf judges https from the same normalised form as the host`() {
        val raw = "HTTPS:\\\\evil.example\\pay"
        val content = webLinkOf(raw)

        assertEquals(
            ScannedContent.WebLink(host = "evil.example", secure = true, url = raw, registrableDomain = "evil.example"),
            content,
        )
    }

    // -- registrableDomain: what the sentence, details and confirmation actually name --

    @Test
    fun `webLinkOf fills registrableDomain from the public suffix list - stripping subdomains`() {
        val content = webLinkOf("https://www.example.com/path")

        assertTrue(content is ScannedContent.WebLink)
        assertEquals("www.example.com", (content as ScannedContent.WebLink).host)
        assertEquals("example.com", content.registrableDomain)
    }

    @Test
    fun `webLinkOf names the real owner behind a phishing-shaped host - not the trusted-looking prefix`() {
        val content = webLinkOf("https://mercadopago.com.ar.example.net/pay")

        assertTrue(content is ScannedContent.WebLink)
        assertEquals("example.net", (content as ScannedContent.WebLink).registrableDomain)
    }

    @Test
    fun `webLinkOf leaves registrableDomain null for an ip literal`() {
        val content = webLinkOf("http://192.168.1.1/")

        assertTrue(content is ScannedContent.WebLink)
        assertEquals(null, (content as ScannedContent.WebLink).registrableDomain)
    }
}
