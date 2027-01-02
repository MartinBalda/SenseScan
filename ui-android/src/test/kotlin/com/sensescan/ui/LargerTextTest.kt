package com.sensescan.ui

import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.RadioButton
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.Toolbar
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Body text and button labels are 16sp through Theme.SenseScan (the platform
 * default is 14sp), and every toolbar grows with its title instead of keeping a fixed
 * height. Sizes are read at font scale 1.0, so pixels / density is the size in sp.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class LargerTextTest {

    private fun settings() =
        Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().start().resume().visible().get()

    private fun TextView.sizeInSp(): Float = textSize / resources.displayMetrics.scaledDensity

    @Test
    fun `a plain body text is 16sp`() {
        val text = settings().findViewById<TextView>(R.id.vibrationWarningText)

        assertEquals(16f, text.sizeInSp())
    }

    @Test
    fun `a button label is 16sp`() {
        val button = settings().findViewById<Button>(R.id.testVibrationButton)

        assertEquals(16f, button.sizeInSp())
    }

    @Test
    fun `a switch label is 16sp`() {
        val toggle = settings().findViewById<Switch>(R.id.lookupSwitch)

        assertEquals(16f, toggle.sizeInSp())
    }

    @Test
    fun `a radio button label is 16sp`() {
        val radio = settings().findViewById<RadioButton>(R.id.themeLightRadio)

        assertEquals(16f, radio.sizeInSp())
    }

    @Test
    fun `a check box label is 16sp`() {
        val activity = settings()

        val box = CheckBox(activity)

        assertEquals(16f, box.sizeInSp())
    }

    @Test
    fun `a dialog message and its buttons are 16sp`() {
        val activity = settings()

        val dialog = AlertDialog.Builder(activity).setTitle("T").setMessage("A message")
            .setPositiveButton("Yes", null).setNegativeButton("No", null).show()

        assertEquals(16f, dialog.findViewById<TextView>(android.R.id.message)!!.sizeInSp())
        assertEquals(16f, dialog.getButton(AlertDialog.BUTTON_POSITIVE).sizeInSp())
        assertEquals(16f, dialog.getButton(AlertDialog.BUTTON_NEGATIVE).sizeInSp())
        assertNotNull(ShadowDialog.getLatestDialog())
    }

    @Test
    fun `the settings toolbar grows with its title`() {
        val toolbar = settings().findViewById<Toolbar>(R.id.toolbar)

        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, toolbar.layoutParams.height)
        assertEquals(toolbarMinHeight(toolbar), toolbar.minimumHeight)
    }

    @Test
    fun `the up toolbar grows with its title`() {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().get()
        val toolbar = activity.findViewById<Toolbar>(R.id.toolbar)

        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, toolbar.layoutParams.height)
        assertEquals(toolbarMinHeight(toolbar), toolbar.minimumHeight)
    }

    @Test
    fun `the toolbar title follows the system font size`() {
        RuntimeEnvironment.setFontScale(2f)
        val title = settings().findViewById<TextView>(R.id.toolbarHeading)

        // AppCompat's toolbar title is 20dp, which ignores the font size; ours is 20sp.
        // Android 14+ scales large text non-linearly, so 20sp at 2.0 is not exactly 40dp.
        val sizeInDp = title.textSize / title.resources.displayMetrics.density
        assertTrue(sizeInDp > 30f, "the title stayed at $sizeInDp dp")
    }

    @Test
    fun `settings section headings are bold so they stand out from 16sp body text`() {
        val activity = settings()
        val headings = listOf(
            R.id.guidanceSectionHeading,
            R.id.lookupSectionHeading,
            R.id.torchSectionHeading,
            R.id.voiceSectionHeading,
            R.id.languageSectionHeading,
            R.id.themeSectionHeading,
        )

        for (id in headings) {
            val heading = activity.findViewById<TextView>(id)
            val name = activity.resources.getResourceEntryName(id)
            // Typeface.isBold is not reliable under Robolectric; the style bits are.
            val style = heading.typeface?.style ?: 0
            assertTrue(style and android.graphics.Typeface.BOLD != 0, "$name is not bold")
            assertEquals(18f, heading.sizeInSp())
        }
    }

    @Test
    fun `a switch keeps at least 16dp between its label and the switch`() {
        val toggle = settings().findViewById<Switch>(R.id.guidanceTonesSwitch)

        val paddingDp = toggle.switchPadding / toggle.resources.displayMetrics.density
        assertTrue(paddingDp >= 16f, "switchPadding is $paddingDp dp")
    }

    private fun toolbarMinHeight(toolbar: Toolbar): Int {
        val value = android.util.TypedValue()
        toolbar.context.theme.resolveAttribute(androidx.appcompat.R.attr.actionBarSize, value, true)
        return android.util.TypedValue.complexToDimensionPixelSize(value.data, toolbar.resources.displayMetrics)
    }
}
