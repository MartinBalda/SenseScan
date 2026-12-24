package com.sensescan.guidance.content

/**
 * What hidden characters a scanned text carries: [INVISIBLE] characters take no
 * space on screen and are skipped by a screen reader; [DIRECTION] characters reorder what is shown and can
 * disguise a link or a file name (`invoice‮txt.exe` shows as `invoiceexe.txt`).
 */
enum class HiddenCharacters { INVISIBLE, DIRECTION }

/** True for a character that changes the reading direction (bidirectional marks, embeddings, overrides and isolates). */
fun isDirectionCharacter(c: Char): Boolean = c == '‎' || c == '‏' || c == '؜' || c in '‪'..'‮' || c in '⁦'..'⁩'

/** True for a character that is invisible on screen (zero-width spaces and joiners, word joiners, BOM, soft hyphen, Mongolian vowel separator). */
fun isInvisibleCharacter(c: Char): Boolean = c in '​'..'‍' || c in '⁠'..'⁤' || c == '﻿' || c == '­' || c == '᠎'

/** The strongest kind of hidden character in [text] ([HiddenCharacters.DIRECTION] wins), or null when there is none. */
fun hiddenCharactersIn(text: String): HiddenCharacters? = when {
    text.any(::isDirectionCharacter) -> HiddenCharacters.DIRECTION
    text.any(::isInvisibleCharacter) -> HiddenCharacters.INVISIBLE
    else -> null
}
