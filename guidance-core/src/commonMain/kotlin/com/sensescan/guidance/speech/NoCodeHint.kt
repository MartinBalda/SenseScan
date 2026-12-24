package com.sensescan.guidance.speech

import com.sensescan.guidance.state.GuidanceState

/**
 * Decides when to tell the person, once, that the search has found nothing yet.
 *
 * The rule, kept deliberately simple: the clock runs only while the state is
 * [GuidanceState.SEARCHING], that is, while no code is detected, and it starts at the first
 * searching frame after the scan began or after the last detection. Any other state
 * ([GuidanceState.SIGHTED], [GuidanceState.ALIGNED] or [GuidanceState.DECODED]) stops the
 * clock and clears it, so a code seen before [afterMillis] means the count starts over from
 * the moment the search loses it again; a person who loses the code later can therefore
 * still get the hint. When [afterMillis] of uninterrupted searching have passed,
 * [onState] returns true once. It stays quiet for the rest of the scan until [reset].
 *
 * This is separate from [SpeechAnnouncer]: that class speaks about a code that is being
 * followed ([SpeechEvent.CODE_UNREADABLE]), this one is about the opposite case, nothing in
 * view at all. Like [SpeechAnnouncer] it takes the clock as an argument, so it is plain
 * Kotlin and testable without Robolectric. The wording lives with the screen, which also
 * decides how it is delivered (TalkBack when it is on, the app voice otherwise).
 *
 * @param afterMillis how long the search must go on with no detection, about 10 seconds (15 until 2026-10-16).
 */
class NoCodeHint(private val afterMillis: Long = DEFAULT_AFTER_MILLIS) {

    init {
        require(afterMillis > 0L) { "afterMillis must be positive, was $afterMillis" }
    }

    /** When the current uninterrupted search began, or null while no search is being timed. */
    private var searchingSinceMillis: Long? = null
    private var announced = false

    /** Forgets the clock and allows the hint again: call when a scan starts or restarts. */
    fun reset() {
        searchingSinceMillis = null
        announced = false
    }

    /** True exactly once per scan, when [state] has been [GuidanceState.SEARCHING] for [afterMillis]. */
    fun onState(state: GuidanceState, nowMillis: Long): Boolean {
        if (state != GuidanceState.SEARCHING) {
            searchingSinceMillis = null
            return false
        }
        val since = searchingSinceMillis ?: nowMillis.also { searchingSinceMillis = it }
        if (announced || nowMillis - since < afterMillis) return false
        announced = true
        return true
    }

    companion object {
        const val DEFAULT_AFTER_MILLIS = 10_000L
    }
}
