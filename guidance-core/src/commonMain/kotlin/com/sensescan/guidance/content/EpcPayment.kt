package com.sensescan.guidance.content

private val EPC_AMOUNT = Regex("""EUR([0-9]{1,9}(\.[0-9]{1,2})?)""")
private val BIC = Regex("""[A-Z0-9]{8}([A-Z0-9]{3})?""")
private val PURPOSE = Regex("""[A-Z]{1,4}""")
private val LINE_BREAK = Regex("""\r?\n""")
private const val MAX_NAME = 70
private const val MAX_STRUCTURED_REFERENCE = 35
private const val MAX_UNSTRUCTURED_REMITTANCE = 140
private const val MAX_LINES = 12
private const val MIN_LINES = 7

/**
 * Reads the EPC "Quick Response Code" for a SEPA credit transfer (EPC069-12) into a
 * [ScannedContent.EpcPayment], or null on any doubt -- the value then stays plain text.
 *
 * Lines, in order (a trailing blank line is ignored): 1 service tag `BCD`; 2 version `001` or
 * `002`; 3 character set `1` to `8`; 4 identification `SCT`; 5 BIC (8 or 11 characters; required
 * in version 001, optional in 002); 6 beneficiary name (1 to 70 characters); 7 beneficiary IBAN
 * (spaces allowed, mod 97 check enforced); 8 amount `EUR` followed by 0.01 to 999999999.99 with
 * a dot (optional); 9 purpose code (optional); 10 structured remittance reference (up to 35
 * characters) and 11 unstructured remittance text (up to 140), of which at most one is filled;
 * 12 beneficiary-to-originator information (ignored). At least lines 1 to 7 and at most 12.
 *
 * SenseScan only reads and announces the request; it never pays. The code carries no proof of
 * who printed it, so the beneficiary is announced for the user to compare.
 */
fun parseEpcPayment(raw: String): ScannedContent.EpcPayment? {
    if (!raw.startsWith("BCD")) return null
    val lines = raw.split(LINE_BREAK).toMutableList()
    while (lines.size > MIN_LINES && lines.last().isEmpty()) lines.removeAt(lines.size - 1)
    if (lines.size !in MIN_LINES..MAX_LINES) return null

    val version = lines[1]
    if (lines[0] != "BCD" || (version != "001" && version != "002")) return null
    if (lines[2].length != 1 || lines[2][0] !in '1'..'8') return null
    if (lines[3] != "SCT") return null

    val bic = lines[4]
    if (bic.isEmpty()) {
        if (version == "001") return null
    } else if (!BIC.matches(bic)) {
        return null
    }

    val charset = lines[2][0] - '0'
    val name = epcTextOf(lines[5], charset) ?: return null
    if (name.isBlank() || name.length > MAX_NAME || name.any { it.isISOControl() }) return null

    val iban = lines[6].replace(" ", "")
    if (!isValidIban(iban)) return null

    val amountLine = lines.getOrElse(7) { "" }
    val amount = if (amountLine.isEmpty()) {
        null
    } else {
        val value = EPC_AMOUNT.matchEntire(amountLine)?.groupValues?.get(1) ?: return null
        if ((DecimalNumber.parseOrNull(value)?.signum ?: 0) <= 0) return null
        value
    }

    val purpose = lines.getOrElse(8) { "" }
    if (purpose.isNotEmpty() && !PURPOSE.matches(purpose)) return null

    val structured = epcTextOf(lines.getOrElse(9) { "" }, charset) ?: return null
    val unstructured = epcTextOf(lines.getOrElse(10) { "" }, charset) ?: return null
    // Line 12 is never shown, but a control character there is still a sign of a hostile payload.
    if (lines.getOrElse(11) { "" }.any { it.isISOControl() }) return null
    if (structured.isNotEmpty() && unstructured.isNotEmpty()) return null
    if (structured.length > MAX_STRUCTURED_REFERENCE || unstructured.length > MAX_UNSTRUCTURED_REMITTANCE) return null
    val remittance = (structured.ifEmpty { unstructured }).takeIf { it.isNotBlank() && it.none(Char::isISOControl) }
    if ((structured + unstructured).any { it.isISOControl() }) return null

    return ScannedContent.EpcPayment(
        beneficiary = name,
        iban = iban,
        amount = amount,
        currency = "EUR",
        remittance = remittance,
    )
}

/**
 * The text of one EPC line by the declared character set (line 3): 1 UTF-8, 2 ISO-8859-1,
 * 3 ISO-8859-2, 4 ISO-8859-4, 5 ISO-8859-5, 6 ISO-8859-7, 7 ISO-8859-10, 8 ISO-8859-15
 * (EPC069-12), or null when it cannot be trusted.
 *
 * The scanner hands over a String it has already decoded, so this is not a second decode of
 * the same bytes: ZXing and ML Kit decode a byte-mode QR as UTF-8 when the bytes are valid
 * UTF-8 and as ISO-8859-1 otherwise. What is left to fix is the other case, bytes that were
 * read as ISO-8859-1 although the code declares something else:
 * - ASCII text is the same in every set and is kept.
 * - 1 (UTF-8): a string whose characters are all U+0000..U+00FF and whose ISO-8859-1 bytes are
 *   valid UTF-8 was UTF-8 read as ISO-8859-1 (U+00C3 U+00BC for U+00FC), and is repaired; anything else is
 *   already proper text and is kept.
 * - 2 (ISO-8859-1): kept, it is what the scanner gives for those bytes.
 * - 3, 4, 5, 6, 8: when all characters are U+0000..U+00FF they are the raw bytes, re-read in the
 *   declared set; a string with any other character was decoded properly already and is kept.
 * - 7 (ISO-8859-10) is not available in every runtime and is not mapped by hand, so any
 *   non-ASCII text in it is rejected rather than guessed.
 * A U+FFFD replacement character means the scanner already lost bytes: rejected.
 */
private val REPLACEMENT = Char(0xFFFD)

private fun epcTextOf(text: String, charset: Int): String? {
    if (text.all { it.code < 0x80 }) return text
    if (REPLACEMENT in text) return null
    val bytesAreLatin1 = text.all { it.code <= 0xFF }
    return when (charset) {
        1 -> if (bytesAreLatin1) utf8OrNull(latin1BytesOf(text)) ?: text else text

        2 -> text

        3, 4, 5, 6, 8 -> {
            val part = when (charset) {
                3 -> 2
                4 -> 4
                5 -> 5
                6 -> 7
                else -> 15
            }
            if (bytesAreLatin1) iso8859OrNull(latin1BytesOf(text), part) else text
        }

        else -> null
    }
}
