package com.sensescan.ui.lookup

/** One HTTP response: the status code and the body read as text (UTF-8). */
data class HttpResponse(val statusCode: Int, val body: String)

/**
 * A small HTTP transport (GET, POST for GS1 Argentina, GET with headers for the GS1 proxy), injectable so
 * [ProductLookupClient] never needs a real network in a JVM test -- see
 * `ProductLookupClientTest`'s `FakeHttpTransport`.
 *
 * Implementations throw [java.io.IOException] (or a subtype, such as
 * [java.net.SocketTimeoutException]) for a connection failure or timeout;
 * [ProductLookupClient] retries it once and then maps it to
 * [ProductLookupResult.NoConnection] or [ProductLookupResult.ServiceUnavailable]. Anything the
 * server actually answered with -- including a 4xx or 5xx -- is returned as an ordinary
 * [HttpResponse], never thrown, so [parseProductLookupResponse] is the one place that
 * decides what a given status/body pair means.
 */
fun interface HttpTransport {
    fun fetch(url: String): HttpResponse

    /**
     * POSTs [body] (sent as UTF-8; empty means no body) with the given request [headers], under the
     * same rules as [fetch]. Only the GS1 Argentina source uses it; a transport that never does
     * need not override it.
     */
    fun post(url: String, headers: Map<String, String>, body: String): HttpResponse =
        throw UnsupportedOperationException("This transport does not send POST requests")

    /**
     * GETs [url] with the given request [headers] and follows no redirect, under the same rules as
     * [fetch]. Only the GS1 proxy uses it; a transport that never does need not override it.
     */
    fun get(url: String, headers: Map<String, String>): HttpResponse =
        throw UnsupportedOperationException("This transport does not send GET requests with headers")
}
