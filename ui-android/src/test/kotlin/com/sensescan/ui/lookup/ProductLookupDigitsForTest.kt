package com.sensescan.ui.lookup

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * [productLookupDigitsFor]: which two [ScannedContent] kinds ever start a lookup, per
 * the feature's scope ("after a decoded ScannedContent.ProductNumber ... and after a
 * GS1 product's GTIN") -- and that every other kind refuses outright, with no digits to
 * fetch at all. Shared by both `ScanActivity` and `ImageScanActivity`'s wiring, and pure
 * enough to test without either activity (`ImageScanActivity` cannot be instantiated
 * under Robolectric at all -- see `WifiConnectLaunchTest`'s KDoc).
 */
class ProductLookupDigitsForTest {

    @Test
    fun `a ProductNumber's digits are looked up`() {
        assertEquals("7790895000997", productLookupDigitsFor(ScannedContent.ProductNumber("7790895000997")))
    }

    @Test
    fun `a GS1 product's GTIN is looked up, never its expiry or batch`() {
        val gs1 = ScannedContent.Gs1Product(gtin = "07622300123456", batch = "L2309A")
        assertEquals("07622300123456", productLookupDigitsFor(gs1))
    }

    @Test
    fun `a medicine is never looked up, so no result or cached food data can be shown for it`() {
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
    fun `a normal food EAN-13 is still looked up`() {
        assertEquals("8480013219019", productLookupDigitsFor(ScannedContent.ProductNumber("8480013219019")))
    }

    @Test
    fun `a UPC-E is looked up as its UPC-A, an EAN-8 as itself`() {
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
