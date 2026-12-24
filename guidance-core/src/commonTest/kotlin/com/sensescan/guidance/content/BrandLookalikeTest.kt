package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [lookalikeBrandOf] and its two building blocks, [foldConfusables] and
 * [isWithinOneEdit], against the bundled [BRANDS] table -- the feature document's
 * "Brand data" table, transcribed verbatim into [BrandLookalike.kt]. Every
 * positive example here comes from the feature document's acceptance criteria; every
 * negative example is either an official domain (iterated straight from [BRANDS], so
 * this test cannot silently drift from the table) or one of the document's named
 * false-positive cases.
 */
class BrandLookalikeTest {

    // -- foldConfusables ---------------------------------------------------------------

    @Test
    fun `each documented confusable substitution folds on its own`() {
        assertEquals("o", foldConfusables("0"))
        assertEquals("l", foldConfusables("1"))
        assertEquals("e", foldConfusables("3"))
        assertEquals("a", foldConfusables("4"))
        assertEquals("s", foldConfusables("5"))
        assertEquals("t", foldConfusables("7"))
        assertEquals("m", foldConfusables("rn"))
        assertEquals("w", foldConfusables("vv"))
        assertEquals("d", foldConfusables("cl"))
    }

    @Test
    fun `folding lowercases and preserves hyphens`() {
        assertEquals("mercadopago-pagos", foldConfusables("MercadoPago-Pagos"))
    }

    @Test
    fun `mercadopag0 folds to mercadopago`() {
        assertEquals("mercadopago", foldConfusables("mercadopag0"))
    }

    @Test
    fun `rnicrosoft folds to microsoft`() {
        assertEquals("microsoft", foldConfusables("rnicrosoft"))
    }

    @Test
    fun `g00gle folds to google`() {
        assertEquals("google", foldConfusables("g00gle"))
    }

    // -- isWithinOneEdit -----------------------------------------------------------------

    @Test
    fun `identical strings are within one edit`() {
        assertTrue(isWithinOneEdit("mercadopago", "mercadopago"))
    }

    @Test
    fun `a single insertion is within one edit`() {
        assertTrue(isWithinOneEdit("mercadopago", "mercadopaago"))
    }

    @Test
    fun `a single deletion is within one edit`() {
        assertTrue(isWithinOneEdit("mercadopago", "mercadpago"))
    }

    @Test
    fun `a single substitution is within one edit`() {
        assertTrue(isWithinOneEdit("santander", "santandex"))
    }

    @Test
    fun `two edits are not within one edit`() {
        assertFalse(isWithinOneEdit("mercadopago", "mercadopaagoo"))
        assertFalse(isWithinOneEdit("santander", "sentendex"))
    }

    @Test
    fun `lengths differing by more than one are never within one edit`() {
        assertFalse(isWithinOneEdit("google", "googleplex"))
    }

    // -- lookalikeBrandOf: acceptance criteria's positive examples ----------------------

    @Test
    fun `mercadopag0 com is flagged as Mercado Pago via rule a - folded exact match`() {
        assertEquals("Mercado Pago", lookalikeBrandOf("mercadopag0.com")?.displayName)
    }

    @Test
    fun `mercadopaago com is flagged as Mercado Pago via rule b - edit distance one`() {
        assertEquals("Mercado Pago", lookalikeBrandOf("mercadopaago.com")?.displayName)
    }

    @Test
    fun `mercadopago-pagos com is flagged as Mercado Pago via rule c - hyphen part`() {
        assertEquals("Mercado Pago", lookalikeBrandOf("mercadopago-pagos.com")?.displayName)
    }

    @Test
    fun `paypa1 com is flagged as PayPal`() {
        assertEquals("PayPal", lookalikeBrandOf("paypa1.com")?.displayName)
    }

    @Test
    fun `rnicrosoft com is flagged as Microsoft`() {
        assertEquals("Microsoft", lookalikeBrandOf("rnicrosoft.com")?.displayName)
    }

    @Test
    fun `g00gle com is flagged as Google`() {
        assertEquals("Google", lookalikeBrandOf("g00gle.com")?.displayName)
    }

    @Test
    fun `whatsapp-soporte com is flagged as WhatsApp via rule c`() {
        assertEquals("WhatsApp", lookalikeBrandOf("whatsapp-soporte.com")?.displayName)
    }

    @Test
    fun `santandeer com ar is flagged as Santander via rule b`() {
        assertEquals("Santander", lookalikeBrandOf("santandeer.com.ar")?.displayName)
    }

    @Test
    fun `bancogalicia-seguridad com is flagged as Banco Galicia via rule c - token first`() {
        assertEquals("Banco Galicia", lookalikeBrandOf("bancogalicia-seguridad.com")?.displayName)
    }

