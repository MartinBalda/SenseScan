package com.sensescan.ui

import android.util.TypedValue
import android.widget.Button
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * "Clear saved data" is an outlined secondary button with a trash icon, in light and in dark. The text, id and behaviour are
 * covered by ChannelSettingsActivityClearSavedDataTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ClearSavedDataButtonLookContract internal constructor(private val outline: Int) {

    private val activity by lazy {
        Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().start().resume().visible().get()
    }

    private val density get() = activity.resources.displayMetrics.density

    private val button get() = activity.findViewById<Button>(R.id.clearSavedDataButton)

    @Test
    fun `the button is 60dp high (a 48dp outline) and 16sp`() {
        assertEquals((60 * density).toInt(), button.minHeight)
        assertEquals(
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16f, activity.resources.displayMetrics),
            button.textSize,
        )
    }

    @Test
    fun `the button has a 2dp outline in the secondary colour and no fill`() {
        val bitmap = button.renderAt(200, 48)

        assertEquals(outline, bitmap.pixelAtDp(5f, 24f, density), "outline")
        assertEquals(android.graphics.Color.TRANSPARENT, bitmap.pixelAtDp(100f, 24f, density), "inside")
    }

    @Test
    fun `the button has a 22dp trash icon at the start and nothing at the end`() {
        val start = assertNotNull(button.compoundDrawablesRelative[0])

        assertEquals((22 * density).toInt(), start.intrinsicWidth)
        assertEquals((22 * density).toInt(), start.intrinsicHeight)
        assertEquals(null, button.compoundDrawablesRelative[2])
    }
}

@Config(sdk = [35], qualifiers = "en-notnight")
class LightClearSavedDataButtonLookTest : ClearSavedDataButtonLookContract(0xFF0B5FA5.toInt())

@Config(sdk = [35], qualifiers = "en-night")
class DarkClearSavedDataButtonLookTest : ClearSavedDataButtonLookContract(0xFF90CAF9.toInt())
