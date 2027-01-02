package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.Button
import android.widget.Switch
import androidx.camera.view.PreviewView
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.channels.GuidanceChannels
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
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
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

/**
 * Once a scan has finished the camera is off, so "Torch" and "Sounds" mean nothing and
 * the frozen preview must not be announced as "Live camera preview". "Scan again" brings
 * all of it back with the real state.
 *
 * The preview is marked not important for accessibility in the result state rather than
 * relabelled "Scanned image": the decoded value, its details and its actions come right
 * after it, so a label would only add a stop that says nothing a screen reader user can use.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanActivityResultStateTest {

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

    private fun started(): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    private fun decode(activity: ScanActivity) = activity.simulateDecodedForTest(
        ScannedContent.PlainText("hello"),
        "hello",
        BarcodeFormatName.QR_CODE,
    )

    private fun torch(activity: ScanActivity) = activity.findViewById<Switch>(R.id.torchSwitch)

    private fun sounds(activity: ScanActivity) = activity.findViewById<Switch>(R.id.soundsSwitch)

    private fun scanAgain(activity: ScanActivity) = activity.findViewById<Button>(R.id.scanAgainButton)

    private fun preview(activity: ScanActivity) = activity.findViewById<PreviewView>(R.id.previewView)

    @Test
    fun `scanning shows the switches and the live preview`() {
        val activity = started()
        torch(activity).visibility = View.VISIBLE // what a camera with a flash unit does

        assertEquals(View.VISIBLE, sounds(activity).visibility)
        assertEquals(View.VISIBLE, torch(activity).visibility)
        assertEquals("Live camera preview", preview(activity).contentDescription.toString())
        assertTrue(preview(activity).importantForAccessibility != View.IMPORTANT_FOR_ACCESSIBILITY_NO)
    }

    @Test
    fun `Scan again is there only with a result`() {
        val activity = started()
        assertEquals(View.GONE, scanAgain(activity).visibility)

        decode(activity)
        assertEquals(View.VISIBLE, scanAgain(activity).visibility)

        scanAgain(activity).performClick()
        assertEquals(View.GONE, scanAgain(activity).visibility)
    }

    @Test
    fun `Scan again is also there when it is the primary action, and goes away with it`() {
        val activity = started()
        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        assertEquals(View.VISIBLE, scanAgain(activity).visibility)

        scanAgain(activity).performClick()

        assertEquals(View.GONE, scanAgain(activity).visibility)
    }

    @Test
    fun `the result hides Torch and Sounds and does not announce the frozen frame as live`() {
        val activity = started()
        torch(activity).visibility = View.VISIBLE

        decode(activity)

        assertEquals(View.GONE, torch(activity).visibility)
        assertEquals(View.GONE, sounds(activity).visibility)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, preview(activity).importantForAccessibility)
    }

    @Test
    fun `Scan again brings back the switches with their real state and the live preview`() {
        val activity = started()
        torch(activity).visibility = View.VISIBLE
        sounds(activity).isChecked = false
        val importanceWhileScanning = preview(activity).importantForAccessibility
        decode(activity)

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()

        assertEquals(View.VISIBLE, sounds(activity).visibility)
        assertFalse(sounds(activity).isChecked, "Sounds keeps the state it had")
        assertEquals(View.VISIBLE, torch(activity).visibility)
        assertEquals("Live camera preview", preview(activity).contentDescription.toString())
        assertEquals(importanceWhileScanning, preview(activity).importantForAccessibility)
    }

    @Test
    fun `a result restored after a rotation still has no switches`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        decode(controller.get())
        val saved = Bundle()
        controller.saveInstanceState(saved)

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(saved).get()

        assertEquals(View.GONE, sounds(recreated).visibility)
        assertEquals(View.GONE, torch(recreated).visibility)
        assertEquals(View.VISIBLE, scanAgain(recreated).visibility)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, preview(recreated).importantForAccessibility)
    }

    /** A search ping turned off in Settings stays off after Sounds goes off and on. */
    @Test
    fun `Sounds off and on again keeps the search ping as Settings left it`() {
        ChannelSettingsStore(context).save(GuidanceChannels(searchPing = false))
        val activity = started()

        sounds(activity).isChecked = false
        sounds(activity).isChecked = true

        val stored = ChannelSettingsStore(context).load()
        assertTrue(stored.guidanceTones)
        assertFalse(stored.searchPing)
        assertTrue(sounds(activity).isChecked)
    }
}
