package com.sensescan.guidance.content

/**
 * The typed content of a code read as [raw] text in [format], for a reader that gives no typed
 * fields of its own: ZXing on Android, AVFoundation on iOS, and a code restored after a rotation.
 *
 * Every retail product format (EAN-13, EAN-8, UPC-A, UPC-E) is a [ScannedContent.ProductNumber],
 * as ML Kit reports it, because the digits alone cannot tell a product number from plain text; a
 * UPC-E keeps its mark (see [withUpcEMark]). Anything else is classified from its text by
 * [contentFromText].
 *
 * [currentYear] resolves a GS1 or document date's sliding-window century. The core reads no clock:
 * each platform passes its own current year.
 */
fun contentForRead(raw: String, format: BarcodeFormat?, currentYear: Int): ScannedContent = when (format) {
    BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E ->
        withUpcEMark(ScannedContent.ProductNumber(raw), upcE = format == BarcodeFormat.UPC_E)

    else -> contentFromText(raw, currentYear)
}

/**
 * Classifies decoded [text] by the well-known prefixes a QR encoder writes for a vCard, a MeCard,
 * an iCalendar event, a Wi-Fi code and the URI schemes, the same ones ML Kit's typed fields cover.
 * The grammars themselves live in their own parsers ([parseVCardContact], [parseMeCardContact],
 * [parseICalendarEvent], [parseWifiContent]); this only dispatches onto them.
 *
 * Malformed or attacker-controlled input never throws: a matched prefix with no usable field falls
 * back to a content value with a null or blank field (a nameless [ScannedContent.Contact], for
 * instance), and text matching no known prefix goes through [contentFromUntypedText].
 */
fun contentFromText(text: String, currentYear: Int): ScannedContent {
    val trimmed = text.trim()
    return when {
        trimmed.startsWith("BEGIN:VCARD", ignoreCase = true) -> parseVCardContact(text)

        trimmed.startsWith("MECARD:", ignoreCase = true) -> parseMeCardContact(text)

        trimmed.startsWith("BEGIN:VEVENT", ignoreCase = true) ||
            trimmed.startsWith("BEGIN:VCALENDAR", ignoreCase = true) -> parseICalendarEvent(text)

        trimmed.startsWith("WIFI:", ignoreCase = true) -> parseWifiContent(text) ?: contentFromUntypedText(text, currentYear)

        trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) ->
            // A GS1 Digital Link is a URL first, so it must be tried before the
            // plain web-link mapping, or its GTIN/expiry/batch/serial would never be read.
            parseGs1DigitalLink(text, currentYear) ?: parseArcaInvoice(text.trim()) ?: parseSpainInvoice(text.trim()) ?: webLinkOf(text)

        trimmed.startsWith("smsto:", ignoreCase = true) -> smsContent(text, prefixLength = 6, currentYear)

        trimmed.startsWith("sms:", ignoreCase = true) -> smsContent(text, prefixLength = 4, currentYear)

        trimmed.startsWith("mailto:", ignoreCase = true) ->
            textOrFallback(text, afterPrefix(text, prefixLength = 7, '?'), currentYear) {
                ScannedContent.Email(it, capped(queryParameter(text, "subject")), capped(queryParameter(text, "body")))
            }

        trimmed.startsWith("tel:", ignoreCase = true) ->
            textOrFallback(text, afterPrefix(text, prefixLength = 4), currentYear) { ScannedContent.Phone(it) }

        else -> contentFromUntypedText(text, currentYear)
    }
}

/**
 * The content of [raw] text that carries no type of its own: text with no known prefix, or a typed
 * read whose own field was missing or blank. Payments, identity documents, GS1 and binary data are
 * tried in a fixed order before plain text.
 *
 * A two-step verification code comes first, because its secret key must never reach plain text. A GS1-shaped string [parseGs1ElementString] rejected becomes [ScannedContent.Gs1Unreadable]
 * rather than EMVCo or plain text, so the user is told the product data could not be read safely
 * instead of hearing raw digits as if they were ordinary text.
 */
