package com.sensescan.guidance.result

import kotlin.test.Test
import kotlin.test.assertEquals

/** Names read in capitals, as `PersonNameTest` in `:ui-android` pins them. */
class PersonNamesTest {

    @Test
    fun `a name in capitals gets a capital letter at the start of each word`() {
        assertEquals("Ana Perez", personDisplayName("ANA PEREZ"))
        assertEquals("Pérez Gómez", personDisplayName("PÉREZ GÓMEZ"))
    }

    @Test
    fun `a hyphen or an apostrophe starts a new capital`() {
        assertEquals("Marie-Claire O'Brien", personDisplayName("MARIE-CLAIRE O'BRIEN"))
    }

    @Test
    fun `a name with any lower-case letter or without letters is kept as written`() {
        assertEquals("Ana McDonald", personDisplayName("Ana McDonald"))
        assertEquals("Ana  Perez", personDisplayName("ANA  PEREZ"))
        assertEquals("123", personDisplayName("123"))
    }

    @Test
    fun `a word is capitalized after its starters only`() {
        assertEquals("Enalapril", capitalizedWord("ENALAPRIL", ""))
        assertEquals("Marie-Claire", capitalizedWord("MARIE-CLAIRE", "-"))
        assertEquals("Marie-claire", capitalizedWord("MARIE-CLAIRE", ""))
    }
}
