package com.sensescan.guidance.content

private const val FIDO_PREFIX = "FIDO:/"

/**
 * The QR a computer shows to sign in with a passkey from a phone (FIDO hybrid transport):
 * `FIDO:/` in any case, then only digits, which encode a one-time key exchange. Null for
 * anything else. Nothing of the digits is read.
 */
fun parsePasskeySignIn(text: String): ScannedContent.PasskeySignIn? =
    ScannedContent.PasskeySignIn.takeIf { passkeySignInAddressOf(text) != null }

/**
 * The address the system's own passkey screen takes for the code [text], or null when [text] is
 * not a passkey sign-in code: `FIDO:/` in capitals, since Android matches a scheme exactly as
 * written, and its digits, with nothing else. Read only when the person taps to sign in; never
 * shown, spoken, copied or logged.
 */
fun passkeySignInAddressOf(text: String): String? {
    val trimmed = text.trim()
    if (!trimmed.startsWith(FIDO_PREFIX, ignoreCase = true)) return null
    val digits = trimmed.substring(FIDO_PREFIX.length)
    return if (digits.isNotEmpty() && digits.all { it in '0'..'9' }) FIDO_PREFIX + digits else null
}
