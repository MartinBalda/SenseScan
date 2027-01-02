package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.CryptoNetwork
import com.sensescan.guidance.content.CryptoRequest
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.scanner.BarcodeFormatName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Crypto payment links: the sentence names the network and the address only by its
 * last four characters, like a card; warnings for an invalid address, a contract call and a website's
 * transaction request; the full address is in the details; the payment notice follows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class CryptoResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val btc = ScannedContent.CryptoPayment(
        network = CryptoNetwork.BITCOIN,
        request = CryptoRequest.PAYMENT,
        address = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
        addressValid = true,
        amount = "0.001",
        label = "Cafe Luna",
        message = "Order 12",
        requestHost = null,
    )

    private fun sentence(content: ScannedContent) = contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE)

    @Test
    fun `a payment names the network, the label, the amount and the last four characters`() {
        assertEquals("Bitcoin payment to Cafe Luna for 0.001 BTC, address ending in 5mdq, QR code", sentence(btc))
        assertEquals("Bitcoin payment, address ending in 5mdq, QR code", sentence(btc.copy(label = null, amount = null)))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish`() {
        assertEquals("Pago en Bitcoin a Cafe Luna por 0,001 BTC, dirección terminada en 5mdq, código QR", sentence(btc))
    }

    @Test
    fun `an invalid address is said before its last four characters`() {
        assertEquals(
            "Bitcoin payment to Cafe Luna for 0.001 BTC, invalid address ending in 5mdq, QR code",
            sentence(btc.copy(addressValid = false)),
        )
    }

    @Test
    fun `a token transfer, a contract call and a website request say what they are`() {
        val eth = btc.copy(network = CryptoNetwork.ETHEREUM, address = "0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAed", label = null, amount = null, message = null)
        assertEquals("Ethereum token transfer, address ending in eAed, QR code", sentence(eth.copy(request = CryptoRequest.TOKEN_TRANSFER)))
        assertEquals(
            "Ethereum link that asks to authorize a contract, not a payment, contract ending in eAed, QR code",
            sentence(eth.copy(request = CryptoRequest.CONTRACT_AUTHORIZATION)),
        )
        val website = btc.copy(network = CryptoNetwork.SOLANA, request = CryptoRequest.TRANSACTION_REQUEST, address = null, addressValid = false, amount = null, label = null, message = null, requestHost = "pay.example.com")
        assertEquals("Solana payment built by the website pay.example.com, QR code", sentence(website))
    }

    @Test
    fun `a contract call, an invalid contract, another chain and an ENS name say so`() {
        val eth = btc.copy(network = CryptoNetwork.ETHEREUM, address = "0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAed", label = null, amount = null, message = null)
        assertEquals("Ethereum link that calls a contract, not a payment, contract ending in eAed, QR code", sentence(eth.copy(request = CryptoRequest.CONTRACT_CALL)))
        assertEquals(
            "Ethereum link that asks to authorize a contract, not a payment, invalid contract ending in eAed, QR code",
            sentence(eth.copy(request = CryptoRequest.CONTRACT_AUTHORIZATION, addressValid = false)),
        )
        assertEquals("Payment on Ethereum-compatible chain 137 for 1, address ending in eAed, QR code", sentence(eth.copy(amount = "1", chainId = "137")))
        assertEquals("Ethereum payment for 1 ETH, name shop.eth, QR code", sentence(eth.copy(amount = "1", address = "shop.eth")))
    }

    @Test
    fun `a website request gets the same link warnings as a web link`() {
        val url = "https://paypal.com.secure-login.example/pay"
        val website = btc.copy(network = CryptoNetwork.SOLANA, request = CryptoRequest.TRANSACTION_REQUEST, address = null, addressValid = false, amount = null, label = null, message = null, requestHost = "paypal.com.secure-login.example", requestUrl = url)
        val warnings = ContentActions.linkWarningSentences(resources, url)

        assertTrue(warnings.isNotEmpty(), "the example host is flagged")
        warnings.forEach { assertTrue(sentence(website).contains(it), sentence(website)) }
    }

    @Test
    fun `the full address is only in the details`() {
        assertFalse(sentence(btc).contains("bc1qar0"))
        assertEquals(
            listOf(
                "Format: QR code",
                "Network: Bitcoin",
                "Address: bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
                "Amount: 0.001 BTC",
                "Name: Cafe Luna",
                "Message: Order 12",
            ),
            detailLinesFor(resources, btc, BarcodeFormatName.QR_CODE),
        )
        assertTrue(detailLinesFor(resources, btc.copy(addressValid = false), BarcodeFormatName.QR_CODE).contains("Address: bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq (invalid)"))
    }

    @Test
    fun `every crypto link gets the payment notice`() {
        assertEquals(resources.wordingText(OutcomeKeys.paymentNotice), paymentNoticeFor(resources, btc))
    }
}
