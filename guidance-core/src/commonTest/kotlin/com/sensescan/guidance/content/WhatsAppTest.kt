package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * [whatsAppDigitsOf] extracts the digits `wa.me` needs from a scanned phone number --
 * digits only, a leading country code kept as-is (never guessed at or added), null
 * when there are too few digits to plausibly be a phone number at all.
 */
class WhatsAppTest {

    @Test
    fun `formatting is stripped - digits are kept in order`() {
        assertEquals("5491122334455", whatsAppDigitsOf("+54 9 11 2233-4455"))
    }

    @Test
    fun `a leading country code is kept - not stripped`() {
        assertEquals("15551234567", whatsAppDigitsOf("+1 (555) 123-4567"))
    }

    @Test
    fun `fewer than six digits is null`() {
        assertNull(whatsAppDigitsOf("12345"))
    }

    @Test
    fun `exactly six digits is kept`() {
        assertEquals("123456", whatsAppDigitsOf("123456"))
    }

    @Test
    fun `no digits at all is null`() {
        assertNull(whatsAppDigitsOf("no digits here"))
    }
}
