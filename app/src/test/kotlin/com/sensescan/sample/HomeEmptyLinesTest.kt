package com.sensescan.sample

import android.app.Application
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The last result and the status line on home take no room while they are empty, so the scan
 * card leaves no blank gap, and a line is shown before it is announced: Android drops an
 * announcement from a view that is not shown.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeEmptyLinesTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    /** Records whether the line was visible at the moment it was announced. */
    private class RecordingLine : TextView(ApplicationProvider.getApplicationContext()) {
        val visibleWhenAnnounced = mutableListOf<Boolean>()

        override fun announceForAccessibility(text: CharSequence?) {
            visibleWhenAnnounced += visibility == View.VISIBLE
        }
    }

    @Test
    fun `a fresh home screen says nothing was scanned yet and hides the status line, in portrait`() {
        assertFreshHome("You have not scanned a code yet.")
    }

    @Test
    @Config(qualifiers = "land")
    fun `a fresh home screen says nothing was scanned yet and hides the status line, in landscape`() {
        assertFreshHome("You have not scanned a code yet.")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the empty last result reads in Spanish`() {
        assertFreshHome("Aún no escaneaste ningún código.")
    }

    @Test
    fun `a line with text is shown, and hidden again once it is emptied`() {
        val line = TextView(context)

        line.showLine("Last result: Ontario health card")
        assertEquals(View.VISIBLE, line.visibility)
        assertEquals("Last result: Ontario health card", line.text.toString())

        line.showLine("")
        assertEquals(View.GONE, line.visibility)
        assertEquals("", line.text.toString())
    }

    @Test
    fun `a hidden line is shown before it is announced, so the announcement is not dropped`() {
        val line = RecordingLine().apply { visibility = View.GONE }

        line.showAndAnnounce("Scan cancelled")

        assertEquals(listOf(true), line.visibleWhenAnnounced)
        assertEquals("Scan cancelled", line.text.toString())
    }

    /** The empty last result is visible text, not a blank card. */
    private fun assertFreshHome(empty: String) {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val last = activity.findViewById<TextView>(R.id.lastResultText)
        assertEquals(View.VISIBLE, last.visibility, "lastResultText")
        assertEquals(empty, last.text.toString())
        assertEquals(View.GONE, activity.findViewById<TextView>(R.id.scanStatusText).visibility, "scanStatusText")
    }
}
