package com.sensescan.ui

import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A dialog's title works as the heading of what TalkBack reads next, so it must be announced
 * as a heading, not as plain text.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class DialogHeadingsTest {

    private fun titleOf(dialog: AlertDialog): TextView =
        assertNotNull(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "the dialog shows a title")

    @Test
    fun `a dialog shown with its title as a heading announces the title as a heading`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).setup().get()

        val dialog = AlertDialog.Builder(activity).setTitle("A title").setMessage("A message").showWithHeadingTitle()

        assertEquals("A title", titleOf(dialog).text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(titleOf(dialog)))
    }

    @Test
    fun `the clear saved data confirmation title is a heading`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().start().resume().visible().get()

        activity.findViewById<Button>(R.id.clearSavedDataButton).performClick()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog

        assertEquals("Clear saved data", titleOf(dialog).text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(titleOf(dialog)))
    }
}
