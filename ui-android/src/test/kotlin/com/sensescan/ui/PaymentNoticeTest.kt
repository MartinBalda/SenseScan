package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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
 * 1.5: a payment code or payment request says, right after its sentence, that SenseScan does not
 * pay. The line is part of the result text (seen and heard once, with the result) and of Copy;
 * "Accept and go back" still hands back the bare description.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class PaymentNoticeTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val notice = "SenseScan does not make payments or transfers. " +
        "To pay, open your bank or wallet app and scan the code from there."
    private val noticeEs = "SenseScan no hace pagos ni transferencias. " +
        "Para pagar, abre la app de tu banco o billetera y escanea el código desde ahí."

    private val emv = ScannedContent.Payment(merchantName = "Corner Store", city = null, amount = "42.50", currencyCode = "840")
    private val epc = ScannedContent.EpcPayment("Red Cross Sample", "DE89370400440532013000", "12.34", "EUR", "Invoice 42")
    private val epcRaw = listOf("BCD", "002", "1", "SCT", "GENODEF1", "Red Cross Sample", "DE89370400440532013000", "EUR12.34", "", "", "Invoice 42")
        .joinToString("\n")
    private val swiss = ScannedContent.SwissQrBill("Robert Schneider AG", "CH4431999123000889012", "1949.75", "CHF", null, null)

    @Before
    fun setUp() {
        accessibility().setEnabled(false)
        accessibility().setTouchExplorationEnabled(false)
    }

    @After
    fun drain() {
        runCatching { shadowOf(Looper.getMainLooper()).idle() }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun accessibility() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    private fun clipboard() = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private fun copied(): String = clipboard().primaryClip!!.getItemAt(0).text.toString()

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList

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

    private fun View.buttons(): List<Button> =
        (if (this is Button) listOf(this) else emptyList()) +
            if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).buttons() } else emptyList()

    private fun copyOnCamera(activity: ScanActivity) {
        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).buttons()
            .first { it.text.toString() == "Copy" }.performClick()
    }

    private fun count(text: String, part: String) = text.windowed(part.length).count { it == part }

    @Test
    fun `the notice exists only for the three payment kinds`() {
        val resources = context.resources

        listOf(emv, epc, swiss).forEach { assertEquals(notice, paymentNoticeFor(resources, it)) }
        assertNull(paymentNoticeFor(resources, ScannedContent.PlainText("hi")))
        assertNull(paymentNoticeFor(resources, ScannedContent.ProductNumber("7790895000997")))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the notice is in Spanish when the app is`() {
        assertEquals(noticeEs, paymentNoticeFor(context.resources, emv))
    }

    @Test
    fun `the camera result shows the notice after the EMV sentence, EPC sentence and QR-bill sentence`() {
        listOf(
            emv to "Scanned: Payment to Corner Store for 42.50 US dollars, QR code. $notice",
            epc to "Scanned: Payment request to Red Cross Sample, for 12.34 euros, QR code. $notice",
            swiss to "Scanned: Payment request to Robert Schneider AG, for 1,949.75 Swiss francs, QR code. $notice",
        ).forEach { (content, expected) ->
            val activity = scanActivity()
            activity.simulateDecodedForTest(content, "raw", BarcodeFormatName.QR_CODE)

            assertEquals(expected, activity.findViewById<TextView>(R.id.decodedValueText).text.toString())
        }
    }

    @Test
    fun `the camera result speaks the notice once, with the sentence`() {
        val activity = scanActivity()

        activity.simulateDecodedForTest(epc, "raw", BarcodeFormatName.QR_CODE)

        val said = spoken().filter { it.contains("SenseScan does not make payments") }
        assertEquals(1, said.size, "spoken: ${spoken()}")
        assertTrue(said.single().startsWith("Payment request to Red Cross Sample"), said.single())
        assertEquals(1, count(said.single(), notice))
    }

    @Test
    fun `other results say nothing about payments`() {
        val activity = scanActivity()

        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        assertTrue(!activity.findViewById<TextView>(R.id.decodedValueText).text.contains("SenseScan does not"))
        assertTrue(spoken().none { it.contains("SenseScan does not") })
    }

    @Test
    fun `Copy has the sentence, then the notice, then the details`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(swiss, "raw", BarcodeFormatName.QR_CODE)
        val shown = activity.shownDetailLines()

        copyOnCamera(activity)

        val lines = copied().split("\n")
        assertEquals("Payment request to Robert Schneider AG, for 1,949.75 Swiss francs, QR code", lines[0])
        assertEquals(notice, lines[1])
        assertEquals(shown, lines.drop(2))
    }

    @Test
    fun `the notice survives a rotation`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        controller.get().simulateDecodedForTest(epc, epcRaw, BarcodeFormatName.QR_CODE)
        val state = Bundle()
        controller.saveInstanceState(state)

        val again = Robolectric.buildActivity(ScanActivity::class.java).create(state).start().get()

        assertTrue(again.findViewById<TextView>(R.id.decodedValueText).text.endsWith(notice), "text: " + again.findViewById<TextView>(R.id.decodedValueText).text)
    }

    @Test
    fun `the image result shows and copies the same notice`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(epc, "raw", BarcodeFormatName.QR_CODE)

        val shown = activity.findViewById<TextView>(R.id.imageScanOutcomeText).text.toString()
        activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer).buttons()
            .first { it.text.toString() == "Copy" }.performClick()

        assertEquals("Scanned: Payment request to Red Cross Sample, for 12.34 euros, QR code. $notice", shown)
        assertEquals(notice, copied().split("\n")[1])
        assertNotNull(spoken().firstOrNull { it.contains(notice) }, "spoken: ${spoken()}")
    }

    @Test
    fun `Accept and go back still hands back the bare description`() {
        val description = contentDescriptionFor(context.resources, epc, BarcodeFormatName.QR_CODE)

        val result = imageScanUsedResult(context.resources, "raw", BarcodeFormatName.QR_CODE, description, epc)

        assertEquals(description, result.description)
        assertTrue(!result.description.orEmpty().contains("does not make payments"))
    }
}
