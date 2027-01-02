package com.sensescan.guidance.content

import com.sensescan.guidance.wording.SenseScanWording
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * [registrableDomainOf] against the real bundled Public Suffix List (see the resource
 * at `guidance-core/src/main/resources/com/sensescan/guidance/content/public_suffix_list.dat`,
 * version `2026-09-24_13-26-36_UTC`) -- exercising the PSL project's own well-known
 * cases (a normal rule, a multi-label ccTLD rule, a private-section rule, a
 * wildcard-plus-exception TLD, an unlisted TLD's implicit default, mixed case, and a
 * Unicode/punycode TLD both in and out of punycode form) rather than a hand-built
 * fixture list, so a change to the vendored file itself is what this test would
 * actually catch.
 *
 * [registrableDomainOfWithoutResource] exercises the "resource missing" fallback
 * through the injectable loader ([loadRules] taking an explicit stream supplier), the
 * only way to simulate a missing or unreadable resource without touching the real one.
 */
class PublicSuffixListTest {

    @Test
    fun `a bare TLD has no registrable domain`() {
        assertNull(registrableDomainOf("com"))
    }

    @Test
    fun `a normal two-label rule strips subdomains down to the registrable domain`() {
        assertEquals("example.com", registrableDomainOf("example.com"))
        assertEquals("example.com", registrableDomainOf("www.example.com"))
    }

    @Test
    fun `a multi-label ccTLD rule is matched as a whole`() {
        assertEquals("example.com.ar", registrableDomainOf("a.b.example.com.ar"))
    }

    @Test
    fun `a private-section rule like github io is a public suffix, just like an ICANN one`() {
        assertEquals("user.github.io", registrableDomainOf("user.github.io"))
        assertNull(registrableDomainOf("github.io"))
    }

    @Test
    fun `a wildcard TLD with no exception treats one extra label as the whole suffix`() {
        assertNull(registrableDomainOf("test.ck"))
        assertEquals("b.test.ck", registrableDomainOf("b.test.ck"))
    }

    @Test
    fun `an exception rule carves its own label out of the wildcard suffix it overrides`() {
        // *.ck would otherwise make "www.ck" itself a public suffix (no registrable
        // domain); !www.ck demotes the suffix to just "ck", so "www.ck" becomes a
        // registrable domain in its own right.
        assertEquals("www.ck", registrableDomainOf("www.ck"))
    }

    @Test
    fun `an unlisted TLD falls back to the implicit default rule`() {
        assertEquals("example.invalidtld", registrableDomainOf("example.invalidtld"))
        assertNull(registrableDomainOf("invalidtld"))
    }

    @Test
    fun `matching is case-insensitive`() {
        assertEquals("example.com", registrableDomainOf("WWW.Example.COM"))
    }

    @Test
    fun `a unicode public suffix rule is matched through its ascii form, but the unicode host is returned verbatim`() {
        assertEquals("example.公司.cn", registrableDomainOf("example.公司.cn"))
        assertNull(registrableDomainOf("公司.cn"))
    }

    @Test
    fun `the same rule matches an already-punycode host, returned verbatim, never decoded`() {
        assertEquals("example.xn--55qx5d.cn", registrableDomainOf("example.xn--55qx5d.cn"))
        assertNull(registrableDomainOf("xn--55qx5d.cn"))
    }

    @Test
    fun `an ipv4 literal has no registrable domain`() {
        assertNull(registrableDomainOf("192.168.1.1"))
    }

    @Test
    fun `a bracketed ipv6 literal has no registrable domain`() {
        assertNull(registrableDomainOf("[::1]"))
    }

    @Test
    fun `empty or blank input has no registrable domain`() {
        assertNull(registrableDomainOf(""))
        assertNull(registrableDomainOf("   "))
    }

    @Test
    fun `a host with an empty label has no registrable domain`() {
        assertNull(registrableDomainOf("a..com"))
    }

    // -- Missing or unreadable resource: never guess, never crash -----------------------

    @Test
    fun `without the list, nothing has a registrable domain, not even a plain two-label host`() {
        val rules = loadRules { null }

        assertNull(registrableDomainOf("example.com", rules))
        assertNull(registrableDomainOf("a.b.example.com.ar", rules))
        assertNull(registrableDomainOf("user.github.io", rules))
    }

    @Test
    fun `a resource stream that throws while being read is treated the same as a missing one`() {
        val rules = loadRules {
            object : java.io.InputStream() {
                override fun read(): Int = throw java.io.IOException("boom")
            }
        }

        assertNull(registrableDomainOf("example.com", rules))
    }

    // -- Observational only: no assertion on timing, see the feature's verification step 3 --

    @Test
    fun `loading the real vendored list once is fast enough not to matter`() {
        val start = System.nanoTime()
        val rules = loadRules { PublicSuffixListTest::class.java.getResourceAsStream("public_suffix_list.dat") }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000.0

        println(
            "PublicSuffixList: first parse of the real list took ${elapsedMs}ms " +
                "(${rules.exact.size} exact, ${rules.wildcardSuffixes.size} wildcard, ${rules.exceptions.size} exception rules)",
        )
        assertEquals(true, rules.loaded)
    }

    /** R8 renames our classes into other packages, in SenseScan and in apps that embed it. */
    @Test
    fun `the vendored list opens from a class of any package`() {
        assertNotNull(SenseScanWording::class.java.getResourceAsStream(PSL_RESOURCE)).close()
    }

    /** Java 21 refuses a very long name with a plain RuntimeException, not the documented one. */
    @Test
    fun `a name too long to convert is no name, not a crash`() {
        assertNull(idnToAsciiOrNull("\u00f1".repeat(7_100)))
    }
}
