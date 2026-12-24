package com.sensescan.guidance.speech

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SpeechSettingsTest {

    @Test
    fun `defaults are the system voice at normal rate and full volume`() {
        val settings = SpeechSettings()

        assertNull(settings.voiceName)
        assertEquals(1.0f, settings.rate)
        assertEquals(1.0f, settings.volume)
    }

    @Test
    fun `normal rate is the slowest rate`() {
        assertEquals(1.0f, SpeechSettings().slower().rate)
    }

    @Test
    fun `faster raises the rate by a quarter`() {
        assertEquals(1.25f, SpeechSettings().faster().rate)
    }

    @Test
    fun `every rate step from normal to fastest is exact`() {
        var settings = SpeechSettings()
        var hundredths = SpeechSettings.MIN_RATE_HUNDREDTHS
        while (hundredths <= SpeechSettings.MAX_RATE_HUNDREDTHS) {
            assertEquals(hundredths / 100f, settings.rate, "rate at $hundredths hundredths")
            settings = settings.faster()
            hundredths += SpeechSettings.RATE_STEP_HUNDREDTHS
        }
    }

    @Test
    fun `the rate range runs from normal to five times`() {
        var settings = SpeechSettings()
        repeat(50) { settings = settings.faster() }

        assertEquals(5.0f, settings.rate)
    }

    @Test
    fun `quieter lowers the volume by one step`() {
        assertEquals(0.9f, SpeechSettings().quieter().volume)
    }

    @Test
    fun `the volume never reaches silence`() {
        var settings = SpeechSettings()
        repeat(50) { settings = settings.quieter() }

        assertEquals(SpeechSettings.MIN_VOLUME_TENTHS / 10f, settings.volume)
        assert(settings.volume > 0f)
    }

    @Test
    fun `the volume stops at full`() {
        assertEquals(1.0f, SpeechSettings().louder().volume)
    }

    @Test
    fun `choosing a voice keeps rate and volume`() {
        val settings = SpeechSettings().faster().quieter().withVoice("es-es-x-eea-local")

        assertEquals("es-es-x-eea-local", settings.voiceName)
        assertEquals(1.25f, settings.rate)
        assertEquals(0.9f, settings.volume)
    }

    @Test
    fun `clearing the voice returns to the system default`() {
        assertNull(SpeechSettings(voiceName = "x").withVoice(null).voiceName)
    }

    @Test
    fun `a voice is chosen together with its engine`() {
        val settings = SpeechSettings().faster().withVoice("es-us-x-sfb-local", engine = "com.google.android.tts")

        assertEquals("es-us-x-sfb-local", settings.voiceName)
        assertEquals("com.google.android.tts", settings.voiceEngine)
        assertEquals(1.25f, settings.rate)
    }

    @Test
    fun `a voice chosen without an engine keeps the default engine`() {
        val settings = SpeechSettings(voiceEngine = "com.samsung.SMT").withVoice("voice-a")

        assertNull(settings.voiceEngine)
    }

    @Test
    fun `clearing the voice also returns to the default engine`() {
        assertNull(SpeechSettings(voiceName = "x", voiceEngine = "com.samsung.SMT").withVoice(null).voiceEngine)
    }

    @Test
    fun `the stored engine is kept, and an older store without one uses the default engine`() {
        assertEquals(
            "com.samsung.SMT",
            SpeechSettings.fromStored(voiceName = "v", rateHundredths = 100, volumeTenths = 10, voiceEngine = "com.samsung.SMT").voiceEngine,
        )
        assertNull(SpeechSettings.fromStored(voiceName = "v", rateHundredths = 100, volumeTenths = 10).voiceEngine)
    }

    @Test
    fun `out of range values are rejected at construction`() {
        assertFailsWith<IllegalArgumentException> { SpeechSettings(rateHundredths = SpeechSettings.MAX_RATE_HUNDREDTHS + 1) }
        assertFailsWith<IllegalArgumentException> { SpeechSettings(rateHundredths = SpeechSettings.MIN_RATE_HUNDREDTHS - 1) }
        assertFailsWith<IllegalArgumentException> { SpeechSettings(volumeTenths = SpeechSettings.MIN_VOLUME_TENTHS - 1) }
        assertFailsWith<IllegalArgumentException> { SpeechSettings(volumeTenths = 11) }
    }

    @Test
    fun `a rate between steps is rejected at construction`() {
        assertFailsWith<IllegalArgumentException> { SpeechSettings(rateHundredths = 110) }
    }

    @Test
    fun `stored values out of range are clamped rather than rejected`() {
        val settings = SpeechSettings.fromStored(voiceName = null, rateHundredths = 999, volumeTenths = 0)

        assertEquals(5.0f, settings.rate)
        assertEquals(SpeechSettings.MIN_VOLUME_TENTHS / 10f, settings.volume)
    }

    @Test
    fun `a stored rate between steps snaps to the nearest step`() {
        assertEquals(1.25f, SpeechSettings.fromStored(voiceName = null, rateHundredths = 130, volumeTenths = 10).rate)
    }
}
