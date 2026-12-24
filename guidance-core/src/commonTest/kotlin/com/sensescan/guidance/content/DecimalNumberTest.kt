package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class DecimalNumberTest {

    private fun parse(text: String): DecimalNumber = DecimalNumber.parseOrNull(text) ?: error("$text did not parse")

    @Test
    fun `a plain decimal keeps its digits and scale`() {
        val number = parse("150.00")
        assertEquals("150.00", number.toPlainString())
        assertEquals(2, number.scale)
        assertEquals(5, number.precision)
        assertEquals(1, number.signum)
    }

    @Test
    fun `signs exponents and leading zeros parse as BigDecimal does`() {
        assertEquals("1000", parse("1E+3").toPlainString())
        assertEquals("-0.015", parse("-1.5e-2").toPlainString())
        assertEquals("0.5", parse("+.5").toPlainString())
        assertEquals("5", parse("5.").toPlainString())
        assertEquals("7", parse("0007").toPlainString())
        assertEquals(0, parse("-0.00").signum)
        assertEquals("0.00", parse("-0.00").toPlainString())
    }

    @Test
    fun `non ascii decimal digits are read as their values`() {
        assertEquals("123", parse("١٢٣").toPlainString())
    }

    @Test
    fun `text that BigDecimal rejects gives null`() {
        for (text in listOf("", "-", "+", ".", "-.", "1.2.3", "1e", "1e+", "e5", "1e5x", " 1", "1 ", "abc", "1,5", "+-1", "1e9999999999", "1e2147483648", "1.5e-2147483648", "NaN")) {
            assertNull(DecimalNumber.parseOrNull(text), text)
        }
    }

    @Test
    fun `stripping trailing zeros lowers the scale and zero becomes plain zero`() {
        assertEquals("150", parse("150.00").stripTrailingZeros().toPlainString())
        assertEquals(-2, parse("1500").stripTrailingZeros().scale)
        assertEquals(0, parse("0.000").stripTrailingZeros().scale)
        assertFailsWith<ArithmeticException> { parse("100e2147483647").stripTrailingZeros() }
    }

    @Test
    fun `moving the point left changes only the scale`() {
        assertEquals("0.07", parse("7").movePointLeft(2).toPlainString())
        assertEquals("0.000000000000000001", parse("1").movePointLeft(18).toPlainString())
        assertFailsWith<ArithmeticException> { parse("1e-2147483647").movePointLeft(18) }
    }

    @Test
    fun `setting a scale rounds down or pads with zeros`() {
        assertEquals("150", parse("150.99").setScaleRoundingDown(0).toPlainString())
        assertEquals("-1", parse("-1.9").setScaleRoundingDown(0).toPlainString())
        assertEquals("0", parse("-0.9").setScaleRoundingDown(0).toPlainString())
        assertEquals("1200", parse("1.2E+3").setScaleRoundingDown(0).toPlainString())
        assertEquals("1.50", parse("1.5").setScaleRoundingDown(2).toPlainString())
        assertEquals("0.00", parse("0").setScaleRoundingDown(2).toPlainString())
    }
}
