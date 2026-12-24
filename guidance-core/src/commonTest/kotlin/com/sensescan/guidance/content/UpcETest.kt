package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** [expandUpcE] and the GTIN a [ScannedContent.ProductNumber] stands for. */
class UpcETest {

    @Test
    fun `a UPC-E ending in 0 - 1 or 2 expands around its last digit`() {
        assertEquals("012000003456", expandUpcE("01234506"))
        assertEquals("042100005264", expandUpcE("04252614"))
        assertEquals("012200003456", expandUpcE("01234526"))
    }

    @Test
    fun `a UPC-E ending in 3 or 4 keeps more of the manufacturer digits`() {
        assertEquals("012300000457", expandUpcE("01234537"))
        assertEquals("012340000059", expandUpcE("01234549"))
    }

    @Test
    fun `a UPC-E ending in 5 to 9 puts the last digit before the check digit`() {
        assertEquals("012345000065", expandUpcE("01234565"))
        assertEquals("012345000092", expandUpcE("01234592"))
    }

    @Test
    fun `a known UPC-E expands to a valid UPC-A`() {
        assertTrue(isValidGtin(expandUpcE("04252614")!!))
        assertTrue(isValidGtin(expandUpcE("01234565")!!))
    }

    @Test
    fun `only eight digits in number system 0 or 1 expand`() {
        assertNull(expandUpcE("21234565"))
        assertNull(expandUpcE("0123456"))
        assertNull(expandUpcE("0123456A"))
    }

    @Test
    fun `the GTIN of a UPC-E product number is its UPC-A - any other number is itself`() {
        assertEquals("012345000065", ScannedContent.ProductNumber("01234565", upcE = true).gtinDigits())
        assertEquals("01234565", ScannedContent.ProductNumber("01234565").gtinDigits())
        assertEquals("7790895000997", ScannedContent.ProductNumber("7790895000997").gtinDigits())
        assertEquals("21234565", ScannedContent.ProductNumber("21234565", upcE = true).gtinDigits())
    }
}
