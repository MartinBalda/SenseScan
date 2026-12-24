package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * [parsePagoPaNotice] reads the QR of an Italian pagoPA payment notice (docs.pagopa.it, "Codice QR"):
 * `PAGOPA|002|<notice code, 18>|<creditor tax code, 11>|<amount in euro cents>`. Every value is invented.
 */
class PagoPaNoticeTest {

    @Test
    fun `a notice is read with its code - creditor and amount in euros`() {
        assertEquals(
            ScannedContent.PagoPaNotice(noticeCode = "301000000000012345", creditorTaxCode = "80012345678", amount = "99.99"),
            parsePagoPaNotice("PAGOPA|002|301000000000012345|80012345678|9999"),
        )
    }

    @Test
    fun `the amount in cents becomes euros with two decimals`() {
        assertEquals("0.05", parsePagoPaNotice("PAGOPA|002|301000000000012345|80012345678|05")?.amount)
        assertEquals("1250.00", parsePagoPaNotice("PAGOPA|002|301000000000012345|80012345678|125000")?.amount)
    }

    @Test
    fun `the identifier is read in any case and the text may be padded`() {
        assertEquals("80012345678", parsePagoPaNotice("  pagopa|002|301000000000012345|80012345678|9999\n")?.creditorTaxCode)
    }

    @Test
    fun `anything that breaks the format is not a notice`() {
        listOf(
            "PAGOPA|001|301000000000012345|80012345678|9999",
            "PAGOPA|002|30100000000001234|80012345678|9999",
            "PAGOPA|002|301000000000012345|8001234567|9999",
            "PAGOPA|002|301000000000012345|80012345678|9",
            "PAGOPA|002|301000000000012345|80012345678|123456789012",
            "PAGOPA|002|301000000000012345|80012345678|99,99",
            "PAGOPA|002|301000000000012345|80012345678",
            "PAGOPA|002|301000000000012345|80012345678|9999|extra",
            "hello",
        ).forEach { assertNull(parsePagoPaNotice(it), it) }
    }
}
