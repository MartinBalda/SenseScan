package com.sensescan.feedback.speech

import android.app.Application
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.speech.SpeechEvent
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [SpeechRenderer]'s phrases ([SpeechRenderer.speak], [SpeechRenderer.speakTorchOn])
 * and its TTS language must follow the [Locale] SenseScan was told to use, not
 * `appContext.resources.configuration.locales[0]` -- which, on API 26-32, does not
 * reflect any in-app locale override (see this class's own top-level KDoc and).
 *
 * The app context here is fixed to English ("en-rUS") for every test, standing in for
 * an API 26-32 app context that never sees an in-app override; a locale explicitly
 * passed to [SpeechRenderer] must win over it regardless.
 *
 * [ShadowTextToSpeech] replaces the real engine: [TextToSpeech]'s own service-binding
 * code is shadowed out entirely (`initTts()` becomes a no-op returning success), so the
 * engine's [android.speech.tts.TextToSpeech.OnInitListener] never fires on its own --
 * each test resolves it manually before asserting, mirroring how the engine would
 * report back once actually connected.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS")
class SpeechRendererLocaleTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun readyRenderer(locale: Locale?): Pair<SpeechRenderer, ShadowTextToSpeech> {
        val renderer = SpeechRenderer(context, locale)
        shadowOf(Looper.getMainLooper()).idle()
        val shadowTts = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        shadowTts.onInitListener.onInit(TextToSpeech.SUCCESS)
        shadowOf(Looper.getMainLooper()).idle()
        return renderer to shadowTts
    }

    @Test
    fun `phrases follow a Spanish locale on an English application context`() {
        val (renderer, shadowTts) = readyRenderer(Locale.forLanguageTag("es"))

        renderer.speak(SpeechEvent.CODE_DECODED)

        assertEquals("Escaneado", shadowTts.lastSpokenText)
    }

    @Test
    fun `a null locale falls back to the application context's own -- today's behaviour`() {
        val (renderer, shadowTts) = readyRenderer(null)

        renderer.speak(SpeechEvent.CODE_DECODED)

        assertEquals("Scanned", shadowTts.lastSpokenText)
    }

    @Test
    fun `the TTS language follows a Spanish locale, not the English application context`() {
        val (_, shadowTts) = readyRenderer(Locale.forLanguageTag("es"))

        assertEquals("es", shadowTts.currentLanguage.language)
    }

    @Test
    fun `speakTorchOn also follows the given locale`() {
        val (renderer, shadowTts) = readyRenderer(Locale.forLanguageTag("es"))

        renderer.speakTorchOn()

        assertEquals("Linterna encendida", shadowTts.lastSpokenText)
    }

    @Test
    fun `speakVibrationOffWarning also follows the given locale`() {
        val (renderer, shadowTts) = readyRenderer(Locale.forLanguageTag("es"))

        renderer.speakVibrationOffWarning()

        assertEquals("La vibración está desactivada en los ajustes del teléfono.", shadowTts.lastSpokenText)
    }
}
