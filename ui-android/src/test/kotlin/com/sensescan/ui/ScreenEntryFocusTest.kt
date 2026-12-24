package com.sensescan.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * F2: with TalkBack on, a screen's first heading holds accessibility focus when the screen
 * opens, instead of the toolbar's "Navigate up" button. First creation only: a rotation
 * (recreation) must not move the person's place.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScreenEntryFocusTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun manager() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    @Before
    fun init() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        MlKitContext.initializeIfNeeded(context)
    }

    private fun touchExploration(on: Boolean) {
        manager().setEnabled(on)
        manager().setTouchExplorationEnabled(on)
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    private fun <T : Activity> open(type: Class<T>, intent: Intent? = null): ActivityController<T> {
        val controller = if (intent == null) Robolectric.buildActivity(type) else Robolectric.buildActivity(type, intent)
        return controller.setup().also { settle() }
    }

    private fun Activity.heading(id: Int) = findViewById<TextView>(id)

    // -- Settings -----------------------------------------------------------------------

    @Test
    fun `settings focuses its heading on first creation with touch exploration on`() {
        touchExploration(true)

        val activity = open(ChannelSettingsActivity::class.java).get()

        assertTrue(activity.heading(R.id.toolbarHeading).isAccessibilityFocused)
    }

    @Test
    fun `settings does not focus its heading with touch exploration off`() {
        touchExploration(false)

        val activity = open(ChannelSettingsActivity::class.java).get()

        assertFalse(activity.heading(R.id.toolbarHeading).isAccessibilityFocused)
    }

    @Test
    fun `settings does not focus its heading again after a rotation`() {
        touchExploration(true)
        val controller = open(ChannelSettingsActivity::class.java)

        controller.recreate()
        settle()

        assertFalse(controller.get().heading(R.id.toolbarHeading).isAccessibilityFocused)
    }

    @Test
    fun `settings opened for the lookup shortcut leaves focus to the lookup section`() {
        touchExploration(true)
        val intent = lookupSettingsIntent(context)

        val activity = open(ChannelSettingsActivity::class.java, intent).get()

        assertFalse(activity.heading(R.id.toolbarHeading).isAccessibilityFocused)
    }

    // -- Image or file screen -----------------------------------------------------------

    @Test
    fun `the image or file screen focuses its heading on first creation with touch exploration on`() {
        touchExploration(true)

        val activity = open(ImageScanActivity::class.java).get()

        assertTrue(activity.heading(R.id.imageScanHeading).isAccessibilityFocused)
    }

    @Test
    fun `the image or file screen does not focus its heading with touch exploration off`() {
        touchExploration(false)

        val activity = open(ImageScanActivity::class.java).get()

        assertFalse(activity.heading(R.id.imageScanHeading).isAccessibilityFocused)
    }

    @Test
    fun `the image or file screen does not focus its heading again after a rotation`() {
        touchExploration(true)
        val controller = open(ImageScanActivity::class.java)

        controller.recreate()
        settle()

        assertFalse(controller.get().heading(R.id.imageScanHeading).isAccessibilityFocused)
    }

    @Test
    fun `a direct gallery entry leaves focus to the picker and its result`() {
        touchExploration(true)
        val intent = Intent(context, ImageScanActivity::class.java).putExtra(ImageScanActivity.EXTRA_DIRECT_SOURCE, "GALLERY")

        val activity = open(ImageScanActivity::class.java, intent).get()

        assertFalse(activity.heading(R.id.imageScanHeading).isAccessibilityFocused)
    }
}
