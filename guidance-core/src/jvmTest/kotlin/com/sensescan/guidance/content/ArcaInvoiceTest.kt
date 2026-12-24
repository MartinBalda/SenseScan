package com.sensescan.guidance.content

import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * [parseArcaInvoice] reads the QR of an Argentine electronic invoice (ARCA, formerly AFIP;
 * "Especificaciones del QR incluido en las facturas electronicas"). The official example URL is
 * the main fixture; every other value is synthetic.
 */
class ArcaInvoiceTest {

    private val official =
        "https://www.afip.gob.ar/fe/qr/?p=eyJ2ZXIiOjEsImZlY2hhIjoiMjAyMC0xMC0xMyIsImN1aXQiOjMwMDAwMDAwMDA3LCJwdG9WdGEiOjEwLCJ0aXBvQ21wIjoxLCJucm9DbXAiOjk0LCJpbXBvcnRlIjoxMjEwMCwibW9uZWRhIjoiRE9MIiwiY3R6Ijo2NSwidGlwb0RvY1JlYyI6ODAsIm5yb0RvY1JlYyI6MjAwMDAwMDAwMDEsInRpcG9Db2RBdXQiOiJFIiwiY29kQXV0Ijo3MDQxNzA1NDM2NzQ3Nn0="

    private val json = """{"ver":1,"fecha":"2020-10-13","cuit":30000000007,"ptoVta":10,"tipoCmp":1,"nroCmp":94,"importe":12100,"moneda":"DOL","ctz":65,"tipoDocRec":80,"nroDocRec":20000000001,"tipoCodAut":"E","codAut":70417054367476}"""

    private fun urlFor(payload: String, base: String = "https://www.arca.gob.ar/fe/qr/") =
        base + "?p=" + Base64.getEncoder().encodeToString(payload.toByteArray())

    @Test
    fun `the official example is read`() {
        val invoice = assertNotNull(parseArcaInvoice(official))

        assertEquals(Gs1Date(2020, 10, 13), invoice.date)
        assertEquals("30000000007", invoice.issuerCuit)
        assertEquals("12100", invoice.amount)
        assertEquals("DOL", invoice.currency)
        assertEquals("10", invoice.pointOfSale)
        assertEquals("1", invoice.voucherType)
        assertEquals("94", invoice.voucherNumber)
        assertEquals(official, invoice.url)
    }

    @Test
    fun `the receiver document is not in the text form of the invoice, even decoded`() {
        val invoice = assertNotNull(parseArcaInvoice(official))
        val text = invoice.toString()

        assertEquals(false, text.contains("20000000001"))
        assertEquals(false, text.contains("?p="))
        // Whatever base64 the text form carries, once decoded, must not hold the receiver number.
        Regex("[A-Za-z0-9+/=_-]{16,}").findAll(text).forEach { token ->
            val decoded = runCatching { String(Base64.getMimeDecoder().decode(token.value)) }.getOrDefault("")
            assertEquals(false, decoded.contains("20000000001"), token.value)
        }
    }

    @Test
    fun `both hosts, with or without www, are accepted`() {
        listOf(
            "https://www.arca.gob.ar/fe/qr/",
            "https://arca.gob.ar/fe/qr/",
            "https://www.afip.gob.ar/fe/qr/",
            "https://afip.gob.ar/fe/qr",
            "https://WWW.ARCA.GOB.AR/fe/qr/",
        ).forEach { assertNotNull(parseArcaInvoice(urlFor(json, it)), it) }
    }

    @Test
    fun `url-safe and unpadded base64 are accepted, and a decimal amount is kept`() {
        val decimal = json.replace("12100", "12100.55")
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(decimal.toByteArray())

        val invoice = assertNotNull(parseArcaInvoice("https://www.arca.gob.ar/fe/qr/?p=$encoded"))

        assertEquals("12100.55", invoice.amount)
    }

    @Test
    fun `the receiver fields are optional`() {
        val without = json.replace(""","tipoDocRec":80,"nroDocRec":20000000001""", "")

        assertNotNull(parseArcaInvoice(urlFor(without)))
    }

