package com.sensescan.guidance.content

import java.math.BigInteger
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals

/** Pins the common-code [base58Decode] to the `java.math.BigInteger` decoder it replaces. */
class Base58JdkTest {

    private val alphabet = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"

    private fun jdkBase58(text: String): ByteArray? {
        if (text.isEmpty() || text.length > 120) return null
        var number = BigInteger.ZERO
        for (c in text) {
            val digit = alphabet.indexOf(c)
            if (digit < 0) return null
            number = number.multiply(BigInteger.valueOf(58)).add(BigInteger.valueOf(digit.toLong()))
        }
        val magnitude = number.toByteArray().let { if (it.size > 1 && it[0].toInt() == 0) it.copyOfRange(1, it.size) else it }
        val leadingZeros = text.takeWhile { it == '1' }.length
        val body = if (number.signum() == 0) ByteArray(0) else magnitude
        return ByteArray(leadingZeros) + body
    }

    @Test
    fun `decoding matches BigInteger on edge and random text`() {
        val random = Random(58)
        val edges = listOf(
            "", "1", "11", "111111", "2", "z", "21", "15R", "1z", "zzzzzzzzzz", "z".repeat(120), "z".repeat(121), "1".repeat(120),
            "2".repeat(119) + "0", "0", "O", "I", "l", "+", " ", "1Q1",
            "1BvBMSEYstWetqTFn5Au4m4GFg7xJaNVN2", "3J98t1WpEZ73CNmQviecrnyiWrnqRhWNLy", "4Nd1mBQtrMJVYVfKf2PJy9NZUZdTAsp7D4vH5y2rBQFb",
        )
        val randoms = List(5000) {
            val ones = "1".repeat(random.nextInt(0, 4))
            ones + (0 until random.nextInt(0, 60)).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
        }
        for (text in edges + randoms) {
            assertContentEquals(jdkBase58(text), base58Decode(text), text)
        }
    }
}
