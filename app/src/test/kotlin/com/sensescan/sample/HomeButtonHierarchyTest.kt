package com.sensescan.sample

import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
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
 * The button hierarchy on the home screen: one primary,
 * two secondaries, a "More options" heading over three rows, and a text-only About, with the
 * visual order equal to the reading order. Sizes come from the built views, in light and dark.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class HomeButtonHierarchyContract internal constructor(private val p: Palette) {

    private val activity by lazy { Robolectric.buildActivity(MainActivity::class.java).setup().get() }
    private val density get() = activity.resources.displayMetrics.density

    private fun dp(value: Int) = (value * density).toInt()

    private fun button(id: Int) = activity.findViewById<Button>(id)

    private fun name(id: Int) = activity.resources.getResourceEntryName(id)

    private fun start(id: Int): Drawable? = button(id).compoundDrawablesRelative[0]

    private fun end(id: Int): Drawable? = button(id).compoundDrawablesRelative[2]

    private val secondaries = listOf(R.id.imageScanButton, R.id.clipboardImageButton)
    private val rows = listOf(R.id.practiceButton, R.id.channelSettingsButton, R.id.helpButton)

    // --- Order -----------------------------------------------------------------------------

    @Test
    fun `the home children read in the agreed order, which is also the visual order`() {
        val order = ArrayList<Int>()

        fun walk(view: View) {
            if (view.id != View.NO_ID) order += view.id
            if (view is ViewGroup) (0 until view.childCount).forEach { walk(view.getChildAt(it)) }
        }
        walk(activity.findViewById(android.R.id.content))
        val expected = listOf(
            R.id.liveGuidanceButton, R.id.imageScanButton, R.id.clipboardImageButton,
            R.id.lastResultText, R.id.scanStatusText, R.id.homeMoreOptionsHeading,
            R.id.practiceButton, R.id.channelSettingsButton, R.id.helpButton, R.id.aboutButton,
        )

        assertEquals(expected.map { name(it) }, order.filter { it in expected }.map { name(it) })
    }

    @Test
    fun `the first use card is gone, so the camera button is the first thing on home`() {
        assertEquals(0, activity.resources.getIdentifier("firstLaunchCard", "id", activity.packageName))
    }

    // --- Heading and divider ---------------------------------------------------------------

    @Test
    fun `the More options heading sits between the status and the rows and is an accessibility heading`() {
        val heading = activity.findViewById<TextView>(R.id.homeMoreOptionsHeading)

        assertEquals(activity.getString(R.string.home_more_options_heading), heading.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(heading))
        val content = heading.parent as ViewGroup
        val scanCard = activity.findViewById<View>(R.id.scanStatusText).parent as View
        val rowsCard = button(R.id.practiceButton).parent as View
        assertTrue(content.indexOfChild(heading) > content.indexOfChild(scanCard))
        assertTrue(content.indexOfChild(heading) < content.indexOfChild(rowsCard))
        assertEquals(18f, heading.textSize / activity.resources.displayMetrics.scaledDensity)
        assertTrue(heading.typeface.isBold)
    }

    @Test
    fun `the decorative divider is gone, the background cards replace it`() {
        assertEquals(0, activity.resources.getIdentifier("homeMoreOptionsDivider", "id", activity.packageName))
    }

    // --- Sizes -----------------------------------------------------------------------------

    @Test
    fun `the camera button is 76dp high (a 64dp fill), the outlined ones 60dp (a 48dp outline) and the rows 48dp`() {
        assertEquals(dp(76), button(R.id.liveGuidanceButton).minHeight)
        secondaries.forEach { assertEquals(dp(60), button(it).minHeight, name(it)) }
        (rows + R.id.aboutButton).forEach { assertEquals(dp(48), button(it).minHeight, name(it)) }
    }

    @Test
    fun `the horizontal padding follows the levels`() {
        listOf(R.id.liveGuidanceButton).plus(secondaries).forEach {
            assertEquals(dp(16), button(it).paddingStart, name(it))
            assertEquals(dp(16), button(it).paddingEnd, name(it))
        }
        (rows + R.id.aboutButton).forEach {
            assertEquals(dp(8), button(it).paddingStart, name(it))
            assertEquals(dp(8), button(it).paddingEnd, name(it))
        }
    }

    @Test
    fun `the camera fill is 64dp inside the 6dp inset the outlined buttons have, so the gaps match`() {
        val bitmap = button(R.id.liveGuidanceButton).renderAt(200, 76)

        assertEquals(0, bitmap.pixelAtDp(100f, 3f, density), "inset above")
        assertEquals(p.buttonFill, bitmap.pixelAtDp(100f, 7f, density), "top")
        assertEquals(p.buttonFill, bitmap.pixelAtDp(100f, 69f, density), "bottom")
        assertEquals(0, bitmap.pixelAtDp(100f, 73f, density), "inset below")
    }

    // --- Icons -----------------------------------------------------------------------------

    @Test
    fun `every level has a leading icon at its size, except About`() {
        assertEquals(dp(28), assertNotNull(start(R.id.liveGuidanceButton)).intrinsicWidth)
        assertEquals(dp(28), start(R.id.liveGuidanceButton)!!.intrinsicHeight)
        secondaries.forEach {
            assertEquals(dp(22), assertNotNull(start(it), name(it)).intrinsicWidth, name(it))
            assertEquals(dp(22), start(it)!!.intrinsicHeight, name(it))
        }
        rows.forEach {
            assertEquals(dp(24), assertNotNull(start(it), name(it)).intrinsicWidth, name(it))
            assertEquals(dp(24), start(it)!!.intrinsicHeight, name(it))
        }
        button(R.id.aboutButton).compoundDrawablesRelative.forEach { assertNull(it, "about has no icon") }
    }

    @Test
    fun `only the rows have a 20dp trailing chevron`() {
        rows.forEach {
            assertEquals(dp(20), assertNotNull(end(it), name(it)).intrinsicWidth, name(it))
            assertEquals(dp(20), end(it)!!.intrinsicHeight, name(it))
        }
        (listOf(R.id.liveGuidanceButton) + secondaries + R.id.aboutButton).forEach {
            assertNull(end(it), "${name(it)} has no chevron")
        }
    }

    @Test
    fun `the icons are decorative and follow the label colour`() {
        (listOf(R.id.liveGuidanceButton) + secondaries + rows).forEach {
            val tint = androidx.core.widget.TextViewCompat.getCompoundDrawableTintList(button(it))
            assertEquals(button(it).textColors.enabled(), tint?.enabled(), "${name(it)} icon tint")
            assertNull(button(it).contentDescription, "${name(it)} adds no description")
        }
    }
}

@Config(sdk = [35], qualifiers = "en-notnight")
class LightHomeButtonHierarchyTest : HomeButtonHierarchyContract(Palette.LIGHT)

@Config(sdk = [35], qualifiers = "en-night")
class DarkHomeButtonHierarchyTest : HomeButtonHierarchyContract(Palette.DARK)

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es")
class SpanishHomeHeadingTest {

    @Test
    fun `the heading is Mas opciones in Spanish`() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()

        assertEquals("Más opciones", activity.findViewById<TextView>(R.id.homeMoreOptionsHeading).text.toString())
    }
}
