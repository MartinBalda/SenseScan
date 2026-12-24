package com.sensescan.sample

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.feedback.audio.ToneRenderer
import com.sensescan.feedback.speech.SpeechRenderer
import com.sensescan.guidance.audio.AudioChannel
import com.sensescan.ui.SenseScanSettings
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * «Canal de audio»: the help explains the choice, the
 * volume note stays true with it, and the practice screen plays on the chosen channel too.
 */
@RunWith(RobolectricTestRunner::class)
class AudioChannelHelpTest {

    private val settings get() = SenseScanSettings(ApplicationProvider.getApplicationContext<Application>())

    @After
    fun tearDown() {
        settings.audioChannel = AudioChannel.ACCESSIBILITY
    }

    @Test
    @Config(qualifiers = "en")
    fun `the settings topic explains the audio channel in english`() {
        val text = topicText(GuideTopic.SETTINGS)

        assertTrue(
            text.contains(
                "Under \"Audio channel\", choose \"Accessibility\" (the default) or \"Media\": the phone volume that " +
                    "controls the guidance's voice and tones.",
            ),
            text,
        )
    }

    @Test
    @Config(qualifiers = "es")
    fun `the settings topic explains the audio channel in spanish`() {
        val text = topicText(GuideTopic.SETTINGS)

        assertTrue(
            text.contains(
                "En \"Canal de audio\", elige \"Accesibilidad\" (la opción predeterminada) o \"Multimedia\": el volumen " +
                    "del teléfono que controla la voz y los tonos de la guía.",
            ),
            text,
        )
    }

    @Test
    @Config(qualifiers = "en")
    fun `the settings topic names the screen reader in general, not TalkBack, in english`() {
        val text = topicText(GuideTopic.SETTINGS)

        assertTrue(
            text.contains(
                "\"Accessibility\" is the volume screen readers usually use; choose \"Media\" if yours speaks " +
                    "with the media volume. Vibration does not change.",
            ),
            text,
        )
    }

    @Test
    @Config(qualifiers = "es")
    fun `the settings topic names the screen reader in general, not TalkBack, in spanish`() {
        val text = topicText(GuideTopic.SETTINGS)

        assertTrue(
            text.contains(
                "\"Accesibilidad\" es el volumen que suelen usar los lectores de pantalla; elige \"Multimedia\" " +
                    "si el tuyo habla con el volumen multimedia. La vibración no cambia.",
            ),
            text,
        )
    }

    @Test
    @Config(qualifiers = "en")
    fun `the volume note names the media choice`() {
        val text = topicText(GuideTopic.CAMERA)

        assertTrue(text.contains("With TalkBack off, or with \"Media\" chosen in \"Audio channel\", the guidance follows the media volume."), text)
    }

    private inline fun <reified T> PracticeActivity.renderer(field: String): T =
        PracticeActivity::class.java.getDeclaredField(field).apply { isAccessible = true }.get(this) as T

    @Test
    fun `the practice screen plays on the chosen channel`() {
        settings.audioChannel = AudioChannel.MEDIA

        val activity = Robolectric.buildActivity(PracticeActivity::class.java).setup().get()

        assertEquals(AudioChannel.MEDIA, activity.renderer<SpeechRenderer>("speechRenderer").channel)
        assertEquals(AudioChannel.MEDIA, activity.renderer<ToneRenderer>("toneRenderer").channel)
    }

    @Test
    fun `the practice screen plays on accessibility by default`() {
        val activity = Robolectric.buildActivity(PracticeActivity::class.java).setup().get()

        assertEquals(AudioChannel.ACCESSIBILITY, activity.renderer<SpeechRenderer>("speechRenderer").channel)
        assertEquals(AudioChannel.ACCESSIBILITY, activity.renderer<ToneRenderer>("toneRenderer").channel)
    }
}
