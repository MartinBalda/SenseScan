package com.sensescan.ui

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import androidx.appcompat.widget.AppCompatButton
import androidx.core.widget.TextViewCompat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The four button levels: primary, secondary, row and text only,
 * resolved from the real theme in light and in dark. Sizes are read from the built views, the
 * contrast from the resolved colours, and the outline and focus ring from the drawn pixels.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ButtonHierarchyContract internal constructor(
    private val p: Palette,
    private val outline: Int,
) {

    private val activity by lazy {
        Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().start().resume().visible().get()
    }

    private val density get() = activity.resources.displayMetrics.density

    private fun dp(value: Float) = value * density

    private fun sp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, activity.resources.displayMetrics)

    private fun styled(name: String): Button {
        val attrs = Robolectric.buildAttributeSet().setStyleAttribute("@style/$name").build()
        return AppCompatButton(activity, attrs)
    }

    private fun icon(): Drawable = checkNotNull(activity.getDrawable(R.drawable.sensescan_ic_camera))

    private fun Button.withIcon(): Button = apply {
        setCompoundDrawablesRelativeWithIntrinsicBounds(icon(), null, null, null)
    }

    private val start = Gravity.START or Gravity.CENTER_VERTICAL

    // --- Primary ---------------------------------------------------------------------------

    @Test
    fun `primary is 76dp high for a 64dp fill, 20sp bold, with a 12dp icon gap, padded 16dp and start aligned`() {
        val b = styled("Widget.SenseScan.Button.Primary")

        assertEquals(dp(76f), b.minHeight.toFloat())
        assertEquals(sp(20f), b.textSize)
        assertTrue(b.typeface.style and Typeface.BOLD != 0, "bold")
        assertEquals(dp(12f).toInt(), b.compoundDrawablePadding)
        assertEquals(dp(16f).toInt(), b.paddingStart)
        assertEquals(dp(16f).toInt(), b.paddingEnd)
        assertEquals(start, b.gravity and start)
        assertNotNull(b.foreground, "focus ring")
    }

    @Test
    fun `primary keeps the filled look and the label contrast of the plain button`() {
        val b = styled("Widget.SenseScan.Button.Primary")

        assertEquals(p.buttonFill, b.renderedFill())
        assertEquals(p.buttonLabel, b.textColors.enabled())
        assertTrue(Contrast.ratio(p.buttonLabel, p.buttonFill) >= 4.5)
    }

    @Test
    fun `primary fill is 64dp inside the same 4dp by 6dp inset as Secondary, so the gaps between buttons match`() {
        val b = styled("Widget.SenseScan.Button.Primary")
        val bitmap = b.renderAt(200, 76)

        assertEquals(0, bitmap.pixelAtDp(100f, 3f, density), "the 6dp top inset")
        assertEquals(p.buttonFill, bitmap.pixelAtDp(100f, 7f, density), "top edge of the fill")
        assertEquals(p.buttonFill, bitmap.pixelAtDp(100f, 69f, density), "bottom edge of the fill, 64dp below")
        assertEquals(0, bitmap.pixelAtDp(100f, 73f, density), "the 6dp bottom inset")
        assertEquals(0, bitmap.pixelAtDp(2f, 38f, density), "the 4dp horizontal inset, as wide as Secondary")
        assertEquals(p.buttonFill, bitmap.pixelAtDp(6f, 38f, density), "left edge of the fill")
    }

    @Test
    fun `primary draws the accent focus ring in its inset, clear of the fill like Secondary`() {
        val b = styled("Widget.SenseScan.Button.Primary")
        val bitmap = b.renderAt(200, 76, focused = true)

        assertEquals(p.accent, bitmap.pixelAtDp(100f, 3f, density), "top ring")
        assertEquals(0, bitmap.pixelAtDp(100f, 5f, density), "gap between the ring and the fill")
        assertEquals(p.buttonFill, bitmap.pixelAtDp(100f, 7f, density), "fill")
    }

    // --- Secondary -------------------------------------------------------------------------

    @Test
    fun `secondary is 60dp high so its outline is 48dp, 16sp medium, with a 12dp icon gap and start aligned`() {
        val b = styled("Widget.SenseScan.Button.Secondary")

        assertEquals(dp(60f), b.minHeight.toFloat())
        assertEquals(sp(16f), b.textSize)
        assertEquals(dp(12f).toInt(), b.compoundDrawablePadding)
        assertEquals(start, b.gravity and start)
        assertNotNull(b.foreground, "focus ring")
        val a = activity.theme.obtainStyledAttributes(
            R.style.Widget_SenseScan_Button_Secondary,
            intArrayOf(android.R.attr.fontFamily),
        )
        try {
            assertEquals("sans-serif-medium", a.getString(0))
        } finally {
            a.recycle()
        }
    }

    @Test
    fun `secondary is transparent inside a 2dp blue outline that clears 3 to 1`() {
        val b = styled("Widget.SenseScan.Button.Secondary")
        val bitmap = b.renderAt(200, 60)

        assertEquals(outline, bitmap.pixelAtDp(5f, 30f, density), "outline, 4dp inset then 2dp stroke")
        assertEquals(outline, bitmap.pixelAtDp(100f, 7f, density), "outline top")
        assertEquals(outline, bitmap.pixelAtDp(100f, 53f, density), "outline bottom, 48dp below the top")
        assertEquals(0, bitmap.pixelAtDp(20f, 24f, density), "transparent inside")
        assertTrue(Contrast.ratio(outline, p.window) >= 3.0, "outline vs window")
    }

    @Test
    fun `secondary text is the outline colour and clears 4_5 to 1 on the window`() {
        val b = styled("Widget.SenseScan.Button.Secondary")

        assertEquals(outline, b.textColors.enabled())
        assertTrue(Contrast.ratio(outline, p.window) >= 4.5)
        assertTrue(Color.alpha(b.textColors.disabled()) in 1..0xFE, "disabled is dimmed, still visible")
    }

    @Test
    fun `secondary draws the accent focus ring`() {
        val b = styled("Widget.SenseScan.Button.Secondary")

        assertEquals(p.accent, b.renderAt(200, 48, focused = true).pixelAtDp(100f, 3f, density))
    }

    // --- Row -------------------------------------------------------------------------------

    @Test
    fun `row is 48dp high, 16sp regular, with a 16dp icon gap and start aligned`() {
        val b = styled("Widget.SenseScan.Button.Row")

        assertEquals(dp(48f), b.minHeight.toFloat())
        assertEquals(sp(16f), b.textSize)
        assertTrue(b.typeface.style and Typeface.BOLD == 0, "regular")
        assertEquals(dp(16f).toInt(), b.compoundDrawablePadding)
        assertEquals(dp(8f).toInt(), b.paddingStart)
        assertEquals(dp(8f).toInt(), b.paddingEnd)
        assertEquals(start, b.gravity and start)
        assertNotNull(b.foreground, "focus ring")
    }

    @Test
    fun `row has no fill and no border and reads in the primary text colour`() {
        val b = styled("Widget.SenseScan.Button.Row")
        val bitmap = b.renderAt(200, 48)

        assertEquals(0, bitmap.pixelAtDp(10f, 24f, density))
        assertEquals(0, bitmap.pixelAtDp(5f, 24f, density))
        assertEquals(p.textPrimary, b.textColors.enabled())
        assertTrue(Contrast.ratio(p.textPrimary, p.window) >= 4.5)
    }

    @Test
    fun `row draws the accent focus ring around the row`() {
        val b = styled("Widget.SenseScan.Button.Row")

        assertEquals(p.accent, b.renderAt(200, 48, focused = true).pixelAtDp(100f, 1f, density))
    }

    // --- Text only -------------------------------------------------------------------------

    @Test
    fun `text only is 48dp high, 16sp, borderless, in the secondary text colour`() {
        val b = styled("Widget.SenseScan.Button.Text")
        val bitmap = b.renderAt(200, 48)

        assertEquals(dp(48f), b.minHeight.toFloat())
        assertEquals(sp(16f), b.textSize)
        assertEquals(dp(8f).toInt(), b.paddingStart)
        assertEquals(dp(8f).toInt(), b.paddingEnd)
        assertEquals(start, b.gravity and start)
        assertEquals(0, bitmap.pixelAtDp(10f, 24f, density), "no fill")
        assertEquals(0, bitmap.pixelAtDp(5f, 24f, density), "no border")
        assertEquals(p.textSecondary, b.textColors.enabled())
        assertTrue(Contrast.ratio(p.textSecondary, p.window) >= 4.5)
        assertNotNull(b.foreground, "focus ring")
    }

    // --- Icons follow the text colour ------------------------------------------------------

    @Test
    fun `the icon tint follows the label colour in every level and state`() {
        for (name in listOf("Primary", "Secondary", "Row", "Text")) {
            val b = styled("Widget.SenseScan.Button.$name").withIcon()
            val tint = checkNotNull(TextViewCompat.getCompoundDrawableTintList(b)) { "$name has no icon tint" }

            assertEquals(b.textColors.enabled(), tint.enabled(), "$name enabled")
            assertEquals(b.textColors.disabled(), tint.disabled(), "$name disabled")
        }
    }

    // --- Existing styles are untouched -----------------------------------------------------

    @Test
    fun `the plain, link and button bar styles get no icon tint and keep their size`() {
        for (name in listOf("Widget.SenseScan.Button", "Widget.SenseScan.Button.Link", "Widget.SenseScan.Button.ButtonBar")) {
            val b = styled(name).withIcon()

            assertNull(TextViewCompat.getCompoundDrawableTintList(b), "$name leaks a tint")
            assertEquals(sp(16f), b.textSize, name)
            assertEquals(0, b.compoundDrawablePadding, "$name leaks a drawable padding")
        }
    }

    // --- Design review 1.6 --------------------------------

    @Test
    fun `outlined corners are 8dp, primary corners scale to 12dp, and the focus ring stays concentric`() {
        assertEquals(dp(8f), activity.resources.getDimension(R.dimen.sensescan_button_corner_radius))
        assertEquals(dp(12f), activity.resources.getDimension(R.dimen.sensescan_button_primary_corner_radius), "64dp fill: 8dp scaled by 64/48, on the 4dp grid")
        assertEquals(dp(11f), activity.resources.getDimension(R.dimen.sensescan_focus_ring_radius), "8dp + 2dp gap + half the 2dp ring")
    }

    @Test
    fun `a button with no style is the outlined secondary, so a screen has no stray filled button`() {
        for (b in listOf(Button(activity), AppCompatButton(activity))) {
            assertEquals(Color.TRANSPARENT, b.renderedFill(), "${b.javaClass.simpleName} fill")
            assertEquals(outline, b.textColors.defaultColor, "${b.javaClass.simpleName} label")
            assertEquals(dp(60f), b.minHeight.toFloat(), "${b.javaClass.simpleName} height")
        }
    }

    @Test
    fun `a button with no style starts its label, like the other levels`() {
        for (b in listOf(Button(activity), AppCompatButton(activity))) {
            assertEquals(start, b.gravity and start, b.javaClass.simpleName)
        }
    }

    @Test
    fun `the link and dialog button styles keep their own centred label`() {
        for (name in listOf("Widget.SenseScan.Button.Link", "Widget.SenseScan.Button.ButtonBar")) {
            assertEquals(Gravity.CENTER_HORIZONTAL, styled(name).gravity and Gravity.HORIZONTAL_GRAVITY_MASK, name)
        }
    }
}

@Config(sdk = [35], qualifiers = "en-notnight")
class LightButtonHierarchyTest : ButtonHierarchyContract(Palette.LIGHT, 0xFF0B5FA5.toInt())

@Config(sdk = [35], qualifiers = "en-night")
class DarkButtonHierarchyTest : ButtonHierarchyContract(Palette.DARK, 0xFF90CAF9.toInt())
