package com.sensescan.guidance.result

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

/** What an app that skips the result screen is warned about besides the link, as data with its sentence. */
class ContentWarningsTest {

    private val locale = platformLocaleOf("en", "US")
    private val today = Gs1Date(2026, 12, 27)
    private val yesterday = Gs1Date(2026, 12, 26)
    private val payment = ScannedContent.Payment(merchantName = "Corner Store", city = null, amount = "42.50", currencyCode = "840")

    private fun warnings(content: ScannedContent, language: WordingLanguage = WordingLanguage.ENGLISH) =
        contentWarningsWithSentences(ResultWording(language, locale, today), content)

    private fun product(expiry: Gs1Date?) = ScannedContent.Gs1Product(gtin = "07790895000997", expiry = expiry)

    @Test
    fun `a code with nothing to warn about gives none`() {
        listOf(
            payment,
            product(null),
            product(today),
            ScannedContent.PlainText("hello"),
            ScannedContent.WebLink(host = "example.com", secure = false, url = "http://example.com"),
        ).forEach { assertEquals(emptyList(), warnings(it), "$it") }
    }

    @Test
    fun `an expired product says since when`() {
        val date = formatGs1Date(yesterday, locale)
        assertEquals(listOf(ContentWarning.EXPIRED_PRODUCT to "The product expired on $date."), warnings(product(yesterday)))
        assertEquals(
            listOf(ContentWarning.EXPIRED_PRODUCT to "El producto venció el $date."),
            warnings(product(yesterday), WordingLanguage.SPANISH),
        )
    }

    @Test
    fun `each sentence stands on its own`() {
        assertEquals(
            listOf(ContentWarning.HIDDEN_CHARACTERS to "The text has hidden characters."),
            warnings(ScannedContent.PlainText("pay\u200Bme")),
        )
        assertEquals(
            listOf(
                ContentWarning.INVALID_AMOUNT to
                    "The amount in this code is not valid. Check it with whoever is charging you before you pay.",
            ),
            warnings(payment.copy(amount = "12abc")),
        )
        assertEquals(
            listOf(
                ContentWarning.UNREADABLE_CONTENT to
                    "Payment code SenseScan cannot read; it is not known who the money goes to.",
            ),
            warnings(ScannedContent.UnreadablePayment),
        )
        assertEquals(
            listOf(ContentWarning.UNREADABLE_CONTENT to "Product data could not be read safely."),
            warnings(ScannedContent.Gs1Unreadable("0184700067738190")),
        )
    }
}
