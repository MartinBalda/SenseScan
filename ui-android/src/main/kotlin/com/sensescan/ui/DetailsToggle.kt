package com.sensescan.ui

import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat

/**
 * The "Details" heading as the toggle of the [region] under it. It stays an accessibility
 * heading, is announced as a button with a spoken "expanded" or "collapsed" state (no role
 * description, so the role is said once). It offers no EXPAND/COLLAPSE accessibility action:
 * TalkBack derives its own state word from those actions, so with both it said the state twice
 * (tester report). A double tap toggles it. The state lives in [store]: it is read at [bind], so a new screen or a rotation shows
 * the person's last choice, and written on every toggle. Toggling changes only the region's
 * visibility and the chevron: it rebuilds nothing, so TalkBack's focus stays on the toggle.
 */
internal class DetailsToggle(
    private val toggle: TextView,
    private val region: View,
    private val card: View,
    private val store: DetailsExpandedStore,
) {
    private var expanded = true

    fun bind() {
        ViewCompat.setAccessibilityHeading(toggle, true)
        toggle.isClickable = true
        toggle.isFocusable = true
        toggle.setOnClickListener { set(!expanded, remember = true) }
        ViewCompat.setAccessibilityDelegate(
            toggle,
            object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                }
            },
        )
        refresh()
    }

    /** Shows or hides the toggle and the card around it together: the card is there exactly when the toggle is. */
    fun show(visible: Boolean) {
        val visibility = if (visible) View.VISIBLE else View.GONE
        toggle.visibility = visibility
        card.visibility = visibility
    }

    /** Shows the stored choice again, for a screen that was away while the other one changed it. */
    fun refresh() = set(store.isExpanded(), remember = false)

    private fun set(value: Boolean, remember: Boolean) {
        expanded = value
        if (remember) store.setExpanded(value)
        region.visibility = if (value) View.VISIBLE else View.GONE
        val context = toggle.context
        ViewCompat.setStateDescription(
            toggle,
            context.getString(if (value) R.string.sensescan_details_expanded else R.string.sensescan_details_collapsed),
        )
        toggle.setCompoundDrawablesRelativeWithIntrinsicBounds(
            R.drawable.sensescan_ic_info,
            0,
            if (value) R.drawable.sensescan_ic_expand_less else R.drawable.sensescan_ic_expand_more,
            0,
        )
    }
}
