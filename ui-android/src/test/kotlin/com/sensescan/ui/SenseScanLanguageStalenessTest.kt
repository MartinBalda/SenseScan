package com.sensescan.ui

import android.app.Application
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * [SenseScanLanguage.wrapAndRemember] and [SenseScanLanguage.isStale]: a screen remembers
 * the [SenseScanLanguage] *choice* it applied when [wrapAndRemember] ran (from
 * `attachBaseContext`), and [isStale] compares that remembered choice against whatever
 * [LanguageSettingsStore] holds today -- never a [android.content.res.Configuration]
 * locale comparison of any kind.
 *
 * This replaces the previous [isStale]: it compared
 * `screen.resources.configuration.locales[0]` against `wrap(applicationContext)`'s locale.
 * A host app that applies its own locale at the *activity* level -- AppCompat's per-app
 * language on API 26-32 never reaches the application context -- made that comparison
 * disagree forever, and [ScanActivity.onResume] (and the sample app's `MainActivity.onResume`)
 * call [android.app.Activity.recreate] whenever [isStale] is true: a permanent mismatch is
 * an infinite recreate loop.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS")
class SenseScanLanguageStalenessTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `a host locale override at the activity level, never reaching the application context, is not stale`() {
        // Simulates a host applying its own locale to one activity's base context the way
        // AppCompat's per-app language mechanism does on API 26-32 -- it never reaches
        // applicationContext, only this one screen.
        val hostOverride = Configuration(context.resources.configuration)
        hostOverride.setLocale(Locale.forLanguageTag("es-ES"))
        val hostOverriddenBase = context.createConfigurationContext(hostOverride)

        val applied = SenseScanLanguage.wrapAndRemember(hostOverriddenBase)

        // The application context itself was never touched by the host's override.
        assertEquals("en", context.resources.configuration.locales[0].language)
        // SenseScan's own stored choice (SYSTEM, nothing chosen yet) never changed, so the
        // screen must not be considered stale, regardless of the mismatch above.
        assertFalse(SenseScanLanguage.isStale(applied.choice, applied.context))
    }

    @Test
    fun `stale once the stored choice changes after the screen applied its own`() {
        val applied = SenseScanLanguage.wrapAndRemember(context)

        LanguageSettingsStore(context).save(SenseScanLanguage.SPANISH)

        assertTrue(SenseScanLanguage.isStale(applied.choice, applied.context))
    }

    @Test
    fun `not stale while the stored choice stays what the screen applied`() {
        LanguageSettingsStore(context).save(SenseScanLanguage.SPANISH)

        val applied = SenseScanLanguage.wrapAndRemember(context)

        assertFalse(SenseScanLanguage.isStale(applied.choice, applied.context))
    }

    @Test
    fun `ENGLISH to SPANISH is stale`() {
        LanguageSettingsStore(context).save(SenseScanLanguage.ENGLISH)
        val applied = SenseScanLanguage.wrapAndRemember(context)

        LanguageSettingsStore(context).save(SenseScanLanguage.SPANISH)

        assertTrue(SenseScanLanguage.isStale(applied.choice, applied.context))
    }

    @Test
    fun `SPANISH back to SYSTEM is stale`() {
        LanguageSettingsStore(context).save(SenseScanLanguage.SPANISH)
        val applied = SenseScanLanguage.wrapAndRemember(context)

        LanguageSettingsStore(context).save(SenseScanLanguage.SYSTEM)

        assertTrue(SenseScanLanguage.isStale(applied.choice, applied.context))
    }

    @Test
    fun `wrapAndRemember records SYSTEM and returns the base context unchanged`() {
        val applied = SenseScanLanguage.wrapAndRemember(context)

        assertEquals(SenseScanLanguage.SYSTEM, applied.choice)
        assertSame(context, applied.context)
    }

    @Test
    fun `wrapAndRemember records SPANISH and wraps the context`() {
        LanguageSettingsStore(context).save(SenseScanLanguage.SPANISH)

        val applied = SenseScanLanguage.wrapAndRemember(context)

        assertEquals(SenseScanLanguage.SPANISH, applied.choice)
        assertEquals("es", applied.context.resources.configuration.locales[0].language)
    }
}
