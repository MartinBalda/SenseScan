package com.sensescan.guidance.read

/**
 * The per-frame decision of a camera scanner (`CodeScanner` on Android), free of any
 * detector or camera API so it can be tested with fake codes and a fake clock.
 *
 * It owns the two state machines that decide when a read ends the scan: the
 * [CodeGatherer] (several codes in view at once) and the [ReadConfirmer] (one code must
 * repeat). Per frame the caller passes the codes actually read ([onFrame]); a live ZXing
 * read is judged by [acceptLiveZxing].
 *
 * **Threading: confined, not locked.** Neither state machine is thread-safe, and a live
 * ZXing decode finishes on a background thread. Instead of guarding the shared state, the
 * owner hands every ZXing result back to the thread that runs [onFrame] (on Android, its
 * main executor) and only then calls [acceptLiveZxing]. All calls on one instance must
 * therefore come from that single thread. A lock would not remove the real hazard
 * (deciding on a stale view of the window) but only hide it, whereas confinement makes
 * "is a window open?" always a fact about the same instant as the frames.
 *
 * [B] is whatever represents a read code (an ML Kit barcode on Android); [codeOf]
 * gives its identity (format and value).
 */
class FrameDecider<B : Any>(
    private val codeOf: (B) -> GatheredCode,
    private val gatherer: CodeGatherer = CodeGatherer(),
    private val confirmer: ReadConfirmer = ReadConfirmer(),
) {

    /** What a frame decides. */
    sealed interface Decision<out B> {
        /** Nothing ends the scan on this frame. */
        data object None : Decision<Nothing>

        /**
         * One code is read: deliver it through the normal single-code callback.
         * [fromGathering] is true when a gathering window closed with exactly this code
         * (the caller then takes its box from this frame, not from the target the guidance follows).
         */
        data class Single<B>(val barcode: B, val fromGathering: Boolean) : Decision<B>

        /** A window closed with two or more confirmed codes, in the order first seen. */
        data class Several<B>(val barcodes: List<B>) : Decision<B>
    }

    /** The latest sighting of each code seen while the window is open, so a verdict can deliver codes the closing frame no longer shows. */
    private val gathered = LinkedHashMap<GatheredCode, B>()

    /**
     * Applies one frame. [readable] holds every code the detector actually read in it;
     * [target] is the code the guidance follows, or null when it was not read.
     */
    fun onFrame(readable: List<B>, target: B?, nowMillis: Long): Decision<B> {
        val distinct = readable.distinctBy(codeOf)
        val outcome = gatherer.onFrame(distinct.map(codeOf), nowMillis)
        if (outcome !is CodeGatherer.Outcome.Idle) distinct.forEach { gathered[codeOf(it)] = it }
        if (outcome is CodeGatherer.Outcome.Gathering) confirmer.reset()
        val one = (outcome as? CodeGatherer.Outcome.One)?.let { gathered[it.code] }
        val several = (outcome as? CodeGatherer.Outcome.Several)?.codes?.mapNotNull { gathered[it] }
        if (outcome !is CodeGatherer.Outcome.Gathering) gathered.clear()

        if (one != null) return Decision.Single(one, fromGathering = true)
        if (several != null && several.size >= 2) return Decision.Several(several)
        if (outcome is CodeGatherer.Outcome.Idle && target != null) {
            val code = codeOf(target)
            if (confirmer.onRead(code.format, code.value, nowMillis)) return Decision.Single(target, fromGathering = false)
        }
        return Decision.None
    }

    /**
     * Whether a live ZXing read ends the scan: never while a window is open (one read must
     * not end the scan before the other codes were given time), otherwise only once it repeats.
     */
    fun acceptLiveZxing(format: Int, rawValue: String, nowMillis: Long): Boolean {
        if (gatherer.isGathering) return false
        return confirmer.onRead(format, rawValue, nowMillis)
    }

    /** Forgets any window and pending read, for a new scanning session. */
    fun reset() {
        confirmer.reset()
        gatherer.reset()
        gathered.clear()
    }
}
