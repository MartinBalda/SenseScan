package com.sensescan.ui

import android.view.View

/**
 * The "Details" card of a result, for [ScanActivity] and [ImageScanActivity]: the lines, under a
 * heading that folds them ([toggle]), and the hint that the product lookup is off, with its way to
 * Settings. The card is there only when it has something to show. It never announces anything.
 */
internal class ResultDetailsCard(
    private val toggle: DetailsToggle,
    private val lines: ResultDetailViews,
    private val lookupOffHint: View,
    private val lookupOffSettingsButton: View,
    onOpenSettings: () -> Unit,
) {
    private var isEmpty = true

    /** Whether the hint shows: a product code was read with the lookup switch off and nothing saved for it. */
    var showsLookupOff = false
        set(shown) {
            field = shown
            val visibility = if (shown) View.VISIBLE else View.GONE
            lookupOffHint.visibility = visibility
            lookupOffSettingsButton.visibility = visibility
            showOrHide()
        }

    init {
        toggle.bind()
        lookupOffSettingsButton.setOnClickListener { onOpenSettings() }
    }

    fun show(details: ResultDetailLines) {
        isEmpty = details.all.isEmpty()
        lines.show(details)
        showOrHide()
    }

    /** Folds or unfolds it again as stored, for a screen that was away while the other one changed it. */
    fun refresh() = toggle.refresh()

    private fun showOrHide() = toggle.show(!isEmpty || showsLookupOff)
}
