package com.sensescan.sample

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The English text is en-US and uses full forms: no British spellings or words and no
 * contractions. Reads the resource files directly, so it also covers the iOS app's English
 * strings, which no local test loads.
 */
class EnglishSpellingTest {

    private val sources = listOf(
        "src/main/res/values/strings.xml",
        "src/main/res/values/help_strings.xml",
        "src/main/res/values/about_strings.xml",
        "../ui-android/src/main/res/values/strings.xml",
        "../ios/SenseScan/Resources/en.lproj/Localizable.strings",
    )

    private val britishOrContracted = Regex(
        "torch|practis|cancell|centre|towards|leaflet|expiry|colour|favour|behaviour|licence|labell|" +
            """analys(e|ed|ing)\b|n\\?'t|\\?'d |\\?'re |\\?'ll |it\\?'s""",
        RegexOption.IGNORE_CASE,
    )

    @Test
    fun `English strings use American spelling and full forms`() {
        val found = sources.flatMap { path ->
            val file = File(path)
            check(file.isFile) { "missing $path" }
            strings(file.readText()).filter { britishOrContracted.containsMatchIn(it) }.map { "$path: $it" }
        }
        assertEquals(emptyList<String>(), found)
    }

    /**
     * The user-facing values: XML `<string>` bodies, `<item>` bodies of `<plurals>` and
     * `<string-array>`, or the right side of `"key" = "value";`.
     */
    private fun strings(text: String): List<String> {
        val xml = Regex("""<(string|item)\b[^>]*>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL).findAll(text).map { it.groupValues[2] }
        val ios = Regex("""^\s*"[^"]*"\s*=\s*"(.*)";\s*$""", RegexOption.MULTILINE).findAll(text).map { it.groupValues[1] }
        return (xml + ios).toList()
    }
}
