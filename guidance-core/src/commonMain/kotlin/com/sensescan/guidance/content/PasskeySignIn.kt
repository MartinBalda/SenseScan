package com.sensescan.guidance.content

private const val FIDO_PREFIX = "FIDO:/"

/**
 * The QR a computer shows to sign in with a passkey from a phone (FIDO hybrid transport):
 * `FIDO:/` in any case, then only digits, which encode a one-time key exchange. Null for
 * anything else. Nothing of the digits is read.
 */
fun parsePasskeySignIn(text: String): ScannedContent.PasskeySignIn? {
    val trimmed = text.trim()
    if (!trimmed.startsWith(FIDO_PREFIX, ignoreCase = true)) return null
    val digits = trimmed.substring(FIDO_PREFIX.length)
    return ScannedContent.PasskeySignIn.takeIf { digits.isNotEmpty() && digits.all { it in '0'..'9' } }
}
