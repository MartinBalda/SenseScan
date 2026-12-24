package com.sensescan.guidance.content

/**
 * A GS1 measure or amount as written in the code: [digits] with an implied decimal point
 * [decimals] places from the right, the last digit of AIs such as `3103` (net weight, three
 * decimals) or `3922` (price, two decimals). Built only by [parseGs1ElementString], which
 * guarantees [digits] are ASCII digits and [decimals] is at most their count.
 */
data class Gs1Decimal(val digits: String, val decimals: Int) {
    /** The value as a plain decimal string with a dot, keeping every written decimal: `"000750", 3` -> `"0.750"`. */
    fun toPlainString(): String {
        // Common code: no java.math here; the digits are already validated.
        // Padded, so a value built with fewer digits than decimals keeps its place (12, 5 -> 0.00012).
        val padded = digits.padStart(decimals + 1, '0')
        val whole = padded.dropLast(decimals).trimStart('0').ifEmpty { "0" }
        return if (decimals == 0) whole else whole + "." + padded.takeLast(decimals)
    }
}

/**
 * The amount payable of a GS1 code: AI `392n` (local currency, [currencyCode] null) or `393n`
 * ([currencyCode] the ISO 4217 numeric code written before the amount, such as `032` for
 * Argentine pesos). Without a code the currency is unknown and is never named.
 */
data class Gs1Price(val amount: Gs1Decimal, val currencyCode: String? = null)
