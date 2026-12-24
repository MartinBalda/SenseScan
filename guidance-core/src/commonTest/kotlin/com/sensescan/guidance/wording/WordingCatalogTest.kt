package com.sensescan.guidance.wording

import com.sensescan.guidance.wording.WordingLanguage.ENGLISH
import com.sensescan.guidance.wording.WordingLanguage.SPANISH
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** A tiny catalog that exercises the mechanism; real announced phrases move in later tasks. */
private object Sample {
    val ready = PhraseKey("sample.ready", note = "Plain sentence, no arguments.")
    val codeFound = PhraseKey("sample.code_found", note = "%1\$s is the format name, %2\$s the content.")
    val battery = PhraseKey("sample.battery_low", note = "%1\$d is a percentage.")
    val linesFound = PluralKey("sample.lines_found", note = "%1\$d is the number of lines.")

    val catalog = WordingCatalog(
        phraseKeys = listOf(ready, codeFound, battery),
        pluralKeys = listOf(linesFound),
        tables = listOf(
            WordingTable(
                ENGLISH,
                phrases = mapOf(
                    ready to "Ready to scan.",
                    codeFound to "%1\$s code: %2\$s",
                    battery to "Battery low: %1\$d%%",
                ),
                plurals = mapOf(
                    linesFound to PluralText(one = "Found one line of text.", other = "Found %1\$d lines of text."),
                ),
            ),
            WordingTable(
                SPANISH,
                phrases = mapOf(
                    ready to "Listo para escanear.",
                    codeFound to "Código %1\$s: %2\$s",
                    battery to "Batería baja: %1\$d %%",
                ),
                plurals = mapOf(
                    linesFound to PluralText(
                        one = "Se encontró %1\$d línea de texto.",
                        other = "Se encontraron %1\$d líneas de texto.",
                    ),
                ),
            ),
        ),
    )
}

class WordingCatalogTest {

    @Test
    fun `the sample catalog has every key in every language with matching arguments`() {
        assertEquals(emptyList(), Sample.catalog.problems())
    }

    @Test
    fun `a plain phrase reads in each language`() {
        assertEquals("Ready to scan.", Sample.catalog.text(Sample.ready, ENGLISH))
        assertEquals("Listo para escanear.", Sample.catalog.text(Sample.ready, SPANISH))
    }

    @Test
    fun `a phrase with two arguments places them by position`() {
        assertEquals("QR code: hola", Sample.catalog.text(Sample.codeFound, ENGLISH, "QR", "hola"))
        assertEquals("Código QR: hola", Sample.catalog.text(Sample.codeFound, SPANISH, "QR", "hola"))
        assertEquals("Battery low: 9%", Sample.catalog.text(Sample.battery, ENGLISH, 9))
        assertEquals("Batería baja: 9 %", Sample.catalog.text(Sample.battery, SPANISH, 9))
    }

    @Test
    fun `a plural picks one or other by count and formats its arguments`() {
        val catalog = Sample.catalog
        assertEquals("Found one line of text.", catalog.quantityText(Sample.linesFound, ENGLISH, 1, 1))
        assertEquals("Found 0 lines of text.", catalog.quantityText(Sample.linesFound, ENGLISH, 0, 0))
        assertEquals("Found 2 lines of text.", catalog.quantityText(Sample.linesFound, ENGLISH, 2, 2))
        assertEquals("Se encontró 1 línea de texto.", catalog.quantityText(Sample.linesFound, SPANISH, 1, 1))
        assertEquals(
            "Se encontraron 1000000 líneas de texto.",
            catalog.quantityText(Sample.linesFound, SPANISH, 1_000_000, 1_000_000),
        )
    }

    @Test
    fun `a missing argument fails loudly`() {
        assertFailsWith<IllegalArgumentException> { Sample.catalog.text(Sample.codeFound, ENGLISH, "QR") }
        assertFailsWith<IllegalArgumentException> { Sample.catalog.quantityText(Sample.linesFound, SPANISH, 2) }
    }

    @Test
    fun `a key missing from a language fails loudly and is reported`() {
        val extra = PhraseKey("sample.extra")
        val catalog = WordingCatalog(
            phraseKeys = listOf(extra),
            pluralKeys = emptyList(),
            tables = listOf(
                WordingTable(ENGLISH, phrases = mapOf(extra to "Extra")),
                WordingTable(SPANISH),
            ),
        )
        assertEquals(listOf("sample.extra has no es text"), catalog.problems())
        assertFailsWith<IllegalStateException> { catalog.text(extra, SPANISH) }
    }

    @Test
    fun `a language without a table is reported`() {
        val catalog = WordingCatalog(emptyList(), emptyList(), listOf(WordingTable(ENGLISH)))
        assertEquals(listOf("es has no table"), catalog.problems())
    }

    @Test
    fun `argument counts and kinds must match across languages`() {
        val one = PhraseKey("sample.one")
        val kind = PhraseKey("sample.kind")
        val plural = PluralKey("sample.plural")
        val catalog = WordingCatalog(
            phraseKeys = listOf(one, kind),
            pluralKeys = listOf(plural),
            tables = listOf(
                WordingTable(
                    ENGLISH,
                    phrases = mapOf(one to "%1\$s and %2\$s", kind to "%1\$d"),
                    plurals = mapOf(plural to PluralText("one", "%1\$d")),
                ),
                WordingTable(
                    SPANISH,
                    phrases = mapOf(one to "%1\$s", kind to "%1\$s"),
                    plurals = mapOf(plural to PluralText("%1\$d", "%1\$d")),
                ),
            ),
        )
        assertEquals(
            listOf(
                "sample.one has arguments {1=s} in es but {1=s, 2=s} in en",
                "sample.kind has arguments {1=s} in es but {1=d} in en",
            ),
            catalog.problems(),
        )
    }

    @Test
    fun `unsupported specifiers blank text duplicates and strays are reported`() {
        val bad = PhraseKey("sample.bad")
        val blank = PhraseKey("sample.blank")
        val twin = PhraseKey("sample.bad")
        val stray = PhraseKey("sample.stray")
        val catalog = WordingCatalog(
            phraseKeys = listOf(bad, blank, twin),
            pluralKeys = emptyList(),
            tables = listOf(
                WordingTable(ENGLISH, phrases = mapOf(bad to "50%", blank to "Blank", twin to "Twin", stray to "Stray")),
                WordingTable(SPANISH, phrases = mapOf(bad to "50 %%", blank to " ", twin to "Gemelo")),
            ),
        )
        val problems = catalog.problems()
        assertTrue(problems.any { it.startsWith("sample.bad is listed twice") }, problems.toString())
        assertTrue(problems.any { it.startsWith("sample.bad in en: ") }, problems.toString())
        assertTrue("sample.blank has no es text" in problems, problems.toString())
        assertTrue("sample.stray in en is not a listed key" in problems, problems.toString())
    }
}
