package com.sensescan.ui

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Every toolbar of the library shows the host app's own icon and name, read at runtime so
 * the library never hardcodes SenseScan's brand. The brand is decorative: it is hidden from
 * a screen reader, which would otherwise announce the app name before every screen title.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class BrandHeaderTest {

    private fun hostLabel(): String {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        return context.applicationInfo.loadLabel(context.packageManager).toString()
    }

    private fun assertBrandShown(root: View) {
        val brand = root.findViewById<View>(R.id.sensescanBrand)
        val icon = root.findViewById<ImageView>(R.id.sensescanBrandIcon)
        val name = root.findViewById<TextView>(R.id.sensescanBrandName)
        assertNotNull(brand, "brand container")
        assertEquals(View.VISIBLE, brand.visibility)
        assertNotNull(icon.drawable, "brand icon")
        assertEquals(hostLabel(), name.text.toString(), "brand text is the host label")
        assertTrue(hostLabel().isNotEmpty())
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, brand.importantForAccessibility)
        assertFalse(ViewCompat.isAccessibilityHeading(brand))
        assertFalse(ViewCompat.isAccessibilityHeading(name))
    }

    @Test
    fun `the channel settings toolbar shows the brand and keeps its heading`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).setup().get()

        assertBrandShown(activity.findViewById(R.id.toolbar))
        assertTrue(ViewCompat.isAccessibilityHeading(activity.findViewById(R.id.toolbarHeading)))
    }

    @Test
    fun `the image scan toolbar shows the brand`() {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().get()

        assertBrandShown(activity.findViewById(R.id.toolbar))
    }
}
