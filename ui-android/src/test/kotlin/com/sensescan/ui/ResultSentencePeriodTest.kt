package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

/**
 * 1.6.3: the result sentence on the camera and image scan screens ends with a period, as the home
 * screen's last result line does since 1.6.2, so TalkBack pauses after it as after any sentence. A sentence that already ends in a period, question mark,
 * exclamation mark or ellipsis is never doubled.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ResultSentencePeriodTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun setUp() {
        val accessibility = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        accessibility.setEnabled(false)
        accessibility.setTouchExplorationEnabled(false)
    }

    @After
    fun drain() {
        runCatching { shadowOf(Looper.getMainLooper()).idle() }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun scanActivity(): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    private fun imageActivity(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(context)
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    private fun ScanActivity.shown() = findViewById<TextView>(R.id.decodedValueText).text.toString()

    private fun ImageScanActivity.shown() = findViewById<TextView>(R.id.imageScanOutcomeText).text.toString()

    @Test
    fun `the camera result ends with a period`() {
        val activity = scanActivity()

        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        assertEquals("Scanned: hello, QR code.", activity.shown())
    }

    @Config(qualifiers = "es")
    @Test
    fun `the camera result ends with a period in Spanish`() {
        val activity = scanActivity()

        activity.simulateDecodedForTest(ScannedContent.PlainText("hola"), "hola", BarcodeFormatName.QR_CODE)

        assertEquals("Escaneado: hola, código QR.", activity.shown())
    }

    @Test
    fun `the image result ends with a period`() {
        val activity = imageActivity()

        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        assertEquals("Scanned: hello, QR code.", activity.shown())
    }

    @Test
    fun `endSentence adds one period and never doubles a closing sign`() {
        assertEquals("Scanned: hello.", endSentence("Scanned: hello"))
        assertEquals("Scanned: hello.", endSentence("Scanned: hello  "))
        listOf("Done.", "Really?", "Stop!", "Wait…").forEach { assertEquals(it, endSentence(it)) }
    }
}
