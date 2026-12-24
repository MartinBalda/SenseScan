package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** [hiddenCharactersIn] finds invisible and direction-changing characters. */
class HiddenCharactersTest {

    @Test
    fun `plain text and ordinary whitespace hide nothing`() {
        assertNull(hiddenCharactersIn("Hello, world\tand a new\nline"))
        assertNull(hiddenCharactersIn("Café ñandú 日本"))
    }

    @Test
    fun `invisible characters are found`() {
        listOf("pay​pal", "a‌b", "a⁠b", "﻿text", "soft­hyphen").forEach {
            assertEquals(HiddenCharacters.INVISIBLE, hiddenCharactersIn(it), it)
        }
    }

    @Test
    fun `direction changes win over invisible characters`() {
        listOf("invoice‮txt.exe", "a‏b", "a⁦b⁩", "x​y‭z").forEach {
            assertEquals(HiddenCharacters.DIRECTION, hiddenCharactersIn(it), it)
        }
    }
}
