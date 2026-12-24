package com.sensescan.guidance.content

/**
 * The digits `formatAmount` presents for an EMVCo amount, with a dot as the decimal separator, or null when
 * [amount] does not parse as a decimal number ([DecimalNumber.parseOrNull]). Exactly zero cents are dropped
 * ("150.00" -> "150"); non-zero cents keep every digit as written ("150.50" stays "150.50").
 *
 * An exponent that would write out more than [MAX_WRITTEN_DIGITS] digits is also null, checked before any
 * expansion: a code with the amount `1e999999999` would otherwise run out of memory and close the app.
 */
internal fun amountDigitsOrNull(amount: String): String? {
    val decimal = DecimalNumber.parseOrNull(amount) ?: return null
    val exponentZeros = maxOf(-decimal.scale.toLong(), decimal.scale.toLong() - decimal.precision)
    if (exponentZeros > 0 && exponentZeros + decimal.precision > MAX_WRITTEN_DIGITS) return null
    // The stripped value only tells whether any fractional digit is non-zero; the digits shown come
    // from the unstripped value, so "150.50" is not thinned to "150.5".
    val hasFraction = decimal.stripTrailingZeros().scale > 0
    return (if (hasFraction) decimal else decimal.setScaleRoundingDown(0)).toPlainString()
}

private const val MAX_WRITTEN_DIGITS = 100

private val PLAIN_DECIMAL = Regex("""[0-9]{1,15}(\.[0-9]{1,8})?""")

/**
 * An invoice total grouped with [groupingSeparator] and split with [decimalSeparator] ("1234567.5" ->
 * "1.234.567,50" with Spanish separators), or null when [amount] is not a plain non-negative decimal. A whole
 * amount shows no decimals, a fractional one at least two and every further significant decimal.
 */
internal fun invoiceAmountOrNull(amount: String, groupingSeparator: Char, decimalSeparator: Char): String? {
    if (!PLAIN_DECIMAL.matches(amount)) return null
    val trimmed = DecimalNumber.parseOrNull(amount)?.stripTrailingZeros() ?: return null
    val decimals = if (trimmed.scale > 0) maxOf(trimmed.scale, 2) else 0
    val plain = trimmed.setScaleRoundingDown(decimals).toPlainString()
    val whole = plain.substringBefore('.')
    val grouped = whole.reversed().chunked(3).joinToString(groupingSeparator.toString()).reversed()
    return if (decimals == 0) grouped else grouped + decimalSeparator + plain.substringAfter('.')
}
