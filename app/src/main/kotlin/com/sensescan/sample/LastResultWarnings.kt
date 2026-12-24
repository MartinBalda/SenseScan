package com.sensescan.sample

import android.content.Context
import com.sensescan.ui.ScanDni
import com.sensescan.ui.ScanResult
import com.sensescan.ui.ScanWarning
import com.sensescan.ui.personDisplayName

/**
 * [text] followed by one line per [warnings] entry, each shaped by [warningLine] (for
 * example "Warning: <message>"). Unchanged when there are no warnings, so a result
 * without any keeps showing exactly what it showed before.
 */
internal fun lastResultWithWarnings(text: String, warnings: List<ScanWarning>, warningLine: (String) -> String): String =
    (listOf(text) + warnings.map { warningLine(it.message) }).joinToString("\n")

/**
 * The "last result" line for [result], ended as a sentence ([endSentence]). A DNI shows its type and the holder's names ([dniLine]),
 * never its numbers, because this line stays visible on the home screen. Anything else shows
 * its description ([descriptionLine]) or, without one, its format and value ([labelLine]).
 */
internal fun lastResultTextFor(
    result: ScanResult,
    dniLine: (ScanDni) -> String,
    descriptionLine: (String) -> String,
    labelLine: (String, String) -> String,
): String = when {
    result.dni != null -> dniLine(result.dni!!)
    result.description != null -> descriptionLine(result.description!!)
    else -> labelLine(result.formatName, result.value)
}.let(::endSentence)

/**
 * [text] ending in a period, so TalkBack pauses after it as after any sentence. A text that already ends in a period, question mark, exclamation mark or
 * ellipsis is left alone, so no sign is ever doubled.
 */
internal fun endSentence(text: String): String =
    if (text.trimEnd().lastOrNull() in setOf('.', '?', '!', '…')) text else text.trimEnd() + "."

/** [lastResultTextFor] with the app's own strings, in [context]'s language. */
internal fun lastResultText(context: Context, result: ScanResult): String = lastResultTextFor(
    result,
    dniLine = { context.getString(R.string.last_result_dni, personDisplayName(it.surnames), personDisplayName(it.givenNames)) },
    descriptionLine = { context.getString(R.string.last_result_description, it) },
    labelLine = { format, value -> context.getString(R.string.last_result_label, format, value) },
)
