package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import androidx.camera.view.PreviewView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * With TalkBack on, once a code has been read TalkBack's accessibility focus must be on
 * the result text, not left on the toolbar's "Navigate up" button. Asserted through
 * [View.isAccessibilityFocused], which Robolectric tracks for real when accessibility is on.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ResultFocusTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun manager() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    @Before
    fun talkBackOn() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        manager().setEnabled(true)
        manager().setTouchExplorationEnabled(true)
    }

    @After
    fun drain() {
        repeat(10) {
            runCatching { shadowOf(Looper.getMainLooper()).idle() }
            Thread.sleep(50)
        }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun scan(): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).setup().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        shadowOf(Looper.getMainLooper()).idle()
        return activity
    }

    private fun imageScan(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(context)
        return Robolectric.buildActivity(ImageScanActivity::class.java).setup().get()
    }

    private fun showOutcome(activity: ImageScanActivity, outcome: ImageScanOutcome) {
        val setOutcome = ImageScanActivity::class.java.getDeclaredMethod("setOutcome", ImageScanOutcome::class.java)
        setOutcome.isAccessible = true
        setOutcome.invoke(activity, outcome)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `scan moves accessibility focus to the decoded text after a decode`() {
        val activity = scan()
        val title = activity.findViewById<TextView>(R.id.scanTitle)
        assertTrue(title.isAccessibilityFocused, "before a result the title holds focus")

        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()

        val result = activity.findViewById<TextView>(R.id.decodedValueText)
        assertTrue(result.isAccessibilityFocused, "the decoded text holds accessibility focus")
        assertFalse(title.isAccessibilityFocused)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, activity.findViewById<PreviewView>(R.id.previewView).importantForAccessibility)
    }

    @Test
    fun `scan does not read the result a second time through the app voice when TalkBack reads the focus`() {
        val activity = scan()
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance()
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(shadowOf(tts).lastSpokenText.orEmpty().contains("hello"), "TalkBack reads the focused text, the app stays silent")
    }

    @Test
    fun `image scan focuses the outcome after a code is read`() {
        val activity = imageScan()
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(activity.findViewById<TextView>(R.id.imageScanOutcomeText).isAccessibilityFocused)
    }

    @Test
    fun `image scan still reads a repeated outcome although focus is already on it`() {
        val activity = imageScan()
        showOutcome(activity, ImageScanOutcome.NONE)
        val outcomeText = activity.findViewById<TextView>(R.id.imageScanOutcomeText).text.toString()
        val before = manager().sentAccessibilityEvents.size

        showOutcome(activity, ImageScanOutcome.NONE)

        val announced = manager().sentAccessibilityEvents.drop(before).any { event ->
            event.eventType == android.view.accessibility.AccessibilityEvent.TYPE_ANNOUNCEMENT &&
                event.text.joinToString(" ").contains(outcomeText)
        }
        assertTrue(announced, "the second identical outcome is announced, since focus does not move")
    }

    @Test
    fun `image scan focuses the outcome for no code, several codes and no clipboard image`() {
        for (outcome in listOf(ImageScanOutcome.NONE, ImageScanOutcome.SEVERAL, ImageScanOutcome.NO_CLIPBOARD_IMAGE)) {
            val activity = imageScan()
            showOutcome(activity, outcome)
            assertTrue(
                activity.findViewById<TextView>(R.id.imageScanOutcomeText).isAccessibilityFocused,
                "outcome $outcome holds accessibility focus",
            )
        }
    }

    // -- After a picker: TalkBack places its own focus when the screen's window comes back, so the
    // outcome's focus must wait for that window, or TalkBack moves it to any other view.

    private val pickedUri = android.net.Uri.parse("content://images/image/1")

    /** The image screen with its window focus away, as while the gallery picker is open. */
    private fun imageScanBehindPicker(): org.robolectric.android.controller.ActivityController<ImageScanActivity> {
        MlKitContext.initializeIfNeeded(context)
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).setup()
        controller.windowFocusChanged(true)
        controller.windowFocusChanged(false)
        return controller
    }

    @Test
    fun `a picked image's result read before the window is back focuses the outcome once the window returns`() {
        val controller = imageScanBehindPicker()
        val activity = controller.get()
        val outcome = activity.findViewById<TextView>(R.id.imageScanOutcomeText)
        activity.onImagePicked(pickedUri)

        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(outcome.isAccessibilityFocused, "the picker's window is still closing: no focus request yet")

        controller.windowFocusChanged(true)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(outcome.isAccessibilityFocused, "once the screen has its window back, focus goes to the outcome")
    }

    @Test
    fun `a picked image whose window returns while still reading focuses the outcome when the result arrives`() {
        val controller = imageScanBehindPicker()
        val activity = controller.get()
        val outcome = activity.findViewById<TextView>(R.id.imageScanOutcomeText)
        activity.onImagePicked(pickedUri)

        controller.windowFocusChanged(true)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(outcome.isAccessibilityFocused, "nothing to say yet: \"Reading the image\" does not take focus")

        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(outcome.isAccessibilityFocused, "with the window back, focus goes to the outcome as it arrives")
    }

    // -- TalkBack restores its own last focus a few hundred milliseconds after the window returns
    // (seen on a Moto G9 Plus: 170-510 ms after the outcome was focused). The outcome takes it back
    // within a short guard after a picker; past the guard, or without a picker, a focus move stays.

    private fun pickedResultFocused(): ImageScanActivity {
        val controller = imageScanBehindPicker()
        val activity = controller.get()
        activity.onImagePicked(pickedUri)
        controller.windowFocusChanged(true)
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.findViewById<TextView>(R.id.imageScanOutcomeText).isAccessibilityFocused)
        return activity
    }

    private fun moveFocusTo(view: View) {
        view.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `focus taken from a picked image's outcome right after the window returns goes back to it`() {
        val activity = pickedResultFocused()
        val outcome = activity.findViewById<TextView>(R.id.imageScanOutcomeText)

        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
        moveFocusTo(activity.findViewById(R.id.imageScanHeading))

        assertTrue(outcome.isAccessibilityFocused, "TalkBack's restored focus is taken back by the outcome")
    }

    @Test
    fun `focus moved after the guard stays where it was moved`() {
        val activity = pickedResultFocused()
        val heading = activity.findViewById<TextView>(R.id.imageScanHeading)

        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(2000))
        moveFocusTo(heading)

        assertTrue(heading.isAccessibilityFocused, "past the guard, the person's own move stays")
    }

    @Test
    fun `without a picker a focus move right after the outcome stays`() {
        val activity = imageScan()
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()
        val heading = activity.findViewById<TextView>(R.id.imageScanHeading)

        moveFocusTo(heading)

        assertTrue(heading.isAccessibilityFocused, "no window came back, so nothing is guarded")
    }
}
