package com.sensescan.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.os.Looper
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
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

/** A tablet with no camera on its back: [ScanActivity] says so, once, instead of closing or searching for nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanWithoutCameraTest {

    private val context get() = ApplicationProvider.getApplicationContext<PhoneWithCamera>()
    private val notice = "This device has no back camera. You can read codes from an image."
    private val opened = mutableListOf<ActivityController<ScanActivity>>()

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        // Some devices, like this one, still say they have a camera.
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA, true)
        context.removeBackCamera()
    }

    @After
    fun close() = opened.forEach { it.close() }

    private fun talkBack() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    private fun open(): ScanActivity {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).also(opened::add).setup()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(8))
        return controller.get()
    }

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList

    @Test
    fun `it shows the notice and hides what only a camera needs`() {
        val activity = open()

        val line = activity.findViewById<TextView>(R.id.permissionRationaleText)
        assertEquals(View.VISIBLE, line.visibility)
        assertEquals(notice, line.text.toString())
        listOf(R.id.previewView, R.id.soundsSwitch, R.id.torchSwitch).forEach {
            assertEquals(View.GONE, activity.findViewById<View>(it).visibility)
        }
    }

    @Test
    fun `nothing sounds or vibrates, since there is nothing to search for`() {
        val activity = open()

        assertTrue(activity.toneIsSilentForTest())
        val vibrator = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        assertFalse(shadowOf(vibrator).isVibrating)
    }

    @Test
    fun `without TalkBack the app's voice says it, in place of how to use the camera`() {
        open()

        assertEquals(listOf(notice), spoken())
    }

    @Test
    fun `with TalkBack it is announced, in place of how to use the camera`() {
        talkBack().setEnabled(true)
        talkBack().setTouchExplorationEnabled(true)
        open()

        val announced = talkBack().sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .map { it.text.joinToString(" ") }
        assertEquals(listOf(notice), announced)
        assertEquals(emptyList(), spoken())
    }

    @Test
    fun `without a camera to use, the permission is not asked for`() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        val activity = open()

        assertEquals(notice, activity.findViewById<TextView>(R.id.permissionRationaleText).text.toString())
        assertEquals(null, shadowOf(activity).peekNextStartedActivityForResult())
        assertEquals(listOf(notice), spoken())
    }

    @Test
    fun `a camera that does not start is said too, and the search stops`() {
        context.addCamera("0", CameraCharacteristics.LENS_FACING_BACK)
        val activity = open()
        activity.onCameraFailed()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))

        val failure = "The camera could not be started. Try again."
        assertEquals(failure, activity.findViewById<TextView>(R.id.permissionRationaleText).text.toString())
        assertEquals(failure, spoken().last())
        assertTrue(activity.toneIsSilentForTest())
        val result = shadowOf(activity)
        assertEquals(ScanOutcome.Error(ScanErrorReason.CAMERA_FAILED, failure), parseScanOutcomeIntent(result.resultCode, result.resultIntent))
    }

    @Test
    fun `coming back to the screen tries the camera again`() {
        context.addCamera("0", CameraCharacteristics.LENS_FACING_BACK)
        val activity = open()
        activity.onCameraFailed()

        opened.single().pause().resume()

        assertEquals(View.GONE, activity.findViewById<View>(R.id.permissionRationaleText).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.previewView).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.soundsSwitch).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.scanAgainButton).visibility)
        val result = shadowOf(activity)
        assertEquals(ScanOutcome.Cancelled, parseScanOutcomeIntent(result.resultCode, result.resultIntent))
    }

    @Test
    fun `Scan again tries the camera again and takes the notice away`() {
        context.addCamera("0", CameraCharacteristics.LENS_FACING_BACK)
        val activity = open()
        activity.onCameraFailed()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.scanAgainButton).visibility)

        activity.findViewById<View>(R.id.scanAgainButton).performClick()

        assertEquals(View.GONE, activity.findViewById<View>(R.id.scanAgainButton).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.permissionRationaleText).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.previewView).visibility)
    }

    @Test
    fun `a front camera alone is not enough`() {
        context.addCamera("1", CameraCharacteristics.LENS_FACING_FRONT)
        val activity = open()

        assertEquals(notice, activity.findViewById<TextView>(R.id.permissionRationaleText).text.toString())
    }

    @Test
    fun `leaving tells the app that asked that there is no camera`() {
        val result = shadowOf(open())

        assertEquals(ScanOutcome.Error(ScanErrorReason.NO_CAMERA, notice), parseScanOutcomeIntent(result.resultCode, result.resultIntent))
    }
}
