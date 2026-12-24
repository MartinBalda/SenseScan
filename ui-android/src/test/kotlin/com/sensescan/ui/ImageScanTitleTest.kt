package com.sensescan.ui

import android.widget.TextView
import androidx.appcompat.app.ActionBar
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The image screen's title is its first heading, like the camera screen: a toolbar title
 * repeating the same words would make TalkBack read the title twice in a row.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ImageScanTitleTest {

    @Test
    fun `the image scan screen shows its title once, as a heading`() {
        // ImageScanActivity builds an ML Kit reader in onCreate, which needs ML Kit started.
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().get()

        // The toolbar carries only the up arrow: its own title stays hidden.
        val toolbarTitleShown = (activity.supportActionBar?.displayOptions ?: 0) and ActionBar.DISPLAY_SHOW_TITLE != 0
        assertEquals(false, toolbarTitleShown, "no toolbar title repeats the heading")
        val heading = activity.findViewById<TextView>(R.id.imageScanHeading)
        assertEquals("Read a code from an image or file", heading.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(heading))
    }
}
