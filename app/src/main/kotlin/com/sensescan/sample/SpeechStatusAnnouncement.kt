package com.sensescan.sample

import com.sensescan.feedback.speech.SpeechStatus

/**
 * Whether a speech [status] report should be spoken aloud (`View.announceForAccessibility`),
 * on top of always being shown as [MainActivity]'s on-screen `speechStatusText`.
 *
 * The original complaint: opening the app said "Voice ready in your language" out
 * loud, which is unexpected the instant the screen appears. [isQuietStart] is true for a
 * fresh launch or a plain configuration change (rotation) with no language change -- see
 * [isQuietSpeechStart] -- and suppresses [SpeechStatus.INITIALIZING] and a supported
 * [SpeechStatus.READY], since neither is news the tester asked for at that moment.
 *
 * Problems are never suppressed, quiet start or not: [SpeechStatus.UNAVAILABLE] (the engine
 * failed) and a [SpeechStatus.READY] whose [languageSupported] is false (the tester is about
 * to get speech in the wrong language) are always announced, because staying silent about
 * either would hide a real problem from someone who cannot see the on-screen text either.
 *
 * When [isQuietStart] is false -- coming back from the settings screen, where a language
 * change recreated this activity ([com.sensescan.ui.SenseScanLanguage.isStale]) -- every
 * status is announced, including a supported READY, since that confirmation is the whole
 * point of returning from that screen.
 */
internal fun shouldAnnounceSpeechStatus(
    status: SpeechStatus,
    languageSupported: Boolean,
    isQuietStart: Boolean,
): Boolean = when (status) {
    SpeechStatus.UNAVAILABLE -> true
    SpeechStatus.READY -> !languageSupported || !isQuietStart
    SpeechStatus.INITIALIZING -> !isQuietStart
}

/**
 * Whether this [MainActivity] instance's speech-status announcements should start quiet:
 * true for a fresh launch ([hasSavedState] false) and for a plain configuration change such
 * as rotation that did not change SenseScan's chosen language ([savedLocaleTag] equal to
 * [currentLocaleTag]); false when the saved locale differs from the current one, which is
 * how a recreation triggered by a language change ([com.sensescan.ui.SenseScanLanguage.isStale])
 * is told apart from an ordinary rotation -- both go through the same
 * `onSaveInstanceState`/`onCreate(savedInstanceState)` path.
 *
 * A saved state with no recorded locale tag ([savedLocaleTag] null while [hasSavedState] is
 * true) is treated as not quiet, favouring an extra announcement over silently swallowing a
 * status the tester might actually need to hear.
 */
internal fun isQuietSpeechStart(
    hasSavedState: Boolean,
    savedLocaleTag: String?,
    currentLocaleTag: String,
): Boolean {
    if (!hasSavedState) return true
    return savedLocaleTag == currentLocaleTag
}
