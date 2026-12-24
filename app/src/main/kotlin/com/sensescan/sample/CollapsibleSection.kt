package com.sensescan.sample

import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.sensescan.ui.R as UiR

/**
 * A section [heading] that shows or hides the [region] under it, collapsed until tapped. It behaves like the result's «Detalles» toggle in `:ui-android`, which is internal there:
 * it stays an accessibility heading, is read as a button with a spoken "expanded" or "collapsed" state,
 * offers no EXPAND/COLLAPSE action (TalkBack would say the state twice), and changes only visibility and
 * the chevron, so TalkBack's focus stays on the heading.
 */
internal class CollapsibleSection(private val heading: TextView, private val region: View) {
    private var expanded = false

    fun bind() {
        ViewCompat.setAccessibilityHeading(heading, true)
        heading.isClickable = true
        heading.isFocusable = true
        heading.setOnClickListener { set(!expanded) }
        ViewCompat.setAccessibilityDelegate(
            heading,
            object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                }
            },
        )
        set(false)
    }

    private fun set(value: Boolean) {
        expanded = value
        region.visibility = if (value) View.VISIBLE else View.GONE
        val context = heading.context
        ViewCompat.setStateDescription(
            heading,
            context.getString(if (value) UiR.string.sensescan_details_expanded else UiR.string.sensescan_details_collapsed),
        )
        heading.setCompoundDrawablesRelativeWithIntrinsicBounds(
            UiR.drawable.sensescan_ic_info,
            0,
            if (value) UiR.drawable.sensescan_ic_expand_less else UiR.drawable.sensescan_ic_expand_more,
            0,
        )
    }
}
