package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [midSentence] lowercases a format name's first character only when it reads naturally
 * lowercased mid-sentence -- a Spanish name starting with a whole word ("Código QR") --
 * and leaves an English name starting with an acronym ("QR code", "EAN-13 barcode")
 * untouched, since "qR code" would misread the acronym.
 */
class FormatWordingTest {

    @Test
    fun `MaxiCode keeps its capital mid-sentence`() {
        assertEquals("MaxiCode code", midSentence("MaxiCode code"))
    }

    @Test
    fun `a Spanish name starting with a lowercase-led word is lowercased`() {
        assertEquals("código QR", midSentence("Código QR"))
    }

    @Test
    fun `a Spanish barcode name is lowercased`() {
        assertEquals("código de barras EAN-13", midSentence("Código de barras EAN-13"))
    }

    @Test
    fun `an English acronym-led name is left unchanged`() {
        assertEquals("QR code", midSentence("QR code"))
    }

    @Test
    fun `an English barcode name led by an acronym is left unchanged`() {
        assertEquals("EAN-13 barcode", midSentence("EAN-13 barcode"))
    }

    @Test
    fun `an English name led by a symbology's proper name is left unchanged`() {
        listOf("Data Matrix code", "Aztec code", "Codabar barcode", "Code 39 barcode", "Code 93 barcode", "Code 128 barcode")
            .forEach { assertEquals(it, midSentence(it)) }
    }

    @Test
    fun `the generic English name is still lowercased`() {
        assertEquals("code", midSentence("Code"))
    }

    @Test
    fun `Spanish names that contain a proper name are still lowercased`() {
        assertEquals("código Data Matrix", midSentence("Código Data Matrix"))
        assertEquals("código Aztec", midSentence("Código Aztec"))
        assertEquals("código de barras Code 128", midSentence("Código de barras Code 128"))
    }

    @Test
    fun `an empty name is returned unchanged`() {
        assertEquals("", midSentence(""))
    }

    @Test
    fun `a single character name is returned unchanged`() {
        assertEquals("A", midSentence("A"))
    }
}
