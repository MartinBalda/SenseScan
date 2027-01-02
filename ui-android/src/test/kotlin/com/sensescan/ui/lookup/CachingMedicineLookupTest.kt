package com.sensescan.ui.lookup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import java.io.IOException
import java.net.URL
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Spanish medicines through [CachingProductLookup.lookupFor]: which codes go to CIMA, the
 * cache under its own `cn:` key space, and the allow-list of the second endpoint.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CachingMedicineLookupTest {

    private class FakeTransport(var response: HttpResponse? = null, var error: IOException? = null) : HttpTransport {
        val urls = mutableListOf<String>()

        override fun fetch(url: String): HttpResponse {
            urls.add(url)
            error?.let { throw it }
            return response!!
        }
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val cache = ProductCache(productCacheFile(context).also { it.deleteRecursively() })
    private val transport = FakeTransport()
    private val posted = mutableListOf<Runnable>()
    private var today = 20_000L
    private val client = ProductLookupClient(transport, Executor { it.run() }, isOnline = { true }, pause = {}) { posted.add(it) }
    private val lookup = CachingProductLookup(client, cache, epochDay = { today })

    private val enalaprilNtin = ScannedContent.ProductNumber("08470006773819")
    private val body = """{"nombre":"ENALAPRIL CINFA 10 mg COMPRIMIDOS","labtitular":"Laboratorios Cinfa S.A.","receta":true}"""
    private val enalapril = ProductLookupResult.MedicineFound(
        "Enalapril Cinfa 10 mg comprimidos",
        "Laboratorios Cinfa S.A.",
        true,
        null,
        null,
    )

    private var delivered: ProductLookupResult? = null
    private var nothingToShow = 0

    private fun run(content: ScannedContent, enabled: Boolean = true): Int? {
        delivered = null
        val token = lookup.lookupFor(content, false, enabled, onNothingToShow = { nothingToShow++ }) { _, r -> delivered = r }
        posted.forEach { it.run() }
        posted.clear()
        return token
    }

    @Test
    fun `a Spanish medicine is looked up in CIMA, answered and saved under the cn key`() {
        transport.response = HttpResponse(200, body)

        assertNotNull(run(enalaprilNtin))

        assertEquals(listOf("https://cima.aemps.es/cima/rest/medicamento?cn=677381"), transport.urls)
        assertEquals(enalapril, delivered)
        assertEquals(CachedProduct(enalapril, today), cache.get("cn:677381", false))
        assertNull(cache.get("677381", false))
    }

    @Test
    fun `a GS1 pack with AI 712 is looked up by the CN without the check digit`() {
        transport.response = HttpResponse(200, body)
        val kern = ScannedContent.Gs1Product(gtin = "08436531242879", serial = "S1", nationalMedicineCode = "6981375", nationalMedicineAi = "712")

        run(kern)

        assertEquals(listOf("https://cima.aemps.es/cima/rest/medicamento?cn=698137"), transport.urls)
    }

    @Test
    fun `a fresh saved medicine answers with no request`() {
        cache.put("cn:677381", false, enalapril, today - 3)

        run(enalaprilNtin)

        assertTrue(transport.urls.isEmpty())
        assertEquals(enalapril, delivered)
    }

    @Test
    fun `not found and failures are delivered but never saved`() {
        transport.response = HttpResponse(204, "")
        run(enalaprilNtin)
        assertEquals(ProductLookupResult.MedicineNotFound, delivered)
        assertNull(cache.get("cn:677381", false))

        transport.response = null
        transport.error = IOException("down")
        run(enalaprilNtin)
        assertEquals(ProductLookupResult.ServiceUnavailable, delivered)
        assertNull(cache.get("cn:677381", false))
    }

    @Test
    fun `a failure with an old saved medicine answers with the saved one`() {
        cache.put("cn:677381", false, enalapril, today - 90)
        transport.error = IOException("down")

        run(enalaprilNtin)

        assertEquals(enalapril, delivered)
    }

    @Test
    fun `with the switch off nothing is requested, a saved medicine still answers, otherwise the off hint shows`() {
        run(enalaprilNtin, enabled = false)
        assertTrue(transport.urls.isEmpty())
        assertNull(delivered)
        assertEquals(1, nothingToShow)

        cache.put("cn:677381", false, enalapril, today - 90)
        run(enalaprilNtin, enabled = false)
        assertEquals(enalapril, delivered)
        assertEquals(1, nothingToShow)
        assertTrue(transport.urls.isEmpty())
    }

    @Test
    fun `non-Spanish medicines are never asked anywhere, but say why when the lookup is on`() {
        val german = ScannedContent.Gs1Product(gtin = "04150123456785", serial = "S1", nationalMedicineCode = "1234567", nationalMedicineAi = "710")
        val pzn = ScannedContent.ProductNumber("4150123456786")

        for (content in listOf(german, pzn)) {
            assertNotNull(run(content))
            assertEquals(ProductLookupResult.MedicineNotSearchable, delivered)
        }
        assertTrue(transport.urls.isEmpty())
        assertEquals(0, nothingToShow)
        assertNull(cache.get("4150123456786", false))
    }

    @Test
    fun `a code that is a medicine only by its serial says the product cannot be looked up, never asked or cached`() {
        val serialOnly = ScannedContent.Gs1Product(gtin = "07790895000997", serial = "S1")

        assertNotNull(run(serialOnly))

        assertEquals(ProductLookupResult.ProductNotSearchable, delivered)
        assertTrue(transport.urls.isEmpty())
        assertEquals(0, nothingToShow)
        assertNull(cache.get("7790895000997", false))
        assertNull(run(serialOnly, enabled = false))
    }

    @Test
    fun `with the lookup off a non-Spanish medicine gives nothing, and text is never a medicine`() {
        val pzn = ScannedContent.ProductNumber("4150123456786")
        assertNull(run(pzn, enabled = false))
        assertNull(delivered)
        assertNull(run(ScannedContent.PlainText("hola")))
        assertNull(run(ScannedContent.PlainText("hola"), enabled = false))
        assertNull(delivered)
        assertTrue(transport.urls.isEmpty())
        assertEquals(0, nothingToShow)
    }

    @Test
    fun `a saved name still wins over the medicine line`() {
        val labels = PersonalLabelStore(personalLabelsFile(context).also { it.delete() })
        val withLabels = CachingProductLookup(client, cache, epochDay = { today }, labels = labels)
        labels.put("4150123456786", "Pastillas")
        var got: ProductLookupResult? = null
        withLabels.lookupFor(ScannedContent.ProductNumber("4150123456786"), false, true) { _, r -> got = r }
        posted.forEach { it.run() }
        assertEquals(ProductLookupResult.PersonalLabel("Pastillas"), got)
    }

    @Test
    fun `an ordinary product still goes to Open Food Facts through lookupFor`() {
        transport.response = HttpResponse(200, """{"product":{"product_name":"Fanta"},"status":1}""")

        run(ScannedContent.ProductNumber("7790895000997"))

        assertTrue(transport.urls.single().startsWith("https://world.openfoodfacts.org/"))
    }

    @Test
    fun `a medicine never reaches Open Food Facts`() {
        transport.response = HttpResponse(204, "")

        run(enalaprilNtin)

        assertFalse(transport.urls.any { it.contains("openfoodfacts") })
    }

    // -- the cache keeps medicines ------------------------------------------------------

    @Test
    fun `a medicine with and without leaflet round trips through the file`() {
        val withLeaflet = enalapril.copy(leafletUrl = "https://cima.aemps.es/x.html", leafletDateMillis = 1752877813000)
        val bare = ProductLookupResult.MedicineFound("Dolor 5 mg", null, null, null, null)
        cache.put("cn:1", false, withLeaflet, 5)
        cache.put("cn:2", false, bare, 6)

        val reread = ProductCache(productCacheFile(context))
        assertEquals(withLeaflet, reread.get("cn:1", false)?.product)
        assertEquals(bare, reread.get("cn:2", false)?.product)
    }

    // -- the second endpoint's allow-list -------------------------------------------------

    @Test
    fun `the CIMA endpoint accepts only cima dot aemps dot es over https`() {
        assertTrue(HttpUrlConnectionTransport.isCimaHost(URL("https://cima.aemps.es/cima/rest/medicamento?cn=677381")))
        listOf(
            "http://cima.aemps.es/x",
            "https://aemps.es/x",
            "https://cima.aemps.es.evil.example/x",
            "https://world.openfoodfacts.org/x",
        ).forEach { assertFalse(HttpUrlConnectionTransport.isCimaHost(URL(it)), it) }
    }

    @Test
    fun `each endpoint allows only its own hosts, even after a redirect`() {
        val cima = URL("https://cima.aemps.es/cima/rest/medicamento?cn=677381")
        val off = URL("https://world.openfoodfacts.org/api/v2/product/1")
        assertTrue(HttpUrlConnectionTransport.isAllowedFor(cima, cima))
        assertFalse(HttpUrlConnectionTransport.isAllowedFor(cima, off))
        assertTrue(HttpUrlConnectionTransport.isAllowedFor(off, URL("https://world.openbeautyfacts.org/x")))
        assertFalse(HttpUrlConnectionTransport.isAllowedFor(off, cima))
        assertFalse(HttpUrlConnectionTransport.isAllowedFor(URL("https://example.com/x"), URL("https://example.com/x")))
    }
}
