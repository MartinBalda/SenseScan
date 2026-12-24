package com.sensescan.ui

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.Toolbar
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The SenseScan palette as it resolves from the real theme, views
 * and dialogs of this module, in light and in dark. The contrast assertions use the resolved
 * colours, so changing a palette value cannot silently break WCAG 1.4.3 (4.5:1 for text) or
 * 1.4.11 (3:1 for non-text marks). How the focus ring and the switch actually look needs the
 * emulator; here only what resolves is checked.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class PaletteContract internal constructor(private val p: Palette) {

    private val settings by lazy {
        Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().start().resume().visible().get()
    }

    private fun dp(value: Float) = value * settings.resources.displayMetrics.density

    private fun dimen(name: String) = settings.resources.dimenByName(name, settings.packageName)

    // --- C1: window, text, accent, dialog -------------------------------------------------

    @Test
    fun `the window background is the palette window colour`() {
        assertEquals(p.window, settings.theme.color(android.R.attr.windowBackground))
        assertEquals(p.window, settings.theme.color(android.R.attr.colorBackground))
    }

    @Test
    fun `the dialog background is the palette dialog colour`() {
        assertEquals(p.dialog, settings.theme.color(androidx.appcompat.R.attr.colorBackgroundFloating))
        assertEquals(p.dialog, settings.theme.color(android.R.attr.colorBackgroundFloating))
    }

    @Test
    fun `primary and reading text resolve to the palette and dim when disabled`() {
        val primary = settings.theme.colorList(android.R.attr.textColorPrimary)
        val secondary = settings.theme.colorList(android.R.attr.textColorSecondary)

        assertEquals(p.textPrimary, primary.enabled())
        assertEquals(p.textSecondary, secondary.enabled())
        assertEquals(p.textPrimary and 0xFFFFFF, primary.disabled() and 0xFFFFFF)
        assertTrue(Color.alpha(primary.disabled()) < 0xFF, "disabled primary text is dimmed")
        assertTrue(Color.alpha(secondary.disabled()) < 0xFF, "disabled reading text is dimmed")
    }

    @Test
    fun `the accent is the palette accent`() {
        assertEquals(p.accent, settings.theme.color(androidx.appcompat.R.attr.colorAccent))
        assertEquals(p.accent, settings.getColor(R.color.sensescan_color_accent))
    }

    @Test
    fun `the unchecked radio ring uses the reading text colour`() {
        val radio = settings.findViewById<RadioButton>(R.id.torchAutomaticRadio)

        assertEquals(p.textSecondary, radio.context.theme.colorList(androidx.appcompat.R.attr.colorControlNormal).enabled())
        assertEquals(p.textSecondary, radio.context.theme.colorList(android.R.attr.colorControlNormal).enabled())
    }

    @Test
    fun `text pairs reach 4 point 5 to 1`() {
        assertTrue(Contrast.ratio(p.textPrimary, p.window) >= 4.5)
        assertTrue(Contrast.ratio(p.textSecondary, p.window) >= 4.5)
        assertTrue(Contrast.ratio(p.textPrimary, p.dialog) >= 4.5)
        assertTrue(Contrast.ratio(p.textSecondary, p.dialog) >= 4.5)
        assertTrue(Contrast.ratio(p.blueText, p.dialog) >= 4.5, "dialog button text")
        assertTrue(Contrast.ratio(p.accent, p.window) >= 4.5, "accent on the window")
    }

    @Test
    fun `dialog buttons are blue text buttons and the dialog reads on its background`() {
        val dialog = AlertDialog.Builder(settings).setTitle("Title").setMessage("Message")
            .setPositiveButton("Yes", null).setNegativeButton("No", null).show()

        val positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        assertEquals(p.blueText, positive.textColors.enabled())
        assertEquals(p.blueText, dialog.getButton(AlertDialog.BUTTON_NEGATIVE).textColors.enabled())
        assertTrue(Color.alpha(positive.textColors.disabled()) < 0xFF, "a disabled dialog button is dimmed")
        assertEquals(Color.TRANSPARENT, positive.renderedFill(), "a dialog button is not a filled button")
        assertEquals(p.dialog, dialog.context.theme.color(androidx.appcompat.R.attr.colorBackgroundFloating))
        val message = dialog.findViewById<TextView>(android.R.id.message)!!
        assertTrue(Contrast.ratio(message.currentTextColor, p.dialog) >= 4.5, "dialog message")
        assertTrue(positive.showsFocusRingWhenFocused(), "dialog buttons get the focus ring")
    }

    // --- C2: filled buttons ---------------------------------------------------------------

    private fun assertFilled(button: Button, what: String) {
        assertEquals(p.buttonFill, button.renderedFill(), "$what fill")
        assertEquals(p.buttonLabel, button.textColors.enabled(), "$what label")
        assertTrue(Color.alpha(button.textColors.disabled()) < 0xFF, "$what disabled label is dimmed")
        button.isEnabled = false
        assertTrue(Color.alpha(button.renderedFill()) < 0x40, "$what disabled fill is a faint plate")
        button.isEnabled = true
        assertTrue(button.minHeight >= dp(48f).toInt(), "$what keeps the 48dp target")
        assertTrue(!button.isAllCaps, "$what is not all caps")
        assertTrue(button.showsFocusRingWhenFocused(), "$what shows the focus ring")
    }

    /** A button with no style is the outlined secondary. */
    private fun assertOutlined(button: Button, what: String) {
        assertEquals(Color.TRANSPARENT, button.renderedFill(), "$what has no fill")
        assertTrue(button.minHeight >= dp(48f).toInt(), "$what keeps the 48dp target")
        assertTrue(!button.isAllCaps, "$what is not all caps")
        assertTrue(button.showsFocusRingWhenFocused(), "$what shows the focus ring")
    }

    @Test
    fun `a layout button with no style is outlined, not filled`() {
        assertOutlined(settings.findViewById(R.id.testVibrationButton), "testVibrationButton")
    }

    @Test
    fun `a button built in code is outlined, not filled`() {
        assertOutlined(Button(settings), "Button(context)")
    }

    @Test
    fun `full-width settings buttons start their label, and the side-by-side pairs stay centred`() {
        val horizontal = android.view.Gravity.HORIZONTAL_GRAVITY_MASK
        listOf(R.id.testVibrationButton, R.id.voiceButton, R.id.testVoiceButton).forEach { id ->
            val gravity = android.view.Gravity.getAbsoluteGravity(settings.findViewById<Button>(id).gravity, View.LAYOUT_DIRECTION_LTR)
            assertEquals(android.view.Gravity.LEFT, gravity and horizontal, settings.resources.getResourceEntryName(id))
        }
        listOf(R.id.rateSlowerButton, R.id.rateFasterButton, R.id.volumeQuieterButton, R.id.volumeLouderButton).forEach { id ->
            assertEquals(android.view.Gravity.CENTER_HORIZONTAL, settings.findViewById<Button>(id).gravity and horizontal, settings.resources.getResourceEntryName(id))
        }
    }

    @Test
    fun `the settings screen has no filled button`() {
        val filled = settings.findViewById<View>(android.R.id.content).allButtons()
            .filter { it.isShown && it.renderedFill() == p.buttonFill }
            .map { if (it.id == View.NO_ID) it.text.toString() else it.resources.getResourceEntryName(it.id) }
        assertEquals(emptyList(), filled)
    }

    private fun View.allButtons(): List<Button> = when (this) {
        is Button -> listOf(this)
        is android.view.ViewGroup -> (0 until childCount).flatMap { getChildAt(it).allButtons() }
        else -> emptyList()
    }

    @Test
    fun `a primary result action button is filled`() {
        val container = LinearLayout(settings)

        container.addActionButton("Copy", ActionLevel.PRIMARY) {}

        assertFilled(container.getChildAt(0) as Button, "action button")
    }

    @Test
    fun `button contrast reaches the minimums`() {
        assertTrue(Contrast.ratio(p.buttonLabel, p.buttonFill) >= 4.5, "label on the fill")
        assertTrue(Contrast.ratio(p.buttonFill, p.window) >= 3.0, "fill against the window")
    }

    @Test
    fun `a plain button has the canvas padding, 16dp by 10dp`() {
        val button = settings.findViewById<Button>(R.id.testVibrationButton)

        assertEquals(dp(16f).toInt(), button.paddingLeft, "4dp inset + 12dp padding")
        assertEquals(dp(16f).toInt(), button.paddingRight)
        assertEquals(dp(10f).toInt(), button.paddingTop, "6dp inset + 4dp padding")
        assertEquals(dp(10f).toInt(), button.paddingBottom)
    }

    // --- C3: focus ring -------------------------------------------------------------------

    /** The foreground draws nothing until the view is focused, then something. */
    private fun View.showsFocusRingWhenFocused(): Boolean {
        val ring = foreground ?: return false
        ring.state = intArrayOf()
        val idle: Drawable? = ring.current
        ring.state = intArrayOf(android.R.attr.state_focused, android.R.attr.state_enabled)
        val focused: Drawable? = ring.current
        return focused != null && focused !== idle
    }

    @Test
    fun `link buttons are blue underlined text, in code and from the link style`() {
        val fromCode = settings.newLinkButton("Patient leaflet") {}
        val fromStyle = Button(settings, null, 0, R.style.Widget_SenseScan_Button_Link)

        assertEquals(p.blueText, fromCode.textColors.enabled(), "link built in code")
        assertEquals(p.blueText, fromStyle.textColors.enabled(), "link style")
        assertTrue(Contrast.ratio(p.blueText, p.window) >= 4.5, "link on the window")
        assertTrue(Contrast.ratio(p.blueText, settings.getColor(R.color.sensescan_color_card)) >= 4.5, "link on a card")
    }

    @Test
    fun `the focus ring reads on every background, the toolbar included`() {
        assertTrue(Contrast.ratio(p.accent, settings.getColor(R.color.sensescan_color_card)) >= 3.0, "ring against a card")
        val toolbarRing = settings.getColor(R.color.sensescan_color_on_primary)
        assertTrue(Contrast.ratio(toolbarRing, settings.getColor(R.color.sensescan_color_primary)) >= 3.0, "toolbar ring against the toolbar")
    }

    @Test
    fun `the focus ring reads against the window and the dialog`() {
        assertTrue(Contrast.ratio(p.accent, p.window) >= 3.0, "ring against the window")
        assertTrue(Contrast.ratio(p.accent, p.dialog) >= 3.0, "ring against the dialog")
    }

    @Test
    fun `the focus ring is at least 2dp, has a gap of at least 1dp and fits the platform inset`() {
        val width = dimen("sensescan_focus_ring_width")
        val gap = dimen("sensescan_focus_ring_gap")
        val insetH = dimen("sensescan_button_inset_horizontal")
        val insetV = dimen("sensescan_button_inset_vertical")

        assertTrue(width >= dp(2f), "ring thickness")
        assertTrue(gap >= dp(1f), "gap between ring and fill")
        assertTrue(width + gap <= insetH, "ring and gap fit the horizontal inset")
        assertTrue(width + gap <= insetV, "ring and gap fit the vertical inset")
        assertEquals(dp(4f), insetH)
        assertEquals(dp(6f), insetV)
    }

    @Test
    fun `switches and radio buttons show a focus ring too`() {
        assertTrue(settings.findViewById<Switch>(R.id.guidanceTonesSwitch).showsFocusRingWhenFocused(), "switch")
        assertTrue(settings.findViewById<RadioButton>(R.id.torchAutomaticRadio).showsFocusRingWhenFocused(), "radio")
    }

    @Test
    fun `a scroll view does not paint the platform focus highlight over the window`() {
        // A focused ScrollView (keyboard use, or after the night mode recreate) otherwise washes
        // the whole content area with a 12% overlay: #1E252D became #394047 in dark.
        assertTrue(!android.widget.ScrollView(settings).defaultFocusHighlightEnabled, "built in code")
        val scroll = settings.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as android.view.ViewGroup
        val inLayout = (0 until scroll.childCount).map { scroll.getChildAt(it) }.filterIsInstance<android.widget.ScrollView>().single()
        assertTrue(!inLayout.defaultFocusHighlightEnabled, "in the settings layout")
    }

    // --- C4: white up arrow ---------------------------------------------------------------

    @Test
    fun `the settings toolbar up arrow is white`() {
        val toolbar = settings.findViewById<Toolbar>(R.id.toolbar)

        assertEquals(Color.WHITE, toolbar.context.theme.colorList(androidx.appcompat.R.attr.colorControlNormal).enabled())
        assertEquals(Color.WHITE, toolbar.context.theme.colorList(android.R.attr.colorControlNormal).enabled())
    }

    @Test
    fun `the up toolbar of the scan screens has a white up arrow`() {
        val host = ContextThemeWrapper(settings, R.style.Theme_SenseScan_NoActionBar)
        val toolbar = LayoutInflater.from(host).inflate(R.layout.sensescan_up_toolbar, FrameLayout(host), false) as Toolbar

        assertEquals(Color.WHITE, toolbar.context.theme.colorList(androidx.appcompat.R.attr.colorControlNormal).enabled())
    }

    @Test
    fun `the up arrow reads on the toolbar`() {
        assertTrue(Contrast.ratio(Color.WHITE, settings.getColor(R.color.sensescan_color_primary)) >= 3.0)
    }

    // --- C5: opaque switches --------------------------------------------------------------

    @Test
    fun `switch track and thumb use the palette and are opaque`() {
        val switch = settings.findViewById<Switch>(R.id.guidanceTonesSwitch)
        val track = assertNotNull(switch.trackTintList, "track tint")
        // The thumb carries its own colours (fill and track-coloured ring), so it is not tinted.
        assertEquals(null, switch.thumbTintList, "thumb tint")
        val thumb = assertNotNull(settings.getColorStateList(R.color.sensescan_switch_thumb_tint))

        assertEquals(p.trackOn, track.getColorForState(ENABLED_CHECKED, 0))
        assertEquals(p.trackOff, track.getColorForState(ENABLED_UNCHECKED, 0))
        assertEquals(p.thumbOn, thumb.getColorForState(ENABLED_CHECKED, 0))
        assertEquals(p.thumbOff, thumb.getColorForState(ENABLED_UNCHECKED, 0))
        listOf(ENABLED_CHECKED, ENABLED_UNCHECKED).forEach { state ->
            assertEquals(0xFF, Color.alpha(track.getColorForState(state, 0)), "track is opaque")
        }
    }

    @Test
    fun `switch marks reach 3 to 1 and keep a 48dp target`() {
        assertTrue(Contrast.ratio(p.trackOff, p.window) >= 3.0, "off track against the window")
        assertTrue(Contrast.ratio(p.trackOn, p.window) >= 3.0, "on track against the window")
        assertTrue(Contrast.ratio(p.thumbOff, p.trackOff) >= 3.0, "off thumb on its track")
        assertTrue(Contrast.ratio(p.thumbOn, p.trackOn) >= 3.0, "on thumb on its track")
        listOf(R.id.guidanceTonesSwitch, R.id.voiceGuidanceSwitch, R.id.vibrationSwitch).forEach {
            assertTrue(settings.findViewById<Switch>(it).minHeight >= dp(48f).toInt())
        }
    }

    @Test
    fun `the switch track is a solid drawable of its own, not the platform one`() {
        val switch = settings.findViewById<Switch>(R.id.guidanceTonesSwitch)

        val track = assertNotNull(switch.trackDrawable as? android.graphics.drawable.InsetDrawable, "a solid pill, inset to 14dp")
        assertEquals(0xFF, track.alpha)
        assertTrue(track.drawable is GradientDrawable, "the pill itself")
    }
}

@Config(sdk = [35], qualifiers = "en-notnight")
class LightPaletteTest : PaletteContract(Palette.LIGHT)

@Config(sdk = [35], qualifiers = "en-night")
class DarkPaletteTest : PaletteContract(Palette.DARK)
