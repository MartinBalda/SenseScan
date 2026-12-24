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
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.ui.lookup.HttpResponse
import com.sensescan.ui.lookup.HttpTransport
import com.sensescan.ui.lookup.ProductLookupClient
import com.sensescan.ui.lookup.productCacheFile
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * M1: the result text is selectable and both result screens offer "Copy", which puts
 * everything the result shows on the clipboard, one item per line: the decoded content
 * first, then each detail line, in SenseScan's language. The copy is announced.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class CopyResultTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val digits = "7790895000997"
    private val description = "7790895000997, EAN-13 barcode"

    private fun accessibility() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    @Before
    fun setUp() {
        productCacheFile(context).deleteRecursively()
        LookupSettingsStore(context).setEnabled(false)
        accessibility().setEnabled(false)
        accessibility().setTouchExplorationEnabled(false)
        clipboard().setPrimaryClip(android.content.ClipData.newPlainText("old", "old"))
        ShadowLog.clear()
    }

    @After
    fun drain() {
        runCatching { shadowOf(Looper.getMainLooper()).idle() }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun clipboard() = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private fun copied(): String = clipboard().primaryClip!!.getItemAt(0).text.toString()

    private fun scanActivity(shown: Boolean = false): ScanActivity {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        if (shown) controller.resume().visible()
        val activity = controller.get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    private fun imageActivity(shown: Boolean = false): ImageScanActivity {
        MlKitContext.initializeIfNeeded(context)
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).create().start()
        if (shown) controller.resume().visible()
        val activity = controller.get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList

    private fun announcements(): List<String> =
        accessibility().sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .flatMap { it.text.map(CharSequence::toString) }

    private fun View.buttons(): List<Button> =
        (if (this is Button) listOf(this) else emptyList()) +
            if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).buttons() } else emptyList()

    private fun Button.isNamed(text: String) = this.text.toString() == text

    private fun LinearLayout.lines(): List<String> = (0 until childCount).map { (getChildAt(it) as TextView).text.toString() }

    private fun ScanActivity.read(content: ScannedContent, raw: String, format: BarcodeFormatName) =
        simulateDecodedForTest(content, raw, format)

    private fun ScanActivity.copyButton(): Button? =
        findViewById<LinearLayout>(R.id.resultActionsContainer).buttons().firstOrNull { it.isNamed("Copy") }

    private fun ImageScanActivity.copyButton(): Button? =
        findViewById<LinearLayout>(R.id.imageScanActionsContainer).buttons().firstOrNull { it.isNamed("Copy") }

    private fun tap(button: Button?) {
        assertNotNull(button, "a Copy button is on screen")
        button.performClick()
    }

    private fun deferredClient(body: String, work: MutableList<Runnable>) = ProductLookupClient(
        transport = object : HttpTransport {
            override fun fetch(url: String) = HttpResponse(200, body)
        },
        backgroundExecutor = Executor { it.run() },
        mainThreadPoster = { work.add(it) },
    )

    private val spriteJson =
        """{"product":{"product_name":"Sprite Zero","brands":"Coca-Cola","quantity":"2.25 L"},"status":1}"""

    // -- Camera screen ---------------------------------------------------------------

    @Test
    fun `the camera result text and its detail lines are selectable`() {
        val activity = scanActivity()

        activity.read(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)

        assertTrue(activity.findViewById<TextView>(R.id.decodedValueText).isTextSelectable, "decoded value")
        val details = activity.shownDetailViews()
        assertTrue(details.isNotEmpty())
        details.forEachIndexed { index, line -> assertTrue(line.isTextSelectable, "detail line $index") }
    }

    @Test
    fun `the camera result offers Copy, and none while scanning`() {
        val activity = scanActivity()
        assertNull(activity.copyButton(), "nothing to copy before a read")

        activity.read(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)

        assertNotNull(activity.copyButton(), "Copy after a read")
    }

    @Test
    fun `Copy puts the decoded content first and then every detail line, one per line`() {
        val activity = scanActivity()
        activity.read(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        val shown = activity.shownDetailLines()

        tap(activity.copyButton())

        val lines = copied().split("\n")
        assertEquals(description, lines.first())
        assertEquals(shown, lines.drop(1))
        assertTrue(shown.any { it.startsWith("Content:") && it.contains(digits) }, "details: $shown")
    }

    @Test
    fun `Copy includes the product lookup lines shown by then, and not the lookup-off hint`() {
        val activity = scanActivity()
        LookupSettingsStore(context).setEnabled(true)
        val work = mutableListOf<Runnable>()
        activity.lookupClient = deferredClient(spriteJson, work)
        activity.read(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)

        tap(activity.copyButton())
        assertFalse(copied().contains("Sprite Zero"), "before the lookup answers")

        work.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
        tap(activity.copyButton())

        val text = copied()
        assertTrue(text.contains("Product: Sprite Zero"), text)
        assertTrue(text.contains("Brand: Coca-Cola"), text)
        assertTrue(text.contains("Quantity: 2.25 L"), text)
        assertFalse(text.contains("Product lookup is off"), text)
    }

    @Test
    fun `Copy without lookup never copies the lookup-off hint`() {
        val activity = scanActivity()
        activity.read(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.lookupOffHint).visibility)

        tap(activity.copyButton())

        assertFalse(copied().contains("lookup", ignoreCase = true), copied())
    }

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `Copy copies in the language of SenseScan`() {
        val activity = scanActivity()
        activity.read(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        val button = activity.findViewById<LinearLayout>(R.id.resultActionsContainer).buttons().firstOrNull { it.isNamed("Copiar") }

        assertNotNull(button, "Copiar")
        button.performClick()

        assertTrue(copied().contains("Formato:"), copied())
        assertEquals(listOf("Copiado al portapapeles."), spoken().filter { it.startsWith("Copiado") })
    }

    @Test
    fun `Copy is announced by the app voice when TalkBack is off`() {
        val activity = scanActivity()
        activity.read(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        tap(activity.copyButton())

        assertTrue(spoken().contains("Copied to the clipboard."), "spoken: ${spoken()}")
        assertEquals(emptyList(), announcements())
    }

    @Test
    fun `Copy is announced through TalkBack when it is on, and the app voice stays quiet about it`() {
        accessibility().setEnabled(true)
        accessibility().setTouchExplorationEnabled(true)
        val activity = scanActivity(shown = true)
        activity.read(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        tap(activity.copyButton())

        assertEquals(listOf("Copied to the clipboard."), announcements())
        assertFalse(spoken().contains("Copied to the clipboard."), "spoken: ${spoken()}")
    }

    @Test
    fun `Scan again removes Copy and the selectable text`() {
        val activity = scanActivity()
        activity.read(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()

        assertNull(activity.copyButton())
        assertFalse(activity.findViewById<TextView>(R.id.decodedValueText).isTextSelectable)
    }

    @Test
    fun `Copy never writes the scanned text to the log`() {
        val activity = scanActivity()
        activity.read(ScannedContent.PlainText("very secret value"), "very secret value", BarcodeFormatName.QR_CODE)

        tap(activity.copyButton())

        assertTrue(ShadowLog.getLogs().none { it.msg.contains("very secret value") }, "log: ${ShadowLog.getLogs().map { it.msg }}")
    }

    // -- Image screen ----------------------------------------------------------------

    @Test
    fun `the image result text and its detail lines are selectable`() {
        val activity = imageActivity()

        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)

        assertTrue(activity.findViewById<TextView>(R.id.imageScanOutcomeText).isTextSelectable, "result text")
        val details = activity.shownDetailViews()
        assertTrue(details.isNotEmpty())
        details.forEachIndexed { index, line -> assertTrue(line.isTextSelectable, "detail line $index") }
    }

    @Test
    fun `the image screen offers Copy whenever a code was read, alongside Accept and go back`() {
        val activity = imageActivity()

        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)

        val labels = activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer).buttons().map { it.text.toString() }
        assertTrue(labels.contains("Copy"), "labels: $labels")
        assertTrue(labels.contains("Accept and go back"), "labels: $labels")
    }

    @Test
    fun `the image screen offers no Copy when no code was read`() {
        val activity = imageActivity()
        val setOutcome = ImageScanActivity::class.java.getDeclaredMethod("setOutcome", ImageScanOutcome::class.java)
        setOutcome.isAccessible = true

        setOutcome.invoke(activity, ImageScanOutcome.NONE)

        assertNull(activity.copyButton())
        assertFalse(activity.findViewById<TextView>(R.id.imageScanOutcomeText).isTextSelectable)
    }

    @Test
    fun `image Copy puts the decoded content first and every detail line after it, not only the raw value`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        val shown = activity.shownDetailLines()

        tap(activity.copyButton())

        val lines = copied().split("\n")
        assertEquals(description, lines.first())
        assertEquals(shown, lines.drop(1))
    }

    @Test
    fun `image Copy includes the lookup lines and is announced, leaving the result on screen`() {
        val activity = imageActivity()
        LookupSettingsStore(context).setEnabled(true)
        val work = mutableListOf<Runnable>()
        activity.lookupClient = deferredClient(spriteJson, work)
        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        work.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
        val resultText = activity.findViewById<TextView>(R.id.imageScanOutcomeText).text.toString()

        tap(activity.copyButton())

        val text = copied()
        assertTrue(text.contains("Product: Sprite Zero") && text.contains("Brand: Coca-Cola") && text.contains("Quantity: 2.25 L"), text)
        assertTrue(spoken().contains("Copied to the clipboard."), "spoken: ${spoken()}")
        assertEquals(resultText, activity.findViewById<TextView>(R.id.imageScanOutcomeText).text.toString())
    }

    @Test
    fun `image Copy is announced through TalkBack when it is on`() {
        accessibility().setEnabled(true)
        accessibility().setTouchExplorationEnabled(true)
        val activity = imageActivity(shown = true)
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        val before = announcements().size

        tap(activity.copyButton())

        assertEquals(listOf("Copied to the clipboard."), announcements().drop(before))
    }

    // -- Wi-Fi password ----------------------------------------------------------------

    private val wifiRaw = "WIFI:T:WPA;S:HomeNet;P:hunter2pass;;"
    private val wifiSecured = ScannedContent.Wifi("HomeNet", ScannedContent.WifiSecurity.WPA, hasPassword = true)
    private val wifiOpenRaw = "WIFI:T:nopass;S:CafeNet;;"
    private val wifiOpen = ScannedContent.Wifi("CafeNet", ScannedContent.WifiSecurity.OPEN, hasPassword = false)

    private fun clipIsSensitive(): Boolean =
        clipboard().primaryClipDescription?.extras?.getBoolean(SENSITIVE_KEY, false) ?: false

    @Test
    fun `camera Copy of a secured Wi-Fi network adds the password on its own labelled line and marks the clip sensitive`() {
        val activity = scanActivity()
        activity.read(wifiSecured, wifiRaw, BarcodeFormatName.QR_CODE)
        val shown = activity.shownDetailLines()

        tap(activity.copyButton())

        val lines = copied().split("\n")
        assertEquals(shown + "Password: hunter2pass", lines.drop(1))
        assertTrue(clipIsSensitive(), "sensitive clip")
    }

    @Test
    fun `image Copy of a secured Wi-Fi network adds the password and marks the clip sensitive`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(wifiSecured, wifiRaw, BarcodeFormatName.QR_CODE)

        tap(activity.copyButton())

        assertEquals("Password: hunter2pass", copied().split("\n").last())
        assertTrue(clipIsSensitive(), "sensitive clip")
    }

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `Copy of a secured Wi-Fi network labels the password in Spanish`() {
        val activity = scanActivity()
        activity.read(wifiSecured, wifiRaw, BarcodeFormatName.QR_CODE)
        val button = activity.findViewById<LinearLayout>(R.id.resultActionsContainer).buttons().firstOrNull { it.isNamed("Copiar") }

        assertNotNull(button, "Copiar")
        button.performClick()

        assertEquals("Contraseña: hunter2pass", copied().split("\n").last())
    }

    @Test
    @Config(sdk = [32], qualifiers = "en")
    fun `on Android 12 Copy of a secured Wi-Fi network still marks the clip sensitive`() {
        val activity = scanActivity()
        activity.read(wifiSecured, wifiRaw, BarcodeFormatName.QR_CODE)

        tap(activity.copyButton())

        assertEquals("Password: hunter2pass", copied().split("\n").last())
        assertTrue(clipIsSensitive(), "sensitive clip on SDK 32")
    }

    // -- After a rotation --------------------------------------------------------------

    @Test
    fun `after a rotation the camera result is still selectable and still offers Copy`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        controller.get().read(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        val saved = Bundle()
        controller.saveInstanceState(saved)

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(saved).get()

        assertTrue(recreated.findViewById<TextView>(R.id.decodedValueText).isTextSelectable, "decoded value")
        val details = recreated.shownDetailViews()
        assertTrue(details.isNotEmpty())
        details.forEachIndexed { index, line -> assertTrue(line.isTextSelectable, "detail line $index") }
        tap(recreated.copyButton())
        assertEquals(description, copied().split("\n").first())
    }

    @Test
    fun `after a rotation the image result is still selectable and still offers Copy`() {
        MlKitContext.initializeIfNeeded(context)
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).create().start()
        controller.get().simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        val saved = Bundle()
        controller.saveInstanceState(saved)

        val recreated = Robolectric.buildActivity(ImageScanActivity::class.java).create(saved).get()

        assertTrue(recreated.findViewById<TextView>(R.id.imageScanOutcomeText).isTextSelectable, "result text")
        val details = recreated.shownDetailViews()
        assertTrue(details.isNotEmpty())
        details.forEachIndexed { index, line -> assertTrue(line.isTextSelectable, "detail line $index") }
        tap(recreated.copyButton())
        assertEquals(description, copied().split("\n").first())
    }

    @Test
    fun `Copy of an open Wi-Fi network has no password line and the clip is not sensitive`() {
        val activity = scanActivity()
        activity.read(wifiOpen, wifiOpenRaw, BarcodeFormatName.QR_CODE)

        tap(activity.copyButton())

        assertFalse(copied().contains("Password"), copied())
        assertFalse(clipIsSensitive(), "not sensitive")
    }

    @Test
    fun `Copy of a secured network whose password cannot be read stays plain`() {
        val activity = scanActivity()
        activity.read(wifiSecured, "WIFI:T:WPA;S:HomeNet;;", BarcodeFormatName.QR_CODE)

        tap(activity.copyButton())

        assertFalse(copied().contains("Password"), copied())
        assertFalse(clipIsSensitive(), "not sensitive")
    }

    @Test
    fun `Copy of anything else is not marked sensitive`() {
        val activity = scanActivity()
        activity.read(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        tap(activity.copyButton())

        assertFalse(clipIsSensitive(), "not sensitive")
    }

    @Test
    fun `Copy of a Wi-Fi password never writes it to the log`() {
        val activity = scanActivity()
        activity.read(wifiSecured, wifiRaw, BarcodeFormatName.QR_CODE)

        tap(activity.copyButton())

        assertTrue(ShadowLog.getLogs().none { it.msg.contains("hunter2pass") }, "log: ${ShadowLog.getLogs().map { it.msg }}")
    }

    private companion object {
        const val SENSITIVE_KEY = "android.content.extra.IS_SENSITIVE"
    }
}