fun contentFromUntypedText(raw: String, currentYear: Int): ScannedContent {
    parseTwoFactorContent(raw)?.let { return it }
    parsePasskeySignIn(raw)?.let { return it }
    parseUpiContent(raw)?.let { return it }
    parseCryptoPayment(raw)?.let { return it }
    // A current Argentine DNI wins only on a full strict match (see parseArgentineDni).
    parseArgentineDni(raw, currentYear)?.let { return it }
    parseAamvaDriverLicense(raw)?.let { return it }
    parseCanadianHealthCard(raw)?.let { return it }
    parseItalianTaxCode(raw, currentYear)?.let { return it }
    parseEpcPayment(raw)?.let { return it }
    parseSwissQrBill(raw)?.let { return it }
    parsePagoPaNotice(raw)?.let { return it }
    parseChileTaxStamp(raw)?.let { return it }
    parseGs1ElementString(raw, currentYear)?.let { return it }
    if (looksLikeGs1ElementString(raw)) return ScannedContent.Gs1Unreadable(raw)
    parseBinaryData(raw)?.let { return it }
    return parseEmvPayment(raw)
        ?: ScannedContent.UnreadablePayment.takeIf { looksLikeEmvPayment(raw) }
        ?: ScannedContent.PlainText(raw)
}

/**
 * Marks an eight-digit product number read as a UPC-E ([upcE]), the one fact its digits alone cannot
 * give (an EAN-8 has the same shape), so lookups and saved names can use its UPC-A. Anything else is returned as is.
 */
fun withUpcEMark(content: ScannedContent, upcE: Boolean): ScannedContent =
    if (upcE && content is ScannedContent.ProductNumber && content.digits.length == UPC_E_DIGITS) content.copy(upcE = true) else content

private const val UPC_E_DIGITS = 8

private fun textOrFallback(raw: String, value: String, currentYear: Int, build: (String) -> ScannedContent): ScannedContent =
    value.takeIf { it.isNotBlank() }?.let(build) ?: contentFromUntypedText(raw, currentYear)

private fun smsContent(text: String, prefixLength: Int, currentYear: Int): ScannedContent =
    textOrFallback(text, afterPrefix(text, prefixLength, ':', '?'), currentYear) {
        ScannedContent.Sms(it, capped(smsMessageOf(text, prefixLength)))
    }

/**
 * The pre-filled text of an `smsto:<number>:<message>` code (everything after the first colon
 * past the number, colons included) or of an `sms:<number>?body=<message>` link (percent-decoded).
 */
private fun smsMessageOf(text: String, prefixLength: Int): String? {
    val rest = text.trim().substring(minOf(prefixLength, text.trim().length))
    val query = rest.indexOf('?')
    val colon = rest.indexOf(':')
    return when {
        colon != -1 && (query == -1 || colon < query) -> rest.substring(colon + 1)
        query != -1 -> queryParameter(text, "body")
        else -> null
    }
}

/** The percent-decoded value of query parameter [name] in [text]'s `?a=b&c=d` part, or null when absent or badly escaped. */
private fun queryParameter(text: String, name: String): String? {
    val query = text.substringAfter('?', missingDelimiterValue = "")
    if (query.isEmpty()) return null
    val value = query.split('&')
        .firstOrNull { it.substringBefore('=').equals(name, ignoreCase = true) && it.contains('=') }
        ?.substringAfter('=') ?: return null
    return percentDecodeOrNull(value)
}

/** [text] with its first [prefixLength] characters dropped, cut short at the first of [stopChars] if any. */
private fun afterPrefix(text: String, prefixLength: Int, vararg stopChars: Char): String {
    val rest = text.substring(minOf(prefixLength, text.length))
    val stopIndex = rest.indexOfFirst { it in stopChars }
    return (if (stopIndex == -1) rest else rest.substring(0, stopIndex)).trim()
}
