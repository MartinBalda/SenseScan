package com.sensescan.ui.lookup

import com.sensescan.guidance.result.lookup.PRODUCT_LOOKUP_TIMEOUT_MILLIS
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * The default [HttpTransport]: a plain [HttpURLConnection] (per this feature's "no new
 * dependency" scope note), HTTPS only, short timeouts, and the User-Agent Open Food
 * Facts' own API guidance asks for.
 *
 * Each endpoint has its own host allow-list ([isAllowedFor]): an Open Food Facts request may
 * only be answered by that family of hosts, a CIMA (AEMPS) request only by `cima.aemps.es`, a GS1
 * Argentina request only by its two API hosts, and any other address is refused before it is
 * opened. The final address after a redirect is held to the same list as the first. A POST (the
 * GS1 token and lookup, which carry credentials) never follows a redirect at all: a 3xx is
 * answered as a bad gateway, so the credentials cannot travel on to another address.
 *
 * Not covered by a JVM unit test of its own -- [ProductLookupClientTest] and
 * `ProductLookupParsingTest` already cover everything this class does not own itself
 * (the URL, the parsing, the token/threading), and a real [HttpURLConnection] against a
 * real socket is exactly what `HttpTransport`'s fake exists to let those tests avoid.
 * Exercised for real by a device check.
 */
internal class HttpUrlConnectionTransport(
    private val userAgent: String,
    /** The GS1 proxy's host, from [Gs1ProxySettings.host]; null allows no proxy. */
    private val gs1ProxyHost: String? = null,
) : HttpTransport {

    override fun fetch(url: String): HttpResponse = send("GET", url, emptyMap(), body = null, followRedirects = true)

    override fun post(url: String, headers: Map<String, String>, body: String): HttpResponse =
        send("POST", url, headers, body, followRedirects = false)

    override fun get(url: String, headers: Map<String, String>): HttpResponse =
        send("GET", url, headers, body = null, followRedirects = false)

    private fun send(method: String, url: String, headers: Map<String, String>, body: String?, followRedirects: Boolean): HttpResponse {
        val requested = URL(url)
        check(isAllowedFor(requested, requested, gs1ProxyHost)) { "Lookups are HTTPS to a known database only" }
        val connection = requested.openConnection()
        check(connection is HttpsURLConnection) { "Lookups are HTTPS only" }
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        connection.requestMethod = method
        connection.instanceFollowRedirects = followRedirects
        connection.setRequestProperty("User-Agent", userAgent)
        headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
        try {
            if (body != null) {
                connection.doOutput = true
                val bytes = body.toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            // A redirect (product_type=all) may only land on a host of the same endpoint, over HTTPS.
            if (!isAllowedFor(requested, connection.url, gs1ProxyHost)) return HttpResponse(HTTP_BAD_GATEWAY, "")
            if (!followRedirects && status in HTTP_REDIRECT_RANGE) return HttpResponse(HTTP_BAD_GATEWAY, "")
            val stream = if (status in HTTP_OK_RANGE) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { reader -> reader.readText() }.orEmpty()
            return HttpResponse(status, text)
        } finally {
            connection.disconnect()
        }
    }

    internal companion object {
        /** True for an HTTPS address on Open Food Facts or one of its sister databases. */
        fun isFamilyHost(url: URL): Boolean =
            url.protocol == "https" && FAMILY_HOSTS.any { url.host == it }

        /** True for an HTTPS address on CIMA (AEMPS), the Spanish medicines database. */
        fun isCimaHost(url: URL): Boolean = url.protocol == "https" && url.host == CIMA_HOST

        /** True for an HTTPS address on GS1 Argentina's API (test or production). */
        fun isGs1Host(url: URL): Boolean = url.protocol == "https" && GS1_HOSTS.any { url.host == it }

        /** True for an HTTPS address on the configured GS1 proxy's host; never without one. */
        fun isProxyHost(url: URL, proxyHost: String?): Boolean =
            proxyHost != null && url.protocol == "https" && url.host == proxyHost

        /**
         * Whether [actual] may answer a request for [requested]: a CIMA request must stay on
         * CIMA, a GS1 request on GS1's API hosts, a GS1 proxy request on the configured
         * [proxyHost], an Open Food Facts request on its family, and nothing else is ever allowed.
         */
        fun isAllowedFor(requested: URL, actual: URL, proxyHost: String? = null): Boolean = when {
            isProxyHost(requested, proxyHost) -> isProxyHost(actual, proxyHost)
            isCimaHost(requested) -> isCimaHost(actual)
            isGs1Host(requested) -> isGs1Host(actual)
            isFamilyHost(requested) -> isFamilyHost(actual)
            else -> false
        }

        const val HTTP_BAD_GATEWAY = 502
        val FAMILY_HOSTS = listOf(
            "world.openfoodfacts.org",
            "world.openbeautyfacts.org",
            "world.openpetfoodfacts.org",
            "world.openproductsfacts.org",
        )
        val GS1_HOSTS = listOf("wst.gs1.org.ar", "ws01.gs1.org.ar")
        const val TIMEOUT_MILLIS = PRODUCT_LOOKUP_TIMEOUT_MILLIS
        val HTTP_OK_RANGE = 200..299
        val HTTP_REDIRECT_RANGE = 300..399
    }
}
