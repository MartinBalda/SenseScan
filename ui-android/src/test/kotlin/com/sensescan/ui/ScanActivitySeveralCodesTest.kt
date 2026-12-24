package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.camera.view.PreviewView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.state.DetectionFrame
import com.sensescan.scanner.DecodedBarcode
import com.sensescan.ui.lookup.HttpResponse
import com.sensescan.ui.lookup.HttpTransport
import com.sensescan.ui.lookup.ProductLookupClient
import java.util.concurrent.Executor
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * M5: when the live camera reads two or more different codes at once, the scan stops, says how
 * many it found, and offers one button per code with its type and content, like the image
 * screen's several-codes outcome. Picking one shows that code's normal single result. What
 * the camera does to gather the codes is covered by `CodeGathererTest`; ML Kit and CameraX do
 * not run under Robolectric, so these tests start from the callback the camera delivers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanActivitySeveralCodesTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private val ean = DecodedBarcode("7790895000997", Barcode.FORMAT_EAN_13, ScannedContent.ProductNumber("7790895000997"))
    private val qr = DecodedBarcode("https://example.test/a", Barcode.FORMAT_QR_CODE, ScannedContent.PlainText("https://example.test/a"))
    private val third = DecodedBarcode("hello", Barcode.FORMAT_QR_CODE, ScannedContent.PlainText("hello"))

    private val eanDescription = "7790895000997, EAN-13 barcode"

    private fun accessibility() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    @Before
    fun setUp() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        LookupSettingsStore(context).setEnabled(false)
        accessibility().setEnabled(false)
        accessibility().setTouchExplorationEnabled(false)
        ShadowLog.clear()
    }

    @After
    fun drain() {
        repeat(10) {
            runCatching { shadowOf(Looper.getMainLooper()).idle() }
            Thread.sleep(50)
        }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun started(shown: Boolean = false): ScanActivity {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        if (shown) controller.resume().visible()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller.get()
    }

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList

    private fun View.buttons(): List<Button> =
        (if (this is Button) listOf(this) else emptyList()) +
            if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).buttons() } else emptyList()

    private fun ScanActivity.choices(): List<String> =
        findViewById<LinearLayout>(R.id.resultActionsContainer).buttons().map { it.text.toString() }

    private fun ScanActivity.choice(label: String): Button =
        findViewById<LinearLayout>(R.id.resultActionsContainer).buttons().first { it.text.toString() == label }

    private fun ScanActivity.outcomeText() = findViewById<TextView>(R.id.decodedValueText).text.toString()

    private fun ScanActivity.severalRead(vararg codes: DecodedBarcode) = simulateSeveralDecodedForTest(codes.toList())

    @Test
    fun `it says how many codes it found and offers one button per code with its type and content`() {
        val activity = started()

        activity.severalRead(ean, qr)

        assertEquals("2 codes found. Choose one.", activity.outcomeText())
        assertEquals(listOf(eanDescription, "https://example.test/a, QR code"), activity.choices())
    }

    @Test
    fun `three codes are three buttons in the order they were read`() {
        val activity = started()

        activity.severalRead(qr, ean, third)

        assertEquals("3 codes found. Choose one.", activity.outcomeText())
        assertEquals(3, activity.choices().size)
        assertEquals(eanDescription, activity.choices()[1])
    }

    @Test
    fun `the list offers neither Copy nor Accept and go back, but keeps Scan again`() {
        val activity = started()

        activity.severalRead(ean, qr)

        assertFalse("Copy" in activity.choices())
        assertEquals(View.GONE, activity.findViewById<View>(R.id.useThisCodeButton).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.scanAgainButton).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.resultDetailsHeading).visibility)
        assertFalse(activity.findViewById<TextView>(R.id.decodedValueText).isTextSelectable)
    }

    @Test
    fun `the app voice says the count when TalkBack is off`() {
        val activity = started()

        activity.severalRead(ean, qr)

        assertTrue(spoken().contains("2 codes found. Choose one."), "spoken: ${spoken()}")
    }

    @Test
    fun `with TalkBack on focus lands on the count and the app voice stays quiet about it`() {
        accessibility().setEnabled(true)
        accessibility().setTouchExplorationEnabled(true)
        val activity = started(shown = true)

        activity.severalRead(ean, qr)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(activity.findViewById<TextView>(R.id.decodedValueText).isAccessibilityFocused, "the outcome text holds focus")
        assertFalse(spoken().contains("2 codes found. Choose one."), "spoken: ${spoken()}")
    }

    @Test
    fun `choosing a code shows its normal single result`() {
        val activity = started()
        activity.severalRead(qr, ean)

        activity.choice(eanDescription).performClick()

        assertEquals("Scanned: $eanDescription.", activity.outcomeText())
        assertTrue(activity.findViewById<TextView>(R.id.decodedValueText).isTextSelectable)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.useThisCodeButton).visibility)
        assertTrue("Copy" in activity.choices())
        assertFalse(activity.choices().contains("https://example.test/a, QR code"), "the list is gone: ${activity.choices()}")
        assertTrue(activity.shownDetailLines().isNotEmpty(), "its details are shown")
        assertTrue(spoken().contains(eanDescription), "the chosen code is spoken: ${spoken()}")
    }

    @Test
    fun `Accept and go back returns the code that was chosen`() {
        val activity = started()
        activity.severalRead(qr, ean)
        activity.choice(eanDescription).performClick()

        activity.findViewById<Button>(R.id.useThisCodeButton).performClick()

        val outcome = parseScanOutcomeIntent(shadowOf(activity).resultCode, shadowOf(activity).resultIntent)
        assertTrue(outcome is ScanOutcome.Used, "outcome: $outcome")
        assertEquals("7790895000997", (outcome as ScanOutcome.Used).result.value)
        assertEquals(eanDescription, outcome.result.description)
        assertTrue(activity.isFinishing)
    }

    @Test
    fun `leaving the list without choosing is a plain cancellation`() {
        val activity = started()

        activity.severalRead(ean, qr)

        assertEquals(ScanOutcome.Cancelled, parseScanOutcomeIntent(shadowOf(activity).resultCode, shadowOf(activity).resultIntent))
    }

    @Test
    fun `leaving after choosing reports a read that was not used`() {
        val activity = started()
        activity.severalRead(ean, qr)

        activity.choice(eanDescription).performClick()

        assertEquals(ScanOutcome.ReadNotUsed, parseScanOutcomeIntent(shadowOf(activity).resultCode, shadowOf(activity).resultIntent))
    }

    @Test
    fun `Scan again from the list clears it and scans afresh`() {
        val activity = started()
        activity.severalRead(ean, qr)

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()

        assertEquals("", activity.outcomeText())
        assertEquals(emptyList(), activity.choices())
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.previewView).visibility)
        // A new read works again: the list did not leave the screen thinking it was finished.
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", null)
        assertTrue(activity.outcomeText().startsWith("Scanned: hello"), activity.outcomeText())
    }

    @Test
    fun `the list hides Torch and Sounds and the still frame stands in for the preview`() {
        val activity = started()
        val captured = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        activity.capturePreviewFrame = { captured }

        activity.severalRead(ean, qr)

        assertEquals(View.GONE, activity.findViewById<View>(R.id.soundsSwitch).visibility)
        assertEquals(View.GONE, activity.findViewById<PreviewView>(R.id.previewView).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<ImageView>(R.id.frozenPreview).visibility)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, activity.findViewById<PreviewView>(R.id.previewView).importantForAccessibility)
    }

    @Test
    fun `choosing a code keeps the frame that was frozen when the list appeared`() {
        val activity = started()
        val first = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        activity.capturePreviewFrame = { first }
        activity.severalRead(ean, qr)
        activity.capturePreviewFrame = { Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888) }

        activity.choice(eanDescription).performClick()

        val shown = (activity.findViewById<ImageView>(R.id.frozenPreview).drawable as android.graphics.drawable.BitmapDrawable).bitmap
        assertEquals(first, shown)
    }

    @Test
    fun `camera frames that arrive after the list do not disturb it`() {
        val activity = started()
        activity.severalRead(ean, qr)

        activity.simulateFrameForTest(DetectionFrame(box = null, decoded = true, timestampMillis = 5_000L))

        assertEquals("2 codes found. Choose one.", activity.outcomeText())
        assertFalse(spoken().contains("Scanned"), "spoken: ${spoken()}")
    }

    @Test
    fun `a list that arrives after a result is ignored`() {
        val activity = started()
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", null)

        activity.severalRead(ean, qr)

        assertTrue(activity.outcomeText().startsWith("Scanned: hello"), activity.outcomeText())
    }

    @Test
    fun `one code is not a list`() {
        val activity = started()

        activity.severalRead(ean)

        assertEquals("", activity.outcomeText())
        assertEquals(emptyList(), activity.choices())
    }

    @Test
    fun `after a rotation the list is still there and a code can still be chosen`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        controller.get().severalRead(ean, qr)
        val saved = Bundle()
        controller.saveInstanceState(saved)

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(saved).get()

        assertEquals("2 codes found. Choose one.", recreated.outcomeText())
        assertEquals(listOf(eanDescription, "https://example.test/a, QR code"), recreated.choices())
        assertEquals(View.GONE, recreated.findViewById<View>(R.id.useThisCodeButton).visibility)
        assertEquals(View.GONE, recreated.findViewById<View>(R.id.previewView).visibility)
        assertEquals(View.GONE, recreated.findViewById<View>(R.id.frozenPreview).visibility)
        assertEquals(ScanOutcome.Cancelled, parseScanOutcomeIntent(shadowOf(recreated).resultCode, shadowOf(recreated).resultIntent))

        recreated.choice(eanDescription).performClick()
        assertEquals("Scanned: $eanDescription.", recreated.outcomeText())
    }

    private class CountingTransport : HttpTransport {
        var calls = 0
            private set

        override fun fetch(url: String): HttpResponse {
            calls++
            return HttpResponse(200, """{"status":0}""")
        }
    }

    private fun ScanActivity.detailTexts(): List<String> {
        return shownDetailLines()
    }

    private fun lookingUp(activity: ScanActivity, transport: HttpTransport) {
        activity.lookupClient = ProductLookupClient(transport = transport, backgroundExecutor = Executor { it.run() }, mainThreadPoster = { it.run() })
    }

    @Test
    fun `a code chosen after a rotation shows the same details and starts the same lookup as before it`() {
        LookupSettingsStore(context).setEnabled(true)

        val beforeController = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        val before = beforeController.get()
        val beforeTransport = CountingTransport()
        lookingUp(before, beforeTransport)
        before.severalRead(ean, qr)
        val saved = Bundle()
        beforeController.saveInstanceState(saved)
        before.choice(eanDescription).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val after = Robolectric.buildActivity(ScanActivity::class.java).create(saved).get()
        val afterTransport = CountingTransport()
        lookingUp(after, afterTransport)
        after.choice(eanDescription).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, beforeTransport.calls, "the lookup starts for an EAN-13 chosen from the list")
        assertEquals(beforeTransport.calls, afterTransport.calls)
        assertEquals(before.detailTexts(), after.detailTexts())
    }

    @Test
    fun `the list never writes the scanned values to the log`() {
        val activity = started()

        activity.severalRead(DecodedBarcode("very secret value", Barcode.FORMAT_QR_CODE, ScannedContent.PlainText("very secret value")), ean)
        activity.choice("very secret value, QR code").performClick()

        assertEquals("Scanned: very secret value, QR code.", activity.outcomeText())

        assertTrue(ShadowLog.getLogs().none { it.msg.contains("very secret value") }, "log: ${ShadowLog.getLogs().map { it.msg }}")
    }
}
