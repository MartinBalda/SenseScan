package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A tablet with no camera on its back: [ScanActivity] says so, once, instead of closing or searching for nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanWithoutCameraTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val notice = "This device has no back camera. You can read codes from an image."
    private val opened = mutableListOf<ActivityController<ScanActivity>>()

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA, false)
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
    fun `leaving tells the app that asked that there is no camera`() {
        val result = shadowOf(open())

        assertEquals(ScanOutcome.Error(ScanErrorReason.NO_CAMERA, notice), parseScanOutcomeIntent(result.resultCode, result.resultIntent))
    }
}
