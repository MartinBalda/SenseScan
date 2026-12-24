package com.sensescan.guidance.content

import java.util.Base64
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals

/** Pins the common-code [base64DecodeOrNull] to `java.util.Base64.getDecoder()` and `getUrlDecoder()`. */
class Base64JdkTest {

    private fun jdk(text: String, urlSafe: Boolean): ByteArray? = try {
        (if (urlSafe) Base64.getUrlDecoder() else Base64.getDecoder()).decode(text)
    } catch (_: IllegalArgumentException) {
        null
    }

    @Test
    fun `decoding matches the jdk on edge and random text`() {
        val edges = listOf(
            "", "Q", "=", "==", "===", "QQ", "QQ=", "QQ==", "QQ===", "QUI", "QUI=", "QUI==", "QUJD", "QUJD=", "QUJD==",
            "QUJDQ", "QUJDQQ", "QUJDQQ=", "QUJDQQ==", "QR==", "QR", "QUJ=", "QUK=", "Q===", "QU=D", "QQ==QQ", "QQ=A",
            "=QUJD", "QU JD", " QUJD", "QUJD\n", "QUJD\t", "QUJé", "QUJ€", "+/8", "-_8", "+_8", "-/8", "+/+/", "-_-_",
            "eyJ2ZXIiOjF9", "eyJ2ZXIiOjF9===", "eyJ2ZXIiOjF9\r\n", "%3D", "QUJD%3D%3D", "QQ\u0000=",
        )
        val random = Random(64)
        val alphabet = "AQgw+/-_= é\n"
        val randoms = List(20000) { (0 until random.nextInt(0, 10)).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("") }
        for (text in edges + randoms) {
            for (urlSafe in listOf(false, true)) {
                assertContentEquals(jdk(text, urlSafe), base64DecodeOrNull(text, urlSafe), "'$text' urlSafe=$urlSafe")
            }
        }
    }
}
