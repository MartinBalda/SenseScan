package com.sensescan.ui

import android.app.Application
import android.content.Context
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.speech.ZoomChange
import com.sensescan.scanner.BarcodeFormatName
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals

/** Z1: the camera screen says and shows when ML Kit's automatic zoom changes the view. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanActivityZoomHintTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val zoomIn = "Zooming in, hold the phone still"
    private val zoomOut = "Zooming out"
    private val normal = "Normal view"

    private fun accessibility() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    @Before
    fun setUp() {
        accessibility().setEnabled(false)
        accessibility().setTouchExplorationEnabled(false)
    }

    private fun scanActivity(): ScanActivity {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller.get()
    }

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList.toList()

    private fun text(activity: ScanActivity) = activity.findViewById<TextView>(R.id.noCodeHintText)

    @Test
    fun `nothing is said when the camera opens`() {
        val activity = scanActivity()
        assertEquals(emptyList(), spoken().filter { it in listOf(zoomIn, zoomOut, normal) })
        assertEquals(View.GONE, text(activity).visibility)
    }

    @Test
    fun `zoom in is spoken and shown`() {
        val activity = scanActivity()
        activity.simulateZoomChangeForTest(ZoomChange.ZOOM_IN)
        assertEquals(listOf(zoomIn), spoken().filter { it == zoomIn })
        assertEquals(View.VISIBLE, text(activity).visibility)
        assertEquals(zoomIn, text(activity).text.toString())
    }

    @Test
    fun `zoom in is added to the queue and never flushes what is being spoken`() {
        val activity = scanActivity()
        activity.simulateZoomChangeForTest(ZoomChange.ZOOM_IN)
        val tts = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        assertEquals(zoomIn, tts.lastSpokenText)
        assertEquals(TextToSpeech.QUEUE_ADD, tts.queueMode)
    }

    @Test
    fun `zoom out and back to normal are spoken once each`() {
        val activity = scanActivity()
        activity.simulateZoomChangeForTest(ZoomChange.ZOOM_IN)
        activity.simulateZoomChangeForTest(ZoomChange.ZOOM_IN)
        activity.simulateZoomChangeForTest(ZoomChange.ZOOM_OUT)
        activity.simulateZoomChangeForTest(ZoomChange.ZOOM_OUT)
        activity.simulateZoomChangeForTest(ZoomChange.BACK_TO_NORMAL)
        assertEquals(listOf(zoomIn, zoomOut, normal), spoken().filter { it in listOf(zoomIn, zoomOut, normal) })
        assertEquals(normal, text(activity).text.toString())
    }

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `the hints are in Spanish`() {
        val activity = scanActivity()
        activity.simulateZoomChangeForTest(ZoomChange.ZOOM_IN)
        assertEquals("Acercando la imagen, mantén el teléfono quieto", text(activity).text.toString())
        activity.simulateZoomChangeForTest(ZoomChange.ZOOM_OUT)
        assertEquals("Alejando la imagen", text(activity).text.toString())
        activity.simulateZoomChangeForTest(ZoomChange.BACK_TO_NORMAL)
        assertEquals("Vista normal", text(activity).text.toString())
    }

    @Test
    fun `Scan again resets silently and allows the zoom in hint once more`() {
        val activity = scanActivity()
        activity.simulateZoomChangeForTest(ZoomChange.ZOOM_IN)
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        val before = spoken().size

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()

        assertEquals(emptyList(), spoken().drop(before.coerceAtMost(spoken().size)).filter { it in listOf(zoomIn, zoomOut, normal) })
        assertEquals(View.GONE, text(activity).visibility)
        activity.simulateZoomChangeForTest(ZoomChange.ZOOM_IN)
        assertEquals(zoomIn, shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).lastSpokenText)
        assertEquals(zoomIn, text(activity).text.toString())
    }

    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idle()

    private fun hintsSpoken() = spoken().filter { it in listOf(zoomIn, zoomOut, normal) }

    @Test
    fun `Scan again resets the scanner zoom to 1x and says and shows nothing`() {
        val activity = scanActivity()
        val scanner = activity.codeScannerForTest
        scanner.suggestZoomForTest(2f)
        idle()
        assertEquals(2f, scanner.zoomRatioForTest)
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        val resets = scanner.zoomResetCountForTest
        val before = hintsSpoken().size

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()
        idle()

        assertEquals(resets + 1, scanner.zoomResetCountForTest)
        assertEquals(1f, scanner.zoomRatioForTest)
        assertEquals(before, hintsSpoken().size)
        assertEquals(View.GONE, text(activity).visibility)
    }

    @Test
    fun `a zoom suggestion that arrives just before Scan again is ignored on the new scan`() {
        val activity = scanActivity()
        val scanner = activity.codeScannerForTest
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        scanner.suggestZoomForTest(2f)

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()
        idle()

        assertEquals(1f, scanner.zoomRatioForTest)
        assertEquals(emptyList(), hintsSpoken())
        assertEquals(View.GONE, text(activity).visibility)
        scanner.suggestZoomForTest(2f)
        idle()
        assertEquals(listOf(zoomIn), hintsSpoken())
    }

    @Test
    fun `no zoom hint while a result is shown`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        activity.simulateZoomChangeForTest(ZoomChange.ZOOM_IN)
        assertEquals(emptyList(), hintsSpoken())
        assertEquals(View.GONE, text(activity).visibility)
    }

    @Test
    fun `no zoom hint while the several codes list is shown`() {
        val activity = scanActivity()
        activity.simulateSeveralDecodedForTest(
            listOf(
                com.sensescan.scanner.DecodedBarcode("a", com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE),
                com.sensescan.scanner.DecodedBarcode("b", com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE),
            ),
        )
        activity.simulateZoomChangeForTest(ZoomChange.ZOOM_IN)
        assertEquals(emptyList(), hintsSpoken())
        assertEquals(View.GONE, text(activity).visibility)
    }

    @Test
    fun `no zoom hint while the low battery dialog is open`() {
        shadowOf(context).grantPermissions(android.Manifest.permission.CAMERA)
        try {
            TorchSettingsStore(context).save(com.sensescan.guidance.torch.TorchMode.ALWAYS_ON)
            val controller = Robolectric.buildActivity(ScanActivity::class.java).create()
            controller.get().batteryStatus = BatteryStatus { BatteryReading(levelPercent = 15, charging = false) }
            controller.start().resume()
            shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
            val activity = controller.get()
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
            assertEquals(true, dialog?.isShowing, "the low battery dialog is open")

            activity.simulateZoomChangeForTest(ZoomChange.ZOOM_IN)

            assertEquals(emptyList(), hintsSpoken())
            assertEquals(View.GONE, text(activity).visibility)
        } finally {
            repeat(10) {
                runCatching { idle() }
                Thread.sleep(50)
            }
            shadowOf(context).denyPermissions(android.Manifest.permission.CAMERA)
        }
    }
}
