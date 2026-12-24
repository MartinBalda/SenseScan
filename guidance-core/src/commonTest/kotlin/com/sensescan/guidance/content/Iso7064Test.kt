package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Iso7064Test {

    @Test
    fun `a valid iban passes`() {
        assertTrue(passesIso7064Mod97("DE89370400440532013000"))
    }

    @Test
    fun `an iban with one changed digit fails`() {
        assertFalse(passesIso7064Mod97("DE89370400440532013001"))
    }

    @Test
    fun `a valid creditor reference passes`() {
        assertTrue(passesIso7064Mod97("RF18539007547034"))
    }

    @Test
    fun `a creditor reference with wrong check digits fails`() {
        assertFalse(passesIso7064Mod97("RF19539007547034"))
    }

    @Test
    fun `a number longer than a long still gives the exact remainder`() {
        // 31 characters, more than 40 digits once letters become digits: far past Long.MAX_VALUE.
        assertTrue(passesIso7064Mod97("MT84MALT011000012345MTLCAST001S"))
    }
}
