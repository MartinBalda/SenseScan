package com.sensescan.ui.links

import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Answers each (method, url) from a table; anything not in it fails like a dead connection. */
private class FakeProbeTransport(private val answers: Map<Pair<String, String>, Any>) : LinkProbeTransport {
    val calls = mutableListOf<Pair<String, String>>()

    override fun request(method: String, url: String): ProbeResponse {
        calls.add(method to url)
        val answer = answers[method to url] ?: throw IOException("no route to $url")
        if (answer is Throwable) throw answer
        return answer as ProbeResponse
    }
}

private fun head(url: String, answer: Any) = ("HEAD" to url) to answer

private fun get(url: String, answer: Any) = ("GET" to url) to answer

private fun ok(contentType: String?, vararg extra: Pair<String, String>) =
    ProbeResponse(200, listOfNotNull(contentType?.let { "content-type" to it }, *extra).toMap())

private fun redirect(location: String, status: Int = 302) = ProbeResponse(status, mapOf("location" to location))

class LinkTargetProbeTest {

    private fun probe(vararg answers: Pair<Pair<String, String>, Any>, maxRedirects: Int = 5): Pair<LinkTargetProbe, FakeProbeTransport> {
        val transport = FakeProbeTransport(mapOf(*answers))
        return LinkTargetProbe(transport, maxRedirects) to transport
    }

    @Test
    fun `a direct pdf is classified with its final address and size`() {
        val (probe, _) = probe(head("https://a.example/x", ok("application/pdf", "content-length" to "1234")))

        assertEquals(LinkTarget.Pdf("https://a.example/x", 1234L), probe.probe("https://a.example/x"))
    }

    @Test
    fun `a pdf without a length has a null size and parameters on the type are ignored`() {
        val (probe, _) = probe(head("https://a.example/x", ok("Application/PDF; charset=binary")))

        assertEquals(LinkTarget.Pdf("https://a.example/x", null), probe.probe("https://a.example/x"))
    }

    @Test
    fun `a shortener chain is followed to the pdf and reports the final address`() {
        val (probe, transport) = probe(
            head("https://s.example/a", redirect("https://r.example/b", 301)),
            head("https://r.example/b", redirect("https://files.example/doc", 307)),
            head("https://files.example/doc", ok("application/pdf")),
        )

        assertEquals(LinkTarget.Pdf("https://files.example/doc", null), probe.probe("https://s.example/a"))
        assertEquals(3, transport.calls.size)
    }

    @Test
    fun `a relative location resolves against the current address`() {
        val (probe, _) = probe(
            head("https://a.example/dir/start", redirect("../docs/p.pdf")),
            head("https://a.example/docs/p.pdf", ok("application/pdf")),
        )

        assertEquals(LinkTarget.Pdf("https://a.example/docs/p.pdf", null), probe.probe("https://a.example/dir/start"))
    }

    @Test
    fun `an absolute-path location keeps the host`() {
        val (probe, _) = probe(
            head("https://a.example/start", redirect("/files/p.pdf")),
            head("https://a.example/files/p.pdf", ok("application/pdf")),
        )

        assertEquals(LinkTarget.Pdf("https://a.example/files/p.pdf", null), probe.probe("https://a.example/start"))
    }

    @Test
    fun `an http address is never requested, it is unknown so the browser gets it`() {
        val (start, startTransport) = probe(head("http://a.example/x", redirect("https://a.example/x")))
        val (hop, hopTransport) = probe(head("https://a.example/x", redirect("http://a.example/y")))

        assertEquals(LinkTarget.Unknown, start.probe("http://a.example/x"))
        assertTrue(startTransport.calls.isEmpty())
        assertEquals(LinkTarget.Unknown, hop.probe("https://a.example/x"))
        assertEquals(1, hopTransport.calls.size)
    }

    @Test
    fun `a failure is reported with the host only, never the path or query`() {
        val failures = mutableListOf<Pair<String?, Exception>>()
        val probe = LinkTargetProbe(FakeProbeTransport(emptyMap()), onFailure = { host, error -> failures.add(host to error) })

        assertEquals(LinkTarget.Unknown, probe.probe("https://a.example/secret/path?token=abc"))

        assertEquals(listOf("a.example"), failures.map { it.first })
    }

    @Test
    fun `a head refused with 405 falls back to a get`() {
        val (probe, transport) = probe(
            head("https://a.example/x", ProbeResponse(405, emptyMap())),
            get("https://a.example/x", ok("application/pdf")),
        )

        assertEquals(LinkTarget.Pdf("https://a.example/x", null), probe.probe("https://a.example/x"))
        assertEquals(listOf("HEAD", "GET"), transport.calls.map { it.first })
    }

    @Test
    fun `a head answered 501 or without a content type falls back to a get`() {
        val (notImplemented, _) = probe(
            head("https://a.example/x", ProbeResponse(501, emptyMap())),
            get("https://a.example/x", ok("text/html")),
        )
        val (noType, _) = probe(
            head("https://a.example/y", ok(null)),
            get("https://a.example/y", ok("application/pdf")),
        )

        assertEquals(LinkTarget.Other, notImplemented.probe("https://a.example/x"))
        assertEquals(LinkTarget.Pdf("https://a.example/y", null), noType.probe("https://a.example/y"))
    }

