package com.sensescan.guidance.content

private val IBAN_SHAPE = Regex("""[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}""")

/**
 * Whether [iban] (compact: no spaces, upper case) is a well-formed IBAN with a correct ISO 7064
 * mod 97-10 check. It proves the number is not mistyped or damaged, not that the account exists.
 */
fun isValidIban(iban: String): Boolean {
    if (!IBAN_SHAPE.matches(iban)) return false
    return passesIso7064Mod97(iban)
}

/** [iban] in groups of four characters ("DE89 3704 ..."), the way it is printed and read aloud. */
fun formatIban(iban: String): String = iban.chunked(4).joinToString(" ")
