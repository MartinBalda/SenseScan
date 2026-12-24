package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals

/** [looksLikeEmvPayment] tells an EMV-shaped payload that did not parse from ordinary text. */
class UnreadablePaymentTest {

    @Test
    fun `an EMV-shaped payload is a payment code even when it does not parse`() {
        assertEquals(true, looksLikeEmvPayment("000201010211520400005303032540510.005802AR6304ABCD"))
        assertEquals(true, looksLikeEmvPayment("  000201"))
        assertEquals(false, looksLikeEmvPayment("0002"))
        assertEquals(false, looksLikeEmvPayment("hello 000201"))
        assertEquals(false, looksLikeEmvPayment("7790895000997"))
    }
}
