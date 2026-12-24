package com.sensescan.sample

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.ViewCompat
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * H3: each practice heading names the sense it is about, and is followed directly by a
 * one-line explanation, so TalkBack reads "heading, then what it is" in order.
 */
@RunWith(RobolectricTestRunner::class)
class PracticeHeadingsTest {

    private class Section(val heading: String, val explanation: String, val english: String, val spanish: String)

    private val sections = listOf(
        Section("horizontalStepperHeading", "horizontalStepperExplanation", "Tone: left and right", "Tono: izquierda y derecha"),
        Section("verticalStepperHeading", "verticalStepperExplanation", "Tone: up and down", "Tono: arriba y abajo"),
        Section("proximityStepperHeading", "proximityStepperExplanation", "Vibration: distance", "Vibración: distancia"),
        Section("stateSelectorHeading", "stateSelectorExplanation", "Vibration: guidance states", "Vibración: estados de la guía"),
        Section("speechSectionHeading", "speechSectionExplanation", "Voice: guidance phrases", "Voz: frases de la guía"),
    )

    private fun view(activity: PracticeActivity, name: String): View? =
        activity.resources.getIdentifier(name, "id", activity.packageName)
            .takeIf { it != 0 }?.let { activity.findViewById(it) }

    private fun check(pick: (Section) -> String) {
        val activity = Robolectric.buildActivity(PracticeActivity::class.java).setup().get()
        sections.forEach { section ->
            val heading = view(activity, section.heading) as TextView
            assertEquals(pick(section), heading.text.toString())
            assertTrue(ViewCompat.isAccessibilityHeading(heading), "${section.heading} is a heading")

            val explanation = view(activity, section.explanation) as? TextView
            assertNotNull(explanation, "${section.explanation} exists")
            assertTrue(explanation.text.isNotBlank(), "${section.explanation} says something")
            val parent = heading.parent as ViewGroup
            assertEquals(
                parent.indexOfChild(heading) + 1,
                parent.indexOfChild(explanation),
                "${section.explanation} comes right after its heading",
            )
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `headings name the sense and are explained, in English`() = check { it.english }

    @Test
    @Config(qualifiers = "es")
    fun `headings name the sense and are explained, in Spanish`() = check { it.spanish }
}
