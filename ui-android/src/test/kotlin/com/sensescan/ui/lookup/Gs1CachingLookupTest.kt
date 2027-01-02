package com.sensescan.ui.lookup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The scan flow with GS1 Argentina first and Open Food Facts as the fallback, through
 * [CachingProductLookup], with one fake transport for both sources (GET is Open Food Facts, POST is GS1).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Gs1CachingLookupTest {

    private class FakeTransport : HttpTransport {
        val offAnswers = ArrayDeque<Any>()
        val gs1Answers = ArrayDeque<Any>()
        var offCalls = 0
        var gs1Calls = 0

        override fun fetch(url: String): HttpResponse {
            offCalls++
            return next(offAnswers)
        }

        override fun post(url: String, headers: Map<String, String>, body: String): HttpResponse {
            // The token request is not a lookup: it is always answered.
            if (url.endsWith("/token")) return HttpResponse(200, """{"access_token":"t","expires_in":86399}""")
            gs1Calls++
            return next(gs1Answers)
        }

        private fun next(queue: ArrayDeque<Any>): HttpResponse {
            val answer = queue.removeFirst()
            if (answer is IOException) throw answer
            return answer as HttpResponse
        }
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val cache = ProductCache(productCacheFile(context).also { it.deleteRecursively() })
    private val transport = FakeTransport()
    private var today = 20_000L
    private val gs1 = Gs1ArgentinaApi(transport, Gs1Credentials("https://wst.gs1.org.ar", "u", "p"), pause = {})
    private val client = ProductLookupClient(
        transport,
        Executor { it.run() },
        isOnline = { true },
        pause = {},
        gs1 = gs1,
        mainThreadPoster = { it.run() },
    )
    private val lookup = CachingProductLookup(client, cache, epochDay = { today })

    private val digits = "7790010007344"
    private val gs1Found = HttpResponse(200, """{"Descripcion":"COLONIA","Marca":"CARICIA","SOURCE":"GS1 Argentina"}""")
    private val gs1Message = HttpResponse(200, """{"${'$'}id":"1","Message":"El GTIN14 no existe."}""")
    private val gs1Licensee = HttpResponse(200, """{"Descripcion":"","RazonSocial":"EDITORIAL ALBATROS","SOURCE":"GRP"}""")
    private val offFound = HttpResponse(200, """{"product":{"product_name":"Fanta","brands":"Coca-Cola"},"status":1}""")
    private val offNotFound = HttpResponse(200, """{"status":0}""")

    private val colonia = ProductLookupResult.Found("Colonia caricia", "Caricia", null, ProductType.GS1_AR)
    private val fanta = ProductLookupResult.Found("Fanta", "Coca-Cola", null)

    private val delivered = mutableListOf<Pair<Int, ProductLookupResult>>()

    private fun run(enabled: Boolean = true, code: String = digits): Int {
        delivered.clear()
        return lookup.lookup(code, false, enabled) { t, r -> delivered.add(t to r) }
    }

    @Test
    fun `GS1 found is announced, saved with its source and Open Food Facts is not asked`() {
        transport.gs1Answers += gs1Found

        val token = run()

        assertEquals(listOf<Pair<Int, ProductLookupResult>>(token to colonia), delivered)
        assertEquals(0, transport.offCalls)
        assertEquals(CachedProduct(colonia, today), cache.get(digits, false))
    }

    @Test
    fun `GS1 with no product falls back to Open Food Facts and answers once with the same token`() {
        transport.gs1Answers += gs1Message
        transport.offAnswers += offFound

        val token = run()

        assertEquals(listOf<Pair<Int, ProductLookupResult>>(token to fanta), delivered)
        assertEquals(CachedProduct(fanta, today), cache.get(digits, false))
    }

    @Test
    fun `a licensee with no product anywhere is announced with the company and not saved`() {
        transport.gs1Answers += gs1Licensee
        transport.offAnswers += offNotFound

        val token = run()

        assertEquals(listOf<Pair<Int, ProductLookupResult>>(token to ProductLookupResult.LicenseeOnly("Editorial Albatros")), delivered)
        assertNull(cache.get(digits, false))
    }

    @Test
    fun `a licensee does not hide a product Open Food Facts has`() {
        transport.gs1Answers += gs1Licensee
        transport.offAnswers += offFound

        run()

        assertEquals(fanta, delivered.single().second)
    }

    @Test
    fun `GS1 not knowing the code and Open Food Facts not either is the usual not found`() {
        transport.gs1Answers += gs1Message
        transport.offAnswers += offNotFound

        run()

        assertEquals(ProductLookupResult.NotFound, delivered.single().second)
    }

    @Test
    fun `a failing GS1 and nothing in Open Food Facts is a failure, not a missing product, and is not saved`() {
        transport.gs1Answers += SocketTimeoutException("timed out")
        transport.gs1Answers += SocketTimeoutException("timed out")
        transport.offAnswers += offNotFound

        run()

        assertEquals(ProductLookupResult.ServiceUnavailable, delivered.single().second)
        assertEquals(1, transport.offCalls)
        assertNull(cache.get(digits, false))
    }

    @Test
    fun `an Open Food Facts answer given because GS1 failed answers offline, and GS1 is asked again on the next scan`() {
        transport.gs1Answers += SocketTimeoutException("timed out")
        transport.gs1Answers += SocketTimeoutException("timed out")
        transport.offAnswers += offFound
        run()
        assertEquals(fanta, delivered.single().second)

        run(enabled = false)
        assertEquals(fanta, delivered.single().second)

        transport.gs1Answers += gs1Found
        run()
        assertEquals(colonia, delivered.single().second)
        assertEquals(CachedProduct(colonia, today), cache.get(digits, false))
        assertEquals(1, transport.offCalls)
    }

    @Test
    fun `a licensee and an Open Food Facts failure is the failure`() {
        transport.gs1Answers += gs1Licensee
        transport.offAnswers += HttpResponse(500, "")
        transport.offAnswers += HttpResponse(500, "")

        run()

        assertEquals(ProductLookupResult.ServiceUnavailable, delivered.single().second)
    }

    @Test
    fun `a fresh saved product and the switch off ask nobody`() {
        cache.put(digits, false, colonia, today - 1)
        run()
        assertEquals(colonia, delivered.single().second)

        run(enabled = false)
        assertEquals(colonia, delivered.single().second)
        assertEquals(0, transport.gs1Calls)
        assertEquals(0, transport.offCalls)
    }

    @Test
    fun `without GS1 credentials the flow is Open Food Facts alone`() {
        val plain = ProductLookupClient(transport, Executor { it.run() }, isOnline = { true }, pause = {}, mainThreadPoster = { it.run() })
        transport.offAnswers += offFound

        CachingProductLookup(plain, cache, epochDay = { today }).lookup(digits, false, true) { _, r -> delivered.add(0 to r) }

        assertEquals(fanta, delivered.single().second)
        assertEquals(0, transport.gs1Calls)
    }

    @Test
    fun `a medicine and a personal label never go to GS1`() {
        val labels = PersonalLabelStore(personalLabelsFile(context).also { it.delete() })
        val withLabels = CachingProductLookup(client, cache, epochDay = { today }, labels = labels)
        labels.put("4150123456786", "Pastillas")
        withLabels.lookupFor(ScannedContent.ProductNumber("4150123456786"), false, true) { _, r -> delivered.add(0 to r) }
        assertEquals(ProductLookupResult.PersonalLabel("Pastillas"), delivered.single().second)

        transport.offAnswers += HttpResponse(200, """{"nombre":"ENALAPRIL","labtitular":"Cinfa","receta":true}""")
        lookup.lookupFor(ScannedContent.ProductNumber("08470006773819"), false, true) { _, _ -> }

        assertEquals(0, transport.gs1Calls)
        assertTrue(transport.offCalls == 1)
    }
}
