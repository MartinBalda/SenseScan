package com.sensescan.guidance.content

/** A value of a flat JSON object: a string, or a number kept as its exact source text. */
internal sealed interface JsonScalar {
    data class Str(val value: String) : JsonScalar

    data class Num(val text: String) : JsonScalar
}

private const val MAX_FLAT_JSON_LENGTH = 4096
private val JSON_NUMBER = Regex("""-?(0|[1-9][0-9]*)(\.[0-9]+)?([eE][+-]?[0-9]+)?""")

/**
 * Parses [text] as one JSON object whose values are only strings and numbers (no nesting, no
 * `true`/`false`/`null`), or null on any doubt: bad syntax, trailing text, a repeated key, a
 * bad escape, or more than [MAX_FLAT_JSON_LENGTH] characters. Pure and total: it never throws
 * on hostile input. Numbers are kept as text so a caller can apply its own strict rule.
 */
internal fun parseFlatJsonObject(text: String): Map<String, JsonScalar>? {
    if (text.length > MAX_FLAT_JSON_LENGTH) return null
    var index = 0

    fun skipSpace() {
        while (index < text.length && text[index] in " \t\r\n") index++
    }

    fun string(): String? {
        if (index >= text.length || text[index] != '"') return null
        index++
        val out = StringBuilder()
        while (index < text.length) {
            val char = text[index++]
            when {
                char == '"' -> return out.toString()

                char < ' ' -> return null

                char != '\\' -> out.append(char)

                index >= text.length -> return null

                else -> when (val escaped = text[index++]) {
                    '"', '\\', '/' -> out.append(escaped)

                    'b' -> out.append('\b')

                    'f' -> out.append('\u000C')

                    'n' -> out.append('\n')

                    'r' -> out.append('\r')

                    't' -> out.append('\t')

                    'u' -> {
                        if (index + 4 > text.length) return null
                        val digits = text.substring(index, index + 4)
                        // Exactly four ASCII hex digits: toIntOrNull alone accepts a sign and Unicode digits.
                        if (!digits.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
                        val code = digits.toInt(16)
                        out.append(code.toChar())
                        index += 4
                    }

                    else -> return null
                }
            }
        }
        return null
    }

    skipSpace()
    if (index >= text.length || text[index] != '{') return null
    index++
    val result = LinkedHashMap<String, JsonScalar>()
    skipSpace()
    if (index < text.length && text[index] == '}') {
        index++
    } else {
        while (true) {
            skipSpace()
            val key = string() ?: return null
            skipSpace()
            if (index >= text.length || text[index] != ':') return null
            index++
            skipSpace()
            val value: JsonScalar = if (index < text.length && text[index] == '"') {
                JsonScalar.Str(string() ?: return null)
            } else {
                val match = JSON_NUMBER.matchAt(text, index) ?: return null
                index = match.range.last + 1
                JsonScalar.Num(match.value)
            }
            if (result.put(key, value) != null) return null
            skipSpace()
            if (index >= text.length) return null
            val separator = text[index++]
            if (separator == '}') break
            if (separator != ',') return null
        }
    }
    skipSpace()
    return if (index == text.length) result else null
}
