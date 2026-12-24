package com.sensescan.sample

import android.app.Application
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ApplicationProvider
import com.sensescan.ui.SenseScanLanguage
import com.sensescan.ui.SenseScanTheme
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * H7: both app screens opt in to SenseScan's theme and language choice, through
 * the same public :ui-android entry points every :ui-android screen uses. The choice is
 * persisted the way the settings screen does: through the stores' own preference files.
 * These are guards written after the behaviour (the opt-in already existed): they pass at
 * once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class ThemeAndLanguageOptInTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private val screens: List<Class<out AppCompatActivity>> = listOf(
        MainActivity::class.java,
        PracticeActivity::class.java,
    )

    /** Stores a theme choice exactly where ChannelSettingsActivity would: see ThemeSettingsStore. */
    private fun chooseTheme(theme: SenseScanTheme) {
        context.getSharedPreferences("theme_settings", 0).edit().putString("theme", theme.name).commit()
    }

    private fun chooseLanguage(language: SenseScanLanguage) {
        context.getSharedPreferences("language_settings", 0).edit().putString("language", language.name).commit()
    }

    @Test
    fun `each screen follows a chosen Dark theme`() {
        chooseTheme(SenseScanTheme.DARK)

        screens.forEach { screen ->
            val activity = Robolectric.buildActivity(screen).create().get()
            assertEquals(AppCompatDelegate.MODE_NIGHT_YES, activity.delegate.localNightMode, screen.simpleName)
        }
    }

    @Test
    fun `each screen follows a chosen Light theme`() {
        chooseTheme(SenseScanTheme.LIGHT)

        screens.forEach { screen ->
            val activity = Robolectric.buildActivity(screen).create().get()
            assertEquals(AppCompatDelegate.MODE_NIGHT_NO, activity.delegate.localNightMode, screen.simpleName)
        }
    }

    @Test
    fun `each screen follows the system by default`() {
        screens.forEach { screen ->
            val activity = Robolectric.buildActivity(screen).create().get()
            assertEquals(
                AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
                activity.delegate.localNightMode,
                screen.simpleName,
            )
        }
    }

    @Test
    fun `each screen shows Spanish when Spanish is chosen on an English phone`() {
        chooseLanguage(SenseScanLanguage.SPANISH)

        screens.forEach { screen ->
            val activity = Robolectric.buildActivity(screen).create().get()
            assertEquals(
                "Practicar sonidos y vibraciones",
                activity.getString(R.string.practice_button),
                screen.simpleName,
            )
        }
    }

    @Test
    fun `each screen recreates itself on resume once the theme choice changed`() {
        screens.forEach { screen ->
            chooseTheme(SenseScanTheme.SYSTEM)
            val controller = Robolectric.buildActivity(screen).setup()
            val before = controller.get()

            chooseTheme(SenseScanTheme.DARK)
            controller.pause().resume()
            shadowOf(Looper.getMainLooper()).idle()

            assertTrue(SenseScanTheme.isStale(SenseScanTheme.SYSTEM, before), screen.simpleName)
            assertTrue(before.isDestroyed, "${screen.simpleName} was recreated")
        }
    }
}
