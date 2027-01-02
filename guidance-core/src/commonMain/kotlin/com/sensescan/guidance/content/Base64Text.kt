package com.sensescan.guidance.content

private const val STANDARD_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
private const val URL_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

/**
 * The bytes [text] encodes in Base64, decoded by the rules of the JDK's `Base64.getDecoder()` (or
 * `getUrlDecoder()` when [urlSafe]), or null where those decoders throw `IllegalArgumentException`:
 * - only the decoder's own alphabet, no whitespace, line breaks or the other alphabet's `+/` or `-_`;
 * - padding is optional, but when present it must be complete (`"QQ=="`, never `"QQ="`) and end the text;
 * - a single dangling character is refused, and unused trailing bits are ignored (`"QR=="` is `"A"`).
 * Kotlin's own `kotlin.io.encoding.Base64` differs on several of these, so this mirrors the JDK instead.
 */
internal fun base64DecodeOrNull(text: String, urlSafe: Boolean): ByteArray? {
    if (text.isEmpty()) return ByteArray(0)
    if (text.length < 2) return null
    val alphabet = if (urlSafe) URL_ALPHABET else STANDARD_ALPHABET
    val output = ByteArray(text.length / 4 * 3 + 3)
    var size = 0
    var bits = 0
    var shift = 18
    var index = 0
    while (index < text.length) {
        val char = text[index++]
        val value = alphabet.indexOf(char)
        if (value < 0) {
            if (char != '=') return null
            // "=" alone or "xx=" without its second "=" is a wrong ending; "x=" fails below as a dangling unit.
            if (shift == 18 || shift == 6 && (index == text.length || text[index++] != '=')) return null
            break
        }
        bits = bits or (value shl shift)
        shift -= 6
        if (shift < 0) {
            output[size++] = (bits shr 16).toByte()
            output[size++] = (bits shr 8).toByte()
            output[size++] = bits.toByte()
            shift = 18
            bits = 0
        }
    }
    when (shift) {
        6 -> output[size++] = (bits shr 16).toByte()

        0 -> {
            output[size++] = (bits shr 16).toByte()
            output[size++] = (bits shr 8).toByte()
        }

        12 -> return null
    }
    // Anything after the padding is refused.
    if (index < text.length) return null
    return output.copyOf(size)
}
