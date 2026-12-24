package com.sensescan.guidance.content

private const val MIN_ENCODED_LENGTH = 32
private const val MIN_JWT_SEGMENT_LENGTH = 8
private const val MAX_KEY_GROUP_LENGTH = 8

/**
 * True when plain [text] looks like opaque encoded data (a login token, a hash, a JWT)
 * rather than something a person wrote, so the result can say so instead of dictating
 * it letter by letter. Conservative on purpose: a false positive would hide real text,
 * a false negative only speaks the value as before.
 *
 * All of these must hold:
 * - at least 32 characters, and no whitespace;
 * - only the base64, base64url and hex alphabet (`A-Z a-z 0-9 + / = - _`), so any accented
 *   letter or other symbol means real text;
 * - both a letter and a digit, so a long word or a number is never encoded;
 * - dots only in the JWT shape: exactly two, splitting three segments of 8+ characters
 *   without `/` or `+`, so an address such as `www.example.com/path` is never encoded;
 * - if it has dashes, at least one group between them longer than 8 characters, so a
 *   license key such as `AB12C-DE34F-GH56J-KL78M-NP90Q-RS12T` is never encoded.
 */
fun looksLikeEncodedData(text: String): Boolean {
    if (text.length < MIN_ENCODED_LENGTH) return false
    if (!text.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it in "+/=-_." }) return false
    if (text.none { it in 'A'..'Z' || it in 'a'..'z' } || text.none { it in '0'..'9' }) return false
    if ('.' in text && !isJwtShaped(text)) return false
    if ('-' in text && text.split('-', '.').all { it.length <= MAX_KEY_GROUP_LENGTH }) return false
    return true
}

private fun isJwtShaped(text: String): Boolean {
    val segments = text.split('.')
    return segments.size == 3 &&
        segments.all { it.length >= MIN_JWT_SEGMENT_LENGTH && '/' !in it && '+' !in it }
}
