package com.sensescan.guidance.result

import com.sensescan.guidance.content.LinkWarning
import com.sensescan.guidance.wording.LinkWarningKeys
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

/** Link warning sentences, as `ScannedContentWordingTest` and `ScanContractTest` in `:ui-android` pin them. */
class LinkWarningSentencesTest {

    @Test
    fun `several warnings follow the details order in English`() {
        assertEquals(
            listOf(
                "It does not use a secure connection.",
                "It uses an unusual port.",
                "Its name looks like Mercado Pago, but it is not its official site.",
            ),
            linkWarningSentences(WordingLanguage.ENGLISH, "http://mercadopaago.example:8080/"),
        )
    }

    @Test
    fun `an embedded domain is named in English`() {
        assertEquals(
            listOf(LinkWarning.EMBEDDED_DOMAIN to "Its name includes another domain, mercadopago.com.ar, before the real one."),
            linkWarningsWithSentences(WordingLanguage.ENGLISH, "https://mercadopago.com.ar.sitiotrucho.com"),
        )
    }

    @Test
    fun `a look-alike brand is named in Spanish`() {
        assertEquals(
            listOf("El nombre se parece a Mercado Pago, pero no es su sitio oficial."),
            linkWarningSentences(WordingLanguage.SPANISH, "https://mercadopag0.com/pagar"),
        )
    }

    @Test
    fun `each warning has its key and a missing name falls back to empty`() {
        assertEquals(LinkWarningKeys.notHttps, warningMessageKey(LinkWarning.NOT_HTTPS))
        assertEquals(LinkWarningKeys.lookalikeBrand, warningMessageKey(LinkWarning.LOOKALIKE_BRAND))
        assertEquals(LinkWarning.entries.size, LinkWarning.entries.map(::warningMessageKey).toSet().size)
        assertEquals("No usa una conexión segura.", warningMessage(WordingLanguage.SPANISH, LinkWarning.NOT_HTTPS, null))
        assertEquals(
            "Its name includes another domain, , before the real one.",
            warningMessage(WordingLanguage.ENGLISH, LinkWarning.EMBEDDED_DOMAIN, null),
        )
    }
}
