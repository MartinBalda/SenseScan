package com.sensescan.guidance.content

/**
 * The shape of a codice fiscale: six letters, the year, the month letter, the day, the place
 * code and the check letter. A digit may be replaced by a letter (L to V) in the code of a
 * namesake (omocodia), so each digit position also takes those letters.
 */
private val TAX_CODE = Regex("[A-Z]{6}[0-9L-NP-V]{2}[ABCDEHLMPRST][0-9L-NP-V]{2}[A-Z][0-9L-NP-V]{3}[A-Z]")

private const val MONTH_LETTERS = "ABCDEHLMPRST"
private const val OMOCODIA_LETTERS = "LMNPQRSTUV"
private const val WOMAN_DAY_OFFSET = 40

// Check character values of each character in an odd (1st, 3rd...) position, digits then letters.
private val ODD_VALUES = intArrayOf(1, 0, 5, 7, 9, 13, 15, 17, 19, 21) to intArrayOf(
    1, 0, 5, 7, 9, 13, 15, 17, 19, 21, 2, 4, 18, 20, 11, 3, 6, 8, 12, 14, 16, 10, 22, 25, 24, 23,
)

/** Whether [raw] has the shape of a codice fiscale, whether or not its check letter is right. Used by the diagnostics. */
fun looksLikeItalianTaxCode(raw: String): Boolean = TAX_CODE.matches(raw.trim())

/**
 * Reads an Italian tax code (codice fiscale) into a [ScannedContent.ItalianTaxCode], or null on
 * any doubt. Strict: exactly the 16-character shape in capitals (surrounding spaces ignored), the
 * check letter right, and a real birth date. The two-digit year is this century unless that
 * would be after [currentYear]; a day above 40 is a woman's, 40 less.
 *
 * The value is personal data: nothing here logs, stores or sends it.
 */
fun parseItalianTaxCode(raw: String, currentYear: Int): ScannedContent.ItalianTaxCode? {
    val code = raw.trim()
    if (!TAX_CODE.matches(code) || checkLetterOf(code) != code[15]) return null

    fun number(from: Int, to: Int) = code.substring(from, to)
        .map { if (it.isDigit()) it else '0' + OMOCODIA_LETTERS.indexOf(it) }
        .joinToString("").toInt()

    val yy = number(6, 8)
    val year = if (2000 + yy > currentYear) 1900 + yy else 2000 + yy
    val month = MONTH_LETTERS.indexOf(code[8]) + 1
    val dayField = number(9, 11)
    val woman = dayField > WOMAN_DAY_OFFSET
    val day = if (woman) dayField - WOMAN_DAY_OFFSET else dayField
    if (!isRealCalendarDate(year, month, day)) return null

    return ScannedContent.ItalianTaxCode(code = code, birthDate = Gs1Date(year, month, day), sex = if (woman) "F" else "M")
}

private fun checkLetterOf(code: String): Char {
    val sum = (0 until 15).sumOf { index ->
        val char = code[index]
        if (index % 2 == 0) {
            if (char.isDigit()) ODD_VALUES.first[char - '0'] else ODD_VALUES.second[char - 'A']
        } else {
            if (char.isDigit()) char - '0' else char - 'A'
        }
    }
    return 'A' + sum % 26
}
