package com.sensescan.sample

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Every tone position has its own button that toggles in place between "Play tone: ..."
 * and "Stop tone: ...". Only one tone plays at a time, and each change is announced.
 */
@RunWith(RobolectricTestRunner::class)
class PracticeToneButtonsTest {

    private fun practice(): PracticeActivity = Robolectric.buildActivity(PracticeActivity::class.java).setup().get()

    private fun PracticeActivity.idOf(name: String): Int = resources.getIdentifier(name, "id", packageName)

    private fun PracticeActivity.buttons(containerName: String): List<Button> {
        val id = idOf(containerName)
        assertNotEquals(0, id, "$containerName exists")
        val container = findViewById<ViewGroup>(id)
        return (0 until container.childCount).map { container.getChildAt(it) as Button }
    }

    private fun PracticeActivity.panButtons() = buttons("panToneButtons")

    private fun PracticeActivity.pitchButtons() = buttons("pitchToneButtons")

    private fun manager() = shadowOf(
        ApplicationProvider.getApplicationContext<Context>()
            .getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager,
    )

    private fun announcements(): List<String> =
        manager().sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .flatMap { it.text.map(CharSequence::toString) }

    @Test
    @Config(qualifiers = "en")
    fun `each position has its own Play button, in English`() {
        val activity = practice()

        assertEquals(9, activity.panButtons().size)
        assertEquals("Play tone: far left", activity.panButtons().first().text.toString())
        assertEquals("Play tone: far right", activity.panButtons().last().text.toString())
        assertEquals(5, activity.pitchButtons().size)
        assertEquals("Play tone: top of frame", activity.pitchButtons().first().text.toString())
        assertEquals("Play tone: bottom of frame", activity.pitchButtons().last().text.toString())
    }

    @Test
    @Config(qualifiers = "es")
    fun `each position has its own Play button, in Spanish`() {
        val activity = practice()

        assertEquals("Reproducir tono: extremo izquierdo", activity.panButtons().first().text.toString())
        assertEquals("Reproducir tono: parte superior del encuadre", activity.pitchButtons().first().text.toString())
    }

    @Test
    @Config(qualifiers = "en")
    fun `pressing a button plays its tone and it reads Stop, and pressing it again stops`() {
        val activity = practice()
        val button = activity.panButtons()[0]

        button.performClick()
        assertTrue(activity.toneRenderer.isRunning, "playing")
        assertEquals("Stop tone: far left", button.text.toString())

        button.performClick()
        assertFalse(activity.toneRenderer.isRunning, "stopped")
        assertEquals("Play tone: far left", button.text.toString())
    }

    @Test
    @Config(qualifiers = "es")
    fun `the toggle reads Detener in Spanish`() {
        val activity = practice()
        val button = activity.pitchButtons()[2]

        button.performClick()

        assertEquals("Detener tono: centro", button.text.toString())
    }

    @Test
    @Config(qualifiers = "en")
    fun `starting another tone stops the first and resets its label`() {
        val activity = practice()
        val first = activity.panButtons()[0]
        val second = activity.panButtons()[8]
        val other = activity.pitchButtons()[0]

        first.performClick()
        second.performClick()
        assertEquals("Play tone: far left", first.text.toString())
        assertEquals("Stop tone: far right", second.text.toString())

        other.performClick()
        assertEquals("Play tone: far right", second.text.toString())
        assertEquals("Stop tone: top of frame", other.text.toString())
        assertTrue(activity.toneRenderer.isRunning)
        val labels = (activity.panButtons() + activity.pitchButtons()).map { it.text.toString() }
        assertEquals(1, labels.count { it.startsWith("Stop tone") }, "only one tone is playing")
    }

    @Test
    @Config(qualifiers = "en")
    fun `pausing resets the playing button to Play`() {
        val controller = Robolectric.buildActivity(PracticeActivity::class.java).setup()
        val activity = controller.get()
        val button = activity.panButtons()[3]
        button.performClick()

        controller.pause()

        assertEquals("Play tone: slightly left", button.text.toString())
        assertFalse(activity.toneRenderer.isRunning)
    }

    @Test
    @Config(qualifiers = "en")
    fun `the separate Play tone control at the top is gone`() {
        val activity = practice()

        assertEquals(0, activity.idOf("playStopButton"), "no top Play/Stop control")
    }

    @Test
    @Config(qualifiers = "en")
    fun `each change is announced`() {
        val activity = practice()
        manager().setEnabled(true)
        val before = announcements().size

        activity.panButtons()[0].performClick()
        activity.panButtons()[0].performClick()

        assertEquals(listOf("Playing tone: far left", "Tone stopped"), announcements().drop(before))
    }

    private fun explanationOf(activity: PracticeActivity): TextView {
        val id = activity.idOf("toneToggleExplanation")
        assertNotEquals(0, id, "toneToggleExplanation exists")
        return activity.findViewById(id)
    }

    @Test
    @Config(qualifiers = "en")
    fun `an explanation says what pressing and pressing again does, in English`() {
        val text = explanationOf(practice()).text.toString()

        assertTrue(text.contains("Play tone"), text)
        assertTrue(text.contains("Stop tone"), text)
        assertTrue(text.contains("again"), text)
    }

    @Test
    @Config(qualifiers = "es")
    fun `an explanation says what pressing and pressing again does, in Spanish`() {
        val text = explanationOf(practice()).text.toString()

        assertTrue(text.contains("Reproducir tono"), text)
        assertTrue(text.contains("Detener tono"), text)
        assertTrue(text.contains("otra vez"), text)
    }

    @Test
    @Config(qualifiers = "en")
    fun `the explanation comes before the first tone heading`() {
        val activity = practice()
        val explanation = explanationOf(activity)
        val heading = activity.findViewById<View>(R.id.horizontalStepperHeading)
        val parent = heading.parent as ViewGroup

        assertNotNull(parent)
        assertTrue(parent.indexOfChild(explanation) in 0 until parent.indexOfChild(heading))
        assertNull(activity.findViewById<View>(activity.idOf("moveLeftButton").takeIf { it != 0 } ?: -1))
    }
}
