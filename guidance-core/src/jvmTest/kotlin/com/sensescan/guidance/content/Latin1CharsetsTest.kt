package com.sensescan.guidance.content

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Pins the common-code decoders to the JDK decoders they replace, byte by byte. */
class Latin1CharsetsTest {

    private fun jdkStrict(bytes: ByteArray, name: String): String? = try {
        Charset.forName(name).newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
    } catch (error: CharacterCodingException) {
        null
    }

    @Test
    fun `every single byte decodes like the jdk in each iso 8859 part`() {
        for ((part, name) in listOf(2 to "ISO-8859-2", 4 to "ISO-8859-4", 5 to "ISO-8859-5", 7 to "ISO-8859-7", 15 to "ISO-8859-15")) {
            for (value in 0..255) {
                val bytes = byteArrayOf(value.toByte())
                assertEquals(jdkStrict(bytes, name), iso8859OrNull(bytes, part), "$name byte $value")
            }
        }
    }

    @Test
    fun `an undefined iso 8859-7 byte gives null`() {
        assertNull(iso8859OrNull(byteArrayOf(0x41, 0xAE.toByte()), 7))
    }

    @Test
    fun `an unsupported part gives null`() {
        assertNull(iso8859OrNull(byteArrayOf(0x41), 10))
    }

    @Test
    fun `latin1 round trips every byte like the jdk`() {
        val bytes = ByteArray(256) { it.toByte() }
        val text = latin1StringOf(bytes)
        assertEquals(String(bytes, Charsets.ISO_8859_1), text)
        assertEquals(text.toByteArray(Charsets.ISO_8859_1).toList(), latin1BytesOf(text).toList())
        assertEquals(String(bytes, 0, 10, Charsets.ISO_8859_1), latin1StringOf(bytes, 10))
    }

    @Test
    fun `strict utf-8 accepts valid text and rejects what the jdk rejects`() {
        val samples = listOf(
            "niño €".toByteArray(Charsets.UTF_8),
            byteArrayOf(0x80.toByte()),
            byteArrayOf(0xC0.toByte(), 0xAF.toByte()),
            byteArrayOf(0xED.toByte(), 0xA0.toByte(), 0x80.toByte()),
            byteArrayOf(0xE2.toByte(), 0x82.toByte()),
        )
        for (bytes in samples) assertEquals(jdkStrict(bytes, "UTF-8"), utf8OrNull(bytes), bytes.toList().toString())
    }
}
