package com.sensescan.ui.lookup

import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [ProductLookupClient.lookupMedicine]: the second endpoint, with the same threading, token and retry rules. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MedicineLookupClientTest {

    private class Script(vararg outcomes: Any) : HttpTransport {
        private val queue = ArrayDeque(outcomes.toList())
        val urls = mutableListOf<String>()

        override fun fetch(url: String): HttpResponse {
            urls.add(url)
            return when (val next = queue.removeFirst()) {
                is IOException -> throw next
                is HttpResponse -> next
                else -> error("unsupported $next")
            }
        }
    }

    private val body = """{"nombre":"ENALAPRIL CINFA 10 mg COMPRIMIDOS","presentaciones":[{"cn":"677381"}]}"""
    private val pauses = mutableListOf<Long>()
    private var online = true

    private fun client(transport: HttpTransport) = ProductLookupClient(
        transport = transport,
        backgroundExecutor = Executor { it.run() },
        mainThreadPoster = { it.run() },
        isOnline = { online },
        pause = { pauses.add(it) },
    )

    private fun lookup(transport: HttpTransport, cn: String = "677381"): Pair<Int, ProductLookupResult?> {
        var delivered: ProductLookupResult? = null
        val token = client(transport).lookupMedicine(cn) { _, result -> delivered = result }
        return token to delivered
    }

    @Test
    fun `a found medicine is requested from CIMA and delivered with the returned token`() {
        val transport = Script(HttpResponse(200, body))
        var delivered: Pair<Int, ProductLookupResult>? = null
        val token = client(transport).lookupMedicine("677381") { t, r -> delivered = t to r }

        assertEquals(listOf("https://cima.aemps.es/cima/rest/medicamento?cn=677381"), transport.urls)
        assertEquals(token, delivered?.first)
        assertEquals("Enalapril Cinfa 10 mg comprimidos", (delivered?.second as ProductLookupResult.MedicineFound).name)
    }

    @Test
    fun `HTTP 204 is delivered as not found and not retried`() {
        val transport = Script(HttpResponse(204, ""))
        assertEquals(ProductLookupResult.MedicineNotFound, lookup(transport).second)
        assertEquals(1, transport.urls.size)
    }

    @Test
    fun `an invalid code is never fetched and delivers nothing, but still returns a token`() {
        val transport = Script()
        val (token, delivered) = lookup(transport, cn = "12")
        assertTrue(token > 0)
        assertNull(delivered)
        assertEquals(emptyList(), transport.urls)
    }

    @Test
    fun `tokens come from the same counter as product lookups`() {
        val client = client(Script(HttpResponse(204, ""), HttpResponse(200, """{"status":0}""")))
        val first = client.lookupMedicine("677381") { _, _ -> }
        val second = client.lookup("7790895000997", false) { _, _ -> }
        assertNotEquals(first, second)
    }

    @Test
    fun `an IOException while online is retried once, then reported as the service not answering`() {
        val transport = Script(SocketTimeoutException("a"), SocketTimeoutException("b"))
        assertEquals(ProductLookupResult.ServiceUnavailable, lookup(transport).second)
        assertEquals(2, transport.urls.size)
        assertEquals(listOf(1_000L), pauses)
    }

    @Test
    fun `a transient failure then an answer delivers the answer`() {
        val transport = Script(HttpResponse(503, ""), HttpResponse(200, body))
        assertTrue(lookup(transport).second is ProductLookupResult.MedicineFound)
    }

    @Test
    fun `a 4xx from CIMA is not retried, a 5xx and a 429 are`() {
        listOf(400, 403, 404).forEach { status ->
            pauses.clear()
            val transport = Script(HttpResponse(status, ""), HttpResponse(200, body))
            assertEquals(ProductLookupResult.ServiceUnavailable, lookup(transport).second, "status $status")
            assertEquals(1, transport.urls.size, "status $status is asked once")
            assertEquals(emptyList(), pauses, "status $status does not wait for a retry")
        }
        listOf(503, 429).forEach { status ->
            pauses.clear()
            val transport = Script(HttpResponse(status, ""), HttpResponse(200, body))
            assertTrue(lookup(transport).second is ProductLookupResult.MedicineFound, "status $status")
            assertEquals(2, transport.urls.size, "status $status is asked again")
            assertEquals(listOf(1_000L), pauses)
        }
    }

    @Test
    fun `while offline a failure is no connection and is not retried`() {
        online = false
        val transport = Script(IOException("a"), IOException("b"))
        assertEquals(ProductLookupResult.NoConnection, lookup(transport).second)
        assertEquals(1, transport.urls.size)
    }
}
