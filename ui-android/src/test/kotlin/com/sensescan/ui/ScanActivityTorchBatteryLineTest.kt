package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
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
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowTextToSpeech
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Turning the Torch switch on by hand on a low battery always lights the torch, and a short
 * "Battery low" line appears right below the switch. It is plain text, announced once when it
 * appears, and it goes away with the torch, the scan or the low battery.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanActivityTorchBatteryLineTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val line = "Battery low: 15%"
    private val low = BatteryReading(levelPercent = 15, charging = false)
    private val charging = BatteryReading(levelPercent = 15, charging = true)

    private fun accessibility() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        accessibility().setEnabled(false)
        accessibility().setTouchExplorationEnabled(false)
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

    private fun scanning(reading: BatteryReading?, read: () -> BatteryReading? = { reading }): ScanActivity {
        TorchSettingsStore(context).save(TorchMode.OFF)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create()
        controller.get().batteryStatus = BatteryStatus { read() }
        controller.start().resume()
        // Attached to the window, so an announcement can reach the accessibility manager.
        runCatching { controller.visible() }
        repeat(3) { runCatching { shadowOf(Looper.getMainLooper()).idle() } }
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller.get()
    }

    private fun torch(activity: ScanActivity) = activity.findViewById<Switch>(R.id.torchSwitch)

    private fun batteryLine(activity: ScanActivity) = activity.findViewById<TextView>(R.id.torchBatteryLine)

    private fun torchLog(): List<String> =
        ShadowLog.getLogs().filter { it.tag == "SenseScanTorch" }.map { it.msg }

    private fun dialog(): AlertDialog? = (ShadowDialog.getLatestDialog() as? AlertDialog)?.takeIf { it.isShowing }

    private fun announcements(text: String): List<String> =
        accessibility().sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .flatMap { it.text.map(CharSequence::toString) }
            .filter { it == text }

    @Test
    fun `turning the Torch switch on by hand lights it and shows the battery line`() {
        val activity = scanning(low)
        assertEquals(View.GONE, batteryLine(activity).visibility)
        accessibility().setEnabled(true)

        torch(activity).isChecked = true

        assertTrue(torchLog().last().startsWith("requested=true") && torchLog().last().contains("user"), torchLog().toString())
        assertEquals(View.VISIBLE, batteryLine(activity).visibility)
        assertEquals(line, batteryLine(activity).text.toString())
        assertNull(dialog(), "no dialog for a manual switch")
        assertEquals(1, announcements(line).size)
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_NONE, batteryLine(activity).accessibilityLiveRegion)
    }

    @Test
    fun `a hand-lit torch restored on Scan again shows the battery line again`() {
        val activity = scanning(low)
        torch(activity).isChecked = true
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        assertEquals(View.GONE, batteryLine(activity).visibility)

        activity.findViewById<android.widget.Button>(R.id.scanAgainButton).performClick()

        assertTrue(torch(activity).isChecked)
        assertEquals(View.VISIBLE, batteryLine(activity).visibility)
        assertEquals(line, batteryLine(activity).text.toString())
    }

    @Test
    fun `a hand-lit torch restored after a recreate shows the battery line`() {
        TorchSettingsStore(context).save(TorchMode.OFF)
        val first = Robolectric.buildActivity(ScanActivity::class.java).create()
        first.get().batteryStatus = BatteryStatus { low }
        first.start().resume()
        torch(first.get()).isChecked = true
        val state = android.os.Bundle()
        first.saveInstanceState(state)
        first.pause().stop().destroy()

        val second = Robolectric.buildActivity(ScanActivity::class.java).create(state)
        second.get().batteryStatus = BatteryStatus { low }
        second.start().resume()

        assertTrue(torch(second.get()).isChecked)
        assertEquals(View.VISIBLE, batteryLine(second.get()).visibility)
    }

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `the battery line is in Spanish`() {
        val activity = scanning(low)

        torch(activity).isChecked = true

        assertEquals("Batería baja: 15 %", batteryLine(activity).text.toString())
    }

    @Test
    fun `the battery line sits right below the Torch switch`() {
        val activity = scanning(low)
        val parent = torch(activity).parent as ViewGroup

        assertEquals(parent.indexOfChild(torch(activity)) + 1, parent.indexOfChild(batteryLine(activity)))
    }

    @Test
    fun `the battery line is not shown when the battery is fine`() {
        val activity = scanning(charging)

        torch(activity).isChecked = true

        assertEquals(View.GONE, batteryLine(activity).visibility)
        assertEquals(emptyList(), announcements(line))
    }

    @Test
    fun `turning the torch off hides the battery line`() {
        val activity = scanning(low)
        torch(activity).isChecked = true

        torch(activity).isChecked = false

        assertEquals(View.GONE, batteryLine(activity).visibility)
    }

    @Test
    fun `a result hides the battery line`() {
        val activity = scanning(low)
        torch(activity).isChecked = true

        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        assertEquals(View.GONE, batteryLine(activity).visibility)
    }

    @Test
    fun `the battery line goes away at the next read once the battery is no longer low`() {
        var reading: BatteryReading? = low
        val activity = scanning(null) { reading }
        torch(activity).isChecked = true
        assertEquals(View.VISIBLE, batteryLine(activity).visibility)

        reading = charging
        ShadowSystemClock.advanceBy(Duration.ofSeconds(10))
        activity.simulateFrameForTest(DetectionFrame(box = null, decoded = false, timestampMillis = 0L))

        assertEquals(View.GONE, batteryLine(activity).visibility)
        assertTrue(torch(activity).isChecked, "the torch itself stays as the person left it")
    }
}
