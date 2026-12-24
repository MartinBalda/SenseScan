package com.sensescan.ui

import android.app.Application
import android.content.Context
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.scanner.DecodedBarcode
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.state.DetectionFrame
import com.sensescan.scanner.BarcodeFormatName
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowTextToSpeech
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * M3: after about 15 seconds of searching with no code detected, the camera screen says
 * once "No code found yet. Move the phone slowly or turn the product." It is delivered like
 * the first-time hint: through TalkBack when it is on, with the app voice otherwise. It is
 * once per scan and "Scan again" allows it again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanActivityNoCodeHintTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val hint = "No code found yet. Move the phone slowly or turn the product."

    private fun accessibility() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    @Before
    fun setUp() {
        accessibility().setEnabled(false)
        accessibility().setTouchExplorationEnabled(false)
    }

    private fun scanActivity(talkBack: Boolean = false): ScanActivity {
        accessibility().setEnabled(talkBack)
        accessibility().setTouchExplorationEnabled(talkBack)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        if (talkBack) controller.resume().visible()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller.get()
    }

    private fun ScanActivity.nothingInView() =
        simulateFrameForTest(DetectionFrame(box = null, decoded = false, timestampMillis = 0L))

    private fun advanceSeconds(seconds: Long) = ShadowSystemClock.advanceBy(Duration.ofSeconds(seconds))

    private fun spokenHints() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList.filter { it == hint }

    private fun announcedHints(): List<String> =
        accessibility().sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .flatMap { it.text.map(CharSequence::toString) }
            .filter { it == hint }

    @Test
    fun `the app voice says it once after ten seconds with nothing in view`() {
        val activity = scanActivity()
        activity.nothingInView()
        advanceSeconds(9)
        activity.nothingInView()
        assertEquals(emptyList(), spokenHints(), "not before ten seconds")

        advanceSeconds(1)
        activity.nothingInView()
        assertEquals(listOf(hint), spokenHints())

        advanceSeconds(30)
        activity.nothingInView()
        assertEquals(listOf(hint), spokenHints(), "only once")
    }

    @Test
    fun `with TalkBack on it is announced through accessibility and not spoken by the app`() {
        val activity = scanActivity(talkBack = true)
        activity.nothingInView()
        advanceSeconds(15)

        activity.nothingInView()

        assertEquals(listOf(hint), announcedHints())
        assertEquals(emptyList(), spokenHints())
    }

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `it is said in Spanish`() {
        val activity = scanActivity()
        activity.nothingInView()
        advanceSeconds(15)

        activity.nothingInView()

        val spanish = "Todavía no encuentro ningún código. Mueve el teléfono despacio o gira el producto."
        assertTrue(
            shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList.contains(spanish),
            "spoken: ${shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList}",
        )
    }

    @Test
    fun `Scan again allows the hint once more`() {
        val activity = scanActivity()
        activity.nothingInView()
        advanceSeconds(15)
        activity.nothingInView()
        assertEquals(1, spokenHints().size)

        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        activity.findViewById<Button>(R.id.scanAgainButton).performClick()
        activity.nothingInView()
        advanceSeconds(15)
        activity.nothingInView()

        assertEquals(2, spokenHints().size, "a new scan gets its own hint")
    }

    private fun hintText(activity: ScanActivity) = activity.findViewById<TextView>(R.id.noCodeHintText)

    private fun ScanActivity.hintDue() {
        nothingInView()
        advanceSeconds(15)
        nothingInView()
    }

    @Test
    fun `the hint is also shown as text below the preview, and is not a live region`() {
        val activity = scanActivity()
        assertEquals(View.GONE, hintText(activity).visibility)

        activity.hintDue()

        assertEquals(View.VISIBLE, hintText(activity).visibility)
        assertEquals(hint, hintText(activity).text.toString())
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_NONE, hintText(activity).accessibilityLiveRegion)
        val parent = hintText(activity).parent as ViewGroup
        val preview = activity.findViewById<View>(R.id.previewView)
        val controls = activity.findViewById<View>(R.id.scanAgainButton)
        assertTrue(parent.indexOfChild(preview) < parent.indexOfChild(hintText(activity)))
        assertTrue(parent.indexOfChild(hintText(activity)) < parent.indexOfChild(controls))
    }

    @Test
    fun `the visible hint is announced once and not twice`() {
        val activity = scanActivity(talkBack = true)

        activity.hintDue()
        advanceSeconds(30)
        activity.nothingInView()

        assertEquals(listOf(hint), announcedHints())
    }

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `the hint text is in Spanish`() {
        val activity = scanActivity()

        activity.hintDue()

        assertEquals(
            "Todavía no encuentro ningún código. Mueve el teléfono despacio o gira el producto.",
            hintText(activity).text.toString(),
        )
    }

    @Test
    fun `the hint text is removed when a code is read`() {
        val activity = scanActivity()
        activity.hintDue()

        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        assertEquals(View.GONE, hintText(activity).visibility)
    }

    @Test
    fun `the hint text is removed when the several codes list replaces it`() {
        val activity = scanActivity()
        activity.hintDue()

        activity.simulateSeveralDecodedForTest(
            listOf(
                DecodedBarcode("a", Barcode.FORMAT_QR_CODE),
                DecodedBarcode("b", Barcode.FORMAT_QR_CODE),
            ),
        )

        assertEquals(View.GONE, hintText(activity).visibility)
    }

    @Test
    fun `Scan again clears the hint text and a rotation does not bring it back`() {
        val first = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        val activity = first.get()
        activity.hintDue()
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        activity.findViewById<Button>(R.id.scanAgainButton).performClick()
        assertEquals(View.GONE, hintText(activity).visibility)

        activity.hintDue()
        assertEquals(View.VISIBLE, hintText(activity).visibility)
        val state = android.os.Bundle()
        first.saveInstanceState(state)
        first.pause().stop().destroy()
        val second = Robolectric.buildActivity(ScanActivity::class.java).create(state).start().resume()

        assertEquals(View.GONE, hintText(second.get()).visibility, "a restarted scan starts without the hint")
    }
}
