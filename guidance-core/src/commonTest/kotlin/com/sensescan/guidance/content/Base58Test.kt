package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNull

class Base58Test {

    @Test
    fun `leading ones are zero bytes and the rest is a big-endian number`() {
        assertContentEquals(byteArrayOf(0), base58Decode("1"))
        assertContentEquals(byteArrayOf(0, 0), base58Decode("11"))
        assertContentEquals(byteArrayOf(57), base58Decode("z"))
        assertContentEquals(byteArrayOf(58), base58Decode("21"))
        assertContentEquals(byteArrayOf(0, 1, 0), base58Decode("15R"))
    }

    @Test
    fun `empty - too long or non base58 text gives null`() {
        assertNull(base58Decode(""))
        assertNull(base58Decode("2".repeat(121)))
        for (text in listOf("0", "O", "I", "l", "2 2")) assertNull(base58Decode(text), text)
    }
}
