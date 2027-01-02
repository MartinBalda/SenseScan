package com.sensescan.guidance.content

import com.sensescan.guidance.content.ScannedContent.HealthCard
import com.sensescan.guidance.content.ScannedContent.HealthCardIssuer

private const val ONTARIO_HEADER = "@ON HC"

/** The only layout observed; another version may move the fields, so it is never read with these offsets. */
private const val ONTARIO_VERSION = "@ON HC01.1"

// Fixed fields of the Ontario block, as [start, end) offsets.
private val ONTARIO_CARD_NUMBER = 11 until 20
private val ONTARIO_HEALTH_NUMBER = 20 until 30
private val ONTARIO_NAME = 30 until 58
private val ONTARIO_BIRTH = 58 until 66
private val ONTARIO_ISSUE = 67 until 75
private val ONTARIO_EXPIRY = 75 until 83
private val ONTARIO_VERSION_CODE = 85 until 87
private const val ONTARIO_BLOCK_LENGTH = 87

private val CARD_NUMBER = Regex("[A-Z]{2}[0-9]{7}")
private val TEN_DIGITS = Regex("[0-9]{10}")
private val VERSION_CODE = Regex("[A-Z]{2}")
private val QUEBEC_NUMBER = Regex("[A-Z]{4}[0-9]{8}")
private val QUEBEC_START = Regex("""^[\r\n]*CNAM""")
private val QUEBEC_TAG = Regex("[A-Z]{4}")
private val QUEBEC_DATE = Regex("""([0-9]{4})-([0-9]{2})-([0-9]{2})""")
private val QUEBEC_MONTH = Regex("""([0-9]{4})-([0-9]{2})""")

/**
 * Whether [raw] starts like an Ontario or Quebec health card PDF417, whether or not it then
 * parses. Used by the diagnostics to keep such a payload out of the logs altogether.
 */
fun looksLikeCanadianHealthCard(raw: String): Boolean = raw.startsWith(ONTARIO_HEADER) || QUEBEC_START.containsMatchIn(raw)

/**
 * The text of an Ontario health card PDF417 that ML Kit returned only as [bytes] (the card is
 * binary, so ML Kit gives no text value): its fixed-width block as ISO-8859-1, without the
 * binary data that follows. Null unless that text parses as a card: an admitted value that did
 * not parse would become plain text and be spoken, health number included.
 */
fun ontarioHealthCardTextOf(bytes: ByteArray): String? {
    if (bytes.size < ONTARIO_BLOCK_LENGTH) return null
    val text = latin1StringOf(bytes, ONTARIO_BLOCK_LENGTH)
    return text.takeIf { parseOntario(it) != null }
}

/**
 * Reads the PDF417 on the back of an Ontario or Quebec health card into a
 * [ScannedContent.HealthCard], or null on any doubt, so the value stays whatever it was before.
 *
 * Ontario: a fixed-width block starting `@ON HC01.1`, then the card number, the ten-digit health
 * number, the name, the birth, issue and expiry dates (`CCYYMMDD`) and the two-letter version
 * code. Quebec (RAMQ): lines of a four-letter tag and a value, `CNAM` the health number, `CPRN`
 * and `CNOM` the first and last names, `CDTN` the birth date, `CEXP` the expiry month, `CSEX`.
 * The number and a name are required; a date that is not real is left out, never repaired.
 *
 * The value is personal data: nothing here logs, stores or sends it.
 */
fun parseCanadianHealthCard(raw: String): HealthCard? = parseOntario(raw) ?: parseQuebec(raw)

private fun parseOntario(raw: String): HealthCard? {
    if (!raw.startsWith(ONTARIO_VERSION) || raw.length < ONTARIO_BLOCK_LENGTH) return null

    fun field(range: IntRange) = raw.substring(range.first, range.last + 1)

    val cardNumber = field(ONTARIO_CARD_NUMBER).takeIf { CARD_NUMBER.matches(it) } ?: return null
    val number = field(ONTARIO_HEALTH_NUMBER).takeIf { TEN_DIGITS.matches(it) } ?: return null
    val version = field(ONTARIO_VERSION_CODE).takeIf { VERSION_CODE.matches(it) } ?: return null
    val name = capped(field(ONTARIO_NAME).trim('\u0000', ' ')) ?: return null

    return HealthCard(
        issuer = HealthCardIssuer.ONTARIO,
        name = name,
        healthNumber = "${number.substring(0, 4)}-${number.substring(4, 7)}-${number.substring(7)}-$version",
        cardNumber = cardNumber,
        birthDate = compactDateOf(field(ONTARIO_BIRTH)),
        issueDate = compactDateOf(field(ONTARIO_ISSUE)),
        expiryDate = compactDateOf(field(ONTARIO_EXPIRY)),
    )
}

private fun parseQuebec(raw: String): HealthCard? {
    if (!QUEBEC_START.containsMatchIn(raw)) return null
    val fields = HashMap<String, String>()
    for (line in raw.split('\n', '\r').filter { it.isNotEmpty() }) {
        if (line.length < 4 || !QUEBEC_TAG.matches(line.substring(0, 4))) return null
        fields.getOrPut(line.substring(0, 4)) { line.substring(4).trim() }
    }

    val number = fields["CNAM"]?.takeIf { QUEBEC_NUMBER.matches(it) } ?: return null
    val name = capped(listOfNotNull(capped(fields["CPRN"]), capped(fields["CNOM"])).joinToString(" ")) ?: return null

    return HealthCard(
        issuer = HealthCardIssuer.QUEBEC,
        name = name,
        healthNumber = "${number.substring(0, 4)} ${number.substring(4, 8)} ${number.substring(8)}",
        sex = when (fields["CSEX"]?.uppercase()) {
            "M", "F", "X" -> fields["CSEX"]?.uppercase()
            else -> null
        },
        birthDate = fields["CDTN"]?.let { QUEBEC_DATE.matchEntire(it) }?.destructured
            ?.let { (year, month, day) -> realDateOf(year.toInt(), month.toInt(), day.toInt()) },
        expiryDate = fields["CEXP"]?.let { QUEBEC_MONTH.matchEntire(it) }?.destructured
            ?.let { (year, month) -> endOfMonthOf(year.toInt(), month.toInt()) },
    )
}

/** `CCYYMMDD`, or null when it is not digits or not a real date. */
private fun compactDateOf(text: String): Gs1Date? {
    if (text.length != 8 || !text.all { it in '0'..'9' }) return null
    return realDateOf(text.substring(0, 4).toInt(), text.substring(4, 6).toInt(), text.substring(6, 8).toInt())
}

private fun realDateOf(year: Int, month: Int, day: Int): Gs1Date? =
    if (isRealCalendarDate(year, month, day)) Gs1Date(year, month, day) else null

private fun endOfMonthOf(year: Int, month: Int): Gs1Date? {
    if (month !in 1..12) return null
    return (31 downTo 28).firstNotNullOfOrNull { day -> realDateOf(year, month, day) }
}
