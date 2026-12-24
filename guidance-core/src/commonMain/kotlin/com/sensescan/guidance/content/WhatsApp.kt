package com.sensescan.guidance.content

/**
 * The digits `https://wa.me/<digits>` needs for [phone] -- everything but the digits
 * is stripped (spaces, `+`, parentheses, dashes), a leading country code is kept
 * exactly as scanned (never guessed at or normalised), and null is returned when
 * fewer than six digits remain, since that is too short to plausibly be a real
 * phone number.
 */
fun whatsAppDigitsOf(phone: String): String? {
    val digits = phone.filter { it.isDigit() }
    return digits.takeIf { it.length >= 6 }
}
