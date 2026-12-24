package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.holdsFreeText
import com.sensescan.guidance.wording.WordingLanguage
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.scanner.holdsFreeText
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Android edge of the core result wording. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResultWordingResourcesTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    @Test
    fun `every format name maps to the same-named core format`() {
        BarcodeFormatName.entries.forEach { name ->
            assertEquals(name.name, name.toCore().name)
        }
        assertEquals(BarcodeFormatName.entries.size, BarcodeFormat.entries.size)
    }

    @Test
    fun `the core format holds free text exactly when the format name does`() {
        BarcodeFormatName.entries.forEach { name ->
            assertEquals(name.holdsFreeText, name.toCore().holdsFreeText, name.name)
        }
    }

    @Config(qualifiers = "es-rAR")
    @Test
    fun `spanish resources give spanish wording with their own locale`() {
        val today = Gs1Date(2026, 11, 25)
        val wording = resources.resultWording(today)
        assertEquals(WordingLanguage.SPANISH, wording.language)
        assertEquals(Locale("es", "AR"), wording.locale)
        assertEquals(today, wording.today)
    }

    @Config(qualifiers = "fr-rFR")
    @Test
    fun `an untranslated locale reads english wording but keeps its own locale`() {
        val wording = resources.resultWording()
        assertEquals(WordingLanguage.ENGLISH, wording.language)
        assertEquals(Locale("fr", "FR"), wording.locale)
    }
}
