package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * [linkWarningsOf] warns about a link the same way [linkHostOf] sees it: the exact
 * same host [linkHostOf] would announce as "the real domain" is what these warnings
 * are computed against, so a spoofed user-info prefix is flagged as [LinkWarning.USER_INFO]
 * rather than silently becoming part of a trusted-looking host.
 */
class LinkRiskTest {

    @Test
    fun `a look-alike user-info prefix is flagged`() {
        assertEquals(
            setOf(LinkWarning.USER_INFO),
            linkWarningsOf("https://mercadopago.com.ar@evil.example"),
        )
    }

    @Test
    fun `plain http and an ip address literal are both flagged`() {
        assertEquals(
            setOf(LinkWarning.NOT_HTTPS, LinkWarning.IP_ADDRESS),
            linkWarningsOf("http://1.2.3.4/"),
        )
    }

    @Test
    fun `a punycode label is flagged`() {
        assertEquals(
            setOf(LinkWarning.PUNYCODE),
            linkWarningsOf("https://xn--mercadopag-xyz.com"),
        )
    }

    @Test
    fun `an unusual port is flagged`() {
        assertEquals(
            setOf(LinkWarning.UNUSUAL_PORT),
            linkWarningsOf("https://example.com:8443"),
        )
    }

    @Test
    fun `a clean https link has no warnings`() {
        assertEquals(emptySet(), linkWarningsOf("https://example.com/path"))
    }

    @Test
    fun `port 443 on https is not flagged as unusual`() {
        assertEquals(emptySet(), linkWarningsOf("https://example.com:443/path"))
    }

    @Test
    fun `port 80 on http is not flagged as unusual - only as not https`() {
        assertEquals(setOf(LinkWarning.NOT_HTTPS), linkWarningsOf("http://example.com:80/path"))
    }

    @Test
    fun `a bracketed ipv6 literal is flagged as an ip address`() {
        assertEquals(setOf(LinkWarning.IP_ADDRESS), linkWarningsOf("https://[::1]/"))
    }

    @Test
    fun `a non-link url has no warnings`() {
        assertEquals(emptySet(), linkWarningsOf("not a url at all"))
    }

    @Test
    fun `a bare decimal number host is flagged as an ip address`() {
        assertEquals(setOf(LinkWarning.IP_ADDRESS), linkWarningsOf("https://3232235777/"))
    }

    @Test
    fun `a bare hexadecimal host is flagged as an ip address`() {
        assertEquals(setOf(LinkWarning.IP_ADDRESS), linkWarningsOf("https://0x7f000001/"))
    }

    @Test
    fun `a dotted host with a hexadecimal part is flagged as an ip address`() {
        assertEquals(setOf(LinkWarning.IP_ADDRESS), linkWarningsOf("https://0x7f.0.0.1/"))
    }

    @Test
    fun `an ip address with a trailing dot is still flagged - as browsers drop the empty last label`() {
        assertEquals(setOf(LinkWarning.IP_ADDRESS), linkWarningsOf("https://192.0.2.10./"))
    }

    @Test
    fun `a name with a trailing dot is not mistaken for an ip address`() {
        assertEquals(emptySet(), linkWarningsOf("https://example.com./"))
    }

    @Test
    fun `a dotted host with an octal part is flagged as an ip address`() {
        assertEquals(setOf(LinkWarning.IP_ADDRESS), linkWarningsOf("https://0177.0.0.1/"))
    }

    @Test
    fun `a dotted host with fewer than four parts is flagged as an ip address`() {
        assertEquals(setOf(LinkWarning.IP_ADDRESS), linkWarningsOf("https://127.1/"))
    }

    @Test
    fun `a normal name with a leading digit label is never flagged as an ip address`() {
        assertEquals(emptySet(), linkWarningsOf("https://1password.com/"))
    }

    // -- EMBEDDED_DOMAIN: a trusted-looking domain planted before the real one ----------

    @Test
    fun `a trusted domain planted before the real one is flagged and named`() {
        val details = linkWarningDetailsOf("https://mercadopago.com.ar.example.net/")

        assertEquals(setOf(LinkWarning.EMBEDDED_DOMAIN), details.warnings)
        assertEquals("mercadopago.com.ar", details.embeddedDomain)
    }

    @Test
    fun `a plain subdomain of the real domain is never flagged as an embedded domain`() {
        val details = linkWarningDetailsOf("https://www.example.com/")

        assertEquals(emptySet(), details.warnings)
        assertEquals(null, details.embeddedDomain)
    }

    @Test
    fun `a label that merely looks like a domain component is never flagged`() {
        // "news" alone, with nothing before it, is not a domain -- even though .news
        // is a real gTLD, listedRegistrableDomainOf refuses to call a bare suffix with
        // no label before it a "domain" (see linkWarningDetailsOf's own KDoc).
        val details = linkWarningDetailsOf("https://news.bbc.co.uk/")

        assertEquals(emptySet(), details.warnings)
        assertEquals(null, details.embeddedDomain)
    }

