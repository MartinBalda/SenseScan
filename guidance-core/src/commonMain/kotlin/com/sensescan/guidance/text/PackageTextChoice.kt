package com.sensescan.guidance.text

import com.sensescan.guidance.wording.PackageTextKeys
import com.sensescan.guidance.wording.PhraseKey

/**
 * The name made from the package text lines the person checked: the checked [lines] in list
 * order, each trimmed, blank ones left out, joined with one space; null when none is left.
 */
fun packageTextName(lines: List<String>, checked: Set<Int>): String? {
    val chosen = lines.indices
        .filter { it in checked }
        .map { lines[it].trim() }
        .filter { it.isNotEmpty() }
    return if (chosen.isEmpty()) null else chosen.joinToString(" ")
}

/** What to tell the person so the text faces the camera upright; null when it already does. */
fun packageTextHintKey(orientation: TextOrientation): PhraseKey? = when (orientation) {
    TextOrientation.UPRIGHT -> null
    TextOrientation.UPSIDE_DOWN -> PackageTextKeys.upsideDown
    TextOrientation.QUARTER_TURN_RIGHT -> PackageTextKeys.turnClockwise
    TextOrientation.QUARTER_TURN_LEFT -> PackageTextKeys.turnCounterclockwise
}
