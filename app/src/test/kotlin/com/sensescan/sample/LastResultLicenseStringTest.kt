package com.sensescan.sample

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.ui.ScanResult
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * The home screen's line for a driver's license (type and name only, never a number or a
 * date), because the line stays visible. Every value is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
class LastResultLicenseStringTest {

    private val result = ScanResult(
        value = "@\n\u001e\rANSI 636000090001DL00410102DLDAQT64235789\nDCSSAMPLE\nDACMICHAEL\nDBB06221991\r",
        formatName = "PDF417 code",
        description = "Driver's license, MICHAEL SAMPLE, PDF417 code",
    )

    private val spanish = result.copy(description = "Licencia de conducir, MICHAEL SAMPLE, código PDF417")

    private fun homeLine(shown: ScanResult = result): String = lastResultText(ApplicationProvider.getApplicationContext<Application>(), shown)

    @Test
    @Config(qualifiers = "en")
    fun `in English the line names the license and the holder, no numbers`() {
        val line = homeLine()
        assertEquals("Last result: Driver's license, MICHAEL SAMPLE, PDF417 code.", line)
        assertFalse(listOf("T64235789", "1991", "ANSI").any { it in line }, line)
    }

    @Test
    @Config(qualifiers = "es")
    fun `in Spanish the line names the license and the holder`() {
        assertEquals("Último resultado: Licencia de conducir, MICHAEL SAMPLE, código PDF417.", homeLine(spanish))
    }
}
