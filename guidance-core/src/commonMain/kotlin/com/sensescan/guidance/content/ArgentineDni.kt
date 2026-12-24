package com.sensescan.guidance.content

private val DNI_DATE = Regex("""^([0-9]{2})/([0-9]{2})/([0-9]{4})$""")
private val DNI_COPY_LETTER = Regex("""^[A-Z]{1,2}$""")
private const val MIN_BIRTH_YEAR = 1900
private const val MIN_ISSUE_YEAR = 1990

/**
 * Reads the front-of-card PDF417 of a current Argentine national identity card (DNI) into
 * a [ScannedContent.ArgentineDni], or null on any doubt -- the value then stays whatever
 * it was before (plain text), because a near match is never guessed at.
 *
 * Only the current layout is supported: 8 or 9 `@`-separated fields with no leading `@`:
 * procedure number, surnames, given names, sex, document number, copy letter, date of birth
 * (dd/MM/yyyy), issue date (dd/MM/yyyy) and an optional 3-digit CUIL fragment. The older
 * back-of-card layouts are deliberately not read. Every rule must hold:
 *
 * - exactly 8 or 9 fields;
 * - procedure number: digits only, 9 to 12 long;
 * - surnames and given names: not blank, and no control characters;
 * - sex: `M`, `F` or `X`;
 * - document number: digits only, 7 or 8 long;
 * - copy letter: 1 or 2 letters `A` to `Z`;
 * - both dates real dd/MM/yyyy dates (proleptic Gregorian, as `java.time`), birth strictly
 *   before issue; birth year from 1900, issue year from 1990 (the current card family), and
 *   neither after [currentYear] + 1. [currentYear] is a parameter, defaulting to the device
 *   clock, so callers and tests can pin it;
 * - a 9th field, when present, is exactly 3 digits.
 *
 * Names are kept exactly as read; the text is never trimmed, corrected or re-accented.
 * The value is personal data: nothing here logs, stores or sends it.
 */
fun parseArgentineDni(raw: String, currentYear: Int = currentCalendarYear()): ScannedContent.ArgentineDni? {
    val fields = raw.split('@')
    if (fields.size != 8 && fields.size != 9) return null

    val procedureNumber = fields[0]
    val surnames = fields[1]
    val givenNames = fields[2]
    val sex = fields[3]
    val documentNumber = fields[4]
    val copyLetter = fields[5]
    val cuilFragment = fields.getOrNull(8)

    if (!procedureNumber.isDigits(9..12)) return null
    if (!surnames.isDniName() || !givenNames.isDniName()) return null
    if (sex != "M" && sex != "F" && sex != "X") return null
    if (!documentNumber.isDigits(7..8)) return null
    if (!DNI_COPY_LETTER.matches(copyLetter)) return null
    val birthDate = dniDateOf(fields[6], MIN_BIRTH_YEAR..currentYear + 1) ?: return null
    val issueDate = dniDateOf(fields[7], MIN_ISSUE_YEAR..currentYear + 1) ?: return null
    if (!isBefore(birthDate, issueDate)) return null
    if (cuilFragment != null && !cuilFragment.isDigits(3..3)) return null

    return ScannedContent.ArgentineDni(
        procedureNumber = procedureNumber,
        surnames = surnames,
        givenNames = givenNames,
        sex = sex,
        documentNumber = documentNumber,
        copyLetter = copyLetter,
        birthDate = birthDate,
        issueDate = issueDate,
        cuilFragment = cuilFragment,
    )
}

private fun String.isDigits(lengths: IntRange): Boolean = length in lengths && all { it in '0'..'9' }

private fun String.isDniName(): Boolean = isNotBlank() && none { it.isISOControl() }

/**
 * A dd/MM/yyyy date that is real in the proleptic Gregorian calendar (the same one
 * the JDK's `LocalDate` uses, so the host contract's conversion can never throw) and whose
 * year is within [years].
 */
private fun dniDateOf(text: String, years: IntRange): Gs1Date? {
    val (dayText, monthText, yearText) = DNI_DATE.matchEntire(text)?.destructured ?: return null
    val year = yearText.toInt()
    if (year !in years) return null
    return gregorianDateOf(year, monthText.toInt(), dayText.toInt())
}

private fun isBefore(first: Gs1Date, second: Gs1Date): Boolean = when {
    first.year != second.year -> first.year < second.year
    first.month != second.month -> first.month < second.month
    else -> first.day < second.day
}

/** The current year on the device's own clock and calendar, the default for [parseArgentineDni]'s `currentYear`. */
internal expect fun currentCalendarYear(): Int
