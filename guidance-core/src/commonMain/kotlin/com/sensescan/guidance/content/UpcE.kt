package com.sensescan.guidance.content

/**
 * The 12-digit UPC-A a UPC-E ([digits], 8 digits: number system, six digits, check digit) stands
 * for, by the GS1 zero-suppression rule on the last of the six digits. Null when [digits] is not
 * eight digits or the number system is not 0 or 1, the only ones a UPC-E can carry. The check
 * digit is kept as read: the UPC-E and the UPC-A share it.
 *
 * Eight digits alone cannot tell a UPC-E from an EAN-8, so callers expand only a code whose
 * barcode format said UPC-E ([ScannedContent.ProductNumber.upcE]).
 */
fun expandUpcE(digits: String): String? {
    if (digits.length != UPC_E_LENGTH || !digits.all { it in '0'..'9' }) return null
    if (digits[0] != '0' && digits[0] != '1') return null
    val system = digits[0]
    val d = digits.substring(1, 7)
    val check = digits[7]
    val body = when (d[5]) {
        '0', '1', '2' -> "${d.substring(0, 2)}${d[5]}0000${d.substring(2, 5)}"
        '3' -> "${d.substring(0, 3)}00000${d.substring(3, 5)}"
        '4' -> "${d.substring(0, 4)}00000${d[4]}"
        else -> "${d.substring(0, 5)}0000${d[5]}"
    }
    return "$system$body$check"
}

/**
 * The GTIN this product number stands for: its UPC-A when it was read as a UPC-E ([upcE]), otherwise
 * its own digits. The one form to look up and to save a name or a cached product under.
 */
fun ScannedContent.ProductNumber.gtinDigits(): String = if (upcE) expandUpcE(digits) ?: digits else digits

private const val UPC_E_LENGTH = 8
