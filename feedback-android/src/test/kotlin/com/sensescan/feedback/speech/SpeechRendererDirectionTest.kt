package com.sensescan.feedback.speech

import android.app.Application
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.speech.VoiceDirection
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [SpeechRenderer.speakDirection] says the short word by default and, for the first
 * direction of a scan, a full phrase that names the phone, so a tester knows it is the
 * phone that moves and not the product.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS")
class SpeechRendererDirectionTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun readyRenderer(locale: Locale): Pair<SpeechRenderer, ShadowTextToSpeech> {
        val renderer = SpeechRenderer(context, locale)
        shadowOf(Looper.getMainLooper()).idle()
        val shadowTts = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        shadowTts.onInitListener.onInit(TextToSpeech.SUCCESS)
        shadowOf(Looper.getMainLooper()).idle()
        return renderer to shadowTts
    }

    private fun spoken(locale: String, direction: VoiceDirection, namesPhone: Boolean? = null): String? {
        val (renderer, shadowTts) = readyRenderer(Locale.forLanguageTag(locale))
        if (namesPhone == null) renderer.speakDirection(direction) else renderer.speakDirection(direction, namesPhone)
        return shadowTts.lastSpokenText
    }

    @Test
    fun `the short word is the default in English`() {
        assertEquals("Left", spoken("en", VoiceDirection.LEFT))
        assertEquals("Closer", spoken("en", VoiceDirection.CLOSER, namesPhone = false))
    }

    @Test
    fun `the first direction names the phone in English`() {
        val expected = mapOf(
            VoiceDirection.LEFT to "Move the phone left",
            VoiceDirection.RIGHT to "Move the phone right",
            VoiceDirection.UP to "Move the phone up",
            VoiceDirection.DOWN to "Move the phone down",
            VoiceDirection.CLOSER to "Move the phone closer",
        )
        expected.forEach { (direction, text) -> assertEquals(text, spoken("en", direction, namesPhone = true)) }
    }

    @Test
    fun `the short word is the default in Spanish`() {
        assertEquals("Izquierda", spoken("es", VoiceDirection.LEFT))
        assertEquals("Más cerca", spoken("es", VoiceDirection.CLOSER, namesPhone = false))
    }

    @Test
    fun `the first direction names the phone in Spanish`() {
        val expected = mapOf(
            VoiceDirection.LEFT to "Mueve el teléfono a la izquierda",
            VoiceDirection.RIGHT to "Mueve el teléfono a la derecha",
            VoiceDirection.UP to "Mueve el teléfono hacia arriba",
            VoiceDirection.DOWN to "Mueve el teléfono hacia abajo",
            VoiceDirection.CLOSER to "Acerca el teléfono",
        )
        expected.forEach { (direction, text) -> assertEquals(text, spoken("es", direction, namesPhone = true)) }
    }
}
