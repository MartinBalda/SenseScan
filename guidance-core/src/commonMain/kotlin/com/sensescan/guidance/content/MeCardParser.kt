package com.sensescan.guidance.content

/**
 * Parses a MeCard text body (`MECARD:...;;`) into a [ScannedContent.Contact]. `NICKNAME`
 * is part of the MeCard grammar but has no field in the model, so it is ignored. Never
 * throws on malformed or attacker-controlled text; result lists are capped by [cappedList].
 */
fun parseMeCardContact(text: String): ScannedContent.Contact {
    val body = text.substringAfter(':', missingDelimiterValue = text)

    val name = fieldValue(body, "N")?.let(::meCardNameOf)
    val phones = fieldValues(body, "TEL").map(::unescapeToken)
    val emails = fieldValues(body, "EMAIL").map(::unescapeToken)
    val urls = fieldValues(body, "URL").map(::unescapeToken)
    val addresses = fieldValues(body, "ADR").map(::unescapeToken)
    val birthday = fieldValue(body, "BDAY")?.let(::unescapeToken)
    val note = fieldValue(body, "NOTE")?.let(::unescapeToken)

    return ScannedContent.Contact(
        name = capped(name),
        phones = cappedList(phones),
        emails = cappedList(emails),
        addresses = cappedList(addresses),
        urls = cappedList(urls),
        birthday = capped(birthday),
        note = capped(note),
    )
}

/** MeCard's `N` field is "LastName,FirstName"; announce it "FirstName LastName". */
private fun meCardNameOf(rawValue: String): String {
    val parts = splitUnescaped(rawValue, ',').map { unescapeToken(it).trim() }
    val last = parts.getOrNull(0).orEmpty()
    val first = parts.getOrNull(1).orEmpty()
    return if (first.isNotEmpty()) "$first $last".trim() else last
}
