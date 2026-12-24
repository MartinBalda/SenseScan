package com.sensescan.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.Window
import android.widget.TextView
import androidx.appcompat.app.ActionBar
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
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
import org.robolectric.fakes.RoboMenuItem
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The camera and image screens get the same toolbar up arrow as Settings, Help, About
 * and Practice. Up must hand the caller exactly what the system back would, and the
 * in-content heading stays the (only) visible title.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanScreensUpArrowTest {

    @Before
    fun denyCamera() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).denyPermissions(Manifest.permission.CAMERA)
    }

    @After
    fun drainCamera() {
        repeat(10) {
            runCatching { shadowOf(Looper.getMainLooper()).idle() }
            Thread.sleep(50)
        }
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun scanActivity(): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    private fun imageScanActivity(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        return Robolectric.buildActivity(ImageScanActivity::class.java).create().get()
    }

    private fun pressUp(activity: Activity) {
        activity.onMenuItemSelected(Window.FEATURE_OPTIONS_PANEL, RoboMenuItem(android.R.id.home))
    }

    private fun pressBack(activity: AppCompatActivity) {
        activity.onBackPressedDispatcher.onBackPressed()
    }

    private fun outcomeOf(activity: Activity) =
        parseScanOutcomeIntent(shadowOf(activity).resultCode, shadowOf(activity).resultIntent)

    private fun decode(activity: ScanActivity) = activity.simulateDecodedForTest(
        ScannedContent.PlainText("hello"),
        "hello",
        BarcodeFormatName.QR_CODE,
    )

    private fun assertUpArrow(activity: AppCompatActivity) {
        val bar = assertNotNull(activity.supportActionBar, "a toolbar is installed as the action bar")
        assertTrue(bar.displayOptions and ActionBar.DISPLAY_HOME_AS_UP != 0, "up arrow enabled")
        assertTrue(bar.displayOptions and ActionBar.DISPLAY_SHOW_TITLE == 0, "the toolbar title stays hidden")
        val toolbar = assertNotNull(activity.findViewById<Toolbar>(R.id.toolbar), "the toolbar exists")
        assertEquals("Navigate up", toolbar.navigationContentDescription?.toString())
    }

    @Test
    fun `the camera screen has an up arrow labelled Navigate up and no repeated title`() {
        val activity = scanActivity()

        assertUpArrow(activity)
        val heading = activity.findViewById<TextView>(R.id.scanTitle)
        assertTrue(ViewCompat.isAccessibilityHeading(heading))
    }

    @Test
    fun `the image screen has an up arrow labelled Navigate up and no repeated title`() {
        val activity = imageScanActivity()

        assertUpArrow(activity)
        val heading = activity.findViewById<TextView>(R.id.imageScanHeading)
        assertTrue(ViewCompat.isAccessibilityHeading(heading))
    }

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `the up arrow is labelled in Spanish on a Spanish phone`() {
        val toolbar = assertNotNull(scanActivity().findViewById<Toolbar>(R.id.toolbar), "the toolbar exists")

        assertEquals("Navegar hacia arriba", toolbar.navigationContentDescription?.toString())
    }

    @Test
    fun `Up on the camera screen finishes with a plain cancellation, like back`() {
        val viaUp = scanActivity()
        pressUp(viaUp)
        val viaBack = scanActivity()
        pressBack(viaBack)

        assertTrue(viaUp.isFinishing, "Up finishes the screen")
        assertEquals(ScanOutcome.Cancelled, outcomeOf(viaUp))
        assertEquals(outcomeOf(viaBack), outcomeOf(viaUp))
    }

    @Test
    fun `Up on the camera result leaves it read-but-unused, like back`() {
        val viaUp = scanActivity().also { decode(it) }
        pressUp(viaUp)
        val viaBack = scanActivity().also { decode(it) }
        pressBack(viaBack)

        assertTrue(viaUp.isFinishing, "Up finishes the screen")
        assertEquals(ScanOutcome.ReadNotUsed, outcomeOf(viaUp))
        assertEquals(outcomeOf(viaBack), outcomeOf(viaUp))
    }

    @Test
    fun `Up on the image result leaves it read-but-unused, like back`() {
        fun decoded() = imageScanActivity().also {
            it.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        }
        val viaUp = decoded()
        pressUp(viaUp)
        val viaBack = decoded()
        pressBack(viaBack)

        assertTrue(viaUp.isFinishing, "Up finishes the screen")
        assertEquals(ScanOutcome.ReadNotUsed, outcomeOf(viaUp))
        assertEquals(outcomeOf(viaBack), outcomeOf(viaUp))
    }
}
