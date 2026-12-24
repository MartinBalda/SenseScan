package com.sensescan.scanner

import com.sensescan.guidance.content.BarcodeFormat
import kotlin.test.Test
import kotlin.test.assertEquals

/** [toCoreFormat] hands the core the constant of the same name, so the core's retail rule sees the real format. */
class CoreFormatTest {

    @Test
    fun `every scanner format maps to the core constant of the same name`() {
        BarcodeFormatName.entries.forEach { format ->
            assertEquals(format.name, format.toCoreFormat().name, "format $format")
        }
        assertEquals(BarcodeFormat.UPC_E, BarcodeFormatName.UPC_E.toCoreFormat())
    }
}
