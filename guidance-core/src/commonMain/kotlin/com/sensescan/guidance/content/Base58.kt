package com.sensescan.guidance.content

private const val BASE58 = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"

/**
 * The bytes [text] encodes in Base58 (leading '1's are zero bytes, the rest a big-endian number without
 * leading zero bytes), or null when [text] is empty, longer than 120 characters or has a character that is
 * not Base58.
 */
internal fun base58Decode(text: String): ByteArray? {
    if (text.isEmpty() || text.length > 120) return null
    // Base-256 digits of the number, least significant first; 58^n always fits in n bytes.
    val number = IntArray(text.length)
    var length = 0
    for (char in text) {
        var carry = BASE58.indexOf(char)
        if (carry < 0) return null
        for (index in 0 until length) {
            carry += number[index] * 58
            number[index] = carry and 0xFF
            carry = carry shr 8
        }
        while (carry > 0) {
            number[length++] = carry and 0xFF
            carry = carry shr 8
        }
    }
    val leadingZeros = text.takeWhile { it == '1' }.length
    return ByteArray(leadingZeros + length) { index ->
        if (index < leadingZeros) 0 else number[length - 1 - (index - leadingZeros)].toByte()
    }
}
