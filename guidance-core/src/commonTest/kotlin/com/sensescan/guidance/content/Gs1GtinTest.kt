package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [isValidGtin] is the first safety gate for GS1 product data: a corrupted
 * or hostile GTIN must never be announced as though it were read correctly.
 */
class Gs1GtinTest {

    @Test
    fun `a real GTIN-14 with a correct check digit is valid`() {
        assertTrue(isValidGtin("07799999000124"))
    }

    @Test
    fun `changing one digit of a valid GTIN-14 makes it invalid`() {
        assertFalse(isValidGtin("07799999000125"))
    }

    @Test
    fun `a real EAN-13 with a correct check digit is valid`() {
        // 4006381333931 is the standard worked example from GS1's own documentation.
        assertTrue(isValidGtin("4006381333931"))
    }

    @Test
    fun `an EAN-13 with a wrong check digit is invalid`() {
        assertFalse(isValidGtin("4006381333930"))
    }

    @Test
    fun `a 12-digit UPC-A with a correct check digit is valid`() {
        assertTrue(isValidGtin("036000291452"))
    }

    @Test
    fun `an EAN-8 with a correct check digit is valid`() {
        assertTrue(isValidGtin("40170725"))
    }

    @Test
    fun `an EAN-8 with a wrong check digit is invalid`() {
        assertFalse(isValidGtin("40170726"))
    }

    @Test
    fun `a length other than 8 - 12 - 13 or 14 is invalid`() {
        assertFalse(isValidGtin("123456"))
        assertFalse(isValidGtin("123456789012345"))
    }

    @Test
    fun `a non-digit character is invalid`() {
        assertFalse(isValidGtin("0779999900012X"))
    }

    @Test
    fun `an empty string is invalid`() {
        assertFalse(isValidGtin(""))
    }
}
