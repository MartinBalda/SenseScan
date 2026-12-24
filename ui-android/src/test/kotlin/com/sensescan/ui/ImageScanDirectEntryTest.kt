package com.sensescan.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * D7: integrators can open the image screen straight into the photo picker or the document picker
 * ([GalleryImageScanContract], [FileImageScanContract]). There are no two choices to go back to, so
 * backing out of the first picker ends the screen as a cancellation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ImageScanDirectEntryTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val uri = Uri.parse("content://photos/1")

    @Before
    fun initialiseMlKit() {
        MlKitContext.initializeIfNeeded(context)
    }

    private fun open(contract: androidx.activity.result.contract.ActivityResultContract<Unit, ScanOutcome>): ActivityController<ImageScanActivity> =
        Robolectric.buildActivity(ImageScanActivity::class.java, contract.createIntent(context, Unit)).create()

    private fun buttons(activity: Activity): List<String> {
        val container = activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer)
        return container.shownButtons().map { it.text.toString() }
    }

    private fun click(activity: Activity, label: String) {
        val container = activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer)
        container.shownButtons().first { it.text.toString() == label }.performClick()
    }

    private fun headingOf(activity: Activity) = activity.findViewById<TextView>(R.id.imageScanHeading).text.toString()

    private fun resultOf(activity: Activity): ScanOutcome {
        val shadow = shadowOf(activity)
        return parseScanOutcomeIntent(shadow.resultCode, shadow.resultIntent)
    }

    private val galleryActions = setOf(
        "android.provider.action.PICK_IMAGES",
        "androidx.activity.result.contract.action.PICK_IMAGES",
        Intent.ACTION_OPEN_DOCUMENT,
        Intent.ACTION_GET_CONTENT,
    )

    // -- The contracts -----------------------------------------------------------------------

    @Test
    fun `both contracts launch the image screen and parse like the other outcome contracts`() {
        for (contract in listOf(GalleryImageScanContract(), FileImageScanContract())) {
            assertEquals(ImageScanActivity::class.java.name, contract.createIntent(context, Unit).component?.className)
            assertEquals(ScanOutcome.Cancelled, contract.parseResult(Activity.RESULT_CANCELED, null))
        }
    }

    @Test
    fun `the two choices entry is unchanged and opens no picker`() {
        val activity = open(ImageScanOutcomeContract()).get()

        assertEquals(listOf("Choose from gallery", "Choose a file"), buttons(activity))
        assertNull(shadowOf(activity).nextStartedActivityForResult)
        assertEquals("Read a code from an image or file", headingOf(activity))
    }

    // -- Gallery ---------------------------------------------------------------------------

    @Test
    fun `gallery mode opens the photo picker at once and is titled for an image`() {
        val activity = open(GalleryImageScanContract()).get()

        val intent = assertNotNull(shadowOf(activity).nextStartedActivityForResult).intent
        assertTrue(intent.action in galleryActions, "action: ${intent.action}")
        assertEquals("Read a code from an image", headingOf(activity))
        assertEquals("Read a code from an image", activity.title.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(activity.findViewById(R.id.imageScanHeading)))
    }

    @Test
    fun `backing out of the gallery picker finishes as a cancellation`() {
        val activity = open(GalleryImageScanContract()).get()

        activity.onImagePicked(null)

        assertTrue(activity.isFinishing)
        assertEquals(ScanOutcome.Cancelled, resultOf(activity))
    }

    @Test
    fun `after a gallery read Choose another image reopens the gallery and backing out keeps the result`() {
        val controller = open(GalleryImageScanContract())
        val activity = controller.get()
        shadowOf(activity).nextStartedActivityForResult
        activity.onImagePicked(uri)
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.EAN_13)
        assertTrue("Choose another image" in buttons(activity), buttons(activity).toString())

        click(activity, "Choose another image")
        assertNotNull(shadowOf(activity).nextStartedActivityForResult, "the same picker opens")
        activity.onImagePicked(null)

        assertFalse(activity.isFinishing)
        assertTrue("Choose another image" in buttons(activity), buttons(activity).toString())
        assertEquals("Read a code from an image", headingOf(activity))
    }

    // -- File ------------------------------------------------------------------------------

    @Test
    fun `file mode opens the document picker at once and is titled for a file`() {
        val activity = open(FileImageScanContract()).get()

        val intent = assertNotNull(shadowOf(activity).nextStartedActivityForResult).intent
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        assertTrue("application/pdf" in intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)!!.toList())
        assertEquals("Read a code from a file", headingOf(activity))
    }

    @Test
    fun `backing out of the file picker finishes as a cancellation`() {
        val activity = open(FileImageScanContract()).get()

        activity.onFilePicked(null)

        assertTrue(activity.isFinishing)
        assertEquals(ScanOutcome.Cancelled, resultOf(activity))
    }

    @Test
    fun `after a file read the button says Choose another file and opens the file picker`() {
        val activity = open(FileImageScanContract()).get()
        shadowOf(activity).nextStartedActivityForResult
        activity.onFilePicked(uri) // an unsupported file still ends on a result screen with the button
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertTrue("Choose another file" in buttons(activity), buttons(activity).toString())
        click(activity, "Choose another file")

        assertEquals(Intent.ACTION_OPEN_DOCUMENT, assertNotNull(shadowOf(activity).nextStartedActivityForResult).intent.action)
    }

    // -- Spanish and rotation --------------------------------------------------------------

    @Test
    @Config(qualifiers = "es")
    fun `the direct headings read in Spanish`() {
        assertEquals("Leer código de una imagen", headingOf(open(GalleryImageScanContract()).get()))
        assertEquals("Leer código de un archivo", headingOf(open(FileImageScanContract()).get()))
    }

    @Test
    fun `a rotation keeps the mode, opens no second picker and still cancels on back out`() {
        val controller = open(FileImageScanContract())
        assertNotNull(shadowOf(controller.get()).nextStartedActivityForResult)
        val state = Bundle()
        controller.saveInstanceState(state)
        controller.pause().stop().destroy()

        val rotated = Robolectric.buildActivity(ImageScanActivity::class.java, FileImageScanContract().createIntent(context, Unit)).create(state).get()

        assertNull(shadowOf(rotated).nextStartedActivityForResult, "the picker is still open from before")
        assertEquals("Read a code from a file", headingOf(rotated))
        rotated.onFilePicked(null)
        assertTrue(rotated.isFinishing)
        assertEquals(ScanOutcome.Cancelled, resultOf(rotated))
    }
}
