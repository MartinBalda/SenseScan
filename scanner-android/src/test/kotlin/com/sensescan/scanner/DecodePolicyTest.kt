package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DecodePolicyTest {

    @Test
    fun `a read code with a known format counts as decoded`() {
        assertTrue(isDecoded(rawValue = "7790895000997", format = Barcode.FORMAT_EAN_13))
    }

    @Test
    fun `a potential barcode with an empty value is not decoded`() {
        assertFalse(isDecoded(rawValue = "", format = Barcode.FORMAT_UNKNOWN))
    }

    @Test
    fun `a missing value is not decoded`() {
        assertFalse(isDecoded(rawValue = null, format = Barcode.FORMAT_QR_CODE))
    }

    @Test
    fun `a blank value is not decoded even with a known format`() {
        assertFalse(isDecoded(rawValue = "   ", format = Barcode.FORMAT_QR_CODE))
    }

    @Test
    fun `an unknown format is not decoded even with a value`() {
        assertFalse(isDecoded(rawValue = "123", format = Barcode.FORMAT_UNKNOWN))
    }
}
