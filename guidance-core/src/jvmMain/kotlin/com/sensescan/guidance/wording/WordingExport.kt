package com.sensescan.guidance.wording

import java.io.File

/**
 * Writes [SenseScanWording]'s catalog as JSON for the translation sheet tool
 * (`tools/translation-sheet`). Run by `:guidance-core:exportWording`; the only argument is the
 * output path.
 */
fun main(args: Array<String>) {
    require(args.size == 1) { "Usage: WordingExport <output.json>" }
    val file = File(args[0])
    file.parentFile?.mkdirs()
    exportWording(SenseScanWording.catalog, SenseScanWording.legacyAndroidNames, file)
    println("Wrote ${file.path}")
}

/**
 * Writes [catalog] to [file] as a UTF-8 JSON array, one object per line: each phrase key, then
 * each plural key as two objects (`form` "one" and "other"). Every object has `id`, `kind`
 * ("phrase" or "plural"), `form` (null for a phrase), `note`, `en`, `es` and `legacy`, the old
 * Android string name from [legacyNames] or null. Texts keep their `%1$s` and `%%` as written.
 */
internal fun exportWording(catalog: WordingCatalog, legacyNames: Map<String, String>, file: File) {
    val tables = catalog.tables

    fun table(language: WordingLanguage) = checkNotNull(tables[language]) { "No ${language.tag} table" }
    val en = table(WordingLanguage.ENGLISH)
    val es = table(WordingLanguage.SPANISH)

    val entries = buildList {
        catalog.phraseKeys.forEach { key ->
            add(entry(key.id, "phrase", null, key.note, en.phrases[key], es.phrases[key], legacyNames[key.id]))
        }
        catalog.pluralKeys.forEach { key ->
            val legacy = legacyNames[key.id]
            add(entry(key.id, "plural", "one", key.note, en.plurals[key]?.one, es.plurals[key]?.one, legacy))
            add(entry(key.id, "plural", "other", key.note, en.plurals[key]?.other, es.plurals[key]?.other, legacy))
        }
    }
    file.writeText(entries.joinToString(",\n", prefix = "[\n", postfix = "\n]\n"), Charsets.UTF_8)
}

private fun entry(id: String, kind: String, form: String?, note: String, en: String?, es: String?, legacy: String?) =
    listOf("id" to id, "kind" to kind, "form" to form, "note" to note, "en" to en, "es" to es, "legacy" to legacy)
        .joinToString(",", prefix = "{", postfix = "}") { (name, value) -> "\"$name\":${jsonString(value)}" }

/** A JSON string literal for [value], or `null`. Non-ASCII text is written as is (UTF-8). */
private fun jsonString(value: String?): String = if (value == null) {
    "null"
} else {
    buildString {
        append('"')
        for (char in value) {
            when {
                char == '"' -> append("\\\"")
                char == '\\' -> append("\\\\")
                char == '\n' -> append("\\n")
                char == '\r' -> append("\\r")
                char == '\t' -> append("\\t")
                char < ' ' -> append("\\u%04x".format(char.code))
                else -> append(char)
            }
        }
        append('"')
    }
}
