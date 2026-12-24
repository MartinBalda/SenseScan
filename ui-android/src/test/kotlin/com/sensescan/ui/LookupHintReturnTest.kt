package com.sensescan.ui

import android.app.Application
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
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
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * M2: the "Product lookup is off" hint was stale. After "Turn on in Settings" turns the
 * lookup on and the person comes back, the result screen drops the hint and looks the
 * product up, as a fresh scan would. If lookup is still off, nothing changes and nothing
 * is said.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class LookupHintReturnTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val digits = "7790895000997"
    private val spriteJson =
        """{"product":{"product_name":"Sprite Zero","brands":"Coca-Cola","quantity":"2.25 L"},"status":1}"""

    private class CountingTransport(private val body: String) : HttpTransport {
        var calls = 0
            private set

        override fun fetch(url: String): HttpResponse {
            calls++
            return HttpResponse(200, body)
        }
    }

    @Before
    fun cleanState() {
        productCacheFile(context).deleteRecursively()
        LookupSettingsStore(context).setEnabled(false)
    }

    private fun client(transport: HttpTransport, work: MutableList<Runnable>) = ProductLookupClient(
        transport = transport,
        backgroundExecutor = Executor { it.run() },
        mainThreadPoster = { work.add(it) },
    )

    private fun runWork(work: MutableList<Runnable>) {
        val pending = work.toList()
        work.clear()
        pending.forEach { it.run() }
    }

    private fun View.visible() = visibility == View.VISIBLE

    private fun LinearLayout.lines(): List<String> = (0 until childCount).map { (getChildAt(it) as TextView).text.toString() }

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList

    // -- Camera screen ---------------------------------------------------------------

    @Test
    fun `camera - coming back with lookup on drops the hint and looks the product up`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        val activity = controller.get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        val transport = CountingTransport(spriteJson)
        val work = mutableListOf<Runnable>()
        activity.lookupClient = client(transport, work)
        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        assertTrue(activity.findViewById<View>(R.id.lookupOffHint).visible(), "hint before leaving")

        // The person turns lookup on in Settings and comes back.
        LookupSettingsStore(context).setEnabled(true)
        controller.pause().resume()
        runWork(work)
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(activity.findViewById<View>(R.id.lookupOffHint).visible(), "hint gone")
        assertFalse(activity.findViewById<View>(R.id.lookupOffSettingsButton).visible(), "button gone")
        assertEquals(1, transport.calls, "the lookup ran once")
        val lines = activity.shownDetailLines()
        assertTrue(lines.contains("Product: Sprite Zero"), "details: $lines")
        assertTrue(spoken().contains("Sprite Zero, Coca-Cola, 2.25 L"), "spoken: ${spoken()}")
    }

    @Test
    fun `camera - coming back with lookup still off changes nothing and says nothing`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        val activity = controller.get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        val transport = CountingTransport(spriteJson)
        val work = mutableListOf<Runnable>()
        activity.lookupClient = client(transport, work)
        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        val before = spoken().toList()

        controller.pause().resume()
        runWork(work)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(activity.findViewById<View>(R.id.lookupOffHint).visible(), "hint stays")
        assertTrue(activity.findViewById<View>(R.id.lookupOffSettingsButton).visible(), "button stays")
        assertEquals(0, transport.calls)
        assertTrue(spoken().drop(before.size).none { it.contains("lookup", ignoreCase = true) }, "spoken: ${spoken()}")
    }

    @Test
    fun `camera - a result without the hint is not looked up again on resume`() {
        LookupSettingsStore(context).setEnabled(true)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        val activity = controller.get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        val transport = CountingTransport(spriteJson)
        val work = mutableListOf<Runnable>()
        activity.lookupClient = client(transport, work)
        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        runWork(work)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, transport.calls)

        controller.pause().resume()
        runWork(work)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, transport.calls, "no second request")
        assertEquals(1, activity.shownDetailLines().count { it == "Product: Sprite Zero" })
    }

    @Test
    fun `camera - a product result rotated keeps its product lookup when lookup is turned on afterwards`() {
        val first = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        first.get().lookupClient = client(CountingTransport(spriteJson), mutableListOf())
        first.get().simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        assertTrue(first.get().findViewById<View>(R.id.lookupOffHint).visible(), "hint before the rotation")
        val saved = android.os.Bundle()
        first.saveInstanceState(saved)

        // The phone rotates, then the person turns lookup on in Settings and comes back.
        val rotated = Robolectric.buildActivity(ScanActivity::class.java).create(saved).start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        val transport = CountingTransport(spriteJson)
        val work = mutableListOf<Runnable>()
        rotated.get().lookupClient = client(transport, work)
        LookupSettingsStore(context).setEnabled(true)
        rotated.resume()
        runWork(work)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, transport.calls, "the lookup runs for an EAN-13 restored after a rotation")
        assertFalse(rotated.get().findViewById<View>(R.id.lookupOffHint).visible(), "hint gone")
        val lines = rotated.get().shownDetailLines()
        assertTrue(lines.contains("Product: Sprite Zero"), "details: $lines")
    }

    // -- Image screen ----------------------------------------------------------------

    private fun imageController(): org.robolectric.android.controller.ActivityController<ImageScanActivity> {
        MlKitContext.initializeIfNeeded(context)
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).create().start().resume()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller
    }

    @Test
    fun `image - coming back with lookup on drops the hint and looks the product up`() {
        val controller = imageController()
        val activity = controller.get()
        val transport = CountingTransport(spriteJson)
        val work = mutableListOf<Runnable>()
        activity.lookupClient = client(transport, work)
        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        assertTrue(activity.findViewById<View>(R.id.lookupOffHint).visible(), "hint before leaving")

        LookupSettingsStore(context).setEnabled(true)
        controller.pause().resume()
        runWork(work)
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(activity.findViewById<View>(R.id.lookupOffHint).visible(), "hint gone")
        assertFalse(activity.findViewById<View>(R.id.lookupOffSettingsButton).visible(), "button gone")
        assertEquals(1, transport.calls, "the lookup ran once")
        val lines = activity.shownDetailLines()
        assertTrue(lines.contains("Product: Sprite Zero"), "details: $lines")
        assertEquals(1, spoken().count { it == "Sprite Zero, Coca-Cola, 2.25 L" }, "spoken: ${spoken()}")
    }

    @Test
    fun `camera - two quick resumes before the answer arrives start one lookup and say it once`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        val activity = controller.get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        val transport = CountingTransport(spriteJson)
        val work = mutableListOf<Runnable>()
        activity.lookupClient = client(transport, work)
        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        LookupSettingsStore(context).setEnabled(true)

        controller.pause().resume()
        controller.pause().resume()
        runWork(work)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, transport.calls, "one lookup")
        assertEquals(1, activity.shownDetailLines().count { it == "Product: Sprite Zero" })
        assertEquals(1, spoken().count { it == "Sprite Zero, Coca-Cola, 2.25 L" }, "spoken: ${spoken()}")
    }

    @Test
    fun `image - two quick resumes before the answer arrives start one lookup and say it once`() {
        val controller = imageController()
        val activity = controller.get()
        val transport = CountingTransport(spriteJson)
        val work = mutableListOf<Runnable>()
        activity.lookupClient = client(transport, work)
        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        LookupSettingsStore(context).setEnabled(true)

        controller.pause().resume()
        controller.pause().resume()
        runWork(work)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, transport.calls, "one lookup")
        assertEquals(1, activity.shownDetailLines().count { it == "Product: Sprite Zero" })
        assertEquals(1, spoken().count { it == "Sprite Zero, Coca-Cola, 2.25 L" }, "spoken: ${spoken()}")
    }

    @Test
    fun `image - coming back with lookup still off changes nothing and says nothing`() {
        val controller = imageController()
        val activity = controller.get()
        val transport = CountingTransport(spriteJson)
        val work = mutableListOf<Runnable>()
        activity.lookupClient = client(transport, work)
        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        val before = spoken().toList()

        controller.pause().resume()
        runWork(work)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(activity.findViewById<View>(R.id.lookupOffHint).visible(), "hint stays")
        assertTrue(activity.findViewById<View>(R.id.lookupOffSettingsButton).visible(), "button stays")
        assertEquals(0, transport.calls)
        assertTrue(spoken().drop(before.size).none { it.contains("lookup", ignoreCase = true) }, "spoken: ${spoken()}")
    }
}
