package com.sensescan.sample

import android.app.Application
import androidx.appcompat.app.AppCompatActivity
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * TalkBack announces a screen's window title when the screen opens. Entering Practice
 * announced only "Navigate up": the screen had no label of its own, so its window title was
 * the app name, and every label was resolved with the phone's language rather than the
 * in-app one. Each screen now sets its own title, in SenseScan's language.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class ScreenTitleOnEntryTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    /** Stores the language choice where the settings screen would: see LanguageSettingsStore. */
    private fun chooseLanguage(name: String) {
        context.getSharedPreferences("language_settings", 0).edit().putString("language", name).commit()
    }

    private fun titlesOfEveryScreen(): Map<String, String> = listOf(
        MainActivity::class.java,
        PracticeActivity::class.java,
        HelpActivity::class.java,
        GuideTopicActivity::class.java,
        FirstStepsActivity::class.java,
        AboutActivity::class.java,
    ).associate { screen: Class<out AppCompatActivity> ->
        screen.simpleName to buildScreen(screen).create().get().title.toString()
    }

    @Test
    fun `each screen announces its English name on an English phone`() {
        assertEquals(
            mapOf(
                "MainActivity" to "SenseScan",
                "PracticeActivity" to "Practice sounds and vibrations",
                "HelpActivity" to "How to use SenseScan",
                "GuideTopicActivity" to "Scanning with the camera",
                "FirstStepsActivity" to "First steps in SenseScan",
                "AboutActivity" to "About",
            ),
            titlesOfEveryScreen(),
        )
    }

    @Test
    fun `each screen announces its Spanish name when Spanish is chosen on an English phone`() {
        chooseLanguage("SPANISH")

        assertEquals(
            mapOf(
                "MainActivity" to "SenseScan",
                "PracticeActivity" to "Practicar sonidos y vibraciones",
                "HelpActivity" to "Cómo usar SenseScan",
                "GuideTopicActivity" to "Escanear con la cámara",
                "FirstStepsActivity" to "Primeros pasos en SenseScan",
                "AboutActivity" to "Acerca de",
            ),
            titlesOfEveryScreen(),
        )
    }

    @Test
    @Config(qualifiers = "es")
    fun `each screen announces its English name when English is chosen on a Spanish phone`() {
        chooseLanguage("ENGLISH")

        assertEquals(
            mapOf(
                "MainActivity" to "SenseScan",
                "PracticeActivity" to "Practice sounds and vibrations",
                "HelpActivity" to "How to use SenseScan",
                "GuideTopicActivity" to "Scanning with the camera",
                "FirstStepsActivity" to "First steps in SenseScan",
                "AboutActivity" to "About",
            ),
            titlesOfEveryScreen(),
        )
    }
}
