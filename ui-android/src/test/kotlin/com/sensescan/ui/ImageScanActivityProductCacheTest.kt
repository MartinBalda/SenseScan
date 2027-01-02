package com.sensescan.ui

import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.ui.lookup.CachingProductLookup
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
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [ImageScanActivity] consults the on-device product cache like [ScanActivity] does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ImageScanActivityProductCacheTest {

    private class CountingTransport : HttpTransport {
        var calls = 0

        override fun fetch(url: String): HttpResponse {
            calls++
            return HttpResponse(200, """{"status":0}""")
        }
    }

    private val sprite = ProductLookupResult.Found("Sprite Zero", "Coca-Cola", "2.25 L")

    private fun activity(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        return Robolectric.buildActivity(ImageScanActivity::class.java).create().get()
    }

    private fun details(activity: ImageScanActivity): List<String> =
        activity.shownDetailLines()

    private fun clientWith(transport: HttpTransport, work: MutableList<Runnable>) =
        ProductLookupClient(transport, Executor { it.run() }) { work.add(it) }

    @Test
    fun `the switch off with a saved product shows it and makes no request`() {
        val activity = activity()
        ProductCache(productCacheFile(activity)).put("7790895000997", false, sprite, 1)
        val transport = CountingTransport()
        val work = mutableListOf<Runnable>()
        activity.lookupClient = clientWith(transport, work)

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        work.forEach { it.run() }

        assertEquals(0, transport.calls)
        assertTrue(details(activity).contains("Product: Sprite Zero"), "details: ${details(activity)}")
    }

    @Test
    fun `the switch on with a fresh saved product shows it and makes no request`() {
        val activity = activity()
        LookupSettingsStore(activity).setEnabled(true)
        val today = System.currentTimeMillis() / CachingProductLookup.MILLIS_PER_DAY
        ProductCache(productCacheFile(activity)).put("7790895000997", false, sprite, today)
        val transport = CountingTransport()
        val work = mutableListOf<Runnable>()
        activity.lookupClient = clientWith(transport, work)

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        work.forEach { it.run() }

        assertEquals(0, transport.calls)
        assertTrue(details(activity).contains("Product: Sprite Zero"), "details: ${details(activity)}")
    }

    @Test
    fun `the switch off with nothing saved shows no product and makes no request`() {
        val activity = activity()
        val transport = CountingTransport()
        val work = mutableListOf<Runnable>()
        activity.lookupClient = clientWith(transport, work)

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        work.forEach { it.run() }

        assertEquals(0, transport.calls)
        assertEquals(0, work.size)
        assertFalse(details(activity).any { it.startsWith("Product:") || it.startsWith("Source:") })
    }

    @Test
    fun `the warnings of a GS1 package end the result sentence and are a detail line`() {
        val activity = activity()
        val juice = ProductLookupResult.Found(
            "Jugo de naranja",
            null,
            "750 mililitros",
            ProductType.GS1_AR,
            listOf(PackageWarning.EXCESS_SODIUM, PackageWarning.EXCESS_SUGARS),
        )
        ProductCache(productCacheFile(activity)).put("7791854204067", false, juice, 1)
        val work = mutableListOf<Runnable>()
        activity.lookupClient = clientWith(CountingTransport(), work)

        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7791854204067"), "7791854204067", BarcodeFormatName.EAN_13)
        work.forEach { it.run() }

        val warnings = "Package warnings: excess sodium, excess sugars"
        val sentence = activity.findViewById<TextView>(R.id.imageScanOutcomeText).text.toString()
        assertTrue(sentence.contains("Jugo de naranja, 750 mililitros"), sentence)
        assertTrue(sentence.trimEnd('.').endsWith(". $warnings"), sentence)
        assertTrue(details(activity).contains(warnings), "details: ${details(activity)}")
    }
}
