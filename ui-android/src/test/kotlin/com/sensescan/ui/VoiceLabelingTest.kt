package com.sensescan.ui

import android.speech.tts.Voice
import com.sensescan.feedback.speech.EngineVoice
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * One voice list across every installed engine. With
 * one engine the labels are exactly today's; with more, the engine's name goes last.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VoiceLabelingTest {

    private val spanish = Locale.forLanguageTag("es")
    private val usSpanish = Locale.forLanguageTag("es-US")
    private val network = " (requiere internet)"

    private fun voice(name: String, locale: Locale, needsNetwork: Boolean = false) =
        Voice(name, locale, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, needsNetwork, emptySet())

    private fun google(voice: Voice) = EngineVoice("com.google.android.tts", "Servicios de voz de Google", voice)

    private fun samsung(voice: Voice) = EngineVoice("com.samsung.SMT", "Samsung TTS", voice)

    private fun phonon(voice: Voice) = EngineVoice("io.github.zwiebelrostbraten.phonontts", "Phonon TTS Community", voice)

    /** Voice names as Phonon reports them on the A21s, hash shortened. */
    private fun phononName(model: String, person: String) = "phonon-40m-$model:es:Gradium_${person}_edd14cc89944ec7a9b1a"

    @Test
    fun `one engine keeps today's labels, without the engine name`() {
        val voices = listOf(google(voice("a", usSpanish)), google(voice("b", usSpanish)), google(voice("c", usSpanish, needsNetwork = true)))

        val labels = VoiceLabeling.labels(voices, spanish, network)

        assertEquals(
            listOf("español (Estados Unidos) 1", "español (Estados Unidos) 2", "español (Estados Unidos) 3 (requiere internet)"),
            labels,
        )
    }

    @Test
    fun `two engines put the engine name last and count each engine's voices on their own`() {
        val voices = listOf(
            google(voice("g1", usSpanish)),
            google(voice("g2", usSpanish, needsNetwork = true)),
            samsung(voice("s1", usSpanish)),
        )

        val labels = VoiceLabeling.labels(voices, spanish, network)

        assertEquals(
            listOf(
                "español (Estados Unidos) 1, Servicios de voz de Google",
                "español (Estados Unidos) 2 (requiere internet), Servicios de voz de Google",
                "español (Estados Unidos), Samsung TTS",
            ),
            labels,
        )
    }

    @Test
    fun `only voices in SenseScan's language are offered, from every country`() {
        val voices = listOf(
            google(voice("en", Locale.forLanguageTag("en-US"))),
            google(voice("us", usSpanish)),
            samsung(voice("es", Locale.forLanguageTag("es-ES"))),
            samsung(voice("fr", Locale.forLanguageTag("fr-FR"))),
        )

        val offered = VoiceLabeling.offered(voices, spanish)

        assertEquals(listOf("us", "es"), offered.map { it.voice.name })
    }

    @Test
    fun `a voice with three-letter codes, as Samsung's engine reports them, is offered and named like the others`() {
        val samsungMexico = samsung(voice("SMTf00", Locale("spa", "MEX")))
        val voices = listOf(google(voice("g", usSpanish)), samsungMexico)

        val offered = VoiceLabeling.offered(voices, spanish)
        val labels = VoiceLabeling.labels(VoiceLabeling.sorted(offered, spanish), spanish, network)

        assertEquals(listOf("g", "SMTf00"), VoiceLabeling.sorted(offered, spanish).map { it.voice.name })
        assertEquals(listOf("español (Estados Unidos), Servicios de voz de Google", "español (México), Samsung TTS"), labels)
    }

    @Test
    fun `a known engine gets SenseScan's short name, an unknown one keeps Android's`() {
        val other = EngineVoice("org.example.tts", "Example TTS", voice("o", usSpanish))
        val voices = listOf(google(voice("g", usSpanish)), samsung(voice("s", usSpanish)), other)
        val names = mapOf("com.google.android.tts" to "Google", "com.samsung.SMT" to "Samsung")

        val labels = VoiceLabeling.labels(voices, spanish, network, names)

        assertEquals(
            listOf("español (Estados Unidos), Google", "español (Estados Unidos), Samsung", "español (Estados Unidos), Example TTS"),
            labels,
        )
    }

    @Test
    fun `voices that need internet are not offered`() {
        val voices = listOf(
            google(voice("local", usSpanish)),
            google(voice("network", usSpanish, needsNetwork = true)),
        )

        val offered = VoiceLabeling.offered(voices, spanish)

        assertEquals(listOf("local"), offered.map { it.voice.name })
    }

    @Test
    fun `the UI language comes first, then the locale name, then the engine name`() {
        val english = Locale.forLanguageTag("en-US")
        val voices = listOf(
            google(voice("en", english)),
            samsung(voice("s", usSpanish)),
            google(voice("g", usSpanish)),
        )

        val sorted = VoiceLabeling.sorted(voices, spanish)

        assertEquals(listOf("s", "g", "en"), sorted.map { it.voice.name })
    }

    @Test
    fun `a voice the engine gives a person's name is listed by that name first`() {
        val voices = listOf(
            phonon(voice(phononName("multilingual", "Alba"), spanish)),
            phonon(voice(phononName("multilingual", "Iker"), spanish)),
            google(voice("es-us-x-esc-local", usSpanish)),
        )

        val labels = VoiceLabeling.labels(VoiceLabeling.sorted(voices, spanish), spanish, network)

        assertEquals(
            listOf("Alba, español, Phonon TTS Community", "Iker, español, Phonon TTS Community", "español (Estados Unidos), Servicios de voz de Google"),
            labels,
        )
    }

    @Test
    fun `two voices of one engine with the same name are numbered`() {
        val voices = listOf(
            phonon(voice(phononName("multilingual", "Jimena"), spanish)),
            phonon(voice(phononName("es", "Jimena"), spanish)),
        )

        assertEquals(listOf("Jimena 1, español", "Jimena 2, español"), VoiceLabeling.labels(voices, spanish, network))
    }

    @Test
    fun `voice names made of codes are not taken for a person's name`() {
        val voices = listOf(
            google(voice("es-US-language", usSpanish)),
            google(voice("es-us-x-esc-local", usSpanish)),
            samsung(voice("es-US-SMTf00", usSpanish)),
        )

        assertEquals(
            listOf(
                "español (Estados Unidos) 1, Servicios de voz de Google",
                "español (Estados Unidos) 2, Servicios de voz de Google",
                "español (Estados Unidos), Samsung TTS",
            ),
            VoiceLabeling.labels(voices, spanish, network),
        )
    }
}
