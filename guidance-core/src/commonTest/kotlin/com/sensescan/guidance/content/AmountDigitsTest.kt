package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AmountDigitsTest {

    @Test
    fun `whole amounts drop zero cents and fractional ones keep their digits`() {
        assertEquals("150", amountDigitsOrNull("150.00"))
        assertEquals("150.50", amountDigitsOrNull("150.50"))
        assertEquals("1000", amountDigitsOrNull("1E+3"))
        assertNull(amountDigitsOrNull("12abc"))
    }

    @Test
    fun `invoice amounts are grouped with at least two decimals when fractional`() {
        assertEquals("1.234.567,50", invoiceAmountOrNull("1234567.5", '.', ','))
        assertEquals("1,234,567", invoiceAmountOrNull("1234567.000", ',', '.'))
        assertEquals("0,125", invoiceAmountOrNull("0.12500", '.', ','))
        assertNull(invoiceAmountOrNull("-5", '.', ','))
    }

    @Test
    fun `an exponent that would write out over a hundred digits is unreadable`() {
        listOf("1e999999999", "100e2147483647", "1e-999999999", "1e-2147483647", "1e100").forEach {
            assertNull(amountDigitsOrNull(it), it)
        }
        assertEquals("1" + "0".repeat(99), amountDigitsOrNull("1e99"))
        assertEquals("1500", amountDigitsOrNull("1.5e3"))
    }
}
