package com.sensescan.sample

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * "The result" topic of the in-app guide lists the kinds of code SenseScan reads, in both
 * languages, quoting the app's own wording where it can.
 */
@RunWith(RobolectricTestRunner::class)
class HelpSupportedCodesTest {

    /** The text of "Code types and payments", the seventh topic of the guide. */
    private fun resultSection(): String = sectionText(7)

    /** The text of the [number]th topic of the guide, read from its own screen. */
    private fun sectionText(number: Int): String = topicText(GuideTopic.entries[number - 1])

    private fun assertMentions(section: String, vararg phrases: String) =
        phrases.forEach { assertTrue(section.contains(it), "the section mentions \"$it\"") }

    @Test
    @Config(qualifiers = "en")
    fun `the topic lists the new kinds of code in English`() = assertMentions(
        resultSection(),
        "This code does not identify a product. It is usually a serial number or an internal code.",
        "On invoices, it is usually the payment code.",
        "a Code 128 of 36 digits or more",
        "GS1 DataBar",
        "MaxiCode",
        "subject",
        "driver's license",
        "SEPA",
        "QR-bill",
        "electronic invoice",
        "never pays",
    )

    @Test
    @Config(qualifiers = "en")
    fun `the health card paragraph quotes the app's own type name in English`() {
        val section = resultSection()

        assertMentions(section, "Ontario or Quebec health card is announced as \"Health card\" with the province, and the name")
        assertMentions(section, "the health number and every other field are in the details")
        assertTrue(!section.contains("%1\$s") && !section.contains("%s"), "no unresolved placeholder")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the health card paragraph quotes the app's own type name in Spanish`() {
        val section = resultSection()

        assertMentions(section, "tarjeta de salud de Ontario o de Quebec se anuncia como \"Tarjeta de salud\" con la provincia, y el nombre")
        assertMentions(section, "el número de salud y los demás datos están en los detalles")
        assertTrue(!section.contains("%1\$s") && !section.contains("%s"), "no unresolved placeholder")
    }

    @Test
    @Config(qualifiers = "en")
    fun `the Italian tax code paragraph quotes the app's own type name in English`() {
        val section = resultSection()

        assertMentions(section, "codice fiscale", "is announced as \"Italian tax code\", without the code")
        assertMentions(section, "The code does not carry the person's name.")
        assertTrue(!section.contains("%1\$s") && !section.contains("%s"), "no unresolved placeholder")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the Italian tax code paragraph quotes the app's own type name in Spanish`() {
        val section = resultSection()

        assertMentions(section, "codice fiscale", "se anuncia como \"Código fiscal italiano\", sin el código")
        assertMentions(section, "El código no contiene el nombre de la persona.")
        assertTrue(!section.contains("%1\$s") && !section.contains("%s"), "no unresolved placeholder")
    }

    @Test
    @Config(qualifiers = "en")
    fun `the binary data paragraph says it is never read as text, in English`() {
        assertMentions(resultSection(), "is never shown or read aloud as text", "\"Transport ticket\"")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the binary data paragraph says it is never read as text, in Spanish`() {
        assertMentions(resultSection(), "nunca se muestra ni se lee como texto", "\"Boleto de transporte\"")
    }

    /** `help_s4_p14` has one format argument: the app's own type name, quoted, never left as a placeholder. */
    @Test
    @Config(qualifiers = "en")
    fun `the driver license paragraph quotes the app's own type name in English`() {
        val section = resultSection()

        assertMentions(section, "PDF417", "the large rectangular code on the back", "do not carry this data")
        assertMentions(section, "is announced as \"Driver's license\" and the name, and every other field")
        assertTrue(!section.contains("%1\$s") && !section.contains("%s"), "no unresolved placeholder")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the driver license paragraph quotes the app's own type name in Spanish`() {
        val section = resultSection()

        assertMentions(section, "PDF417", "el código grande y rectangular del dorso", "no traen estos datos")
        assertMentions(section, "se anuncia como \"Licencia de conducir\" y el nombre, y los demás datos")
        assertTrue(!section.contains("%1\$s") && !section.contains("%s"), "no unresolved placeholder")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the topic lists the new kinds of code in Spanish`() = assertMentions(
        resultSection(),
        "Este código no identifica un producto. Suele ser un número de serie o un código interno.",
        "En facturas, suele ser el código para pagar.",
        "un Code 128 de 36 dígitos o más",
        "GS1 DataBar",
        "MaxiCode",
        "asunto",
        "licencia de conducir",
        "SEPA",
        "QR-bill",
        "factura electrónica",
        "nunca paga",
    )

    @Test
    @Config(qualifiers = "en")
    fun `the reading section explains a pdf with form fields in English`() = assertMentions(
        sectionText(3),
        "If a PDF has form fields, SenseScan cannot read them yet and tells you a code may be inside.",
    )

    @Test
    @Config(qualifiers = "es")
    fun `the reading section explains a pdf with form fields in Spanish`() = assertMentions(
        sectionText(3),
        "Si un PDF tiene campos de formulario, SenseScan todavía no puede leerlos y te avisa que podría haber un código adentro.",
    )
}
