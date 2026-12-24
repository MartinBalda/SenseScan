package com.sensescan.sample

import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.TextView
import androidx.core.view.ViewCompat
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * H9: a tone stepper starts the tone, the distance stepper starts the searching pattern,
 * and the direction phrases can be heard on demand, spoken exactly as the guidance says them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class PracticeActivityH9Test {

    private fun practice(): PracticeActivity = Robolectric.buildActivity(PracticeActivity::class.java).setup().get()

    private fun PracticeActivity.click(id: Int) = findViewById<Button>(id).performClick()

    private fun PracticeActivity.stateText(): String = findViewById<TextView>(R.id.stateLabel).text.toString()

    /** Opens the screen with the speech engine started, and returns what a button press makes it say. */
    private fun spokenAfter(id: Int): String? {
        val activity = practice()
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance()
        shadowOf(tts).onInitListener.onInit(TextToSpeech.SUCCESS)
        activity.click(id)
        return shadowOf(tts).lastSpokenText
    }

    @Test
    fun `the distance stepper starts the searching pattern when none is active`() {
        val activity = practice()

        activity.click(R.id.moveCloserButton)

        assertEquals(
            activity.getString(R.string.state_label, activity.getString(R.string.state_searching)),
            activity.stateText(),
        )
    }

    @Test
    fun `the distance stepper keeps the pattern that is already active`() {
        val activity = practice()
        activity.click(R.id.stateAlignedButton)

        activity.click(R.id.moveFartherButton)

        assertEquals(
            activity.getString(R.string.state_label, activity.getString(R.string.state_aligned)),
            activity.stateText(),
        )
    }

    @Test
    fun `the direction cues section has a heading and an explanation`() {
        val activity = practice()

        val heading = activity.findViewById<TextView>(R.id.directionSectionHeading)
        assertNotNull(heading)
        assertEquals("Voice: direction cues", heading.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(heading))
        assertNotNull(activity.findViewById<TextView>(R.id.directionSectionExplanation))
    }

    @Test
    fun `the direction buttons speak the guidance phrases`() {
        listOf(
            R.id.speakDirectionLeftButton to "Left",
            R.id.speakDirectionRightButton to "Right",
            R.id.speakDirectionUpButton to "Up",
            R.id.speakDirectionDownButton to "Down",
            R.id.speakDirectionCloserButton to "Closer",
            R.id.speakTooCloseButton to "Move back a little",
        ).forEach { (id, phrase) -> assertEquals(phrase, spokenAfter(id), "button $id") }
    }

    @Test
    @Config(qualifiers = "es")
    fun `the direction buttons speak the Spanish guidance phrases`() {
        assertEquals("Izquierda", spokenAfter(R.id.speakDirectionLeftButton))
        assertEquals("Aléjate un poco", spokenAfter(R.id.speakTooCloseButton))
    }
}
