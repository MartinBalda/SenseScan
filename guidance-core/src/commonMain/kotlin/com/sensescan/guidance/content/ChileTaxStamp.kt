package com.sensescan.guidance.content

private const val MAX_TED_LENGTH = 4000
private const val MAX_ITEM_LENGTH = 80
private val RUT = Regex("""([0-9]{1,8})-([0-9Kk])""")
private val SIMPLE_ELEMENT = Regex("""<([A-Z][A-Z0-9_]*)>([^<]*)</\1>""")
private val CAF_BLOCK = Regex("""<CAF[ >][\s\S]*?</CAF>""")
private val XML_DECLARATION = Regex("""^<\?xml[^>]*\?>""")

/** The text of [raw] from its `<TED` tag, after an optional XML declaration and whitespace. */
private fun tedStart(raw: String): String = raw.trim().replace(XML_DECLARATION, "").trim()

/**
 * Whether [raw] starts with the `<TED` tag of a Chilean SII electronic stamp, whether or not it
 * then parses. The stamp carries the receiver's RUT and often name, so the diagnostics keep any
 * such payload out of the logs altogether.
 */
fun looksLikeChileTaxStamp(raw: String): Boolean = tedStart(raw).startsWith("<TED")

/**
 * Reads the SII electronic stamp (Timbre Electronico, the PDF417 printed on a boleta or factura)
 * into a [ScannedContent.ChileTaxStamp], or null on any doubt -- the value then stays plain text.
 *
 * Only the `DD` element is read, as a flat list of simple elements (its `CAF` block is skipped),
 * and the signature is not checked: the stamp proves nothing by itself, so the issuer is
 * announced for the user to compare. Strict: a single `<TED ...>...</TED>` of at most 4000
 * characters, no DOCTYPE, CDATA or comment, only the five predefined entities, no repeated
 * element, and `RE` a RUT with a correct modulo 11 check digit, `TD` 1 to 3 digits, `F` 1 to 10
 * digits, `FE` a real `yyyy-MM-dd` date and `MNT` 1 to 12 digits (Chilean pesos, no decimals).
 * `IT1`, the first item, is optional. The receiver (`RR`, `RSR`) is never kept. The meaning of
 * the fields is from memory of the SII format, not from an official document.
 */
fun parseChileTaxStamp(raw: String): ScannedContent.ChileTaxStamp? {
    val ted = tedStart(raw)
    if (ted.length > MAX_TED_LENGTH || !ted.startsWith("<TED") || !ted.endsWith("</TED>")) return null
    if (ted.contains("<!") || ted.contains("<?") || ted.indexOf("<TED") != ted.lastIndexOf("<TED")) return null

    val start = ted.indexOf("<DD>")
    val end = ted.indexOf("</DD>")
    if (start == -1 || end == -1 || end < start || start != ted.lastIndexOf("<DD>") || end != ted.lastIndexOf("</DD>")) return null
    val inner = ted.substring(start + "<DD>".length, end)
    val flat = CAF_BLOCK.replace(inner, "")
    if (flat.contains("<CAF")) return null

    val elements = HashMap<String, String>()
    var position = 0
    while (position < flat.length) {
        val match = SIMPLE_ELEMENT.matchAt(flat, position) ?: return null
        if (elements.put(match.groupValues[1], match.groupValues[2]) != null) return null
        position = match.range.last + 1
    }

    val issuer = elements["RE"]?.takeIf(::isValidRut) ?: return null
    val type = elements["TD"]?.takeIf { it.length in 1..3 && it.all { c -> c in '0'..'9' } } ?: return null
    val folio = elements["F"]?.takeIf { it.length in 1..10 && it.all { c -> c in '0'..'9' } } ?: return null
    val date = isoDateOf(elements["FE"] ?: return null) ?: return null
    val amount = elements["MNT"]?.takeIf { it.length in 1..12 && it.all { c -> c in '0'..'9' } } ?: return null
    val item = if (elements.containsKey("IT1")) {
        val decoded = decodeXmlEntities(elements.getValue("IT1")) ?: return null
        if (decoded.any { it.isISOControl() }) return null
        decoded.trim().take(MAX_ITEM_LENGTH).ifEmpty { null }
    } else {
        null
    }

    return ScannedContent.ChileTaxStamp(
        issuerRut = issuer,
        documentType = type,
        folio = folio,
        date = date,
        amount = amount,
        firstItem = item,
    )
}

/** Whether [rut] is `NNNNNNNN-D` (1 to 8 digits, no dots) with a correct modulo 11 check digit (`K` for 10). */
fun isValidRut(rut: String): Boolean {
    val match = RUT.matchEntire(rut) ?: return false
    var sum = 0
    var weight = 2
    for (digit in match.groupValues[1].reversed()) {
        sum += (digit - '0') * weight
        weight = if (weight == 7) 2 else weight + 1
    }
    val expected = when (val check = 11 - sum % 11) {
        11 -> '0'
        10 -> 'K'
        else -> '0' + check
    }
    return match.groupValues[2].uppercase()[0] == expected
}

/** The five predefined XML entities decoded; null if any other `&` is present. */
private fun decodeXmlEntities(text: String): String? {
    if (!text.contains('&')) return text
    val out = StringBuilder()
    var index = 0
    while (index < text.length) {
        val char = text[index]
        if (char != '&') {
            out.append(char)
            index++
            continue
        }
        val semicolon = text.indexOf(';', index)
        if (semicolon == -1) return null
        out.append(
            when (text.substring(index + 1, semicolon)) {
                "amp" -> '&'
                "lt" -> '<'
                "gt" -> '>'
                "quot" -> '"'
                "apos" -> '\''
                else -> return null
            },
        )
        index = semicolon + 1
    }
    return out.toString()
}
