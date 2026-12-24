package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.TextView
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
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The focus behaviours the new order must keep. With the primary action first, the first
 * stop after the sentence is that action; "Scan again" as the primary still returns focus to the
 * title; the buttons are not rebuilt when the screen resumes, so focus stays on the same one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ResultActionsFocusTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun manager() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    @Before
    fun talkBackOn() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        manager().setEnabled(true)
        manager().setTouchExplorationEnabled(true)
    }

    @After
    fun drain() {
        repeat(10) {
            runCatching { shadowOf(Looper.getMainLooper()).idle() }
            Thread.sleep(50)
        }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun camera() = Robolectric.buildActivity(ScanActivity::class.java).setup().also {
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun image(): org.robolectric.android.controller.ActivityController<ImageScanActivity> {
        MlKitContext.initializeIfNeeded(context)
        return Robolectric.buildActivity(ImageScanActivity::class.java).setup()
    }

    private val link = ScannedContent.WebLink("example.com", secure = true, url = "https://example.com/menu")

    private fun ScanActivity.read(content: ScannedContent, raw: String) {
        simulateDecodedForTest(content, raw, BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** The focusable views of [root] in the order the keyboard and a switch walk them, and so TalkBack's linear order. */
    private fun focusOrder(root: View): List<View> {
        val found = ArrayList<View>()
        root.addFocusables(found, View.FOCUS_FORWARD, View.FOCUSABLES_ALL)
        return found.filter { it.isShown }
    }

    @Test
    fun `camera - the first stop after the sentence is the primary action, then Read details`() {
        val activity = camera().get()
        activity.read(link, "https://example.com/menu")

        val order = focusOrder(activity.findViewById(android.R.id.content))
        val sentence = activity.findViewById<TextView>(R.id.decodedValueText)
        val after = order.drop(order.indexOf(sentence) + 1).filterIsInstance<Button>().map { it.text.toString() }

        assertEquals(listOf("Open link", "Read details", "Accept and go back", "Copy", "Scan again"), after.take(5))
    }

    @Test
    fun `camera - with no content action the first stop after the sentence is Scan again`() {
        val activity = camera().get()
        activity.read(ScannedContent.PlainText("hello"), "hello")

        val order = focusOrder(activity.findViewById(android.R.id.content))
        val sentence = activity.findViewById<TextView>(R.id.decodedValueText)

        assertEquals("Scan again", (order[order.indexOf(sentence) + 1] as Button).text.toString())
    }

    @Test
    fun `camera - Scan again as the primary action still moves focus to the title`() {
        val activity = camera().get()
        activity.read(ScannedContent.PlainText("hello"), "hello")
        val title = activity.findViewById<TextView>(R.id.scanTitle)
        assertFalse(title.isAccessibilityFocused)

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(title.isAccessibilityFocused, "the title holds accessibility focus after Scan again")
    }

    @Test
    fun `camera - the result sentence holds focus after a decode, with the primary action first below it`() {
        val activity = camera().get()
        activity.read(ScannedContent.PlainText("hello"), "hello")

        assertTrue(activity.findViewById<TextView>(R.id.decodedValueText).isAccessibilityFocused)
    }

    @Test
    fun `camera - resuming does not rebuild the buttons, so focus stays on the same one`() {
        val controller = camera()
        val activity = controller.get()
        activity.read(link, "https://example.com/menu")
        val open = focusOrder(activity.findViewById(android.R.id.content)).filterIsInstance<Button>().first { it.text.toString() == "Open link" }
        open.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        assertTrue(open.isAccessibilityFocused)

        controller.pause().resume()
        shadowOf(Looper.getMainLooper()).idle()

        val after = focusOrder(activity.findViewById(android.R.id.content)).filterIsInstance<Button>().first { it.text.toString() == "Open link" }
        assertSame(open, after, "the same button instance: nothing was rebuilt, so TalkBack keeps its place")
        assertSame<Any?>(open.parent, activity.findViewById<View>(R.id.resultActionsContainer), "still where the order put it")
        assertFalse(activity.findViewById<TextView>(R.id.decodedValueText).isAccessibilityFocused, "no focus is pulled to the sentence")
        assertFalse(activity.findViewById<TextView>(R.id.scanTitle).isAccessibilityFocused, "no focus is pulled to the title")
    }

    @Test
    fun `image - the first stop after the sentence is the primary action`() {
        val activity = image().get()
        activity.simulateDecodedForTest(link, "https://example.com/menu", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()

        val order = focusOrder(activity.findViewById(android.R.id.content))
        val sentence = activity.findViewById<TextView>(R.id.imageScanOutcomeText)

        assertEquals("Open link", (order[order.indexOf(sentence) + 1] as Button).text.toString())
    }

    @Test
    fun `image - with no content action the first stop after the sentence is Choose another`() {
        val activity = image().get()
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()

        val order = focusOrder(activity.findViewById(android.R.id.content))
        val sentence = activity.findViewById<TextView>(R.id.imageScanOutcomeText)

        assertEquals("Choose another image or file", (order[order.indexOf(sentence) + 1] as Button).text.toString())
    }

    @Test
    fun `image - resuming does not rebuild the buttons and does not pull focus to the outcome`() {
        val controller = image()
        val activity = controller.get()
        activity.simulateDecodedForTest(link, "https://example.com/menu", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()
        val open = focusOrder(activity.findViewById(android.R.id.content)).filterIsInstance<Button>().first { it.text.toString() == "Open link" }
        open.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)

        controller.pause().resume()
        shadowOf(Looper.getMainLooper()).idle()

        val after = focusOrder(activity.findViewById(android.R.id.content)).filterIsInstance<Button>().first { it.text.toString() == "Open link" }
        assertSame(open, after, "the same button instance: nothing was rebuilt")
        assertSame<Any?>(open.parent, activity.findViewById<View>(R.id.imageScanActionsContainer), "still where the order put it")
        assertFalse(activity.findViewById<TextView>(R.id.imageScanOutcomeText).isAccessibilityFocused)
    }
}
