package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** [parseBinaryData]: a payload that is mostly binary is never taken as text. Every value is synthetic. */
class BinaryDataTest {

    /** Bytes as ZXing turns them into text (ISO-8859-1), like a compressed, signed ticket. */
    private fun binary(prefix: String = "") =
        prefix + String(ByteArray(120) { ((it * 37 + 11) % 256).toByte() }, Charsets.ISO_8859_1)

    @Test
    fun `a UIC railway ticket is a transport ticket`() {
        assertEquals(ScannedContent.BinaryData(transportTicket = true), parseBinaryData(binary("#UT02")))
    }

    @Test
    fun `other binary data is binary data`() {
        assertEquals(ScannedContent.BinaryData(transportTicket = false), parseBinaryData(binary()))
    }

    @Test
    fun `ordinary text in any language is not binary`() {
        listOf(
            "https://example.com/path?x=1",
            "Ñandú, pingüino y café: añadir 3 €",
            "Line one\nLine two\r\n\tTabbed",
            "Привет мир 你好世界",
            "#UT but plain text",
        ).forEach { assertNull(parseBinaryData(it), it) }
    }

    @Test
    fun `a few separators are not enough to be binary`() {
        assertNull(parseBinaryData("0109501101530003\u001d17251231\u001d10ABC"), "GS1 separators")
        assertNull(parseBinaryData("ab\u0001cd"), "too short")
    }

    @Test
    fun `binary data never prints itself`() {
        assertEquals("BinaryData(transportTicket=true)", ScannedContent.BinaryData(transportTicket = true).toString())
    }
}
