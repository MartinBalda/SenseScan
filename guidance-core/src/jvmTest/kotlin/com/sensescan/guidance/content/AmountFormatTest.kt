package com.sensescan.guidance.content

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * [formatAmount] presents an EMVCo payment amount (always dotted-decimal on the wire,
 * per EMV QRCPS-MPM 4.5.3) for [Locale]: zero cents ("150.00") are dropped, non-zero
 * cents keep their digits with the locale's own decimal separator, and anything that
 * does not parse as a plain decimal number is refused -- the payload is
 * attacker-controlled, and guessing at a malformed amount would announce garbage as
 * though it were a real price.
 */
class AmountFormatTest {

    private val spanish = Locale("es", "AR")

    @Test
    fun `zero cents are dropped for English`() {
        assertEquals("150", formatAmount("150.00", Locale.US))
    }

    @Test
    fun `zero cents are dropped for Spanish`() {
        assertEquals("150", formatAmount("150.00", spanish))
    }

    @Test
    fun `non-zero cents keep a dot for English`() {
        assertEquals("150.50", formatAmount("150.50", Locale.US))
    }

    @Test
    fun `non-zero cents use a comma for Spanish`() {
        assertEquals("150,50", formatAmount("150.50", spanish))
    }

    @Test
    fun `a whole number with no decimal point is unchanged`() {
        assertEquals("150", formatAmount("150", Locale.US))
    }

    @Test
    fun `zero is presented without cents`() {
        assertEquals("0", formatAmount("0.00", Locale.US))
    }

    @Test
    fun `a non-numeric amount is refused rather than guessed at`() {
        assertNull(formatAmount("not a number", Locale.US))
    }

    @Test
    fun `an empty amount is refused`() {
        assertNull(formatAmount("", Locale.US))
    }
}

/** [formatInvoiceAmount] presents an invoice total with the locale's grouping and decimal separators. */
class InvoiceAmountFormatTest {

    private val spanish = Locale("es", "AR")

    @Test
    fun `Spanish groups thousands with dots and uses a decimal comma`() {
        assertEquals("1.234.567,50", formatInvoiceAmount("1234567.5", spanish))
        assertEquals("1.234.567,25", formatInvoiceAmount("1234567.25", Locale("es")))
    }

    @Test
    fun `English groups thousands with commas and uses a decimal point`() {
        assertEquals("1,234,567.50", formatInvoiceAmount("1234567.5", Locale.US))
        assertEquals("1,234,567.25", formatInvoiceAmount("1234567.25", Locale.US))
    }

    @Test
    fun `an integer amount has no decimals`() {
        assertEquals("12.100", formatInvoiceAmount("12100", spanish))
        assertEquals("12,100", formatInvoiceAmount("12100", Locale.US))
        assertEquals("12,100", formatInvoiceAmount("12100.00", Locale.US))
        assertEquals("0", formatInvoiceAmount("0", Locale.US))
    }

    @Test
    fun `one decimal is padded to two and extra decimals are kept`() {
        assertEquals("1,50", formatInvoiceAmount("1.5", spanish))
        assertEquals("999,99", formatInvoiceAmount("999.99", spanish))
        assertEquals("36,856.375", formatInvoiceAmount("36856.375", Locale.US))
        assertEquals("36,856.37", formatInvoiceAmount("36856.370000", Locale.US))
    }

    @Test
    fun `a malformed amount is refused`() {
        assertNull(formatInvoiceAmount("12x", Locale.US))
        assertNull(formatInvoiceAmount("", Locale.US))
    }
}
