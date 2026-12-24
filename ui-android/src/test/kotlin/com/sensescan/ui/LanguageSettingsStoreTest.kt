package com.sensescan.ui

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [LanguageSettingsStore]: default, round trip and the unknown-stored-value fallback,
 * mirroring [TorchSettingsStore]'s own shape (this module has no existing suite for
 * [TorchSettingsStore] or [ChannelSettingsStore] to follow instead).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LanguageSettingsStoreTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `defaults to SYSTEM when nothing was ever saved`() {
        assertEquals(SenseScanLanguage.SYSTEM, LanguageSettingsStore(context).load())
    }

    @Test
    fun `round trips ENGLISH`() {
        val store = LanguageSettingsStore(context)

        store.save(SenseScanLanguage.ENGLISH)

        assertEquals(SenseScanLanguage.ENGLISH, store.load())
    }

    @Test
    fun `round trips SPANISH`() {
        val store = LanguageSettingsStore(context)

        store.save(SenseScanLanguage.SPANISH)

        assertEquals(SenseScanLanguage.SPANISH, store.load())
    }

    @Test
    fun `round trips SYSTEM after a different choice was saved`() {
        val store = LanguageSettingsStore(context)
        store.save(SenseScanLanguage.ENGLISH)

        store.save(SenseScanLanguage.SYSTEM)

        assertEquals(SenseScanLanguage.SYSTEM, store.load())
    }

    @Test
    fun `an unknown stored value falls back to SYSTEM instead of crashing`() {
        context.getSharedPreferences("language_settings", Context.MODE_PRIVATE)
            .edit().putString("language", "KLINGON").apply()

        assertEquals(SenseScanLanguage.SYSTEM, LanguageSettingsStore(context).load())
    }
}
