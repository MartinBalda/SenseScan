package com.sensescan.sample

import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboMenuItem
import kotlin.test.Test
import kotlin.test.assertTrue

/** The practice screen has an up arrow that goes back, like the guide and About. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class PracticeUpArrowTest {

    @Test
    fun `the up arrow is shown and finishes the screen`() {
        val activity = Robolectric.buildActivity(PracticeActivity::class.java).setup().get()

        assertTrue(activity.supportActionBar?.displayOptions?.and(androidx.appcompat.app.ActionBar.DISPLAY_HOME_AS_UP) != 0, "up arrow enabled")
        activity.onMenuItemSelected(android.view.Window.FEATURE_OPTIONS_PANEL, RoboMenuItem(android.R.id.home))

        assertTrue(activity.isFinishing, "went back")
    }
}
