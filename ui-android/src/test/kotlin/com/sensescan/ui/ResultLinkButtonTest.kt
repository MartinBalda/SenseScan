package com.sensescan.ui

import android.app.Application
import android.graphics.Paint
import android.widget.LinearLayout
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A control that opens a web page is a link: announced as one, underlined, still a 48dp target. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResultLinkButtonTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun roleOf(button: android.widget.Button): String =
        AccessibilityNodeInfoCompat.wrap(button.createAccessibilityNodeInfo()).roleDescription.toString()

    @Test
    fun `a link button is underlined, announced as a link and clickable`() {
        val container = LinearLayout(context)
        var clicks = 0

        val button = container.addLinkButton("Patient information") { clicks++ }

        assertEquals("Patient information", button.text.toString())
        assertTrue((button.paintFlags and Paint.UNDERLINE_TEXT_FLAG) != 0)
        assertEquals("Link", roleOf(button))
        assertEquals(1, container.childCount)
        button.performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun `a link button keeps the 48dp touch target`() {
        val button = LinearLayout(context).addLinkButton("Patient information") {}

        assertTrue(button.minHeight >= (48 * context.resources.displayMetrics.density).toInt())
    }

    @Config(qualifiers = "es")
    @Test
    fun `a link button is announced as Enlace in Spanish`() {
        assertEquals("Enlace", roleOf(LinearLayout(context).addLinkButton("Prospecto") {}))
    }
}
