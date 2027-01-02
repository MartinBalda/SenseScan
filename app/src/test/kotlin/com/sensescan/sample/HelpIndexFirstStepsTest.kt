package com.sensescan.sample

import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The guide index starts with "First steps": a secondary button and, under it, one plain line
 * saying how long it takes, both above the "Topics" heading.
 */
@RunWith(RobolectricTestRunner::class)
abstract class HelpIndexFirstStepsContract internal constructor(
    private val p: Palette,
    private val button: String,
    private val line: String,
    private val topics: String,
) {

    private val activity by lazy { Robolectric.buildActivity(HelpActivity::class.java).setup().get() }

    private fun view(name: String): View = assertNotNull(
        activity.resources.getIdentifier(name, "id", activity.packageName).takeIf { it != 0 }?.let { activity.findViewById<View>(it) },
        name,
    )

    @Test
    fun `the First steps button and its line sit between the title and the Topics heading`() {
        val first = view("helpFirstStepsButton") as Button
        val lineView = view("helpFirstStepsLine") as TextView
        val title = view("helpTitleHeading")
        val topicsHeading = view("helpTopicsHeading") as TextView
        val parent = title.parent as ViewGroup

        assertEquals(button, first.text.toString())
        assertEquals(line, lineView.text.toString())
        assertEquals(topics, topicsHeading.text.toString())
        assertEquals(parent, first.parent)
        assertEquals(parent, lineView.parent)
        assertEquals(parent, topicsHeading.parent)
        val order = listOf(title, first, lineView, topicsHeading).map { parent.indexOfChild(it) }
        assertEquals(order.sorted(), order, "title, button, line, then Topics")
        assertEquals(order[1] + 1, order[2], "the line is right under the button")
    }

    @Test
    fun `the button is secondary, 48dp tall, and the line is plain text in the secondary colour`() {
        val first = view("helpFirstStepsButton") as Button
        val lineView = view("helpFirstStepsLine") as TextView
        val density = activity.resources.displayMetrics.density

        assertTrue(first.minHeight >= (48 * density).toInt(), "48dp target")
        assertEquals(p.textSecondary, lineView.textColors.enabled())
        assertTrue(lineView !is Button && !lineView.isClickable && !lineView.isFocusable, "the line is not an action")
        assertNull(lineView.contentDescription)
        assertEquals(16f, lineView.textSize / activity.resources.displayMetrics.scaledDensity)
    }

    @Test
    fun `the button opens first steps in index mode`() {
        (view("helpFirstStepsButton") as Button).performClick()

        val started = assertNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(FirstStepsActivity::class.java.name, started.component?.className)
        assertEquals(false, started.getBooleanExtra(FirstStepsActivity.EXTRA_FIRST_LAUNCH, true))
        assertTrue(!activity.isFinishing, "the index stays under it")
    }
}

@Config(sdk = [35], qualifiers = "en-notnight")
class LightEnglishHelpIndexFirstStepsTest :
    HelpIndexFirstStepsContract(
        Palette.LIGHT,
        "First steps",
        "The essentials, in a minute and a half.",
        "Topics",
    )

@Config(sdk = [35], qualifiers = "en-night")
class DarkEnglishHelpIndexFirstStepsTest :
    HelpIndexFirstStepsContract(
        Palette.DARK,
        "First steps",
        "The essentials, in a minute and a half.",
        "Topics",
    )

@Config(sdk = [35], qualifiers = "es-notnight")
class LightSpanishHelpIndexFirstStepsTest :
    HelpIndexFirstStepsContract(
        Palette.LIGHT,
        "Primeros pasos",
        "Lo esencial, en un minuto y medio.",
        "Temas",
    )
