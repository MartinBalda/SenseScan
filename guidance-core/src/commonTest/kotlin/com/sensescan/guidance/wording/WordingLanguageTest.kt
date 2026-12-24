package com.sensescan.guidance.wording

import kotlin.test.Test
import kotlin.test.assertEquals

class WordingLanguageTest {

    @Test
    fun `spanish tags pick spanish whatever the region`() {
        listOf("es", "es-AR", "es-419", "es_MX", "ES").forEach { tag ->
            assertEquals(WordingLanguage.SPANISH, WordingLanguage.fromLanguageTag(tag), tag)
        }
    }

    @Test
    fun `english tags pick english`() {
        listOf("en", "en-GB", "en-US", "EN").forEach { tag ->
            assertEquals(WordingLanguage.ENGLISH, WordingLanguage.fromLanguageTag(tag), tag)
        }
    }

    @Test
    fun `any other language falls back to english`() {
        listOf("pt-BR", "fr", "de-DE", "spa", "", "und", "-es").forEach { tag ->
            assertEquals(WordingLanguage.ENGLISH, WordingLanguage.fromLanguageTag(tag), tag)
        }
    }

    @Test
    fun `each language names its own tag`() {
        assertEquals("en", WordingLanguage.ENGLISH.tag)
        assertEquals("es", WordingLanguage.SPANISH.tag)
        WordingLanguage.entries.forEach { assertEquals(it, WordingLanguage.fromLanguageTag(it.tag)) }
    }

    @Test
    fun `one is singular in english and spanish and every other count is other`() {
        WordingLanguage.entries.forEach { language ->
            assertEquals(PluralCategory.ONE, language.pluralCategoryOf(1), language.tag)
            assertEquals(PluralCategory.ONE, language.pluralCategoryOf(-1), language.tag)
            listOf(0, 2, 3, 11, 21, 101, 1_000, 1_000_000, -2, Int.MAX_VALUE, Int.MIN_VALUE).forEach { count ->
                assertEquals(PluralCategory.OTHER, language.pluralCategoryOf(count), "${language.tag} $count")
            }
        }
    }
}
