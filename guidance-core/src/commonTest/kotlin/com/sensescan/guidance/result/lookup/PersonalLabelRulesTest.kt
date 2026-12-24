package com.sensescan.guidance.result.lookup

import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The personal label rules both apps share; each app only keeps the file. */
class PersonalLabelRulesTest {

    @Test
    fun `EAN-8 UPC-A EAN-13 and a 14-digit GTIN are lookupable and nothing else`() {
        assertTrue(isLookupableBarcode("12345678"))
        assertTrue(isLookupableBarcode("123456789012"))
        assertTrue(isLookupableBarcode("1234567890123"))
        assertTrue(isLookupableBarcode("12345678901234"))
        assertFalse(isLookupableBarcode("1234567"))
        assertFalse(isLookupableBarcode("123456789"))
        assertFalse(isLookupableBarcode(""))
        assertFalse(isLookupableBarcode("1234567A"))
        assertFalse(isLookupableBarcode("٧٧٩٠٠٤٠٧١٩٨٠٤"), "Arabic digits are not a barcode")
    }

    @Test
    fun `the canonical key pads digits to 14 and leaves anything else as is`() {
        assertEquals("00036000291452", canonicalLabelKey("036000291452"))
        assertEquals("00036000291452", canonicalLabelKey("0036000291452"))
        assertEquals("00036000291452", canonicalLabelKey("00036000291452"))
        assertEquals("abc", canonicalLabelKey("abc"))
        assertEquals("", canonicalLabelKey(""))
    }

    @Test
    fun `the key is the barcode digits of a product a GS1 product and a medicine`() {
        assertEquals("07790895000997", personalLabelKeyFor(ScannedContent.ProductNumber("7790895000997")))
        assertEquals("07790895000997", personalLabelKeyFor(ScannedContent.Gs1Product(gtin = "07790895000997")))
        assertEquals("08470006773819", personalLabelKeyFor(ScannedContent.ProductNumber("8470006773819")))
        assertNull(personalLabelKeyFor(ScannedContent.PlainText("7790895000997")))
    }

    @Test
    fun `a UPC-E and its UPC-A share a key and an EAN-8 with the same digits keeps its own`() {
        val upcA = personalLabelKeyFor(ScannedContent.ProductNumber("012345000065"))
        assertEquals(upcA, personalLabelKeyFor(ScannedContent.ProductNumber("01234565", upcE = true)))
        assertEquals("00000001234565", personalLabelKeyFor(ScannedContent.ProductNumber("01234565")))
    }

    @Test
    fun `a name is trimmed and must have 1 to 80 characters`() {
        assertEquals(PersonalLabelSave.EMPTY, PersonalLabelRules.refusalOf("   "))
        assertEquals(PersonalLabelSave.TOO_LONG, PersonalLabelRules.refusalOf("a".repeat(81)))
        assertNull(PersonalLabelRules.refusalOf("  " + "a".repeat(80) + "  "))
        assertNull(PersonalLabelRules.refusalOf("x"))
    }

    @Test
    fun `saving replaces the same product in any GTIN form and adds it last`() {
        val entries = listOf("036000291452" to "Viejo", "7790895000997" to "Jabón")
        val saved = PersonalLabelRules.saved(entries, "0036000291452", " Nuevo ")
        assertEquals(listOf("7790895000997" to "Jabón", "00036000291452" to "Nuevo"), saved)
    }

    @Test
    fun `saving past the limit drops the least recently saved first`() {
        val entries = (1..3).map { "1234567890${it}00" to "n$it" }
        val saved = PersonalLabelRules.saved(entries, "12345678904", "n4", maxEntries = 3)
        assertEquals(listOf("n2", "n3", "n4"), saved.map { it.second })
        assertEquals(1000, PersonalLabelRules.MAX_LABELS)
        assertEquals(80, PersonalLabelRules.MAX_NAME_LENGTH)
    }

    @Test
    fun `finding and deleting match any GTIN form including keys saved before they were canonical`() {
        val entries = listOf("036000291452" to "Viejo", "7790895000997" to "Jabón")
        assertEquals("Viejo", PersonalLabelRules.find(entries, "00036000291452"))
        assertEquals("Jabón", PersonalLabelRules.find(entries, "07790895000997"))
        assertNull(PersonalLabelRules.find(entries, "12345678"))
        assertEquals(listOf("7790895000997" to "Jabón"), PersonalLabelRules.deleted(entries, "0036000291452"))
        assertTrue(PersonalLabelRules.holds(entries, "00036000291452"))
        assertFalse(PersonalLabelRules.holds(entries, "12345678"))
    }
}
