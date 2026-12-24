package com.sensescan.scanner

/**
 * Decides when a live ZXing retry may run against the camera's current target, and when
 * it must back off -- the scheduling half of The low-end-phone fallback (see
 * [decodeWithZxingLuminance] and [computeLiveZxingCrop] for the decode and crop halves,
 * and [CodeScanner] for how they are wired together).
 *
 * No Android types here, and every timestamp is a `nowMillis` the caller supplies
 * (`SystemClock.elapsedRealtime()` in [CodeScanner]) rather than read internally, so this
 * stays testable with fake time and no device or Robolectric -- exactly like
 * `com.sensescan.guidance.read.ReadConfirmer`.
 *
 * **Threading**: this class does no locking of its own and is not safe to call
 * concurrently. [CodeScanner] confines every call to it to the single thread that already
 * owns `ReadConfirmer` and `TargetSelector` -- the thread ML Kit's `Task` listeners run on
 * (see [CodeScanner]'s class doc); the ZXing decode itself runs on a separate background
 * executor and only ever reports its outcome back through [onAttemptFinished] once
 * control has returned to that same thread.
 *
 * The rules, in order:
 * 1. [onFrame] returns non-null only once the *same* target has been continuously "seen
 *    but unreadable" for at least [startDelayMillis]. A frame with no target, or one ML
 *    Kit actually read, ends that streak (a "sighting") and its attempt budget with it.
 *    Every sighting is stamped with its own [SightingGeneration], starting the moment it
 *    begins (even a frame that starts a new sighting but is blocked by [busy] still bumps
 *    the generation -- see [onFrame]'s KDoc).
 * 2. At most one decode is ever in flight ([busy]); a frame arriving while busy is simply
 *    not attempted, never queued -- a queue would let ZXing fall behind the camera and
 *    decode stale crops. Releasing [busy] happens unconditionally in [onAttemptFinished],
 *    regardless of which sighting's generation the finished attempt carries: rule 2 (at
 *    most one in flight) must hold across sighting boundaries too, so whichever attempt
 *    finishes next is always the one the single shared background executor was running.
 * 3. After an attempt finishes, taking [onAttemptFinished]'s `durationMillis`, the next
 *    one waits until `endMillis + backoffMultiplier * durationMillis` (floored by
 *    [minGapMillis]). [backoffMultiplier] of 4 caps ZXing's own share of wall time at
 *    roughly 20% (`d / (d + 4d)`), so it never meaningfully competes with the camera or
 *    the guidance loop for CPU. This update is also unconditional, regardless of the
 *    finished attempt's generation: **decision** -- the backoff paces the shared
 *    background executor itself (only one attempt is ever in flight, see rule 2), not a
 *    specific sighting, so a stale attempt's measured decode time is still real, current
 *    information about how long a decode takes on this device and is worth keeping.
 * 4. An attempt slower than [durationCeilingMillis] disables the rest of the current
 *    sighting outright: on a phone too slow for this to be worth trying, one over-budget
 *    decode is proof enough, and stopping there is exactly what leaves "today's
 *    behaviour" on a phone the fallback is not fast enough for. Unlike rules 2 and 3,
 *    this one *is* scoped to the finished attempt's own [SightingGeneration]: an attempt
 *    reserved by a sighting that has since ended (a frame with no target, or a
 *    read confirmed by ML Kit, arrived first) must not disable whichever new sighting
 *    happens to be current when it finally reports back -- that was The slice 6 review
 *    follow-up (S), fixed here by threading the generation through instead of trusting
 *    "current" to still mean the same sighting. [maxAttemptsPerSighting] covers the other
 *    failure mode -- every attempt stays fast but genuinely never reads the code (a
 *    decorative mark, say) -- so a sighting still gives up eventually rather than
 *    retrying forever; that counter already lives entirely within [onFrame] and needs no
 *    generation scoping of its own; see [onFrame]'s KDoc.
 */
