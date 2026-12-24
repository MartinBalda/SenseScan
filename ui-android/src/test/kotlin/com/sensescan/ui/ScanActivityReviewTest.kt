package com.sensescan.ui

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * H10: with TalkBack on, the delayed first-time hint dies with the pause and is not marked seen,
 * and the title takes accessibility focus on first entry only, never on later returns.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en")
class ScanActivityReviewTest {

    private val title = "Scan with the camera"
    private val hint = "Move the phone slowly; the sounds guide you to the code."

    private fun context() = ApplicationProvider.getApplicationContext<Context>()

    private fun manager() = shadowOf(context().getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    private fun talkBackOn() {
        manager().setEnabled(true)
        manager().setTouchExplorationEnabled(true)
    }

    private fun announcements(): List<String> =
        manager().sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .flatMap { it.text.map(CharSequence::toString) }

    private fun View.descendants(): List<View> =
        listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).descendants() } else emptyList()

    private fun ScanActivity.titleView() =
        window.decorView.descendants().filterIsInstance<TextView>().first { it.text.toString() == title }

    private fun seconds(n: Long) = ShadowLooper.idleMainLooper(n, TimeUnit.SECONDS)

    @Test
    fun `leaving within the delay announces nothing and does not mark the hint seen`() {
        talkBackOn()
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().visible()
        seconds(1)

        controller.pause()
        seconds(5)

        assertEquals(emptyList(), announcements())
        assertFalse(FirstTimeHintStore(context()).isSeen(), "not seen")
        controller.stop().destroy()
    }

    @Test
    fun `resuming again after an early pause announces the hint once`() {
        talkBackOn()
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().visible()
        seconds(1)
        controller.pause()
        seconds(5)

        controller.resume()
        seconds(5)
        controller.pause().resume()
        seconds(5)

        assertEquals(listOf(hint), announcements())
        assertTrue(FirstTimeHintStore(context()).isSeen(), "seen once it fired")
        controller.pause().stop().destroy()
    }

    @Test
    fun `the first resume focuses the title and a later resume does not move focus`() {
        talkBackOn()
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().visible()
        seconds(2)
        val titleView = controller.get().titleView()
        assertNotNull(titleView)
        assertTrue(titleView.isAccessibilityFocused, "first entry focuses the title")

        titleView.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS, null)
        controller.pause().resume()
        seconds(2)

        assertFalse(titleView.isAccessibilityFocused, "a return keeps TalkBack where it was")
        controller.pause().stop().destroy()
    }
}
