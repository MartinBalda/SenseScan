package com.sensescan.sample

import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The in-app guide: an index of ten topics, each opening on its own screen with a real
 * accessibility heading followed by short one-paragraph views, in English and Spanish. The
 * wording the guide quotes (on-screen labels, spoken phrases, warnings) is checked against
 * what the app really shows, in the same language, so a quoted label cannot drift from the app.
 */
@RunWith(RobolectricTestRunner::class)
class HelpActivityTest {

    private fun index(): HelpActivity = Robolectric.buildActivity(HelpActivity::class.java).setup().get()

    private fun view(activity: HelpActivity, name: String): View? =
        activity.resources.getIdentifier(name, "id", activity.packageName)
            .takeIf { it != 0 }?.let { activity.findViewById(it) }

    private fun rows(activity: HelpActivity): List<Button> {
        val container = assertNotNull(view(activity, "helpTopics") as? ViewGroup, "the topic rows container")
        return (0 until container.childCount).map { container.getChildAt(it) }.filterIsInstance<Button>()
    }

    private fun checkIndex(topicsHeading: String, expected: List<String>) {
        val activity = index()

        val heading = view(activity, "helpTopicsHeading") as? TextView
        assertEquals(topicsHeading, heading?.text?.toString())
        assertTrue(heading != null && ViewCompat.isAccessibilityHeading(heading), "Topics is a heading")
        val rows = rows(activity)
        assertEquals(expected, rows.map { it.text.toString() })
        val parent = heading!!.parent as ViewGroup
        val container = rows.first().parent as ViewGroup
        assertTrue(parent.indexOfChild(heading) < parent.indexOfChild(container), "the heading is above the rows")
        rows.forEach { row ->
            val drawables = row.compoundDrawablesRelative
            assertNotNull(drawables[0], "${row.text} has a leading icon")
            assertNotNull(drawables[2], "${row.text} has a trailing chevron")
            assertTrue(row.minHeight >= (48 * row.resources.displayMetrics.density).toInt(), "${row.text} is at least 48dp tall")
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `the index lists the ten topics in order in English`() = checkIndex(
        "Topics",
        listOf(
            "Scanning with the camera",
            "More than one code",
            "Reading from an image or file",
            "The result",
            "Link warnings",
            "Products",
            "Code types and payments",
            "Actions",
            "Settings",
            "Accessibility tips",
        ),
    )

    @Test
    @Config(qualifiers = "es")
    fun `the index lists the ten topics in order in Spanish`() = checkIndex(
        "Temas",
        listOf(
            "Escanear con la cámara",
            "Más de un código",
            "Leer desde una imagen o un archivo",
            "El resultado",
            "Avisos en enlaces",
            "Productos",
            "Tipos de código y pagos",
            "Acciones",
            "Configuración",
            "Consejos de accesibilidad",
        ),
    )

    @Test
    @Config(qualifiers = "en")
    fun `tapping a row opens that topic`() {
        val activity = index()

        rows(activity).forEachIndexed { position, row ->
            row.performClick()

            val started = assertNotNull(shadowOf(activity).nextStartedActivity, "row $position starts a screen")
            assertEquals("com.sensescan.sample.GuideTopicActivity", started.component?.className)
            assertEquals(GuideTopic.entries[position].name, started.getStringExtra(GuideTopicActivity.EXTRA_TOPIC))
            assertFalse(activity.isFinishing, "the index stays under the topic")
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `the screen title is a heading too and the icon above it is decorative`() {
        val activity = index()

        val title = view(activity, "helpTitleHeading") as? TextView
        assertEquals("How to use SenseScan", title?.text?.toString())
        assertTrue(title != null && ViewCompat.isAccessibilityHeading(title))

        val icon = assertNotNull(view(activity, "appIcon") as? ImageView, "the icon is on the screen")
        assertNotNull(icon.drawable, "the icon shows the launcher artwork")
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, icon.importantForAccessibility)
        assertNull(icon.contentDescription)
        val parent = title!!.parent as ViewGroup
        assertTrue(icon.parent === parent && parent.indexOfChild(icon) < parent.indexOfChild(title), "the icon is above the title")
    }

    // One screen per topic.

    private fun checkTopicHeadings(expected: List<String>) {
        GuideTopic.entries.forEachIndexed { position, topic ->
            val activity = topicScreen(topic)

            val title = activity.findViewById<TextView>(R.id.guideTopicTitleHeading)
            assertEquals(expected[position], title.text.toString())
            assertTrue(ViewCompat.isAccessibilityHeading(title), "$topic title is a heading")
            assertEquals(expected[position], activity.title.toString())
            assertTrue(topicParagraphs(activity).isNotEmpty(), "$topic has text")
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `each topic screen is headed by its topic in English`() = checkTopicHeadings(
        listOf(
            "Scanning with the camera", "More than one code", "Reading from an image or file", "The result",
            "Link warnings", "Products", "Code types and payments", "Actions", "Settings", "Accessibility tips",
        ),
    )

    @Test
    @Config(qualifiers = "es")
    fun `each topic screen is headed by its topic in Spanish`() = checkTopicHeadings(
        listOf(
            "Escanear con la cámara", "Más de un código", "Leer desde una imagen o un archivo", "El resultado",
            "Avisos en enlaces", "Productos", "Tipos de código y pagos", "Acciones", "Configuración",
            "Consejos de accesibilidad",
        ),
    )

    @Test
    fun `a topic screen without a topic finishes at once`() {
        val activity = Robolectric.buildActivity(GuideTopicActivity::class.java).setup().get()

        assertTrue(activity.isFinishing)
    }

    @Test
    fun `a topic screen with an unknown topic finishes at once`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val intent = GuideTopicActivity.intent(context, GuideTopic.CAMERA).putExtra(GuideTopicActivity.EXTRA_TOPIC, "NOPE")

        val activity = Robolectric.buildActivity(GuideTopicActivity::class.java, intent).setup().get()

        assertTrue(activity.isFinishing)
    }

    @Test
    @Config(qualifiers = "en")
    fun `the Actions topic says a link can open in an app and what its button reads`() {
        val actions = topicText(GuideTopic.ACTIONS)

        assertTrue(actions.contains("the result names the app and the button reads \"Open in WhatsApp\"."), actions)
    }

    @Test
    @Config(qualifiers = "es")
    fun `the Actions topic says it in Spanish`() {
        val actions = topicText(GuideTopic.ACTIONS)

        assertTrue(actions.contains("el resultado nombra la app y el botón dice \"Abrir en WhatsApp\"."), actions)
    }

    private fun checkParagraphRules(maxLength: Int = 420) {
        GuideTopic.entries.forEach { topic ->
            val paragraphs = topicParagraphs(topicScreen(topic))
            assertTrue(paragraphs.isNotEmpty(), "$topic has paragraphs")
            paragraphs.forEach {
                assertTrue(it.length <= maxLength, "short paragraph in $topic: $it")
                assertFalse(it.contains("%"), "no unfilled placeholder in $topic: $it")
            }
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `every paragraph of every topic is its own short view in English`() = checkParagraphRules()

    @Test
    @Config(qualifiers = "es")
    fun `every paragraph of every topic is its own short view in Spanish`() = checkParagraphRules()

    @Test
    @Config(qualifiers = "en")
    fun `the camera topic has a button that opens the practice screen`() {
        val activity = topicScreen(GuideTopic.CAMERA)

        val button = assertNotNull(activity.findViewById<View>(R.id.helpPracticeButton) as? Button, "the practice button")
        assertEquals("Practice sounds and vibrations", button.text.toString())
        assertTrue(topicViews(activity).any { it === button }, "it sits in the topic content")

        button.performClick()

        assertEquals("com.sensescan.sample.PracticeActivity", shadowOf(activity).nextStartedActivity?.component?.className)
    }

    @Test
    fun `only the camera topic has the practice button`() {
        GuideTopic.entries.filter { it != GuideTopic.CAMERA }.forEach {
            assertNull(topicScreen(it).findViewById<View>(R.id.helpPracticeButton), "$it has no practice button")
        }
    }

    // The next-topic button.

    private fun checkNext(prefix: String, headings: List<String>) {
        GuideTopic.entries.forEachIndexed { position, topic ->
            val activity = topicScreen(topic)
            val button = activity.findViewById<Button?>(R.id.guideTopicNextButton)

            if (position == GuideTopic.entries.lastIndex) {
                assertNull(button, "the last topic has no next button")
                return@forEachIndexed
            }
            assertNotNull(button, "$topic has a next button")
            assertEquals("$prefix${headings[position + 1]}", button.text.toString())
            assertTrue(topicViews(activity).last() === button, "$topic ends with the next button")

            button.performClick()

            val started = assertNotNull(shadowOf(activity).nextStartedActivity, "$topic opens the next topic")
            assertEquals("com.sensescan.sample.GuideTopicActivity", started.component?.className)
            assertEquals(GuideTopic.entries[position + 1].name, started.getStringExtra(GuideTopicActivity.EXTRA_TOPIC))
            assertTrue(activity.isFinishing, "$topic is replaced, so Back returns to the index")
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `topics one to nine end with a Next button in English`() = checkNext(
        "Next: ",
        listOf(
            "Scanning with the camera", "More than one code", "Reading from an image or file", "The result",
            "Link warnings", "Products", "Code types and payments", "Actions", "Settings", "Accessibility tips",
        ),
    )

    @Test
    @Config(qualifiers = "es")
    fun `topics one to nine end with a Siguiente button in Spanish`() = checkNext(
        "Siguiente: ",
        listOf(
            "Escanear con la cámara", "Más de un código", "Leer desde una imagen o un archivo", "El resultado",
            "Avisos en enlaces", "Productos", "Tipos de código y pagos", "Acciones", "Configuración",
            "Consejos de accesibilidad",
        ),
    )

    // The quoted wording, language by language: each phrase below is the app's own string, and
    // each is checked on the screen of its own topic.

    private fun checkQuotes(expected: List<List<String>>) {
        assertEquals(GuideTopic.entries.size, expected.size)
        expected.forEachIndexed { index, phrases ->
            val text = topicText(GuideTopic.entries[index])
            phrases.forEach { phrase ->
                assertTrue(text.contains(phrase), "topic ${index + 1} quotes \"$phrase\"")
            }
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `the guide quotes the app's own wording in English`() = checkQuotes(
        listOf(
            listOf(
                "Scan with the camera", "Code found", "Hold still", "Scanned", "Code lost", "Move back a little",
                "Still cannot read it. If there is no code here, try another part of the product; if there is, move back a little or change the angle.", "Flashlight on", "Flashlight", "Sounds",
                "Move the phone slowly; the sounds guide you to the code.",
                "Left", "Right", "Up", "Down", "Closer",
                "These words mean moving the phone, not the product. \"Up\" is toward the top edge of the phone, where the front camera is.",
            ),
            listOf("3 codes found. Choose one.", "Link to example.com, QR code", "Accept and go back", "Scan again"),
            listOf(
                "Read code from an image", "Read with SenseScan", "Read code from the clipboard",
                "Paste from clipboard", "There is no image on the clipboard.", "No code found in the image.",
                "Choose another image or file", "Choose from gallery", "Choose a file", "Copy", "Could not open the shared file.",
            ),
            listOf("Details"),
            listOf(
                "Attention:",
                "It does not use a secure connection.",
                "It uses an IP address instead of a name.",
                "Its name uses unusual characters that can imitate another site.",
                "It hides another address before the '@'.",
                "It uses an unusual port.",
                "Its name includes another domain, paypal.com, before the real one.",
                "Its name looks like PayPal, but it is not its official site.",
            ),
            listOf(
                "Source: Open Food Facts", "Product not found.", "Clear saved data", "30 days",
                "No internet connection, the product could not be looked up.",
                "The product database did not respond. Try again in a moment.",
                "The medicine was not found in CIMA.", "Patient information",
                "Save a name for this product", "Your label", "Change name", "Delete name",
            ),
            listOf("Argentine DNI", "Older cards are read as plain text.", "marked private"),
            listOf(
                "Open link", "You are about to open", "Open", "Cancel", "Connect", "Add to contacts",
                "Message on WhatsApp", "Add to calendar", "Call", "Sign in with this code",
            ),
            listOf(
                "Search sound", "Guidance tones", "Voice guidance", "Vibration",
                "Tones, vibration and voice guidance cannot all be off. You would have no guidance.",
                "Test vibration", "Automatic: turns on when it is dark", "Always on", "Flashlight",
                "Choose voice", "Test voice", "System language", "Español", "Dark", "Light",
                "Look up products on the internet",
                "Sends the barcode number to Open Food Facts and its sister databases (beauty, pet food and other products) to name the product. Spanish medicines are looked up in CIMA (AEMPS) by their national code.",
            ),
            listOf("TalkBack", "\"How to use SenseScan\"", "\"Next\"", "braille", "Test vibration"),
        ),
    )

    // The search sound paragraph's arguments line up with its placeholders.
    @Test
    @Config(qualifiers = "en")
    fun `the settings topic names the search sound choices before the guidance switches in English`() {
        assertTrue(
            topicText(GuideTopic.SETTINGS).contains(
                "First, \"Search sound\" is what you hear while you search: \"High-pitched sound\", " +
                    "\"Low-pitched sound\" or \"No sound\". Then \"Guidance\" has three switches: " +
                    "\"Guidance tones\", \"Voice guidance\" and \"Vibration\".",
            ),
        )
    }

    @Test
    @Config(qualifiers = "es")
    fun `the settings topic names the search sound choices before the guidance switches in Spanish`() {
        assertTrue(
            topicText(GuideTopic.SETTINGS).contains(
                "Primero, \"Sonido de búsqueda\" es lo que suena mientras buscas: \"Sonido agudo\", " +
                    "\"Sonido grave\" o \"Sin sonido\". Después, \"Guía\" tiene tres interruptores: " +
                    "\"Tonos de guía\", \"Guía por voz\" y \"Vibración\".",
            ),
        )
    }

    @Test
    @Config(qualifiers = "en")
    fun `the settings topic says the torch is not lit by itself on a low battery in English`() {
        val settings = topicText(GuideTopic.SETTINGS)
        assertTrue(settings.contains("20 percent battery"), settings)
    }

    @Test
    @Config(qualifiers = "es")
    fun `the settings topic says the torch is not lit by itself on a low battery in Spanish`() {
        val settings = topicText(GuideTopic.SETTINGS)
        assertTrue(settings.contains("por debajo del 20 por ciento"), settings)
    }

    @Test
    @Config(qualifiers = "en")
    fun `the settings topic says Settings is a top right icon on the scan screens in English`() {
        val settings = topicText(GuideTopic.SETTINGS)
        assertTrue(settings.contains("top right, on the camera screen and the image screen"), settings)
    }

    @Test
    @Config(qualifiers = "es")
    fun `the settings topic says Settings is a top right icon on the scan screens in Spanish`() {
        val settings = topicText(GuideTopic.SETTINGS)
        assertTrue(settings.contains("arriba a la derecha, en la pantalla de la cámara y en la de imagen"), settings)
    }

    @Test
    fun `every topic id renders a non-empty list of items`() {
        assertEquals(10, GuideTopic.entries.size)
        GuideTopic.entries.forEach { topic ->
            assertTrue(guideTopic(topic).items.isNotEmpty(), "$topic has items")
        }
        assertEquals(GuideTopic.entries, guideSections().map { it.topic })
    }

    @Test
    fun `the four topics split from the result hold exactly the old section four paragraphs`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val res = context.resources
        val expected = listOf(
            "p1", "p2", "p3", "p6", "p25", "p9",
            "p4", "w1", "w2", "w3", "w4", "w5", "w6", "w7", "p5",
            "p8", "p17", "p18", "p10", "p19", "p20", "p21", "p24",
            "p7", "p7b", "p11", "p12", "p12b", "p13", "p14", "p14b", "p14c", "p14d", "p14e", "p14f", "p15", "p22", "p23", "p23b", "p23c", "p23d", "p16",
        ).map { res.getIdentifier("help_s4_$it", "string", context.packageName) }
        val actual = listOf(
            GuideTopic.RESULT,
            GuideTopic.LINK_WARNINGS,
            GuideTopic.PRODUCTS,
            GuideTopic.CODE_TYPES_AND_PAYMENTS,
        ).flatMap { topic -> guideTopic(topic).items.filterIsInstance<GuideItem.Paragraph>().map { it.text } }

        assertTrue(expected.none { it == 0 }, "every old s4 string exists")
        assertEquals(expected, actual)
        assertEquals(expected.size, actual.toSet().size, "none duplicated")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the guide quotes the app's own wording in Spanish`() = checkQuotes(
        listOf(
            listOf(
                "Escanear con la cámara", "Código encontrado", "Mantén la posición", "Escaneado", "Código perdido",
                "Aléjate un poco", "Todavía no se puede leer. Si aquí no hay un código, prueba en otra parte del producto; si lo hay, aléjate un poco o cambia el ángulo.", "Linterna encendida", "Linterna", "Sonidos",
                "Mueve el teléfono despacio; los sonidos te guían hacia el código.",
                "Izquierda", "Derecha", "Arriba", "Abajo", "Más cerca",
                "Estas palabras indican cómo mover el teléfono, no el producto. \"Arriba\" es hacia el borde superior del teléfono, donde está la cámara frontal.",
            ),
            listOf(
                "Se encontraron 3 códigos. Elige uno.",
                "Enlace a example.com, código QR",
                "Aceptar y volver",
                "Escanear de nuevo",
            ),
            listOf(
                "Leer código de una imagen", "Leer con SenseScan", "Leer código del portapapeles",
                "Pegar del portapapeles", "No hay ninguna imagen en el portapapeles.",
                "No se encontró ningún código en la imagen.", "Elegir otra imagen o archivo", "Elegir de la galería", "Elegir un archivo", "Copiar", "No se pudo abrir el archivo compartido.",
            ),
            listOf("Detalles"),
            listOf(
                "Atención:",
                "No usa una conexión segura.",
                "Usa una dirección IP en lugar de un nombre.",
                "Su nombre usa caracteres inusuales que pueden imitar otro sitio.",
                "Esconde otra dirección antes del '@'.",
                "Usa un puerto inusual.",
                "El nombre incluye otro dominio, paypal.com, antes del dominio real.",
                "El nombre se parece a PayPal, pero no es su sitio oficial.",
            ),
            listOf(
                "Fuente: Open Food Facts", "No se encontró el producto.", "Borrar datos guardados", "30 días",
                "Sin conexión a internet, no se pudo buscar el producto.",
                "La base de productos no respondió. Intenta de nuevo en un momento.",
                "No se encontró el medicamento en CIMA.", "Prospecto",
                "Guardar un nombre para este producto", "Tu etiqueta", "Cambiar nombre", "Borrar nombre",
            ),
            listOf("DNI argentino", "Los DNI anteriores se leen como texto.", "se marcan como privados"),
            listOf(
                "Abrir enlace", "Vas a abrir", "Abrir", "Cancelar", "Conectarse", "Agregar a contactos",
                "Escribir por WhatsApp", "Agregar al calendario", "Llamar", "Iniciar sesión con este código",
            ),
            listOf(
                "Sonido de búsqueda", "Tonos de guía", "Guía por voz", "Vibración",
                "Los tonos, la vibración y la guía por voz no pueden estar apagados a la vez. Te quedarías sin guía.",
                "Probar vibración", "Automática: se enciende cuando está oscuro", "Siempre encendida", "Linterna",
                "Elegir voz", "Probar voz", "Idioma del sistema", "Español", "Oscuro", "Claro",
                "Buscar productos en internet",
                "Envía el número del código de barras a Open Food Facts y a sus bases hermanas (cosméticos, comida para mascotas y otros productos) para identificar el producto. Los medicamentos españoles se buscan en CIMA (AEMPS) por su código nacional.",
            ),
            listOf("TalkBack", "\"Cómo usar SenseScan\"", "\"Siguiente\"", "braille", "Probar vibración"),
        ),
    )

    @Test
    @Config(qualifiers = "en")
    fun `the settings topic splits the product search paragraph in English`() = checkSettingsSplit(
        "Look up products on the internet",
        "When it is on, only the barcode number goes to Open Food Facts, over https.",
    )

    @Test
    @Config(qualifiers = "es")
    fun `the settings topic splits the product search paragraph in Spanish`() = checkSettingsSplit(
        "Buscar productos en internet",
        "Cuando está activado, solo el número del código de barras va a Open Food Facts, por https.",
    )

    private fun checkSettingsSplit(switchName: String, second: String) {
        val paragraphs = topicParagraphs(topicScreen(GuideTopic.SETTINGS))
        val first = paragraphs.indexOfFirst { it.contains("\"$switchName\"") }
        assertTrue(first >= 0, "a paragraph quotes the switch")
        assertEquals(second, paragraphs[first + 1])
        assertFalse(paragraphs[first].contains(second), "the first paragraph stops before the second")
    }

    @Test
    @Config(qualifiers = "en")
    fun `the English guide says the lock radius exactly and not about`() {
        val text = GuideTopic.entries.joinToString("\n") { topicText(it) }

        assertTrue(text.contains("within 15 percent of the frame"), text)
        assertFalse(text.contains("about 15"), "no about 15")
    }
}
