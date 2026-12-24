package com.sensescan.ui

import android.app.Application
import android.widget.RadioButton
import android.widget.RadioGroup
import androidx.test.core.app.ApplicationProvider
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.widget.Button
import com.sensescan.guidance.wording.GuideKeys
import com.sensescan.guidance.wording.SenseScanWording
import com.sensescan.guidance.wording.WordingLanguage
import org.robolectric.shadows.ShadowTextToSpeech
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

/**
 * Confirms `attachBaseContext(SenseScanLanguage.wrap(newBase))` actually takes effect on
 * a *started* `:ui-android` activity's own resources, under AppCompat 1.7.0 -- not just
 * on a bare [android.content.Context] (see [SenseScanLanguageWrapTest]) -- across an API
 * level below 33 and the newest one this app supports, per this task's own instruction:
 * AppCompat is known to sometimes reapply its own locale override in
 * `attachBaseContext`, which could in principle undo this override before the activity
 * actually starts. Robolectric's SDK 36/37 need Java 21 (this toolchain is 17), so the
 * "newest supported" level tested here is 35, not 36.
 */
@RunWith(RobolectricTestRunner::class)
class SenseScanLanguageActivityTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun choose(language: SenseScanLanguage) {
        LanguageSettingsStore(context).save(language)
    }

    @Test
    @Config(sdk = [30], qualifiers = "en-rUS")
    fun `ChannelSettingsActivity resolves Spanish strings when SPANISH is chosen on an English phone (sdk 30)`() {
        choose(SenseScanLanguage.SPANISH)

        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertEquals("Configuración", activity.getString(R.string.sensescan_channel_settings_title))
    }

    @Test
    @Config(sdk = [35], qualifiers = "es-rES")
    fun `ChannelSettingsActivity resolves English strings when ENGLISH is chosen on a Spanish phone (sdk 35)`() {
        choose(SenseScanLanguage.ENGLISH)

        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertEquals("Settings", activity.getString(R.string.sensescan_channel_settings_title))
    }

    @Test
    @Config(sdk = [35], qualifiers = "en-rUS")
    fun `ChannelSettingsActivity keeps English strings for SYSTEM on an English phone -- today's behaviour`() {
        choose(SenseScanLanguage.SYSTEM)

        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertEquals("Settings", activity.getString(R.string.sensescan_channel_settings_title))
    }

    @Test
    @Config(sdk = [30], qualifiers = "en-rUS")
    fun `ScanActivity resolves Spanish strings when SPANISH is chosen on an English phone (sdk 30)`() {
        choose(SenseScanLanguage.SPANISH)

        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().get()

        assertEquals("Sonidos", activity.getString(R.string.sensescan_sounds_switch))
    }

    @Test
    @Config(sdk = [35], qualifiers = "es-rES")
    fun `ScanActivity resolves English strings when ENGLISH is chosen on a Spanish phone (sdk 35)`() {
        choose(SenseScanLanguage.ENGLISH)

        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().get()

        assertEquals("Sounds", activity.getString(R.string.sensescan_sounds_switch))
    }

    @Test
    @Config(sdk = [35], qualifiers = "en-rUS")
    fun `the settings screen shows a Language section with the three choices, own-language labelled`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        val group = activity.findViewById<RadioGroup>(R.id.languageRadioGroup)
        assertEquals(3, group.childCount)
        assertEquals("System language", activity.findViewById<RadioButton>(R.id.languageSystemRadio).text)
        assertEquals("English", activity.findViewById<RadioButton>(R.id.languageEnglishRadio).text)
        assertEquals("Español", activity.findViewById<RadioButton>(R.id.languageSpanishRadio).text)
    }

    @Test
    @Config(sdk = [35], qualifiers = "en-rUS")
    fun `choosing Spanish on the settings screen persists it`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().start().resume().get()

        activity.findViewById<RadioButton>(R.id.languageSpanishRadio).performClick()

        assertEquals(SenseScanLanguage.SPANISH, LanguageSettingsStore(context).load())
    }

    /**
     * The review's suggestion: a real, activity-level check
     * that [ScanActivity] actually recreates -- not just that [SenseScanLanguage.isStale]
     * returns true in isolation ([SenseScanLanguageStalenessTest]). Drives the same
     * pause-then-resume cycle a return from [ChannelSettingsActivity] causes, through a
     * single [org.robolectric.android.controller.ActivityController] whose `get()` swaps
     * to a genuinely new instance once [ScanActivity.onResume] calls
     * [android.app.Activity.recreate] -- Robolectric performs a real destroy/recreate
     * cycle for it, the same mechanism `recreate()` uses on a device. `recreate()` itself
     * only posts the relaunch to the main looper rather than running it inline, so
     * `shadowOf(Looper.getMainLooper()).idle()` after `resume()` is what actually lets it
     * run before this test inspects `controller.get()`.
     */
    @Test
    @Config(sdk = [35], qualifiers = "en-rUS")
    fun `ScanActivity recreates with the new language once resumed after a change made while it was paused`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java)
        val original = controller.create().start().resume().get()
        assertEquals("Sounds", original.getString(R.string.sensescan_sounds_switch))

        controller.pause()
        choose(SenseScanLanguage.SPANISH)
        controller.resume()
        shadowOf(Looper.getMainLooper()).idle()

        val afterResume = controller.get()
        assertNotSame(original, afterResume)
        assertEquals("Sonidos", afterResume.getString(R.string.sensescan_sounds_switch))
    }

    @Test
    @Config(sdk = [35], qualifiers = "en-rUS")
    fun `ScanActivity does not recreate when resumed with the language unchanged`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java)
        val original = controller.create().start().resume().get()

        controller.pause()
        controller.resume()
        shadowOf(Looper.getMainLooper()).idle()

        assertSame(original, controller.get())
    }

    // The voice is built from each screen's own locale: dropping that argument would
    // leave the phrases and the TTS language in the phone's language, and every
    // string-only test above would still pass.
    @Config(sdk = [30, 35], qualifiers = "en-rUS")
    @Test
    fun `the settings screen's voice speaks the chosen language, not the phone's`() {
        choose(SenseScanLanguage.SPANISH)
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().start().resume().get()
        val tts = requireNotNull(ShadowTextToSpeech.getLastTextToSpeechInstance())
        shadowOf(tts).onInitListener.onInit(TextToSpeech.SUCCESS)

        activity.findViewById<Button>(R.id.testVoiceButton).performClick()

        // The sample in the language each context's resources resolve to.
        fun sample(language: String) = SenseScanWording.catalog.text(
            GuideKeys.voiceSample,
            WordingLanguage.fromLanguageTag(language),
        )
        assertEquals("es", shadowOf(tts).currentLanguage.language)
        assertEquals(sample(activity.getString(R.string.sensescan_speech_language)), shadowOf(tts).lastSpokenText)
        assertNotEquals(sample(context.getString(R.string.sensescan_speech_language)), shadowOf(tts).lastSpokenText)
    }
}
