package com.sensescan.guidance.read

/** One readable code: [format] is an opaque identifier chosen by the caller, like [ReadConfirmer]'s. */
data class GatheredCode(val format: Int, val value: String)

/**
 * Gathers every code the camera can read when more than one is in view at once.
 *
 * Feed it, for every analysed frame, the distinct codes that frame could actually read
 * (see [onFrame]). While frames show at most one code it stays [Outcome.Idle] and the single-code
 * path (the target lock and [ReadConfirmer]) decides as it always has. The first frame
 * that shows two or more different codes opens a window of [windowMillis] (about one
 * second); until it closes, [Outcome.Gathering] tells the caller to hold back the
 * single-code decision, so the first code to repeat cannot end the scan before the others
 * were given time to be read.
 *
 * **How a code counts as read.** A false read rarely repeats (see [ReadConfirmer]), so a code
 * counts only when the same format and value appear in at least [requiredFrames] frames of
 * the window, the same number of reads [ReadConfirmer] asks of one code. Unlike
 * [ReadConfirmer] the frames need not be consecutive: with several codes in view the detector
 * routinely drops one of them for a frame, and the window is short enough that repeating
 * anywhere in it is evidence enough. Codes are reported in the order they were first seen.
 *
 * When the window closes (the first frame at or after [windowMillis] from its start, which
 * still counts) the verdict is [Outcome.Several] for two or more confirmed codes,
 * [Outcome.One] for exactly one (the caller reads it as a normal single code, no list),
 * or [Outcome.Nothing] when none repeated. The gatherer is then idle again. Pure and
 * clock-injected like [ReadConfirmer]; not thread-safe.
 */
class CodeGatherer(
    private val requiredFrames: Int = 2,
    private val windowMillis: Long = DEFAULT_WINDOW_MILLIS,
) {

    init {
        require(requiredFrames >= 1) { "requiredFrames must be at least 1, was $requiredFrames" }
        require(windowMillis > 0L) { "windowMillis must be positive, was $windowMillis" }
    }

    /** What a frame means for the scan. */
    sealed interface Outcome {
        /** Not gathering: the single-code path applies. */
        data object Idle : Outcome

        /** A window is open: hold back the single-code decision. */
        data object Gathering : Outcome

        /** The window closed with exactly one confirmed code: read it as a single result. */
        data class One(val code: GatheredCode) : Outcome

        /** The window closed with two or more confirmed codes, in the order first seen. */
        data class Several(val codes: List<GatheredCode>) : Outcome

        /** The window closed and no code repeated enough to count. */
        data object Nothing : Outcome
    }

    private var windowStartMillis: Long? = null
    private val framesSeen = LinkedHashMap<GatheredCode, Int>()

    /** True while a window is open. */
    val isGathering: Boolean get() = windowStartMillis != null

    /** Forgets any window in progress, for a new scanning session. */
    fun reset() {
        windowStartMillis = null
        framesSeen.clear()
    }

    /**
     * Applies one frame. [readable] holds the codes the detector actually read in it (not
     * merely saw); duplicates within the frame count once. [nowMillis] is any monotonic clock.
     */
    fun onFrame(readable: List<GatheredCode>, nowMillis: Long): Outcome {
        val distinct = readable.distinct()
        val start = windowStartMillis
        if (start == null) {
            if (distinct.size < 2) return Outcome.Idle
            windowStartMillis = nowMillis
        }
        distinct.forEach { code -> framesSeen[code] = (framesSeen[code] ?: 0) + 1 }
        if (nowMillis - (windowStartMillis ?: nowMillis) < windowMillis) return Outcome.Gathering

        val confirmed = framesSeen.filterValues { it >= requiredFrames }.keys.toList()
        reset()
        return when (confirmed.size) {
            0 -> Outcome.Nothing
            1 -> Outcome.One(confirmed.single())
            else -> Outcome.Several(confirmed)
        }
    }

    companion object {
        /** How long the camera gathers codes once it sees two or more at once: about one second. */
        const val DEFAULT_WINDOW_MILLIS = 1_000L
    }
}
