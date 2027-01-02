package com.sensescan.sample

import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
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
 * The home screen in landscape: two columns that follow the
 * approved canvas. Left: the actions and the last result. Right: the "More options" rows. The
 * columns sit side by side, so reading and focus order is the left column, then the right one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class HomeLandscapeLayoutContract {

    private val activity by lazy { Robolectric.buildActivity(MainActivity::class.java).setup().get() }
    private val density get() = activity.resources.displayMetrics.density

    private fun name(id: Int) = activity.resources.getResourceEntryName(id)

    private fun column(id: Int) = activity.findViewById<ViewGroup>(id)

    /** Every identified view in document order: the order a reader or a focus traversal follows. */
    private fun documentOrder(view: View, into: MutableList<Int> = mutableListOf()): List<Int> {
        if (view.id != View.NO_ID) into += view.id
        if (view is ViewGroup) (0 until view.childCount).forEach { documentOrder(view.getChildAt(it), into) }
        return into
    }

    @Test
    fun `the layout is landscape with two columns side by side, left before right`() {
        assertEquals(android.content.res.Configuration.ORIENTATION_LANDSCAPE, activity.resources.configuration.orientation)
        val left = column(R.id.homeLeftColumn)
        val right = column(R.id.homeRightColumn)
        val parent = left.parent as LinearLayout

        assertEquals(parent, right.parent)
        assertEquals(LinearLayout.HORIZONTAL, parent.orientation)
        assertTrue(parent.indexOfChild(left) < parent.indexOfChild(right))
        assertEquals(1f, (left.layoutParams as LinearLayout.LayoutParams).weight)
        assertEquals(1f, (right.layoutParams as LinearLayout.LayoutParams).weight)
        assertEquals(0, left.layoutParams.width)
        assertEquals(0, right.layoutParams.width)
    }

    @Test
    fun `the left column holds only the scan card`() {
        assertEquals(
            listOf("homeScanCard"),
            column(R.id.homeLeftColumn).let { c -> (0 until c.childCount).map { name(c.getChildAt(it).id) } },
        )
    }

    @Test
    fun `the right column holds the More options heading, the rows card and About`() {
        assertEquals(
            listOf("homeMoreOptionsHeading", "homeMoreOptionsCard", "aboutButton"),
            column(R.id.homeRightColumn).let { c -> (0 until c.childCount).map { name(c.getChildAt(it).id) } },
        )
    }

    @Test
    fun `reading order is the left column fully, then the right column`() {
        val root = activity.findViewById<View>(android.R.id.content)
        val order = documentOrder(root)
        val expected = listOf(
            R.id.liveGuidanceButton, R.id.imageScanButton, R.id.clipboardImageButton, R.id.lastResultText,
            R.id.scanStatusText, R.id.homeMoreOptionsHeading, R.id.practiceButton, R.id.channelSettingsButton,
            R.id.helpButton, R.id.aboutButton,
        )

        assertEquals(expected.map { name(it) }, order.filter { it in expected }.map { name(it) })
    }

    @Test
    fun `the focusable views come in the left column, then the right column`() {
        val actions = listOf(
            R.id.liveGuidanceButton,
            R.id.imageScanButton,
            R.id.clipboardImageButton,
            R.id.practiceButton,
            R.id.channelSettingsButton,
            R.id.helpButton,
            R.id.aboutButton,
        )
        val focusables = ArrayList<View>()
        activity.findViewById<View>(android.R.id.content).addFocusables(focusables, View.FOCUS_FORWARD, View.FOCUSABLES_ALL)
        val visited = focusables.map { it.id }.filter { it in actions }

        assertEquals(actions.map { name(it) }, visited.map { name(it) })
    }

    @Test
    fun `the heading is an accessibility heading with the same text`() {
        val heading = activity.findViewById<TextView>(R.id.homeMoreOptionsHeading)

        assertEquals(activity.getString(R.string.home_more_options_heading), heading.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(heading))
    }

    @Test
    fun `the camera button is primary and 76dp (a 64dp fill), the outlined ones 60dp and the rows 48dp`() {
        assertEquals((76 * density).toInt(), activity.findViewById<Button>(R.id.liveGuidanceButton).minHeight)
        listOf(R.id.imageScanButton, R.id.clipboardImageButton)
            .forEach { assertEquals((60 * density).toInt(), activity.findViewById<Button>(it).minHeight, name(it)) }
        listOf(R.id.practiceButton, R.id.channelSettingsButton, R.id.helpButton, R.id.aboutButton)
            .forEach { assertEquals((48 * density).toInt(), activity.findViewById<Button>(it).minHeight, name(it)) }
    }

    @Test
    fun `the whole screen scrolls once and both columns sit inside it, with the toolbar outside`() {
        val scroll = column(R.id.homeLeftColumn).parent.parent as ScrollView

        assertEquals(1, scroll.childCount)
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, scroll.getChildAt(0).layoutParams.width)
        assertNotNull(activity.findViewById<View>(R.id.toolbar))
        assertNull(
            generateSequence(activity.findViewById<View>(R.id.toolbar).parent as? View) { it.parent as? View }
                .firstOrNull { it is ScrollView }
        )
    }

    @Test
    fun `the column divider is decorative and hidden from TalkBack`() {
        assertEquals(
            View.IMPORTANT_FOR_ACCESSIBILITY_NO,
            activity.findViewById<View>(R.id.homeColumnsDivider).importantForAccessibility,
        )
    }
}

@Config(sdk = [35], qualifiers = "en-land-notnight")
class LightHomeLandscapeLayoutTest : HomeLandscapeLayoutContract()

@Config(sdk = [35], qualifiers = "en-land-night")
class DarkHomeLandscapeLayoutTest : HomeLandscapeLayoutContract()

@Config(sdk = [35], qualifiers = "es-land")
class SpanishHomeLandscapeLayoutTest : HomeLandscapeLayoutContract()