    @Test
    fun `two listed domains back to back are flagged - naming the first`() {
        val details = linkWarningDetailsOf("https://example.com.example.net/")

        assertEquals(setOf(LinkWarning.EMBEDDED_DOMAIN), details.warnings)
        assertEquals("example.com", details.embeddedDomain)
    }

    @Test
    fun `a private-section suffix host has no embedded domain - there is nothing before its own suffix`() {
        val details = linkWarningDetailsOf("https://user.github.io/")

        assertEquals(emptySet(), details.warnings)
        assertEquals(null, details.embeddedDomain)
    }

    @Test
    fun `ordinary subdomains ending in a new gTLD label are not mistaken for an embedded domain`() {
        listOf(
            "https://shop.app.example.com/",
            "https://api.dev.example.com/",
            "https://www.news.example.com/",
            "https://static.cloud.example.com/",
        ).forEach { url ->
            val details = linkWarningDetailsOf(url)
            assertEquals(emptySet(), details.warnings, url)
            assertEquals(null, details.embeddedDomain, url)
        }
    }

    @Test
    fun `an embedded domain under a country code or a classic tld is still flagged`() {
        assertEquals("paypal.co.uk", linkWarningDetailsOf("https://paypal.co.uk.example.net/").embeddedDomain)
        assertEquals("banco.ar", linkWarningDetailsOf("https://banco.ar.example.net/").embeddedDomain)
        assertEquals("tienda.org", linkWarningDetailsOf("https://login.tienda.org.example.net/").embeddedDomain)
    }

    @Test
    fun `a trailing dot does not hide the embedded domain`() {
        val details = linkWarningDetailsOf("https://mercadopago.com.ar.example.net./pago")

        assertEquals(setOf(LinkWarning.EMBEDDED_DOMAIN), details.warnings)
        assertEquals("mercadopago.com.ar", details.embeddedDomain)
    }

    @Test
    fun `an ip literal is never checked for an embedded domain`() {
        val details = linkWarningDetailsOf("http://1.2.3.4/")

        assertEquals(setOf(LinkWarning.NOT_HTTPS, LinkWarning.IP_ADDRESS), details.warnings)
        assertEquals(null, details.embeddedDomain)
    }

    @Test
    fun `linkWarningsOf still returns only the warning set - EMBEDDED_DOMAIN included`() {
        assertEquals(setOf(LinkWarning.EMBEDDED_DOMAIN), linkWarningsOf("https://mercadopago.com.ar.example.net/"))
    }

    // -- LOOKALIKE_BRAND: a domain that looks like a well-known brand but is not one of --
    // -- its official domains (see BrandLookalikeTest for the matching rules themselves) --

    @Test
    fun `a folded look-alike domain is flagged and names the brand - with no host before it to check`() {
        val details = linkWarningDetailsOf("https://mercadopag0.com/pagar")

        assertEquals(setOf(LinkWarning.LOOKALIKE_BRAND), details.warnings)
        assertEquals("Mercado Pago", details.lookalikeBrand)
        assertEquals(null, details.embeddedDomain)
    }

    @Test
    fun `an official brand domain is never flagged as a look-alike of itself`() {
        val details = linkWarningDetailsOf("https://mercadopago.com.ar/pagar")

        assertEquals(emptySet(), details.warnings)
        assertEquals(null, details.lookalikeBrand)
    }

    @Test
    fun `a look-alike domain combines with other warnings - LOOKALIKE_BRAND alongside NOT_HTTPS`() {
        val details = linkWarningDetailsOf("http://mercadopag0.com/pagar")

        assertEquals(setOf(LinkWarning.NOT_HTTPS, LinkWarning.LOOKALIKE_BRAND), details.warnings)
        assertEquals("Mercado Pago", details.lookalikeBrand)
    }

    @Test
    fun `an ip literal is never checked for a look-alike brand either`() {
        val details = linkWarningDetailsOf("http://1.2.3.4/")

        assertFalse(details.warnings.contains(LinkWarning.LOOKALIKE_BRAND))
        assertEquals(null, details.lookalikeBrand)
    }

    @Test
    fun `an ordinary unrelated domain has no lookalike brand warning`() {
        val details = linkWarningDetailsOf("https://example.com/path")

        assertEquals(emptySet(), details.warnings)
        assertEquals(null, details.lookalikeBrand)
    }

    @Test
    fun `linkWarningsOf still returns only the warning set - LOOKALIKE_BRAND included`() {
        assertEquals(setOf(LinkWarning.LOOKALIKE_BRAND), linkWarningsOf("https://paypa1.com/"))
    }
}
