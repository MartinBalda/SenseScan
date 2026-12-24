package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNull

class Base64TextTest {

    private fun bytes(text: String) = text.encodeToByteArray()

    @Test
    fun `padded and unpadded text decodes`() {
        assertContentEquals(bytes("ABC"), base64DecodeOrNull("QUJD", urlSafe = false))
        assertContentEquals(bytes("A"), base64DecodeOrNull("QQ==", urlSafe = false))
        assertContentEquals(bytes("A"), base64DecodeOrNull("QQ", urlSafe = false))
        assertContentEquals(bytes("AB"), base64DecodeOrNull("QUI=", urlSafe = false))
        assertContentEquals(ByteArray(0), base64DecodeOrNull("", urlSafe = false))
    }

    @Test
    fun `non zero trailing bits are accepted as the jdk does`() {
        assertContentEquals(bytes("A"), base64DecodeOrNull("QR==", urlSafe = false))
    }

    @Test
    fun `each decoder takes only its own alphabet`() {
        assertContentEquals(byteArrayOf(-5, -1), base64DecodeOrNull("-_8", urlSafe = true))
        assertContentEquals(byteArrayOf(-5, -1), base64DecodeOrNull("+/8", urlSafe = false))
        assertNull(base64DecodeOrNull("+/8", urlSafe = true))
        assertNull(base64DecodeOrNull("-_8", urlSafe = false))
    }

    @Test
    fun `bad padding - stray characters and dangling units give null`() {
        for (text in listOf("Q", "=", "QQ=", "QQ=A", "Q===", "QUJD=", "QU=D", "QUJD QQ", "QUJé", "QUJDQ", "QQ==QQ")) {
            assertNull(base64DecodeOrNull(text, urlSafe = false), text)
        }
    }
}
