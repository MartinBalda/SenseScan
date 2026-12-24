package com.sensescan.guidance.content

import java.security.MessageDigest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals

/** Pins the common [sha256] to the JDK's `MessageDigest` SHA-256, which `CryptoAddress` used before. */
class Sha256JdkTest {

    private fun jdk(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    @Test
    fun `empty input matches the JDK`() {
        assertContentEquals(jdk(ByteArray(0)), sha256(ByteArray(0)))
    }

    @Test
    fun `abc matches the JDK`() {
        val abc = "abc".encodeToByteArray()
        assertContentEquals(jdk(abc), sha256(abc))
    }

    @Test
    fun `inputs around and past one block match the JDK`() {
        for (size in listOf(55, 56, 63, 64, 65, 119, 120, 128, 1000, 100_000)) {
            val bytes = ByteArray(size) { (it * 31 + 7).toByte() }
            assertContentEquals(jdk(bytes), sha256(bytes), "size $size")
        }
    }

    @Test
    fun `random inputs of length 0 to 300 match the JDK`() {
        val random = Random(20261124)
        for (size in 0..300) {
            repeat(3) {
                val bytes = random.nextBytes(size)
                assertContentEquals(jdk(bytes), sha256(bytes), "size $size")
            }
        }
    }
}
