package com.sensescan.guidance.speech

import com.sensescan.guidance.cue.CLOSE_ENOUGH_PROXIMITY
import com.sensescan.guidance.state.GuidanceState

/**
 * A spoken announcement, identified rather than worded.
 *
 * The wording lives with the platform renderer so it can be localised; the core only
 * decides which event deserves speech.
 */
enum class SpeechEvent {
    CODE_SIGHTED,
    CODE_ALIGNED,
    CODE_DECODED,
    CODE_LOST,

    /** A code has been followed for a long time without being read; it may not be a code at all. */
    CODE_UNREADABLE,

    /**
     * The code has stayed aligned and close enough to read for a while without a read
     * actually happening -- the code is too close to focus on, not merely unheld. See
     * [SpeechAnnouncer]'s KDoc.
     */
    CODE_TOO_CLOSE,
}

/**
 * Decides which guidance state changes are worth speaking.
 *
 * Speech is the slowest channel and the one that competes with TalkBack, so it is
 * reserved for changes the tone and vibration cannot convey on their own. Slipping out of
 * alignment is deliberately silent: the vibration switches from a steady buzz back to
 * pulses, which already says it, and speaking it would chatter at the boundary.
 *
 * Announcements closer together than [cooldownMillis] are dropped rather than deferred,
 * because a stale announcement describes a state the user has already left. A dropped
 * announcement does not restart the cooldown. A decode bypasses the cooldown entirely:
 * it is the one outcome the user must never miss.
 *
 * Losing the code is spoken only once the absence has lasted [lostConfirmMillis]. On the
 * A21s the detector drops a code for 0.4 to 1.1 s even while the phone is held still, and
 * each dropout used to be spoken as "code lost" although the code never left the frame.
 * Tone and vibration still react at once; only the words wait. If the code returns
 * within that window, nothing is said at all: for the user it was never lost, so it is
 * not "found" again either. A confirmed loss is held back by the cooldown rather than
 * dropped, since being told the code is gone matters more than being told promptly.
 *
 * A code followed for [unreadableAfterMillis] without being read is announced once as
 * unreadable. ML Kit reports potential barcodes before it can read them, which is what
 * makes guidance possible, but printed text and decoration on packaging also look like
 * potential barcodes: the tester was guided for 36 s towards the face of a
 * box that carried no code at all. Guidance is never suppressed, since ignoring a real
 * code would be worse than a false one; the hint only gives the user a way out. Real
 * codes that day were read within 1.6 to 8.5 s of first being seen. A brief dropout does
 * not restart the timer; a confirmed loss, a read and [reset] do. The default was 20 s,
 * to leave room above a real QR code that took 13.4 s to read on the same device; testing found 20 s (and 15 s) far too long on a codeless toothpaste box, so
 * it is 10 s. The hint never stops reading, so on a slow real code it only adds one
 * sentence, and its wording covers both cases (try another part of the product, or step back).
 *
 * A code held [GuidanceState.ALIGNED] and at or above [closeEnoughProximity] for
 * [tooCloseAfterMillis] without a read is announced as too close, repeating on the
 * ordinary [cooldownMillis] for as long as the condition holds rather than once like
 * [unreadableAfterMillis]. On 2026-09-24 five codes on a notebook screen were seen whole
 * and well lit for over two minutes, 150-350 px wide in a 640x480 frame -- too close to
 * focus on, with moiré likely -- and only "hold still" was ever said, exactly the wrong
 * instruction. The timer starts over whenever alignment is lost, even briefly, and is
 * cancelled by a read, since neither means the user is still stuck too close.
 */
