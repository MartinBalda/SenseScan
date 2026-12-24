package com.sensescan.feedback.speech

import android.app.Application
import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.speech.SpeechSettings
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A voice's engine travels with it. The renderer
 * speaks with the chosen engine, keeps the default engine for a voice stored without
 * one, and opens the other engines only to list their voices.
 *
 * [ShadowTextToSpeech] does not model engines, so [FakeEngines] records which engine
 * each instance was created for and answers the engine list itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es-rUS")
class SpeechRendererEngineTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private class FakeEngines : TtsEngines {
        val created = mutableListOf<Pair<String?, TextToSpeech>>()

        /** Engines created from now on are lost: their process died, so `speak` fails. */
        var loseNewEngines = false

        override fun create(context: Context, engine: String?, listener: TextToSpeech.OnInitListener): TextToSpeech =
            LosableTts(context, listener, engine).also {
                it.lost = loseNewEngines
                created += engine to it
            }

        override fun engines(tts: TextToSpeech): List<TextToSpeech.EngineInfo> = listOf(
            info(SAMSUNG, "Samsung TTS"),
            info(GOOGLE, "Servicios de voz de Google"),
        )

        override fun defaultEngine(tts: TextToSpeech): String = SAMSUNG

        private fun info(name: String, label: String) = TextToSpeech.EngineInfo().apply {
            this.name = name
            this.label = label
        }
    }

    /** A bound engine whose process can die, as Phonon's did on the A21s. */
    private class LosableTts(context: Context, listener: TextToSpeech.OnInitListener, engine: String?) :
        TextToSpeech(context, listener, engine) {
        var lost = false

        /** A live engine that turns down a request, as one does for text over its input limit. */
        var refuses = false

        override fun speak(text: CharSequence?, queueMode: Int, params: android.os.Bundle?, utteranceId: String?): Int =
            if (lost || refuses) TextToSpeech.ERROR else super.speak(text, queueMode, params, utteranceId)

        // A dead engine's binder answers nothing: Phonon's voices were gone after its crash.
        override fun getVoices(): MutableSet<Voice>? = if (lost) null else super.getVoices()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun resolve(tts: TextToSpeech, result: Int = TextToSpeech.SUCCESS) {
        shadowOf(tts).onInitListener.onInit(result)
        idle()
    }

    private fun readyRenderer(engines: FakeEngines): SpeechRenderer {
        val renderer = SpeechRenderer(context, Locale.forLanguageTag("es-US"), {}, engines)
        idle()
        resolve(engines.created.last().second)
        return renderer
    }

    @Test
    fun `the renderer starts on the default engine`() {
        val engines = FakeEngines()

        readyRenderer(engines)

        assertEquals(listOf<String?>(null), engines.created.map { it.first })
    }

    @Test
    fun `a voice from another engine restarts speech on that engine with that voice`() {
        val google = Voice("es-us-x-sfb-local", Locale.forLanguageTag("es-US"), 400, 200, false, emptySet())
        ShadowTextToSpeech.addVoice(google)
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)
        val first = engines.created.single().second

        renderer.apply(SpeechSettings().withVoice(google.name, engine = GOOGLE))

        assertEquals(GOOGLE, engines.created.last().first)
        assertTrue(shadowOf(first).isShutdown)
        assertEquals(SpeechStatus.INITIALIZING, renderer.status)

        val second = engines.created.last().second
        resolve(second)

        assertEquals(SpeechStatus.READY, renderer.status)
        assertEquals(google, shadowOf(second).currentVoice)
        renderer.speakSample()
        assertTrue(shadowOf(second).lastSpokenText.isNotEmpty())
    }

    @Test
    fun `a stored voice of another language is not used, the app's language is`() {
        val english = Voice("en-US-SMTf00", Locale("eng", "USA"), 400, 200, false, emptySet())
        ShadowTextToSpeech.addVoice(english)
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)

        renderer.apply(SpeechSettings().withVoice(english.name))

        val shadow = shadowOf(engines.created.last().second)
        assertTrue(shadow.currentVoice != english, "voice: ${shadow.currentVoice}")
        assertEquals("es", shadow.currentLanguage.language)
    }

    @Test
    fun `a stored voice of the app's language is used, also with three-letter codes`() {
        val mexico = Voice("es-MX-SMTf00", Locale("spa", "MEX"), 400, 200, false, emptySet())
        ShadowTextToSpeech.addVoice(mexico)
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)

        renderer.apply(SpeechSettings().withVoice(mexico.name))

        assertEquals(mexico, shadowOf(engines.created.last().second).currentVoice)
    }

    @Test
    fun `settings on the same engine do not restart it`() {
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)

        renderer.apply(SpeechSettings().faster())
        renderer.apply(SpeechSettings().withVoice("voice-a"))

        assertEquals(1, engines.created.size)
        assertEquals(SpeechStatus.READY, renderer.status)
    }

    @Test
    fun `the system default voice returns to the default engine`() {
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)
        renderer.apply(SpeechSettings().withVoice("g", engine = GOOGLE))
        resolve(engines.created.last().second)

        renderer.apply(SpeechSettings().withVoice(null))

        assertEquals(listOf(null, GOOGLE, null), engines.created.map { it.first })
    }

    @Test
    fun `the voice list holds every engine's voices and shuts the other engines down`() {
        ShadowTextToSpeech.addVoice(Voice("v", Locale.forLanguageTag("es-US"), 400, 200, false, emptySet()))
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)
        var listed: List<EngineVoice>? = null

        renderer.loadAllVoices { listed = it }
        val probe = engines.created.last()
        assertEquals(GOOGLE, probe.first)
        resolve(probe.second)

        assertEquals(
            listOf(SAMSUNG to "Samsung TTS", GOOGLE to "Servicios de voz de Google"),
            listed!!.map { it.engine to it.engineLabel },
        )
        assertTrue(shadowOf(probe.second).isShutdown)
        assertTrue(!shadowOf(engines.created.first().second).isShutdown)
    }

    @Test
    fun `an engine that never answers does not hold the list back`() {
        ShadowTextToSpeech.addVoice(Voice("v", Locale.forLanguageTag("es-US"), 400, 200, false, emptySet()))
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)
        var listed: List<EngineVoice>? = null

        renderer.loadAllVoices { listed = it }
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(10))

        assertEquals(listOf(SAMSUNG), listed!!.map { it.engine })
        assertTrue(shadowOf(engines.created.last().second).isShutdown)
    }

    @Test
    fun `a voice of the default engine named by its engine does not restart it`() {
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)

        renderer.apply(SpeechSettings().withVoice("s", engine = SAMSUNG))
        renderer.apply(SpeechSettings().withVoice(null))

        assertEquals(listOf<String?>(null), engines.created.map { it.first })
        assertEquals(SpeechStatus.READY, renderer.status)
    }

    /** The id the renderer gave its last utterance, and its progress listener. */
    private fun lastUtterance(tts: TextToSpeech) =
        ShadowTextToSpeech.getLastParams()!!.getString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID)!! to
            shadowOf(tts).utteranceProgressListener

    @Test
    fun `a sample cut by another app speaking is asked for again`() {
        // TalkBack on the same Samsung engine cuts the sample when it says «seleccionado».
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)
        val tts = engines.created.last().second

        renderer.speakSample()
        val (id, listener) = lastUtterance(tts)
        listener.onStop(id, true)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))

        assertEquals(2, shadowOf(tts).spokenTextList.size)
    }

    @Test
    fun `a sample the app stops itself is not asked for again`() {
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)
        val tts = engines.created.last().second

        renderer.speakSample()
        val (id, listener) = lastUtterance(tts)
        renderer.stop()
        listener.onStop(id, true)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))

        assertEquals(1, shadowOf(tts).spokenTextList.size)
    }

    @Test
    fun `held engines stay bound until released`() {
        // A bound engine keeps its voices loaded, so switching to it does not start it cold.
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)

        renderer.holdEngines()
        val held = engines.created.drop(1)
        renderer.releaseEngines()

        assertEquals(listOf<String?>(SAMSUNG, GOOGLE), held.map { it.first })
        assertTrue(held.all { shadowOf(it.second).isShutdown })
    }

    @Test
    fun `a sample on an engine that died starts it again and plays`() {
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)
        renderer.apply(SpeechSettings().withVoice("phonon-a", PHONON))
        resolve(engines.created.last().second)
        (engines.created.last().second as LosableTts).lost = true

        renderer.speakSample()
        val restarted = engines.created.last()
        resolve(restarted.second)

        assertEquals(listOf<String?>(null, PHONON, PHONON), engines.created.map { it.first })
        assertEquals(1, shadowOf(restarted.second).spokenTextList.size, "the sample plays on the restarted engine")
    }

    @Test
    fun `an engine that dies again is not restarted in a loop`() {
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)
        renderer.apply(SpeechSettings().withVoice("phonon-a", PHONON))
        resolve(engines.created.last().second)
        (engines.created.last().second as LosableTts).lost = true
        engines.loseNewEngines = true

        renderer.speakSample()
        resolve(engines.created.last().second)

        assertEquals(3, engines.created.size, "one restart, then the renderer stops trying")
    }

    @Test
    fun `other speech on an engine that died starts it again for the next phrase`() {
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)
        (engines.created.last().second as LosableTts).lost = true

        renderer.speakText("hola")
        resolve(engines.created.last().second)
        renderer.speakText("hola")

        assertEquals(listOf<String?>(null, null), engines.created.map { it.first })
        assertEquals(listOf("hola"), shadowOf(engines.created.last().second).spokenTextList.map { it.toString() })
    }

    @Test
    fun `a phrase a live engine turns down does not restart it`() {
        // Speak also fails on a healthy engine, for text over its limit.
        ShadowTextToSpeech.addVoice(Voice("es-us-a", Locale.forLanguageTag("es-US"), 400, 200, false, emptySet()))
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)
        (engines.created.last().second as LosableTts).refuses = true

        renderer.speakText("x".repeat(5000))

        assertEquals(1, engines.created.size, "the engine keeps running")
        assertTrue(renderer.isReady)
    }

    @Test
    fun `a sample that ends in an engine error is asked for again`() {
        // onError retries the sample the same way an interruption does.
        val engines = FakeEngines()
        val renderer = readyRenderer(engines)
        val tts = engines.created.last().second

        renderer.speakSample()
        val (id, listener) = lastUtterance(tts)
        listener.onError(id, TextToSpeech.ERROR_SYNTHESIS)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))

        assertEquals(2, shadowOf(tts).spokenTextList.size)
    }

    private companion object {
        const val PHONON = "io.github.zwiebelrostbraten.phonontts"
        const val SAMSUNG = "com.samsung.SMT"
        const val GOOGLE = "com.google.android.tts"
    }
}
