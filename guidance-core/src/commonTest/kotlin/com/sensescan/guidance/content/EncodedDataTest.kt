package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [looksLikeEncodedData] is deliberately conservative: a false positive would hide real
 * text from the user, a false negative only means the value is spoken as before.
 */
class EncodedDataTest {

    @Test
    fun `a base64 login token is encoded data`() {
        val token = "eyJ0b2tlbiI6IkFCQ0RFRjEyMzQ1Njc4OTBhYmNkZWYiLCJleHAiOjE3NjAwMDAwMDB9" +
            "Zm9vYmFyYmF6cXV4MTIzNDU2Nzg5MFpYQ0JOTWFzZGZnaGprbHF3ZXJ0eXVpb3A="
        assertTrue(looksLikeEncodedData(token))
    }

    @Test
    fun `a base64url token with dashes and underscores is encoded data`() {
        assertTrue(looksLikeEncodedData("Zm9vYmFy-YmF6cXV4_MTIzNDU2Nzg5MFpYQ0JOTQ"))
    }

    @Test
    fun `a hex hash is encoded data`() {
        assertTrue(looksLikeEncodedData("9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08"))
    }

    @Test
    fun `a JWT-like token is encoded data`() {
        assertTrue(
            looksLikeEncodedData("eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dBjftJeZ4CVPmB92K27uhbUJU1p1r"),
        )
    }

    @Test
    fun `a short serial number is not encoded data`() {
        assertFalse(looksLikeEncodedData("ABC123456789"))
    }

    @Test
    fun `an ordinary sentence is not encoded data`() {
        assertFalse(looksLikeEncodedData("This is a perfectly ordinary sentence with the number 12345 in it."))
    }

    @Test
    fun `Spanish text with accents is not encoded data`() {
        assertFalse(looksLikeEncodedData("Peluquería-Señora-María-Núñez-Calle-Mayor-12-Madrid"))
    }

    @Test
    fun `a single long word is not encoded data`() {
        assertFalse(looksLikeEncodedData("Pneumonoultramicroscopicsilicovolcanoconiosis"))
    }

    @Test
    fun `digits only are not encoded data`() {
        assertFalse(looksLikeEncodedData("12345678901234567890123456789012345"))
    }

    @Test
    fun `a link without a scheme is not encoded data`() {
        assertFalse(looksLikeEncodedData("www.example.com/some/path/with/a-long-name-123456"))
        assertFalse(looksLikeEncodedData("example.com/some/very/long/path/to/resource123456"))
    }

    @Test
    fun `a dash-separated license key is not encoded data`() {
        assertFalse(looksLikeEncodedData("AB12C-DE34F-GH56J-KL78M-NP90Q-RS12T"))
    }

    @Test
    fun `text with whitespace is not encoded data`() {
        assertFalse(looksLikeEncodedData("Zm9vYmFyYmF6cXV4MTIzNDU2Nzg5MFpY QCBOTQ"))
        assertFalse(looksLikeEncodedData(""))
    }
}