    @Test
    fun `a wrong scheme, host, path or query is rejected`() {
        listOf(
            urlFor(json, "http://www.arca.gob.ar/fe/qr/"),
            urlFor(json, "https://www.arca.gob.ar.evil.example/fe/qr/"),
            urlFor(json, "https://evil.example/fe/qr/"),
            urlFor(json, "https://user@www.arca.gob.ar/fe/qr/"),
            urlFor(json, "https://www.arca.gob.ar:8443/fe/qr/"),
            urlFor(json, "https://www.arca.gob.ar/other/"),
            urlFor(json, "https://www.arca.gob.ar/fe/qr/extra"),
            urlFor(json, "https://www.arca.gob.ar/fe/qr/") + "&x=1",
            "https://www.arca.gob.ar/fe/qr/",
            "https://www.arca.gob.ar/fe/qr/?p=",
            "https://www.arca.gob.ar/fe/qr/?q=" + Base64.getEncoder().encodeToString(json.toByteArray()),
            urlFor(json) + "#fragment",
        ).forEach { assertNull(parseArcaInvoice(it), it) }
    }

    @Test
    fun `a malformed payload is rejected and never throws`() {
        val broken = listOf(
            json.replace("\"ver\":1", "\"ver\":2"),
            json.replace("2020-10-13", "2020-02-30"),
            json.replace("2020-10-13", "13/10/2020"),
            json.replace("30000000007", "3000000007"),
            json.replace("\"cuit\":30000000007", "\"cuit\":\"30000000007\""),
            json.replace("\"importe\":12100", "\"importe\":\"abc\""),
            json.replace("\"importe\":12100", "\"importe\":-5"),
            json.replace("\"importe\":12100", "\"importe\":1e3"),
            json.replace("\"DOL\"", "\"DO\""),
            json.replace("\"E\"", "\"X\""),
            json.replace("70417054367476", "7041705436747"),
            json.replace("\"nroCmp\":94", "\"nroCmp\":9.4"),
            json.replace("\"ptoVta\":10,", ""),
            json.replace("\"ver\":1,", "\"ver\":1,\"extra\":1,"),
            json.replace("\"ver\":1,", "\"ver\":1,\"ver\":1,"),
            json.dropLast(1),
            "[]",
            "{}",
            "null",
            "",
            "\u0000\u0001",
        )

        broken.forEach { assertNull(parseArcaInvoice(urlFor(it)), it) }
    }

    @Test
    fun `a percent-encoded p parameter is decoded before base64`() {
        val plain = urlFor(json)
        val padding = plain.substringBefore("?p=") + "?p=" + plain.substringAfter("?p=").replace("=", "%3D")
        assertNotNull(parseArcaInvoice(padding), padding)

        val everything = "https://www.arca.gob.ar/fe/qr/?p=" +
            plain.substringAfter("?p=").map { "%" + it.code.toString(16).padStart(2, '0') }.joinToString("")
        assertNotNull(parseArcaInvoice(everything), everything)

        // A valid ARCA payload is plain ASCII JSON, whose standard base64 never holds a plus or a
        // slash, so those two escapes are pinned on the decoder the parser uses.
        assertEquals("a+b/c=", percentDecodeOrNull("a%2Bb%2Fc%3D"))
        assertEquals("a+b/c=", percentDecodeOrNull("a%2bb%2fc%3d"))
    }

    @Test
    fun `a broken percent escape in p is rejected`() {
        listOf("%3", "%zz", "%3D%", "%３Ｄ").forEach {
            assertNull(parseArcaInvoice("https://www.arca.gob.ar/fe/qr/?p=eyJ2ZXIiOjF9$it"), it)
        }
    }

    @Test
    fun `bad base64 is rejected and never throws`() {
        listOf("!!!", "eyJ2", "e", "%%%%", "a".repeat(10_000)).forEach {
            assertNull(parseArcaInvoice("https://www.arca.gob.ar/fe/qr/?p=$it"), it)
        }
    }
}
