package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [LookupSettingsStore]: off by default -- the feature's core safety rule ("nothing is
 * sent" until the user turns it on, acceptance criterion 1) -- and a plain round trip,
 * mirroring [LanguageSettingsStoreTest]'s own shape.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LookupSettingsStoreTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `defaults to off when nothing was ever saved`() {
        assertFalse(LookupSettingsStore(context).isEnabled())
    }

    @Test
    fun `round trips on`() {
        val store = LookupSettingsStore(context)

        store.setEnabled(true)

        assertTrue(store.isEnabled())
    }

    @Test
    fun `round trips back off`() {
        val store = LookupSettingsStore(context)
        store.setEnabled(true)

        store.setEnabled(false)

        assertFalse(store.isEnabled())
    }
}
