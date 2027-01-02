package com.sensescan.guidance.content

/**
 * Parses a vCard 2.1/3.0/4.0 text body (`BEGIN:VCARD` ... `END:VCARD`) into a
 * [ScannedContent.Contact]. Covers the basics real-world QR encoders use: property
 * groups (`item1.TEL`), parameters (`TEL;TYPE=CELL:`), folded lines, and `\,` `\;` `\n`
 * escaping. `FN` names the contact; when it is missing, `N` ("Last;First") is used
 * instead, rendered "First Last". Never throws on malformed or attacker-controlled text;
 * result lists are capped by [cappedList] so a hostile card cannot flood the screen.
 */
fun parseVCardContact(text: String): ScannedContent.Contact {
    val lines = unfoldLines(text).mapNotNull(::parseTextRecordLine)

    var fn: String? = null
    var n: String? = null
    val phones = mutableListOf<String>()
    val emails = mutableListOf<String>()
    val urls = mutableListOf<String>()
    val addresses = mutableListOf<String>()
    var organization: String? = null
    var title: String? = null
    var birthday: String? = null
    var note: String? = null

    for (line in lines) {
        when (line.name) {
            "FN" -> if (fn == null) fn = unescapeToken(line.rawValue)

            "N" -> if (n == null) n = line.rawValue

            "TEL" -> phones += unescapeToken(line.rawValue)

            "EMAIL" -> emails += unescapeToken(line.rawValue)

            "URL" -> urls += unescapeToken(line.rawValue)

            "ADR" -> vCardAddressOf(line.rawValue)?.let { addresses += it }

            "ORG" -> if (organization == null) {
                organization = splitUnescaped(line.rawValue, ';').firstOrNull()?.let(::unescapeToken)
            }

            "TITLE" -> if (title == null) title = unescapeToken(line.rawValue)

            "BDAY" -> if (birthday == null) birthday = unescapeToken(line.rawValue)

            "NOTE" -> if (note == null) note = unescapeToken(line.rawValue)
        }
    }

    val name = fn?.takeIf { it.isNotBlank() } ?: n?.let(::vCardNameFromN)

    return ScannedContent.Contact(
        name = capped(name),
        phones = cappedList(phones),
        emails = cappedList(emails),
        organization = capped(organization),
        title = capped(title),
        addresses = cappedList(addresses),
        urls = cappedList(urls),
        birthday = capped(birthday),
        note = capped(note),
    )
}

/** vCard `N` is "Family;Given;Additional;Prefix;Suffix"; announce "Given Family". */
private fun vCardNameFromN(rawValue: String): String {
    val parts = splitUnescaped(rawValue, ';').map { unescapeToken(it).trim() }
    val family = parts.getOrNull(0).orEmpty()
    val given = parts.getOrNull(1).orEmpty()
    return if (given.isNotEmpty()) "$given $family".trim() else family
}

/** vCard `ADR` is 7 ";"-separated parts (PO box, extended, street, locality, region, code, country); join the non-empty ones with ", ". */
private fun vCardAddressOf(rawValue: String): String? {
    val parts = splitUnescaped(rawValue, ';').map { unescapeToken(it).trim() }.filter { it.isNotEmpty() }
    return parts.joinToString(", ").takeIf { it.isNotEmpty() }
}
