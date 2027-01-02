package com.sensescan.ui

import android.os.Looper
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.ui.lookup.HttpResponse
import com.sensescan.ui.lookup.HttpTransport
import com.sensescan.ui.lookup.PackageWarning
import com.sensescan.ui.lookup.ProductCache
import com.sensescan.ui.lookup.ProductLookupClient
import com.sensescan.ui.lookup.ProductLookupResult
import com.sensescan.ui.lookup.ProductType
import com.sensescan.ui.lookup.productCacheFile
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowTextToSpeech

/**
 * [ScanActivity]'s product lookup wiring, with a fake [HttpTransport] so no real network
 * is ever touched. [ScanActivity.simulateDecodedForTest] is the test seam that drives
 * the same path a real decode takes from `finishDecoding()` onward -- see its own KDoc.
 *
 * [ImageScanActivity] shares the exact same `productLookupDigitsFor` /
 * `productLookupDetailLines` / `productLookupSpokenTextFor` helpers (see the `lookup`
 * package's own tests); it cannot be instantiated under Robolectric at all (ML Kit --
 * see `WifiConnectLaunchTest`'s KDoc), so its wiring is covered through those shared
 * pure helpers instead of a second activity test here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class ScanActivityProductLookupTest {

    private class FakeHttpTransport(
        private val response: HttpResponse,
    ) : HttpTransport {
        var callCount = 0
            private set

        val urls = mutableListOf<String>()

        override fun fetch(url: String): HttpResponse {
            callCount++
            urls.add(url)
            return response
        }
    }

    /** Returns one queued [HttpResponse] per call, in order -- so two decodes in a row
     * (the "a second decode replaces the first" stale-drop path) can each get their own,
     * distinguishable answer. */
    private class SequencedHttpTransport(
        private val responses: List<HttpResponse>,
    ) : HttpTransport {
        var callCount = 0
            private set

        override fun fetch(url: String): HttpResponse {
            val response = responses[callCount]
            callCount++
            return response
        }
    }

    private fun startedActivity(): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance()
        shadowOf(tts).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    /**
     * The fetch itself runs synchronously (deterministic, no real thread needed), but
     * delivery to [ProductLookupClient]'s caller is deferred into [mainThreadWork]
     * rather than run in the same call stack -- mirroring the real [android.os.Handler]
     * posting production uses, where the posted callback always runs *after* the caller
     * of `lookup()` has already stored the token it returned. Running it eagerly, in the
     * same call stack as `lookup()` itself, would deliver the result before
     * `ScreenProductLookup.start` finishes assigning `activeToken`,
     * which would make every result look "late" and get dropped -- a test artifact, not
     * a real race (a real background executor can never resolve faster than the
     * assignment right after it completes on the calling thread).
     */
    private fun deferredClient(transport: HttpTransport, mainThreadWork: MutableList<Runnable>) = ProductLookupClient(
        transport = transport,
        backgroundExecutor = Executor { it.run() },
        mainThreadPoster = { runnable -> mainThreadWork.add(runnable) },
    )

    private fun detailTexts(activity: ScanActivity): List<String> =
        activity.shownDetailLines()

    @Test
    fun `a found product is announced instead of the number, and its detail lines are added`() {
        val activity = startedActivity()
        LookupSettingsStore(activity).setEnabled(true)
        val transport = FakeHttpTransport(
            HttpResponse(200, """{"product":{"product_name":"Sprite Zero","brands":"Coca-Cola","quantity":"2.25 L"},"status":1}"""),
        )
        val mainThreadWork = mutableListOf<Runnable>()
        activity.lookupClient = deferredClient(transport, mainThreadWork)

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        mainThreadWork.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()

        val spoken = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
        assertTrue(spoken.contains("Sprite Zero, Coca-Cola, 2.25 L"), "spoken so far: $spoken")
        // G6: the product arrived within the window, so the number is never announced.
        assertFalse(spoken.contains("7790895000997, EAN-13 barcode"), "the number must not be spoken; spoken so far: $spoken")

        val lines = detailTexts(activity)
        assertTrue(lines.contains("Product: Sprite Zero"))
        assertTrue(lines.contains("Brand: Coca-Cola"))
        assertTrue(lines.contains("Quantity: 2.25 L"))
        assertTrue(lines.contains("Source: Open Food Facts"))
    }

    @Test
    fun `the switch off means the transport is never called`() {
        val activity = startedActivity()
        // LookupSettingsStore defaults to off; nothing is set here.
        val transport = FakeHttpTransport(HttpResponse(200, """{"status":0}"""))
        activity.lookupClient = deferredClient(transport, mutableListOf())

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0, transport.callCount)
    }

    @Test
    fun `a late result after Scan again is dropped, never spoken or shown`() {
        val activity = startedActivity()
        LookupSettingsStore(activity).setEnabled(true)
        val transport = FakeHttpTransport(HttpResponse(200, """{"status":0}"""))
        // Captures the background task instead of running it immediately, so it can be
        // run "late" -- after the user has already tapped "Scan again".
        var capturedTask: Runnable? = null
        activity.lookupClient = ProductLookupClient(
            transport = transport,
            backgroundExecutor = Executor { task -> capturedTask = task },
            mainThreadPoster = { it.run() },
        )

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        activity.findViewById<Button>(R.id.scanAgainButton).performClick()
        capturedTask?.run()
        shadowOf(Looper.getMainLooper()).idle()

        val spoken = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
        assertFalse(
            spoken.any { text -> text.contains("not found", ignoreCase = true) },
            "a late not-found result must not be spoken after Scan again; spoken so far: $spoken",
        )
    }

    // -- P4 review finding (S): stale-drop paths beyond "Scan again" -------------------

    @Test
    fun `a decode replaced by a later decode drops the first lookup's late result, the later decode's own result still shows`() {
        val activity = startedActivity()
        LookupSettingsStore(activity).setEnabled(true)
        val transport = SequencedHttpTransport(
            listOf(
                HttpResponse(200, """{"status":0}"""), // the first (about-to-be-replaced) decode: not found
                HttpResponse(200, """{"product":{"product_name":"Second Product"},"status":1}"""), // the second: found
            ),
        )
        val capturedTasks = mutableListOf<Runnable>()
        activity.lookupClient = ProductLookupClient(
            transport = transport,
            backgroundExecutor = Executor { task -> capturedTasks.add(task) },
            mainThreadPoster = { it.run() },
        )

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        // A second decode replaces the first before its lookup answers -- the same class
        // of stale-result bug "Scan again" already guards against.
        activity.simulateDecodedForTest(ScannedContent.ProductNumber("9999999999993"), "9999999999993", BarcodeFormatName.EAN_13)

        // The first (now stale) lookup's result arrives late.
        capturedTasks[0].run()
        shadowOf(Looper.getMainLooper()).idle()
        var spoken = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
        assertFalse(
            spoken.contains("Product not found."),
            "the replaced decode's late result must not be spoken; spoken so far: $spoken",
        )
        assertFalse(
            detailTexts(activity).contains("Product not found."),
            "the replaced decode's late result must not be shown in the details",
        )

        // The second (current) decode's own lookup result arrives.
        capturedTasks[1].run()
        shadowOf(Looper.getMainLooper()).idle()
        spoken = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
        assertTrue(spoken.contains("Second Product"), "the current decode's own result must still be spoken; spoken so far: $spoken")
        assertTrue(
            detailTexts(activity).any { it.contains("Second Product") },
            "the current decode's own result must still be shown in the details",
        )
    }

    @Test
    fun `after onDestroy a late lookup result touches no views and throws nothing`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        val activity = controller.get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        LookupSettingsStore(activity).setEnabled(true)
        val transport = FakeHttpTransport(HttpResponse(200, """{"status":0}"""))
        var capturedTask: Runnable? = null
        activity.lookupClient = ProductLookupClient(
            transport = transport,
            backgroundExecutor = Executor { task -> capturedTask = task },
            mainThreadPoster = { it.run() },
        )

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        controller.pause().stop().destroy()

        // Must not throw and must not touch any destroyed view, even though a lookup was
        // still in flight when the activity went away.
        capturedTask?.run()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private val savedSprite = ProductLookupResult.Found("Sprite Zero", "Coca-Cola", "2.25 L")

    @Test
    fun `the switch off with a saved product shows and speaks it and makes no request`() {
        val activity = startedActivity()
        ProductCache(productCacheFile(activity)).put("7790895000997", false, savedSprite, 1)
        val transport = FakeHttpTransport(HttpResponse(200, """{"status":0}"""))
        val mainThreadWork = mutableListOf<Runnable>()
        activity.lookupClient = deferredClient(transport, mainThreadWork)

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        mainThreadWork.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0, transport.callCount)
        val spoken = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
        assertTrue(spoken.contains("Sprite Zero, Coca-Cola, 2.25 L"), "spoken so far: $spoken")
        val lines = detailTexts(activity)
        assertTrue(lines.contains("Product: Sprite Zero"), "details: $lines")
        assertTrue(lines.contains("Source: Open Food Facts"), "details: $lines")
    }

    @Test
    fun `the switch off with nothing saved shows and speaks nothing and makes no request`() {
        val activity = startedActivity()
        val transport = FakeHttpTransport(HttpResponse(200, """{"status":0}"""))
        val mainThreadWork = mutableListOf<Runnable>()
        activity.lookupClient = deferredClient(transport, mainThreadWork)

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        mainThreadWork.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0, transport.callCount)
        assertEquals(0, mainThreadWork.size, "nothing is even queued for delivery")
        val spoken = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
        assertFalse(spoken.any { it.contains("Sprite") || it.contains("not found", ignoreCase = true) || it.contains("connection") }, "spoken: $spoken")
        assertFalse(detailTexts(activity).any { it.startsWith("Product:") || it.startsWith("Source:") })
    }

    @Test
    fun `the switch on stores a found product so the next scan can use it with the switch off`() {
        val activity = startedActivity()
        LookupSettingsStore(activity).setEnabled(true)
        val transport = FakeHttpTransport(
            HttpResponse(200, """{"product":{"product_name":"Sprite Zero","brands":"Coca-Cola","quantity":"2.25 L"},"status":1}"""),
        )
        val mainThreadWork = mutableListOf<Runnable>()
        activity.lookupClient = deferredClient(transport, mainThreadWork)

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        mainThreadWork.forEach { it.run() }

        assertEquals(savedSprite, ProductCache(productCacheFile(activity)).get("7790895000997", false)?.product)
    }

    // -- Spanish medicines (CIMA) ---------------------------------------------------------

    private val cimaBody = """
        {"nombre":"ENALAPRIL CINFA 10 mg COMPRIMIDOS","labtitular":"Laboratorios Cinfa S.A.","receta":true,
         "docs":[{"tipo":2,"urlHtml":"https://cima.aemps.es/cima/dochtml/p/73300/P_73300.html","fecha":1752877813000}]}
    """.trimIndent()

    private fun textsIn(view: android.view.View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is android.view.ViewGroup -> (0 until view.childCount).flatMap { textsIn(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun resultActionButtons(activity: ScanActivity): List<Button> {
        val container = activity.findViewById<LinearLayout>(R.id.resultActionsContainer)
        return (0 until container.childCount).mapNotNull { container.getChildAt(it) as? Button }
    }

    @Test
    fun `a Spanish medicine is named from CIMA, spoken after the scan and offers the leaflet as a link`() {
        val activity = startedActivity()
        LookupSettingsStore(activity).setEnabled(true)
        val transport = FakeHttpTransport(HttpResponse(200, cimaBody))
        val mainThreadWork = mutableListOf<Runnable>()
        activity.lookupClient = deferredClient(transport, mainThreadWork)

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("8470006773819"), "8470006773819", BarcodeFormatName.EAN_13)
        mainThreadWork.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf("https://cima.aemps.es/cima/rest/medicamento?cn=677381"), transport.urls)
        val spoken = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
        val sentence = "Enalapril Cinfa 10 mg comprimidos, Laboratorios Cinfa S.A., With prescription"
        assertTrue(spoken.contains(sentence), "spoken so far: $spoken")
        assertTrue(spoken.indexOf(sentence) > spoken.indexOfFirst { it.contains("8470006773819") }, "after the scan announcement: $spoken")
        val lines = detailTexts(activity)
        assertTrue(lines.contains("Product: Enalapril Cinfa 10 mg comprimidos"), "details: $lines")
        assertTrue(lines.contains("Laboratory: Laboratorios Cinfa S.A."), "details: $lines")
        assertTrue(lines.contains("With prescription"), "details: $lines")
        assertTrue(lines.contains("Source: CIMA (AEMPS), package insert updated July 19, 2025"), "details: $lines")

        val leaflet = resultActionButtons(activity).single { it.text.toString() == "Patient information" }
        val info = AccessibilityNodeInfoCompat.wrap(leaflet.createAccessibilityNodeInfo())
        assertEquals("Link", info.roleDescription.toString())
    }

    @Test
    fun `the leaflet link asks for confirmation naming aemps dot es before anything opens`() {
        val activity = startedActivity()
        LookupSettingsStore(activity).setEnabled(true)
        val mainThreadWork = mutableListOf<Runnable>()
        activity.lookupClient = deferredClient(FakeHttpTransport(HttpResponse(200, cimaBody)), mainThreadWork)
        activity.simulateDecodedForTest(ScannedContent.ProductNumber("8470006773819"), "8470006773819", BarcodeFormatName.EAN_13)
        mainThreadWork.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
        while (shadowOf(activity).nextStartedActivity != null) Unit

        resultActionButtons(activity).single { it.text.toString() == "Patient information" }.performClick()

        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(dialog.isShowing)
        val message = textsIn(dialog.window!!.decorView).joinToString(" ")
        assertTrue(message.contains("aemps.es"), "dialog message: $message")
        assertNull(shadowOf(activity).nextStartedActivity, "nothing opens before the person confirms")
    }

    @Test
    fun `a medicine not found in CIMA says so and offers no leaflet`() {
        val activity = startedActivity()
        LookupSettingsStore(activity).setEnabled(true)
        val mainThreadWork = mutableListOf<Runnable>()
        activity.lookupClient = deferredClient(FakeHttpTransport(HttpResponse(204, "")), mainThreadWork)

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("8470006773819"), "8470006773819", BarcodeFormatName.EAN_13)
        mainThreadWork.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()

        val spoken = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
        assertTrue(spoken.contains("The medicine was not found in CIMA."), "spoken so far: $spoken")
        assertTrue(detailTexts(activity).contains("The medicine was not found in CIMA."))
        assertTrue(resultActionButtons(activity).none { it.text.toString() == "Patient information" })
    }

    @Test
    fun `a medicine with the switch off makes no request`() {
        val activity = startedActivity()
        val transport = FakeHttpTransport(HttpResponse(200, cimaBody))
        activity.lookupClient = deferredClient(transport, mutableListOf())

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("8470006773819"), "8470006773819", BarcodeFormatName.EAN_13)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0, transport.callCount)
    }

    @Test
    fun `the warnings of a GS1 package are spoken, shown in the result sentence and listed in the details`() {
        val activity = startedActivity()
        ProductCache(productCacheFile(activity)).put(
            "7791854204067",
            false,
            ProductLookupResult.Found(
                "Jugo de naranja",
                null,
                "750 mililitros",
                ProductType.GS1_AR,
                listOf(PackageWarning.EXCESS_SODIUM, PackageWarning.EXCESS_SUGARS),
            ),
            1,
        )

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7791854204067"), "7791854204067", BarcodeFormatName.EAN_13)
        shadowOf(Looper.getMainLooper()).idle()

        val warnings = "Package warnings: excess sodium, excess sugars"
        val spoken = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
        assertTrue(spoken.contains("Jugo de naranja, 750 mililitros. $warnings"), "spoken so far: $spoken")
        val sentence = activity.findViewById<TextView>(R.id.decodedValueText).text.toString()
        assertTrue(sentence.endsWith(". $warnings."), sentence)
        assertTrue(detailTexts(activity).contains(warnings))
    }
}
