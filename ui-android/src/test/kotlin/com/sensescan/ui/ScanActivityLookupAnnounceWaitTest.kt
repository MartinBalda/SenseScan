package com.sensescan.ui

import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.ui.lookup.HttpResponse
import com.sensescan.ui.lookup.HttpTransport
import com.sensescan.ui.lookup.PersonalLabelStore
import com.sensescan.ui.lookup.ProductLookupClient
import com.sensescan.ui.lookup.personalLabelsFile
import com.sensescan.ui.lookup.productCacheFile
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.time.Duration
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * G6: when a code starts a product lookup, the number announcement is held for up to
 * [LOOKUP_ANNOUNCE_WAIT_MILLIS]; a named product that arrives in time is announced
 * instead of the number. The "Scanned" event is spoken by the camera path and is not covered here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en")
class ScanActivityLookupAnnounceWaitTest {

    private val digits = "7790895000997"
    private val numberSentence = "7790895000997, EAN-13 barcode"
    private val productSentence = "Sprite Zero, Coca-Cola, 2.25 L"
    private val named = HttpResponse(
        200,
        """{"product":{"product_name":"Sprite Zero","brands":"Coca-Cola","quantity":"2.25 L"},"status":1}""",
    )
    private val notFound = HttpResponse(200, """{"status":0}""")
    private val pending = mutableListOf<Runnable>()

    @Before
    fun clean() {
        productCacheFile(ApplicationProvider.getApplicationContext()).deleteRecursively()
        accessibility().setEnabled(false)
        accessibility().setTouchExplorationEnabled(false)
    }

    private fun accessibility() =
        shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    private fun started(response: HttpResponse = named, visible: Boolean = false): ScanActivity {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        if (visible) controller.resume().visible()
        val activity = controller.get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        LookupSettingsStore(activity).setEnabled(true)
        activity.lookupClient = ProductLookupClient(
            transport = object : HttpTransport {
                override fun fetch(url: String) = response
            },
            backgroundExecutor = Executor { it.run() },
            mainThreadPoster = { pending.add(it) },
            isOnline = { true },
        )
        PersonalLabelStore(personalLabelsFile(activity)).clear()
        return activity
    }

    private fun decode(activity: ScanActivity, content: ScannedContent = ScannedContent.ProductNumber(digits), raw: String = digits) {
        activity.simulateDecodedForTest(content, raw, BarcodeFormatName.EAN_13)
    }

    private fun deliver() {
        pending.toList().also { pending.clear() }.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun advance(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList.toList()

    private fun top(activity: ScanActivity) = activity.findViewById<TextView>(R.id.decodedValueText)

    @Test
    fun `a product found within the window is spoken once and the number never`() {
        val activity = started()
        decode(activity)
        advance(500)
        assertFalse(spoken().contains(numberSentence), "the number is held: ${spoken()}")
        deliver()
        advance(LOOKUP_ANNOUNCE_WAIT_MILLIS + 500)

        assertFalse(spoken().contains(numberSentence), "spoken: ${spoken()}")
        assertEquals(1, spoken().count { it == productSentence }, "spoken: ${spoken()}")
    }

    @Test
    fun `the number text is on screen at once and the product replaces it when it arrives`() {
        val activity = started()
        decode(activity)
        assertTrue(top(activity).text.toString().contains(digits), top(activity).text.toString())
        deliver()
        assertTrue(top(activity).text.toString().contains("Sprite Zero"), top(activity).text.toString())
    }

    @Test
    fun `when the window expires the number is spoken and the late product follows queued`() {
        val activity = started()
        decode(activity)
        advance(LOOKUP_ANNOUNCE_WAIT_MILLIS + 100)
        assertTrue(spoken().contains(numberSentence), "spoken: ${spoken()}")
        deliver()

        val spoken = spoken()
        assertTrue(spoken.indexOf(numberSentence) in 0 until spoken.indexOf(productSentence), "spoken: $spoken")
    }

    @Test
    fun `a result that names nothing makes the number spoken first, then the result`() {
        val activity = started(notFound)
        decode(activity)
        deliver()

        val spoken = spoken()
        assertTrue(spoken.indexOf(numberSentence) in 0 until spoken.indexOf("Product not found."), "spoken: $spoken")
    }

    @Test
    fun `a code with no lookup is spoken at once, without waiting`() {
        val activity = started()
        decode(activity, ScannedContent.PlainText("hello"), "hello")

        assertTrue(spoken().any { it.contains("hello") }, "spoken: ${spoken()}")
    }

    @Test
    fun `with the lookup off and nothing saved the number is spoken at once`() {
        val activity = started()
        LookupSettingsStore(activity).setEnabled(false)
        decode(activity)

        assertTrue(spoken().contains(numberSentence), "spoken: ${spoken()}")
    }

    @Test
    fun `scanning again during the window says nothing for the old code`() {
        val activity = started()
        decode(activity)
        activity.findViewById<android.view.View>(R.id.scanAgainButton).performClick()
        deliver()
        advance(LOOKUP_ANNOUNCE_WAIT_MILLIS + 500)

        assertFalse(spoken().contains(numberSentence), "spoken: ${spoken()}")
        assertFalse(spoken().contains(productSentence), "spoken: ${spoken()}")
    }

    @Test
    fun `a new decode during the window drops the held announcement of the old one`() {
        val activity = started()
        decode(activity)
        decode(activity, ScannedContent.PlainText("hello"), "hello")
        advance(LOOKUP_ANNOUNCE_WAIT_MILLIS + 500)

        assertFalse(spoken().contains(numberSentence), "spoken: ${spoken()}")
        assertTrue(spoken().any { it.contains("hello") }, "spoken: ${spoken()}")
    }

    @Test
    fun `with TalkBack on focus waits for the product, then moves to the text that carries it`() {
        accessibility().setEnabled(true)
        accessibility().setTouchExplorationEnabled(true)
        val activity = started(visible = true)
        decode(activity)
        advance(300)
        assertFalse(top(activity).isAccessibilityFocused, "focus is held while the lookup is pending")
        deliver()
        advance(300)

        assertTrue(top(activity).isAccessibilityFocused)
        assertTrue(top(activity).text.toString().contains("Sprite Zero"), top(activity).text.toString())
        assertFalse(spoken().contains(numberSentence), "spoken: ${spoken()}")
    }

    @Test
    fun `with TalkBack on an expired window moves focus to the number text`() {
        accessibility().setEnabled(true)
        accessibility().setTouchExplorationEnabled(true)
        val activity = started(visible = true)
        decode(activity)
        advance(LOOKUP_ANNOUNCE_WAIT_MILLIS + 300)

        assertTrue(top(activity).isAccessibilityFocused)
        assertTrue(top(activity).text.toString().contains(digits), top(activity).text.toString())
    }

    @Test
    fun `the read details setting reads the details once, after the product`() {
        DetailsReadingStore(ApplicationProvider.getApplicationContext()).setEnabled(true)
        val activity = started()
        decode(activity)
        deliver()
        advance(LOOKUP_ANNOUNCE_WAIT_MILLIS + 500)

        val spoken = spoken()
        val detailsAt = spoken.indexOfFirst { it.startsWith("Format: EAN-13 barcode") }
        assertTrue(spoken.indexOf(productSentence) in 0 until detailsAt, "spoken: $spoken")
        assertEquals(1, spoken.count { it.startsWith("Format: EAN-13 barcode") }, "spoken: $spoken")
    }
}
