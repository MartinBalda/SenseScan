package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * [percentDecodeOrNull] percent-decodes a GS1 Digital Link path segment or query value
 * as UTF-8 bytes, returning null on any malformed escape -- including a byte sequence
 * that is not valid UTF-8, per its own KDoc. `String(bytes, UTF_8)` never throws on a
 * malformed sequence (it silently substitutes the replacement character), so this must
 * go through a [java.nio.charset.CharsetDecoder] configured to report the error instead.
 */
class Gs1CharSetTest {

    @Test
    fun `a plain ascii value with no escapes passes through unchanged`() {
        assertEquals("L2309A", percentDecodeOrNull("L2309A"))
    }

    @Test
    fun `a percent-encoded literal percent sign is decoded`() {
        assertEquals("AB%CD", percentDecodeOrNull("AB%25CD"))
    }

    @Test
    fun `a percent-encoded multi-byte utf-8 character is decoded`() {
        assertEquals("niño", percentDecodeOrNull("ni%C3%B1o"))
    }

    @Test
    fun `a lone utf-8 continuation byte is malformed and rejected`() {
        assertNull(percentDecodeOrNull("%80"))
    }

    @Test
    fun `an incomplete trailing escape is rejected`() {
        assertNull(percentDecodeOrNull("AB%2"))
    }

    @Test
    fun `a non-hexadecimal escape is rejected`() {
        assertNull(percentDecodeOrNull("AB%ZZ"))
    }

    @Test
    fun `an escape written with fullwidth digits or letters is rejected`() {
        assertNull(percentDecodeOrNull("AB%４１"))
        assertNull(percentDecodeOrNull("AB%ＡＡ"))
        assertNull(percentDecodeOrNull("AB%4１"))
    }

    @Test
    fun `raw non-BMP text is encoded by code point - not turned into question marks`() {
        assertEquals("hi 😀!", percentDecodeOrNull("hi 😀!"))
        assertEquals("😀", percentDecodeOrNull("😀"))
    }

    @Test
    fun `raw accented text and a raw emoji mixed with escapes decode to UTF-8 text`() {
        assertEquals("niño café 😀 ñ", percentDecodeOrNull("niño caf%C3%A9 😀 %C3%B1"))
    }

    @Test
    fun `a lone surrogate in raw text is rejected rather than replaced`() {
        assertNull(percentDecodeOrNull("a\uD83Db"))
        assertNull(percentDecodeOrNull("a\uDE00"))
    }
}
