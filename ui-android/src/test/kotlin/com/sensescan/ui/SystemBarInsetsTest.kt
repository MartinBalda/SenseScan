package com.sensescan.ui

import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.Insets
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.appcompat.app.AppCompatActivity
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Edge-to-edge is enforced from targetSdk 35 and has no opt-out at 36, and these screens
 * run inside host apps with the host's targetSdk. So each screen must pad its own content
 * clear of the system bars and the display cutout, whatever the host targets.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class SystemBarInsetsTest {

    private val bars = Insets.of(0, 63, 0, 126)
    private val cutout = Insets.of(40, 0, 52, 0)

    private fun root(activity: AppCompatActivity): View =
        activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)

    private fun insets(): WindowInsetsCompat = WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.systemBars(), bars)
        .setInsets(WindowInsetsCompat.Type.displayCutout(), cutout)
        .build()

    /** Padding the root gains when the system reports bars and a cutout: [left, top, right, bottom]. */
    private fun addedPadding(activity: AppCompatActivity): List<Int> {
        val root = root(activity)
        ViewCompat.dispatchApplyWindowInsets(root, WindowInsetsCompat.Builder().build())
        val before = listOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom)
        ViewCompat.dispatchApplyWindowInsets(root, insets())
        val after = listOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom)
        return after.zip(before) { a, b -> a - b }
    }

    private val expected = listOf(40, 63, 52, 126)

    @Test
    fun `the scan screen pads its content clear of the bars and the cutout`() {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().get()
        assertEquals(expected, addedPadding(activity))
    }

    @Test
    fun `the image scan screen pads its content clear of the bars and the cutout`() {
        // ImageScanActivity builds an ML Kit reader in onCreate, which needs ML Kit started.
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().get()
        assertEquals(expected, addedPadding(activity))
    }

    @Test
    fun `the channel settings screen pads its content clear of the bars and the cutout`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()
        assertEquals(expected, addedPadding(activity))
    }
}
