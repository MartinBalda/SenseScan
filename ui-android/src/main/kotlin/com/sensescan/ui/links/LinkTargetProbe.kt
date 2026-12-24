package com.sensescan.ui.links

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder

/** What a web link finally leads to, as far as [LinkTargetProbe] could tell. */
sealed interface LinkTarget {

    /** A PDF document at [finalUrl] (after every redirect); [contentLength] is the server's size, if it said. */
    data class Pdf(val finalUrl: String, val contentLength: Long?) : LinkTarget

    /** Something else, usually a web page. */
    data object Other : LinkTarget

    /** The server did not answer in time or at all, or the answer made no sense. */
    data object Unknown : LinkTarget
}

/** The status and the headers of one answer; header names are matched without regard to case. */
data class ProbeResponse(val statusCode: Int, val headers: Map<String, String>)

/**
 * Asks a server for the headers of one address. It must NOT follow redirects: the probe
 * follows them itself so it sees every hop. Implementations throw [IOException] for a
 * connection failure or a timeout; anything the server answered, including 4xx and 5xx, is
 * returned as an ordinary [ProbeResponse].
 */
fun interface LinkProbeTransport {
    fun request(method: String, url: String): ProbeResponse
}

/**
 * Finds out what an `http` or `https` link finally leads to, without downloading it: HEAD
 * (or, when the server will not answer HEAD, a GET whose body is never read), following up
 * to [maxRedirects] redirects by hand, so shorteners and relative `Location` values end at the
 * real address. Only `https` addresses are probed: an `http` start, or a hop to `http`, is
 * [LinkTarget.Unknown] without any request (the platform blocks cleartext traffic).
 *
 * [onFailure] hears every failure with the host only (never the path or query). Blocking: call it off the main thread.
 *
 * [probe] never throws; anything that goes wrong is [LinkTarget.Unknown], which callers
 * treat as "open the link in the browser, as always".
 */
internal class LinkTargetProbe(
    private val transport: LinkProbeTransport,
    private val maxRedirects: Int = DEFAULT_MAX_REDIRECTS,
    private val onFailure: (host: String?, error: Exception) -> Unit = { _, _ -> },
) {

    fun probe(url: String): LinkTarget = try {
        follow(url)
    } catch (error: Exception) {
        onFailure(hostOf(url), error)
        LinkTarget.Unknown
    }

    private fun hostOf(url: String): String? = runCatching { URI(url).host }.getOrNull()

    private fun follow(startUrl: String): LinkTarget {
        var current = startUrl
        if (!isProbeable(URI(current))) return LinkTarget.Unknown
        repeat(maxRedirects + 1) {
            val response = fetchHeaders(current)
            if (response.statusCode in REDIRECT_STATUSES) {
                val location = response.headers.valueOf("location") ?: return LinkTarget.Unknown
                val next = URI(current).resolve(location)
                if (!isProbeable(next)) return LinkTarget.Unknown
                current = next.toString()
            } else {
                return classify(current, response)
            }
        }
        return LinkTarget.Unknown
    }

    /** HEAD first; GET (headers only, the caller never reads a body) when HEAD is not usable. */
    private fun fetchHeaders(url: String): ProbeResponse {
        val head = try {
            transport.request("HEAD", url)
        } catch (timeout: SocketTimeoutException) {
            throw timeout
        } catch (failure: IOException) {
            null
        }
        if (head != null && !needsGet(head)) return head
        return transport.request("GET", url)
    }

    private fun needsGet(head: ProbeResponse): Boolean =
        head.statusCode >= HTTP_CLIENT_ERROR ||
            (head.statusCode in HTTP_OK_RANGE && head.headers.valueOf("content-type").isNullOrBlank())

    private fun classify(finalUrl: String, response: ProbeResponse): LinkTarget {
        if (response.statusCode !in HTTP_OK_RANGE) return LinkTarget.Unknown
        val type = response.headers.valueOf("content-type")?.substringBefore(';')?.trim()?.lowercase()
        val isPdf = when (type) {
            PDF_TYPE -> true
            in GENERIC_BINARY_TYPES -> pathEndsInPdf(finalUrl) || dispositionNamesPdf(response.headers.valueOf("content-disposition"))
            else -> false
        }
        if (!isPdf) return LinkTarget.Other
        val length = response.headers.valueOf("content-length")?.trim()?.toLongOrNull()?.takeIf { it >= 0 }
        return LinkTarget.Pdf(finalUrl, length)
    }

    private fun pathEndsInPdf(url: String): Boolean = URI(url).path.orEmpty().lowercase().endsWith(PDF_EXTENSION)

    private fun dispositionNamesPdf(disposition: String?): Boolean {
        val raw = FILENAME.find(disposition.orEmpty())?.groupValues?.get(1) ?: return false
        val name = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        return name.trim().lowercase().endsWith(PDF_EXTENSION)
    }

    /** Only `https` is requested: the platform blocks cleartext, so an `http` address goes to the browser unprobed. */
    private fun isProbeable(uri: URI): Boolean = uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()

    private fun Map<String, String>.valueOf(name: String): String? =
        entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    private companion object {
        const val DEFAULT_MAX_REDIRECTS = 5
        const val HTTP_CLIENT_ERROR = 400
        const val PDF_TYPE = "application/pdf"
        const val PDF_EXTENSION = ".pdf"
        val HTTP_OK_RANGE = 200..299
        val REDIRECT_STATUSES = setOf(301, 302, 303, 307, 308)
        val GENERIC_BINARY_TYPES = setOf("application/octet-stream", "binary/octet-stream")

        /** `filename=x.pdf`, `filename="x.pdf"` and `filename*=UTF-8''x.pdf`; the value is group 1. */
        val FILENAME = Regex("""filename\*?=(?:[^'";]*'[^']*')?"?([^";]+)"?""", RegexOption.IGNORE_CASE)
    }
}
