package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.wording.ResultWording

/**
 * A result's "Details" lines in the three parts the screens show in this order: [identity] (the format and the code number: what the code is), then [lookup] (the
 * product lookup's lines, or its one status line), then [rest] (expiry, batch and every other
 * field). The personal-label buttons and their confirmation sit between [lookup] and [rest] on
 * screen; they are views, not lines.
 *
 * [all] is the order Copy uses, the same as on screen.
 */
data class ResultDetailLines(
    val identity: List<String> = emptyList(),
    val lookup: List<String> = emptyList(),
    val rest: List<String> = emptyList(),
) {
    val all: List<String> get() = identity + lookup + rest

    /** The same details with [lines] in place of the previous lookup lines. */
    fun withLookup(lines: List<String>): ResultDetailLines = copy(lookup = lines)

    companion object {
        /** [lines] (no lookup yet) split after the first [identityCount] lines; a count past the end clamps. */
        fun split(lines: List<String>, identityCount: Int): ResultDetailLines = restore(lines, identityCount, lookupCount = 0)

        /**
         * The flat [lines] a rotation saved ([all]) back into their three parts: the first
         * [identityCount] identify the code, the next [lookupCount] are the lookup's, the rest
         * follow. Counts past the end clamp instead of failing, as a bundle is untrusted input.
         */
        fun restore(lines: List<String>, identityCount: Int, lookupCount: Int): ResultDetailLines {
            val identityEnd = identityCount.coerceIn(0, lines.size)
            val lookupEnd = (identityEnd + lookupCount.coerceAtLeast(0)).coerceIn(identityEnd, lines.size)
            return ResultDetailLines(
                identity = lines.subList(0, identityEnd),
                lookup = lines.subList(identityEnd, lookupEnd),
                rest = lines.subList(lookupEnd, lines.size),
            )
        }
    }
}

/**
 * [detailLinesFor] split into [ResultDetailLines]: the identity is the Format line plus, for a
 * product number or a GS1 product, the line that carries the code.
 */
fun resultDetailLinesFor(
    wording: ResultWording,
    content: ScannedContent,
    format: BarcodeFormat?,
    opensIn: String? = null,
): ResultDetailLines = ResultDetailLines.split(detailLinesFor(wording, content, format, opensIn), identityLineCountFor(content))

/** The Format line, plus the one line that carries the code for the kinds a product lookup applies to. */
fun identityLineCountFor(content: ScannedContent): Int = when (content) {
    is ScannedContent.ProductNumber, is ScannedContent.Gs1Product -> 2
    else -> 1
}
