package com.sensescan.ui

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Keeps a screen's content clear of the status bar, the navigation bar and the display
 * cutout.
 *
 * From targetSdk 35 Android draws every app edge to edge, and at 36 there is no opt-out;
 * these screens also run inside host apps with the host's own targetSdk. So each screen
 * opts in to edge to edge itself ([enableEdgeToEdge], which behaves the same on every API
 * level and picks light or dark bar icons from the night mode) and pads the root view
 * `setContentView` installed by the system bars and the cutout. The padding is added to
 * whatever padding that view already had, and a `ScrollView` root keeps scrolling its
 * content inside the padded area, so the last control can always be scrolled clear of the
 * navigation bar.
 *
 * Call it right after `setContentView`.
 */
fun ComponentActivity.applySystemBarInsets() {
    enableEdgeToEdge()
    val root: View = findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
    val left = root.paddingLeft
    val top = root.paddingTop
    val right = root.paddingRight
    val bottom = root.paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(root) { view, windowInsets ->
        val bars = windowInsets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
        )
        view.setPadding(left + bars.left, top + bars.top, right + bars.right, bottom + bars.bottom)
        // Children of the padded root have nothing left to avoid.
        WindowInsetsCompat.Builder(windowInsets)
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.NONE)
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.NONE)
            .build()
    }
    ViewCompat.requestApplyInsets(root)
}
