package com.sensescan.sample

import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * H1: the practice tone must not keep playing once the screen stops being visible --
 * it used to run on into live scanning, on top of the search tones.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(qualifiers = "en")
class PracticeActivityToneTest {

    @Test
    fun `pausing the screen stops the practice tone and resets the button label`() {
        val controller = Robolectric.buildActivity(PracticeActivity::class.java).create().start().resume()
        val activity = controller.get()

        val button = activity.findViewById<android.view.ViewGroup>(R.id.panToneButtons).getChildAt(0) as android.widget.Button
        button.performClick()
        assertTrue(activity.toneRenderer.isRunning, "precondition: the tone is playing")
        assertEquals("Stop tone: far left", button.text.toString())

        controller.pause()

        assertFalse(activity.toneRenderer.isRunning)
        assertEquals("Play tone: far left", button.text.toString())
    }
}
