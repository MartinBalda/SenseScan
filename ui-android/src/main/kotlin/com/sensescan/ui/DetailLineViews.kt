package com.sensescan.ui

import android.util.TypedValue
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Fills this [LinearLayout] with one plain [TextView] per line in [lines] -- the on-screen half of the "every field on its own line" decision (see [detailLinesFor]). Each line is an ordinary, unmodified `TextView`, exactly like
 * [ScanActivity]'s `decodedValueText` and [ImageScanActivity]'s `outcomeText`, so
 * TalkBack reaches it as its own stop when the user swipes into this part of the
 * screen. Text size matches those two views (18sp) so a detail line reads like the
 * rest of the screen rather than a visually distinct block; text color is left to the
 * theme default both already use.
 *
 * Selectable, so the person can copy part of a line; "Copy" on the result screens copies all of them (see [copyableResultText]).
 *
 * Never a live region and never announced on its own: speech already happened (the one
 * short sentence [contentDescriptionFor] builds), and this container is reached only by
 * swiping, well after that.
 */
internal fun LinearLayout.setDetailLines(lines: List<String>) {
    removeAllViews()
    val topMarginPx = (DETAIL_LINE_SPACING_DP * resources.displayMetrics.density).roundToInt()
    lines.forEach { line ->
        val textView = TextView(context).apply {
            text = line
            setTextIsSelectable(true)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, DETAIL_LINE_TEXT_SIZE_SP)
        }
        val layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = topMarginPx }
        addView(textView, layoutParams)
    }
}

private const val DETAIL_LINE_TEXT_SIZE_SP = 18f
private const val DETAIL_LINE_SPACING_DP = 8
