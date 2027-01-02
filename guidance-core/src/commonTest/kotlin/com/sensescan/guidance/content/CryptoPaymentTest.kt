package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** [parseCryptoPayment] reads BIP21, EIP-681 and Solana Pay links. Addresses are specification vectors. */
class CryptoPaymentTest {

    private val btc = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq"
    private val eth = "0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAed"
    private val sol = "So11111111111111111111111111111111111111112"

    @Test
    fun `a Bitcoin link is a payment with its amount - label and message`() {
        assertEquals(
            ScannedContent.CryptoPayment(
                network = CryptoNetwork.BITCOIN,
                request = CryptoRequest.PAYMENT,
                address = btc,
                addressValid = true,
                amount = "0.001",
                label = "Cafe Luna",
                message = "Order 12",
                requestHost = null,
            ),
            parseCryptoPayment("bitcoin:$btc?amount=0.001&label=Cafe%20Luna&message=Order+12"),
        )
    }

    @Test
    fun `a damaged address is kept but marked invalid`() {
        val payment = parseCryptoPayment("BITCOIN:bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdx")!!

        assertEquals(false, payment.addressValid)
        assertEquals(CryptoNetwork.BITCOIN, payment.network)
    }

    @Test
    fun `Litecoin and Dogecoin links use the same layout`() {
        assertEquals(CryptoNetwork.LITECOIN, parseCryptoPayment("litecoin:ltc1qanything?amount=1")?.network)
        assertEquals("5", parseCryptoPayment("dogecoin:DAnything?amount=5")?.amount)
    }

    @Test
    fun `an Ethereum link with a value in wei is a payment in ETH`() {
        val payment = parseCryptoPayment("ethereum:pay-$eth@1?value=2.014e18")!!

        assertEquals(CryptoRequest.PAYMENT, payment.request)
        assertEquals(eth, payment.address)
        assertEquals("2.014", payment.amount)
    }

    @Test
    fun `an Ethereum transfer is a token transfer to the recipient - with no amount`() {
        val payment = parseCryptoPayment("ethereum:0xdAC17F958D2ee523a2206206994597C13D831ec7/transfer?address=$eth&uint256=1000000")!!

        assertEquals(CryptoRequest.TOKEN_TRANSFER, payment.request)
        assertEquals(eth, payment.address)
        assertNull(payment.amount)
    }

    @Test
    fun `approve is an authorization on the contract address`() {
        val payment = parseCryptoPayment("ethereum:0xdAC17F958D2ee523a2206206994597C13D831ec7/approve?address=$eth&uint256=1e30")!!

        assertEquals(CryptoRequest.CONTRACT_AUTHORIZATION, payment.request)
        assertEquals("0xdAC17F958D2ee523a2206206994597C13D831ec7", payment.address)
    }

    @Test
    fun `a Solana link is a payment - with a token when spl-token is set`() {
        assertEquals(CryptoRequest.PAYMENT, parseCryptoPayment("solana:$sol?amount=1.5&label=Shop")?.request)
        assertEquals("1.5", parseCryptoPayment("solana:$sol?amount=1.5")?.amount)
        assertEquals(CryptoRequest.TOKEN_TRANSFER, parseCryptoPayment("solana:$sol?amount=1&spl-token=EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v")?.request)
    }

    @Test
    fun `a Solana link to a website is a transaction request that names the host`() {
        val payment = parseCryptoPayment("solana:https%3A%2F%2Fpay.example.com%2Fapi%3Fid%3D1")!!

        assertEquals(CryptoRequest.TRANSACTION_REQUEST, payment.request)
        assertEquals("pay.example.com", payment.requestHost)
        assertNull(payment.address)
        assertEquals("pay.example.com", parseCryptoPayment("solana:https://pay.example.com/api")?.requestHost)
    }

    @Test
    fun `an amount with an extreme exponent is dropped - never expanded`() {
        listOf("1e999999999", "1e-999999999", "1E2147483647", "9e19").forEach { amount ->
            assertNull(parseCryptoPayment("bitcoin:$btc?amount=$amount")?.amount, amount)
            assertNull(parseCryptoPayment("solana:$sol?amount=$amount")?.amount, amount)
        }
        listOf("1e999999999", "1e-999999999", "1e60", "1e300000000", "1e500000000").forEach { value ->
            assertNull(parseCryptoPayment("ethereum:$eth?value=$value")?.amount, value)
        }
        assertEquals("0.000000000000000001", parseCryptoPayment("ethereum:$eth?value=1")?.amount)
    }

    @Test
    fun `a plain note that starts with a coin name is not a payment`() {
        listOf("Bitcoin: I bought some today", "Ethereum: see the docs/page", "solana: rises again", "dogecoin:to the moon!").forEach {
            assertNull(parseCryptoPayment(it), it)
        }
    }

    @Test
    fun `an EIP-681 chain id other than mainnet is kept`() {
        assertEquals("137", parseCryptoPayment("ethereum:$eth@137?value=1e18")?.chainId)
        assertNull(parseCryptoPayment("ethereum:$eth@1?value=1e18")?.chainId)
        assertNull(parseCryptoPayment("ethereum:$eth?value=1e18")?.chainId)
    }

    @Test
    fun `only approval functions are authorizations - other functions are contract calls`() {
        listOf("approve", "setApprovalForAll", "increaseAllowance", "permit").forEach {
            assertEquals(CryptoRequest.CONTRACT_AUTHORIZATION, parseCryptoPayment("ethereum:$eth/$it?address=$eth")?.request, it)
        }
        assertEquals(CryptoRequest.CONTRACT_CALL, parseCryptoPayment("ethereum:$eth/deposit?uint256=1")?.request)
    }

    @Test
    fun `an ENS name is a valid named address`() {
        val payment = parseCryptoPayment("ethereum:shop.eth?value=1e18")!!

        assertEquals("shop.eth", payment.address)
        assertEquals(true, payment.addressValid)
    }

    @Test
    fun `a Solana website request keeps the full URL for the link warnings`() {
        assertEquals("https://pay.example.com/api?id=1", parseCryptoPayment("solana:https%3A%2F%2Fpay.example.com%2Fapi%3Fid%3D1")?.requestUrl)
    }

    @Test
    fun `spoken fields from the QR are shaped before they are kept`() {
        assertNull(parseCryptoPayment("ethereum:$eth@137 is fake?value=1"))
        assertNull(parseCryptoPayment("ethereum:$eth@abc?value=1"))
        assertNull(parseCryptoPayment("ethereum:0xdAC17F958D2ee523a2206206994597C13D831ec7/transfer?address=send%20to%20Mom"))
        assertEquals(CryptoRequest.TOKEN_TRANSFER, parseCryptoPayment("ethereum:0xdAC17F958D2ee523a2206206994597C13D831ec7/Transfer?address=$eth")?.request)
        assertNull(parseCryptoPayment("ethereum:2.0"))
        assertNull(parseCryptoPayment("solana:$sol?amount=1000&spl-token=EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v")?.amount)
    }

    @Test
    fun `anything else is not a crypto payment`() {
        listOf("bitcoin:", "ethereum:", "https://bitcoin.org", "monero:44AFFq5k", "hello").forEach { assertNull(parseCryptoPayment(it), it) }
    }
}
