package com.sensescan.sample

import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The background cards on home: the scan actions and the
 * More options rows each sit on a card. The values come from the canvas board "Fondos" (light
 * and dark). Home no longer has a first-use card: the first steps guide replaces it.
 *
 * The cards are plain layout containers: no focus, no click, no description, so the reading and
 * focus order stay those of the views inside them.
 */
internal data class CardColors(
    val window: Int,
    val card: Int,
    val cardBorder: Int,
    val cardElevationDp: Int,
) {
    companion object {
        val LIGHT = CardColors(
            window = 0xFFF3F7FC.toInt(),
            card = 0xFFFFFFFF.toInt(),
            cardBorder = 0xFFDDE4EC.toInt(),
            cardElevationDp = 0,
        )
        val DARK = CardColors(
            window = 0xFF1E252D.toInt(),
            card = 0xFF28313B.toInt(),
            cardBorder = 0xFF36404B.toInt(),
            cardElevationDp = 0,
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class HomeBackgroundCardsContract internal constructor(
    private val p: Palette,
    private val c: CardColors,
    private val landscape: Boolean,
) {

    private val activity by lazy { Robolectric.buildActivity(MainActivity::class.java).setup().get() }
    private val density get() = activity.resources.displayMetrics.density

    // Ids by name, so a missing view fails a test instead of the compilation.
    private fun id(name: String) = activity.resources.getIdentifier(name, "id", activity.packageName)

    private fun view(name: String): View = assertNotNull(activity.findViewById<View>(id(name)), name)

    private fun group(name: String) = view(name) as ViewGroup

    private fun button(name: String) = view(name) as Button

    private fun dp(value: Int) = (value * density).toInt()

    private fun entry(view: View) = if (view.id == View.NO_ID) "" else activity.resources.getResourceEntryName(view.id)

    private fun childIds(group: ViewGroup) = (0 until group.childCount).map { entry(group.getChildAt(it)) }

    private fun documentOrder(view: View, into: MutableList<String> = mutableListOf()): List<String> {
        if (view.id != View.NO_ID) into += entry(view)
        if (view is ViewGroup) (0 until view.childCount).forEach { documentOrder(view.getChildAt(it), into) }
        return into
    }

    private fun colorOf(name: String): Int {
        val resId = activity.resources.getIdentifier(name, "color", activity.packageName)
        assertTrue(resId != 0, "missing colour $name")
        return activity.getColor(resId)
    }

    private val accent get() = activity.theme.color(androidx.appcompat.R.attr.colorAccent)

    private fun assertContrast(min: Double, a: Int, b: Int, what: String) {
        assertTrue(Contrast.ratio(a, b) >= min, "$what: ${"%.2f".format(Contrast.ratio(a, b))} is below $min")
    }

    // --- Structure -------------------------------------------------------------------------

    @Test
    fun `the scan card holds the three buttons then the result and the status`() {
        assertEquals(
            listOf("liveGuidanceButton", "imageScanButton", "clipboardImageButton", "homeResultLines"),
            childIds(group("homeScanCard")),
        )
        // The two lines share one block, aligned with the buttons; reading order is unchanged.
        assertEquals(listOf("lastResultText", "scanStatusText"), childIds(group("homeResultLines")))
    }

    @Test
    fun `the More options card holds the practice, settings and help rows`() {
        assertEquals(listOf("practiceButton", "channelSettingsButton", "helpButton"), childIds(group("homeMoreOptionsCard")))
    }

    @Test
    fun `the heading is outside the card, directly above it, and About is outside both cards`() {
        val card = group("homeMoreOptionsCard")
        val heading = view("homeMoreOptionsHeading")

        assertTrue(heading.parent !== card, "the heading is not inside the card")
        assertEquals(heading.parent, card.parent)
        val parent = card.parent as ViewGroup
        assertEquals(parent.indexOfChild(heading) + 1, parent.indexOfChild(card))
        assertTrue(view("aboutButton").parent !== card)
        assertTrue(view("aboutButton").parent !== group("homeScanCard"))
    }

    @Test
    fun `the home content is the scan card, then the options group and About, and no first use card`() {
        assertEquals(0, id("firstLaunchCard"), "the first-use card is gone")
        if (landscape) {
            assertEquals(listOf("homeScanCard"), childIds(group("homeLeftColumn")))
            assertEquals(
                listOf("homeMoreOptionsHeading", "homeMoreOptionsCard", "aboutButton"),
                childIds(group("homeRightColumn")),
            )
        } else {
            val content = group("homeScanCard").parent as ViewGroup
            assertEquals(
                listOf("homeScanCard", "homeMoreOptionsHeading", "homeMoreOptionsCard", "aboutButton"),
                childIds(content),
            )
        }
    }

    @Test
    fun `the divider is gone, the cards replace it`() {
        assertEquals(0, id("homeMoreOptionsDivider"))
    }

    @Test
    fun `the reading order is unchanged`() {
        val expected = listOf(
            "liveGuidanceButton", "imageScanButton", "clipboardImageButton", "lastResultText",
            "scanStatusText", "homeMoreOptionsHeading", "practiceButton", "channelSettingsButton", "helpButton",
            "aboutButton",
        )
        val reached = documentOrder(activity.findViewById(android.R.id.content)).filter { it in expected }

        assertEquals(expected, reached)
    }

    @Test
    fun `the focus order is unchanged`() {
        val actions = listOf(
            "liveGuidanceButton",
            "imageScanButton",
            "clipboardImageButton",
            "practiceButton",
            "channelSettingsButton",
            "helpButton",
            "aboutButton",
        )
        val focusables = ArrayList<View>()
        activity.findViewById<View>(android.R.id.content).addFocusables(focusables, View.FOCUS_FORWARD, View.FOCUSABLES_ALL)
        val visited = focusables.filter { it.id != View.NO_ID }.map { entry(it) }

        assertEquals(actions, visited.filter { it in actions })
    }

    @Test
    fun `the cards are plain containers, not focusable, not clickable and with no description`() {
        listOf("homeScanCard", "homeMoreOptionsCard").forEach {
            val card = view(it)
            assertFalse(card.isFocusable, "$it focusable")
            assertFalse(card.isClickable, "$it clickable")
            assertFalse(card.isLongClickable, "$it long clickable")
            assertNull(card.contentDescription, "$it description")
        }
    }

    @Test
    fun `the scan card is padded 12dp with 16dp below, and the rows card 4dp, with 24dp between the cards`() {
        val scan = view("homeScanCard")
        val options = view("homeMoreOptionsCard")

        listOf(scan.paddingStart, scan.paddingTop, scan.paddingEnd).forEach { assertEquals(dp(12), it) }
        // 16dp below: the status line sat too close to the card's edge.
        assertEquals(dp(16), scan.paddingBottom)
        listOf(options.paddingStart, options.paddingTop, options.paddingEnd, options.paddingBottom).forEach {
            assertEquals(dp(4), it)
        }
        assertEquals(dp(24), (scan.layoutParams as LinearLayout.LayoutParams).bottomMargin)
    }

    // --- Colours ---------------------------------------------------------------------------

    @Test
    fun `the home window is the canvas window colour`() {
        assertEquals(c.window, activity.theme.color(android.R.attr.windowBackground))
        assertEquals(c.window, p.window)
    }

    @Test
    fun `the card colours are the canvas ones`() {
        assertEquals(c.card, colorOf("sensescan_color_card"))
        assertEquals(c.cardBorder, colorOf("sensescan_color_card_border"))
        assertEquals(0, activity.resources.getIdentifier("sensescan_color_first_use", "color", activity.packageName))
    }

    @Test
    fun `each card draws its surface and its 1dp border, and no card has a shadow`() {
        listOf("homeScanCard" to 6f, "homeMoreOptionsCard" to 2f).forEach { (name, inner) ->
            val bitmap = view(name).renderAt(200, 160)
            assertEquals(c.card, bitmap.pixelAtDp(inner, 80f, density), "$name surface")
            assertEquals(c.cardBorder, bitmap.pixelAtDp(0.5f, 80f, density), "$name border")
            assertEquals(dp(c.cardElevationDp).toFloat(), view(name).elevation, "$name elevation")
        }
    }

    // --- Contrast, computed from the resolved colours --------------------------------------

    @Test
    fun `text on the scan card and the rows card is at least 4_5 to 1`() {
        listOf("lastResultText", "scanStatusText").forEach {
            assertContrast(4.5, (view(it) as TextView).textColors.enabled(), c.card, it)
        }
        listOf("practiceButton", "channelSettingsButton", "helpButton").forEach {
            assertContrast(4.5, button(it).textColors.enabled(), c.card, it)
        }
        assertContrast(4.5, p.textPrimary, c.card, "primary text on a card")
        assertContrast(4.5, p.textSecondary, c.card, "secondary text on a card")
    }

    @Test
    fun `the camera and the outlined buttons keep 3 to 1 against the scan card and their labels 4_5 to 1`() {
        val camera = button("liveGuidanceButton")
        assertContrast(3.0, camera.renderedFill(), c.card, "camera fill on the card")
        assertContrast(4.5, camera.textColors.enabled(), camera.renderedFill(), "camera label on its fill")
        listOf("imageScanButton", "clipboardImageButton").forEach {
            val colour = button(it).textColors.enabled()
            assertContrast(3.0, colour, c.card, "$it outline and icon on the card")
            assertContrast(4.5, colour, c.card, "$it label on the card")
        }
    }

    @Test
    fun `the row icons and chevrons keep 3 to 1 against the rows card`() {
        listOf("practiceButton", "channelSettingsButton", "helpButton").forEach {
            val tint = androidx.core.widget.TextViewCompat.getCompoundDrawableTintList(button(it))?.enabled()
            assertContrast(3.0, assertNotNull(tint, it), c.card, "$it icon")
        }
    }

    @Test
    fun `the focus ring keeps 3 to 1 against each card`() {
        assertContrast(3.0, accent, c.card, "focus ring on a card")
    }
}

@Config(sdk = [35], qualifiers = "en-notnight")
class LightHomeBackgroundCardsTest : HomeBackgroundCardsContract(Palette.LIGHT, CardColors.LIGHT, landscape = false)

@Config(sdk = [35], qualifiers = "en-night")
class DarkHomeBackgroundCardsTest : HomeBackgroundCardsContract(Palette.DARK, CardColors.DARK, landscape = false)

@Config(sdk = [35], qualifiers = "en-land-notnight")
class LightLandscapeHomeBackgroundCardsTest : HomeBackgroundCardsContract(Palette.LIGHT, CardColors.LIGHT, landscape = true)

@Config(sdk = [35], qualifiers = "en-land-night")
class DarkLandscapeHomeBackgroundCardsTest : HomeBackgroundCardsContract(Palette.DARK, CardColors.DARK, landscape = true)
