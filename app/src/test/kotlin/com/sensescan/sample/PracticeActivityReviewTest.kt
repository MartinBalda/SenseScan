package com.sensescan.sample

import android.content.Context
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

/**
 * H10: coming back to the practice screen starts the distance stepper from "searching" again,
 * and one distance press sends one announcement, so the second never cuts off the first.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class PracticeActivityReviewTest {

    private fun manager() = shadowOf(
        ApplicationProvider.getApplicationContext<Context>()
            .getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager,
    )

    private fun announcements(): List<String> =
        manager().sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .flatMap { it.text.map(CharSequence::toString) }

    private fun PracticeActivity.click(id: Int) = findViewById<Button>(id).performClick()

    private fun PracticeActivity.stateText(): String = findViewById<TextView>(R.id.stateLabel).text.toString()

    @Test
    fun `after a pause and resume the distance stepper starts searching, not the old pattern`() {
        val controller = Robolectric.buildActivity(PracticeActivity::class.java).setup()
        val activity = controller.get()
        activity.click(R.id.stateAlignedButton)

        controller.pause().resume()
        activity.click(R.id.moveCloserButton)

        assertEquals(
            activity.getString(R.string.state_label, activity.getString(R.string.state_searching)),
            activity.stateText(),
        )
    }

    @Test
    fun `one distance press sends one announcement with the proximity and the pattern it started`() {
        val activity = Robolectric.buildActivity(PracticeActivity::class.java).setup().get()
        manager().setEnabled(true)
        val before = announcements().size

        activity.click(R.id.moveCloserButton)

        val sent = announcements().drop(before)
        assertEquals(1, sent.size, "one announcement, got $sent")
        val proximity = activity.findViewById<TextView>(R.id.proximityLabel).text.toString()
        assertEquals(true, sent.single().contains(proximity), sent.single())
        assertEquals(true, sent.single().contains(activity.stateText()), sent.single())
    }
}
