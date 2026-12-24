package com.sensescan.guidance.content

/** `@`, then LF, RS and CR in some order of the three, then the file type: the start of every AAMVA PDF417. */
private val AAMVA_HEADER = Regex("""^@[\n\r\u001e]{3}(ANSI |AAMVA)([0-9]{6})""")
private val SUBFILE_TYPES = setOf("DL", "ID")
private const val DESIGNATOR_LENGTH = 10
private const val MAX_ENTRIES = 10

/**
 * Whether [raw] starts like the PDF417 of an AAMVA driver license or ID card (`@`, the three
 * separator characters, `ANSI ` or `AAMVA` and a six-digit issuer number), whether or not it
 * then parses. Used by the diagnostics to keep such a payload out of the logs altogether.
 */
fun looksLikeAamvaLicense(raw: String): Boolean = AAMVA_HEADER.containsMatchIn(raw)

/**
 * Reads the PDF417 of a US or Canadian driver license (AAMVA Card Design Standard) into a
 * [ScannedContent.DriverLicense], or null on any doubt -- the value then stays whatever it was
 * before (plain text), because a near match is never guessed at.
 *
 * Strict: the header must match, the issuer number, version, entry count and every subfile
 * designator must be digits in range, the first `DL` (or `ID`) subfile must lie wholly inside
 * the payload and start with its own type, and at least one name element (`DCS` family name,
 * `DAC` first name) must be present. Older (version 1) names in the combined `DAA` element are
 * deliberately not read. Dates follow the issuing country: `MMDDCCYY` for `USA` (or no country
 * code), `CCYYMMDD` for `CAN`; a date that is not real is left out, never repaired.
 *
 * The value is personal data: nothing here logs, stores or sends it.
 */
fun parseAamvaDriverLicense(raw: String): ScannedContent.DriverLicense? {
    val header = AAMVA_HEADER.find(raw) ?: return null
    var position = header.range.last + 1

    fun digits(count: Int): Int? {
        if (position + count > raw.length) return null
        val text = raw.substring(position, position + count)
        if (!text.all { it in '0'..'9' }) return null
        position += count
        return text.toInt()
    }

    val version = digits(2) ?: return null
    if (version >= 2) digits(2) ?: return null // jurisdiction version
    val entries = digits(2) ?: return null
    if (entries !in 1..MAX_ENTRIES) return null

    // A subfile starts after the whole designator table, never inside it.
    val tableEnd = position + entries * DESIGNATOR_LENGTH
    var subfile: String? = null
    repeat(entries) {
        val type = if (position + 2 <= raw.length) raw.substring(position, position + 2) else return null
        position += 2
        val offset = digits(4) ?: return null
        val length = digits(4) ?: return null
        if (subfile == null && type in SUBFILE_TYPES) {
            if (offset < tableEnd || offset + length > raw.length) return null
            subfile = raw.substring(offset, offset + length)
            if (!subfile!!.startsWith(type)) return null
        }
    }
    val body = subfile?.substring(2) ?: return null

    val elements = HashMap<String, String>()
    body.split('\n', '\r').forEach { line ->
        if (line.length >= 3) elements.getOrPut(line.substring(0, 3)) { line.substring(3) }
    }

    // Versions 2 and later may carry the given names only in DCT ("FIRST,MIDDLE"); DAC always wins.
    val givenNames = if (version >= 2 && elements["DAC"].isNullOrBlank()) elements["DCT"]?.split(',') else null
    val dctFirst = givenNames?.firstOrNull()?.trim()
    val dctRest = givenNames?.drop(1)?.joinToString(" ") { it.trim() }

    return driverLicenseOf(
        firstName = elements["DAC"] ?: dctFirst,
        middleName = elements["DAD"] ?: dctRest?.ifBlank { null },
        lastName = elements["DCS"],
        gender = elements["DBC"],
        licenseNumber = elements["DAQ"],
        birthDate = elements["DBB"],
        issueDate = elements["DBD"],
        expiryDate = elements["DBA"],
        street = elements["DAG"],
        city = elements["DAI"],
        state = elements["DAJ"],
        zip = elements["DAK"],
        country = elements["DCG"],
    )
}

/**
 * Builds a [ScannedContent.DriverLicense] from separate text fields (an AAMVA element map, or
 * ML Kit's own parsed fields), capping every value and resolving the dates by [country]. Null
 * when no name is present, since nothing safe could then be announced.
 */
fun driverLicenseOf(
    firstName: String? = null,
    middleName: String? = null,
    lastName: String? = null,
    gender: String? = null,
    licenseNumber: String? = null,
    birthDate: String? = null,
    issueDate: String? = null,
    expiryDate: String? = null,
    street: String? = null,
    city: String? = null,
    state: String? = null,
    zip: String? = null,
    country: String? = null,
): ScannedContent.DriverLicense? {
    val first = capped(firstName)
    val last = capped(lastName)
    if (first == null && last == null) return null

    val region = capped(state)
    val countryCode = capped(country)?.uppercase()
    val address = listOfNotNull(capped(street), capped(city), listOfNotNull(region, capped(zip)).joinToString(" ").ifEmpty { null })
        .joinToString(", ").ifEmpty { null }

    return ScannedContent.DriverLicense(
        firstName = first,
        middleName = capped(middleName),
        lastName = last,
        sex = aamvaSexOf(gender),
        licenseNumber = capped(licenseNumber),
        birthDate = aamvaDateOf(birthDate, countryCode),
        issueDate = aamvaDateOf(issueDate, countryCode),
        expiryDate = aamvaDateOf(expiryDate, countryCode),
        address = address,
        issuer = region,
        country = countryCode,
    )
}

/** AAMVA `DBC`: 1 male, 2 female, 9 not specified; the letters are accepted as written. */
private fun aamvaSexOf(gender: String?): String? = when (gender?.trim()?.uppercase()) {
    "1", "M" -> "M"
    "2", "F" -> "F"
    "9", "X" -> "X"
    else -> null
}

/** An eight digit date: `MMDDCCYY` for the US (or no code), `CCYYMMDD` for Canada, null for any other country. */
private fun aamvaDateOf(text: String?, country: String?): Gs1Date? {
    val value = text?.trim() ?: return null
    if (value.length != 8 || !value.all { it in '0'..'9' }) return null
    val (year, month, day) = when (country) {
        null, "USA" -> Triple(value.substring(4), value.substring(0, 2), value.substring(2, 4))
        "CAN" -> Triple(value.substring(0, 4), value.substring(4, 6), value.substring(6, 8))
        else -> return null
    }
    val date = gregorianDateOf(year.toInt(), month.toInt(), day.toInt()) ?: return null
    if (date.year < MIN_LICENSE_YEAR) return null
    return date
}

private const val MIN_LICENSE_YEAR = 1900
