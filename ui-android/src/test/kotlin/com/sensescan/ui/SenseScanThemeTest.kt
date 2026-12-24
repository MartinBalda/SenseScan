package com.sensescan.ui

import android.app.Activity
import android.app.Application
import android.content.res.Configuration
import android.os.Looper
import android.widget.RadioButton
import android.widget.RadioGroup
import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * [SenseScanTheme] applied per activity under AppCompat 1.7.0 (SDK 30 and 35): the
 * resolved night resources follow the choice, "System" is unchanged, the host app's
 * default night mode is never touched, staleness recreates once, and the theme
 * combines with the language choice.
 */
@RunWith(RobolectricTestRunner::class)
class SenseScanThemeTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun choose(theme: SenseScanTheme) = ThemeSettingsStore(context).save(theme)

    private fun isNight(activity: Activity): Boolean =
        activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES

    private fun accent(activity: Activity): Int = activity.getColor(R.color.sensescan_color_accent)

    private val dayAccent = 0xFFA84E00.toInt()
    private val nightAccent = 0xFFFFB74D.toInt()

    @Test
    @Config(sdk = [30, 35], qualifiers = "notnight")
    fun `DARK resolves night resources on a light phone`() {
        choose(SenseScanTheme.DARK)

        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertTrue(isNight(activity))
        assertEquals(nightAccent, accent(activity))
    }

    @Test
    @Config(sdk = [30, 35], qualifiers = "night")
    fun `LIGHT resolves day resources on a dark phone`() {
        choose(SenseScanTheme.LIGHT)

        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertFalse(isNight(activity))
        assertEquals(dayAccent, accent(activity))
    }

    @Test
    @Config(sdk = [30, 35], qualifiers = "night")
    fun `SYSTEM follows a dark phone`() {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().get()

        assertEquals(nightAccent, accent(activity))
    }

    @Test
    @Config(sdk = [30, 35], qualifiers = "notnight")
    fun `SYSTEM follows a light phone`() {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().get()

        assertEquals(dayAccent, accent(activity))
    }

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun `every SenseScan screen applies the choice`() {
        choose(SenseScanTheme.DARK)

        assertEquals(nightAccent, accent(Robolectric.buildActivity(ScanActivity::class.java).create().get()))
        // ImageScanActivity builds an ML Kit client in onCreate, which needs the context initialised.
        Class.forName("com.google.mlkit.common.sdkinternal.MlKitContext")
            .getMethod("initializeIfNeeded", android.content.Context::class.java).invoke(null, context)
        assertEquals(nightAccent, accent(Robolectric.buildActivity(ImageScanActivity::class.java).create().get()))
    }

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun `choosing DARK never changes the host app default night mode`() {
        val before = AppCompatDelegate.getDefaultNightMode()
        choose(SenseScanTheme.DARK)

        Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertEquals(before, AppCompatDelegate.getDefaultNightMode())
    }

    @Test
    @Config(sdk = [30, 35], qualifiers = "en-rUS-notnight")
    fun `SPANISH and DARK apply together`() {
        LanguageSettingsStore(context).save(SenseScanLanguage.SPANISH)
        choose(SenseScanTheme.DARK)

        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertEquals("Configuración", activity.getString(R.string.sensescan_channel_settings_title))
        assertEquals(nightAccent, accent(activity))
    }

    @Test
    @Config(sdk = [35])
    fun `isStale is false until the stored choice differs from the applied one`() {
        assertFalse(SenseScanTheme.isStale(SenseScanTheme.SYSTEM, context))

        choose(SenseScanTheme.DARK)

        assertTrue(SenseScanTheme.isStale(SenseScanTheme.SYSTEM, context))
        assertFalse(SenseScanTheme.isStale(SenseScanTheme.DARK, context))
    }

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun `ScanActivity recreates with the new theme once resumed after a change made while paused`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java)
        val original = controller.create().start().resume().get()
        assertEquals(dayAccent, accent(original))

        controller.pause()
        choose(SenseScanTheme.DARK)
        controller.resume()
        shadowOf(Looper.getMainLooper()).idle()

        val afterResume = controller.get()
        assertNotSame(original, afterResume)
        assertEquals(nightAccent, accent(afterResume))
    }

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun `ScanActivity does not recreate when resumed with the theme unchanged`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java)
        val original = controller.create().start().resume().get()

        controller.pause()
        controller.resume()
        shadowOf(Looper.getMainLooper()).idle()

        assertSame(original, controller.get())
    }

    @Test
    @Config(sdk = [35], qualifiers = "en-rUS")
    fun `the settings screen shows a labelled Theme section with the three choices`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        val group = activity.findViewById<RadioGroup>(R.id.themeRadioGroup)
        assertEquals(3, group.childCount)
        assertEquals("Theme", group.contentDescription)
        assertEquals("System", activity.findViewById<RadioButton>(R.id.themeSystemRadio).text)
        assertEquals("Dark", activity.findViewById<RadioButton>(R.id.themeDarkRadio).text)
        assertEquals("Light", activity.findViewById<RadioButton>(R.id.themeLightRadio).text)
        assertTrue(activity.findViewById<RadioButton>(R.id.themeSystemRadio).isChecked)
    }

    @Test
    @Config(sdk = [35], qualifiers = "es-rES")
    fun `the Theme section reads in Spanish`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertEquals("Tema", activity.findViewById<RadioGroup>(R.id.themeRadioGroup).contentDescription)
        assertEquals("Oscuro", activity.findViewById<RadioButton>(R.id.themeDarkRadio).text)
        assertEquals("Claro", activity.findViewById<RadioButton>(R.id.themeLightRadio).text)
    }

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun `choosing Dark on the settings screen persists it and recreates the screen in the new theme`() {
        val controller = Robolectric.buildActivity(ChannelSettingsActivity::class.java)
        val original = controller.create().start().resume().get()

        original.findViewById<RadioButton>(R.id.themeDarkRadio).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(SenseScanTheme.DARK, ThemeSettingsStore(context).load())
        val recreated = controller.get()
        assertNotSame(original, recreated)
        assertEquals(nightAccent, accent(recreated))
        assertTrue(recreated.findViewById<RadioButton>(R.id.themeDarkRadio).isChecked)
    }
}
