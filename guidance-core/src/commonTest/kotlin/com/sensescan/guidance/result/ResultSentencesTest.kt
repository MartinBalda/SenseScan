package com.sensescan.guidance.result

import com.sensescan.guidance.content.CryptoNetwork
import com.sensescan.guidance.content.CryptoRequest
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The two-factor and GS1 product sentences and the address whose link warnings the result
 * sentence names. Expectations come from `TwoFactorResultTest`, `ScannedContentWordingTest` and
 * `ProductNameSentenceTest` in `:ui-android`. Month names are platform locale data, so dates are
 * composed with [formatGs1Date] here; the literal dates are pinned on the JVM by `ResultSentencesJvmTest`.
 */
class ResultSentencesTest {

    private val today = Gs1Date(2026, 11, 25)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", "US"), today)

    private val google = ScannedContent.TwoFactorSetup(issuer = "Google", account = "ana@example.com", hasSecret = true)

    private fun date(wording: ResultWording, date: Gs1Date) = formatGs1Date(date, wording.locale)

    @Test
    fun `a two-factor code names the service and the account in English`() {
        assertEquals("Two-step verification code for Google, account ana@example.com", twoFactorSetupSentence(english, google))
        assertEquals("Two-step verification code for the account ana@example.com", twoFactorSetupSentence(english, google.copy(issuer = null)))
        assertEquals("Two-step verification code for Google", twoFactorSetupSentence(english, google.copy(account = null)))
        assertEquals("Two-step verification code", twoFactorSetupSentence(english, google.copy(issuer = null, account = null)))
    }

    @Test
    fun `a two-factor code names the service and the account in Spanish`() {
        assertEquals("Código de verificación en dos pasos de Google, cuenta ana@example.com", twoFactorSetupSentence(spanish, google))
        assertEquals("Código de verificación en dos pasos para la cuenta ana@example.com", twoFactorSetupSentence(spanish, google.copy(issuer = null)))
        assertEquals("Código de verificación en dos pasos de Google", twoFactorSetupSentence(spanish, google.copy(account = null)))
        assertEquals("Código de verificación en dos pasos", twoFactorSetupSentence(spanish, google.copy(issuer = null, account = null)))
    }

    @Test
    fun `a GS1 product without dates says Product or its batch or its name`() {
        val bare = ScannedContent.Gs1Product(gtin = "07790895000997")
        val onlyBatch = bare.copy(batch = "L1")
        assertEquals("Product", gs1ProductSentence(english, bare, null))
        assertEquals("Product with batch L1", gs1ProductSentence(english, onlyBatch, null))
        assertEquals("Producto, lote L1", gs1ProductSentence(spanish, onlyBatch, null))
        assertEquals("Dove soap, batch L1", gs1ProductSentence(english, onlyBatch, "Dove soap"))
        assertEquals("Dove soap", gs1ProductSentence(english, bare, "Dove soap"))
    }

    @Test
    fun `a GS1 expiry reads expired or expires against today and never the GTIN`() {
        val past = ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2020, 1, 1))
        val future = ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2027, 8, 31), batch = "L2309A")
        assertEquals("Product, expired on ${date(english, Gs1Date(2020, 1, 1))}", gs1ProductSentence(english, past, null))
        assertEquals(
            "Producto, vence el ${date(spanish, Gs1Date(2027, 8, 31))}, lote L2309A",
            gs1ProductSentence(spanish, future, null),
        )
        val later = ResultWording(WordingLanguage.ENGLISH, english.locale, Gs1Date(2027, 9, 1))
        assertEquals(
            "Dove soap, expired on ${date(later, Gs1Date(2027, 8, 31))}, batch L2309A",
            gs1ProductSentence(later, future, "Dove soap"),
        )
    }

    @Test
    fun `a GS1 best-before date is said when there is no expiry`() {
        val product = ScannedContent.Gs1Product(gtin = "07622300123456", bestBefore = Gs1Date(2027, 3, 1))
        assertEquals("Product, best before ${date(english, Gs1Date(2027, 3, 1))}", gs1ProductSentence(english, product, null))
        assertEquals(
            "Producto, consumir preferentemente antes del ${date(spanish, Gs1Date(2027, 3, 1))}",
            gs1ProductSentence(spanish, product, null),
        )
    }

    @Test
    fun `the link whose warnings are named comes from links invoices GS1 and crypto requests`() {
        val url = "https://example.com"
        assertEquals(url, linkUrlOf(ScannedContent.WebLink(host = "example.com", secure = true, url = url)))
        assertEquals(url, linkUrlOf(ScannedContent.Gs1Product(gtin = "07622300123456", link = url)))
        assertEquals(
            url,
            linkUrlOf(ScannedContent.ArcaInvoice(Gs1Date(2024, 9, 8), "30000000007", "12100", "PES", "10", "1", "94", url)),
        )
        assertEquals(url, linkUrlOf(ScannedContent.SpainInvoice("89890001K", "12345678-G33", Gs1Date(2024, 9, 8), "1234.56", url)))
        val website = ScannedContent.CryptoPayment(
            network = CryptoNetwork.SOLANA, request = CryptoRequest.TRANSACTION_REQUEST, address = null, addressValid = false,
            amount = null, label = null, message = null, requestHost = "example.com", requestUrl = url,
        )
        assertEquals(url, linkUrlOf(website))
        assertNull(linkUrlOf(ScannedContent.PlainText("https://example.com")))
        assertNull(linkUrlOf(ScannedContent.Gs1Product(gtin = "07622300123456")))
    }
}
