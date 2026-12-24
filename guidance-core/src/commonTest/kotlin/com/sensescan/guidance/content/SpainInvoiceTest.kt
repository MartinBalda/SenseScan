package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * [parseSpainInvoice] reads the verification QR of a Spanish invoice (Orden HAC/1177/2024,
 * VERI*FACTU). The AEAT specification page itself was not read; the shape follows the order and
 * the secondary sources (fiskaly, efsta). All values are synthetic.
 */
class SpainInvoiceTest {

    private val official =
        "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K&numserie=12345678-G33&fecha=01-09-2024&importe=241.40"

    @Test
    fun `a production verification URL is read`() {
        val invoice = assertNotNull(parseSpainInvoice(official))

        assertEquals("89890001K", invoice.issuerNif)
        assertEquals("12345678-G33", invoice.invoiceNumber)
        assertEquals(Gs1Date(2024, 9, 1), invoice.date)
        assertEquals("241.40", invoice.amount)
        assertEquals(official, invoice.url)
    }

    @Test
    fun `the pre-production host - any parameter order and a negative total are accepted`() {
        val url = "https://prewww2.aeat.es/wlpl/TIKE-CONT/ValidarQR?importe=-12.00&fecha=31-12-2024&numserie=A%2F2024%2F001&nif=B12345678"

        val invoice = assertNotNull(parseSpainInvoice(url))

        assertEquals("A/2024/001", invoice.invoiceNumber)
        assertEquals("-12.00", invoice.amount)
        assertEquals(Gs1Date(2024, 12, 31), invoice.date)
    }

    @Test
    fun `a wrong scheme - host - path or parameter set is rejected`() {
        val query = "nif=89890001K&numserie=1&fecha=01-09-2024&importe=1.00"
        listOf(
            "http://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?$query",
            "https://www2.agenciatributaria.gob.es.evil.example/wlpl/TIKE-CONT/ValidarQR?$query",
            "https://evil.example/wlpl/TIKE-CONT/ValidarQR?$query",
            "https://user@www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?$query",
            "https://www2.agenciatributaria.gob.es:444/wlpl/TIKE-CONT/ValidarQR?$query",
            "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/Other?$query",
            "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR/?$query",
            "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR",
            "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?$query&extra=1",
            "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?$query#frag",
            "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?$query&nif=89890001K",
            "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K&numserie=1&fecha=01-09-2024",
        ).forEach { assertNull(parseSpainInvoice(it), it) }
    }

    @Test
    fun `a malformed value is rejected and never throws`() {
        val base = "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?"
        listOf(
            "nif=89890001&numserie=1&fecha=01-09-2024&importe=1.00",
            "nif=89890001K!&numserie=1&fecha=01-09-2024&importe=1.00",
            "nif=89890001K&numserie=&fecha=01-09-2024&importe=1.00",
            "nif=89890001K&numserie=%zz&fecha=01-09-2024&importe=1.00",
            "nif=89890001K&numserie=%&fecha=01-09-2024&importe=1.00",
            "nif=89890001K&numserie=%00&fecha=01-09-2024&importe=1.00",
            "nif=89890001K&numserie=" + "N".repeat(61) + "&fecha=01-09-2024&importe=1.00",
            "nif=89890001K&numserie=1&fecha=2024-09-01&importe=1.00",
            "nif=89890001K&numserie=1&fecha=31-02-2024&importe=1.00",
            "nif=89890001K&numserie=1&fecha=01-09-2024&importe=1,00",
            "nif=89890001K&numserie=1&fecha=01-09-2024&importe=1.000",
            "nif=89890001K&numserie=1&fecha=01-09-2024&importe=1",
            "nif=89890001K&numserie=1&fecha=01-09-2024&importe=abc",
            "nif=89890001K&numserie=1&fecha=01-09-2024&importe=",
            "nif&numserie=1&fecha=01-09-2024&importe=1.00",
        ).forEach { assertNull(parseSpainInvoice(base + it), it) }
    }

    @Test
    fun `an ordinary text or link is not an invoice`() {
        assertNull(parseSpainInvoice("hello"))
        assertNull(parseSpainInvoice("https://example.test/"))
        assertNull(parseSpainInvoice(""))
    }
}
