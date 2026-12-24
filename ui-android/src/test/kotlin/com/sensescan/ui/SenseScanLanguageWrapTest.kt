package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * [SenseScanLanguage.wrap]: reads the stored choice from [base] itself and returns a
 * configuration context carrying the effective locale, or [base] unchanged for
 * [SenseScanLanguage.SYSTEM].
 *
 * [SenseScanLanguage.wrapAndRemember] and [SenseScanLanguage.isStale] have their own
 * suite, [SenseScanLanguageStalenessTest].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS")
class SenseScanLanguageWrapTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `SYSTEM -- the default -- returns the same context unchanged`() {
        assertSame(context, SenseScanLanguage.wrap(context))
    }

    @Test
    fun `SPANISH wraps an English base context into a Spanish one`() {
        LanguageSettingsStore(context).save(SenseScanLanguage.SPANISH)

        val wrapped = SenseScanLanguage.wrap(context)

        assertEquals("es", wrapped.resources.configuration.locales[0].language)
    }

    @Test
    fun `ENGLISH on an already-English base still returns a context reporting English`() {
        LanguageSettingsStore(context).save(SenseScanLanguage.ENGLISH)

        val wrapped = SenseScanLanguage.wrap(context)

        assertEquals("en", wrapped.resources.configuration.locales[0].language)
    }
}
