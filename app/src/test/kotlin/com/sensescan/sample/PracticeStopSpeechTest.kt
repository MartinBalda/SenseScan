package com.sensescan.sample

import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The practice screen has no stop-speech button, as on the iPhone:
 * every phrase is short, and leaving the screen still stops the voice.
 */
@RunWith(RobolectricTestRunner::class)
class PracticeStopSpeechTest {

    private fun View.buttons(): List<Button> = when (this) {
        is Button -> listOf(this)
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).buttons() }
        else -> emptyList()
    }

    private fun buttonLabels(): List<String> {
        val activity = Robolectric.buildActivity(PracticeActivity::class.java).setup().get()
        return activity.window.decorView.buttons().map { it.text.toString() }
    }

    @Test
    @Config(qualifiers = "en")
    fun `practice has no stop speech button in english`() {
        val labels = buttonLabels()

        assertTrue(labels.isNotEmpty(), "the practice screen has buttons")
        assertTrue("Stop speech" !in labels, "no «Stop speech» button among $labels")
    }

    @Test
    @Config(qualifiers = "es")
    fun `practice has no stop speech button in spanish`() {
        val labels = buttonLabels()

        assertTrue(labels.isNotEmpty(), "the practice screen has buttons")
        assertTrue("Detener voz" !in labels, "no «Detener voz» button among $labels")
    }

    @Test
    @Config(qualifiers = "en")
    fun `leaving the practice screen stops the voice`() {
        val controller = Robolectric.buildActivity(PracticeActivity::class.java).setup()
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance()
        shadowOf(tts).onInitListener.onInit(TextToSpeech.SUCCESS)
        controller.get().findViewById<Button>(R.id.speakSightedButton).performClick()

        controller.pause()

        assertTrue(shadowOf(tts).isStopped, "the voice is stopped when the screen is left")
    }
}
