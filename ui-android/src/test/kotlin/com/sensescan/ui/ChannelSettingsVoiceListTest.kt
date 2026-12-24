package com.sensescan.ui

import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowTextToSpeech
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.speech.SpeechSettings
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A voice dialog opened
 * before the speech engine is ready must not leave the voice list empty for the rest of
 * the screen's life. Once the engine is ready, the next dialog lists its voices.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es-rUS")
class ChannelSettingsVoiceListTest {

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun openVoiceDialog(activity: ChannelSettingsActivity): AlertDialog {
        activity.findViewById<Button>(R.id.voiceButton).performClick()
        idle()
        return ShadowDialog.getLatestDialog() as AlertDialog
    }

    @Test
    fun `a dialog opened before the engine is ready does not hide the voices afterwards`() {
        ShadowTextToSpeech.addVoice(Voice("es-us-a", Locale.forLanguageTag("es-US"), 400, 200, false, emptySet()))
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).setup().get()
        idle()

        val early = openVoiceDialog(activity)
        assertEquals(1, early.listView.adapter.count)
        early.dismiss()
        idle()

        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()

        assertEquals(2, openVoiceDialog(activity).listView.adapter.count)
    }

    @Test
    fun `a stored voice of another language reads as the system default`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        ShadowTextToSpeech.addVoice(Voice("en-US-SMTf00", Locale("eng", "USA"), 400, 200, false, emptySet()))
        SpeechSettingsStore(context).save(SpeechSettings().withVoice("en-US-SMTf00"))
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).setup().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()

        assertEquals("Voz: Predeterminada del sistema", activity.findViewById<Button>(R.id.voiceButton).text.toString())
    }
}
