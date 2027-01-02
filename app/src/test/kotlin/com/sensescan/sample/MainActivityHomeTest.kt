package com.sensescan.sample

import android.app.Activity
import android.view.View
import android.widget.Button
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * H2: the home screen shows only what a user needs; the tuning bench lives on its own
 * practice screen. Ids are resolved by name so the assertions read as the contract
 * ("the home has no tone button") instead of tying the test to the generated R fields.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class MainActivityHomeTest {

    private fun idOf(activity: Activity, name: String): Int =
        activity.resources.getIdentifier(name, "id", activity.packageName)

    /** The view on screen with that id name, or null: an id can exist in the app but not in this layout. */
    private fun viewOf(activity: Activity, name: String): View? =
        idOf(activity, name).takeIf { it != 0 }?.let { activity.findViewById(it) }

    /** Home as it is after the first steps guide was seen, so the screens the buttons open are the first ones started. */
    private fun home(): MainActivity {
        markFirstStepsShown()
        return Robolectric.buildActivity(MainActivity::class.java).setup().get()
    }

    @Test
    fun `home keeps the real actions`() {
        val activity = home()

        listOf("liveGuidanceButton", "imageScanButton", "channelSettingsButton", "practiceButton").forEach { name ->
            assertNotNull(viewOf(activity, name), "$name is on the home screen")
        }
    }

    @Test
    fun `home no longer carries the tuning bench`() {
        val activity = home()

        listOf(
            "playStopButton",
            "moveLeftButton",
            "moveUpButton",
            "moveCloserButton",
            "stateSearchingButton",
            "speakSightedButton",
            "capabilityReportText",
            "speechStatusText",
        ).forEach { name ->
            assertNull(viewOf(activity, name), "$name moved to the practice screen")
        }
    }

    @Test
    fun `the scan button is called Scan with the camera`() {
        val activity = home()

        val label = activity.findViewById<Button>(idOf(activity, "liveGuidanceButton")).text.toString()

        assertEquals("Scan with the camera", label)
    }

    @Test
    fun `the image button says it also reads files`() {
        val activity = home()

        val button = activity.findViewById<Button>(idOf(activity, "imageScanButton"))

        assertEquals("Read code from an image or file", button.text.toString())
    }

    @Test
    fun `the practice button opens the practice screen`() {
        val activity = home()

        activity.findViewById<Button>(idOf(activity, "practiceButton")).performClick()

        val started = shadowOf(activity).nextStartedActivity
        assertEquals("com.sensescan.sample.PracticeActivity", started.component?.className)
    }

    @Test
    fun `the clipboard button follows the image button and opens the clipboard mode`() {
        val activity = home()

        val button = activity.findViewById<Button>(idOf(activity, "clipboardImageButton"))
        assertNotNull(button, "clipboardImageButton is on the home screen")
        assertEquals("Read code from the clipboard", button.text.toString())
        val order = listOf("imageScanButton", "clipboardImageButton").map { name ->
            val view = viewOf(activity, name)!!
            (view.parent as android.view.ViewGroup).indexOfChild(view)
        }
        assertEquals(order[0] + 1, order[1])

        button.performClick()

        val started = shadowOf(activity).nextStartedActivityForResult.intent
        assertEquals("com.sensescan.ui.ImageScanActivity", started.component?.className)
        assertEquals(true, started.getBooleanExtra("com.sensescan.ui.EXTRA_IMAGE_SCAN_CLIPBOARD_MODE", false))
    }
}
