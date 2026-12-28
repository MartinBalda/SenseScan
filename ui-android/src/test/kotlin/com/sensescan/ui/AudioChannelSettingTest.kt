package com.sensescan.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityManager
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.camera.view.PreviewView
import androidx.core.view.ViewCompat
import androidx.lifecycle.LifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.feedback.speech.SpeechRenderer
import com.sensescan.guidance.audio.AudioChannel
import com.sensescan.guidance.channels.GuidanceChannels
import com.sensescan.guidance.text.TextReading
import com.sensescan.guidance.volume.VolumeLevel
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * «Canal de audio»: one choice in Configuración, Accessibility by
 * default or Media, that every screen gives its voice and tones and that the volume notice reads.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class AudioChannelSettingTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val audio get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val store get() = AudioChannelSettingsStore(context)
    private val zeroText = "The volume is at zero: turn it up to hear the guidance."

    private fun accessibility() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    private fun talkBack(on: Boolean) {
        accessibility().setEnabled(on)
        accessibility().setTouchExplorationEnabled(on)
    }

    private fun setStream(stream: Int, volume: Int) {
        shadowOf(audio).setStreamMaxVolume(15)
        audio.setStreamVolume(stream, volume, 0)
    }

    private fun ready() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)

    /** The screen's own renderer, read from its private field: the channel it plays on is not shown anywhere. */
    private inline fun <reified T> Activity.renderer(field: String): T =
        javaClass.getDeclaredField(field).apply { isAccessible = true }.get(this) as T

    private fun Activity.speechChannel() = renderer<SpeechRenderer>("speechRenderer").channel

    private fun ScanActivity.toneChannel() = signals.tone.channel

    private fun line(activity: Activity) = activity.findViewById<TextView>(R.id.volumeNoticeLine)

    @Before
    fun setUp() {
        // Without the permission the camera stays off: it would answer late, in the middle of the next test.
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        MlKitContext.initializeIfNeeded(context)
        talkBack(false)
        setStream(AudioManager.STREAM_MUSIC, 8)
        setStream(AudioManager.STREAM_ACCESSIBILITY, 8)
        ChannelSettingsStore(context).save(GuidanceChannels())
        store.save(AudioChannel.ACCESSIBILITY)
    }

    @After
    fun tearDown() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        PackageTextActivity.sourceFactory = { PackageTextSources.default(it) }
    }

    // -- The store and the host settings ---------------------------------------------------------

    @Test
    fun `the channel is accessibility until one is chosen`() {
        context.getSharedPreferences("audio_channel_settings", Context.MODE_PRIVATE).edit().clear().commit()

        assertEquals(AudioChannel.ACCESSIBILITY, store.load())
    }

    @Test
    fun `a chosen channel is kept`() {
        store.save(AudioChannel.MEDIA)

        assertEquals(AudioChannel.MEDIA, AudioChannelSettingsStore(context).load())
    }

    @Test
    fun `an unknown stored channel falls back to accessibility`() {
        context.getSharedPreferences("audio_channel_settings", Context.MODE_PRIVATE).edit()
            .putString("audio_channel", "BLUETOOTH").commit()

        assertEquals(AudioChannel.ACCESSIBILITY, store.load())
    }

    @Test
    fun `a host reads and sets the channel through SenseScanSettings`() {
        val settings = SenseScanSettings(context)
        assertEquals(AudioChannel.ACCESSIBILITY, settings.audioChannel)

        settings.audioChannel = AudioChannel.MEDIA

        assertEquals(AudioChannel.MEDIA, store.load())
        assertEquals(AudioChannel.MEDIA, SenseScanSettings(context).audioChannel)
    }

    // -- Configuración ---------------------------------------------------------------------------

    private fun settingsScreen() = Robolectric.buildActivity(ChannelSettingsActivity::class.java).setup().get()

    @Test
    fun `the channel section has a heading that names the radio group`() {
        val activity = settingsScreen()

        val heading = activity.findViewById<TextView>(R.id.audioChannelSectionHeading)
        assertEquals("Audio channel", heading.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(heading))
        assertEquals("Audio channel", activity.findViewById<RadioGroup>(R.id.audioChannelRadioGroup).contentDescription)
        assertEquals("Accessibility", activity.findViewById<RadioButton>(R.id.audioChannelAccessibilityRadio).text.toString())
        assertEquals("Media", activity.findViewById<RadioButton>(R.id.audioChannelMediaRadio).text.toString())
        assertTrue(activity.findViewById<TextView>(R.id.audioChannelDescription).text.isNotEmpty())
    }

    @Test
    fun `the explanation names the screen reader in general, not TalkBack, in English`() {
        val activity = settingsScreen()

        assertEquals(
            "The guidance's voice and tones play at the volume you choose here. Accessibility is the volume " +
                "screen readers usually use; choose Media if yours speaks with the media volume. " +
                "Vibration does not change.",
            activity.findViewById<TextView>(R.id.audioChannelDescription).text.toString(),
        )
    }

    @Test
    @Config(qualifiers = "es")
    fun `the explanation names the screen reader in general, not TalkBack, in Spanish`() {
        val activity = settingsScreen()

        assertEquals(
            "La voz y los tonos de la guía suenan con el volumen que elijas aquí. Accesibilidad es el volumen " +
                "que suelen usar los lectores de pantalla; elige Multimedia si el tuyo habla con el volumen " +
                "multimedia. La vibración no cambia.",
            activity.findViewById<TextView>(R.id.audioChannelDescription).text.toString(),
        )
    }

    @Test
    fun `accessibility is checked by default`() {
        val activity = settingsScreen()

        assertEquals(
            R.id.audioChannelAccessibilityRadio,
            activity.findViewById<RadioGroup>(R.id.audioChannelRadioGroup).checkedRadioButtonId,
        )
    }

    @Test
    fun `choosing media saves it and the voice sample plays on it`() {
        val activity = settingsScreen()
        ready()

        activity.findViewById<RadioButton>(R.id.audioChannelMediaRadio).performClick()

        assertEquals(AudioChannel.MEDIA, store.load())
        assertEquals(AudioChannel.MEDIA, activity.speechChannel())
    }

    @Test
    fun `choosing accessibility again saves it`() {
        store.save(AudioChannel.MEDIA)
        val activity = settingsScreen()
        assertEquals(R.id.audioChannelMediaRadio, activity.findViewById<RadioGroup>(R.id.audioChannelRadioGroup).checkedRadioButtonId)

        activity.findViewById<RadioButton>(R.id.audioChannelAccessibilityRadio).performClick()

        assertEquals(AudioChannel.ACCESSIBILITY, store.load())
        assertEquals(AudioChannel.ACCESSIBILITY, activity.speechChannel())
    }

    // -- The volume notice -----------------------------------------------------------------------

    @Test
    fun `with media chosen the media volume decides even with TalkBack on`() {
        val status = AndroidVolumeStatus(context, channel = { AudioChannel.MEDIA }, talkBack = { true })
        setStream(AudioManager.STREAM_ACCESSIBILITY, 10)

        setStream(AudioManager.STREAM_MUSIC, 0)

        assertEquals(VolumeLevel.ZERO, status.level())
    }

    @Test
    fun `with accessibility chosen TalkBack still picks the accessibility volume`() {
        val status = AndroidVolumeStatus(context, channel = { AudioChannel.ACCESSIBILITY }, talkBack = { true })
        setStream(AudioManager.STREAM_MUSIC, 0)

        setStream(AudioManager.STREAM_ACCESSIBILITY, 10)

        assertEquals(VolumeLevel.NONE, status.level())
    }

    // -- The screens -----------------------------------------------------------------------------

    private fun scan(): ScanActivity {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        ready()
        return controller.get()
    }

    @Test
    fun `the live screen plays voice and tones on accessibility by default`() {
        val activity = scan()

        assertEquals(AudioChannel.ACCESSIBILITY, activity.speechChannel())
        assertEquals(AudioChannel.ACCESSIBILITY, activity.toneChannel())
    }

    @Test
    fun `the live screen plays voice and tones on media when chosen`() {
        store.save(AudioChannel.MEDIA)

        val activity = scan()

        assertEquals(AudioChannel.MEDIA, activity.speechChannel())
        assertEquals(AudioChannel.MEDIA, activity.toneChannel())
    }

    @Test
    fun `the live screen warns about the media volume when media is chosen with TalkBack on`() {
        talkBack(true)
        store.save(AudioChannel.MEDIA)
        setStream(AudioManager.STREAM_MUSIC, 0)

        val activity = scan()

        assertEquals(zeroText, line(activity).text.toString())
    }

    private class QuietSource : PackageTextSource {
        override fun startCamera(owner: LifecycleOwner, previewView: PreviewView, onLines: (TextReading) -> Unit, onError: () -> Unit) = Unit
        override fun stopCamera() = Unit
        override fun readImage(uri: Uri, onLines: (TextReading) -> Unit, onError: () -> Unit) = Unit
        override fun close() = Unit
    }

    @Test
    fun `the product text screen speaks on media and reads its volume when chosen`() {
        talkBack(true)
        store.save(AudioChannel.MEDIA)
        setStream(AudioManager.STREAM_MUSIC, 0)
        PackageTextActivity.sourceFactory = { QuietSource() }
        val intent = PackageTextActivity.intentForCamera(context, "00007790895000997", "Barcode 7790895000997")

        val activity = Robolectric.buildActivity(PackageTextActivity::class.java, intent).create().start().resume().get()
        ready()

        assertEquals(AudioChannel.MEDIA, activity.speechChannel())
        assertEquals(zeroText, line(activity).text.toString())
    }

    @Test
    fun `the image screen speaks on media and reads its volume when chosen`() {
        talkBack(true)
        store.save(AudioChannel.MEDIA)
        setStream(AudioManager.STREAM_MUSIC, 0)
        val intent = FileImageScanContract().createIntent(context, Unit)

        val activity = Robolectric.buildActivity(ImageScanActivity::class.java, intent).create().start().resume().get()
        ready()

        assertEquals(AudioChannel.MEDIA, activity.speechChannel())
        assertEquals(zeroText, line(activity).text.toString())
    }
}
