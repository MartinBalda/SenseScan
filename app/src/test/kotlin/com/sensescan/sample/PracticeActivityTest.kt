package com.sensescan.sample

import android.view.View
import android.widget.TextView
import androidx.core.view.ViewCompat
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** H2: the practice screen carries the whole bench, unchanged in behaviour. */
@RunWith(RobolectricTestRunner::class)
class PracticeActivityTest {

    private fun practice(): PracticeActivity = Robolectric.buildActivity(PracticeActivity::class.java).setup().get()

    @Test
    fun `practice has every bench control`() {
        val activity = practice()

        listOf(
            R.id.panToneButtons, R.id.pitchToneButtons, R.id.toneToggleExplanation,
            R.id.moveCloserButton, R.id.moveFartherButton, R.id.stateSearchingButton, R.id.stateSightedButton,
            R.id.stateAlignedButton, R.id.stateDecodedButton, R.id.stopVibrationButton, R.id.speakSightedButton,
            R.id.speakAlignedButton, R.id.speakDecodedButton, R.id.speakLostButton,
            R.id.speechStatusText,
        ).forEach { id -> assertNotNull(activity.findViewById<View>(id), "control $id on the practice screen") }
    }

    @Test
    fun `practice does not carry the home actions`() {
        val activity = practice()

        listOf(R.id.liveGuidanceButton, R.id.imageScanButton, R.id.practiceButton, R.id.lastResultText).forEach { id ->
            assertNull(activity.findViewById<View>(id), "home control $id is not on the practice screen")
        }
    }

    @Test
    fun `practice title is an accessibility heading`() {
        val activity = practice()

        val title = activity.findViewById<TextView>(R.id.practiceTitleHeading)
        assertEquals(activity.getString(R.string.practice_title), title.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(title))
    }

    @Test
    fun `the speech status line is shown on the practice screen`() {
        // Its quiet start is covered by SpeechStatusAnnouncementTest; here only that the
        // line moved along with the voice controls.
        val activity = practice()

        val status = activity.findViewById<TextView>(R.id.speechStatusText)
        assertTrue(status.text.isNotEmpty(), "the status line is filled in")
    }
}
