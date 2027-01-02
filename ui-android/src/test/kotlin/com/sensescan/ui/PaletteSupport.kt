package com.sensescan.ui

import android.content.res.ColorStateList
import android.content.res.Resources
import kotlin.math.pow

/**
 * Test support for the SenseScan palette: WCAG 2 contrast computed from resolved colours, so
 * a later palette change cannot silently break a contrast the design depends on.
 */
internal object Contrast {

    private fun channel(value: Int): Double {
        val c = value / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    /** Relative luminance of an opaque colour (the alpha byte is ignored). */
    fun luminance(color: Int): Double =
        0.2126 * channel(color shr 16 and 0xFF) + 0.7152 * channel(color shr 8 and 0xFF) + 0.0722 * channel(color and 0xFF)

    fun ratio(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }
}

/** The colours every SenseScan screen must resolve to in one theme. */
internal data class Palette(
    val window: Int,
    val dialog: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val accent: Int,
    /** Alert dialog button and link labels: the app blue, not the accent. */
    val blueText: Int,
    val buttonFill: Int,
    val buttonLabel: Int,
    val trackOn: Int,
    val trackOff: Int,
    val thumbOn: Int,
    val thumbOff: Int,
) {
    companion object {
        val LIGHT = Palette(
            window = 0xFFF3F7FC.toInt(), dialog = 0xFFFFFFFF.toInt(),
            textPrimary = 0xFF1A1F24.toInt(), textSecondary = 0xFF3D4650.toInt(),
            accent = 0xFFA84E00.toInt(), blueText = 0xFF0B5FA5.toInt(), buttonFill = 0xFF0B5FA5.toInt(), buttonLabel = 0xFFFFFFFF.toInt(),
            trackOn = 0xFF0B5FA5.toInt(), trackOff = 0xFF6B7480.toInt(),
            thumbOn = 0xFFFFFFFF.toInt(), thumbOff = 0xFFFFFFFF.toInt(),
        )
        val DARK = Palette(
            window = 0xFF1E252D.toInt(), dialog = 0xFF2A333D.toInt(),
            textPrimary = 0xFFF1F4F8.toInt(), textSecondary = 0xFFC9D1DA.toInt(),
            accent = 0xFFFFB74D.toInt(), blueText = 0xFF90CAF9.toInt(), buttonFill = 0xFF90CAF9.toInt(), buttonLabel = 0xFF0B1F33.toInt(),
            trackOn = 0xFF90CAF9.toInt(), trackOff = 0xFF8A96A3.toInt(),
            thumbOn = 0xFF0B1F33.toInt(), thumbOff = 0xFF1E252D.toInt(),
        )
    }
}

internal val ENABLED = intArrayOf(android.R.attr.state_enabled)
internal val DISABLED = intArrayOf(-android.R.attr.state_enabled)
internal val ENABLED_CHECKED = intArrayOf(android.R.attr.state_enabled, android.R.attr.state_checked)
internal val ENABLED_UNCHECKED = intArrayOf(android.R.attr.state_enabled, -android.R.attr.state_checked)

internal fun ColorStateList.enabled(): Int = getColorForState(ENABLED, defaultColor)

internal fun ColorStateList.disabled(): Int = getColorForState(DISABLED, defaultColor)

internal fun Resources.Theme.color(attr: Int): Int {
    val a = obtainStyledAttributes(intArrayOf(attr))
    try {
        return a.getColor(0, 0)
    } finally {
        a.recycle()
    }
}

internal fun Resources.Theme.colorList(attr: Int): ColorStateList {
    val a = obtainStyledAttributes(intArrayOf(attr))
    try {
        return checkNotNull(a.getColorStateList(0)) { "attribute $attr is not a colour" }
    } finally {
        a.recycle()
    }
}

/** A dimen by name, so a missing resource fails the test instead of the compilation. */
internal fun Resources.dimenByName(name: String, packageName: String): Float {
    val id = getIdentifier(name, "dimen", packageName)
    check(id != 0) { "missing dimen $name" }
    return getDimension(id)
}

/**
 * Draws this view at the given size (needs Robolectric's native graphics) with its drawable
 * state refreshed, and with the foreground (the focus ring) in its focused state when
 * [focused], so a test can read the real pixels of the fill and the ring.
 */
internal fun android.view.View.renderAt(widthDp: Int, heightDp: Int, focused: Boolean = false): android.graphics.Bitmap {
    val density = resources.displayMetrics.density
    val w = (widthDp * density).toInt()
    val h = (heightDp * density).toInt()
    refreshDrawableState()
    if (focused) foreground.state = intArrayOf(android.R.attr.state_focused, android.R.attr.state_enabled)
    measure(
        android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
        android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY),
    )
    layout(0, 0, w, h)
    val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    draw(android.graphics.Canvas(bitmap))
    return bitmap
}

internal fun android.graphics.Bitmap.pixelAtDp(xDp: Float, yDp: Float, density: Float): Int =
    getPixel((xDp * density).toInt(), (yDp * density).toInt())

/** The colour a 200x48dp render of this button shows inside its fill, away from the label. */
internal fun android.view.View.renderedFill(): Int =
    renderAt(200, 48).pixelAtDp(10f, 24f, resources.displayMetrics.density)