    @Test
    fun `a head that fails with a connection error falls back to a get`() {
        val (probe, _) = probe(
            head("https://a.example/x", IOException("reset")),
            get("https://a.example/x", ok("application/pdf")),
        )

        assertTrue(probe.probe("https://a.example/x") is LinkTarget.Pdf)
    }

    @Test
    fun `a get that redirects after a head fallback is followed`() {
        val (probe, _) = probe(
            head("https://a.example/x", ProbeResponse(405, emptyMap())),
            get("https://a.example/x", redirect("https://a.example/y")),
            head("https://a.example/y", ok("application/pdf")),
        )

        assertEquals(LinkTarget.Pdf("https://a.example/y", null), probe.probe("https://a.example/x"))
    }

    @Test
    fun `octet-stream counts as pdf when the final path ends in pdf`() {
        val (probe, _) = probe(head("https://a.example/files/Prospecto.PDF", ok("application/octet-stream")))

        assertTrue(probe.probe("https://a.example/files/Prospecto.PDF") is LinkTarget.Pdf)
    }

    @Test
    fun `binary octet-stream counts as pdf through a content-disposition filename`() {
        val (quoted, _) = probe(
            head("https://a.example/dl?id=1", ok("binary/octet-stream", "content-disposition" to "attachment; filename=\"p.pdf\"")),
        )
        val (bare, _) = probe(
            head("https://a.example/dl?id=2", ok("application/octet-stream", "content-disposition" to "attachment; filename=p.pdf")),
        )
        val (extended, _) = probe(
            head("https://a.example/dl?id=3", ok("application/octet-stream", "content-disposition" to "attachment; filename*=UTF-8''p%C3%A1.pdf")),
        )

        assertTrue(quoted.probe("https://a.example/dl?id=1") is LinkTarget.Pdf)
        assertTrue(bare.probe("https://a.example/dl?id=2") is LinkTarget.Pdf)
        assertTrue(extended.probe("https://a.example/dl?id=3") is LinkTarget.Pdf)
    }

    @Test
    fun `octet-stream with no pdf hint is other`() {
        val (probe, _) = probe(
            head("https://a.example/app.apk", ok("application/octet-stream", "content-disposition" to "attachment; filename=\"app.apk\"")),
        )

        assertEquals(LinkTarget.Other, probe.probe("https://a.example/app.apk"))
    }

    @Test
    fun `a query string does not hide a pdf extension and does not fake one`() {
        val (real, _) = probe(head("https://a.example/p.pdf?x=1", ok("application/octet-stream")))
        val (fake, _) = probe(head("https://a.example/page?file=p.pdf", ok("application/octet-stream")))

        assertTrue(real.probe("https://a.example/p.pdf?x=1") is LinkTarget.Pdf)
        assertEquals(LinkTarget.Other, fake.probe("https://a.example/page?file=p.pdf"))
    }

    @Test
    fun `a web page is other`() {
        val (probe, _) = probe(head("https://a.example/", ok("text/html; charset=utf-8")))

        assertEquals(LinkTarget.Other, probe.probe("https://a.example/"))
    }

    @Test
    fun `a redirect loop is unknown after the hop limit`() {
        val (probe, transport) = probe(
            head("https://a.example/a", redirect("https://a.example/b")),
            head("https://a.example/b", redirect("https://a.example/a")),
            maxRedirects = 5,
        )

        assertEquals(LinkTarget.Unknown, probe.probe("https://a.example/a"))
        assertEquals(6, transport.calls.size)
    }

    @Test
    fun `a redirect without a location or to another scheme is unknown`() {
        val (noLocation, _) = probe(head("https://a.example/a", ProbeResponse(302, emptyMap())))
        val (otherScheme, _) = probe(head("https://a.example/b", redirect("intent://x")))

        assertEquals(LinkTarget.Unknown, noLocation.probe("https://a.example/a"))
        assertEquals(LinkTarget.Unknown, otherScheme.probe("https://a.example/b"))
    }

    @Test
    fun `errors, timeouts and server failures are unknown and never thrown`() {
        val (dead, _) = probe()
        val (timeout, _) = probe(
            head("https://a.example/x", SocketTimeoutException("slow")),
            get("https://a.example/x", SocketTimeoutException("slow")),
        )
        val (boom, _) = probe(head("https://a.example/x", IllegalStateException("bug")))
        val (notFound, _) = probe(head("https://a.example/x", ProbeResponse(404, mapOf("content-type" to "text/html"))))

        assertEquals(LinkTarget.Unknown, dead.probe("https://a.example/x"))
        assertEquals(LinkTarget.Unknown, timeout.probe("https://a.example/x"))
        assertEquals(LinkTarget.Unknown, boom.probe("https://a.example/x"))
        assertEquals(LinkTarget.Unknown, notFound.probe("https://a.example/x"))
    }

    @Test
    fun `a non web address is unknown without any request`() {
        val (probe, transport) = probe()

        assertEquals(LinkTarget.Unknown, probe.probe("ftp://a.example/x.pdf"))
        assertEquals(LinkTarget.Unknown, probe.probe("not a url"))
        assertTrue(transport.calls.isEmpty())
    }

    @Test
    fun `header names are matched without regard to case`() {
        val (probe, _) = probe(head("https://a.example/x", ProbeResponse(200, mapOf("Content-Type" to "application/pdf", "Content-Length" to "9"))))

        assertEquals(LinkTarget.Pdf("https://a.example/x", 9L), probe.probe("https://a.example/x"))
    }
}
