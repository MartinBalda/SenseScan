package com.sensescan.guidance.content

/**
 * Whether [digits] is a real GTIN: 8, 12, 13 or 14 digits (EAN-8, UPC-A/EAN-12,
 * EAN-13, GTIN-14), digits only, with a GS1 mod-10 check digit that actually
 * matches. Used by [parseGs1ElementString] and [parseGs1DigitalLink] to reject a
 * corrupted or hostile GTIN before any product data is announced -- see the
 * feature's safety rule: any doubt falls back to plain text rather than a guessed
 * or wrong product identity.
 */
fun isValidGtin(digits: String): Boolean {
    if (digits.length !in VALID_GTIN_LENGTHS) return false
    if (!digits.all { it in '0'..'9' }) return false

    val checkDigit = digits.last() - '0'
    val body = digits.dropLast(1)
    // GS1 mod-10: from the rightmost digit of the body, weights alternate 3, 1, 3, 1, ...
    var sum = 0
    for ((index, char) in body.reversed().withIndex()) {
        val weight = if (index % 2 == 0) 3 else 1
        sum += (char - '0') * weight
    }
    val expected = (10 - (sum % 10)) % 10
    return expected == checkDigit
}

private val VALID_GTIN_LENGTHS = setOf(8, 12, 13, 14)
