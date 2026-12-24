package com.sensescan.guidance.wording

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The JSON the translation sheet tool reads: one line per phrase and per plural form. */
class WordingExportTest {

    private fun export(catalog: WordingCatalog, legacy: Map<String, String>): List<String> {
        val file = File.createTempFile("wording", ".json")
        try {
            exportWording(catalog, legacy, file)
            return file.readText(Charsets.UTF_8).lines()
        } finally {
            file.delete()
        }
    }

    @Test
    fun `the real catalog gives one entry per phrase and two per plural`() {
        val catalog = SenseScanWording.catalog
        val entries = export(catalog, SenseScanWording.legacyAndroidNames).filter { it.startsWith("{") }

        assertEquals(catalog.phraseKeys.size + 2 * catalog.pluralKeys.size, entries.size)
        assertEquals(catalog.phraseKeys.size, entries.count { "\"kind\":\"phrase\"" in it })
        assertEquals(catalog.pluralKeys.size, entries.count { "\"form\":\"one\"" in it })
        assertEquals(catalog.pluralKeys.size, entries.count { "\"form\":\"other\"" in it })
        assertEquals(
            "{\"id\":\"guide.code_found\",\"kind\":\"phrase\",\"form\":null," +
                "\"note\":\"${GuideKeys.codeFound.note}\",\"en\":\"Code found\",\"es\":\"Código encontrado\"," +
                "\"legacy\":\"sensescan_speech_code_sighted\"}",
            entries.first().removeSuffix(","),
        )
    }

    @Test
    fun `quotes backslashes placeholders and non ascii text are escaped exactly`() {
        val tricky = PhraseKey("test.tricky", note = "Line one\nline \"two\"")
        val count = PluralKey("test.count")
        val catalog = WordingCatalog(
            listOf(tricky),
            listOf(count),
            listOf(
                WordingTable(
                    WordingLanguage.ENGLISH,
                    phrases = mapOf(tricky to "Say \"%1\$s\" \\ 100%%\t«ok»"),
                    plurals = mapOf(count to PluralText("%1\$d code", "%1\$d codes")),
                ),
                WordingTable(
                    WordingLanguage.SPANISH,
                    phrases = mapOf(tricky to "Decí «%1\$s» ñ"),
                    plurals = mapOf(count to PluralText("%1\$d código", "%1\$d códigos")),
                ),
            ),
        )
        val lines = export(catalog, emptyMap())

        assertEquals("[", lines.first())
        assertTrue(lines.any { it.isNotEmpty() } && lines.last { it.isNotEmpty() } == "]")
        assertEquals(
            "{\"id\":\"test.tricky\",\"kind\":\"phrase\",\"form\":null,\"note\":\"Line one\\nline \\\"two\\\"\"," +
                "\"en\":\"Say \\\"%1\$s\\\" \\\\ 100%%\\t«ok»\",\"es\":\"Decí «%1\$s» ñ\",\"legacy\":null},",
            lines[1],
        )
        assertEquals(
            "{\"id\":\"test.count\",\"kind\":\"plural\",\"form\":\"one\",\"note\":\"\"," +
                "\"en\":\"%1\$d code\",\"es\":\"%1\$d código\",\"legacy\":null},",
            lines[2],
        )
        assertEquals(
            "{\"id\":\"test.count\",\"kind\":\"plural\",\"form\":\"other\",\"note\":\"\"," +
                "\"en\":\"%1\$d codes\",\"es\":\"%1\$d códigos\",\"legacy\":null}",
            lines[3],
        )
    }
}
