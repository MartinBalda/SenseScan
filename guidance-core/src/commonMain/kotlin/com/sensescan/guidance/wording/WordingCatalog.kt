package com.sensescan.guidance.wording

/**
 * A phrase SenseScan announces. [id] names it in every table and in the translation spreadsheet;
 * [note] tells a translator what the phrase is for and what each `%n$s`/`%n$d` stands for.
 * Keys compare by identity: declare each one once and use that value everywhere.
 */
class PhraseKey(val id: String, val note: String = "") {
    override fun toString(): String = id
}

/** A phrase whose wording depends on a count, with a `one` and an `other` form. */
class PluralKey(val id: String, val note: String = "") {
    override fun toString(): String = id
}

/** The two forms of a plural phrase in one language. */
class PluralText(val one: String, val other: String) {
    fun forCategory(category: PluralCategory): String = when (category) {
        PluralCategory.ONE -> one
        PluralCategory.OTHER -> other
    }
}

/** One language's column of the catalog. */
class WordingTable(
    val language: WordingLanguage,
    val phrases: Map<PhraseKey, String> = emptyMap(),
    val plurals: Map<PluralKey, PluralText> = emptyMap(),
)

/**
 * Announced wording as a table: each key in [phraseKeys] and [pluralKeys] is one row, and each
 * [WordingTable] is one language's column. Lookups fail loudly instead of announcing an empty
 * string, and [problems] lists every gap so a test can require none.
 */
class WordingCatalog(
    val phraseKeys: List<PhraseKey>,
    val pluralKeys: List<PluralKey>,
    tables: List<WordingTable>,
) {
    /** Raw templates per language; internal so the JVM translation export can read them unformatted. */
    internal val tables: Map<WordingLanguage, WordingTable> = tables.associateBy { it.language }

    init {
        require(this.tables.size == tables.size) { "Each language may have only one table" }
    }

    /**
     * [key]'s text in [language] with [args] in its placeholders, as Android's
     * `getString(id, args)` gives it.
     *
     * @throws IllegalStateException when the language has no text for [key].
     * @throws IllegalArgumentException when an argument is missing or of the wrong kind.
     */
    fun text(key: PhraseKey, language: WordingLanguage, vararg args: Any?): String {
        val template = tables[language]?.phrases?.get(key)
        check(!template.isNullOrBlank()) { "$key has no ${language.tag} text" }
        return formatPositional(template, args)
    }

    /**
     * [key]'s form for [count] in [language] with [args] in its placeholders, as Android's
     * `getQuantityString(id, count, args)` gives it. As there, [count] only picks the form; pass
     * it in [args] too when the form prints it.
     *
     * @throws IllegalStateException when the language has no text for [key].
     * @throws IllegalArgumentException when an argument is missing or of the wrong kind.
     */
    fun quantityText(key: PluralKey, language: WordingLanguage, count: Int, vararg args: Any?): String {
        val forms = tables[language]?.plurals?.get(key)
        check(forms != null && forms.one.isNotBlank() && forms.other.isNotBlank()) { "$key has no ${language.tag} text" }
        return formatPositional(forms.forCategory(language.pluralCategoryOf(count)), args)
    }

    /**
     * Every gap in the catalog, one sentence each, or an empty list: a language without a table,
     * a key listed twice, a key with no or blank text in a language, a text with an unsupported
     * specifier, a key whose placeholders differ between languages, and a table entry for a key
     * that is not listed.
     */
    fun problems(): List<String> = buildList {
        val languages = WordingLanguage.entries
        languages.filter { it !in tables }.forEach { add("${it.tag} has no table") }

        (phraseKeys.map { it.id } + pluralKeys.map { it.id })
            .groupingBy { it }.eachCount().filterValues { it > 1 }
            .forEach { (id, count) -> add("$id is listed twice or more ($count times)") }

        fun checkRow(id: String, textsOf: (WordingTable) -> List<String>?) {
            var reference: Pair<WordingLanguage, Map<Int, Char>>? = null
            for (language in languages) {
                val table = tables[language] ?: continue
                val texts = textsOf(table)
                if (texts == null || texts.any { it.isBlank() }) {
                    add("$id has no ${language.tag} text")
                    continue
                }
                val placeholders = try {
                    texts.fold(emptyMap<Int, Char>()) { all, text -> merge(all, placeholdersOf(text)) }
                } catch (e: IllegalArgumentException) {
                    add("$id in ${language.tag}: ${e.message}")
                    continue
                }
                val first = reference
                if (first == null) {
                    reference = language to placeholders
                } else if (first.second != placeholders) {
                    add("$id has arguments ${show(placeholders)} in ${language.tag} but ${show(first.second)} in ${first.first.tag}")
                }
            }
        }
        phraseKeys.forEach { key -> checkRow(key.id) { table -> table.phrases[key]?.let { listOf(it) } } }
        pluralKeys.forEach { key -> checkRow(key.id) { table -> table.plurals[key]?.let { listOf(it.one, it.other) } } }

        for (language in languages) {
            val table = tables[language] ?: continue
            (
                table.phrases.keys.filter { it !in phraseKeys }.map { it.id } +
                    table.plurals.keys.filter { it !in pluralKeys }.map { it.id }
                )
                .forEach { add("$it in ${language.tag} is not a listed key") }
        }
    }

    private fun merge(all: Map<Int, Char>, more: Map<Int, Char>): Map<Int, Char> {
        more.forEach { (index, conversion) ->
            val previous = all[index]
            require(previous == null || previous == conversion) { "argument $index is both %$previous and %$conversion" }
        }
        return all + more
    }

    private fun show(placeholders: Map<Int, Char>): String =
        placeholders.entries.sortedBy { it.key }.joinToString(prefix = "{", postfix = "}") { "${it.key}=${it.value}" }
}
