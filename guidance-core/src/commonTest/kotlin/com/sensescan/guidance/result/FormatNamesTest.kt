package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.wording.FormatKeys
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

/** A format's announced name, as `BarcodeFormatNamesTest` in `:ui-android` pins it. */
class FormatNamesTest {

    @Test
    fun `the ZXing-only formats are named in English`() {
        assertEquals("GS1 DataBar barcode", formatNameFor(WordingLanguage.ENGLISH, BarcodeFormat.GS1_DATABAR))
        assertEquals("GS1 DataBar Expanded barcode", formatNameFor(WordingLanguage.ENGLISH, BarcodeFormat.GS1_DATABAR_EXPANDED))
        assertEquals("MaxiCode code", formatNameFor(WordingLanguage.ENGLISH, BarcodeFormat.MAXICODE))
    }

    @Test
    fun `the ZXing-only formats are named in Spanish`() {
        assertEquals("Código de barras GS1 DataBar", formatNameFor(WordingLanguage.SPANISH, BarcodeFormat.GS1_DATABAR))
        assertEquals("Código de barras GS1 DataBar Expanded", formatNameFor(WordingLanguage.SPANISH, BarcodeFormat.GS1_DATABAR_EXPANDED))
        assertEquals("Código MaxiCode", formatNameFor(WordingLanguage.SPANISH, BarcodeFormat.MAXICODE))
    }

    @Test
    fun `an unknown or missing format gets the generic name`() {
        assertEquals(FormatKeys.generic, formatKeyFor(BarcodeFormat.UNKNOWN))
        assertEquals(FormatKeys.generic, formatKeyFor(null))
        assertEquals("Código", formatNameFor(WordingLanguage.SPANISH, null))
        assertEquals("QR code", formatNameFor(WordingLanguage.ENGLISH, BarcodeFormat.QR_CODE))
    }

    @Test
    fun `every format has its own key except unknown`() {
        val keys = BarcodeFormat.entries.filter { it != BarcodeFormat.UNKNOWN }.map(::formatKeyFor)
        assertEquals(keys.size, keys.toSet().size)
        assertEquals(false, FormatKeys.generic in keys)
    }
}
