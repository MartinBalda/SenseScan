package com.sensescan.guidance.content

/**
 * Small text-record parsing helpers shared by the vCard, MeCard, iCalendar and Wi-Fi text
 * parsers ([parseVCardContact], [parseMeCardContact], [parseICalendarEvent],
 * [parseWifiContent]): unfolding continuation lines, splitting on an unescaped delimiter,
 * and undoing backslash escaping. Every one of these treats its input as
 * attacker-controlled: nothing here throws.
 */

/**
 * Unfolds RFC 6350/5545 line folding: a physical line starting with a space or tab is a
 * continuation of the previous line, its leading whitespace character dropped. `\r\n` and
 * bare `\n` line endings are both accepted.
 */
internal fun unfoldLines(text: String): List<String> {
    val normalized = text.replace("\r\n", "\n").replace("\r", "\n")
    val lines = mutableListOf<StringBuilder>()
    for (raw in normalized.split("\n")) {
        if (lines.isNotEmpty() && (raw.startsWith(" ") || raw.startsWith("\t"))) {
            lines.last().append(raw.substring(1))
        } else {
            lines.add(StringBuilder(raw))
        }
    }
    return lines.map { it.toString() }
}

/** One `[group.]NAME[;PARAM=...]*:VALUE` content line, name upper-cased and group dropped. */
internal data class TextRecordLine(val name: String, val rawValue: String)

/**
 * Parses a single unfolded line into its property name (a group prefix such as `item1.`
 * and any `;PARAM=...` parameters are both dropped) and its still-escaped value, or null
 * when the line has no unescaped, unquoted ':' at all.
 */
internal fun parseTextRecordLine(line: String): TextRecordLine? {
    val colon = nameValueColonIndex(line)
    if (colon == -1) return null
    val head = line.substring(0, colon)
    val value = line.substring(colon + 1)
    val semicolon = head.indexOf(';')
    val nameWithGroup = if (semicolon == -1) head else head.substring(0, semicolon)
    val dot = nameWithGroup.lastIndexOf('.')
    val name = (if (dot == -1) nameWithGroup else nameWithGroup.substring(dot + 1)).trim().uppercase()
    return TextRecordLine(name = name, rawValue = value)
}

/**
 * Finds the ':' that separates a content line's name/parameters from its value, per RFC
 * 6350/5545: a ':' that sits inside a double-quoted parameter value -- such as the GEO
 * parameter in the standard's own `ADR;GEO="geo:37.386013,-122.082932":...` example, or a
 * `TZID="America/Argentina:Buenos_Aires"` -- does not end the parameters and is skipped.
 * A backslash-escaped ':' is skipped the same way [unescapedIndexOf] does. Quoting is
 * only tracked for this search; the returned value itself is not unquoted here. An
 * unterminated quote makes the rest of the line "inside a parameter value", so no
 * separator is found and [parseTextRecordLine] yields no value for that line, rather than
 * throwing or guessing where the value would have started.
 */
private fun nameValueColonIndex(line: String): Int {
    var i = 0
    var inQuotes = false
    while (i < line.length) {
        val c = line[i]
        when {
            c == '\\' && i + 1 < line.length -> i += 2

            c == '"' -> {
                inQuotes = !inQuotes
                i += 1
            }

            c == ':' && !inQuotes -> return i

            else -> i += 1
        }
    }
    return -1
}

/** Splits [s] on unescaped [delimiter]; a backslash-escaped delimiter stays inside its part, still escaped. */
internal fun splitUnescaped(s: String, delimiter: Char): List<String> {
    val parts = mutableListOf<String>()
    val current = StringBuilder()
    var i = 0
    while (i < s.length) {
        val c = s[i]
        when {
            c == '\\' && i + 1 < s.length -> {
                current.append(c).append(s[i + 1])
                i += 2
            }

            c == delimiter -> {
                parts.add(current.toString())
                current.clear()
                i += 1
            }

            else -> {
                current.append(c)
                i += 1
            }
        }
    }
    parts.add(current.toString())
    return parts
}

/** The index of the first occurrence of [target] in [s] that is not preceded by an escaping backslash. */
internal fun unescapedIndexOf(s: String, target: Char): Int {
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '\\' && i + 1 < s.length) {
            i += 2
            continue
        }
        if (c == target) return i
        i += 1
    }
    return -1
}

/**
 * Undoes vCard/MeCard/WIFI/iCalendar backslash-escaping: `\n`/`\N` is a literal newline,
 * any other `\x` is a literal `x` (so `\,`, `\;` and `\\` all come out as themselves). A
 * trailing lone backslash is kept as-is rather than throwing on the out-of-bounds lookahead.
 */
internal fun unescapeToken(value: String): String {
    val sb = StringBuilder(value.length)
    var i = 0
    while (i < value.length) {
        val c = value[i]
        if (c == '\\' && i + 1 < value.length) {
            when (val next = value[i + 1]) {
                'n', 'N' -> sb.append('\n')
                else -> sb.append(next)
            }
            i += 2
        } else {
            sb.append(c)
            i += 1
        }
    }
    return sb.toString()
}

/** Finds [key]'s raw (still-escaped) value in a "KEY:value;KEY:value;;" body -- the MeCard/WIFI grammar. */
internal fun fieldValue(body: String, key: String): String? = fieldValues(body, key).firstOrNull()

/** All of [key]'s raw (still-escaped) values in a "KEY:value;KEY:value;;" body, in order. */
internal fun fieldValues(body: String, key: String): List<String> =
    splitUnescaped(body, ';').mapNotNull { field ->
        val colon = unescapedIndexOf(field, ':')
        if (colon == -1) return@mapNotNull null
        if (field.substring(0, colon).equals(key, ignoreCase = true)) field.substring(colon + 1) else null
    }
