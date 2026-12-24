package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** How a result's detail lines split into the part that identifies the code, the lookup and the rest. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class ResultDetailLinesTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    @Test
    fun `a GS1 product's identity is its format and product code, the rest follows`() {
        val content = ScannedContent.Gs1Product(gtin = "07790895000997", batch = "L123", serial = "S9")

        val details = resultDetailLinesFor(resources, content, BarcodeFormatName.EAN_13)

        assertEquals(listOf("Format: EAN-13 barcode", "Product code: 07790895000997"), details.identity)
        assertEquals(emptyList(), details.lookup)
        assertEquals(listOf("Batch: L123", "Serial number: S9"), details.rest)
    }

    @Test
    fun `a plain product number's identity is its format and the number`() {
        val details = resultDetailLinesFor(resources, ScannedContent.ProductNumber("7790895000997"), BarcodeFormatName.EAN_13)

        assertEquals(listOf("Format: EAN-13 barcode", "Content: 7790895000997"), details.identity)
        assertEquals(emptyList(), details.rest)
    }

    @Test
    fun `any other kind has only its format line as identity`() {
        val details = resultDetailLinesFor(resources, ScannedContent.PlainText("hello"), BarcodeFormatName.QR_CODE)

        assertEquals(listOf("Format: QR code"), details.identity)
        assertEquals(listOf("Content: hello"), details.rest)
    }

    @Test
    fun `all keeps identity, lookup and rest in that order and the split matches the flat lines`() {
        val content = ScannedContent.Gs1Product(gtin = "07790895000997", batch = "L123")
        val flat = detailLinesFor(resources, content, BarcodeFormatName.EAN_13)

        val details = resultDetailLinesFor(resources, content, BarcodeFormatName.EAN_13)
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
}
