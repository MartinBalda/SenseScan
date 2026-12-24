package com.sensescan.sample

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Looper
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * F2: with TalkBack on, the first heading of Practice, Help and About holds accessibility
 * focus when the screen opens, instead of the toolbar's "Navigate up" button. First creation
 * only: a rotation (recreation) must not move the person's place.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class ScreenEntryFocusTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun touchExploration(on: Boolean) {
        val manager = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        manager.setEnabled(on)
        manager.setTouchExplorationEnabled(on)
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    private fun <T : Activity> open(type: Class<T>): ActivityController<T> =
        buildScreen(type).setup().also { settle() }

    private fun focused(controller: ActivityController<*>, headingId: Int) =
        controller.get().findViewById<TextView>(headingId).isAccessibilityFocused

    private fun checkScreen(type: Class<out Activity>, headingId: Int) {
        touchExploration(true)
        assertTrue(focused(open(type), headingId), "heading focused on first creation with touch exploration on")

        touchExploration(false)
        assertFalse(focused(open(type), headingId), "not focused with touch exploration off")

        touchExploration(true)
        val controller = open(type)
        controller.recreate()
        settle()
        assertFalse(focused(controller, headingId), "not focused again after a rotation")
    }

    @Test
    fun `practice focuses its heading on first creation only`() = checkScreen(PracticeActivity::class.java, R.id.practiceTitleHeading)

    @Test
    fun `help focuses its heading on first creation only`() = checkScreen(HelpActivity::class.java, R.id.helpTitleHeading)

    @Test
    fun `a guide topic focuses its heading on first creation only`() =
        checkScreen(GuideTopicActivity::class.java, R.id.guideTopicTitleHeading)

    @Test
    fun `first steps focuses its heading on first creation only`() =
        checkScreen(FirstStepsActivity::class.java, R.id.firstStepsTitleHeading)

    @Test
    fun `about focuses its heading on first creation only`() = checkScreen(AboutActivity::class.java, R.id.aboutTitleHeading)
}
