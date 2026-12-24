package com.sensescan.guidance.content

/** GS1's own group separator, the FNC1-encoded character that ends a variable-length AI field. */
internal const val GS_CHAR = '\u001D'

/**
 * GS1 General Specifications "character set 82": digits, upper and lower case Latin
 * letters, and twenty punctuation symbols -- 10 + 26 + 26 + 20 = 82. This is the
 * encodable set for a batch/lot (AI 10) or serial number (AI 21) field; a scanned value
 * outside it is exactly the kind of corrupted or hostile input this feature must never
 * repair or guess at.
 */
private val GS1_SET_82_SYMBOLS = setOf(
    '!', '"', '%', '&', '\'', '(', ')', '*', '+', ',', '-', '.', '/', ':', ';', '<', '=', '>', '?', '_',
)

internal fun isGs1Set82Char(c: Char): Boolean =
    c in '0'..'9' || c in 'A'..'Z' || c in 'a'..'z' || c in GS1_SET_82_SYMBOLS

/** Whether [value] is a legal batch/serial field: 1 to 20 characters, every one from character set 82. */
internal fun isValidGs1Field(value: String): Boolean = value.length in 1..20 && value.all(::isGs1Set82Char)

/**
 * Percent-decodes a GS1 Digital Link path segment or query value, or null on any malformed
 * escape. Deliberately not the JDK's `URLDecoder`: that decoder also turns a literal `+`
 * into a space, which is wrong for a URI path/query component and would corrupt a batch or
 * serial value that legitimately contains `+` (character set 82 includes it). Only `%XX`
 * escapes are decoded here, as bytes, then interpreted as UTF-8; everything else passes
 * through unchanged (raw non-ASCII text, including characters outside the BMP, is encoded to
 * UTF-8 by code point; a lone surrogate returns null; the escape digits are ASCII hex only,
 * never fullwidth or other Unicode digits). A byte sequence that is not valid UTF-8 (a lone continuation byte,
 * an overlong encoding, ...) returns null rather than silently substituting a
 * replacement character -- the decode asks for an error on any invalid
 * sequence (`throwOnInvalidSequence`).
 */
fun percentDecodeOrNull(value: String): String? {
    val bytes = ArrayList<Byte>(value.length)
    var i = 0
    while (i < value.length) {
        val c = value[i]
        if (c == '%') {
            if (i + 2 >= value.length) return null
            val hex = value.substring(i + 1, i + 3)
            val byte = hex.toIntOrNull(16)?.takeIf { hex.all { h -> h in '0'..'9' || h in 'a'..'f' || h in 'A'..'F' } } ?: return null
            bytes.add(byte.toByte())
            i += 3
        } else {
            // Raw text is encoded by code point: encoding a surrogate half alone would give "?".
            // A lone surrogate is not text at all, so it is rejected like any other bad input.
            val length = if (c.isHighSurrogate() && i + 1 < value.length && value[i + 1].isLowSurrogate()) 2 else 1
            if (length == 1 && c.isSurrogate()) return null
            for (b in value.substring(i, i + length).encodeToByteArray()) bytes.add(b)
            i += length
        }
    }
    return try {
        bytes.toByteArray().decodeToString(throwOnInvalidSequence = true)
    } catch (error: CharacterCodingException) {
        null
    }
}
