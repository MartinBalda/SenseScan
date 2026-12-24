package com.sensescan.sample

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The home screen ends with two buttons: the guide ("How to use SenseScan") and "About".
 * Ids are resolved by name, like [MainActivityHomeTest], so the assertions read as the contract.
 */
@RunWith(RobolectricTestRunner::class)
class MainActivityGuideEntriesTest {

    private fun idOf(activity: Activity, name: String): Int =
        activity.resources.getIdentifier(name, "id", activity.packageName)

    private fun button(activity: Activity, name: String): Button? =
        idOf(activity, name).takeIf { it != 0 }?.let { activity.findViewById<Button>(it) }

    /** Home as it is after the first steps guide was seen, so the screens the buttons open are the first ones started. */
    private fun home(): MainActivity {
        markFirstStepsShown()
        return Robolectric.buildActivity(MainActivity::class.java).setup().get()
    }

    private fun indexInParent(view: View): Int = (view.parent as ViewGroup).indexOfChild(view)

    @Test
    @Config(qualifiers = "en")
    fun `the guide and About buttons are named in English`() {
        val activity = home()

        assertEquals("How to use SenseScan", button(activity, "helpButton")?.text?.toString())
        assertEquals("About", button(activity, "aboutButton")?.text?.toString())
    }

    @Test
    @Config(qualifiers = "es")
    fun `the guide and About buttons are named in Spanish`() {
        val activity = home()

        assertEquals("Cómo usar SenseScan", button(activity, "helpButton")?.text?.toString())
        assertEquals("Acerca de", button(activity, "aboutButton")?.text?.toString())
    }

    @Test
    @Config(qualifiers = "en")
    fun `they close the home screen, after Settings, in that order`() {
        val activity = home()

        // Settings and the guide are the last rows of the More options card; About follows the card.
        val order = listOf("channelSettingsButton", "helpButton").map { name ->
            val view = assertNotNull(button(activity, name), "$name is on the home screen")
            indexInParent(view)
        }
        assertEquals(listOf(order[0], order[0] + 1), order)
        val help = button(activity, "helpButton")!!
        assertEquals((help.parent as ViewGroup).childCount - 1, indexInParent(help), "the guide is the last row")
        val last = button(activity, "aboutButton")!!
        assertEquals((last.parent as ViewGroup).childCount - 1, indexInParent(last), "About is the last control")
        assertEquals(indexInParent(help.parent as View) + 1, indexInParent(last), "About follows the card")
    }

    @Test
    @Config(qualifiers = "en")
    fun `the guide button opens the guide`() {
        val activity = home()

        button(activity, "helpButton")?.performClick()

        assertEquals("com.sensescan.sample.HelpActivity", shadowOf(activity).nextStartedActivity?.component?.className)
    }

    @Test
    @Config(qualifiers = "en")
    fun `the About button opens About`() {
        val activity = home()

        button(activity, "aboutButton")?.performClick()

        assertEquals("com.sensescan.sample.AboutActivity", shadowOf(activity).nextStartedActivity?.component?.className)
    }
}
