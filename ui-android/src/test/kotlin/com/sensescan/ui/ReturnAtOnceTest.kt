package com.sensescan.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Looper
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityManager
import androidx.activity.result.contract.ActivityResultContract
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.state.DetectionFrame
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.scanner.DecodedBarcode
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

/**
 * An app can ask for the answer as soon as a code is read. The screen then vibrates, says nothing
 * and closes, with whatever it would have warned about in the result. Only several codes stop it:
 * the person chooses one, and that one goes back at once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ReturnAtOnceTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val hello = ScannedContent.PlainText("hello")
    private val insecure = ScannedContent.WebLink(host = "example.test", secure = false, url = "http://example.test/")
    private val helloUsed = ScanOutcome.Used(ScanResult("hello", "QR code", description = "hello, QR code"))

    @Suppress("DEPRECATION")
    private val vibrator get() = shadowOf(context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)

    @Before
    fun setUp() {
        MlKitContext.initializeIfNeeded(context)
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        LookupSettingsStore(context).setEnabled(false)
        shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager).run {
            setEnabled(false)
            setTouchExplorationEnabled(false)
        }
    }

    @After
    fun drain() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun camera(contract: ActivityResultContract<Unit, *>): ActivityController<ScanActivity> =
        Robolectric.buildActivity(ScanActivity::class.java, contract.createIntent(context, Unit)).setup().also {
            shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
            shadowOf(Looper.getMainLooper()).idle()
        }

    private fun ScanActivity.read(content: ScannedContent, value: String) {
        onDecoded(DecodedBarcode(value, Barcode.FORMAT_QR_CODE, content))
        simulateFrameForTest(DetectionFrame(box = null, decoded = true, timestampMillis = 5_000L))
    }

    private fun image(contract: ActivityResultContract<Unit, *>): ImageScanActivity =
        Robolectric.buildActivity(ImageScanActivity::class.java, contract.createIntent(context, Unit)).create().get()

    private fun outcomeOf(activity: Activity) = shadowOf(activity).run { parseScanOutcomeIntent(resultCode, resultIntent) }

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList

    @Test
    fun `the camera hands one code back at once, without starting to say it`() {
        for (contract in listOf(ScanOutcomeContract(returnAtOnce = true), ScanContract(returnAtOnce = true))) {
            val activity = camera(contract).get()

            activity.read(hello, "hello")

            assertTrue(activity.isFinishing)
            assertEquals(helloUsed, outcomeOf(activity))
            assertFalse(spoken().any { "Scanned" in it || "hello" in it }, "spoken: ${spoken()}")
        }
    }

    @Test
    fun `the vibration of the read goes on once the screen closes`() {
        val controller = camera(ScanOutcomeContract(returnAtOnce = true))

        controller.get().read(hello, "hello")
        controller.pause().stop().destroy()

        assertTrue(vibrator.isVibrating)
    }

    @Test
    fun `what the camera still reads while the screen closes changes nothing`() {
        val activity = camera(ScanOutcomeContract(returnAtOnce = true)).get()
        activity.read(hello, "hello")

        activity.simulateSeveralDecodedForTest(
            listOf("one", "two").map { DecodedBarcode(it, Barcode.FORMAT_QR_CODE, ScannedContent.PlainText(it)) },
        )
        activity.read(insecure, insecure.url)

        assertEquals(helloUsed, outcomeOf(activity))
        assertFalse(spoken().any { "Scanned" in it || "codes found" in it }, "spoken: ${spoken()}")
    }

    @Test
    fun `without the option the camera waits with the result on screen, as before`() {
        for (contract in listOf(ScanOutcomeContract(), ScanContract())) {
            val activity = camera(contract).get()

            activity.read(hello, "hello")

            assertFalse(activity.isFinishing)
            assertEquals(ScanOutcome.ReadNotUsed, outcomeOf(activity))
            assertTrue(spoken().contains("Scanned"), "spoken: ${spoken()}")
        }
    }

    private fun warningsOf(activity: Activity) = (outcomeOf(activity) as ScanOutcome.Used).result.warnings.map { it.kind }

    @Test
    fun `a code with a warning goes back at once too, with the warning`() {
        val expired = ScannedContent.Gs1Product(gtin = "07790895000997", expiry = Gs1Date(2020, 1, 31))
        val cases = listOf(
            insecure to ScanWarningKind.NOT_HTTPS,
            expired to ScanWarningKind.EXPIRED_PRODUCT,
            ScannedContent.PlainText("pay\u200Bme") to ScanWarningKind.HIDDEN_CHARACTERS,
            ScannedContent.UnreadablePayment to ScanWarningKind.UNREADABLE_CONTENT,
            ScannedContent.Payment("Corner Store", null, "12abc", "840") to ScanWarningKind.INVALID_AMOUNT,
        )
        for ((content, kind) in cases) {
            val activity = camera(ScanOutcomeContract(returnAtOnce = true)).get()

            activity.read(content, "raw")

            assertTrue(activity.isFinishing, "$kind")
            assertEquals(listOf(kind), warningsOf(activity))
        }
    }

    @Test
    fun `without the option the result keeps only the warnings of the link, as before`() {
        val result = imageScanUsedResult(context.resources, "raw", BarcodeFormatName.QR_CODE, "text", ScannedContent.UnreadablePayment)
        assertEquals(emptyList(), result.warnings)
    }

    @Test
    fun `several codes are a list, and the chosen one goes back at once`() {
        val activity = camera(ScanOutcomeContract(returnAtOnce = true)).get()

        activity.simulateSeveralDecodedForTest(
            listOf("hello", "bye").map { DecodedBarcode(it, Barcode.FORMAT_QR_CODE, ScannedContent.PlainText(it)) },
        )
        assertFalse(activity.isFinishing)
        activity.findViewById<android.widget.LinearLayout>(R.id.resultActionsContainer).shownButtons().first().performClick()

        assertTrue(activity.isFinishing)
        assertEquals(helloUsed, outcomeOf(activity))
        assertTrue(vibrator.isVibrating)
    }

    @Test
    fun `every image contract hands one code back at once when asked`() {
        val contracts = listOf(
            ImageScanContract(returnAtOnce = true),
            ImageScanOutcomeContract(returnAtOnce = true),
            ClipboardImageScanContract(returnAtOnce = true),
            GalleryImageScanContract(returnAtOnce = true),
            FileImageScanContract(returnAtOnce = true),
        )
        for (contract in contracts) {
            val activity = image(contract)

            activity.simulateDecodedForTest(hello, "hello", BarcodeFormatName.QR_CODE)

            assertTrue(activity.isFinishing, "$contract")
            assertEquals(helloUsed, outcomeOf(activity), "$contract")
            assertTrue(vibrator.isVibrating, "$contract")
        }
    }

    @Test
    fun `an image waits without the option, and with it a warning goes back too`() {
        for (contract in listOf(ImageScanContract(), ImageScanOutcomeContract(), ClipboardImageScanContract(), GalleryImageScanContract(), FileImageScanContract())) {
            val activity = image(contract)
            activity.simulateDecodedForTest(hello, "hello", BarcodeFormatName.QR_CODE)
            assertFalse(activity.isFinishing, "$contract")
            assertEquals(ScanOutcome.ReadNotUsed, outcomeOf(activity), "$contract")
        }
        val warned = image(ImageScanOutcomeContract(returnAtOnce = true))
        warned.simulateDecodedForTest(insecure, insecure.url, BarcodeFormatName.QR_CODE)
        assertTrue(warned.isFinishing)
        assertEquals(listOf(ScanWarningKind.NOT_HTTPS), warningsOf(warned))
    }
}
