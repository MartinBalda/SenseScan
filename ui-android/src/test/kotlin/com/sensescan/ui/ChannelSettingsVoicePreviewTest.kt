package com.sensescan.ui

import android.content.Context
import android.content.DialogInterface
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowTextToSpeech
import java.time.Duration
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The voice list works like Android's ringtone picker. Tapping a voice marks it and
 * speaks the sample in that voice, and the list stays open so voices can be compared. «Aceptar»
 * keeps the marked voice; «Cancelar» keeps the voice there was, and the app voice goes back to it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es-rUS")
class ChannelSettingsVoicePreviewTest {

    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun readyActivity(): ChannelSettingsActivity {
        ShadowTextToSpeech.addVoice(Voice("es-us-a", Locale.forLanguageTag("es-US"), 400, 200, false, emptySet()))
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).setup().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        return activity
    }

    private fun openVoiceDialog(activity: ChannelSettingsActivity): AlertDialog {
        activity.findViewById<Button>(R.id.voiceButton).performClick()
        idle()
        return ShadowDialog.getLatestDialog() as AlertDialog
    }

    private fun tap(dialog: AlertDialog, position: Int) {
        val list = dialog.listView
        list.performItemClick(list.adapter.getView(position, null, list), position, list.adapter.getItemId(position))
        idle()
    }

    /** Lets the screen reader's «seleccionado» go first: the sample waits for it. */
    private fun waitForSample() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))

    private fun lastSpoken(): String? = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).lastSpokenText

    /** Runs «Escuchar muestra», the screen reader action on the voice at [position]. */
    private fun listen(dialog: AlertDialog, position: Int) {
        val list = dialog.listView
        val row = list.getChildAt(position - list.firstVisiblePosition)
        val action = row.createAccessibilityNodeInfo().actionList.first { it.label == "Escuchar muestra" }
        row.performAccessibilityAction(action.id, null)
        idle()
    }

    @Test
    fun `tapping a voice speaks its sample and keeps the list open without saving`() {
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).clearLastSpokenText()

        tap(dialog, 1)
        // A voice names its engine; the renderer, on the default engine until now, restarts on it.
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        waitForSample()

        assertTrue(dialog.isShowing, "the list stays open to compare voices")
        assertNotNull(lastSpoken(), "the tapped voice speaks the sample")
        assertNull(SpeechSettingsStore(context).load().voiceName, "nothing is saved before «Aceptar»")
    }

    @Test
    fun `accepting keeps the marked voice`() {
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        idle()

        assertEquals("es-us-a", SpeechSettingsStore(context).load().voiceName)
        assertTrue(!dialog.isShowing)
    }

    @Test
    fun `cancelling keeps the voice there was`() {
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        val previewing = ShadowTextToSpeech.getLastTextToSpeechInstance()
        shadowOf(previewing).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
        idle()

        // The previewed voice named its engine; going back to the kept voice (no engine named)
        // starts the default engine again, so a sample after «Cancelar» is not the previewed voice.
        assertTrue(ShadowTextToSpeech.getLastTextToSpeechInstance() !== previewing, "the app voice goes back to the kept voice")
        assertNull(SpeechSettingsStore(context).load().voiceName)
        assertEquals("Voz: Predeterminada del sistema", activity.findViewById<Button>(R.id.voiceButton).text.toString())
    }

    @Test
    fun `the sample waits for the screen reader to say the voice is selected`() {
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        assertNull(lastSpoken(), "the sample does not talk over «seleccionado»")

        waitForSample()
        assertNotNull(lastSpoken(), "the sample plays once «seleccionado» is said")
    }

    @Test
    fun `cancelling before the sample plays keeps it silent`() {
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        val previewing = ShadowTextToSpeech.getLastTextToSpeechInstance()
        shadowOf(previewing).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
        idle()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        waitForSample()

        assertTrue(shadowOf(previewing).spokenTextList.isEmpty(), "the cancelled voice does not speak")
        assertNull(lastSpoken(), "the kept voice does not speak a sample nobody asked for")
    }

    @Test
    fun `the sample plays within 400 ms so a long list is quick to go through`() {
        // Jieshuo's «marcada» takes 100-250 ms; a 1 s wait made a long list slow.
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))

        assertNotNull(lastSpoken())
    }

    private fun screenReaderOn() {
        val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        shadowOf(accessibility).setTouchExplorationEnabled(true)
    }

    private fun screenReaderSpeaking(speaking: Boolean) {
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY).build()
        playing(if (speaking) listOf(attributes) else emptyList())
    }

    private fun playing(attributes: List<AudioAttributes>) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        shadowOf(audio).setActivePlaybackConfigurationsFor(attributes)
    }

    /** Media audio of [contentType], the way Jieshuo speaks (USAGE_MEDIA, CONTENT_TYPE_SPEECH). */
    private fun media(contentType: Int): AudioAttributes =
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(contentType).build()

    @Test
    fun `the sample waits while the screen reader is still speaking`() {
        screenReaderOn()
        // On the A21s Samsung's engine takes up to 2.3 s to say «seleccionado»; a Google
        // sample started before that talked over it or made TalkBack cut it.
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        screenReaderSpeaking(true)
        idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(2500))
        assertNull(lastSpoken(), "the sample does not talk over the screen reader")

        screenReaderSpeaking(false)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        assertNotNull(lastSpoken(), "the sample plays once the screen reader is quiet")
    }

    @Test
    fun `the sample still plays if the screen reader never goes quiet`() {
        screenReaderOn()
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        screenReaderSpeaking(true)
        idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(7))

        assertNotNull(lastSpoken(), "a screen reader that keeps speaking does not silence the sample")
    }

    @Test
    fun `the sample waits for the screen reader to start speaking and to finish`() {
        // On the A21s Samsung's engine is silent for 1.1-1.4 s while it prepares
        // «seleccionado», so a quiet moment right after the tap is not the end of it.
        screenReaderOn()
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1400))
        assertNull(lastSpoken(), "the sample waits while the screen reader prepares its speech")

        screenReaderSpeaking(true)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1500))
        assertNull(lastSpoken(), "the sample does not talk over the screen reader")

        screenReaderSpeaking(false)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        assertNotNull(lastSpoken(), "the sample plays once the screen reader has spoken")
    }

    @Test
    fun `the sample plays after two and a half seconds if the screen reader says nothing`() {
        screenReaderOn()
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(2600))

        assertNotNull(lastSpoken())
    }

    @Test
    fun `the listen action plays the sample at once without marking the voice`() {
        // «Escuchar muestra» as on the iPhone; tapping still plays it after the
        // screen reader, the action plays it at once, as the screen reader says nothing after it.
        screenReaderOn()
        screenReaderSpeaking(true)
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).clearLastSpokenText()

        listen(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()

        assertNotNull(lastSpoken(), "the sample plays without waiting for the screen reader")
        assertEquals(0, dialog.listView.checkedItemPosition, "listening does not mark the voice")
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        idle()
        assertNull(SpeechSettingsStore(context).load().voiceName, "«Aceptar» keeps the marked voice, not the one listened to")
    }

    private fun hasListenAction(row: android.view.View) =
        row.createAccessibilityNodeInfo().actionList.any { it.label == "Escuchar muestra" }

    /** Opens «Elegir voz» with [count] voices, more than the dialog shows at once. */
    private fun longVoiceList(count: Int): AlertDialog {
        // With a screen reader on, as on the phones: the list then gives rows its own item delegate.
        val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        shadowOf(accessibility).setEnabled(true)
        screenReaderOn()
        repeat(count) { ShadowTextToSpeech.addVoice(Voice("es-us-$it", Locale.forLanguageTag("es-US"), 400, 200, false, emptySet())) }
        return openVoiceDialog(readyActivity())
    }

    @Test
    fun `voices scrolled into view keep the listen action`() {
        val dialog = longVoiceList(40)
        val list = dialog.listView
        assertTrue(list.lastVisiblePosition < list.count - 1, "the list is longer than the dialog")

        list.scrollListBy(list.height)
        idle()
        list.scrollListBy(-list.height)
        idle()
        list.scrollListBy(list.height * 2)
        idle()

        for (i in 0 until list.childCount) {
            val actions = list.getChildAt(i).createAccessibilityNodeInfo().actionList.count { it.label == "Escuchar muestra" }
            assertEquals(1, actions, "row ${list.firstVisiblePosition + i} has «Escuchar muestra» once")
        }
    }

    @Test
    fun `a voice scrolled into view is still marked by the screen reader's double tap`() {
        val dialog = longVoiceList(40)
        val list = dialog.listView
        list.scrollListBy(list.height * 2)
        idle()

        val row = list.getChildAt(1)
        val position = list.getPositionForView(row)
        row.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, null)
        idle()

        assertEquals(position, list.checkedItemPosition, "TalkBack's double tap marks the voice")
    }

    @Test
    fun `cancelling after listening to a voice keeps the voice there was`() {
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        listen(dialog, 1)
        val previewing = ShadowTextToSpeech.getLastTextToSpeechInstance()
        shadowOf(previewing).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
        idle()

        assertTrue(ShadowTextToSpeech.getLastTextToSpeechInstance() !== previewing, "the app voice goes back to the kept voice")
        assertNull(SpeechSettingsStore(context).load().voiceName)
    }

    @Test
    fun `tapping the voice already marked waits a second and a half for a silent screen reader`() {
        // On a voice already marked Jieshuo often says nothing, so the full start wait ran out.
        screenReaderOn()
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)
        tap(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(2600))
        assertNotNull(lastSpoken(), "the newly marked voice played its sample")
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).clearLastSpokenText()

        tap(dialog, 1)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1400))
        assertNull(lastSpoken(), "the sample still gives the screen reader time to say «marcado»")
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        assertNotNull(lastSpoken(), "the sample plays at 1.5 s, not at 2.5 s")
    }

    @Test
    fun `the sample waits for a screen reader that speaks on the media channel`() {
        // Jieshuo speaks as USAGE_MEDIA with
        // CONTENT_TYPE_SPEECH, so the sample was not seen to wait for it and played at 2.5 s.
        screenReaderOn()
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        playing(listOf(media(AudioAttributes.CONTENT_TYPE_SPEECH)))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        assertNull(lastSpoken(), "the sample does not talk over the screen reader")

        playing(emptyList())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        assertNotNull(lastSpoken(), "the sample plays once the screen reader is quiet, not at 2.5 s")
    }

    @Test
    fun `speech already playing on the media channel before the tap is not the screen reader`() {
        // A podcast playing when the voice is tapped never ends, so it must not hold the sample.
        screenReaderOn()
        playing(listOf(media(AudioAttributes.CONTENT_TYPE_SPEECH)))
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(2600))

        assertNotNull(lastSpoken())
    }

    @Test
    fun `music starting on the media channel after the tap is not the screen reader`() {
        screenReaderOn()
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        playing(listOf(media(AudioAttributes.CONTENT_TYPE_MUSIC)))
        idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(2600))

        assertNotNull(lastSpoken())
    }

    @Test
    fun `a screen reader still speaking on the media channel at the tap is waited for once it speaks again`() {
        // Jieshuo may still be reading the item when it is double-tapped.
        // Once that speech ends, its next phrase («seleccionado») must hold the sample too.
        screenReaderOn()
        playing(listOf(media(AudioAttributes.CONTENT_TYPE_SPEECH)))
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        playing(emptyList())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
        playing(listOf(media(AudioAttributes.CONTENT_TYPE_SPEECH)))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        assertNull(lastSpoken(), "the sample does not talk over the screen reader")

        playing(emptyList())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        assertNotNull(lastSpoken(), "the sample plays once the screen reader is quiet, not at 2.5 s")
    }

    @Test
    fun `a screen reader that goes on speaking on the media channel from before the tap is waited for`() {
        // A21s log of 2026-12-20, 00:17:49: Jieshuo was finishing the item at the tap and started
        // «seleccionado» 260 ms later, before the first check, so no quiet moment was seen between
        // them and the sample waited the full 2.5 s.
        screenReaderOn()
        playing(listOf(media(AudioAttributes.CONTENT_TYPE_SPEECH)))
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)

        tap(dialog, 1)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))
        assertNull(lastSpoken(), "the sample does not talk over the screen reader")

        playing(emptyList())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        assertNotNull(lastSpoken(), "the sample plays once the screen reader is quiet, not at 2.5 s")
    }

    @Test
    fun `the voice list opens with the screen reader on its heading`() {
        val dialog = longVoiceList(3)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))

        val title = dialog.findViewById<android.widget.TextView>(androidx.appcompat.R.id.alertTitle)!!
        assertTrue(title.isAccessibilityFocused, "«Elegir voz» has accessibility focus")
    }

    @Test
    fun `without a screen reader the voice list moves no focus`() {
        val dialog = openVoiceDialog(readyActivity())
        // Past the focus delay, or the check proves nothing.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))

        val title = dialog.findViewById<android.widget.TextView>(androidx.appcompat.R.id.alertTitle)!!
        kotlin.test.assertFalse(title.isAccessibilityFocused)
    }

    /** Opens «Elegir voz» with a screen reader on and closes it with [close]; returns «Voz». */
    private fun closeVoiceList(close: (AlertDialog) -> Unit): Button {
        val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        shadowOf(accessibility).setEnabled(true)
        screenReaderOn()
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        close(dialog)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        return activity.findViewById(R.id.voiceButton)
    }

    @Test
    fun `cancelling the voice list gives the focus back to the voice button`() {
        val button = closeVoiceList { it.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick() }

        assertTrue(button.isAccessibilityFocused, "«Voz» has accessibility focus")
    }

    @Test
    fun `back on the voice list gives the focus back to the voice button`() {
        val button = closeVoiceList { it.cancel() }

        assertTrue(button.isAccessibilityFocused)
    }

    @Test
    fun `accepting a voice gives the focus back to the voice button`() {
        val button = closeVoiceList { it.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick() }

        assertTrue(button.isAccessibilityFocused)
    }

    @Test
    fun `opening the voice list again right after closing it leaves the focus off the voice button`() {
        // The focus still on its way to «Voz» must not land behind the list.
        val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        shadowOf(accessibility).setEnabled(true)
        screenReaderOn()
        val activity = readyActivity()
        val first = openVoiceDialog(activity)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        first.cancel()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        val second = openVoiceDialog(activity)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))

        kotlin.test.assertFalse(activity.findViewById<Button>(R.id.voiceButton).isAccessibilityFocused)
        val title = second.findViewById<android.widget.TextView>(androidx.appcompat.R.id.alertTitle)!!
        assertTrue(title.isAccessibilityFocused, "«Elegir voz» has accessibility focus")
    }

    @Test
    fun `without a screen reader closing the voice list moves no focus`() {
        val activity = readyActivity()
        val dialog = openVoiceDialog(activity)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        dialog.cancel()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))

        kotlin.test.assertFalse(activity.findViewById<Button>(R.id.voiceButton).isAccessibilityFocused)
    }
}
