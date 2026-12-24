package com.sensescan.guidance.wording

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.platformLocaleOf
import kotlin.test.Test
import kotlin.test.assertEquals

/** The result-wording context reads the shared catalog in its own language. */
class ResultWordingTest {

    private val today = Gs1Date(2026, 11, 25)

    private fun wording(language: WordingLanguage) = ResultWording(language, platformLocaleOf(language.tag, "AR"), today)

    @Test
    fun `text reads the catalog phrase in english and spanish`() {
        assertEquals("QR code", wording(WordingLanguage.ENGLISH).text(FormatKeys.qrCode))
        assertEquals("Código QR", wording(WordingLanguage.SPANISH).text(FormatKeys.qrCode))
    }

    @Test
    fun `quantity text picks the plural form for one and three in english`() {
        val english = wording(WordingLanguage.ENGLISH)
        assertEquals("1 page could not be read.", english.quantityText(DocumentKeys.skippedPages, 1, 1))
        assertEquals("3 pages could not be read.", english.quantityText(DocumentKeys.skippedPages, 3, 3))
    }

    @Test
    fun `quantity text picks the plural form for one and three in spanish`() {
        val spanish = wording(WordingLanguage.SPANISH)
        assertEquals("No se pudo leer 1 página.", spanish.quantityText(DocumentKeys.skippedPages, 1, 1))
        assertEquals("No se pudieron leer 3 páginas.", spanish.quantityText(DocumentKeys.skippedPages, 3, 3))
    }

    @Test
    fun `the context keeps its language and today`() {
        val spanish = wording(WordingLanguage.SPANISH)
        assertEquals(WordingLanguage.SPANISH, spanish.language)
        assertEquals(today, spanish.today)
    }
}
