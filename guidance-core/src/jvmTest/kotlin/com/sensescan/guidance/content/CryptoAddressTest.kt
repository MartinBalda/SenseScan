package com.sensescan.guidance.content

import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Address checks behind the crypto payment links: Base58Check and Bech32/Bech32m (BIP173, BIP350),
 * EIP-55 for Ethereum (Keccak-256), and a 32-byte Base58 key for Solana. Known vectors from the
 * specifications; other addresses are built here from zero payloads.
 */
class CryptoAddressTest {

    private val base58Alphabet = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)

    /** Base58Check of [version] followed by a 20-byte zero payload, for networks with no vector at hand. */
    private fun base58Check(version: Int): String {
        val body = byteArrayOf(version.toByte()) + ByteArray(20)
        val full = body + sha256(sha256(body)).copyOf(4)
        var number = java.math.BigInteger(1, full)
        val out = StringBuilder()
        val base = java.math.BigInteger.valueOf(58)
        while (number.signum() > 0) {
            val (q, r) = number.divideAndRemainder(base)
            out.append(base58Alphabet[r.toInt()])
            number = q
        }
        full.takeWhile { it.toInt() == 0 }.forEach { _ -> out.append('1') }
        return out.reverse().toString()
    }

    @Test
    fun `keccak256 matches the empty-input vector`() {
        assertEquals(
            "c5d2460186f7233c927e7db2dcc703c0e500b653ca82273b7bfad8045d85a470",
            keccak256(ByteArray(0)).joinToString("") { "%02x".format(it) },
        )
    }

    @Test
    fun `Bitcoin addresses pass with valid check digits and fail when one character changes`() {
        listOf(
            "1BvBMSEYstWetqTFn5Au4m4GFg7xJaNVN2",
            "3J98t1WpEZ73CNmQviecrnyiWrnqRhWNLy",
            "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
            "BC1QAR0SRRR7XFKVY5L643LYDNW9RE59GTZZWF5MDQ",
            "bc1p5d7rjq7g6rdk2yhzks9smlaqtedr4dekq08ge8ztwac72sfr9rusxg3297",
        ).forEach { assertTrue(isValidCryptoAddress(CryptoNetwork.BITCOIN, it), it) }
        listOf(
            "1BvBMSEYstWetqTFn5Au4m4GFg7xJaNVN3",
            "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdx",
            "bc1qAr0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
            "ltc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
            "hello",
        ).forEach { assertFalse(isValidCryptoAddress(CryptoNetwork.BITCOIN, it), it) }
    }

    @Test
    fun `Litecoin and Dogecoin accept only their own version bytes`() {
        listOf(0x30, 0x32, 0x05).forEach { assertTrue(isValidCryptoAddress(CryptoNetwork.LITECOIN, base58Check(it)), "LTC $it") }
        listOf(0x1E, 0x16).forEach { assertTrue(isValidCryptoAddress(CryptoNetwork.DOGECOIN, base58Check(it)), "DOGE $it") }
        assertFalse(isValidCryptoAddress(CryptoNetwork.DOGECOIN, base58Check(0x00)))
        assertFalse(isValidCryptoAddress(CryptoNetwork.LITECOIN, base58Check(0x1E)))
    }

    @Test
    fun `Ethereum checks EIP-55 only when the case is mixed`() {
        listOf(
            "0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAed",
            "0xfB6916095ca1df60bB79Ce92cE3Ea74c37c5d359",
            "0xdbF03B407c01E7cD3CBea99509d93f8DDDC8C6FB",
            "0xD1220A0cf47c7B9Be7A2E6BA89F429762e7b9aDb",
            "0x5aaeb6053f3e94c9b9a09f33669435e7ef1beaed",
        ).forEach { assertTrue(isValidCryptoAddress(CryptoNetwork.ETHEREUM, it), it) }
        listOf(
            "0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAeD",
            "0x5aaeb6053f3e94c9b9a09f33669435e7ef1bea",
            "5aaeb6053f3e94c9b9a09f33669435e7ef1beaed",
        ).forEach { assertFalse(isValidCryptoAddress(CryptoNetwork.ETHEREUM, it), it) }
    }

    @Test
    fun `a Solana address is Base58 for exactly 32 bytes`() {
        assertTrue(isValidCryptoAddress(CryptoNetwork.SOLANA, "So11111111111111111111111111111111111111112"))
        assertTrue(isValidCryptoAddress(CryptoNetwork.SOLANA, "11111111111111111111111111111111"))
        assertFalse(isValidCryptoAddress(CryptoNetwork.SOLANA, "So1111111111111111111111111111111111111111"))
        assertFalse(isValidCryptoAddress(CryptoNetwork.SOLANA, "So11111111111111111111111111111111111111110"))
    }
}
