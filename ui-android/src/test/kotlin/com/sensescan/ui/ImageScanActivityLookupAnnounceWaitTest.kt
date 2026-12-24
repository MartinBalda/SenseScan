package com.sensescan.ui

import android.content.Context
import android.os.Looper
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * G6 on the image, file and clipboard screen: the number announcement is held while a product
 * lookup is expected, and a named product that arrives within [LOOKUP_ANNOUNCE_WAIT_MILLIS] is
 * announced instead of it. See [ScanActivityLookupAnnounceWaitTest] for the live camera's twin.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en")
class ImageScanActivityLookupAnnounceWaitTest {

    private val digits = "7790895000997"
    private val numberText = "7790895000997, EAN-13 barcode"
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

    private fun started(response: HttpResponse = named, visible: Boolean = false): ImageScanActivity {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).create()
        if (visible) controller.start().resume().visible()
        val activity = controller.get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(android.speech.tts.TextToSpeech.SUCCESS)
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

    private fun decode(activity: ImageScanActivity, content: ScannedContent = ScannedContent.ProductNumber(digits), raw: String = digits) {
        activity.simulateDecodedForTest(content, raw, BarcodeFormatName.EAN_13)
    }

    private fun deliver() {
        pending.toList().also { pending.clear() }.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun advance(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList.toList()

    private fun top(activity: ImageScanActivity) = activity.findViewById<TextView>(R.id.imageScanOutcomeText)

    @Test
    fun `a product found within the window is spoken and the number never`() {
        val activity = started()
        decode(activity)
        advance(500)
        assertFalse(spoken().any { it.contains(numberText) }, "the number is held: ${spoken()}")
        deliver()
        advance(LOOKUP_ANNOUNCE_WAIT_MILLIS + 500)

        assertFalse(spoken().any { it.contains(numberText) }, "spoken: ${spoken()}")
        assertTrue(spoken().any { it.contains("Sprite Zero, Coca-Cola, 2.25 L") }, "spoken: ${spoken()}")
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
    fun `when the window expires the number is spoken before the late product`() {
        val activity = started()
        decode(activity)
        advance(LOOKUP_ANNOUNCE_WAIT_MILLIS + 100)
        assertTrue(spoken().any { it.contains(numberText) }, "spoken: ${spoken()}")
        deliver()

        val spoken = spoken()
        val numberAt = spoken.indexOfFirst { it.contains(numberText) }
        val productAt = spoken.indexOfFirst { it.contains("Sprite Zero, Coca-Cola, 2.25 L") }
        assertTrue(numberAt in 0 until productAt, "spoken: $spoken")
    }

    @Test
    fun `a result that names nothing makes the number spoken first, then the result`() {
        val activity = started(notFound)
        decode(activity)
        deliver()

        val spoken = spoken()
        val numberAt = spoken.indexOfFirst { it.contains(numberText) }
        assertTrue(numberAt >= 0 && numberAt < spoken.indexOf("Product not found."), "spoken: $spoken")
    }

    @Test
    fun `a code with no lookup is spoken at once, without waiting`() {
        val activity = started()
        decode(activity, ScannedContent.PlainText("hello"), "hello")

        assertTrue(spoken().any { it.contains("hello") }, "spoken: ${spoken()}")
    }

    @Test
    fun `a new read during the window drops the held announcement of the old one`() {
        val activity = started()
        decode(activity)
        decode(activity, ScannedContent.PlainText("hello"), "hello")
        advance(LOOKUP_ANNOUNCE_WAIT_MILLIS + 500)

        assertFalse(spoken().any { it.contains(numberText) }, "spoken: ${spoken()}")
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
    }
}
