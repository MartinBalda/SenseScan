package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * How a result's detail lines split into the part that identifies the code, the
 * lookup and the rest. Expectations are copied from `ResultDetailLinesTest` and `ReadDetailsTest`
 * in `:ui-android`.
 */
class ResultDetailLinesTest {

    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), Gs1Date(2026, 11, 25))

    @Test
    fun `a GS1 product identity is its format and product code and the rest follows`() {
        val content = ScannedContent.Gs1Product(gtin = "07790895000997", batch = "L123", serial = "S9")

        val details = resultDetailLinesFor(english, content, BarcodeFormat.EAN_13)

        assertEquals(listOf("Format: EAN-13 barcode", "Product code: 07790895000997"), details.identity)
        assertEquals(emptyList(), details.lookup)
        assertEquals(listOf("Batch: L123", "Serial number: S9"), details.rest)
    }

    @Test
    fun `a plain product number identity is its format and the number`() {
        val details = resultDetailLinesFor(english, ScannedContent.ProductNumber("7790895000997"), BarcodeFormat.EAN_13)

        assertEquals(listOf("Format: EAN-13 barcode", "Content: 7790895000997"), details.identity)
        assertEquals(emptyList(), details.rest)
    }

    @Test
    fun `any other kind has only its format line as identity`() {
        val details = resultDetailLinesFor(english, ScannedContent.PlainText("hello"), BarcodeFormat.QR_CODE)

        assertEquals(listOf("Format: QR code"), details.identity)
        assertEquals(listOf("Content: hello"), details.rest)
    }

    @Test
    fun `all keeps identity then lookup then rest and the split matches the flat lines`() {
        val content = ScannedContent.Gs1Product(gtin = "07790895000997", batch = "L123")
        val flat = detailLinesFor(english, content, BarcodeFormat.EAN_13)

        val details = resultDetailLinesFor(english, content, BarcodeFormat.EAN_13)
        assertEquals(flat, details.all)

        val withLookup = details.withLookup(listOf("Product: X", "Source: Y"))
        assertEquals(
            listOf("Format: EAN-13 barcode", "Product code: 07790895000997", "Product: X", "Source: Y", "Batch: L123"),
            withLookup.all,
        )
        assertEquals(listOf("Product: Z"), withLookup.withLookup(listOf("Product: Z")).lookup)
    }

    @Test
    fun `splitting counts beyond the lines clamp instead of failing`() {
        val details = ResultDetailLines.split(listOf("a", "b"), identityCount = 5)

        assertEquals(listOf("a", "b"), details.identity)
        assertEquals(emptyList(), details.rest)
    }

    @Test
    fun `restoring saved lines rebuilds the three parts and clamps hostile counts`() {
        val saved = listOf("Format: EAN-13 barcode", "Product code: 1", "Product: Tea", "Batch: L1")

        val details = ResultDetailLines.restore(saved, identityCount = 2, lookupCount = 1)
        assertEquals(listOf("Format: EAN-13 barcode", "Product code: 1"), details.identity)
        assertEquals(listOf("Product: Tea"), details.lookup)
        assertEquals(listOf("Batch: L1"), details.rest)
        assertEquals(saved, details.all)

        val clamped = ResultDetailLines.restore(saved, identityCount = -3, lookupCount = 99)
        assertEquals(emptyList(), clamped.identity)
        assertEquals(saved, clamped.lookup)
        assertEquals(emptyList(), clamped.rest)
    }

    @Test
    fun `empty details have no lines`() {
        assertEquals(emptyList(), ResultDetailLines().all)
        assertEquals(
            listOf("Format: QR code", "Product: Tea.", "Network: Home"),
            ResultDetailLines(listOf("Format: QR code"), listOf("Product: Tea."), listOf("Network: Home")).all,
        )
    }

    @Test
    fun `only product numbers and GS1 products carry the code in their identity`() {
        assertEquals(2, identityLineCountFor(ScannedContent.ProductNumber("7790895000997")))
        assertEquals(2, identityLineCountFor(ScannedContent.Gs1Product(gtin = "07790895000997")))
        assertEquals(1, identityLineCountFor(ScannedContent.PlainText("hello")))
    }
}
