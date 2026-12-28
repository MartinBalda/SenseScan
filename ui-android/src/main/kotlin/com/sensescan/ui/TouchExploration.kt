package com.sensescan.ui

import android.content.Context
import android.view.accessibility.AccessibilityManager

/** Whether a screen reader such as TalkBack is reading the screen, so the app's own voice stays quiet. */
internal fun Context.isTouchExplorationOn(): Boolean {
    val manager = getSystemService(AccessibilityManager::class.java)
    return manager.isEnabled && manager.isTouchExplorationEnabled
}
