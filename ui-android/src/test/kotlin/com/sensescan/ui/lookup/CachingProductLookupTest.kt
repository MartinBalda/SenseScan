package com.sensescan.ui.lookup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The behaviour table of the on-device product cache, row by row, with a fake clock and transport. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CachingProductLookupTest {

    private class FakeTransport(var response: HttpResponse? = null, var error: IOException? = null) : HttpTransport {
        var calls = 0

        override fun fetch(url: String): HttpResponse {
            calls++
            error?.let { throw it }
            return response!!
        }
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val cache = ProductCache(productCacheFile(context).also { it.deleteRecursively() })
    private val transport = FakeTransport()
    private val posted = mutableListOf<Runnable>()
    private var today = 20_000L
    private var online = true
    private val client = ProductLookupClient(
        transport,
        Executor { it.run() },
        isOnline = { online },
        pause = {},
    ) { posted.add(it) }
    private val lookup = CachingProductLookup(client, cache, epochDay = { today })

    private val digits = "7790895000997"
    private val cola = ProductLookupResult.Found("Coca Cola", "Coca-Cola", "2,25 L")
    private val foundBody = """{"product":{"product_name":"Fanta","brands":"Coca-Cola","quantity":"1 L"},"status":1}"""
    private val fanta = ProductLookupResult.Found("Fanta", "Coca-Cola", "1 L")

    private var delivered: Pair<Int, ProductLookupResult>? = null

    private fun run(enabled: Boolean, local: Boolean = false): Int {
        delivered = null
        val token = lookup.lookup(digits, local, enabled) { t, r -> delivered = t to r }
        posted.forEach { it.run() }
        posted.clear()
        return token
    }

    @Test
    fun `on and online with nothing saved, it fetches, answers and saves a found product`() {
        transport.response = HttpResponse(200, foundBody)

        val token = run(enabled = true)

        assertEquals(1, transport.calls)
        assertEquals(token to fanta, delivered)
        assertEquals(CachedProduct(fanta, 20_000), cache.get(digits, false))
    }

    @Test
    fun `a product found after the saved data was cleared is answered but not saved`() {
        transport.response = HttpResponse(200, foundBody)

        delivered = null
        val token = lookup.lookup(digits, false, true) { t, r -> delivered = t to r }
        cache.clear()
        posted.forEach { it.run() }
        posted.clear()

        assertEquals(token to fanta, delivered)
        assertNull(cache.get(digits, false))
    }

    @Test
    fun `on, a fresh entry answers without a request`() {
        cache.put(digits, false, cola, 19_990)

        val token = run(enabled = true)

        assertEquals(0, transport.calls)
        assertEquals(token to cola, delivered)
    }

    @Test
    fun `an entry 30 days old is still fresh`() {
        cache.put(digits, false, cola, today - 30)

        run(enabled = true)

        assertEquals(0, transport.calls)
        assertEquals(cola, delivered?.second)
    }

    @Test
    fun `an entry 31 days old is fetched again and replaced`() {
        cache.put(digits, false, cola, today - 31)
        transport.response = HttpResponse(200, foundBody)

        run(enabled = true)

        assertEquals(1, transport.calls)
        assertEquals(fanta, delivered?.second)
        assertEquals(CachedProduct(fanta, today), cache.get(digits, false))
    }

    @Test
    fun `an entry dated in the future is stale and is fetched again online`() {
        cache.put(digits, false, cola, today + 5)
        transport.response = HttpResponse(200, foundBody)

        run(enabled = true)

        assertEquals(1, transport.calls)
        assertEquals(fanta, delivered?.second)
        assertEquals(CachedProduct(fanta, today), cache.get(digits, false))
    }

    @Test
    fun `an entry dated in the future still answers offline`() {
        cache.put(digits, false, cola, today + 5)
        transport.error = IOException("offline")

        run(enabled = true)

        assertEquals(cola, delivered?.second)
    }

    @Test
    fun `an entry dated in the future still answers with the switch off and no request`() {
        cache.put(digits, false, cola, today + 5)

        run(enabled = false)

        assertEquals(0, transport.calls)
        assertEquals(cola, delivered?.second)
    }

    @Test
    fun `on and offline, a stale entry still answers`() {
        online = false
        cache.put(digits, false, cola, today - 400)
        transport.error = IOException("offline")

        val token = run(enabled = true)

        assertEquals(1, transport.calls)
        assertEquals(token to cola, delivered)
        assertEquals(today - 400, cache.get(digits, false)?.epochDay, "an offline answer must not refresh the day")
    }

    @Test
    fun `on and offline with nothing saved, it reports no connection`() {
        online = false
        transport.error = IOException("offline")

        run(enabled = true)

        assertEquals(ProductLookupResult.NoConnection, delivered?.second)
        assertNull(cache.get(digits, false))
    }

    @Test
    fun `on and online but the service failing, nothing saved, it reports the service not answering and saves nothing`() {
        transport.error = IOException("timed out")

        run(enabled = true)

        assertEquals(ProductLookupResult.ServiceUnavailable, delivered?.second)
        assertNull(cache.get(digits, false))
    }

    @Test
    fun `a server error also falls back to a saved product`() {
        cache.put(digits, false, cola, today - 90)
        transport.response = HttpResponse(503, "")

        run(enabled = true)

        assertEquals(cola, delivered?.second)
    }

    @Test
    fun `a product not found is reported and never saved`() {
        transport.response = HttpResponse(200, """{"status":0}""")

        run(enabled = true)

        assertEquals(ProductLookupResult.NotFound, delivered?.second)
        assertNull(cache.get(digits, false))
    }

    @Test
    fun `not found does not erase an older saved product`() {
        cache.put(digits, false, cola, today - 31)
        transport.response = HttpResponse(200, """{"status":0}""")

        run(enabled = true)

        assertEquals(ProductLookupResult.NotFound, delivered?.second)
        assertEquals(cola, cache.get(digits, false)?.product)
    }

    @Test
    fun `off, a saved product of any age answers and nothing is requested or written`() {
        cache.put(digits, false, cola, today - 1_000)

        val token = run(enabled = false)

        assertEquals(0, transport.calls)
        assertEquals(token to cola, delivered)
        assertEquals(today - 1_000, cache.get(digits, false)?.epochDay)
    }

    @Test
    fun `off with nothing saved, there is no result, no request and nothing saved`() {
        transport.response = HttpResponse(200, foundBody)

        run(enabled = false)

        assertEquals(0, transport.calls)
        assertNull(delivered)
        assertNull(cache.get(digits, false))
    }

    @Test
    fun `entries of the other name preference are not used`() {
        cache.put(digits, true, cola, today)
        transport.response = HttpResponse(200, foundBody)

        run(enabled = true, local = false)

        assertEquals(1, transport.calls)
        assertEquals(fanta, delivered?.second)
    }

    @Test
    fun `off, an entry of the other name preference is not used`() {
        cache.put(digits, true, cola, today)

        run(enabled = false, local = false)

        assertNull(delivered)
    }

    @Test
    fun `a cached answer is delivered later, after the token is returned`() {
        cache.put(digits, false, cola, today)
        var called = false

        val token = lookup.lookup(digits, false, true) { _, _ -> called = true }

        assertTrue(token > 0)
        assertEquals(false, called, "delivery goes through the main thread poster, never inline")
        posted.forEach { it.run() }
        assertTrue(called)
    }

    @Test
    fun `every lookup gets its own token, cached or fetched`() {
        cache.put(digits, false, cola, today)
        val first = run(enabled = true)
        transport.response = HttpResponse(200, """{"status":0}""")
        val second = lookup.lookup("5000112637922", false, true) { _, _ -> }
        val third = run(enabled = false)

        assertEquals(3, setOf(first, second, third).size)
        assertNotEquals(first, second)
    }

    private fun nothingToShowFor(digits: String, enabled: Boolean): Boolean {
        var called = false
        lookup.lookup(digits, false, enabled, onNothingToShow = { called = true }) { _, _ -> }
        posted.forEach { it.run() }
        posted.clear()
        return called
    }

    @Test
    fun `the switch off with nothing saved reports that there is nothing to show`() {
        assertTrue(nothingToShowFor(digits, enabled = false))
        assertEquals(0, transport.calls)
    }

    @Test
    fun `a saved product, the switch on, or a code that is never looked up report nothing`() {
        transport.response = HttpResponse(200, """{"status":0}""")
        assertEquals(false, nothingToShowFor(digits, enabled = true))
        cache.put(digits, false, cola, today)
        assertEquals(false, nothingToShowFor(digits, enabled = false))
        assertEquals(false, nothingToShowFor("12345", enabled = false))
    }
}
