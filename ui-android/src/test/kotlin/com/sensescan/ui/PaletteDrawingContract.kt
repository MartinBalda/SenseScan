package com.sensescan.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.widget.Button
import android.widget.Switch
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Pixels of the real button and switch drawables, drawn by Robolectric's native graphics:
 * the fill colour, the keyboard focus ring (accent, 2dp thick, a 2dp transparent gap before
 * the fill, inside the 48dp touch area) and the opaque switch track. Checked at 1px = 1dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class PaletteDrawingContract internal constructor(private val p: Palette) {

    private val activity by lazy {
        Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().start().resume().visible().get()
    }

    private fun Bitmap.at(xDp: Float, yDp: Float, density: Float): Int = pixelAtDp(xDp, yDp, density)

    /**
     * The filled button. The only filled one is the primary:
     * a plain Button is outlined. The primary has a horizontal inset only, so its fill covers
     * the full 64dp height.
     */
    private fun button(): Button {
        val attrs = Robolectric.buildAttributeSet().setStyleAttribute("@style/Widget.SenseScan.Button.Primary").build()
        return androidx.appcompat.widget.AppCompatButton(activity, attrs).apply { text = "" }
    }

    @Test
    fun `an unfocused button is the fill inside its inset, with 12dp corners and no ring`() {
        val button = button()
        val bitmap = button.renderAt(200, 76)
        val d = button.resources.displayMetrics.density

        assertEquals(p.buttonFill, bitmap.at(10f, 38f, d), "fill")
        assertEquals(p.buttonFill, bitmap.at(12f, 9f, d), "fill inside the 12dp corner")
        assertEquals(Color.TRANSPARENT, bitmap.at(6f, 8f, d), "the 12dp corner is rounded off, an 8dp one would not be")
        assertEquals(Color.TRANSPARENT, bitmap.at(1f, 38f, d), "no ring at the left edge")
    }

    @Test
    fun `a focused button draws a 2dp accent ring, a 2dp gap and then the fill`() {
        val button = button()
        val bitmap = button.renderAt(200, 76, focused = true)
        val d = button.resources.displayMetrics.density

        assertEquals(p.accent, bitmap.at(1f, 38f, d), "left ring")
        assertEquals(Color.TRANSPARENT, bitmap.at(3f, 38f, d), "left gap")
        assertEquals(p.buttonFill, bitmap.at(5f, 38f, d), "fill")
        assertEquals(p.accent, bitmap.at(100f, 3f, d), "top ring")
        assertEquals(Color.TRANSPARENT, bitmap.at(100f, 5f, d), "top gap")
        assertEquals(p.accent, bitmap.at(100f, 73f, d), "bottom ring")
        assertEquals(p.accent, bitmap.at(198f, 38f, d), "right ring")
    }

    @Test
    fun `the switch track is a 14dp pill, centred on the thumb, as on the canvas`() {
        val switch = Switch(activity).apply { isChecked = false }
        val d = switch.resources.displayMetrics.density
        val bitmap = switch.renderAt(120, 48)
        val y = (24 * d).toInt()
        // The far end of the track, away from the off thumb at the start.
        val end = (bitmap.width - 1 downTo 0).first { bitmap.getPixel(it, y) == p.trackOff }
        val x = end - (7 * d).toInt()

        assertEquals(p.trackOff, bitmap.getPixel(x, y + (6 * d).toInt()), "inside the 14dp track")
        assertTrue(bitmap.getPixel(x, y + (9 * d).toInt()) != p.trackOff, "nothing of the track 9dp below its centre")
        assertTrue(bitmap.getPixel(end - (1 * d).toInt(), y + (5 * d).toInt()) != p.trackOff, "the end is rounded")
    }

    @Test
    fun `the switch thumb is ringed in its track colour, so the part over the window reaches 3 to 1`() {
        val d = activity.resources.displayMetrics.density
        val size = (22 * d).toInt()
        listOf(
            Triple(ENABLED_CHECKED, p.thumbOn, p.trackOn),
            Triple(ENABLED_UNCHECKED, p.thumbOff, p.trackOff),
        ).forEach { (state, fill, ring) ->
            val thumb = checkNotNull(activity.getDrawable(R.drawable.sensescan_switch_thumb)).mutate()
            thumb.state = state
            thumb.setBounds(0, 0, size, size)
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            thumb.draw(android.graphics.Canvas(bitmap))

            assertEquals(ring, bitmap.getPixel(size / 2, (1 * d).toInt()), "ring, ${state.toList()}")
            assertEquals(fill, bitmap.getPixel(size / 2, size / 2), "fill, ${state.toList()}")
            assertTrue(Contrast.ratio(ring, p.window) >= 3.0, "ring against the window")
            assertTrue(Contrast.ratio(fill, ring) >= 3.0, "fill against its ring and track")
        }
    }

    @Test
    fun `the focus ring is visible against the window`() {
        assertTrue(Contrast.ratio(p.accent, p.window) >= 3.0)
    }

    @Test
    fun `a disabled button is a faint plate, not the fill`() {
        val button = button().apply { isEnabled = false }
        val bitmap = button.renderAt(200, 64)
        val d = button.resources.displayMetrics.density

        assertTrue(Color.alpha(bitmap.at(10f, 32f, d)) < 0x40, "faint disabled plate")
    }

    @Test
    fun `the radio circle clears the row focus ring by its 2dp gap`() {
        val radio = activity.findViewById<android.widget.RadioButton>(R.id.torchAutomaticRadio)
        val d = radio.resources.displayMetrics.density
        val bitmap = radio.renderAt(300, 48)
        // The circle's leftmost drawn pixel on any row, without the ring.
        val firstMarkPx = (0 until bitmap.height).minOf { y ->
            (0 until bitmap.width).firstOrNull { x -> Color.alpha(bitmap.getPixel(x, y)) > 0x40 } ?: bitmap.width
        }
        assertTrue(firstMarkPx < bitmap.width, "the radio circle is drawn")
        // Ring 2dp, then a 2dp gap: the circle must start at 4dp or later. CompoundButton draws
        // its button drawable at the left edge, ignoring paddingStart, but the AppCompat circle
        // carries its own inset (it starts at 6dp), so the ring never touches it.
        assertTrue(firstMarkPx >= (4 * d).toInt(), "the radio circle starts at ${firstMarkPx / d}dp")
    }

    @Test
    fun `the switch track is opaque in both states`() {
        val switch = Switch(activity)
        val d = switch.resources.displayMetrics.density
        listOf(false, true).forEach { checked ->
            switch.isChecked = checked
            val bitmap = switch.renderAt(120, 48)
            // The track is the thin bar through the middle; sample between thumb and edge.
            val expected = if (checked) p.trackOn else p.trackOff
            val pixels = (0 until bitmap.width).map { bitmap.getPixel(it, (24 * d).toInt()) }
            assertTrue(pixels.any { it == expected }, "an opaque pixel of the track colour when checked=$checked")
            // The thumb overhangs the 14dp track, so its antialiased edge over the window is
            // translucent by nature; the track itself, between its first and last pixel, is not.
            val span = pixels.subList(pixels.indexOf(expected), pixels.lastIndexOf(expected) + 1)
            assertTrue(span.none { Color.alpha(it) in 1..0xFE }, "no translucent track pixel when checked=$checked")
        }
    }
}

@Config(sdk = [35], qualifiers = "en-notnight")
class LightPaletteDrawingTest : PaletteDrawingContract(Palette.LIGHT)

@Config(sdk = [35], qualifiers = "en-night")
class DarkPaletteDrawingTest : PaletteDrawingContract(Palette.DARK)
