package com.sensescan.sample

import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * "First steps": six numbered steps, each an accessibility heading and one short paragraph, with
 * the practice button inside step 2. It has two modes. On first launch it has "Skip" in the
 * toolbar, no up arrow and a "Get started" button, and every way out returns to home. Opened from
 * the guide index it is an ordinary guide screen: the up arrow, no "Skip", no "Get started".
 */
@RunWith(RobolectricTestRunner::class)
class FirstStepsActivityTest {

    private fun firstLaunch() = firstSteps(firstLaunch = true)

    private fun fromIndex() = firstSteps(firstLaunch = false)

    private fun content(activity: FirstStepsActivity): List<View> {
        val container = activity.findViewById<ViewGroup>(R.id.firstStepsContent)
        return (0 until container.childCount).map { container.getChildAt(it) }.filter { it.visibility != View.GONE }
    }

    private fun isHeading(view: View) = view is TextView && view !is Button && ViewCompat.isAccessibilityHeading(view)

    private fun headings(activity: FirstStepsActivity) = content(activity).filter(::isHeading).map { (it as TextView).text.toString() }

    private fun paragraphs(activity: FirstStepsActivity) =
        content(activity).filter { it is TextView && it !is Button && !isHeading(it) }.map { (it as TextView).text.toString() }

    private fun toolbar(activity: FirstStepsActivity) = activity.findViewById<Toolbar>(R.id.toolbar)

    private fun skip(activity: FirstStepsActivity) = activity.findViewById<Button>(R.id.firstStepsSkipButton)

    private fun start(activity: FirstStepsActivity) = activity.findViewById<Button>(R.id.firstStepsStartButton)

