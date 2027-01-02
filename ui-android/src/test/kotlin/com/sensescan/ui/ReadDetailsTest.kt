package com.sensescan.ui

import android.app.Application
import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

/**
 * A "Read details" button right after the result sentence speaks the Details section, and
 * a Settings switch (off by default) does the same right after the sentence. A Wi-Fi password
 * is never part of it. Every value is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ReadDetailsTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val wifiRaw = "WIFI:T:WPA;S:HomeNet;P:hunter2pass;;"
    private val wifi = ScannedContent.Wifi("HomeNet", ScannedContent.WifiSecurity.WPA, hasPassword = true)
    private val plain = ScannedContent.PlainText("hello")

    private fun accessibility() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    @Before
    fun setUp() {
        DetailsReadingStore(context).setEnabled(false)
        accessibility().setEnabled(false)
        accessibility().setTouchExplorationEnabled(false)
    }

    private fun talkBackOn() {
        accessibility().setEnabled(true)
        accessibility().setTouchExplorationEnabled(true)
    }

    private fun scanActivity(shown: Boolean = false): ScanActivity {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        if (shown) controller.resume().visible()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller.get()
    }

    private fun imageActivity(shown: Boolean = false): ImageScanActivity {
        MlKitContext.initializeIfNeeded(context)
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).create().start()
        if (shown) controller.resume().visible()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller.get()
    }

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList

    private fun announcements(): List<String> =
        accessibility().sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .flatMap { it.text.map(CharSequence::toString) }

    // -- The spoken text ---------------------------------------------------------------

    @Test
    fun `the spoken details are the lines in order, one sentence each`() {
        val details = ResultDetailLines(listOf("Format: QR code"), listOf("Product: Tea."), listOf("Network: Home"))

        assertEquals("Format: QR code. Product: Tea. Network: Home", details.spokenText())
        assertEquals("", ResultDetailLines().spokenText())
    }

    // -- The store and the Settings switch ---------------------------------------------

    @Test
    fun `reading the details after the result is off by default and persists`() {
        assertFalse(DetailsReadingStore(context).isEnabled())

        DetailsReadingStore(context).setEnabled(true)

        assertTrue(DetailsReadingStore(context).isEnabled())
    }

    @Test
    fun `Settings has the switch off by default under a heading, and it persists`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()
        val switch = activity.findViewById<Switch>(R.id.readDetailsSwitch)

        assertFalse(switch.isChecked)
        assertEquals("Read details after the result", switch.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(activity.findViewById<TextView>(R.id.resultSectionHeading)))

        switch.isChecked = true

        assertTrue(DetailsReadingStore(context).isEnabled())
        val reopened = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()
        assertTrue(reopened.findViewById<Switch>(R.id.readDetailsSwitch).isChecked)
    }

    @Test
    @Config(qualifiers = "es")
    fun `Settings reads in Spanish`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertEquals("Leer los detalles después del resultado", activity.findViewById<Switch>(R.id.readDetailsSwitch).text.toString())
    }

    // -- Camera screen -----------------------------------------------------------------

    @Test
    fun `camera result offers Read details right after the primary action and speaks the details when pressed`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        val button = activity.findViewById<Button>(R.id.readDetailsButton)
        val useThis = activity.findViewById<Button>(R.id.useThisCodeButton)
        val parent = button.parent as LinearLayout

        assertEquals(View.VISIBLE, button.visibility)
        assertEquals("Read details", button.text.toString())
        assertSame(useThis.parent, parent, "both are among the actions")
        assertEquals(activity.findViewById(R.id.scanAgainButton), parent.getChildAt(0), "the primary action comes first")
        assertEquals(1, parent.indexOfChild(button), "Read details comes right after it")
        assertTrue(parent.indexOfChild(button) < parent.indexOfChild(useThis))
        assertFalse(spoken().any { it.startsWith("Format:") }, "not spoken before the press: ${spoken()}")

        button.performClick()

        assertEquals(activity.shownDetailLines().joinToString(". "), spoken().last())
    }

    @Test
    fun `camera Read details goes through TalkBack when it is on, and the app voice stays quiet`() {
        talkBackOn()
        val activity = scanActivity(shown = true)
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        val text = activity.shownDetailLines().joinToString(". ")

        activity.findViewById<Button>(R.id.readDetailsButton).performClick()

        assertEquals(listOf(text), announcements())
        assertFalse(spoken().contains(text), "spoken: ${spoken()}")
    }

    @Test
    fun `camera Read details is hidden before a result and after Scan again`() {
        val activity = scanActivity()
        val button = activity.findViewById<Button>(R.id.readDetailsButton)
        assertEquals(View.GONE, button.visibility)

        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        assertEquals(View.VISIBLE, button.visibility)

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()
        assertEquals(View.GONE, button.visibility)
    }

    @Test
    fun `a Wi-Fi result never reads its password through Read details`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(wifi, wifiRaw, BarcodeFormatName.QR_CODE)

        activity.findViewById<Button>(R.id.readDetailsButton).performClick()

        assertTrue(spoken().last().contains("HomeNet"), spoken().last())
        assertFalse(spoken().any { it.contains("hunter2pass") }, "spoken: ${spoken()}")
    }

    @Test
    fun `with the setting off the details are not spoken by themselves`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)

        assertFalse(spoken().any { it.startsWith("Format:") }, "spoken: ${spoken()}")
    }

    @Test
    fun `with the setting on the details follow the sentence, without the Wi-Fi password`() {
        DetailsReadingStore(context).setEnabled(true)
        val activity = scanActivity()
        activity.simulateDecodedForTest(wifi, wifiRaw, BarcodeFormatName.QR_CODE)

        val details = activity.shownDetailLines().joinToString(". ")
        val at = spoken().indexOf(details)
        assertTrue(at > 0, "spoken: ${spoken()}")
        assertTrue(spoken().subList(0, at).any { it.contains("HomeNet") }, "the sentence comes first: ${spoken()}")
        assertFalse(spoken().any { it.contains("hunter2pass") }, "spoken: ${spoken()}")
    }

    @Test
    fun `with the setting on and TalkBack on the details are announced once`() {
        talkBackOn()
        DetailsReadingStore(context).setEnabled(true)
        val activity = scanActivity(shown = true)
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf(activity.shownDetailLines().joinToString(". ")), announcements())
    }

    // -- Image screen ------------------------------------------------------------------

    @Test
    fun `image result offers Read details right after the primary action and speaks the details`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        val button = activity.findViewById<Button>(R.id.readDetailsButton)
        val actions = activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer)

        assertEquals(View.VISIBLE, button.visibility)
        assertSame(actions, button.parent, "Read details is among the actions")
        assertEquals(1, actions.indexOfChild(button), "right after the primary action")

        button.performClick()

        assertEquals(activity.shownDetailLines().joinToString(". "), spoken().last())
    }

    @Test
    fun `image Read details is hidden when there is no result`() {
        val activity = imageActivity()

        assertEquals(View.GONE, activity.findViewById<Button>(R.id.readDetailsButton).visibility)
    }

    @Test
    fun `image result reads the details after the sentence when the setting is on, without the password`() {
        DetailsReadingStore(context).setEnabled(true)
        val activity = imageActivity()
        activity.simulateDecodedForTest(wifi, wifiRaw, BarcodeFormatName.QR_CODE)

        val details = activity.shownDetailLines().joinToString(". ")
        assertTrue(spoken().indexOf(details) > 0, "spoken: ${spoken()}")
        assertFalse(spoken().any { it.contains("hunter2pass") }, "spoken: ${spoken()}")
    }

    @Test
    fun `image Read details goes through TalkBack when it is on, and the app voice stays quiet`() {
        talkBackOn()
        val activity = imageActivity(shown = true)
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        val text = activity.shownDetailLines().joinToString(". ")

        activity.findViewById<Button>(R.id.readDetailsButton).performClick()

        assertEquals(listOf(text), announcements())
        assertFalse(spoken().contains(text), "spoken: ${spoken()}")
    }

    @Test
    fun `image details are announced once with the setting on and TalkBack on`() {
        talkBackOn()
        DetailsReadingStore(context).setEnabled(true)
        val activity = imageActivity(shown = true)
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf(activity.shownDetailLines().joinToString(". ")), announcements())
    }

    // -- stop reading without TalkBack -------------------------------------------

    private fun readButton(activity: android.app.Activity) = activity.findViewById<Button>(R.id.readDetailsButton)

    private fun voiceStopped() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).isStopped

    private fun readingEnds() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun `camera button becomes Stop reading while the app voice reads, and pressing it stops the voice`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        val button = readButton(activity)

        button.performClick()
        assertEquals("Stop reading", button.text.toString())
        assertFalse(voiceStopped())

        button.performClick()
        assertTrue(voiceStopped())
        assertEquals("Read details", button.text.toString())
    }

    @Test
    fun `camera button returns to Read details when the reading ends on its own`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        val button = readButton(activity)

        button.performClick()
        readingEnds()

        assertEquals("Read details", button.text.toString())
    }

    @Test
    fun `camera button shows Stop reading for details that follow the sentence automatically`() {
        DetailsReadingStore(context).setEnabled(true)
        val activity = scanActivity()
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        val button = readButton(activity)

        assertEquals("Stop reading", button.text.toString())

        button.performClick()
        assertTrue(voiceStopped())
        assertEquals("Read details", button.text.toString())
    }

    @Test
    fun `with TalkBack on the camera button stays Read details`() {
        talkBackOn()
        val activity = scanActivity(shown = true)
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        val button = readButton(activity)

        button.performClick()

        assertEquals("Read details", button.text.toString())
    }

    @Test
    @Config(qualifiers = "es")
    fun `camera button reads Detener lectura in Spanish while reading`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        val button = readButton(activity)

        button.performClick()

        assertEquals("Detener lectura", button.text.toString())
    }

    @Test
    fun `image button becomes Stop reading while the app voice reads, and pressing it stops the voice`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        val button = readButton(activity)

        button.performClick()
        assertEquals("Stop reading", button.text.toString())

        button.performClick()
        assertTrue(voiceStopped())
        assertEquals("Read details", button.text.toString())
    }

    @Test
    fun `image button shows Stop reading for automatic details and returns when the reading ends`() {
        DetailsReadingStore(context).setEnabled(true)
        val activity = imageActivity()
        activity.simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        val button = readButton(activity)
        assertEquals("Stop reading", button.text.toString())

        readingEnds()

        assertEquals("Read details", button.text.toString())
    }
}