    @Test
    fun `seguridad-bancogalicia com is flagged as Banco Galicia via rule c - token last`() {
        assertEquals("Banco Galicia", lookalikeBrandOf("seguridad-bancogalicia.com")?.displayName)
    }

    // -- lookalikeBrandOf: every official domain in the table is never flagged ----------

    @Test
    fun `every official domain of every brand in the table is never flagged`() {
        BRANDS.forEach { brand ->
            brand.officialDomains.forEach { domain ->
                assertNull(lookalikeBrandOf(domain), "official domain $domain of ${brand.displayName} must never be flagged")
            }
        }
    }

    // -- lookalikeBrandOf: generic-word false positives must not fire -------------------

    @Test
    fun `macroeconomia org is not flagged - macro is exact-only and too generic for rules b and c`() {
        assertNull(lookalikeBrandOf("macroeconomia.org"))
    }

    @Test
    fun `macrostore com is not flagged`() {
        assertNull(lookalikeBrandOf("macrostore.com"))
    }

    @Test
    fun `galiciaturismo es is not flagged - galicia is exact-only`() {
        assertNull(lookalikeBrandOf("galiciaturismo.es"))
    }

    @Test
    fun `applebees com is not flagged - apple is exact-only`() {
        assertNull(lookalikeBrandOf("applebees.com"))
    }

    @Test
    fun `pineapple com is not flagged`() {
        assertNull(lookalikeBrandOf("pineapple.com"))
    }

    @Test
    fun `a provincia gob ar style government domain is not flagged - bancoprovincia is too different`() {
        assertNull(lookalikeBrandOf("provinciasanluis.gob.ar"))
    }

    @Test
    fun `nacion com is not flagged - the bna and nacion tokens are too different or too generic`() {
        assertNull(lookalikeBrandOf("nacion.com"))
    }

    @Test
    fun `googleplex example is not flagged - google is a prefix with no hyphen and too far by edit distance`() {
        assertNull(lookalikeBrandOf("googleplex.example"))
    }

    @Test
    fun `look-alikes of the seven social networks are flagged by name`() {
        assertEquals("Telegram", lookalikeBrandOf("te1egram.com")?.displayName)
        assertEquals("Instagram", lookalikeBrandOf("instagrarn.com")?.displayName)
        assertEquals("Instagram", lookalikeBrandOf("instagram-soporte.com")?.displayName)
        assertEquals("Facebook", lookalikeBrandOf("faceb00k.com")?.displayName)
        assertEquals("TikTok", lookalikeBrandOf("tiktok-login.com")?.displayName)
        assertEquals("X", lookalikeBrandOf("tvvitter.com")?.displayName)
        assertEquals("LinkedIn", lookalikeBrandOf("linkedln.com")?.displayName)
        assertEquals("YouTube", lookalikeBrandOf("youtube-premium.com")?.displayName)
    }

    @Test
    fun `telegrama and twister are not flagged - telegram and twitter are exact-only`() {
        assertNull(lookalikeBrandOf("telegrama.com.ar"))
        assertNull(lookalikeBrandOf("twister.com"))
    }

    @Test
    fun `ordinary unrelated domains are not flagged`() {
        assertNull(lookalikeBrandOf("example.com"))
        assertNull(lookalikeBrandOf("wikipedia.org"))
    }

    // -- lookalikeBrandOf: domains official for one brand are exempt everywhere ---------

    @Test
    fun `wa me is exempt - official for WhatsApp`() {
        assertNull(lookalikeBrandOf("wa.me"))
    }

    @Test
    fun `galicia ar is exempt - official for Banco Galicia`() {
        assertNull(lookalikeBrandOf("galicia.ar"))
    }

    @Test
    fun `an official domain in mixed case is still exempt - never flagged as imitating itself`() {
        assertNull(lookalikeBrandOf("MercadoPago.com.ar"))
        assertNull(lookalikeBrandOf("WA.ME"))
    }

    @Test
    fun `a d written as c and the digit 1 still folds - whatever order the passes run in`() {
        assertEquals("mercadopago", foldConfusables("mercac1opago"))
        assertEquals("Mercado Pago", lookalikeBrandOf("mercac1opago.example")?.displayName)
    }

    @Test
    fun `a subdomain of a look-alike domain still names the brand`() {
        assertEquals("Mercado Pago", linkWarningDetailsOf("https://www.mercadopag0.example/").lookalikeBrand)
    }

    @Test
    fun `an embedded domain and a look-alike brand are both reported together`() {
        val details = linkWarningDetailsOf("https://mercadopago.com.ar.mercadopag0.example/")

        assertEquals(setOf(LinkWarning.EMBEDDED_DOMAIN, LinkWarning.LOOKALIKE_BRAND), details.warnings)
        assertEquals("mercadopago.com.ar", details.embeddedDomain)
        assertEquals("Mercado Pago", details.lookalikeBrand)
    }
}
