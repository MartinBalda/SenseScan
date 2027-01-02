package com.sensescan.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.ScrollView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The lookup section sits right after the guidance channels, and Settings opened from
 * the result's "Turn on in Settings" scrolls to it and gives its heading accessibility focus.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ChannelSettingsLookupShortcutTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun settings(extra: Boolean) = Robolectric.buildActivity(
        ChannelSettingsActivity::class.java,
        Intent(context, ChannelSettingsActivity::class.java).apply {
            if (extra) putExtra("com.sensescan.ui.EXTRA_SETTINGS_SCROLL_TO_LOOKUP", true)
        },
    ).setup().get()

    private fun scrollOf(activity: ChannelSettingsActivity): ScrollView {
        val id = activity.resources.getIdentifier("settingsScroll", "id", activity.packageName)
        assertNotEquals(0, id, "settingsScroll exists")
        return activity.findViewById(id)
    }

    private fun touchExploration() {
        val manager = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)
    }

    @Test
    fun `the sections run guidance, product lookup, torch, voice, language, theme`() {
        val activity = settings(extra = false)
        val order = listOf(
            R.id.guidanceSectionHeading,
            R.id.lookupSectionHeading,
            R.id.torchSectionHeading,
            R.id.voiceSectionHeading,
            R.id.languageSectionHeading,
            R.id.themeSectionHeading,
        ).map { id ->
            val heading = activity.findViewById<TextView>(id)
            (heading.parent as ViewGroup).indexOfChild(heading)
        }

        assertEquals(order.sorted(), order, "positions: $order")
    }

    @Test
    fun `the lookup section keeps its controls together right under its heading`() {
        val activity = settings(extra = false)
        val heading = activity.findViewById<TextView>(R.id.lookupSectionHeading)
        val parent = heading.parent as ViewGroup
        val start = parent.indexOfChild(heading)

        assertEquals(
            listOf(R.id.lookupSwitch, R.id.lookupSwitchDescription, R.id.clearSavedDataButton, R.id.clearSavedDataDescription),
            (1..4).map { parent.getChildAt(start + it).id },
        )
    }

    @Test
    fun `the lookup section follows the guidance section's last control`() {
        val activity = settings(extra = false)
        val heading = activity.findViewById<TextView>(R.id.lookupSectionHeading)
        val parent = heading.parent as ViewGroup

        assertEquals(R.id.testVibrationButton, parent.getChildAt(parent.indexOfChild(heading) - 1).id)
    }

    @Test
    fun `opened for the lookup shortcut it scrolls to the lookup heading and focuses it`() {
        touchExploration()

        val activity = settings(extra = true)
        activity.onWindowFocusChanged(true)

        val heading = activity.findViewById<TextView>(R.id.lookupSectionHeading)
        val scroll = scrollOf(activity)
        assertTrue(scroll.scrollY > 0, "scrolled: ${scroll.scrollY}")
        assertTrue(scroll.scrollY <= heading.top, "the heading is in view")
        assertTrue(heading.isAccessibilityFocused, "the lookup heading has accessibility focus")
    }

    @Test
    fun `opened normally it stays at the top and takes no extra focus`() {
        touchExploration()

        val activity = settings(extra = false)

        assertEquals(0, scrollOf(activity).scrollY)
        assertFalse(activity.findViewById<TextView>(R.id.lookupSectionHeading).isAccessibilityFocused)
    }
}
