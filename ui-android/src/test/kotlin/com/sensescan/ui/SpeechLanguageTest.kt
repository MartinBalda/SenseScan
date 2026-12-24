package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [SpeechLanguage.localeFor]: the voice speaks the language of the strings actually
 * shown (English by default, Spanish under `values-es`), never the phone's own language
 * when the app has no strings for it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpeechLanguageTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    @Config(qualifiers = "pt-rBR")
    fun `a Portuguese phone shows English text so it speaks English`() {
        assertEquals(Locale.forLanguageTag("en"), SpeechLanguage.localeFor(context))
    }

    @Test
    @Config(qualifiers = "fr")
    fun `a French phone shows English text so it speaks English`() {
        assertEquals(Locale.forLanguageTag("en"), SpeechLanguage.localeFor(context))
    }

    @Test
    @Config(qualifiers = "es-rAR")
    fun `Argentine Spanish keeps its region`() {
        assertEquals(Locale.forLanguageTag("es-AR"), SpeechLanguage.localeFor(context))
    }

    @Test
    @Config(qualifiers = "en-rGB")
    fun `British English keeps its region`() {
        assertEquals(Locale.forLanguageTag("en-GB"), SpeechLanguage.localeFor(context))
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun `the app Spanish setting on a Portuguese phone speaks Spanish`() {
        LanguageSettingsStore(context).save(SenseScanLanguage.SPANISH)

        assertEquals(Locale.forLanguageTag("es"), SpeechLanguage.localeFor(SenseScanLanguage.wrap(context)))
    }

    @Test
    @Config(qualifiers = "es-rAR")
    fun `the app English setting on a Spanish phone speaks English`() {
        LanguageSettingsStore(context).save(SenseScanLanguage.ENGLISH)

        assertEquals(Locale.forLanguageTag("en"), SpeechLanguage.localeFor(SenseScanLanguage.wrap(context)))
    }
}
