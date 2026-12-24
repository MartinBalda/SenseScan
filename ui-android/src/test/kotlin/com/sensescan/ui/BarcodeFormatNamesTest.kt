package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** The names of the formats that only the ZXing fallback reads, in both languages. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BarcodeFormatNamesTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private fun name(format: BarcodeFormatName) = formatNameFor(resources, format)

    @Test
    fun `the ZXing-only formats are named in English`() {
        assertEquals("GS1 DataBar barcode", name(BarcodeFormatName.GS1_DATABAR))
        assertEquals("GS1 DataBar Expanded barcode", name(BarcodeFormatName.GS1_DATABAR_EXPANDED))
        assertEquals("MaxiCode code", name(BarcodeFormatName.MAXICODE))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the ZXing-only formats are named in Spanish`() {
        assertEquals("Código de barras GS1 DataBar", name(BarcodeFormatName.GS1_DATABAR))
        assertEquals("Código de barras GS1 DataBar Expanded", name(BarcodeFormatName.GS1_DATABAR_EXPANDED))
        assertEquals("Código MaxiCode", name(BarcodeFormatName.MAXICODE))
    }
}
