package com.sensescan.guidance.read

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReadConfirmerTest {

    private val qr = 256
    private val code39 = 2

    @Test
    fun `a single read is not confirmed`() {
        assertFalse(ReadConfirmer().onRead(qr, "https://example.test", nowMillis = 0L))
    }

    @Test
    fun `the same read twice in quick succession is confirmed`() {
        val confirmer = ReadConfirmer(requiredMatches = 2, windowMillis = 1_000L)
        confirmer.onRead(qr, "A", nowMillis = 0L)

        assertTrue(confirmer.onRead(qr, "A", nowMillis = 80L))
    }

    @Test
    fun `a different value in between starts the count again`() {
        val confirmer = ReadConfirmer(requiredMatches = 2, windowMillis = 1_000L)
        confirmer.onRead(code39, "A", nowMillis = 0L)

        assertFalse(confirmer.onRead(code39, "B", nowMillis = 80L))
        assertFalse(confirmer.onRead(code39, "A", nowMillis = 160L))
        assertTrue(confirmer.onRead(code39, "A", nowMillis = 240L))
    }

    @Test
    fun `the same value in a different format is not a match`() {
        val confirmer = ReadConfirmer(requiredMatches = 2, windowMillis = 1_000L)
        confirmer.onRead(code39, "123", nowMillis = 0L)

        assertFalse(confirmer.onRead(qr, "123", nowMillis = 80L))
    }

    @Test
    fun `a matching read after the window has expired starts the count again`() {
        val confirmer = ReadConfirmer(requiredMatches = 2, windowMillis = 1_000L)
        confirmer.onRead(qr, "A", nowMillis = 0L)

        assertFalse(confirmer.onRead(qr, "A", nowMillis = 1_001L))
        assertTrue(confirmer.onRead(qr, "A", nowMillis = 1_500L))
    }

    @Test
    fun `a read exactly at the window edge still matches`() {
        val confirmer = ReadConfirmer(requiredMatches = 2, windowMillis = 1_000L)
        confirmer.onRead(qr, "A", nowMillis = 0L)

        assertTrue(confirmer.onRead(qr, "A", nowMillis = 1_000L))
    }

    @Test
    fun `three required matches need three reads`() {
        val confirmer = ReadConfirmer(requiredMatches = 3, windowMillis = 1_000L)
        confirmer.onRead(qr, "A", nowMillis = 0L)

        assertFalse(confirmer.onRead(qr, "A", nowMillis = 80L))
        assertTrue(confirmer.onRead(qr, "A", nowMillis = 160L))
    }

    @Test
    fun `one required match confirms at once`() {
        assertTrue(ReadConfirmer(requiredMatches = 1).onRead(qr, "A", nowMillis = 0L))
    }

    @Test
    fun `reset forgets the pending read`() {
        val confirmer = ReadConfirmer(requiredMatches = 2, windowMillis = 1_000L)
        confirmer.onRead(qr, "A", nowMillis = 0L)
        confirmer.reset()

        assertFalse(confirmer.onRead(qr, "A", nowMillis = 80L))
    }

    @Test
    fun `invalid tuning is rejected`() {
        assertFailsWith<IllegalArgumentException> { ReadConfirmer(requiredMatches = 0) }
        assertFailsWith<IllegalArgumentException> { ReadConfirmer(windowMillis = 0L) }
    }
}
