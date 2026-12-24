package com.sensescan.guidance.result.lookup

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [positivePlainDecimal] writes a GS1 net content as Android's earlier `BigDecimal` reading did:
 * `stripTrailingZeros().toPlainString()` for a value above zero, nothing otherwise.
 */
class PlainDecimalJvmTest {

    @Test
    fun `the common reading agrees with BigDecimal`() {
        listOf(
            "200.0000000", "200", "1.5000000", "1.0", "1", "0.0", "0", "3.0", "260.0", "12.0", "1500", "0.25",
            ".5", "5.", "0.005", "000123.4500", "+7", "-3.0", "-0", "1E3", "2.5E-1", "1.2e+2", "120e-3",
            "100E-2", "1000000", "0.0000001", "", ".", "abc", "1,5", "1.2.3", "e5", "1e", "0x10",
        ).forEach { text ->
            assertEquals(viaBigDecimal(text), positivePlainDecimal(text), text)
        }
    }

    private fun viaBigDecimal(text: String): String? {
        val amount = try {
            BigDecimal(text)
        } catch (_: NumberFormatException) {
            return null
        }
        return if (amount.signum() <= 0) null else amount.stripTrailingZeros().toPlainString()
    }
}
