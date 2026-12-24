package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Two-step verification setup codes (`otpauth://`) are read by service and account; the secret
 * key is never part of the model and is read only by [twoFactorSecretOf], at an explicit tap.
 * Google Authenticator exports (`otpauth-migration://`) are recognized and hold nothing.
 * Every secret here is a well-known sample, never a real account's.
 */
class TwoFactorSetupTest {

    private val google = "otpauth://totp/Google:martin%40example.com?secret=JBSWY3DPEHPK3PXP&issuer=Google"

    @Test
    fun `a TOTP code is read with its service and account - and knows it has a secret`() {
        assertEquals(
            ScannedContent.TwoFactorSetup(issuer = "Google", account = "martin@example.com", hasSecret = true),
            parseTwoFactorSetup(google),
        )
    }

    @Test
    fun `the issuer parameter wins over the label prefix`() {
        val content = parseTwoFactorSetup("otpauth://totp/Old%20Name:ana?secret=JBSWY3DPEHPK3PXP&issuer=New%20Name")

        assertEquals("New Name", content?.issuer)
        assertEquals("ana", content?.account)
    }

    @Test
    fun `the label prefix names the service when there is no issuer parameter`() {
        val content = parseTwoFactorSetup("otpauth://totp/GitHub:octocat?secret=JBSWY3DPEHPK3PXP")

        assertEquals("GitHub", content?.issuer)
        assertEquals("octocat", content?.account)
    }

    @Test
    fun `an empty issuer parameter leaves the label prefix as the service`() {
        assertEquals("GitHub", parseTwoFactorSetup("otpauth://totp/GitHub:octocat?secret=JBSWY3DPEHPK3PXP&issuer=")?.issuer)
        assertEquals("GitHub", parseTwoFactorSetup("otpauth://totp/GitHub:octocat?secret=JBSWY3DPEHPK3PXP&issuer=%20")?.issuer)
    }

    @Test
    fun `a label with no service has only the account`() {
        assertEquals(
            ScannedContent.TwoFactorSetup(issuer = null, account = "ana@example.com", hasSecret = true),
            parseTwoFactorSetup("otpauth://totp/ana%40example.com?secret=JBSWY3DPEHPK3PXP"),
        )
    }

    @Test
    fun `HOTP codes - and any case of scheme and type - are recognized`() {
        assertEquals("Bank", parseTwoFactorSetup("otpauth://hotp/Bank:ana?secret=JBSWY3DPEHPK3PXP&counter=0")?.issuer)
        assertEquals("Bank", parseTwoFactorSetup("OTPAUTH://TOTP/Bank:ana?secret=JBSWY3DPEHPK3PXP")?.issuer)
    }

    @Test
    fun `a code without a secret has no secret to show`() {
        val content = parseTwoFactorSetup("otpauth://totp/Bank:ana?issuer=Bank")

        assertFalse(content!!.hasSecret)
        assertNull(twoFactorSecretOf("otpauth://totp/Bank:ana?issuer=Bank"))
        assertNull(twoFactorSecretOf("otpauth://totp/Bank:ana?secret=&issuer=Bank"))
    }

    @Test
    fun `an empty label still reads as a code with neither service nor account`() {
        assertEquals(
            ScannedContent.TwoFactorSetup(issuer = null, account = null, hasSecret = true),
            parseTwoFactorSetup("otpauth://totp/?secret=JBSWY3DPEHPK3PXP"),
        )
    }

    @Test
    fun `anything else is not a two-step verification code`() {
        listOf(
            "https://example.com/?secret=JBSWY3DPEHPK3PXP",
            "otpauth://other/Bank:ana?secret=JBSWY3DPEHPK3PXP",
            "otpauth:totp/Bank:ana?secret=JBSWY3DPEHPK3PXP",
            "otpauth-migration://offline?data=CjEKCkhlbGxvIQ%3D%3D",
            "hello",
        ).forEach { assertNull(parseTwoFactorSetup(it), it) }
    }

    @Test
    fun `a malformed otpauth text is still a two-step code that names nothing and shows no secret`() {
        listOf(
            "otpauth://totp?secret=JBSWY3DPEHPK3PXP",
            "otpauth://steam/Bank:ana?secret=JBSWY3DPEHPK3PXP",
            "OTPAUTH:totp/Bank:ana?secret=JBSWY3DPEHPK3PXP",
        ).forEach { raw ->
            assertEquals(ScannedContent.TwoFactorSetup(issuer = null, account = null, hasSecret = false), parseTwoFactorContent(raw), raw)
            assertNull(twoFactorSecretOf(raw), raw)
        }
    }

    @Test
    fun `the secret is read only by twoFactorSecretOf`() {
        assertEquals("JBSWY3DPEHPK3PXP", twoFactorSecretOf(google))
        assertNull(twoFactorSecretOf("https://example.com/?secret=JBSWY3DPEHPK3PXP"))
    }

    @Test
    fun `the model never carries the secret - and its text form is redacted`() {
        val content = parseTwoFactorSetup(google)!!

        assertFalse(content.toString().contains("JBSWY3DPEHPK3PXP"))
        assertFalse(content.toString().contains("martin"))
    }

    @Test
    fun `a Google Authenticator export is recognized - in any case`() {
        assertEquals(ScannedContent.TwoFactorExport, parseTwoFactorExport("otpauth-migration://offline?data=CjEKCkhlbGxvIQ%3D%3D"))
        assertEquals(ScannedContent.TwoFactorExport, parseTwoFactorExport("OTPAUTH-MIGRATION://offline?data=x"))
        assertNull(parseTwoFactorExport(google))
        assertTrue(parseTwoFactorExport("hello") == null)
    }
}
