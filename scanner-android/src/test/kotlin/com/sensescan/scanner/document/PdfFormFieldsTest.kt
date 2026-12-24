package com.sensescan.scanner.document

import java.io.ByteArrayInputStream
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PdfFormFieldsTest {

    private fun contains(text: String, maxBytes: Long = 1_000_000L, bufferSize: Int = 16 * 1024, isCancelled: () -> Boolean = { false }) =
        PdfFormFields.contains(ByteArrayInputStream(text.toByteArray(Charsets.ISO_8859_1)), maxBytes, isCancelled, bufferSize)

    @Test
    fun `an AcroForm entry is a form`() {
        assertTrue(contains("%PDF-1.7\n1 0 obj << /Type /Catalog /AcroForm 5 0 R >> endobj"))
    }

    @Test
    fun `a widget annotation is a form field with or without spaces`() {
        assertTrue(contains("<< /Type /Annot /Subtype /Widget /FT /Btn >>"))
        assertTrue(contains("<< /Type/Annot/Subtype/Widget >>"))
        assertTrue(contains("<< /Subtype \r\n /Widget >>"))
    }

    @Test
    fun `a plain pdf has no form fields`() {
        assertFalse(contains("%PDF-1.7\n<< /Type /Page /Subtype /Link >> /Widgets /AcroFormat"))
        assertFalse(contains(""))
    }

    @Test
    fun `a marker split across two buffers is still found`() {
        val text = "x".repeat(10) + "/Subtype /Widget"
        for (size in 1..20) assertTrue(contains(text, bufferSize = size), "buffer $size")
    }

    @Test
    fun `bytes past the cap are not looked at`() {
        val text = "x".repeat(100) + "/AcroForm"
        assertFalse(contains(text, maxBytes = 100))
        assertTrue(contains(text, maxBytes = 109))
    }

    @Test
    fun `a cancelled scan stops without a verdict of true`() {
        assertFalse(contains("/AcroForm", isCancelled = { true }))
    }
}
