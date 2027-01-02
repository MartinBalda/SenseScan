package com.sensescan.guidance.content

private val LINE_BREAK_SWISS = Regex("""\r?\n""")
private val SWISS_AMOUNT = Regex("""[0-9]{1,9}(\.[0-9]{1,2})?""")
private val COUNTRY = Regex("""[A-Z]{2}""")
private val CREDITOR_REFERENCE = Regex("""RF[0-9]{2}[A-Z0-9]{1,21}""")
private const val MIN_LINES_BEFORE_TRAILER = 31
private const val MAX_NAME_LENGTH = 70
private const val MAX_FREE_TEXT = 140
private const val SWISS_IBAN_LENGTH = 21
private val MOD10_TABLE = intArrayOf(0, 9, 4, 6, 8, 2, 7, 1, 3, 5)

/**
 * Reads the payload of a Swiss QR-bill (Swiss Payment Standards, Implementation Guidelines
 * QR-bill, version 2.x) into a [ScannedContent.SwissQrBill], or null on any doubt -- the value
 * then stays plain text. Lines, in order, separated by CR LF or LF:
 *
 * 1 `SPC`; 2 version `0200`; 3 coding `1`; 4 creditor IBAN (21 characters, `CH` or `LI`, mod 97
 * check); 5 to 11 creditor address (type `S` or `K`, name of 1 to 70 characters, two address
 * lines, postal code, town, two-letter country); 12 to 18 ultimate creditor, which must be empty;
 * 19 amount (optional, 0.01 to 999999999.99, a dot); 20 currency `CHF` or `EUR`; 21 to 27
 * ultimate debtor (empty, or typed `S` or `K`); 28 reference type `QRR`, `SCOR` or `NON`; 29
 * reference; 30 additional information (up to 140); 31 trailer `EPD`; 32 onwards billing
 * information and alternative procedures, ignored.
 *
 * A `QRR` reference is 27 digits with the recursive modulo 10 check and needs a QR-IBAN (issuer
 * number 30000 to 31999); `SCOR` is an ISO 11649 `RF` creditor reference and `NON` has none, and
 * both need an ordinary IBAN. The field positions come from the published guidelines as
 * remembered, not from re-reading the PDF; anything that does not fit is rejected, never guessed.
 *
 * SenseScan only reads and announces the bill; it never pays.
 */
fun parseSwissQrBill(raw: String): ScannedContent.SwissQrBill? {
    if (!raw.startsWith("SPC")) return null
    val lines = raw.split(LINE_BREAK_SWISS)
    if (lines.size < MIN_LINES_BEFORE_TRAILER) return null

    if (lines[0] != "SPC" || lines[1] != "0200" || lines[2] != "1") return null

    val iban = lines[3]
    if (iban.length != SWISS_IBAN_LENGTH || !(iban.startsWith("CH") || iban.startsWith("LI")) || !isValidIban(iban)) return null
    val isQrIban = iban.substring(4, 9).toIntOrNull()?.let { it in 30000..31999 } == true

    if (lines[4] != "S" && lines[4] != "K") return null
    val name = lines[5]
    if (name.isBlank() || name.length > MAX_NAME_LENGTH || name.any { it.isISOControl() }) return null
    if (!COUNTRY.matches(lines[10])) return null

    // The ultimate creditor is reserved for future use and must stay empty.
    if ((11..17).any { lines[it].isNotEmpty() }) return null

    val amountLine = lines[18]
    val amount = if (amountLine.isEmpty()) {
        null
    } else {
        if (!SWISS_AMOUNT.matches(amountLine) || (DecimalNumber.parseOrNull(amountLine)?.signum ?: 0) <= 0) return null
        amountLine
    }

    val currency = lines[19]
    if (currency != "CHF" && currency != "EUR") return null

    if (lines[20].isNotEmpty() && lines[20] != "S" && lines[20] != "K") return null

    val referenceType = lines[27]
    val referenceLine = lines[28]
    val reference = when (referenceType) {
        "QRR" -> {
            if (!isQrIban || !isValidQrReference(referenceLine)) return null
            referenceLine
        }

        "SCOR" -> {
            if (isQrIban || !isValidCreditorReference(referenceLine)) return null
            referenceLine
        }

        "NON" -> {
            if (isQrIban || referenceLine.isNotEmpty()) return null
            null
        }

        else -> return null
    }

    val additionalInfo = lines[29]
    if (additionalInfo.length > MAX_FREE_TEXT || additionalInfo.any { it.isISOControl() }) return null
    if (lines[30] != "EPD") return null

    return ScannedContent.SwissQrBill(
        creditorName = name,
        iban = iban,
        amount = amount,
        currency = currency,
        reference = reference,
        additionalInfo = additionalInfo.takeIf { it.isNotBlank() },
    )
}

/** A 27-digit QR reference whose last digit is the recursive modulo 10 check of the first 26. */
fun isValidQrReference(reference: String): Boolean {
    if (reference.length != 27 || !reference.all { it in '0'..'9' }) return false
    var carry = 0
    for (char in reference.substring(0, 26)) carry = MOD10_TABLE[(carry + (char - '0')) % 10]
    return (10 - carry) % 10 == reference[26] - '0'
}

/** An ISO 11649 creditor reference: `RF`, two check digits and up to 21 letters or digits, mod 97 equal to 1. */
fun isValidCreditorReference(reference: String): Boolean {
    if (!CREDITOR_REFERENCE.matches(reference)) return false
    return passesIso7064Mod97(reference)
}

/** A QR reference in the printed groups ("21 00000 00003 ..."); a creditor reference is returned as it is. */
fun formatQrReference(reference: String): String {
    if (reference.length != 27 || !reference.all { it in '0'..'9' }) return reference
    return reference.substring(0, 2) + " " + reference.substring(2).chunked(5).joinToString(" ")
}
