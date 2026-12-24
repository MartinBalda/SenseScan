package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityManager
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.state.DetectionFrame
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * With a screen reader on, the app voice does not say
 * "Scanned", because the screen reader reads the result, which starts with it. With the
 * screen reader off, the app voice still says it before the result.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScannedWithScreenReaderTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun accessibility() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    @Before
    fun setUp() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        LookupSettingsStore(context).setEnabled(false)
    }

    @After
    fun drain() {
        repeat(10) {
            runCatching { shadowOf(Looper.getMainLooper()).idle() }
            Thread.sleep(50)
        }
    }

    private fun screenReader(on: Boolean) {
        accessibility().setEnabled(on)
        accessibility().setTouchExplorationEnabled(on)
    }

    private fun spokenAfterADecodedFrame(): List<String> {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).setup().get()
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance()
        shadowOf(tts).onInitListener.onInit(TextToSpeech.SUCCESS)
        shadowOf(Looper.getMainLooper()).idle()

        activity.simulateFrameForTest(DetectionFrame(box = null, decoded = true, timestampMillis = 5_000L))
        shadowOf(Looper.getMainLooper()).idle()
        return shadowOf(tts).spokenTextList
    }

    @Test
    fun `with a screen reader on the app voice does not say Scanned`() {
        screenReader(on = true)

        val spoken = spokenAfterADecodedFrame()

        assertFalse(spoken.contains("Scanned"), "spoken: $spoken")
    }

    @Test
    fun `with the screen reader off the app voice still says Scanned`() {
        screenReader(on = false)

        val spoken = spokenAfterADecodedFrame()

        assertTrue(spoken.contains("Scanned"), "spoken: $spoken")
    }
}
