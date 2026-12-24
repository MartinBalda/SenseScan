package com.sensescan.guidance.text

/**
 * One line of text recognized on a package. [height] is the line's height in pixels, the proxy
 * for font size; [top] and [left] place it in the image; [confidence] is the recognizer's own
 * score when it gives one; [angle] is the line's own rotation in degrees, clockwise positive, on the upright
 * picture (the scanner module corrects ML Kit's sensor-frame angle by the rotation given to it) (null when unknown, see [orientationFromAngles]). The text is never logged anywhere.
 */
data class RecognizedLine(
    val text: String,
    val height: Int,
    val top: Int,
    val left: Int,
    val confidence: Float? = null,
    val angle: Float? = null,
)

/** The most lines listed to the user: more than that is noise on a package. */
const val MAX_PACKAGE_LINES = 30

private val WHITESPACE_RUN = Regex("""\s+""")

/**
 * Orders recognized [lines] for the "package text" list: largest first (the brand and product
 * name are printed biggest), ties top to bottom then left to right. Whitespace is trimmed and
 * collapsed, lines with no letter or digit (blank, punctuation only) are dropped, exact
 * duplicates are merged into their largest occurrence, and at most [maxLines] are returned.
 */
fun orderPackageLines(lines: List<RecognizedLine>, maxLines: Int = MAX_PACKAGE_LINES): List<RecognizedLine> {
    val bySize = compareByDescending<RecognizedLine> { it.height }.thenBy { it.top }.thenBy { it.left }
    val seen = HashSet<String>()
    return lines
        .map { it.copy(text = it.text.trim().replace(WHITESPACE_RUN, " ")) }
        .filter { line -> line.text.any { it.isLetterOrDigit() } }
        .sortedWith(bySize)
        .filter { seen.add(it.text) }
        .take(maxLines)
}
