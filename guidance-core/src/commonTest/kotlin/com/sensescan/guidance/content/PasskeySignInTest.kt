package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The QR a computer shows to sign in with a passkey from a phone (FIDO hybrid, `FIDO:/` and digits)
 * is recognized and holds nothing: its digits are a one-time key exchange. Sample digits only.
 */
class PasskeySignInTest {

    private val code = "FIDO:/0123456789012345678901234567890123456789"

    @Test
    fun `a FIDO sign-in code is a passkey sign-in in any case and with spaces around it`() {
        assertEquals(ScannedContent.PasskeySignIn, parsePasskeySignIn(code))
        assertEquals(ScannedContent.PasskeySignIn, parsePasskeySignIn("fido:/0123456789"))
        assertEquals(ScannedContent.PasskeySignIn, parsePasskeySignIn("  $code\n"))
    }

    @Test
    fun `text that only starts like one is not a passkey sign-in`() {
        assertNull(parsePasskeySignIn("FIDO:/"))
        assertNull(parsePasskeySignIn("FIDO:/12ab34"))
        assertNull(parsePasskeySignIn("FIDO: alliance"))
        assertNull(parsePasskeySignIn("https://fidoalliance.org"))
        assertNull(parsePasskeySignIn("0123456789"))
    }

    @Test
    fun `untyped text with a FIDO sign-in code never becomes plain text`() {
        assertEquals(ScannedContent.PasskeySignIn, contentFromUntypedText(code, 2026))
    }

    @Test
    fun `the address handed to the system is the scanned one with its prefix in capitals`() {
        assertEquals(code, passkeySignInAddressOf(code))
        assertEquals("FIDO:/0123456789", passkeySignInAddressOf("  Fido:/0123456789\n"))
    }

    @Test
    fun `text that is not a passkey sign-in has no address to hand over`() {
        assertNull(passkeySignInAddressOf("FIDO:/"))
        assertNull(passkeySignInAddressOf("FIDO:/12ab34"))
        assertNull(passkeySignInAddressOf("FIDO:/123?x=https://example.com"))
        assertNull(passkeySignInAddressOf("https://example.com"))
    }
}
