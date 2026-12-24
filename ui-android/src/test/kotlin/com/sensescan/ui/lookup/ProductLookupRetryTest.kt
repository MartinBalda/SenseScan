package com.sensescan.ui.lookup

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals

/** Plays a queue of outcomes, one per [fetch]; each is an [HttpResponse] or an [IOException] to throw. */
private class ScriptedTransport(vararg outcomes: Any) : HttpTransport {
    private val queue = ArrayDeque(outcomes.toList())
    var calls = 0

    override fun fetch(url: String): HttpResponse {
        calls++
        return when (val next = queue.removeFirst()) {
            is IOException -> throw next
            is HttpResponse -> next
            else -> error("unsupported scripted outcome $next")
        }
    }
}

/**
 * [ProductLookupClient]'s failure split and single retry: a transient failure (an
 * [IOException], HTTP 5xx, 429) is retried once after a pause; a device that is offline,
 * or an answer that retrying cannot change, is not. The pause and the connectivity check
 * are injected, so no test sleeps or touches a network.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProductLookupRetryTest {

    private val found = """{"product":{"product_name":"Jabon","brands":"Dove"},"status":1}"""
    private val foundResult = ProductLookupResult.Found(name = "Jabon", brand = "Dove", quantity = null)
    private val pauses = mutableListOf<Long>()
    private var online = true

    private fun lookup(transport: HttpTransport): ProductLookupResult? {
        val client = ProductLookupClient(
            transport = transport,
            backgroundExecutor = Executor { it.run() },
            mainThreadPoster = { it.run() },
            isOnline = { online },
            pause = { pauses.add(it) },
        )
        var delivered: ProductLookupResult? = null
        client.lookup("7790895000997", preferLocalizedName = false) { _, result -> delivered = result }
        return delivered
    }

    @Test
    fun `an IOException while online is retried once, then reported as the service not answering`() {
        val transport = ScriptedTransport(SocketTimeoutException("a"), SocketTimeoutException("b"))
        assertEquals(ProductLookupResult.ServiceUnavailable, lookup(transport))
        assertEquals(2, transport.calls)
        assertEquals(listOf(1_000L), pauses)
    }

    @Test
    fun `an IOException while offline is reported as no connection and is not retried`() {
        online = false
        val transport = ScriptedTransport(IOException("a"), IOException("b"))
        assertEquals(ProductLookupResult.NoConnection, lookup(transport))
        assertEquals(1, transport.calls)
        assertEquals(emptyList(), pauses)
    }

    @Test
    fun `an IOException that then succeeds delivers the product`() {
        val transport = ScriptedTransport(IOException("a"), HttpResponse(200, found))
        assertEquals(foundResult, lookup(transport))
        assertEquals(2, transport.calls)
    }

    @Test
    fun `an HTTP 503 that then succeeds delivers the product`() {
        val transport = ScriptedTransport(HttpResponse(503, ""), HttpResponse(200, found))
        assertEquals(foundResult, lookup(transport))
        assertEquals(2, transport.calls)
    }

    @Test
    fun `an HTTP 429 that then succeeds delivers the product`() {
        val transport = ScriptedTransport(HttpResponse(429, ""), HttpResponse(200, found))
        assertEquals(foundResult, lookup(transport))
        assertEquals(2, transport.calls)
    }

    @Test
    fun `an HTTP 500 twice is the service not answering, after exactly two attempts`() {
        val transport = ScriptedTransport(HttpResponse(500, ""), HttpResponse(500, ""))
        assertEquals(ProductLookupResult.ServiceUnavailable, lookup(transport))
        assertEquals(2, transport.calls)
    }

    @Test
    fun `an HTTP 404 is not found and is not retried`() {
        val transport = ScriptedTransport(HttpResponse(404, ""))
        assertEquals(ProductLookupResult.NotFound, lookup(transport))
        assertEquals(1, transport.calls)
    }

    @Test
    fun `an HTTP 400 is the service not answering and is not retried`() {
        val transport = ScriptedTransport(HttpResponse(400, ""))
        assertEquals(ProductLookupResult.ServiceUnavailable, lookup(transport))
        assertEquals(1, transport.calls)
    }

    @Test
    fun `a malformed 200 body is the service not answering and is not retried`() {
        val transport = ScriptedTransport(HttpResponse(200, "{not json"))
        assertEquals(ProductLookupResult.ServiceUnavailable, lookup(transport))
        assertEquals(1, transport.calls)
    }

    @Test
    fun `a pause cut short by shutdown stops retrying and still answers the waiting caller`() {
        val transport = ScriptedTransport(IOException("a"), HttpResponse(200, found))
        val client = ProductLookupClient(
            transport = transport,
            backgroundExecutor = Executor { it.run() },
            mainThreadPoster = { it.run() },
            isOnline = { true },
            pause = { throw InterruptedException() },
        )
        var delivered: ProductLookupResult? = null
        client.lookup("7790895000997", preferLocalizedName = false) { _, result -> delivered = result }
        assertEquals(1, transport.calls)
        assertEquals(ProductLookupResult.ServiceUnavailable, delivered)
        Thread.interrupted() // the client re-asserts the interrupt flag; clear it for later tests
    }

    @Test
    fun `a retried lookup still delivers with the token lookup returned, so a late one can be dropped`() {
        val transport = ScriptedTransport(IOException("a"), HttpResponse(200, found))
        val client = ProductLookupClient(
            transport = transport,
            backgroundExecutor = Executor { it.run() },
            mainThreadPoster = { it.run() },
            pause = {},
        )
        var deliveredToken: Int? = null
        val token = client.lookup("7790895000997", preferLocalizedName = false) { t, _ -> deliveredToken = t }
        assertEquals(token, deliveredToken)
    }

    @Test
    fun `the log line names the cause, attempt and status but nothing else`() {
        assertEquals(
            "lookup finished: outcome=service_unavailable durationMs=7700 cause=SocketTimeoutException attempt=2 status=503",
            lookupLogLine("service_unavailable", 7700, cause = "SocketTimeoutException", attempt = 2, status = 503),
        )
        assertEquals(
            "lookup finished: outcome=found durationMs=12 attempt=1",
            lookupLogLine("found", 12, cause = null, attempt = 1, status = null),
        )
    }
}
