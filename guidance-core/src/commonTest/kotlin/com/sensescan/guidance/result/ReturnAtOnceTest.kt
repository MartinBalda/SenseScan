package com.sensescan.guidance.result

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** When an app that asked for the answer at once gets it, and when the result screen still shows. */
class ReturnAtOnceTest {

    private val today = Gs1Date(2026, 12, 27)
    private val link = ScannedContent.WebLink(host = "example.com", secure = true, url = "https://example.com")
    private val payment = ScannedContent.Payment(merchantName = "Corner Store", city = null, amount = "42.50", currencyCode = "840")

    private fun returns(
        content: ScannedContent,
        requested: Boolean = true,
        codesRead: Int = 1,
        wholeSourceRead: Boolean = true,
    ) = returnsAtOnce(requested, codesRead, wholeSourceRead, content, today)

    @Test
    fun `one code without warnings returns at once`() {
        listOf(
            link, payment,
            ScannedContent.PlainText("hello"),
            ScannedContent.ProductNumber("7790895000997"),
            ScannedContent.Gs1Product(gtin = "07790895000997", expiry = today),
        ).forEach { assertTrue(returns(it), "$it") }
    }

    @Test
    fun `an app that did not ask gets the result screen`() {
        assertFalse(returns(link, requested = false))
    }

    @Test
    fun `several codes or none never return at once`() {
        assertFalse(returns(link, codesRead = 2))
        assertFalse(returns(link, codesRead = 0))
    }

    @Test
    fun `a document that was not read whole shows its note first`() {
        assertFalse(returns(link, wholeSourceRead = false))
    }

    @Test
    fun `every warning the result sentence says stops it`() {
        listOf(
            ScannedContent.WebLink(host = "example.com", secure = false, url = "http://example.com"),
            ScannedContent.WebLink(host = "mercadopaago.example", secure = true, url = "https://mercadopaago.example/"),
            ScannedContent.PlainText("pay\u200Bme"),
            payment.copy(amount = "12abc"),
        ).forEach { assertFalse(returns(it), "$it") }
    }

    @Test
    fun `a code that cannot be trusted or read stops it`() {
        assertFalse(returns(ScannedContent.UnreadablePayment))
        assertFalse(returns(ScannedContent.Gs1Unreadable("0184700067738190")))
    }

    @Test
    fun `an expired product stops it`() {
        assertFalse(returns(ScannedContent.Gs1Product(gtin = "07790895000997", expiry = Gs1Date(2026, 12, 26))))
    }
}
