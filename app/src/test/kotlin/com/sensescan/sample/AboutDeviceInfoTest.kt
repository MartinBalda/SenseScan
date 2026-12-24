package com.sensescan.sample

import android.content.ClipboardManager
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The device report lives in About as a collapsed «Información del dispositivo» section with
 * «Copiar informe», and no longer in Practice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class AboutDeviceInfoTest {

    private fun about(): AboutActivity = Robolectric.buildActivity(AboutActivity::class.java).setup().get()

    private fun view(activity: android.app.Activity, name: String): View? =
        activity.resources.getIdentifier(name, "id", activity.packageName).takeIf { it != 0 }?.let { activity.findViewById(it) }

    private fun lines(activity: AboutActivity): List<TextView> {
        val container = assertNotNull(view(activity, "deviceInfoLines") as? ViewGroup, "the report is a container of lines")
        return (0 until container.childCount).map { container.getChildAt(it) as TextView }
    }

    @Test
    fun `the section heading is a heading read as a collapsed button`() {
        val activity = about()
        val heading = view(activity, "deviceInfoHeading") as TextView
        val info = AccessibilityNodeInfoCompat.obtain()
        ViewCompat.onInitializeAccessibilityNodeInfo(heading, info)

        assertEquals("Device information", heading.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(heading))
        assertEquals(Button::class.java.name, info.className)
        assertEquals("collapsed", ViewCompat.getStateDescription(heading).toString())
        assertEquals(View.GONE, view(activity, "deviceInfoRegion")!!.visibility)
    }

    @Test
    @Config(qualifiers = "es")
    fun `the heading and the copy button are in Spanish`() {
        val activity = about()

        assertEquals("Información del dispositivo", (view(activity, "deviceInfoHeading") as TextView).text.toString())
        assertEquals("Copiar informe", (view(activity, "deviceInfoCopyButton") as Button).text.toString())
    }

    @Test
    fun `a tap expands the section with one view per line`() {
        val activity = about()
        val heading = view(activity, "deviceInfoHeading")!!

        heading.performClick()

        assertEquals(View.VISIBLE, view(activity, "deviceInfoRegion")!!.visibility)
        assertEquals("expanded", ViewCompat.getStateDescription(heading).toString())
        val lines = lines(activity)
        assertTrue(lines.size > 1)
        lines.forEach { assertFalse(it.text.contains("\n"), "one line per view: '${it.text}'") }
        assertTrue(lines.any { it.text.startsWith("Android SDK:") })
    }

    @Test
    fun `copy puts the app version, the language and every line on the clipboard and says so`() {
        val activity = about()
        view(activity, "deviceInfoHeading")!!.performClick()

        (view(activity, "deviceInfoCopyButton") as Button).performClick()

        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip!!.getItemAt(0).text.toString()
        assertTrue(copied.startsWith("SenseScan ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})"), copied)
        assertTrue(copied.contains("App language: "), copied)
        lines(activity).forEach { assertTrue(copied.contains(it.text), "copied: ${it.text}") }
        val status = view(activity, "aboutStatusText") as TextView
        assertEquals(View.VISIBLE, status.visibility)
        assertEquals("Device report copied to the clipboard.", status.text.toString())
    }

    @Test
    fun `the section looks like the result Details card and the copy button has its icon`() {
        val activity = about()
        val heading = view(activity, "deviceInfoHeading") as TextView

        assertNotNull(view(activity, "deviceInfoCard"), "the section sits in a card")
        assertNotNull(heading.compoundDrawablesRelative[0], "the info icon leads the heading")
        assertNotNull(heading.compoundDrawablesRelative[2], "the chevron ends the heading")
        assertNotNull((view(activity, "deviceInfoCopyButton") as Button).compoundDrawablesRelative[0], "the copy icon leads the button")
    }

    @Test
    fun `Practice no longer shows the report or its refresh button`() {
        val practice = Robolectric.buildActivity(PracticeActivity::class.java).setup().get()

        assertNull(view(practice, "capabilityReportLines"))
        assertNull(view(practice, "refreshButton"))
    }
}
