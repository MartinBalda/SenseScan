package com.sensescan.sample

import android.view.View
import android.widget.TextView

/**
 * Shows [text] on this line, or hides the line while [text] is empty, so an empty last result
 * or status line leaves no blank gap on the home scan card.
 */
internal fun TextView.showLine(text: CharSequence) {
    this.text = text
    visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
}

/**
 * [showLine], then announces [text]. The line is shown first on purpose: Android drops an
 * announcement sent from a view that is not shown, so announcing a still-hidden line would
 * be silent.
 */
internal fun TextView.showAndAnnounce(text: CharSequence) {
    showLine(text)
    announceForAccessibility(text)
}
