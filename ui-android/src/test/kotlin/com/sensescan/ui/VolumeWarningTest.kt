package com.sensescan.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.VibratorManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.channels.GuidanceChannels
import com.sensescan.guidance.text.TextReading
import com.sensescan.guidance.volume.VolumeLevel
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowTextToSpeech

/**
 * The screens that guide with the camera check the volume of the stream the app's audio plays on and warn once per
 * entry: zero vibrates and shows text, low is spoken and shown. Every spoken hint is also visible.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class VolumeWarningTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val audio get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val zeroText = "The volume is at zero: turn it up to hear the guidance."
    private val lowText = "The volume is low."

    private fun accessibility() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    private fun talkBack(on: Boolean) {
        accessibility().setEnabled(on)
        accessibility().setTouchExplorationEnabled(on)
    }

    // The shadow keeps one maximum for every stream.
    private fun setStream(stream: Int, volume: Int) {
        shadowOf(audio).setStreamMaxVolume(15)
        audio.setStreamVolume(stream, volume, 0)
    }

    private fun setMusic(volume: Int) = setStream(AudioManager.STREAM_MUSIC, volume)

    private fun setAccessibilityStream(volume: Int) = setStream(AudioManager.STREAM_ACCESSIBILITY, volume)

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        MlKitContext.initializeIfNeeded(context)
        talkBack(false)
        setMusic(8)
        ChannelSettingsStore(context).save(GuidanceChannels())
    }

    @After
    fun tearDown() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        PackageTextActivity.sourceFactory = { PackageTextSources.default(it) }
    }

    private fun vibrator() = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator

    private fun vibrating() = shadowOf(vibrator()).isVibrating

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList.toList()

    private fun ready() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)

    private fun announcements(): List<String> =
        accessibility().sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .flatMap { it.text.map(CharSequence::toString) }

    private fun scan(): ScanActivity {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        ready()
        return controller.get()
    }

    private fun line(activity: Activity) = activity.findViewById<TextView>(R.id.volumeNoticeLine)

    // -- The reader ------------------------------------------------------------------------------

    @Test
    fun `without TalkBack the media volume decides`() {
        val status = AndroidVolumeStatus(context) { false }
        setAccessibilityStream(10)

        setMusic(0)
        assertEquals(VolumeLevel.ZERO, status.level())
        setMusic(2)
        assertEquals(VolumeLevel.LOW, status.level())
        setMusic(8)
        assertEquals(VolumeLevel.NONE, status.level())
    }

    @Test
    fun `with TalkBack on the accessibility stream decides`() {
        val status = AndroidVolumeStatus(context) { true }
        setMusic(0)
        setAccessibilityStream(10)
        assertEquals(VolumeLevel.NONE, status.level())

        setMusic(10)
        setAccessibilityStream(0)
        assertEquals(VolumeLevel.ZERO, status.level())
    }

    // -- The live camera screen ------------------------------------------------------------------

    @Test
    fun `a fine volume shows nothing and says nothing`() {
        val activity = scan()

        assertEquals(View.GONE, line(activity).visibility)
        assertTrue(spoken().none { it == lowText || it == zeroText })
    }

    @Test
    fun `volume at zero shows the text and vibrates without speaking`() {
        setMusic(0)

        val activity = scan()

        assertEquals(View.VISIBLE, line(activity).visibility)
        assertEquals(zeroText, line(activity).text.toString())
        assertTrue(vibrating())
        assertTrue(spoken().none { it == zeroText }, "nothing is spoken at zero")
    }

    @Test
    fun `volume at zero with vibration switched off only shows the text`() {
        ChannelSettingsStore(context).save(GuidanceChannels(haptics = false))
        setMusic(0)

        val activity = scan()

        assertEquals(zeroText, line(activity).text.toString())
        assertFalse(vibrating())
    }

    @Test
    fun `low volume is shown and spoken with the app voice`() {
        setMusic(2)

        val activity = scan()

        assertEquals(View.VISIBLE, line(activity).visibility)
        assertEquals(lowText, line(activity).text.toString())
        assertTrue(spoken().contains(lowText), spoken().toString())
        assertFalse(vibrating())
    }

    @Test
    fun `low volume with TalkBack is announced through accessibility, not the app voice`() {
        talkBack(true)
        setAccessibilityStream(2)

        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        runCatching { controller.visible() }
        ready()
        val activity = controller.get()
        assertTrue(announcements().none { it == lowText }, "not before the title and the hint")
        repeat(3) { runCatching { ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS) } }

        assertEquals(lowText, line(activity).text.toString())
        assertTrue(announcements().contains(lowText), announcements().toString())
        assertTrue(spoken().none { it == lowText })
    }

    @Test
    fun `low volume is spoken once the voice is ready when it was not at the first resume`() {
        setMusic(2)
        Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()

        assertTrue(spoken().none { it == lowText })
        ready()

        assertTrue(spoken().contains(lowText), spoken().toString())
    }

    @Test
    @Config(qualifiers = "es")
    fun `the warnings are in Spanish`() {
        setMusic(0)
        assertEquals("El volumen está en cero: súbelo para escuchar la guía.", line(scan()).text.toString())

        setMusic(2)
        assertEquals("El volumen está bajo.", line(scan()).text.toString())
    }

    @Test
    fun `a rotation shows the line again but warns only once`() {
        setMusic(0)
        val first = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        assertTrue(vibrating())
        val state = Bundle()
        first.saveInstanceState(state)
        first.pause().stop().destroy()
        vibrator().cancel()

        val second = Robolectric.buildActivity(ScanActivity::class.java).create(state).start().resume()

        assertEquals(zeroText, line(second.get()).text.toString())
        assertFalse(vibrating(), "no second buzz after a rotation")
    }

    @Test
    fun `coming back with the volume raised hides the line`() {
        setMusic(0)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        assertEquals(View.VISIBLE, line(controller.get()).visibility)

        setMusic(8)
        controller.pause().resume()

        assertEquals(View.GONE, line(controller.get()).visibility)
    }

    @Test
    fun `a new screen entry warns again`() {
        setMusic(0)
        val first = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        first.pause().stop().destroy()
        vibrator().cancel()

        Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()

        assertTrue(vibrating())
    }

    // -- Live changes ----------------------------------------------------------------------------

    // What the system does when the volume keys or the slider move: it writes the setting.
    private fun volumeChanged() {
        context.contentResolver.notifyChange(Settings.System.CONTENT_URI, null)
        // The camera binding queued by the screen cannot run here and throws; keep idling past it.
        repeat(3) { runCatching { ShadowLooper.idleMainLooper() } }
    }

    @Test
    fun `raising the volume while the screen is open hides the line without any sound`() {
        setMusic(0)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        ready()
        assertEquals(View.VISIBLE, line(controller.get()).visibility)
        vibrator().cancel()
        val spokenBefore = spoken().size

        setMusic(8)
        volumeChanged()

        assertEquals(View.GONE, line(controller.get()).visibility)
        assertFalse(vibrating(), "no buzz on the change")
        assertEquals(spokenBefore, spoken().size, "nothing is spoken on the change")
    }

    @Test
    fun `lowering then raising the volume swaps the text live and never warns again`() {
        setMusic(0)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        ready()
        vibrator().cancel()
        val spokenBefore = spoken().size

        setMusic(2)
        volumeChanged()
        assertEquals(lowText, line(controller.get()).text.toString())
        assertEquals(View.VISIBLE, line(controller.get()).visibility)

        setMusic(0)
        volumeChanged()
        assertEquals(zeroText, line(controller.get()).text.toString())
        assertFalse(vibrating())
        assertEquals(spokenBefore, spoken().size)
    }

    @Test
    fun `a fine volume lowered while the screen is open shows the line without warning`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        ready()
        val spokenBefore = spoken().size

        setMusic(0)
        volumeChanged()

        assertEquals(zeroText, line(controller.get()).text.toString())
        assertFalse(vibrating())
        assertEquals(spokenBefore, spoken().size)
    }

    @Test
    fun `a paused screen no longer follows the volume`() {
        setMusic(0)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        controller.pause()

        setMusic(8)
        volumeChanged()

        assertEquals(View.VISIBLE, line(controller.get()).visibility)
    }

    @Test
    fun `the product text screen hides the line when the volume is raised`() {
        setMusic(0)
        val activity = productText()

        setMusic(8)
        volumeChanged()

        assertEquals(View.GONE, line(activity).visibility)
    }

    // -- The product text screen -----------------------------------------------------------------

    private class QuietSource : PackageTextSource {
        override fun startCamera(owner: LifecycleOwner, previewView: PreviewView, onLines: (TextReading) -> Unit, onError: () -> Unit) = Unit

        override fun stopCamera() = Unit

        override fun readImage(uri: Uri, onLines: (TextReading) -> Unit, onError: () -> Unit) = Unit

        override fun close() = Unit
    }

    private fun productText(): PackageTextActivity {
        PackageTextActivity.sourceFactory = { QuietSource() }
        val intent = PackageTextActivity.intentForCamera(context, "00007790895000997", "Barcode 7790895000997")
        val controller = Robolectric.buildActivity(PackageTextActivity::class.java, intent).create().start().resume()
        ready()
        return controller.get()
    }

    @Test
    fun `the product text screen shows and vibrates at zero`() {
        setMusic(0)

        val activity = productText()

        assertEquals(zeroText, line(activity).text.toString())
        assertTrue(vibrating())
    }

    @Test
    fun `the product text screen shows and speaks at low volume`() {
        setMusic(2)

        val activity = productText()

        assertEquals(lowText, line(activity).text.toString())
        assertTrue(spoken().contains(lowText), spoken().toString())
    }

    // -- The image screen ------------------------------------------------------------------------

    private fun imageScreen(): ImageScanActivity {
        val intent = FileImageScanContract().createIntent(context, Unit)
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java, intent).create().start().resume()
        ready()
        return controller.get()
    }

    /** What the screen shows. `isShown` is false here for every view: the test's window is not attached. */
    private fun texts(view: View): List<String> = when {
        view.visibility != View.VISIBLE -> emptyList()
        view is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        view is TextView -> listOf(view.text.toString())
        else -> emptyList()
    }

    /** An image is read without the guidance the notice is about: no sounds and no camera directions to miss. */
    private fun assertNoNotice(activity: Activity) {
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS)
        val said = spoken() + announcements() + texts(activity.findViewById(android.R.id.content))
        assertTrue(said.none { it == lowText || it == zeroText }, said.toString())
    }

    @Test
    fun `the image screen says nothing about a volume at zero and does not vibrate`() {
        setMusic(0)

        val activity = imageScreen()

        assertFalse(vibrating())
        assertNoNotice(activity)
    }

    @Test
    fun `the image screen says nothing about a low volume`() {
        setMusic(2)

        assertNoNotice(imageScreen())
    }

    @Test
    fun `the image screen says nothing about a low volume with TalkBack`() {
        talkBack(true)
        setAccessibilityStream(2)

        assertNoNotice(imageScreen())
    }

    @Test
    fun `the image screen says nothing when the volume goes down while it is open`() {
        val activity = imageScreen()

        setMusic(0)
        volumeChanged()

        assertFalse(vibrating())
        assertNoNotice(activity)
    }
}
