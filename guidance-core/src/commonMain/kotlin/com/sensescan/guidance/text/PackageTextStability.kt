package com.sensescan.guidance.text

/**
 * Decides when live camera text has settled: the same top lines in two analyses in a row, or,
 * for text that keeps changing, the [MAX_ANALYSES]th non-empty analysis. An empty analysis
 * forgets the previous one. The text compared is never logged. Shared by Android and the
 * iPhone.
 */
class PackageTextStability {

    private var previous: List<String>? = null
    private var analyses = 0

    /** Feeds one analysis; returns the lines to show when the text is stable, else null. */
    fun feed(lines: List<RecognizedLine>): List<RecognizedLine>? {
        if (lines.isEmpty()) {
            previous = null
            analyses = 0
            return null
        }
        analyses++
        val top = lines.take(TOP_LINES).map { it.text.trim().lowercase() }
        val stable = top == previous || analyses >= MAX_ANALYSES
        previous = top
        return lines.takeIf { stable }
    }

    fun reset() {
        previous = null
        analyses = 0
    }

    companion object {
        const val TOP_LINES = 3
        const val MAX_ANALYSES = 6
    }
}
