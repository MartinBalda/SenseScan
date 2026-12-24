package com.sensescan.feedback.speech

import android.speech.tts.Voice
import java.util.Locale

/**
 * Whether this voice speaks [locale]'s language, whatever its country. Compared by ISO
 * 639-2 code, so a voice reported with three-letter codes, as Samsung's engine does
 * (`spa_MEX`), matches a two-letter locale (`es`). A code the platform cannot map is
 * compared as it is.
 */
fun Voice.speaksLanguageOf(locale: Locale): Boolean {
    val own = this.locale ?: return false
    return own.threeLetterLanguage() == locale.threeLetterLanguage()
}

private fun Locale.threeLetterLanguage(): String = runCatching { isO3Language }.getOrNull() ?: language
