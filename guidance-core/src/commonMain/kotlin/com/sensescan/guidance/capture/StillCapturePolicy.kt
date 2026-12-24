package com.sensescan.guidance.capture

/**
 * Decides when the camera takes a high-resolution still of a code it sees but cannot read.
 *
 * The analysis frame (1440x1080 on both platforms) cannot resolve a dense PDF417 such as an
 * Ontario health card, while a still of the same scene can. So once a code has been seen and
 * not read for [afterMillis], [onFrame] returns true, and after that at most once every
 * [everyMillis] while it stays so; the platform takes the still and reads it like a shared image.
 *
 * The sighting may flicker: frames with no code in between are ignored, and only a gap of more
 * than [gapMillis] between two frames that see the code starts the clock over. The time of the
 * last still survives such a gap, so losing and finding the code again does not shorten the wait.
 * Like [com.sensescan.guidance.speech.NoCodeHint] it takes the clock as an argument.
 *
 * @param afterMillis how long a code must be seen and not read before the first still.
 * @param everyMillis the least time between two stills.
 * @param gapMillis the longest gap between two sightings that keeps the clock.
 */
class StillCapturePolicy(
    private val afterMillis: Long = DEFAULT_AFTER_MILLIS,
    private val everyMillis: Long = DEFAULT_EVERY_MILLIS,
    private val gapMillis: Long = DEFAULT_GAP_MILLIS,
) {

    init {
        require(afterMillis > 0L) { "afterMillis must be positive, was $afterMillis" }
        require(everyMillis > 0L) { "everyMillis must be positive, was $everyMillis" }
        require(gapMillis > 0L) { "gapMillis must be positive, was $gapMillis" }
    }

    private var seenSinceMillis: Long? = null
    private var lastSeenMillis: Long? = null
    private var lastStillMillis: Long? = null

    /** Forgets the clock and the last still: call when a scan starts or restarts. */
    fun reset() {
        seenSinceMillis = null
        lastSeenMillis = null
        lastStillMillis = null
    }

    /** True when a still is due; [seenUnread] is whether this frame sees a code it cannot read. */
    fun onFrame(seenUnread: Boolean, nowMillis: Long): Boolean {
        if (!seenUnread) return false
        val lastSeen = lastSeenMillis
        if (lastSeen == null || nowMillis - lastSeen > gapMillis) seenSinceMillis = nowMillis
        lastSeenMillis = nowMillis
        val since = seenSinceMillis ?: nowMillis
        if (nowMillis - since < afterMillis) return false
        val lastStill = lastStillMillis
        if (lastStill != null && nowMillis - lastStill < everyMillis) return false
        lastStillMillis = nowMillis
        return true
    }

    companion object {
        const val DEFAULT_AFTER_MILLIS = 1_000L
        const val DEFAULT_EVERY_MILLIS = 2_000L
        const val DEFAULT_GAP_MILLIS = 500L
    }
}
