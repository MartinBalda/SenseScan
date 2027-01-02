package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.Button
import android.widget.ImageView
import androidx.camera.view.PreviewView
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

/**
 * M4: the camera's last frame must not be left on the result screen as a stale surface (it
 * redraws stretched when the screen scrolls). When a read is accepted the current frame is
 * captured and shown in a fixed-scale image in the preview's place; the preview is hidden
 * meanwhile. Without a frame, both stay hidden rather than show a stale surface. "Scan again"
 * brings the live preview back and drops the image. Robolectric draws no camera frame, so a
 * test seam supplies the bitmap; the visibility contract is what is checked here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanActivityFrozenPreviewTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun denyCamera() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    @After
    fun drainCamera() {
        repeat(10) {
            runCatching { shadowOf(Looper.getMainLooper()).idle() }
            Thread.sleep(50)
        }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun started(frame: Bitmap?): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        activity.capturePreviewFrame = { frame }
        return activity
    }

    private fun decode(activity: ScanActivity) =
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

    private fun preview(activity: ScanActivity) = activity.findViewById<PreviewView>(R.id.previewView)

    private fun still(activity: ScanActivity) = activity.findViewById<ImageView>(R.id.frozenPreview)

    private fun shownBitmap(activity: ScanActivity) = (still(activity).drawable as BitmapDrawable).bitmap

    private fun frame() = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)

    @Test
    fun `while scanning the live preview shows and the still image does not`() {
        val activity = started(frame())

        assertEquals(View.VISIBLE, preview(activity).visibility)
        assertEquals(View.GONE, still(activity).visibility)
    }

    @Test
    fun `a read shows the captured frame in a fixed centre-crop image and hides the live preview`() {
        val captured = frame()
        val activity = started(captured)

        decode(activity)

        assertEquals(View.GONE, preview(activity).visibility)
        assertEquals(View.VISIBLE, still(activity).visibility)
        assertEquals(ImageView.ScaleType.CENTER_CROP, still(activity).scaleType)
        assertSame(captured, shownBitmap(activity))
    }

    @Test
    fun `the still image is hidden from TalkBack like the preview was`() {
        val activity = started(frame())

        decode(activity)

        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, still(activity).importantForAccessibility)
        assertNull(still(activity).contentDescription)
    }

    @Test
    fun `the still image has the preview's width and is 200dp high, so the result actions fit`() {
        val activity = started(frame())

        decode(activity)

        assertEquals((200 * activity.resources.displayMetrics.density).toInt(), still(activity).layoutParams.height)
        assertEquals(preview(activity).layoutParams.width, still(activity).layoutParams.width)
    }

    @Test
    fun `without a frame to capture both stay hidden rather than show a stale surface`() {
        val activity = started(null)

        decode(activity)

        assertEquals(View.GONE, preview(activity).visibility)
        assertEquals(View.GONE, still(activity).visibility)
        assertNull(still(activity).drawable)
    }

    @Test
    fun `Scan again hides the image, drops the frame and brings the live preview back`() {
        val activity = started(frame())
        decode(activity)

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()

        assertEquals(View.VISIBLE, preview(activity).visibility)
        assertEquals(View.GONE, still(activity).visibility)
        assertNull(still(activity).drawable, "the bitmap reference is dropped")
    }

    @Test
    fun `Scan again after a read with no frame still brings the live preview back`() {
        val activity = started(null)
        decode(activity)

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()

        assertEquals(View.VISIBLE, preview(activity).visibility)
        assertEquals(View.GONE, still(activity).visibility)
    }

    @Test
    fun `a second read shows its own frame`() {
        val first = frame()
        val second = frame()
        var next = first
        val activity = started(null)
        activity.capturePreviewFrame = { next }
        decode(activity)
        activity.findViewById<Button>(R.id.scanAgainButton).performClick()
        next = second

        decode(activity)

        assertSame(second, shownBitmap(activity))
    }

    @Test
    fun `a result restored after a rotation never shows the stale preview, and no bitmap is saved`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        controller.get().capturePreviewFrame = { frame() }
        decode(controller.get())
        val saved = Bundle()
        controller.saveInstanceState(saved)

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(saved).get()

        assertEquals(View.GONE, preview(recreated).visibility)
        assertEquals(View.GONE, still(recreated).visibility)
        @Suppress("DEPRECATION")
        assertTrue(saved.keySet().none { saved.get(it) is Bitmap }, "no bitmap in the saved state")
    }

    @Test
    fun `Scan again after a rotation brings the live preview back`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        decode(controller.get())
        val saved = Bundle()
        controller.saveInstanceState(saved)
        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(saved).get()

        recreated.findViewById<Button>(R.id.scanAgainButton).performClick()

        assertEquals(View.VISIBLE, preview(recreated).visibility)
        assertEquals(View.GONE, still(recreated).visibility)
    }
}
