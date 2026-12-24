package com.sensescan.guidance.result

/**
 * [word] in lower case with a capital letter at its start and after any of [starters]
 * ("ENALAPRIL" -> "Enalapril", "MARIE-CLAIRE" -> "Marie-Claire" with `-` as a starter).
 * A screen reader may spell a word in capitals letter by letter, so names read in capitals
 * are shown and spoken this way.
 */
fun capitalizedWord(word: String, starters: String): String {
    val out = StringBuilder(word.length)
    var capitalizeNext = true
    for (char in word.lowercase()) {
        out.append(if (capitalizeNext && char.isLetter()) char.uppercaseChar() else char)
        capitalizeNext = char in starters || (capitalizeNext && !char.isLetter())
    }
    return out.toString()
}

/**
 * A person's name as read from an identity document, for the screen and the voice. A name
 * written all in capitals ("ANA PÉREZ") gets a capital letter at the start of each word ("Ana
 * Pérez"), also after a hyphen or an apostrophe ("O'Brien"), since a screen reader may spell an
 * all-capital word letter by letter. A name with any lower-case letter is kept as written. Only
 * the display changes: the value a host app receives stays as read.
 */
fun personDisplayName(raw: String): String {
    if (raw.any { it.isLowerCase() } || raw.none { it.isLetter() }) return raw
    return raw.split(' ').joinToString(" ") { capitalizedWord(it, NAME_WORD_STARTERS) }
}

private const val NAME_WORD_STARTERS = "-'"
