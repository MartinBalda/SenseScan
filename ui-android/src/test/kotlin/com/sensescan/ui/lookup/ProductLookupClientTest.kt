package com.sensescan.ui.lookup

import com.sensescan.guidance.result.lookup.isLookupableBarcode
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs a submitted task immediately, on the calling thread -- deterministic for tests. */
private val SYNCHRONOUS_EXECUTOR = Executor { it.run() }

/** Records every URL [fetch] was called with, and returns a queued response or throws a queued error. */
private class FakeHttpTransport(
    private val response: HttpResponse? = null,
    private val error: IOException? = null,
) : HttpTransport {
    val requestedUrls = mutableListOf<String>()

    override fun fetch(url: String): HttpResponse {
        requestedUrls.add(url)
        error?.let { throw it }
        return response ?: HttpResponse(200, "")
    }
}

/** Throws any [Throwable] -- not just [IOException] -- so P4's finding (1) can be
 * reproduced: a transport is not contractually limited to [IOException]. */
private class ThrowingHttpTransport(private val error: Throwable) : HttpTransport {
    override fun fetch(url: String): HttpResponse = throw error
}

/**
 * [ProductLookupClient]: URL building and parsing are already covered by
 * `ProductLookupParsingTest`; this covers the client's own job -- running on the
 * injected executor, delivering the result with the token [lookup] returned, mapping a
 * transport failure to [ProductLookupResult.ServiceUnavailable], and never fetching at all for
 * digits [isLookupableBarcode] refuses. Robolectric because [ProductLookupClient] logs
 * through `android.util.Log`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProductLookupClientTest {

    @Test
    fun `a found response is delivered with the token lookup returned`() {
        val body = """{"product":{"product_name":"coca cola","brands":"Coca-Cola","quantity":"2,25 L"},"status":1}"""
        val transport = FakeHttpTransport(response = HttpResponse(200, body))
        val client = ProductLookupClient(
            transport = transport,
            backgroundExecutor = SYNCHRONOUS_EXECUTOR,
            mainThreadPoster = { it.run() },
        )

        var delivered: Pair<Int, ProductLookupResult>? = null
        val token = client.lookup("7790895000997", preferLocalizedName = false) { t, result -> delivered = t to result }

        assertEquals(token, delivered?.first)
        assertEquals(
            ProductLookupResult.Found(name = "coca cola", brand = "Coca-Cola", quantity = "2,25 L"),
            delivered?.second,
        )
        assertEquals(
            listOf(
                "https://world.openfoodfacts.org/api/v2/product/7790895000997" +
                    "?product_type=all&fields=code,product_name,product_name_es,brands,quantity,product_type,status,status_verbose"
            ),
            transport.requestedUrls,
        )
    }

    @Test
    fun `two calls return two different tokens`() {
        val transport = FakeHttpTransport(response = HttpResponse(200, """{"status":0}"""))
        val client = ProductLookupClient(
            transport = transport,
            backgroundExecutor = SYNCHRONOUS_EXECUTOR,
            mainThreadPoster = { it.run() },
        )

        val firstToken = client.lookup("7790895000997", preferLocalizedName = false) { _, _ -> }
        val secondToken = client.lookup("9999999999993", preferLocalizedName = false) { _, _ -> }

        assertTrue(firstToken != secondToken, "expected two distinct tokens, got $firstToken twice")
    }

    @Test
    fun `an IOException from the transport is delivered as ServiceUnavailable`() {
        val transport = FakeHttpTransport(error = SocketTimeoutException("timed out"))
        val client = ProductLookupClient(
            transport = transport,
            backgroundExecutor = SYNCHRONOUS_EXECUTOR,
            pause = {},
            mainThreadPoster = { it.run() },
        )

        var delivered: ProductLookupResult? = null
        client.lookup("7790895000997", preferLocalizedName = false) { _, result -> delivered = result }

        assertEquals(ProductLookupResult.ServiceUnavailable, delivered)
    }

    @Test
    fun `digits isLookupableBarcode refuses are never fetched, and the callback never fires`() {
        val transport = FakeHttpTransport(response = HttpResponse(200, """{"status":1,"product":{"product_name":"x"}}"""))
        val client = ProductLookupClient(
            transport = transport,
            backgroundExecutor = SYNCHRONOUS_EXECUTOR,
            mainThreadPoster = { it.run() },
        )

        var delivered: ProductLookupResult? = null
        client.lookup("123", preferLocalizedName = false) { _, result -> delivered = result }

        assertTrue(transport.requestedUrls.isEmpty(), "expected no request for an unlookupable length")
        assertNull(delivered, "expected the callback to never fire for a request that was never made")
    }

    @Test
    fun `the fetch itself runs on the injected background executor, not the caller thread directly`() {
        val transport = FakeHttpTransport(response = HttpResponse(200, """{"status":0}"""))
        var executedOnInjectedExecutor = false
        val client = ProductLookupClient(
            transport = transport,
            backgroundExecutor = Executor { task ->
                executedOnInjectedExecutor = true
                task.run()
            },
            mainThreadPoster = { it.run() },
        )

        client.lookup("7790895000997", preferLocalizedName = false) { _, _ -> }

        assertTrue(executedOnInjectedExecutor, "expected the fetch to be submitted to the injected executor")
    }

    // -- P4 review finding (1): only IOException was ever caught -----------------------

    @Test
    fun `a RuntimeException from the transport is delivered as ServiceUnavailable, never escapes execute()`() {
        val transport = ThrowingHttpTransport(RuntimeException("a bug, not a network problem"))
        val client = ProductLookupClient(
            transport = transport,
            backgroundExecutor = SYNCHRONOUS_EXECUTOR,
            mainThreadPoster = { it.run() },
        )

        var delivered: ProductLookupResult? = null
        client.lookup("7790895000997", preferLocalizedName = false) { _, result -> delivered = result }

        assertEquals(ProductLookupResult.ServiceUnavailable, delivered)
    }

    @Test
    fun `a SecurityException (a host stripping INTERNET) from the transport is delivered as ServiceUnavailable`() {
        val transport = ThrowingHttpTransport(SecurityException("no INTERNET permission"))
        val client = ProductLookupClient(
            transport = transport,
            backgroundExecutor = SYNCHRONOUS_EXECUTOR,
            mainThreadPoster = { it.run() },
        )

        var delivered: ProductLookupResult? = null
        client.lookup("7790895000997", preferLocalizedName = false) { _, result -> delivered = result }

        assertEquals(ProductLookupResult.ServiceUnavailable, delivered)
    }

    @Test
    fun `an Error still delivers ServiceUnavailable to the waiting caller before it propagates, never silently swallowed`() {
        val transport = ThrowingHttpTransport(OutOfMemoryError("simulated -- never actually allocated"))
        val client = ProductLookupClient(
            transport = transport,
            backgroundExecutor = SYNCHRONOUS_EXECUTOR,
            mainThreadPoster = { it.run() },
        )

        var delivered: ProductLookupResult? = null
        val thrown = runCatching {
            client.lookup("7790895000997", preferLocalizedName = false) { _, result -> delivered = result }
        }.exceptionOrNull()

        assertEquals(ProductLookupResult.ServiceUnavailable, delivered, "the caller waiting on this lookup must still hear something")
        assertTrue(thrown is OutOfMemoryError, "an Error must never be swallowed as an ordinary failure; got $thrown")
    }

    @Test
    fun `lookup after shutdown never throws on the caller's thread, and the callback never fires`() {
        val transport = FakeHttpTransport(response = HttpResponse(200, """{"status":0}"""))
        val client = ProductLookupClient(
            transport = transport,
            backgroundExecutor = Executors.newSingleThreadExecutor(),
            mainThreadPoster = { it.run() },
        )
        client.shutdown()

        var delivered: ProductLookupResult? = null
        val token = client.lookup("7790895000997", preferLocalizedName = false) { _, result -> delivered = result }

        assertTrue(token > 0, "lookup() should still return a token for the caller's bookkeeping")
        assertNull(delivered, "the callback must never fire for a lookup rejected after shutdown")
    }
}
