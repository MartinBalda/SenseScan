package com.sensescan.ui

import kotlin.test.Test
import kotlin.test.assertEquals

/** [personDisplayName]: a name read in capitals is shown and spoken with a capital per word. Values are synthetic. */
class PersonNameTest {

    @Test
    fun `a name in capitals gets a capital letter at the start of each word`() {
        assertEquals("Ana Perez", personDisplayName("ANA PEREZ"))
        assertEquals("Pérez Gómez", personDisplayName("PÉREZ GÓMEZ"))
    }

    @Test
    fun `a hyphen or an apostrophe starts a new capital, as in compound names`() {
        assertEquals("Marie-Claire O'Brien", personDisplayName("MARIE-CLAIRE O'BRIEN"))
    }

    @Test
    fun `a name with any lower-case letter is kept as written`() {
        assertEquals("Ana McDonald", personDisplayName("Ana McDonald"))
        assertEquals("de la Cruz", personDisplayName("de la Cruz"))
    }

    @Test
    fun `spacing is kept and a name without letters is unchanged`() {
        assertEquals("Ana  Perez", personDisplayName("ANA  PEREZ"))
        assertEquals("", personDisplayName(""))
        assertEquals("123", personDisplayName("123"))
    }
}
