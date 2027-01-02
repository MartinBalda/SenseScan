package com.sensescan.ui

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * What the result screens show under "Details", whatever container it sits in: the identity
 * lines (format, code), the lookup lines and the rest, top to bottom.
 */
internal fun ScanActivity.shownDetailViews(): List<TextView> =
    viewsIn(R.id.resultIdentity, R.id.resultLookup, R.id.resultMoreDetails)

internal fun ImageScanActivity.shownDetailViews(): List<TextView> =
    viewsIn(R.id.imageScanIdentity, R.id.imageScanLookup, R.id.imageScanMoreDetails)

internal fun ScanActivity.shownDetailLines(): List<String> = shownDetailViews().map { it.text.toString() }

internal fun ImageScanActivity.shownDetailLines(): List<String> = shownDetailViews().map { it.text.toString() }

private fun Activity.viewsIn(vararg containerIds: Int): List<TextView> = containerIds.flatMap { id ->
    val container = findViewById<LinearLayout>(id)
    (0 until container.childCount).map { container.getChildAt(it) as TextView }
}

/**
 * The text of every visible text view and button on the screen, in the order TalkBack walks
 * them (the view tree's own order: this screen sets no traversal overrides).
 */
internal fun Activity.readingOrder(): List<String> {
    val texts = mutableListOf<String>()

    fun walk(view: View) {
        if (view.visibility != View.VISIBLE) return
        when (view) {
            is ViewGroup -> (0 until view.childCount).forEach { walk(view.getChildAt(it)) }
            is TextView -> view.text.toString().takeIf { it.isNotEmpty() }?.let(texts::add)
        }
    }
    walk(findViewById(android.R.id.content))
    return texts
}

/** The part of [this] from [from] to [to], both included. */
internal fun List<String>.between(from: String, to: String): List<String> {
    val start = indexOf(from)
    val end = indexOf(to)
    check(start >= 0 && end >= start) { "expected '$from' before '$to' in $this" }
    return subList(start, end + 1)
}

/** The buttons shown inside [this], in view-tree order, nested containers included; hidden ones are left out. */
internal fun View.shownButtons(): List<android.widget.Button> {
    if (visibility != View.VISIBLE) return emptyList()
    return (if (this is android.widget.Button) listOf(this) else emptyList()) +
        if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).shownButtons() } else emptyList()
}
