package com.sensescan.guidance.content

/**
 * The ISO 7064 mod 97-10 check shared by IBANs and ISO 11649 creditor references: move the
 * first four characters to the end, turn each letter into two digits (A = 10 ... Z = 35) and
 * require the resulting number mod 97 to be 1.
 *
 * [text] must hold only `0-9` and `A-Z` and be at least four characters long; callers check
 * the shape first. The remainder is computed digit by digit, so no big-number type is needed.
 */
internal fun passesIso7064Mod97(text: String): Boolean {
    val rearranged = text.substring(4) + text.substring(0, 4)
    var remainder = 0
    for (char in rearranged) {
        val digits = if (char in 'A'..'Z') (char - 'A' + 10).toString() else char.toString()
        for (digit in digits) remainder = (remainder * 10 + (digit - '0')) % 97
    }
    return remainder == 1
}
