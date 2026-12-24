package com.sensescan.sample

import com.sensescan.feedback.speech.SpeechStatus
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pure-logic tests for the quiet-speech-status-start fix: opening the app (or rotating it)
 * must not speak "ready in your language" out loud, but coming back from the settings
 * screen after a language change must, and a real problem (engine unavailable, or ready in
 * an unsupported language) must always be spoken. No Robolectric needed -- both functions
 * under test are plain JVM logic.
 */
class SpeechStatusAnnouncementTest {

    // --- shouldAnnounceSpeechStatus ---

    @Test
    fun `INITIALIZING is not announced on a quiet start`() {
        assertFalse(
            shouldAnnounceSpeechStatus(SpeechStatus.INITIALIZING, languageSupported = false, isQuietStart = true),
        )
    }

    @Test
    fun `INITIALIZING is announced when not a quiet start`() {
        assertTrue(
            shouldAnnounceSpeechStatus(SpeechStatus.INITIALIZING, languageSupported = false, isQuietStart = false),
        )
    }

    @Test
    fun `READY with the language supported is not announced on a quiet start`() {
        assertFalse(
            shouldAnnounceSpeechStatus(SpeechStatus.READY, languageSupported = true, isQuietStart = true),
        )
    }

    @Test
    fun `READY with the language supported is announced when not a quiet start -- eg back from settings`() {
        assertTrue(
            shouldAnnounceSpeechStatus(SpeechStatus.READY, languageSupported = true, isQuietStart = false),
        )
    }

    @Test
    fun `READY with the language unsupported is announced even on a quiet start -- it is a problem`() {
        assertTrue(
            shouldAnnounceSpeechStatus(SpeechStatus.READY, languageSupported = false, isQuietStart = true),
        )
    }

    @Test
    fun `READY with the language unsupported is announced when not a quiet start`() {
        assertTrue(
            shouldAnnounceSpeechStatus(SpeechStatus.READY, languageSupported = false, isQuietStart = false),
        )
    }

    @Test
    fun `UNAVAILABLE is always announced, quiet start or not -- it is a problem`() {
        assertTrue(
            shouldAnnounceSpeechStatus(SpeechStatus.UNAVAILABLE, languageSupported = false, isQuietStart = true),
        )
        assertTrue(
            shouldAnnounceSpeechStatus(SpeechStatus.UNAVAILABLE, languageSupported = false, isQuietStart = false),
        )
    }

    // --- isQuietSpeechStart ---

    @Test
    fun `a fresh launch with no saved state is quiet regardless of locale`() {
        assertTrue(isQuietSpeechStart(hasSavedState = false, savedLocaleTag = null, currentLocaleTag = "en-US"))
        assertTrue(isQuietSpeechStart(hasSavedState = false, savedLocaleTag = "es-ES", currentLocaleTag = "en-US"))
    }

    @Test
    fun `a plain configuration change with the same saved locale is quiet -- eg rotation`() {
        assertTrue(isQuietSpeechStart(hasSavedState = true, savedLocaleTag = "en-US", currentLocaleTag = "en-US"))
    }

    @Test
    fun `a recreation with a different saved locale is not quiet -- back from settings`() {
        assertFalse(isQuietSpeechStart(hasSavedState = true, savedLocaleTag = "en-US", currentLocaleTag = "es-ES"))
    }

    @Test
    fun `a saved state with no recorded locale tag is treated as not quiet`() {
        assertFalse(isQuietSpeechStart(hasSavedState = true, savedLocaleTag = null, currentLocaleTag = "en-US"))
    }
}
