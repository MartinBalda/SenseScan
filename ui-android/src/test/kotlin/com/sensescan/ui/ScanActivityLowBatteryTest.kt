package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.state.DetectionFrame
import com.sensescan.guidance.torch.TorchMode
import com.sensescan.scanner.BarcodeFormatName
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowTextToSpeech
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Below 20% and not charging the app never lights the torch by itself and says so once per
 * scan in a modal dialog; the Torch switch still works by hand. The torch log is how the tests see what the
 * camera was asked for.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanActivityLowBatteryTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val message =
        "Battery low (15%). The flashlight was not turned on, to save battery. You can turn it on with the Flashlight switch."

    private fun accessibility() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        accessibility().setEnabled(false)
        accessibility().setTouchExplorationEnabled(false)
        TorchSettingsStore(context).save(TorchMode.AUTOMATIC)
        ShadowLog.clear()
    }

    @After
    fun drainCamera() {
        repeat(10) {
            runCatching { shadowOf(Looper.getMainLooper()).idle() }
            Thread.sleep(50)
        }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun scanning(
        mode: TorchMode,
        reading: BatteryReading?,
        talkBack: Boolean = false,
    ): ScanActivity {
        TorchSettingsStore(context).save(mode)
        accessibility().setEnabled(talkBack)
        accessibility().setTouchExplorationEnabled(talkBack)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create()
        controller.get().batteryStatus = BatteryStatus { reading }
        controller.start().resume()
        if (talkBack) {
            runCatching { controller.visible() }
            // Robolectric has no camera: the posted bind throws, which must not stop the later posts.
            repeat(3) { runCatching { ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS) } }
        }
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller.get()
    }

    private val low = BatteryReading(levelPercent = 15, charging = false)
    private val charging = BatteryReading(levelPercent = 15, charging = true)

    private fun torch(activity: ScanActivity) = activity.findViewById<Switch>(R.id.torchSwitch)

    private fun torchLog(): List<String> =
        ShadowLog.getLogs().filter { it.tag == "SenseScanTorch" }.map { it.msg }

    private fun dialog(): AlertDialog? = (ShadowDialog.getLatestDialog() as? AlertDialog)?.takeIf { it.isShowing }

    private fun closeDialog(dialog: AlertDialog) {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        // Robolectric has no camera: the posted bind throws, which must not stop the later posts.
        repeat(3) { runCatching { shadowOf(Looper.getMainLooper()).idle() } }
    }

    private fun spoken() =
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList.filter { it == message }

    private fun ScanActivity.darkFrames() {
        val dark = DetectionFrame(box = null, decoded = false, timestampMillis = 0L)
        simulateFrameForTest(dark, luma = 10)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
        simulateFrameForTest(dark, luma = 10)
        simulateFrameForTest(dark, luma = 10)
    }

    private fun ScanActivity.nothingInView() =
        simulateFrameForTest(DetectionFrame(box = null, decoded = false, timestampMillis = 0L))

    @Test
    fun `Always on with a low battery does not light the torch and shows the dialog`() {
        val activity = scanning(TorchMode.ALWAYS_ON, low)

        assertFalse(torch(activity).isChecked)
        assertTrue(torchLog().last().startsWith("requested=false"), torchLog().toString())
        val shown = assertNotNull(dialog(), "the dialog is on screen")
        assertEquals(message, shown.findViewById<TextView>(android.R.id.message)?.text.toString())
        assertEquals(emptyList(), spoken(), "the dialog is read by TalkBack, so the app says nothing more")
    }

    @Test
    fun `the dialog has a heading title and a single OK button`() {
        scanning(TorchMode.ALWAYS_ON, low)

        val shown = assertNotNull(dialog())
        val title = assertNotNull(shown.findViewById<TextView>(androidx.appcompat.R.id.alertTitle))
        assertEquals("Battery low", title.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(title))
        assertEquals("OK", shown.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        assertNotEquals(View.VISIBLE, shown.getButton(AlertDialog.BUTTON_NEGATIVE).visibility)
        assertNotEquals(View.VISIBLE, shown.getButton(AlertDialog.BUTTON_NEUTRAL).visibility)
    }

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `the dialog is in Spanish`() {
        scanning(TorchMode.ALWAYS_ON, low)

        val shown = assertNotNull(dialog())
        assertEquals("Batería baja", shown.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)!!.text.toString())
        assertEquals("Entendido", shown.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        assertEquals(
            "Batería baja (15 %). No encendí la linterna para ahorrar batería. Puedes encenderla con el interruptor Linterna.",
            shown.findViewById<TextView>(android.R.id.message)!!.text.toString(),
        )
    }

    @Test
    fun `Always on while charging lights the torch and shows no dialog`() {
        val activity = scanning(TorchMode.ALWAYS_ON, charging)

        assertTrue(torch(activity).isChecked)
        assertNull(dialog())
    }

    @Test
    fun `Automatic with a low battery shows the dialog when the darkness rule would fire, once`() {
        val activity = scanning(TorchMode.AUTOMATIC, low)
        assertNull(dialog(), "nothing before it is dark")

        activity.darkFrames()
        val first = assertNotNull(dialog())
        closeDialog(first)
        activity.darkFrames()
        activity.darkFrames()

        assertNull(dialog(), "not shown again in the same session")
        assertFalse(torch(activity).isChecked)
        assertTrue(torchLog().none { it.contains("auto_dark") }, torchLog().toString())
    }

    @Test
    fun `Automatic with a low battery says it is dark and that the flashlight can help read`() {
        val activity = scanning(TorchMode.AUTOMATIC, low)

        activity.darkFrames()

        assertEquals(
            "It is dark and the battery is low (15%). The flashlight was not turned on, to save battery. " +
                "If you cannot read the code, turn it on with the Flashlight switch.",
            assertNotNull(dialog()).findViewById<TextView>(android.R.id.message)?.text.toString(),
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `the dark dialog is in Spanish`() {
        val activity = scanning(TorchMode.AUTOMATIC, low)

        activity.darkFrames()

        assertEquals(
            "Está oscuro y la batería está baja (15 %). No encendí la linterna para ahorrar batería. " +
                "Si no logras leer el código, enciéndela con el interruptor Linterna.",
            assertNotNull(dialog()).findViewById<TextView>(android.R.id.message)!!.text.toString(),
        )
    }

    @Test
    fun `Automatic while charging lights the torch in the dark as before`() {
        val activity = scanning(TorchMode.AUTOMATIC, charging)

        activity.darkFrames()

        assertTrue(torch(activity).isChecked)
        assertTrue(torchLog().any { it.contains("auto_dark") }, torchLog().toString())
        assertNull(dialog())
    }

    @Test
    fun `Off with a low battery shows nothing`() {
        val activity = scanning(TorchMode.OFF, low)

        activity.darkFrames()

        assertFalse(torch(activity).isChecked)
        assertNull(dialog())
    }

    @Test
    fun `no frame is processed while the dialog is open and the search carries on when it closes`() {
        val activity = scanning(TorchMode.ALWAYS_ON, low)
        val shown = assertNotNull(dialog())
        val hint = "No code found yet. Move the phone slowly or turn the product."
        fun said() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList.contains(hint)

        repeat(3) {
            activity.nothingInView()
            ShadowSystemClock.advanceBy(Duration.ofSeconds(10))
        }
        assertFalse(said(), "guidance stays quiet behind the dialog")

        closeDialog(shown)
        assertNull(dialog())
        activity.nothingInView()
        ShadowSystemClock.advanceBy(Duration.ofSeconds(15))
        activity.nothingInView()
        assertTrue(said(), "the search carries on after the dialog")
    }

    @Test
    fun `a rotation does not show the dialog a second time`() {
        TorchSettingsStore(context).save(TorchMode.ALWAYS_ON)
        val first = Robolectric.buildActivity(ScanActivity::class.java).create()
        first.get().batteryStatus = BatteryStatus { low }
        first.start().resume()
        assertNotNull(dialog())
        closeDialog(dialog()!!)
        val state = Bundle()
        first.saveInstanceState(state)
        first.pause().stop().destroy()

        val second = Robolectric.buildActivity(ScanActivity::class.java).create(state)
        second.get().batteryStatus = BatteryStatus { low }
        second.start().resume()

        assertNull(dialog())
    }

    @Test
    fun `a rotation with the dialog still open shows it again`() {
        TorchSettingsStore(context).save(TorchMode.ALWAYS_ON)
        val first = Robolectric.buildActivity(ScanActivity::class.java).create()
        first.get().batteryStatus = BatteryStatus { low }
        first.start().resume()
        assertNotNull(dialog())
        val state = Bundle()
        first.saveInstanceState(state)
        first.pause().stop().destroy()

        val second = Robolectric.buildActivity(ScanActivity::class.java).create(state)
        second.get().batteryStatus = BatteryStatus { low }
        second.start().resume()

        val shown = assertNotNull(dialog(), "the notice was never dismissed, so it comes back")
        closeDialog(shown)
        assertNull(dialog())
    }

    private fun vibrating(): Boolean {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager
        return shadowOf(manager.defaultVibrator).isVibrating
    }

    @Test
    fun `a frame vibrates the search pattern when no dialog is open`() {
        val activity = scanning(TorchMode.ALWAYS_ON, charging)

        activity.nothingInView()

        assertTrue(vibrating(), "the probe sees the search pattern")
    }

    @Test
    fun `no vibration runs behind the open dialog`() {
        val activity = scanning(TorchMode.ALWAYS_ON, low)
        assertNotNull(dialog())

        repeat(3) { activity.nothingInView() }

        assertFalse(vibrating())
    }

    @Test
    fun `a frame still in flight after a recreate with the dialog open does not vibrate`() {
        TorchSettingsStore(context).save(TorchMode.ALWAYS_ON)
        val first = Robolectric.buildActivity(ScanActivity::class.java).create()
        first.get().batteryStatus = BatteryStatus { low }
        first.start().resume()
        assertNotNull(dialog())
        val state = Bundle()
        first.saveInstanceState(state)
        first.pause().stop().destroy()

        // The camera had already posted a frame to the main thread for the screen just gone.
        first.get().nothingInView()

        assertFalse(vibrating(), "a destroyed screen must stay silent")
        val second = Robolectric.buildActivity(ScanActivity::class.java).create(state)
        second.get().batteryStatus = BatteryStatus { low }
        second.start().resume()
        assertNotNull(dialog())
        repeat(3) { second.get().nothingInView() }
        assertFalse(vibrating(), "and the recreated screen stays silent behind the dialog")
    }

    @Test
    fun `a frame still in flight after the screen is paused does not vibrate`() {
        TorchSettingsStore(context).save(TorchMode.ALWAYS_ON)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create()
        controller.get().batteryStatus = BatteryStatus { charging }
        controller.start().resume()

        controller.pause()
        controller.get().nothingInView()

        assertFalse(vibrating())
    }

    @Test
    fun `pausing and resuming with the dialog open keeps everything silent until it is dismissed`() {
        TorchSettingsStore(context).save(TorchMode.ALWAYS_ON)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create()
        controller.get().batteryStatus = BatteryStatus { low }
        controller.start().resume()
        val activity = controller.get()
        val shown = assertNotNull(dialog())
        assertTrue(activity.toneIsSilentForTest())

        controller.pause()
        controller.resume()

        assertSame(shown, dialog(), "the same dialog is still open, not a second one")
        assertTrue(activity.toneIsSilentForTest(), "no search ping behind the dialog")
        repeat(3) { activity.nothingInView() }
        assertFalse(vibrating())

        closeDialog(shown)
        assertFalse(activity.toneIsSilentForTest(), "the search ping returns once it is dismissed")
    }

    private fun spokenAll() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList.toList()

    @Test
    fun `a single code read behind the dialog is dropped and read normally after it is dismissed`() {
        val activity = scanning(TorchMode.ALWAYS_ON, low)
        val shown = assertNotNull(dialog())
        val spokenBefore = spokenAll()

        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        assertSame(shown, dialog(), "the dialog stays")
        assertEquals("", activity.findViewById<TextView>(R.id.decodedValueText).text.toString())
        assertEquals(spokenBefore, spokenAll(), "nothing is spoken for it")
        assertEquals(View.GONE, activity.findViewById<Button>(R.id.useThisCodeButton).visibility)

        closeDialog(shown)
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        assertTrue(activity.findViewById<TextView>(R.id.decodedValueText).text.toString().isNotEmpty())
    }

    @Test
    fun `several codes read behind the dialog are dropped`() {
        val activity = scanning(TorchMode.ALWAYS_ON, low)
        val shown = assertNotNull(dialog())
        val spokenBefore = spokenAll()

        activity.simulateSeveralDecodedForTest(
            listOf(
                com.sensescan.scanner.DecodedBarcode("a", com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE),
                com.sensescan.scanner.DecodedBarcode("b", com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE),
            ),
        )

        assertSame(shown, dialog())
        assertEquals("", activity.findViewById<TextView>(R.id.decodedValueText).text.toString())
        assertEquals(spokenBefore, spokenAll())
    }

    @Test
    fun `dismissing the dialog with a result already on screen does not restart the search`() {
        val activity = scanning(TorchMode.ALWAYS_ON, low)
        val shown = assertNotNull(dialog())
        // The gate keeps a result from arriving behind the dialog; take it away to prove the resume guard on its own.
        val field = ScanActivity::class.java.getDeclaredField("lowBatteryDialog").apply { isAccessible = true }
        field.set(activity, null)
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        field.set(activity, shown)
        val spokenBefore = spokenAll()

        closeDialog(shown)

        assertTrue(activity.toneIsSilentForTest(), "no search ping under a result")
        assertEquals(spokenBefore, spokenAll(), "no hint spoken over a result")
    }

    @Test
    fun `Scan again starts a new session that shows the dialog again`() {
        val activity = scanning(TorchMode.ALWAYS_ON, low)
        closeDialog(dialog()!!)

        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        activity.findViewById<Button>(R.id.scanAgainButton).performClick()

        assertNotNull(dialog())
    }

    private fun announcements(): List<String> =
        accessibility().sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .flatMap { it.text.map(CharSequence::toString) }

    private val hint = "Move the phone slowly; the sounds guide you to the code."

    @Test
    fun `with TalkBack the scan hint waits behind a dialog that opens before it is said`() {
        // The dialog's heading was read, then TalkBack said "Mueve el teléfono…".
        accessibility().setEnabled(true)
        accessibility().setTouchExplorationEnabled(true)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create()
        val activity = controller.get()
        activity.batteryStatus = BatteryStatus { low }
        controller.start().resume()
        runCatching { controller.visible() }
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)

        // Dark at once: the dialog opens while the hint is still waiting for its turn.
        activity.darkFrames()
        val shown = assertNotNull(dialog())
        repeat(3) { runCatching { ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS) } }
        assertFalse(hint in announcements(), "nothing is said over the dialog: ${announcements()}")

        shown.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        repeat(3) { runCatching { ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS) } }
        assertEquals(1, announcements().count { it == hint }, "the hint is said once the dialog is closed")
    }

    private fun talkBackScan(): Pair<ScanActivity, org.robolectric.android.controller.ActivityController<ScanActivity>> {
        accessibility().setEnabled(true)
        accessibility().setTouchExplorationEnabled(true)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create()
        controller.get().batteryStatus = BatteryStatus { low }
        controller.start().resume()
        runCatching { controller.visible() }
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller.get() to controller
    }

    private fun idleSeconds(seconds: Long) {
        // Robolectric has no camera: the posted bind throws, which must not stop the later posts.
        repeat(3) { runCatching { ShadowLooper.idleMainLooper(seconds, TimeUnit.SECONDS) } }
    }

    @Test
    fun `with TalkBack and a low battery the hint waits while the dialog may still come`() {
        // Still "Mueve el…" after the heading. On the A21s the
        // dialog opened 2.2-4 s after the screen, after the hint was handed to TalkBack at 1.5 s.
        val (activity, _) = talkBackScan()

        runCatching { ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS) }
        assertFalse(hint in announcements(), "no frame yet: it may still be dark")

        activity.darkFrames()
        val shown = assertNotNull(dialog())
        idleSeconds(5)
        assertFalse(hint in announcements(), "nothing is said over the dialog: ${announcements()}")

        shown.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idleSeconds(5)
        assertEquals(1, announcements().count { it == hint })
    }

    @Test
    fun `with TalkBack and a low battery a bright frame lets the hint be said`() {
        val (activity, _) = talkBackScan()

        activity.simulateFrameForTest(DetectionFrame(box = null, decoded = false, timestampMillis = 0L), luma = 120)
        idleSeconds(5)

        assertNull(dialog())
        assertEquals(1, announcements().count { it == hint })
    }

    @Test
    fun `with TalkBack and a low battery the hint is held seven and a half seconds at most`() {
        // 1.5 s usual delay plus at most 6 s held.
        talkBackScan()

        ShadowLooper.idleMainLooper(7400, TimeUnit.MILLISECONDS)
        assertFalse(hint in announcements(), "still held just before the cap")
        ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS)
        assertEquals(1, announcements().count { it == hint }, "said even if no frame ever arrives")
    }

    @Test
    fun `with TalkBack the low volume notice follows the hint and is not said over the dialog`() {
        // The volume notice was timed from the screen opening.
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        shadowOf(audio).setStreamMaxVolume(15)
        audio.setStreamVolume(android.media.AudioManager.STREAM_ACCESSIBILITY, 2, 0)
        val volumeText = "The volume is low."
        val (activity, _) = talkBackScan()

        runCatching { ShadowLooper.idleMainLooper(4500, TimeUnit.MILLISECONDS) }
        assertFalse(volumeText in announcements(), "not before the held hint: ${announcements()}")

        activity.darkFrames()
        val shown = assertNotNull(dialog())
        idleSeconds(5)
        assertFalse(volumeText in announcements(), "nothing is said over the dialog: ${announcements()}")

        shown.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idleSeconds(5)
        assertEquals(listOf(hint, volumeText), announcements().filter { it == hint || it == volumeText })
    }

    @Test
    fun `with TalkBack closing the dialog puts the focus on the title`() {
        // After «Entendido» the focus went to the back button, not the heading.
        val (activity, _) = talkBackScan()
        // The title's first focus, posted when the screen opens, is taken before it gets dark.
        runCatching { ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS) }
        activity.darkFrames()
        val shown = assertNotNull(dialog())
        // TalkBack moves into the dialog: the screen's title loses its focus.
        val title = activity.findViewById<View>(R.id.scanTitle)
        title.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS, null)
        shown.getButton(AlertDialog.BUTTON_POSITIVE).performAccessibilityAction(
            android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null,
        )

        shown.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idleSeconds(5)

        assertTrue(title.isAccessibilityFocused, "the title holds accessibility focus")
    }
}
