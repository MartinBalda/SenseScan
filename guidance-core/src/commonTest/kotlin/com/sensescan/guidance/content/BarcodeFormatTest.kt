package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals

/** The core barcode format keeps the free-text rule of `BarcodeFormatName`. */
class BarcodeFormatTest {

    @Test
    fun `only the serial-number linear formats hold free text`() {
        val freeText = setOf(
            BarcodeFormat.CODE_128,
            BarcodeFormat.CODE_39,
            BarcodeFormat.CODE_93,
            BarcodeFormat.CODABAR,
            BarcodeFormat.ITF,
        )
        BarcodeFormat.entries.forEach { format ->
            assertEquals(format in freeText, format.holdsFreeText, format.name)
        }
    }

    @Test
    fun `a missing format holds no free text`() {
        val missing: BarcodeFormat? = null
        assertEquals(false, missing.holdsFreeText)
    }
}
