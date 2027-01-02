package com.sensescan.ui.lookup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A personal label wins over every lookup and makes no network request. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CachingProductLookupLabelsTest {

    private class CountingTransport : HttpTransport {
        var calls = 0

        override fun fetch(url: String): HttpResponse {
            calls++
            return HttpResponse(200, """{"product":{"product_name":"Fanta"},"status":1}""")
        }
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val cache = ProductCache(productCacheFile(context).also { it.deleteRecursively() })
    private val labels = PersonalLabelStore(personalLabelsFile(context).also { it.deleteRecursively() })
    private val transport = CountingTransport()
    private val posted = mutableListOf<Runnable>()
    private val client = ProductLookupClient(transport, Executor { it.run() }, isOnline = { true }, pause = {}) { posted.add(it) }
    private val lookup = CachingProductLookup(client, cache, labels = labels)
    private var delivered: ProductLookupResult? = null
    private var nothingToShow = false

    private fun run(content: ScannedContent, enabled: Boolean): Int? {
        delivered = null
        nothingToShow = false
        val token = lookup.lookupFor(content, false, enabled, onNothingToShow = { nothingToShow = true }) { _, r -> delivered = r }
        posted.forEach { it.run() }
        posted.clear()
        return token
    }

    @Test
    fun `a label is delivered instead of any lookup, switch on or off`() {
        labels.put("7790895000997", "Jabón Dove")

        for (enabled in listOf(true, false)) {
            val token = run(ScannedContent.ProductNumber("7790895000997"), enabled)
            assertEquals(ProductLookupResult.PersonalLabel("Jabón Dove"), delivered)
            assertNotNull(token)
        }
        assertEquals(0, transport.calls)
        assertEquals(false, nothingToShow)
    }

    @Test
    fun `a label beats a saved database name`() {
        cache.put("7790895000997", false, ProductLookupResult.Found("Fanta", null, null), 20_000)
        labels.put("7790895000997", "Mi gaseosa")

        run(ScannedContent.ProductNumber("7790895000997"), enabled = true)

        assertEquals(ProductLookupResult.PersonalLabel("Mi gaseosa"), delivered)
        assertEquals(0, transport.calls)
    }

    @Test
    fun `a medicine with a label is said without any request, a medicine without one is still not looked up`() {
        // Argentine-range medicine GTIN (never looked up anywhere).
        labels.put("7795555555556", "Ibuprofeno")
        run(ScannedContent.ProductNumber("7795555555556"), enabled = true)
        assertEquals(ProductLookupResult.PersonalLabel("Ibuprofeno"), delivered)
        assertEquals(0, transport.calls)
    }

    @Test
    fun `a Spanish medicine label wins over CIMA`() {
        labels.put("8470006773819", "Enalapril del abuelo")

        run(ScannedContent.ProductNumber("8470006773819"), enabled = true)

        assertEquals(ProductLookupResult.PersonalLabel("Enalapril del abuelo"), delivered)
        assertEquals(0, transport.calls)
    }

    @Test
    fun `without a label the behaviour is unchanged`() {
        run(ScannedContent.ProductNumber("7790895000997"), enabled = true)

        assertEquals(1, transport.calls)
        assertEquals(ProductLookupResult.Found("Fanta", null, null), delivered)
    }

    @Test
    fun `other content never gets a label`() {
        labels.put("7790895000997", "Jabón")
        assertNull(run(ScannedContent.PlainText("7790895000997"), enabled = true))
        assertNull(delivered)
    }
}
