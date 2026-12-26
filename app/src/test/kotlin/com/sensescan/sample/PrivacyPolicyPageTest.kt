package com.sensescan.sample

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The published privacy policy pages (`docs/privacy`), which the project hosts as the app's policy, must
 * describe what the app really stores: the settings and the on-device product cache. Plain file checks,
 * so a wording change that drops one of these facts fails here.
 */
class PrivacyPolicyPageTest {

    private fun page(name: String): String {
        val candidates = listOf(File("../docs/privacy/$name"), File("docs/privacy/$name"))
        return candidates.first { it.exists() }.readText(Charsets.UTF_8)
    }

    private fun text(html: String) = html.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ")

    @Test
    fun `the English policy describes the saved products`() {
        val html = page("index.html")
        val text = text(html)

        assertTrue(text.contains("name, brand and quantity"), "what is saved")
        assertTrue(text.contains("barcode number and the day of the lookup"), "the key and the day only")
        assertTrue(text.contains("30 days"), "the freshness period")
        assertTrue(text.contains("excluded from Android's backup"), "never backed up")
        assertTrue(text.contains("without internet") && text.contains("product lookup is off"), "offline and lookup off")
        assertTrue(text.contains("Clear saved data"), "how to delete")
        assertTrue(text.contains("clearing its storage removes the settings, the saved products and the saved names"), "uninstall and clear storage")
        assertFalse(text.contains("stores only your settings"), "no longer true")
        assertTrue(text.contains("names you give to products"), "personal labels")
        assertTrue(text.contains("never sent anywhere"), "labels stay on the phone")
        assertTrue(text.contains("PDF, Word, PowerPoint, Excel and LibreOffice"), "documents")
        assertTrue(text.contains("Scan the package text"), "text recognition")
        assertTrue(text.contains("said but never saved"), "package date not saved")
    }

    @Test
    fun `the Spanish policy describes the saved products in the usted register`() {
        val html = page("es.html")
        val text = text(html)

        assertTrue(text.contains("nombre, la marca y la cantidad"), "what is saved")
        assertTrue(text.contains("número del código de barras y el día de la búsqueda"), "the key and the day only")
        assertTrue(text.contains("30 días"), "the freshness period")
        assertTrue(text.contains("excluido de la copia de seguridad de Android"), "never backed up")
        assertTrue(text.contains("sin internet") && text.contains("búsqueda de producto está desactivada"), "offline and lookup off")
        assertTrue(text.contains("Borrar datos guardados"), "how to delete")
        assertTrue(text.contains("borrar su almacenamiento, se eliminan los ajustes, los productos guardados y los nombres guardados"), "uninstall and clear storage")
        assertFalse(text.contains("guarda únicamente sus ajustes"), "no longer true")
        assertTrue(text.contains("nombres que usted les pone a los productos"), "personal labels")
        assertTrue(text.contains("nunca se envían"), "labels stay on the phone")
        assertTrue(text.contains("PDF, Word, PowerPoint, Excel y LibreOffice"), "documents")
        assertTrue(text.contains("Escanear el texto del producto"), "text recognition")
        assertTrue(text.contains("se dice pero nunca se guarda"), "package date not saved")
    }

    @Test
    fun `the English policy covers the iPhone app`() {
        val text = text(page("index.html"))

        assertTrue(text.contains("for Android and iPhone"), "both platforms")
        assertTrue(text.contains("on the iPhone with Apple's Vision"), "package text reader")
        assertTrue(text.contains("excluded from the iPhone's backup"), "saved products on the iPhone")
        assertTrue(text.contains("does not contact the site first"), "links on the iPhone")
        assertTrue(text.contains("name of the Wi-Fi network"), "the network check after joining")
        assertTrue(text.contains("TestFlight"), "the beta")
        assertTrue(page("index.html").contains("ml-kit/ios-data-disclosure"), "ML Kit on the iPhone")
    }

    @Test
    fun `the Spanish policy covers the iPhone app`() {
        val text = text(page("es.html"))

        assertTrue(text.contains("para Android y iPhone"), "both platforms")
        assertTrue(text.contains("en el iPhone con Vision de Apple"), "package text reader")
        assertTrue(text.contains("excluido de la copia de seguridad del iPhone"), "saved products on the iPhone")
        assertTrue(text.contains("no se comunica antes con el sitio"), "links on the iPhone")
        assertTrue(text.contains("nombre de la red Wi-Fi"), "the network check after joining")
        assertTrue(text.contains("TestFlight"), "the beta")
        assertTrue(page("es.html").contains("ml-kit/ios-data-disclosure"), "ML Kit on the iPhone")
    }

    @Test
    fun `both pages carry the same effective date and keep their accessibility fixes`() {
        listOf("index.html", "es.html").forEach { name ->
            val html = page(name)

            assertTrue(html.contains("""<time datetime="2026-12-25">"""), "$name effective date")
            assertTrue(html.contains("<nav aria-label="), "$name nav landmark")
            assertTrue(html.contains("overflow-wrap"), "$name wraps long text")
            assertTrue(html.contains(":focus"), "$name focus ring")
        }
    }
}
