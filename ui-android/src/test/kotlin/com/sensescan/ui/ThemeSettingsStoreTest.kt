package com.sensescan.ui

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** [ThemeSettingsStore]: default, round trip and the unknown-stored-value fallback. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeSettingsStoreTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `defaults to SYSTEM when nothing was ever saved`() {
        assertEquals(SenseScanTheme.SYSTEM, ThemeSettingsStore(context).load())
    }

    @Test
    fun `round trips every choice`() {
        val store = ThemeSettingsStore(context)
        for (theme in SenseScanTheme.entries) {
            store.save(theme)
            assertEquals(theme, store.load())
        }
    }

    @Test
    fun `an unknown stored value falls back to SYSTEM instead of crashing`() {
        context.getSharedPreferences("theme_settings", Context.MODE_PRIVATE)
            .edit().putString("theme", "SEPIA").apply()

        assertEquals(SenseScanTheme.SYSTEM, ThemeSettingsStore(context).load())
    }
}
