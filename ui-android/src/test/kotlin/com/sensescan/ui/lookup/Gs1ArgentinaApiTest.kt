package com.sensescan.ui.lookup

import java.io.IOException
import java.net.SocketTimeoutException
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

/** One POST a [Gs1FakeTransport] saw. */
private class Post(val url: String, val headers: Map<String, String>, val body: String)

/** Answers each POST from a queue, in order, and records it; a queued [IOException] is thrown instead. */
private class Gs1FakeTransport : HttpTransport {
    val posts = mutableListOf<Post>()
    val answers = ArrayDeque<Any>()

    override fun fetch(url: String): HttpResponse = error("GS1 never uses GET")

    override fun post(url: String, headers: Map<String, String>, body: String): HttpResponse {
        posts.add(Post(url, headers, body))
        val next = answers.removeFirst()
        if (next is IOException) throw next
        return next as HttpResponse
    }
}

private const val BASE = "https://wst.gs1.org.ar"
private const val TOKEN_BODY = """{"access_token":"tok-1","token_type":"bearer","expires_in":86399}"""
private const val FOUND_BODY = """{"Descripcion":"COLONIA","Marca":"CARICIA","SOURCE":"GS1 Argentina"}"""

/** [Gs1ArgentinaApi] (token, 401 retry, throttle) and [ProductLookupClient.lookupGs1], with fake transport, clock and pause. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Gs1ArgentinaApiTest {

    private val transport = Gs1FakeTransport()
    private var now = 1_000_000L
    private val pauses = mutableListOf<Long>()
    private val credentials = Gs1Credentials(BASE, "the-user", "p&ss word")
    private val api = Gs1ArgentinaApi(transport, credentials, nowMillis = { now }, pause = {
        pauses.add(it)
        now += it
    })

    private fun token(access: String = "tok-1", expiresIn: Long = 86399) =
        HttpResponse(200, """{"access_token":"$access","token_type":"bearer","expires_in":$expiresIn}""")

    @Test
    fun `the first lookup asks for a token, then looks the code up with it`() {
        transport.answers += token()
        transport.answers += HttpResponse(200, FOUND_BODY)

        val response = api.lookup("7790010007344")

        assertEquals(HttpResponse(200, FOUND_BODY), response)
        assertEquals(2, transport.posts.size)
        val tokenPost = transport.posts[0]
        assertEquals("$BASE/token", tokenPost.url)
        assertEquals("application/x-www-form-urlencoded", tokenPost.headers["Content-Type"])
        assertEquals("username=the-user&password=p%26ss+word&grant_type=password", tokenPost.body)
        val lookupPost = transport.posts[1]
        assertEquals("$BASE/v2/api/Producto/ConsultaGTIN?GTIN=7790010007344", lookupPost.url)
        assertEquals("Bearer tok-1", lookupPost.headers["Authorization"])
        assertEquals("", lookupPost.body)
    }

    @Test
    fun `the token is kept for the next lookups`() {
        transport.answers += token()
        transport.answers += HttpResponse(200, FOUND_BODY)
        transport.answers += HttpResponse(200, FOUND_BODY)

        api.lookup("7790010007344")
        api.lookup("7790010007351")

        assertEquals(listOf("$BASE/token"), transport.posts.map { it.url }.filter { it.endsWith("/token") })
        assertEquals(3, transport.posts.size)
    }

    @Test
    fun `a token close to its end is replaced before the lookup`() {
        transport.answers += token("old", expiresIn = 3600)
        transport.answers += HttpResponse(200, FOUND_BODY)
        transport.answers += token("new", expiresIn = 3600)
        transport.answers += HttpResponse(200, FOUND_BODY)

        api.lookup("7790010007344")
        now += 3_560_000 // less than a minute left of the hour
        api.lookup("7790010007351")

        assertEquals("Bearer old", transport.posts[1].headers["Authorization"])
        assertEquals("Bearer new", transport.posts[3].headers["Authorization"])
    }

    @Test
    fun `a 401 gets one new token and one retry`() {
        transport.answers += token("old")
        transport.answers += HttpResponse(401, """{"Message":"Authorization has been denied"}""")
        transport.answers += token("new")
        transport.answers += HttpResponse(200, FOUND_BODY)

        val response = api.lookup("7790010007344")

        assertEquals(HttpResponse(200, FOUND_BODY), response)
        assertEquals(4, transport.posts.size)
        assertEquals("Bearer new", transport.posts[3].headers["Authorization"])
    }

    @Test
    fun `a second 401 is returned, not retried again`() {
        transport.answers += token("old")
        transport.answers += HttpResponse(401, "")
        transport.answers += token("new")
        transport.answers += HttpResponse(401, "")

        assertEquals(401, api.lookup("7790010007344").statusCode)
        assertEquals(4, transport.posts.size)
    }

    @Test
    fun `a token the server refuses is the answer of the lookup, and nothing is looked up`() {
        transport.answers += HttpResponse(400, """{"error":"invalid_grant"}""")

        assertEquals(400, api.lookup("7790010007344").statusCode)
        assertEquals(1, transport.posts.size)
    }

    @Test
    fun `a token answer without a token is a bad gateway`() {
        transport.answers += HttpResponse(200, """{"expires_in":86399}""")
        assertEquals(502, api.lookup("7790010007344").statusCode)

        transport.answers += HttpResponse(200, "not json")
        assertEquals(502, api.lookup("7790010007344").statusCode)
    }

    @Test
    fun `a failed token is asked for again on the next lookup`() {
        transport.answers += HttpResponse(500, "")
        api.lookup("7790010007344")
        transport.answers += token()
        transport.answers += HttpResponse(200, FOUND_BODY)

        assertEquals(200, api.lookup("7790010007344").statusCode)
    }

    @Test
    fun `at least 300 ms pass between two requests, none before the first`() {
        transport.answers += token()
        transport.answers += HttpResponse(200, FOUND_BODY)
        transport.answers += HttpResponse(200, FOUND_BODY)

        api.lookup("7790010007344")
        assertEquals(listOf(300L), pauses) // token, then the lookup
        api.lookup("7790010007351")
        assertEquals(listOf(300L, 300L), pauses)
    }

    @Test
    fun `no wait is added when enough time has passed anyway`() {
        transport.answers += token()
        transport.answers += HttpResponse(200, FOUND_BODY)
        transport.answers += HttpResponse(200, FOUND_BODY)

        api.lookup("7790010007344")
        now += 5_000
        api.lookup("7790010007351")

        assertEquals(listOf(300L), pauses)
    }

    @Test
    fun `credentials never show in their text form`() {
        val text = credentials.toString()
        assertFalse(text.contains("the-user"))
        assertFalse(text.contains("p&ss word"))
        assertFalse(text.contains("gs1.org.ar"))
    }

    @Test
    fun `blank credentials mean no GS1 source`() {
        assertNull(Gs1ArgentinaApi.create(transport, Gs1Credentials("", "", "")))
        assertNull(Gs1ArgentinaApi.create(transport, Gs1Credentials(BASE, "user", "")))
        assertNull(Gs1ArgentinaApi.create(transport, Gs1Credentials(BASE, "", "secret")))
        assertNotNull(Gs1ArgentinaApi.create(transport, credentials))
    }

    @Test
    fun `the GS1 hosts are allowed for GS1 requests only, over https`() {
        listOf("https://wst.gs1.org.ar/token", "https://ws01.gs1.org.ar/v2/api/Producto/ConsultaGTIN?GTIN=1")
            .forEach { assertTrue(HttpUrlConnectionTransport.isGs1Host(URL(it)), it) }
        listOf("http://wst.gs1.org.ar/token", "https://gs1.org.ar/token", "https://wst.gs1.org.ar.example.com/token")
            .forEach { assertFalse(HttpUrlConnectionTransport.isGs1Host(URL(it)), it) }

        val gs1 = URL("https://ws01.gs1.org.ar/token")
        assertTrue(HttpUrlConnectionTransport.isAllowedFor(gs1, URL("https://wst.gs1.org.ar/x")))
        assertFalse(HttpUrlConnectionTransport.isAllowedFor(gs1, URL("https://world.openfoodfacts.org/x")))
        assertFalse(HttpUrlConnectionTransport.isAllowedFor(URL("https://world.openfoodfacts.org/x"), gs1))
        assertFalse(HttpUrlConnectionTransport.isAllowedFor(URL("https://cima.aemps.es/x"), gs1))
    }

    // -- ProductLookupClient.lookupGs1 ------------------------------------------------

    private fun client(gs1: Gs1ArgentinaApi? = api) = ProductLookupClient(
        transport = transport,
        backgroundExecutor = Executor { it.run() },
        isOnline = { true },
        pause = {},
        gs1 = gs1,
        mainThreadPoster = { it.run() },
    )

    @Test
    fun `lookupGs1 delivers the parsed answer with the token it returned`() {
        transport.answers += token()
        transport.answers += HttpResponse(200, FOUND_BODY)
        var delivered: Pair<Int, ProductLookupResult>? = null

        val token = client().lookupGs1("7790010007344") { t, r -> delivered = t to r }

        assertEquals(token, delivered?.first)
        assertEquals(
            ProductLookupResult.Found("Colonia caricia", "Caricia", null, ProductType.GS1_AR),
            delivered?.second,
        )
    }

    @Test
    fun `a transient failure is retried once, then reported as service unavailable`() {
        transport.answers += SocketTimeoutException("timed out")
        transport.answers += SocketTimeoutException("timed out")
        var delivered: ProductLookupResult? = null

        client().lookupGs1("7790010007344") { _, r -> delivered = r }

        assertEquals(ProductLookupResult.ServiceUnavailable, delivered)
        assertEquals(2, transport.posts.size)
    }

    @Test
    fun `GS1 itself answering 503 is still asked once more`() {
        transport.answers += token()
        transport.answers += HttpResponse(503, "")
        transport.answers += HttpResponse(200, FOUND_BODY)
        var delivered: ProductLookupResult? = null

        client().lookupGs1("7790010007344") { _, r -> delivered = r }

        assertEquals(ProductLookupResult.Found("Colonia caricia", "Caricia", null, ProductType.GS1_AR), delivered)
        assertEquals(3, transport.posts.size)
    }

    @Test
    fun `a message answer is delivered as not found`() {
        transport.answers += token()
        transport.answers += HttpResponse(200, """{"${'$'}id":"1","Message":"El GTIN14 no existe."}""")
        var delivered: ProductLookupResult? = null

        client().lookupGs1("7790010007344") { _, r -> delivered = r }

        assertEquals(ProductLookupResult.NotFound, delivered)
    }

    @Test
    fun `digits that are not a barcode and a client without GS1 send nothing`() {
        var delivered = false
        client().lookupGs1("12ab") { _, _ -> delivered = true }
        client(gs1 = null).lookupGs1("7790010007344") { _, _ -> delivered = true }

        assertTrue(transport.posts.isEmpty())
        assertFalse(delivered)
        assertFalse(client(gs1 = null).gs1Enabled)
        assertTrue(client().gs1Enabled)
    }
}