    private fun dp(activity: FirstStepsActivity, value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    // --- Content ---------------------------------------------------------------------------

    @Test
    @Config(qualifiers = "en")
    fun `the title and the six numbered steps are headings in order in English`() {
        val activity = fromIndex()

        val title = activity.findViewById<TextView>(R.id.firstStepsTitleHeading)
        assertEquals("First steps in SenseScan", title.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(title), "the title is a heading")
        assertEquals(
            listOf(
                "1. Scan with the camera",
                "2. Practice",
                "3. Read from an image or file",
                "4. The result",
                "5. The actions",
                "6. Settings and help",
            ),
            headings(activity),
        )
    }

    @Test
    @Config(qualifiers = "es")
    fun `the title and the six numbered steps are headings in order in Spanish`() {
        val activity = fromIndex()

        assertEquals("Primeros pasos en SenseScan", activity.findViewById<TextView>(R.id.firstStepsTitleHeading).text.toString())
        assertEquals(
            listOf(
                "1. Escanear con la cámara",
                "2. Practicar",
                "3. Leer desde una imagen o un archivo",
                "4. El resultado",
                "5. Las acciones",
                "6. Configuración y ayuda",
            ),
            headings(activity),
        )
    }

    @Test
    @Config(qualifiers = "en")
    fun `each step has one paragraph that names the labels the app really shows, in English`() {
        assertEquals(
            listOf(
                "On the home screen, choose \"Scan with the camera\" and point the back camera at the code. You do not need " +
                    "to see the screen: sound, vibration and voice guide you. When you hear \"Hold still\" and feel a " +
                    "continuous vibration, keep the phone still.",
                "If it is your first time, practice to learn what the sounds and vibrations mean before you scan.",
                "If you have a photo, a screenshot or a document with a code, choose \"Read code from an image or file\". " +
                    "You can also share it from another app and choose \"Read with SenseScan\".",
                "SenseScan tells you what the code is in one sentence, for example \"Link to example.com, QR code\". If a " +
                    "link looks suspicious, it warns you. The details are further down.",
                "Some results have buttons, such as \"Open link\" or \"Add to contacts\". Nothing happens until you tap " +
                    "one, and each action ends in a screen or a dialog where you decide.",
                "In \"Settings\" you adjust the sounds, the vibration and the voice. To learn more about each topic, open " +
                    "\"How to use SenseScan\" on the home screen.",
            ),
            paragraphs(fromIndex()),
        )
    }

    @Test
    @Config(qualifiers = "es")
    fun `each step has one paragraph that names the labels the app really shows, in Spanish`() {
        assertEquals(
            listOf(
                "En la pantalla de inicio, elige \"Escanear con la cámara\" y apunta la cámara trasera hacia el código. No " +
                    "necesitas ver la pantalla: el sonido, la vibración y la voz te guían. Cuando escuches \"Mantén la " +
                    "posición\" y sientas una vibración continua, mantén quieto el teléfono.",
                "Si es tu primera vez, practica para aprender qué significan los sonidos y las vibraciones antes de escanear.",
                "Si tienes una foto, una captura o un documento con un código, elige \"Leer código de una imagen o archivo\". " +
                    "También puedes compartirlo desde otra app y elegir \"Leer con SenseScan\".",
                "SenseScan te dice qué es el código con una frase, por ejemplo \"Enlace a example.com, código QR\". Si un " +
                    "enlace parece sospechoso, te avisa. Más abajo están los detalles.",
                "Algunos resultados tienen botones, como \"Abrir enlace\" o \"Agregar a contactos\". No pasa nada hasta que " +
                    "tocas uno, y cada acción termina en una pantalla o un diálogo donde decides tú.",
                "En \"Configuración\" ajustas los sonidos, la vibración y la voz. Para saber más de cada tema, abre " +
                    "\"Cómo usar SenseScan\" en la pantalla de inicio.",
            ),
            paragraphs(fromIndex()),
        )
    }

    @Test
    @Config(qualifiers = "en")
    fun `every paragraph is at most 420 characters with no placeholder left, in English`() = checkParagraphRules()

    @Test
    @Config(qualifiers = "es")
    fun `every paragraph is at most 420 characters with no placeholder left, in Spanish`() = checkParagraphRules()

    private fun checkParagraphRules() {
        val texts = paragraphs(fromIndex())

        assertEquals(6, texts.size)
        texts.forEach { text ->
            assertTrue(text.length <= 420, "${text.length} characters: $text")
            assertFalse(text.contains('%'), "a placeholder is left in: $text")
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `the views read in this order, the practice button inside step 2 and Get started last`() {
        val activity = firstLaunch()

        val kinds = content(activity).map {
            when {
                it.id == R.id.firstStepsPracticeButton -> "practice"
                it.id == R.id.firstStepsStartButton -> "start"
                isHeading(it) -> "heading"
                else -> "paragraph"
            }
        }

        assertEquals(
            listOf(
                "heading", "paragraph", "heading", "paragraph", "practice", "heading", "paragraph", "heading", "paragraph",
                "heading", "paragraph", "heading", "paragraph", "start",
            ),
            kinds,
        )
    }

    @Test
    @Config(qualifiers = "en")
    fun `the title is 24sp and the step headings are medium weight`() {
        val activity = fromIndex()

        val title = activity.findViewById<TextView>(R.id.firstStepsTitleHeading)
        assertEquals(24f, title.textSize / activity.resources.displayMetrics.scaledDensity)
        content(activity).filter(::isHeading).forEach {
            assertEquals(18f, (it as TextView).textSize / activity.resources.displayMetrics.scaledDensity)
        }
    }

    // --- Practice --------------------------------------------------------------------------

    @Test
    @Config(qualifiers = "en")
    fun `the practice button reads as the practice label, is 48dp tall and opens the practice screen`() {
        val activity = firstLaunch()
        val practice = activity.findViewById<Button>(R.id.firstStepsPracticeButton)

        assertEquals("Practice sounds and vibrations", practice.text.toString())
        assertTrue(practice.minHeight >= dp(activity, 48))

        practice.performClick()

        assertEquals(PracticeActivity::class.java.name, shadowOf(activity).nextStartedActivity?.component?.className)
        assertFalse(activity.isFinishing, "practice sits on top of the first steps")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the practice button is in Spanish`() {
        assertEquals(
            "Practicar sonidos y vibraciones",
            firstLaunch().findViewById<Button>(R.id.firstStepsPracticeButton).text.toString(),
        )
    }

    // --- First launch mode -----------------------------------------------------------------

    @Test
    @Config(qualifiers = "en")
    fun `on first launch the toolbar has Skip of at least 48dp and no up arrow, and Get started ends the page`() {
        val activity = firstLaunch()

        val skip = skip(activity)
        assertEquals(View.VISIBLE, skip.visibility)
        assertEquals("Skip", skip.text.toString())
        assertTrue(skip.minHeight >= dp(activity, 48), "Skip is at least 48dp tall")
        assertTrue(skip.minWidth >= dp(activity, 48), "Skip is at least 48dp wide")
        assertEquals(toolbar(activity), skip.parent, "Skip is in the toolbar")
        assertNull(toolbar(activity).navigationIcon, "no up arrow")
        assertEquals(0, activity.supportActionBar!!.displayOptions and androidx.appcompat.app.ActionBar.DISPLAY_HOME_AS_UP)
        val start = start(activity)
        assertEquals(View.VISIBLE, start.visibility)
        assertEquals("Get started", start.text.toString())
        assertTrue(start.minHeight >= dp(activity, 64), "Get started is 64dp tall")
        assertNotNull(start.compoundDrawablesRelative[2], "Get started ends with a forward arrow")
        assertEquals(content(activity).last(), start, "Get started is the last view")
    }

    @Test
    @Config(qualifiers = "es")
    fun `on first launch Skip and Get started are in Spanish`() {
        val activity = firstLaunch()

        assertEquals("Omitir", skip(activity).text.toString())
        assertEquals("Empezar", start(activity).text.toString())
    }

    @Test
    fun `Skip finishes the screen`() {
        val activity = firstLaunch()

        skip(activity).performClick()

        assertTrue(activity.isFinishing)
    }

    @Test
    fun `Get started finishes the screen`() {
        val activity = firstLaunch()

        start(activity).performClick()

        assertTrue(activity.isFinishing)
    }

    @Test
    fun `Back finishes the screen on first launch`() {
        val activity = firstLaunch()

        activity.onBackPressedDispatcher.onBackPressed()

        assertTrue(activity.isFinishing)
    }

    @Test
    fun `a rotation keeps the first launch mode`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val controller = Robolectric.buildActivity(FirstStepsActivity::class.java, FirstStepsActivity.intent(context, true)).setup()

        controller.recreate()

        val activity = controller.get()
        assertEquals(View.VISIBLE, skip(activity).visibility)
        assertNull(toolbar(activity).navigationIcon)
        assertEquals(View.VISIBLE, start(activity).visibility)
    }

    // --- Index mode ------------------------------------------------------------------------

    @Test
    fun `opened from the index it is the default mode, with the up arrow and no Skip or Get started`() {
        val default = Robolectric.buildActivity(FirstStepsActivity::class.java).setup().get()

        listOf(default, fromIndex()).forEach { activity ->
            assertNotNull(toolbar(activity).navigationIcon, "up arrow")
            assertTrue(activity.supportActionBar!!.displayOptions and androidx.appcompat.app.ActionBar.DISPLAY_HOME_AS_UP != 0)
            assertNotEquals(View.VISIBLE, skip(activity).visibility, "no Skip")
            assertNotEquals(View.VISIBLE, start(activity).visibility, "no Get started")
            assertEquals(R.id.firstStepsPracticeButton, content(activity).single { it is Button }.id, "only practice is left")
        }
    }

    @Test
    fun `the up arrow and Back finish the screen when opened from the index`() {
        val up = fromIndex()
        assertTrue(up.onSupportNavigateUp())
        assertTrue(up.isFinishing)

        val back = fromIndex()
        back.onBackPressedDispatcher.onBackPressed()
        assertTrue(back.isFinishing)
    }

    private fun assertNotEquals(expected: Int, actual: Int, message: String) = assertTrue(expected != actual, message)
}
