package com.sensescan.ui

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * [SenseScanLanguage.effectiveLocale]: a pure function of the choice and the host app's
 * own base locale, with no Android dependency, so this suite runs on the plain JVM
 * runner rather than Robolectric.
 *
 * SYSTEM always keeps the base locale. ENGLISH and SPANISH keep the base locale's own
 * region when the base locale already speaks that language (Spanish (Mexico) choosing
 * SPANISH stays "es-MX", not a bare "es"), and fall back to a bare language locale
 * otherwise -- see [SenseScanLanguage.effectiveLocale]'s own KDoc for why.
 */
class SenseScanLanguageTest {

    @Test
    fun `SYSTEM keeps the base locale unchanged`() {
        val base = Locale.forLanguageTag("en-GB")

        assertSame(base, SenseScanLanguage.SYSTEM.effectiveLocale(base))
    }

    @Test
    fun `ENGLISH resolves to a bare English locale when the base speaks a different language`() {
        val base = Locale.forLanguageTag("es-AR")

        assertEquals(Locale.ENGLISH, SenseScanLanguage.ENGLISH.effectiveLocale(base))
    }

    @Test
    fun `ENGLISH keeps the base locale's own region when the base already speaks English`() {
        val base = Locale.forLanguageTag("en-GB")

        assertSame(base, SenseScanLanguage.ENGLISH.effectiveLocale(base))
    }

    @Test
    fun `SPANISH resolves to a bare Spanish locale when the base speaks a different language`() {
        val base = Locale.forLanguageTag("en-US")

        val resolved = SenseScanLanguage.SPANISH.effectiveLocale(base)

        assertEquals("es", resolved.language)
        assertEquals("", resolved.country)
    }

    @Test
    fun `SPANISH keeps the base locale's own region when the base already speaks Spanish`() {
        val base = Locale.forLanguageTag("es-MX")

        assertSame(base, SenseScanLanguage.SPANISH.effectiveLocale(base))
    }
}
