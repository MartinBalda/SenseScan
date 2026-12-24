package com.sensescan.feedback.audio

import android.app.Application
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import com.sensescan.feedback.speech.SpeechRenderer
import com.sensescan.guidance.audio.AudioChannel
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The guidance's own voice and tones play on the channel the user chose: the
 * accessibility channel by default, as before, or the media channel for a screen reader
 * that speaks on the media volume.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AudioChannelTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `tones play on the accessibility channel by default`() {
        val attributes = ToneRenderer().audioAttributes()

        assertEquals(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, attributes.usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SONIFICATION, attributes.contentType)
    }

    @Test
    fun `tones play on the media channel when chosen`() {
        val renderer = ToneRenderer()

        renderer.channel = AudioChannel.MEDIA

        assertEquals(AudioAttributes.USAGE_MEDIA, renderer.audioAttributes().usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SONIFICATION, renderer.audioAttributes().contentType)
    }

    @Test
    fun `speech plays on the accessibility channel by default`() {
        val renderer = SpeechRenderer(context)

        assertEquals(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, renderer.audioAttributes().usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SPEECH, renderer.audioAttributes().contentType)
    }

    @Test
    fun `speech plays on the media channel when chosen before the engine is ready`() {
        val renderer = SpeechRenderer(context)
        renderer.setChannel(AudioChannel.MEDIA)

        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)

        assertEquals(AudioAttributes.USAGE_MEDIA, renderer.audioAttributes().usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SPEECH, renderer.audioAttributes().contentType)
    }

    @Test
    fun `speech goes back to the accessibility channel on a ready engine`() {
        val renderer = SpeechRenderer(context)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        renderer.setChannel(AudioChannel.MEDIA)

        renderer.setChannel(AudioChannel.ACCESSIBILITY)

        assertEquals(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, renderer.audioAttributes().usage)
    }
}
