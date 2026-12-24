package com.sensescan.guidance.read

/**
 * Accepts a decoded value only once the same read has repeated.
 *
 * A detector can decode something that is not a code at all. On 2026-09-23 decorative
 * drawings on packaging were read as Code 39, and once as UPC-A, with different content
 * on each attempt; Code 39 carries no mandatory check digit, so nothing inside the
 * symbology catches it. For a user who hears the result and cannot see it, a confident
 * wrong value is worse than no value. A false read rarely repeats identically, while a
 * real one repeats on the very next frames, so requiring [requiredMatches] identical
 * reads costs a real code about a tenth of a second.
 *
 * Reads match when both [format] and value are equal and each follows the previous one
 * within [windowMillis]. A different read in between starts the count again. Frames with
 * no read are simply not reported here, so detector dropouts do not reset the count.
 *
 * [format] is an opaque identifier chosen by the caller, keeping this class free of any
 * particular detector's types.
 */
class ReadConfirmer(
    private val requiredMatches: Int = 2,
    private val windowMillis: Long = 1_000L,
) {

    init {
        require(requiredMatches >= 1) { "requiredMatches must be at least 1, was $requiredMatches" }
        require(windowMillis > 0L) { "windowMillis must be positive, was $windowMillis" }
    }

    private var pendingFormat: Int? = null
    private var pendingValue: String? = null
    private var lastMatchMillis: Long = 0L
    private var matches = 0

    /** Forgets the pending read, for a new scanning session. */
    fun reset() {
        pendingFormat = null
        pendingValue = null
        matches = 0
    }

    /** Records one decoded read and returns true once it is confirmed. */
    fun onRead(format: Int, value: String, nowMillis: Long): Boolean {
        val continues = format == pendingFormat &&
            value == pendingValue &&
            nowMillis - lastMatchMillis <= windowMillis

        matches = if (continues) matches + 1 else 1
        pendingFormat = format
        pendingValue = value
        lastMatchMillis = nowMillis
        return matches >= requiredMatches
    }
}
