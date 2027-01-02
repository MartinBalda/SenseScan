package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.Switch
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.channels.GuidanceChannels
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.geometry.NormalizedRect
import com.sensescan.guidance.state.DetectionFrame
import com.sensescan.scanner.BarcodeFormatName
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

/** The tone and the vibration of the camera screen: which one goes with what the camera sees, and what each switch silences. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanSignalsTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val store get() = ChannelSettingsStore(context)
    private val offCentre = NormalizedRect(0.05f, 0.05f, 0.2f, 0.2f)
    private var time = 0L

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        store.save(GuidanceChannels())
    }

    /** The screen turns the camera on: left open, it would answer in the middle of another test. */
    @After
    fun close() = opened.forEach { it.close() }

    private val opened = mutableListOf<ActivityController<ScanActivity>>()

    private fun scanning(): ActivityController<ScanActivity> {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().also(opened::add)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller
    }

    private fun ScanActivity.sees(box: NormalizedRect?) {
        repeat(3) { simulateFrameForTest(DetectionFrame(box, timestampMillis = time.also { time += 100 })) }
    }

    private val phoneVibrator get() = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator

    private fun vibrator() = shadowOf(phoneVibrator)

    @Test
    fun `a code in view sounds and vibrates`() {
        val activity = scanning().get()
        activity.sees(offCentre)

        assertFalse(activity.toneIsSilentForTest())
        assertTrue(vibrator().isVibrating)
    }

    @Test
    fun `without guidance tones a code in view only vibrates, even with the search sound on`() {
        store.save(GuidanceChannels(guidanceTones = false, searchPing = true))
        val activity = scanning().get()
        activity.sees(offCentre)

        assertTrue(activity.toneIsSilentForTest())
        assertTrue(vibrator().isVibrating)
    }

    @Test
    fun `without vibration a code in view only sounds`() {
        store.save(GuidanceChannels(haptics = false))
        val activity = scanning().get()
        activity.sees(offCentre)

        assertFalse(activity.toneIsSilentForTest())
        assertFalse(vibrator().isVibrating)
    }

    @Test
    fun `the sounds switch silences the tone at once, and the vibration goes on`() {
        val activity = scanning().get()
        activity.sees(offCentre)
        activity.findViewById<Switch>(R.id.soundsSwitch).performClick()

        assertTrue(activity.toneIsSilentForTest())
        assertTrue(vibrator().isVibrating)
    }

    @Test
    fun `a vibration turned off in Settings stops on coming back`() {
        val controller = scanning()
        controller.get().sees(offCentre)
        controller.pause()
        store.save(GuidanceChannels(haptics = false))
        controller.resume()
        controller.get().sees(offCentre)

        assertFalse(vibrator().isVibrating)
    }

    @Test
    fun `leaving the screen stops the vibration, and coming back starts it again`() {
        val controller = scanning()
        controller.get().sees(offCentre)

        controller.pause()
        assertFalse(vibrator().isVibrating)

        controller.resume()
        controller.get().sees(offCentre)
        assertTrue(vibrator().isVibrating)
    }

    @Test
    fun `scan again searches with sound and vibration`() {
        val activity = scanning().get()
        activity.sees(null)
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        phoneVibrator.cancel()

        activity.findViewById<View>(R.id.scanAgainButton).performClick()
        activity.sees(null)

        assertFalse(activity.toneIsSilentForTest())
        assertTrue(vibrator().isVibrating)
    }
}
