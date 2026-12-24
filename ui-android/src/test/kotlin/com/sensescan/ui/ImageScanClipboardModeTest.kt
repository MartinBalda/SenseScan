package com.sensescan.ui

import android.app.Application
import android.content.Intent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The clipboard mode of [ImageScanActivity] is titled for what it does, and an empty
 * clipboard leaves only the message (plus the toolbar's up arrow), because "Choose another
 * image" and "Paste from clipboard" mean nothing there. Gallery mode is unchanged.
 *
 * The outcomes the activity cannot reach without ML Kit decoding a real image are driven
 * through its private `setOutcome`, the single place every outcome goes through.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ImageScanClipboardModeTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun clipboardActivity(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(context)
        val intent: Intent = ImageScanActivity.intentForClipboardImage(context)
        return Robolectric.buildActivity(ImageScanActivity::class.java, intent).create().get()
    }

    private fun galleryActivity(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(context)
        return Robolectric.buildActivity(ImageScanActivity::class.java).create().get()
    }

    private fun actionLabels(activity: ImageScanActivity): List<String> {
        val container = activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer)
        return container.shownButtons().map { it.text.toString() }
    }

    private fun showOutcome(activity: ImageScanActivity, outcome: ImageScanOutcome) {
        val setOutcome = ImageScanActivity::class.java.getDeclaredMethod("setOutcome", ImageScanOutcome::class.java)
        setOutcome.isAccessible = true
        setOutcome.invoke(activity, outcome)
    }

    private val chooseAndPaste = listOf("Choose another image or file", "Paste from clipboard")

    @Test
    fun `clipboard mode reads Read code from the clipboard as heading and window title`() {
        val activity = clipboardActivity()

        val heading = activity.findViewById<TextView>(R.id.imageScanHeading)
        assertEquals("Read code from the clipboard", heading.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(heading))
        assertEquals("Read code from the clipboard", activity.title.toString())
    }

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `clipboard mode reads Leer codigo del portapapeles in Spanish`() {
        val activity = clipboardActivity()

        val heading = activity.findViewById<TextView>(R.id.imageScanHeading)
        assertEquals("Leer código del portapapeles", heading.text.toString())
        assertEquals("Leer código del portapapeles", activity.title.toString())
    }

    @Test
    fun `an empty clipboard shows only the message`() {
        val activity = clipboardActivity()

        activity.onWindowFocusChanged(true)

        val message = activity.findViewById<TextView>(R.id.imageScanOutcomeText).text.toString()
        assertEquals("There is no image on the clipboard.", message)
        assertEquals(emptyList(), actionLabels(activity))
    }

    @Test
    fun `a code found on the clipboard keeps use, choose another and paste`() {
        val activity = clipboardActivity()
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        assertEquals(listOf("Choose another image or file", "Read details", "Accept and go back", "Copy", "Paste from clipboard"), actionLabels(activity))
    }

    @Test
    fun `an image with no code, an unreadable image and several codes keep choose another and paste`() {
        listOf(ImageScanOutcome.NONE, ImageScanOutcome.FAILURE, ImageScanOutcome.SEVERAL).forEach { outcome ->
            val activity = clipboardActivity()

            showOutcome(activity, outcome)

            assertEquals(chooseAndPaste, actionLabels(activity), outcome.name)
        }
    }

    @Test
    fun `gallery mode keeps its (image or file) title and its choose another and paste actions`() {
        val activity = galleryActivity()

        val heading = activity.findViewById<TextView>(R.id.imageScanHeading)
        assertEquals("Read a code from an image or file", heading.text.toString())
        assertEquals("Read a code from an image or file", activity.title.toString())
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        assertEquals(listOf("Choose another image or file", "Read details", "Accept and go back", "Copy", "Paste from clipboard"), actionLabels(activity))
        showOutcome(activity, ImageScanOutcome.NONE)
        assertEquals(chooseAndPaste, actionLabels(activity))
    }

    @Test
    fun `gallery mode keeps choose another and paste after an empty clipboard paste`() {
        val activity = galleryActivity()

        showOutcome(activity, ImageScanOutcome.NO_CLIPBOARD_IMAGE)

        assertEquals(chooseAndPaste, actionLabels(activity))
    }
}
