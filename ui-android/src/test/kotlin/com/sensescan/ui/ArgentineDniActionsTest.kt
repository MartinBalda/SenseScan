package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.ui.lookup.HttpResponse
import com.sensescan.ui.lookup.HttpTransport
import com.sensescan.ui.lookup.ProductLookupClient
import com.sensescan.ui.lookup.productCacheFile
import com.sensescan.ui.lookup.productLookupDigitsFor
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowTextToSpeech
import java.time.LocalDate
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What the buttons do with an Argentine DNI result: Copy marks the clip sensitive, "Use
 * this code" hands the raw value back unchanged plus the typed fields, and nothing looks
 * the DNI up or logs it. Every value is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ArgentineDniActionsTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private val raw = "00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@01/02/1990@03/04/2020@123"

    private val dni = ScannedContent.ArgentineDni(
        procedureNumber = "00000000001",
        surnames = "PEREZ GOMEZ",
        givenNames = "ANA LUCIA",
        sex = "F",
        documentNumber = "10000001",
        copyLetter = "A",
        birthDate = Gs1Date(1990, 2, 1),
        issueDate = Gs1Date(2020, 4, 3),
        cuilFragment = "123",
    )

    private val typed = ScanDni(
        procedureNumber = "00000000001",
        surnames = "PEREZ GOMEZ",
        givenNames = "ANA LUCIA",
        sex = "F",
        documentNumber = "10000001",
        copyLetter = "A",
        birthDate = LocalDate.of(1990, 2, 1),
        issueDate = LocalDate.of(2020, 4, 3),
        cuilFragment = "123",
    )

    @Before
    fun setUp() {
        productCacheFile(context).deleteRecursively()
        LookupSettingsStore(context).setEnabled(false)
        clipboard().setPrimaryClip(ClipData.newPlainText("old", "old"))
        ShadowLog.clear()
    }

    @After
    fun drain() {
        runCatching { shadowOf(Looper.getMainLooper()).idle() }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun clipboard() = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private fun copied(): String = clipboard().primaryClip!!.getItemAt(0).text.toString()

    private fun clipIsSensitive(): Boolean =
        clipboard().primaryClipDescription?.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) ?: false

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

    private fun LinearLayout.lines(): List<String> = (0 until childCount).map { (getChildAt(it) as TextView).text.toString() }

    private fun LinearLayout.tap(label: String) {
        val button = buttons().firstOrNull { it.text.toString() == label }
        assertNotNull(button, "a $label button is on screen")
        button.performClick()
    }

    // -- Copy ---------------------------------------------------------------------------

    @Test
    fun `camera Copy puts the sentence and every labelled line on a sensitive clip`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(dni, raw, BarcodeFormatName.PDF417)
        val shown = activity.shownDetailLines()

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Copy")

        val lines = copied().split("\n")
        assertEquals("Argentine DNI, Perez Gomez Ana Lucia, PDF417 code", lines.first())
        // Same lines as the screen, except the two dates, which are numeric in the copy.
        val numericDates = mapOf(
            "Date of birth: February 1, 1990" to "Date of birth: 02/01/1990",
            "Issue date: April 3, 2020" to "Issue date: 04/03/2020",
        )
        assertTrue(shown.containsAll(numericDates.keys), "$shown")
        assertEquals(shown.map { numericDates[it] ?: it }, lines.drop(1))
        assertTrue(lines.contains("Document number: 10000001"), "$lines")
        assertTrue(clipIsSensitive(), "sensitive clip")
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-rAR")
    fun `in Spanish Argentina the copied dates use the regional numeric format`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(dni, raw, BarcodeFormatName.PDF417)
        val shown = activity.shownDetailLines()

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Copiar")

        val lines = copied().split("\n")
        assertTrue(lines.contains("Fecha de nacimiento: 01/02/1990"), "$lines")
        assertTrue(lines.contains("Fecha de emisión: 03/04/2020"), "$lines")
        // The screen and the voice keep the long date.
        assertTrue(shown.contains("Fecha de nacimiento: 1 de febrero de 1990"), "$shown")
    }

    @Test
    fun `image Copy uses the numeric dates too`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(dni, raw, BarcodeFormatName.PDF417)

        activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer).tap("Copy")

        assertTrue(copied().contains("Date of birth: 02/01/1990"), copied())
        assertTrue(copied().contains("Issue date: 04/03/2020"), copied())
    }

    @Test
    fun `image Copy marks the clip sensitive`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(dni, raw, BarcodeFormatName.PDF417)

        activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer).tap("Copy")

        assertTrue(copied().contains("Surnames: Perez Gomez"), copied())
        assertTrue(clipIsSensitive(), "sensitive clip")
    }

    @Test
    @Config(sdk = [32], qualifiers = "en")
    fun `on Android 12 the DNI clip is still marked sensitive`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(dni, raw, BarcodeFormatName.PDF417)

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Copy")

        assertTrue(clipIsSensitive(), "sensitive clip on SDK 32")
    }

    @Test
    fun `Copy of a DNI never writes any of it to the log`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(dni, raw, BarcodeFormatName.PDF417)

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Copy")

        val log = ShadowLog.getLogs().joinToString("\n") { it.msg.orEmpty() }
        listOf("PEREZ", "10000001", "00000000001").forEach { assertFalse(log.contains(it), "log: $log") }
    }

    // -- Accept and go back --------------------------------------------------------------------

    @Test
    fun `camera Accept and go back returns the raw value unchanged and the typed fields`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(dni, raw, BarcodeFormatName.PDF417)

        activity.findViewById<Button>(R.id.useThisCodeButton).performClick()

        val outcome = parseScanOutcomeIntent(shadowOf(activity).resultCode, shadowOf(activity).resultIntent)
        val result = (outcome as ScanOutcome.Used).result
        assertEquals(raw, result.value)
        assertEquals("PDF417 code", result.formatName)
        assertEquals("Argentine DNI, Perez Gomez Ana Lucia, PDF417 code", result.description)
        assertEquals(typed, result.dni)
    }

    @Test
    fun `image Accept and go back returns the raw value unchanged and the typed fields`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(dni, raw, BarcodeFormatName.PDF417)

        activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer).tap("Accept and go back")

        val outcome = parseScanOutcomeIntent(shadowOf(activity).resultCode, shadowOf(activity).resultIntent)
        val result = (outcome as ScanOutcome.Used).result
        assertEquals(raw, result.value)
        assertEquals(typed, result.dni)
    }

    @Test
    fun `Accept and go back on anything else carries no DNI`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        activity.findViewById<Button>(R.id.useThisCodeButton).performClick()

        val outcome = parseScanOutcomeIntent(shadowOf(activity).resultCode, shadowOf(activity).resultIntent)
        assertNull((outcome as ScanOutcome.Used).result.dni)
    }

    // -- No lookup -------------------------------------------------------------------------

    @Test
    fun `a DNI is never looked up`() {
        assertNull(productLookupDigitsFor(dni))
    }

    @Test
    fun `reading a DNI with the product lookup on sends nothing anywhere`() {
        val activity = scanActivity()
        LookupSettingsStore(context).setEnabled(true)
        var requests = 0
        activity.lookupClient = ProductLookupClient(
            transport = object : HttpTransport {
                override fun fetch(url: String): HttpResponse {
                    requests++
                    return HttpResponse(200, "{}")
                }
            },
            backgroundExecutor = Executor { it.run() },
            mainThreadPoster = { it.run() },
        )

        activity.simulateDecodedForTest(dni, raw, BarcodeFormatName.PDF417)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0, requests)
    }
}
