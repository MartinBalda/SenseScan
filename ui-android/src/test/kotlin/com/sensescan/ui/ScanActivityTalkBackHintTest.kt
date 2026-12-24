package com.sensescan.ui

import android.content.Context
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import androidx.camera.view.PreviewView
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * H9: the scan title is an accessibility heading that takes the first accessibility focus
 * (not the camera preview), and with TalkBack on the first-time hint goes through the
 * accessibility system after the title, not through the app's own voice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en")
class ScanActivityTalkBackHintTest {

    private val title = "Scan with the camera"
    private val hint = "Move the phone slowly; the sounds guide you to the code."

    private fun manager() = shadowOf(
        ApplicationProvider.getApplicationContext<Context>()
            .getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager,
    )

    private fun talkBack(on: Boolean) {
        manager().setEnabled(on)
        manager().setTouchExplorationEnabled(on)
    }

    private fun View.descendants(): List<View> =
        listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).descendants() } else emptyList()

    private fun ScanActivity.titleViews() =
        window.decorView.descendants().filterIsInstance<TextView>().filter { it.text.toString() == title }

    private fun announcements(): List<String> =
        manager().sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .flatMap { it.text.map(CharSequence::toString) }

    /** Opens the screen, starts the speech engine, lets pending posts run; returns what the app voice said. */
    private fun open(): String? {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().visible()
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance()
        shadowOf(tts).onInitListener.onInit(TextToSpeech.SUCCESS)
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS)
        val spoken = shadowOf(tts).lastSpokenText
        controller.pause().stop().destroy()
        return spoken
    }

    @Test
    fun `the visible title is one accessibility heading`() {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().get()

        val titles = activity.titleViews()

        assertEquals(1, titles.size, "exactly one visible title")
        assertTrue(ViewCompat.isAccessibilityHeading(titles.single()))
    }

    @Test
    fun `the title comes before the camera preview in traversal order`() {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().get()
        val all = activity.findViewById<ViewGroup>(android.R.id.content).descendants()

        val titleIndex = all.indexOfFirst { it is TextView && it.text.toString() == title }
        val previewIndex = all.indexOfFirst { it is PreviewView }

        assertTrue(titleIndex in 0 until previewIndex, "title $titleIndex before preview $previewIndex")
    }

    private var announcementsBefore = 0

    /** Opens the screen, decodes a code, moves focus to "Scan again" and taps it. */
    private fun scanAgainAfterAResult(): ScanActivity {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().visible()
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance()
        shadowOf(tts).onInitListener.onInit(TextToSpeech.SUCCESS)
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS)
        val activity = controller.get()
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS)
        announcementsBefore = announcements().size
        val button = activity.findViewById<View>(R.id.scanAgainButton)
        button.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        button.performClick()
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS)
        return activity
    }

    @Test
    fun `with TalkBack on scan again moves focus to the title and announces the hint`() {
        talkBack(true)
        val activity = scanAgainAfterAResult()

        assertTrue(activity.titleViews().single().isAccessibilityFocused, "the title holds accessibility focus")
        assertEquals(listOf(hint), announcements().drop(announcementsBefore))
    }

    @Test
    fun `with TalkBack off scan again speaks the hint`() {
        talkBack(false)
        scanAgainAfterAResult()

        assertEquals(hint, shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).lastSpokenText)
    }

    @Test
    fun `with TalkBack on the title takes accessibility focus`() {
        talkBack(true)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().visible()
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS)

        val titleView = controller.get().titleViews().firstOrNull()

        assertNotNull(titleView, "a visible title view")
        assertTrue(titleView.isAccessibilityFocused, "the title holds accessibility focus")
        controller.pause().stop().destroy()
    }

    @Test
    fun `with TalkBack on the hint is announced through accessibility and not spoken by the app`() {
        talkBack(true)

        val spoken = open()

        assertEquals(listOf(hint), announcements())
        assertNull(spoken, "the app voice stays silent")
    }

    @Test
    fun `with TalkBack on the hint is announced on every open`() {
        talkBack(true)
        open()
        open()

        assertEquals(listOf(hint, hint), announcements())
    }

    @Test
    fun `with TalkBack off the hint is spoken by the app and not announced`() {
        talkBack(false)

        val spoken = open()

        assertEquals(hint, spoken)
        assertEquals(emptyList(), announcements())
    }

    @Test
    fun `with TalkBack off the hint is spoken on every open`() {
        talkBack(false)
        open()

        assertEquals(hint, open())
        assertEquals(emptyList(), announcements())
    }
}
