package com.sensescan.guidance.content

/**
 * A decimal number held the way the JDK's `BigDecimal` holds it: an unscaled integer and a [scale], so the
 * value is `unscaled × 10^-scale` and `"150.00"` keeps its two decimals. Only the operations SenseScan's
 * amount parsers need are here, each with the JDK's result for the same input, so amounts read and shown
 * the same on every platform.
 */
internal class DecimalNumber private constructor(
    private val negative: Boolean,
    /** The unscaled value's decimal digits without leading zeros, `"0"` for zero. */
    private val digits: String,
    val scale: Int,
) {
    /** -1, 0 or 1, as `BigDecimal.signum()`. */
    val signum: Int get() = if (isZero) {
        0
    } else if (negative) {
        -1
    } else {
        1
    }

    /** The number of digits in the unscaled value, 1 for zero, as `BigDecimal.precision()`. */
    val precision: Int get() = digits.length

    private val isZero: Boolean get() = digits == "0"

    /**
     * The same value with no trailing zeros in the unscaled value, as `BigDecimal.stripTrailingZeros()`:
     * zero becomes plain zero with scale 0. Throws [ArithmeticException] when the scale would fall below
     * [Int.MIN_VALUE], as the JDK does.
     */
    fun stripTrailingZeros(): DecimalNumber {
        if (isZero) return ZERO
        val kept = digits.trimEnd('0')
        return DecimalNumber(negative, kept, checkedScale(scale.toLong() - (digits.length - kept.length)))
    }

    /**
     * The value divided by `10^places`: the same unscaled digits with [places] added to the scale, as
     * `BigDecimal(unscaledValue(), Math.addExact(scale(), places))`. A negative result scale is kept rather
     * than written out, so `1e999999999` stays small; its plain text is the same. Throws
     * [ArithmeticException] when the scale leaves the `Int` range.
     */
    fun movePointLeft(places: Int): DecimalNumber = DecimalNumber(negative, digits, checkedScale(scale.toLong() + places))

    /**
     * The value with [newScale], dropping extra decimals toward zero or padding with zeros, as
     * `BigDecimal.setScale(newScale, RoundingMode.DOWN)`. With no decimal dropped this is also
     * `RoundingMode.UNNECESSARY`.
     */
    fun setScaleRoundingDown(newScale: Int): DecimalNumber {
        val change = newScale.toLong() - scale
        return when {
            change == 0L -> this

            change > 0 -> if (isZero) DecimalNumber(false, "0", newScale) else DecimalNumber(negative, digits + zeros(change), newScale)

            else -> {
                val kept = digits.dropLast(minOf(-change, digits.length.toLong()).toInt()).trimStart('0').ifEmpty { "0" }
                DecimalNumber(negative && kept != "0", kept, newScale)
            }
        }
    }

    /** The value with no exponent, as `BigDecimal.toPlainString()`: `"1E+3"` is `"1000"`, `"1.5E-2"` is `"0.015"`. */
    fun toPlainString(): String {
        val sign = if (negative && !isZero) "-" else ""
        return when {
            scale == 0 -> sign + digits

            scale < 0 -> if (isZero) "0" else sign + digits + zeros(-scale.toLong())

            else -> {
                val point = digits.length - scale
                if (point > 0) sign + digits.substring(0, point) + "." + digits.substring(point) else sign + "0." + zeros(-point.toLong()) + digits
            }
        }
    }

    companion object {
        private val ZERO = DecimalNumber(false, "0", 0)

        /**
         * [text] as the JDK's `BigDecimal(String)` reads it, or null where that constructor throws: an
         * optional sign, digits with at most one point and at least one digit, and an optional `e`/`E`
         * exponent that fits an `Int`. Any Unicode decimal digit counts, as in the JDK (`"١٢"` is 12). No
         * whitespace, grouping or `NaN`.
         */
        fun parseOrNull(text: String): DecimalNumber? {
            if (text.isEmpty()) return null
            var index = 0
            val negative = text[0] == '-'
            if (negative || text[0] == '+') index++
            val unscaled = StringBuilder()
            var fractionDigits = 0L
            var seenPoint = false
            var exponent = 0L
            while (index < text.length) {
                val char = text[index]
                val digit = char.digitToIntOrNull()
                when {
                    digit != null -> {
                        unscaled.append('0' + digit)
                        if (seenPoint) fractionDigits++
                    }

                    char == '.' -> if (seenPoint) return null else seenPoint = true

                    char == 'e' || char == 'E' -> {
                        exponent = exponentOrNull(text, index + 1) ?: return null
                        break
                    }

                    else -> return null
                }
                index++
            }
            if (unscaled.isEmpty()) return null
            val scale = fractionDigits - exponent
            if (scale !in Int.MIN_VALUE..Int.MAX_VALUE) return null
            val digits = unscaled.trimStart('0').toString().ifEmpty { "0" }
            return DecimalNumber(negative && digits != "0", digits, scale.toInt())
        }

        /** The exponent written from [start] on: a sign, then digits only, within the `Int` range. */
        private fun exponentOrNull(text: String, start: Int): Long? {
            var index = start
            if (index < text.length && (text[index] == '-' || text[index] == '+')) index++
            if (index >= text.length) return null
            var value = 0L
            for (position in index until text.length) {
                val digit = text[position].digitToIntOrNull() ?: return null
                // Capped past the Int range so a long run of digits cannot overflow the Long.
                value = minOf(value * 10 + digit, 1L shl 40)
            }
            val signed = if (text[start] == '-') -value else value
            return signed.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }
        }

        private fun checkedScale(scale: Long): Int {
            if (scale !in Int.MIN_VALUE..Int.MAX_VALUE) throw ArithmeticException(if (scale > 0) "Underflow" else "Overflow")
            return scale.toInt()
        }

        private fun zeros(count: Long): String {
            if (count > Int.MAX_VALUE) throw ArithmeticException("Overflow")
            return "0".repeat(count.toInt())
        }
    }
}
