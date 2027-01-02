package com.sensescan.ui

import android.app.Application
import android.widget.RadioButton
import android.widget.RadioGroup
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/**
 * The settings screen's theme radio group maps each radio to its [SenseScanTheme], and
 * back, for every choice -- Light, System and Dark -- not only Dark (the theme review's
 * follow-up). These are guards written after the behaviour: they pass at once. They run on
 * Android 8.0, the oldest version SenseScan supports, where no other test opens a screen.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [26])
class ChannelSettingsThemeRadioTest(
    private val theme: SenseScanTheme,
    private val radioId: Int,
) {

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun themes(): List<Array<Any>> = listOf(
            arrayOf(SenseScanTheme.LIGHT, R.id.themeLightRadio),
            arrayOf(SenseScanTheme.SYSTEM, R.id.themeSystemRadio),
            arrayOf(SenseScanTheme.DARK, R.id.themeDarkRadio),
        )
    }

    private val store get() = ThemeSettingsStore(ApplicationProvider.getApplicationContext<Application>())

    @Test
    fun `choosing the radio saves its theme`() {
        // Start from a different stored theme, so a click that saves nothing is caught.
        store.save(SenseScanTheme.entries.first { it != theme })
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).setup().get()

        activity.findViewById<RadioButton>(radioId).performClick()

        assertEquals(theme, store.load())
    }

    @Test
    fun `the stored theme comes back as the checked radio`() {
        store.save(theme)

        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).setup().get()

        assertEquals(radioId, activity.findViewById<RadioGroup>(R.id.themeRadioGroup).checkedRadioButtonId)
    }
}
