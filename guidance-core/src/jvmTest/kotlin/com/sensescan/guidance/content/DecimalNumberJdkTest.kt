package com.sensescan.guidance.content

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/** Pins the common-code [DecimalNumber] and amount helpers to the `java.math.BigDecimal` code they replace. */
class DecimalNumberJdkTest {

    // Not 1e2147483648: Java 21 accepts that one exponent, one past the largest, and Java 17 did not.
    private val edges = listOf(
        "0", "00", "0.00", "-0", "-0.00", "+0", "0E+5", "0e-5", "150.00", "150.50", "150", "1.", ".5", "-.5", "+.5e1",
        "007", "000.0100", "1E+3", "1e3", "1.2E+3", "1.5e-2", "-1.5E-2", "1e0", "1e-0", "1e+0", "1e00000000000000000005",
        "999999999999999.999999999999999999", "1000000000000000", "123456789012345678901234567890.123456789",
        "100000000000000000000000000000", "1000000000000000000", "123456789012345678", "1234567890123456789",
        "1e2147483647", "1e-2147483647", "1e-2147483648", "1.5e-2147483647", "1.5e-2147483648",
        "100e2147483647", "10e2147483647", "1e9999999999", "1e99999999999", "1e-99999999999",
        "١٥٠.٠٠", "1e٣", "１", "", "-", "+", ".", "-.", "1.2.3", "1e", "1e+", "1e-",
        "e5", "E", "1e5x", " 1", "1 ", "abc", "1,5", "+-1", "--1", "1-", "1e+-5", "NaN", "Infinity", "0x10", "1_000",
    )

    private fun randomTexts(): List<String> {
        val random = Random(20261124)
        val alphabet = "0123456789000..eE+-١x"
        return List(20000) { (0 until random.nextInt(0, 24)).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("") }
    }

    private fun jdkOrNull(text: String): BigDecimal? = try {
        BigDecimal(text)
    } catch (_: NumberFormatException) {
        null
    }

    private fun describe(block: () -> Any?): String = try {
        block().toString()
    } catch (_: ArithmeticException) {
        "ArithmeticException"
    }

    @Test
    fun `parsing accepts and rejects exactly what BigDecimal does`() {
        for (text in edges + randomTexts()) {
            val jdk = jdkOrNull(text)
            val common = DecimalNumber.parseOrNull(text)
            assertEquals(jdk == null, common == null, "acceptance of '$text'")
            if (jdk == null || common == null) continue
            assertEquals(jdk.signum(), common.signum, "signum of '$text'")
            assertEquals(jdk.scale(), common.scale, "scale of '$text'")
            assertEquals(jdk.precision(), common.precision, "precision of '$text'")
            if (jdk.scale() in -1000..1000) assertEquals(jdk.toPlainString(), common.toPlainString(), "plain '$text'")
            assertEquals(
                describe { jdk.stripTrailingZeros().let { "${it.scale()} ${it.precision()} ${it.signum()}" } },
                describe { common.stripTrailingZeros().let { "${it.scale} ${it.precision} ${it.signum}" } },
                "stripped '$text'",
            )
            assertEquals(
                describe { BigDecimal(jdk.unscaledValue(), Math.addExact(jdk.scale(), 18)).scale() },
                describe { common.movePointLeft(18).scale },
                "wei '$text'",
            )
            if (jdk.scale() in -1000..1000) {
                for (scale in listOf(0, 2, 5)) {
                    assertEquals(
                        jdk.setScale(scale, RoundingMode.DOWN).toPlainString(),
                        common.setScaleRoundingDown(scale).toPlainString(),
                        "scale $scale of '$text'",
                    )
                }
            }
        }
    }

    @Test
    fun `wei amounts of 18 decimals become the same ether text`() {
        val weis = listOf("1", "10", "1000000000000000000", "1500000000000000000", "123456789012345678901234567890", "1e18", "2.5e17", "0.1", "000000000000000000001")
        for (wei in weis) {
            val jdk = BigDecimal(wei).let { BigDecimal(it.unscaledValue(), it.scale() + 18) }.stripTrailingZeros().toPlainString()
            assertEquals(jdk, DecimalNumber.parseOrNull(wei)!!.movePointLeft(18).stripTrailingZeros().toPlainString(), wei)
        }
    }

    /** The JVM code `formatAmount` ran before, with a dot as the decimal separator. */
    private fun jdkAmount(amount: String): String? {
        val decimal = jdkOrNull(amount) ?: return null
        val hasFraction = decimal.stripTrailingZeros().scale() > 0
        return (if (hasFraction) decimal else decimal.setScale(0, RoundingMode.DOWN)).toPlainString()
    }

    /** The JVM code `formatInvoiceAmount` ran before, with Spanish separators. */
    private fun jdkInvoice(amount: String): String? {
        if (!Regex("""[0-9]{1,15}(\.[0-9]{1,8})?""").matches(amount)) return null
        val trimmed = BigDecimal(amount).stripTrailingZeros()
        val decimals = if (trimmed.scale() > 0) maxOf(trimmed.scale(), 2) else 0
        val plain = trimmed.setScale(decimals, RoundingMode.UNNECESSARY).toPlainString()
        val whole = plain.substringBefore('.')
        val grouped = whole.reversed().chunked(3).joinToString(".").reversed()
        return if (decimals == 0) grouped else "$grouped,${plain.substringAfter('.')}"
    }

    @Test
    fun `amount texts match the BigDecimal code they replace`() {
        // Past a hundred written digits amountDigitsOrNull refuses an exponent on purpose (AmountDigitsTest).
        val texts = (edges + randomTexts()).filter { text -> jdkOrNull(text)?.scale()?.let { it in -70..70 } ?: true }
        for (text in texts) {
            assertEquals(describe { jdkAmount(text) }, describe { amountDigitsOrNull(text) }, "amount '$text'")
        }
        val invoices = listOf(
            "0", "0.0", "0.5", "1", "10", "100", "1000", "1200", "1234567.5", "999999999999999.99999999",
            "000000000000123.10000000", "5.00000001", "12.30",
        )
        for (text in invoices + texts) {
            assertEquals(jdkInvoice(text), invoiceAmountOrNull(text, '.', ','), "invoice '$text'")
        }
    }
}
