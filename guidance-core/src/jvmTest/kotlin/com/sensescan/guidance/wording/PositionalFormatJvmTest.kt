package com.sensescan.guidance.wording

import java.util.Locale
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Android's `Resources.getString(id, args)` is `String.format(resourcesLocale, text, args)`, so
 * the shared formatter must give exactly what `java.lang.String.format` gives for the specifiers
 * the app's strings use: `%n$s`, `%n$d` and `%%`.
 */
class PositionalFormatJvmTest {

    private val locales = listOf(Locale.ENGLISH, Locale.forLanguageTag("es"), Locale.forLanguageTag("es-AR"), Locale.US)
    private val samples = listOf("", "QR", "hola", "Código", "a%b", "\$1", "100%%", "ñandú ü", "😀", "line\nbreak", " ")

    @Test
    fun `random templates format exactly like java string format`() {
        val random = Random(20261124)
        repeat(400) {
            val args: Array<Any?> = Array(3) { randomArgument(random) }
            val template = randomTemplate(random, args)
            val locale = locales[random.nextInt(locales.size)]
            assertEquals(String.format(locale, template, *args), formatPositional(template, args), template)
        }
    }

    @Test
    fun `a missing argument fails in both`() {
        assertFailsWith<java.util.MissingFormatArgumentException> { String.format(Locale.ENGLISH, "%2\$s", "a") }
        assertFailsWith<IllegalArgumentException> { formatPositional("%2\$s", arrayOf("a")) }
    }

    @Test
    fun `the language of a platform locale follows its language code`() {
        assertEquals(WordingLanguage.SPANISH, WordingLanguage.of(Locale.forLanguageTag("es-AR")))
        assertEquals(WordingLanguage.SPANISH, WordingLanguage.of(Locale("es")))
        assertEquals(WordingLanguage.ENGLISH, WordingLanguage.of(Locale.UK))
        assertEquals(WordingLanguage.ENGLISH, WordingLanguage.of(Locale.forLanguageTag("pt-BR")))
        assertEquals(WordingLanguage.ENGLISH, WordingLanguage.of(Locale.ROOT))
    }

    private fun randomArgument(random: Random): Any? = when (random.nextInt(6)) {
        0 -> random.nextInt()
        1 -> random.nextInt(-20, 2_000)
        2 -> random.nextLong()
        3 -> listOf(0, 1, -1, Int.MAX_VALUE, Int.MIN_VALUE, Long.MIN_VALUE)[random.nextInt(6)]
        4 -> null
        else -> samples[random.nextInt(samples.size)]
    }

    private fun randomTemplate(random: Random, args: Array<Any?>): String = buildString {
        repeat(random.nextInt(1, 7)) {
            when (random.nextInt(4)) {
                0 -> append(samples[random.nextInt(samples.size)].replace("%", "%%"))

                1 -> append("%%")

                else -> {
                    val index = random.nextInt(args.size)
                    val integer = args[index] == null || args[index] is Int || args[index] is Long
                    val conversion = if (integer && random.nextBoolean()) 'd' else 's'
                    append('%').append(index + 1).append('$').append(conversion)
                }
            }
        }
    }
}