class LiveZxingScheduler(
    private val startDelayMillis: Long = START_DELAY_MILLIS,
    private val backoffMultiplier: Long = BACKOFF_MULTIPLIER,
    private val minGapMillis: Long = MIN_GAP_MILLIS,
    private val durationCeilingMillis: Long = DURATION_CEILING_MILLIS,
    private val maxAttemptsPerSighting: Int = MAX_ATTEMPTS_PER_SIGHTING,
) {

    init {
        require(startDelayMillis >= 0L) { "startDelayMillis must not be negative, was $startDelayMillis" }
        require(backoffMultiplier >= 0L) { "backoffMultiplier must not be negative, was $backoffMultiplier" }
        require(minGapMillis >= 0L) { "minGapMillis must not be negative, was $minGapMillis" }
        require(durationCeilingMillis > 0L) { "durationCeilingMillis must be positive, was $durationCeilingMillis" }
        require(maxAttemptsPerSighting >= 1) { "maxAttemptsPerSighting must be at least 1, was $maxAttemptsPerSighting" }
    }

    /**
     * Identifies one "sighting" span (rule 1). [onFrame] mints a fresh one each time a
     * new sighting begins and returns it whenever it reserves an attempt for that
     * sighting; the caller passes the same instance back to [onAttemptFinished] so a
     * finished attempt can be matched to the sighting it actually belonged to, not
     * whichever one happens to be current when it reports back.
     */
    @JvmInline
    value class SightingGeneration internal constructor(internal val value: Long)

    private var sightingStartMillis: Long? = null
    private var sightingDisabled = false
    private var attemptsThisSighting = 0
    private var busy = false
    private var nextEarliestAttemptMillis = 0L

    /**
     * Bumped every time a new sighting begins (see [onFrame]) -- including one that
     * begins while [busy] blocks its own reservation, since the sighting itself still
     * starts at that frame regardless of whether an attempt could be reserved for it.
     * [onAttemptFinished] compares an attempt's captured generation against this field to
     * tell a stale attempt (its sighting has since ended) from a current one.
     */
    private var sightingGeneration = 0L

    /**
     * Reports one analysed frame's ML Kit outcome for the currently selected target.
     * Returns the reserved [SightingGeneration] exactly when the caller should crop this
     * frame's target and hand it to ZXing -- and when it does, this call has already
     * reserved that attempt ([busy] becomes true, [attemptsThisSighting] is incremented),
     * so a caller must follow a non-null result with [onAttemptFinished], passing back the
     * exact [SightingGeneration] this call returned, once the decode completes.
     *
     * @param seenButUnreadable true when this frame has a selected target ML Kit could not
     *   read (see [isDecoded]); false for no target, or for one it did read (regardless of
     *   [com.sensescan.guidance.read.ReadConfirmer] confirmation).
     */
    fun onFrame(seenButUnreadable: Boolean, nowMillis: Long): SightingGeneration? {
        if (!seenButUnreadable) {
            // The sighting ended, one way or another: forget its clock, its disabled
            // state and its attempt count. busy is deliberately left alone -- an
            // in-flight decode on the background executor is independent of which
            // sighting is current, and rule 2 (at most one in flight) must hold across
            // sighting boundaries too.
            sightingStartMillis = null
            sightingDisabled = false
            attemptsThisSighting = 0
            return null
        }

        val startedAt = sightingStartMillis ?: nowMillis.also {
            sightingStartMillis = it
            sightingGeneration += 1
        }
        if (nowMillis - startedAt < startDelayMillis) return null
        if (sightingDisabled) return null
        if (busy) return null
        if (attemptsThisSighting >= maxAttemptsPerSighting) return null
        if (nowMillis < nextEarliestAttemptMillis) return null

        busy = true
        attemptsThisSighting += 1
        return SightingGeneration(sightingGeneration)
    }

    /**
     * Records one attempt's outcome, started by a non-null [onFrame] result; [generation]
     * must be the exact [SightingGeneration] that call returned. Returns true exactly
     * when this outcome just disabled the rest of the *current* sighting (rule 4), so the
     * caller can log why it is giving up -- false both when it did not exceed the ceiling
     * and when it did but [generation] no longer matches the current sighting (a stale
     * attempt reporting back after its own sighting already ended).
     */
    fun onAttemptFinished(generation: SightingGeneration, durationMillis: Long, endMillis: Long): Boolean {
        busy = false
        if (durationMillis > durationCeilingMillis) {
            val stillCurrent = generation.value == sightingGeneration
            if (stillCurrent) sightingDisabled = true
            return stillCurrent
        }
        nextEarliestAttemptMillis = endMillis + maxOf(minGapMillis, backoffMultiplier * durationMillis)
        return false
    }

    private companion object {
        const val START_DELAY_MILLIS = 1_000L
        const val BACKOFF_MULTIPLIER = 4L
        const val MIN_GAP_MILLIS = 150L
        const val DURATION_CEILING_MILLIS = 600L
        const val MAX_ATTEMPTS_PER_SIGHTING = 8
    }
}
