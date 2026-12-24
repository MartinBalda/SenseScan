package com.sensescan.ui

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo

/**
 * With TalkBack on, puts its accessibility focus on [heading] when a screen opens; otherwise
 * it starts on the toolbar's "Navigate up" button. Call it at the end of `onCreate`.
 *
 * First creation only ([savedInstanceState] is null): a rotation or a return from another
 * screen must not move the person's place. Sighted users need no move, so touch exploration
 * must be on. Posted twice, as in ScanActivity: a focus taken at attach time is dropped by
 * the first window pass (seen in the Robolectric tests, not measured on a device).
 */
fun Activity.focusHeadingOnFirstEntry(heading: View, savedInstanceState: Bundle?) {
    if (savedInstanceState != null) return
    val manager = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    if (!(manager.isEnabled && manager.isTouchExplorationEnabled)) return
    heading.post {
        heading.post { heading.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }
    }
}
