package com.sensescan.guidance.content

import java.net.IDN
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pins the common [punycodeOrNull] (RFC 3492) to the JDK's `IDN.toASCII`, on labels that IDNA's
 * nameprep leaves unchanged (lowercase, already normalised), so the only step that differs is the
 * punycode encoding itself. The iOS side of `idnToAsciiOrNull` uses it.
 */
class PunycodeJdkTest {

    private fun jdk(label: String): String? =
        try {
            IDN.toASCII(label, IDN.ALLOW_UNASSIGNED)
        } catch (error: IllegalArgumentException) {
            null
        }

    @Test
    fun `RFC 3492 sample labels match the JDK`() {
        for (label in listOf("münchen", "españa", "例え", "пример", "δοκιμή", "bücher-3", "ñ", "a-ñ-b", "日本語ドメイン")) {
            assertEquals(jdk(label), "xn--" + punycodeOrNull(label), label)
        }
    }

    @Test
    fun `a lone surrogate has no punycode`() {
        assertNull(punycodeOrNull("a\uD800b"))
    }

    @Test
    fun `random nameprep-stable labels match the JDK`() {
        // Ranges nameprep maps to themselves: ASCII lowercase, digits and hyphen; Latin-1 lowercase
        // without sharp s; Greek lowercase without final sigma; Cyrillic lowercase; Hiragana; CJK.
        val ranges = listOf(
            'a'.code..'z'.code, '0'.code..'9'.code, '-'.code..'-'.code,
            0xE0..0xF6, 0xF8..0xFF, 0x3B1..0x3C1, 0x3C3..0x3C9, 0x430..0x44F, 0x3041..0x3093, 0x4E00..0x9FA5,
        )
        val random = Random(20261124)
        var compared = 0
        repeat(5_000) {
            val length = 1 + random.nextInt(20)
            val label = buildString {
                repeat(length) {
                    val range = ranges[random.nextInt(ranges.size)]
                    append(Char(range.first + random.nextInt(range.last - range.first + 1)))
                }
            }
            if (label.all { it.code < 0x80 }) return@repeat
            val expected = jdk(label) ?: return@repeat
            assertEquals(expected, "xn--" + punycodeOrNull(label), label)
            compared++
        }
        assertTrue(compared > 4_000, "only $compared labels compared")
    }
}
