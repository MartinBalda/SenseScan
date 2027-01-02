package com.sensescan.ui.links

import java.io.FilterInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * The default [LinkProbeTransport] and [PdfSource]: plain [HttpURLConnection] (no extra
 * dependency, like the product lookup), short timeouts, redirects NOT followed for probing.
 * Only `https` addresses are ever passed in (see [LinkTargetProbe]): the platform blocks
 * cleartext `http`, so those links go to the browser without a request.
 *
 * Not covered by a JVM unit test of its own, for the same reason as the product lookup's
 * transport: [LinkTargetProbeTest] and [PdfDownloadTest] cover everything this class does
 * not own, with fakes. Exercised for real by a device check.
 */
internal class HttpUrlConnectionLinkTransport(private val userAgent: String) :
    LinkProbeTransport,
    PdfSource {

    override fun request(method: String, url: String): ProbeResponse {
        val connection = open(url, method, followRedirects = false, readTimeoutMillis = PROBE_READ_TIMEOUT_MILLIS)
        try {
            val headers = connection.headerFields
                .filterKeys { it != null }
                .mapValues { (_, values) -> values.last() }
            // Headers only: the body is never read, the connection is dropped.
            return ProbeResponse(connection.responseCode, headers)
        } finally {
            connection.disconnect()
        }
    }

    override fun open(url: String): PdfStream {
        val connection = open(url, "GET", followRedirects = true, readTimeoutMillis = DOWNLOAD_READ_TIMEOUT_MILLIS)
        try {
            if (connection.responseCode !in HTTP_OK_RANGE) throw IOException("HTTP ${connection.responseCode}")
            val length = connection.contentLengthLong.takeIf { it >= 0 }
            val input = object : FilterInputStream(connection.inputStream) {
                override fun close() {
                    try {
                        super.close()
                    } finally {
                        connection.disconnect()
                    }
                }
            }
            return PdfStream(length, input)
        } catch (error: Exception) {
            connection.disconnect()
            throw error
        }
    }

    private fun open(url: String, method: String, followRedirects: Boolean, readTimeoutMillis: Int): HttpURLConnection {
        val connection = URL(url).openConnection() as? HttpURLConnection ?: throw IOException("Not an HTTP address: $url")
        connection.instanceFollowRedirects = followRedirects
        connection.connectTimeout = CONNECT_TIMEOUT_MILLIS
        connection.readTimeout = readTimeoutMillis
        connection.requestMethod = method
        connection.setRequestProperty("User-Agent", userAgent)
        return connection
    }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 5_000
        const val PROBE_READ_TIMEOUT_MILLIS = 5_000
        const val DOWNLOAD_READ_TIMEOUT_MILLIS = 15_000
        val HTTP_OK_RANGE = 200..299
    }
}
