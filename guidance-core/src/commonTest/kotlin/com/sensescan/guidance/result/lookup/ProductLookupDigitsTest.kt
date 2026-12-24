package com.sensescan.guidance.result.lookup

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// Which scanned content starts a product lookup, moved
// from :ui-android's ProductLookupDigitsForTest so the iOS simulator runs it too.
class ProductLookupDigitsTest {

    @Test
    fun `a ProductNumber's digits are looked up`() {
        assertEquals("7790895000997", productLookupDigitsFor(ScannedContent.ProductNumber("7790895000997")))
        assertEquals("8480013219019", productLookupDigitsFor(ScannedContent.ProductNumber("8480013219019")))
    }

    @Test
    fun `a GS1 product's GTIN is looked up and never its expiry or batch`() {
        assertEquals("07622300123456", productLookupDigitsFor(ScannedContent.Gs1Product(gtin = "07622300123456", batch = "L2309A")))
    }

    @Test
    fun `a medicine is never looked up`() {
        val enalapril = ScannedContent.Gs1Product(
            gtin = "08470006773819",
            expiry = Gs1Date(2028, 5, 31),
            batch = "BA2588",
            serial = "12L9MP6SF",
        )
        assertNull(productLookupDigitsFor(enalapril))
        assertNull(productLookupDigitsFor(ScannedContent.ProductNumber("8470006773819")))
        assertNull(productLookupDigitsFor(ScannedContent.Gs1Product(gtin = "07622300123456", serial = "S1")))
        assertNull(productLookupDigitsFor(ScannedContent.Gs1Product(gtin = "07622300123456", nationalMedicineCode = "6981375")))
    }

    @Test
    fun `a UPC-E is looked up as its UPC-A and an EAN-8 as itself`() {
        assertEquals("012345000065", productLookupDigitsFor(ScannedContent.ProductNumber("01234565", upcE = true)))
        assertEquals("01234565", productLookupDigitsFor(ScannedContent.ProductNumber("01234565")))
    }

    @Test
    fun `every other kind has nothing to look up`() {
        assertNull(productLookupDigitsFor(ScannedContent.PlainText("hello")))
        assertNull(productLookupDigitsFor(ScannedContent.Phone("+541112345678")))
        assertNull(productLookupDigitsFor(ScannedContent.Gs1Unreadable("garbage")))
    }
}
