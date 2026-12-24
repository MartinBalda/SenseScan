package com.sensescan.ui.lookup

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** One GET a [ProxyFakeTransport] saw. */
private class Get(val url: String, val headers: Map<String, String>)

/** Answers each GET with headers from a queue, in order, and records it; a queued [IOException] is thrown instead. */
private class ProxyFakeTransport : HttpTransport {
    val gets = mutableListOf<Get>()
    val answers = ArrayDeque<Any>()

    override fun fetch(url: String): HttpResponse = error("the proxy is asked with get(url, headers)")

    override fun post(url: String, headers: Map<String, String>, body: String): HttpResponse =
        error("the proxy is never sent a POST")

    override fun get(url: String, headers: Map<String, String>): HttpResponse {
        gets.add(Get(url, headers))
        val next = answers.removeFirst()
        if (next is IOException) throw next
        return next as HttpResponse
    }
}

private const val PROXY = "https://proxy.example.org"
private const val FOUND = """{"Descripcion":"COLONIA","Marca":"CARICIA","SOURCE":"GS1 Argentina"}"""

/** [Gs1ProxyApi], [Gs1ProxySettings] and the choice of GS1 source ([gs1Source]), with a fake transport. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Gs1ProxyApiTest {

    private val transport = ProxyFakeTransport()

    @Test
    fun `a lookup asks the proxy for the number, with the app key, and returns its answer unchanged`() {
        transport.answers += HttpResponse(200, FOUND)

        val response = Gs1ProxyApi(transport, Gs1ProxySettings("$PROXY/", "app-key")).lookup("7790010007344")

        assertEquals(HttpResponse(200, FOUND), response)
        val get = transport.gets.single()
        assertEquals("$PROXY/v1/gtin/7790010007344", get.url)
        assertEquals(mapOf("X-SenseScan-Key" to "app-key", "Accept" to "application/json"), get.headers)
    }

    @Test
    fun `without an app key no key header is sent`() {
        transport.answers += HttpResponse(200, FOUND)

        Gs1ProxyApi(transport, Gs1ProxySettings(PROXY, "")).lookup("7790010007344")

        assertEquals(mapOf("Accept" to "application/json"), transport.gets.single().headers)
    }

    @Test
    fun `a proxy that is out of reach throws, so the client retries it like any source`() {
        transport.answers += SocketTimeoutException("timed out")
        transport.answers += SocketTimeoutException("timed out")
        var delivered: ProductLookupResult? = null

        client(Gs1ProxyApi(transport, Gs1ProxySettings(PROXY, ""))).lookupGs1("7790010007344") { _, r -> delivered = r }

        assertEquals(ProductLookupResult.ServiceUnavailable, delivered)
        assertEquals(2, transport.gets.size)
    }

    @Test
    fun `lookupGs1 through the proxy delivers GS1's answer read by the core`() {
        transport.answers += HttpResponse(200, FOUND)
        var delivered: ProductLookupResult? = null

        client(Gs1ProxyApi(transport, Gs1ProxySettings(PROXY, ""))).lookupGs1("7790010007344") { _, r -> delivered = r }

        assertEquals(ProductLookupResult.Found("Colonia caricia", "Caricia", null, ProductType.GS1_AR), delivered)
    }

    @Test
    fun `the proxy's own answers, which carry no body, are service unavailable`() {
        for (status in listOf(400, 401, 429, 502, 503)) {
            transport.answers.clear()
            transport.answers += HttpResponse(status, "")
            var delivered: ProductLookupResult? = null

            client(Gs1ProxyApi(transport, Gs1ProxySettings(PROXY, ""))).lookupGs1("7790010007344") { _, r -> delivered = r }

            assertEquals(ProductLookupResult.ServiceUnavailable, delivered, "status $status")
        }
    }

    @Test
    fun `a proxy that is overloaded (503), over the limit (429) or could not reach GS1 (502) is not asked again`() {
        for (status in listOf(503, 429, 502)) {
            transport.answers.clear()
            transport.gets.clear()
            transport.answers += HttpResponse(status, "")
            var delivered: ProductLookupResult? = null

            client(Gs1ProxyApi(transport, Gs1ProxySettings(PROXY, ""))).lookupGs1("7790010007344") { _, r -> delivered = r }

            assertEquals(ProductLookupResult.ServiceUnavailable, delivered, "status $status")
            assertEquals(1, transport.gets.size, "status $status")
        }
    }

    @Test
    fun `another server error of the proxy's host (500) is asked once more`() {
        transport.answers += HttpResponse(500, "")
        transport.answers += HttpResponse(200, FOUND)
        var delivered: ProductLookupResult? = null

        client(Gs1ProxyApi(transport, Gs1ProxySettings(PROXY, ""))).lookupGs1("7790010007344") { _, r -> delivered = r }

        assertEquals(ProductLookupResult.Found("Colonia caricia", "Caricia", null, ProductType.GS1_AR), delivered)
        assertEquals(2, transport.gets.size)
    }

    @Test
    fun `only an https address with a host configures the proxy`() {
        assertTrue(Gs1ProxySettings(PROXY, "").isConfigured)
        assertEquals("proxy.example.org", Gs1ProxySettings(PROXY, "").host)
        for (url in listOf("", "  ", "http://proxy.example.org", "proxy.example.org", "https://", "not a url")) {
            assertFalse(Gs1ProxySettings(url, "key").isConfigured, url)
            assertNull(Gs1ProxySettings(url, "key").host, url)
        }
    }

    @Test
    fun `the proxy settings never show in their text form`() {
        val text = Gs1ProxySettings(PROXY, "app-key").toString()
        assertFalse(text.contains("app-key"))
        assertFalse(text.contains("proxy.example.org"))
    }

    @Test
    fun `a configured proxy wins over the GS1 login, the login alone asks GS1, and neither is no source`() {
        val login = Gs1Credentials("https://wst.gs1.org.ar", "user", "secret")
        val none = Gs1Credentials("", "", "")

        assertIs<Gs1ProxyApi>(gs1Source(transport, login, Gs1ProxySettings(PROXY, "")))
        assertIs<Gs1ProxyApi>(gs1Source(transport, none, Gs1ProxySettings(PROXY, "")))
        assertIs<Gs1ArgentinaApi>(gs1Source(transport, login, Gs1ProxySettings("", "")))
        assertNull(gs1Source(transport, none, Gs1ProxySettings("", "")))
    }

    @Test
    fun `the proxy host is allowed only when it is the configured one, over https, and only for itself`() {
        val proxy = URL("$PROXY/v1/gtin/7790010007344")

        assertTrue(HttpUrlConnectionTransport.isAllowedFor(proxy, proxy, proxyHost = "proxy.example.org"))
        assertFalse(HttpUrlConnectionTransport.isAllowedFor(proxy, proxy))
        assertFalse(HttpUrlConnectionTransport.isAllowedFor(proxy, URL("https://wst.gs1.org.ar/x"), proxyHost = "proxy.example.org"))
        assertFalse(HttpUrlConnectionTransport.isAllowedFor(URL("http://proxy.example.org/x"), URL("http://proxy.example.org/x"), proxyHost = "proxy.example.org"))
        assertFalse(HttpUrlConnectionTransport.isAllowedFor(URL("https://world.openfoodfacts.org/x"), proxy, proxyHost = "proxy.example.org"))
        assertTrue(HttpUrlConnectionTransport.isAllowedFor(URL("https://wst.gs1.org.ar/x"), URL("https://ws01.gs1.org.ar/x"), proxyHost = "proxy.example.org"))
    }

    private fun client(gs1: Gs1Source) = ProductLookupClient(
        transport = transport,
        backgroundExecutor = Executor { it.run() },
        isOnline = { true },
        pause = {},
        gs1 = gs1,
        mainThreadPoster = { it.run() },
    )
}