class SpeechAnnouncer(
    private val cooldownMillis: Long = 1_500L,
    private val lostConfirmMillis: Long = 1_500L,
    private val unreadableAfterMillis: Long = DEFAULT_UNREADABLE_AFTER_MILLIS,
    private val tooCloseAfterMillis: Long = 3_000L,
    private val closeEnoughProximity: Float = CLOSE_ENOUGH_PROXIMITY,
) {

    init {
        require(cooldownMillis >= 0L) { "cooldownMillis must not be negative, was $cooldownMillis" }
        require(lostConfirmMillis >= 0L) { "lostConfirmMillis must not be negative, was $lostConfirmMillis" }
        require(unreadableAfterMillis > 0L) { "unreadableAfterMillis must be positive, was $unreadableAfterMillis" }
        require(tooCloseAfterMillis > 0L) { "tooCloseAfterMillis must be positive, was $tooCloseAfterMillis" }
        require(closeEnoughProximity > 0f && closeEnoughProximity <= 1f) {
            "closeEnoughProximity must be within (0, 1], was $closeEnoughProximity"
        }
    }

    private var previous: GuidanceState = GuidanceState.SEARCHING
    private var lastSpokenMillis: Long? = null

    /** When the code went missing, while that loss is not yet confirmed. */
    private var missingSinceMillis: Long? = null

    /** When the code currently being followed was first seen, or null when none is. */
    private var followingSinceMillis: Long? = null
    private var unreadableAnnounced = false

    /** When the current sighting last became [GuidanceState.ALIGNED], or null while it is not. */
    private var alignedSinceMillis: Long? = null

    /** Forgets the previous state, the cooldown and any timers, for a new session. */
    fun reset() {
        previous = GuidanceState.SEARCHING
        lastSpokenMillis = null
        missingSinceMillis = null
        alignedSinceMillis = null
        stopFollowing()
    }

    /**
     * Returns the event to speak for [state], or null when this frame should stay silent.
     *
     * @param proximity this frame's [com.sensescan.guidance.cue.GuidanceCue.proximity],
     *   used only to decide [SpeechEvent.CODE_TOO_CLOSE]; ignored otherwise, so callers
     *   that never reach that event (or tests of the rest of this class) may leave it at
     *   its default.
     */
    fun onState(state: GuidanceState, proximity: Float = 0f, nowMillis: Long): SpeechEvent? {
        val from = previous
        previous = state

        // Tracked from raw state, not from a discrete transition, so it starts over the
        // instant alignment is lost -- even a brief SIGHTED before re-aligning counts as
        // a fresh attempt -- and is gone for SEARCHING and DECODED too.
        if (state == GuidanceState.ALIGNED) {
            if (alignedSinceMillis == null) alignedSinceMillis = nowMillis
        } else {
            alignedSinceMillis = null
        }

        if (state == GuidanceState.SEARCHING) return onSearching(from, nowMillis)
        if (state == GuidanceState.DECODED) {
            stopFollowing()
        } else if (followingSinceMillis == null) {
            followingSinceMillis = nowMillis
        }

        if (missingSinceMillis != null) {
            missingSinceMillis = null
            // Back within the confirmation window: the user never heard it was lost, so
            // hearing it was found again would only be noise.
            if (state == GuidanceState.SIGHTED) return unreadableHint(nowMillis)
        }

        val event = eventFor(from, state)
        if (event != null) {
            if (event != SpeechEvent.CODE_DECODED && isCoolingDown(nowMillis)) return null
            return spoken(event, nowMillis)
        }
        return tooCloseHint(proximity, nowMillis) ?: unreadableHint(nowMillis)
    }

    /**
     * Aligned, close enough and held for [tooCloseAfterMillis] without a read: the code
     * is not unheld, it is too close to focus on. Repeats on [cooldownMillis] for as long
     * as the condition holds, unlike [unreadableHint], which speaks only once.
     */
    private fun tooCloseHint(proximity: Float, nowMillis: Long): SpeechEvent? {
        val since = alignedSinceMillis ?: return null
        if (proximity < closeEnoughProximity) return null
        if (nowMillis - since < tooCloseAfterMillis) return null
        if (isCoolingDown(nowMillis)) return null

        return spoken(SpeechEvent.CODE_TOO_CLOSE, nowMillis)
    }

    private fun unreadableHint(nowMillis: Long): SpeechEvent? {
        val since = followingSinceMillis ?: return null
        if (unreadableAnnounced || nowMillis - since < unreadableAfterMillis) return null
        if (isCoolingDown(nowMillis)) return null

        unreadableAnnounced = true
        return spoken(SpeechEvent.CODE_UNREADABLE, nowMillis)
    }

    private fun stopFollowing() {
        followingSinceMillis = null
        unreadableAnnounced = false
    }

    private fun onSearching(from: GuidanceState, nowMillis: Long): SpeechEvent? {
        if (from == GuidanceState.SIGHTED || from == GuidanceState.ALIGNED) {
            missingSinceMillis = nowMillis
            return null
        }
        val since = missingSinceMillis ?: return null
        if (nowMillis - since < lostConfirmMillis || isCoolingDown(nowMillis)) return null

        missingSinceMillis = null
        stopFollowing()
        return spoken(SpeechEvent.CODE_LOST, nowMillis)
    }

    private fun spoken(event: SpeechEvent, nowMillis: Long): SpeechEvent {
        lastSpokenMillis = nowMillis
        return event
    }

    private fun isCoolingDown(nowMillis: Long): Boolean {
        val last = lastSpokenMillis ?: return false
        return nowMillis - last < cooldownMillis
    }

    private fun eventFor(from: GuidanceState, to: GuidanceState): SpeechEvent? = when {
        from == to -> null
        to == GuidanceState.DECODED -> SpeechEvent.CODE_DECODED
        to == GuidanceState.ALIGNED -> SpeechEvent.CODE_ALIGNED
        to == GuidanceState.SIGHTED && from == GuidanceState.SEARCHING -> SpeechEvent.CODE_SIGHTED
        else -> null
    }

    companion object {
        const val DEFAULT_UNREADABLE_AFTER_MILLIS = 10_000L
    }
}
