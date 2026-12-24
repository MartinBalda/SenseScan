package com.sensescan.guidance.result

import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

/** The outcome when one picture holds several codes, as `ScanActivitySeveralCodesTest` pins it. */
class SeveralCodesTest {

    @Test
    fun `several codes are counted in English`() {
        assertEquals("2 codes found. Choose one.", severalCodesMessage(WordingLanguage.ENGLISH, 2))
        assertEquals("3 codes found. Choose one.", severalCodesMessage(WordingLanguage.ENGLISH, 3))
    }

    @Test
    fun `several codes are counted in Spanish`() {
        assertEquals("Se encontraron 2 códigos. Elige uno.", severalCodesMessage(WordingLanguage.SPANISH, 2))
        assertEquals("Se encontró un código. Elige uno.", severalCodesMessage(WordingLanguage.SPANISH, 1))
    }
}
