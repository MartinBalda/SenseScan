package com.sensescan.guidance.wording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PositionalFormatTest {

    @Test
    fun `text without placeholders comes back unchanged`() {
        assertEquals("Ready to scan.", formatPositional("Ready to scan.", arrayOf<Any?>()))
    }

    @Test
    fun `positional string and integer placeholders take their arguments`() {
        assertEquals(
            "QR code: hello - 3 of 12",
            formatPositional("%1\$s code: %2\$s - %3\$d of %4\$d", arrayOf<Any>("QR", "hello", 3, 12L)),
        )
    }

    @Test
    fun `arguments can be reordered and repeated`() {
        assertEquals("b a b", formatPositional("%2\$s %1\$s %2\$s", arrayOf("a", "b")))
    }

    @Test
    fun `a double percent sign is a literal percent sign`() {
        assertEquals("Battery low: 15%", formatPositional("Battery low: %1\$d%%", arrayOf(15)))
        assertEquals("Batería baja: 15 %", formatPositional("Batería baja: %1\$d %%", arrayOf(15)))
    }

    @Test
    fun `extra arguments are ignored as android ignores them`() {
        assertEquals("Only the first page was read", formatPositional("Only the first page was read", arrayOf(1)))
    }

    @Test
    fun `null and integer values print like java does`() {
        assertEquals("null 7 -42", formatPositional("%1\$s %2\$s %3\$d", arrayOf(null, 7, -42)))
        assertEquals("null", formatPositional("%1\$d", arrayOf<Any?>(null)))
    }

    @Test
    fun `a missing argument fails loudly`() {
        assertFailsWith<IllegalArgumentException> { formatPositional("%1\$s and %2\$s", arrayOf("one")) }
    }

    @Test
    fun `an integer placeholder rejects a string`() {
        assertFailsWith<IllegalArgumentException> { formatPositional("%1\$d", arrayOf("3")) }
    }

    @Test
    fun `unsupported specifiers fail loudly`() {
        listOf("%s", "%d", "%1\$f", "%1\$.2f", "%0\$s", "%1s", "50%", "%1\$", "%n", "%1\$5d").forEach { template ->
            assertFailsWith<IllegalArgumentException>(template) { formatPositional(template, arrayOf<Any>("a", 1)) }
        }
    }

    @Test
    fun `placeholders report each index with its conversion`() {
        assertEquals(mapOf(1 to 's', 2 to 'd'), placeholdersOf("%2\$d of %1\$s - %1\$s 100%%"))
        assertEquals(emptyMap(), placeholdersOf("No placeholders 100%%"))
    }

    @Test
    fun `one index used with two conversions is rejected`() {
        assertFailsWith<IllegalArgumentException> { placeholdersOf("%1\$s %1\$d") }
    }
}
