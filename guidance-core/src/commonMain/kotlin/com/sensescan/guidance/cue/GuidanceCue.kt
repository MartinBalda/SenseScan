package com.sensescan.guidance.cue

import com.sensescan.guidance.geometry.NormalizedRect

/**
 * The three continuous values the feedback layer renders.
 *
 * Each maps to a different perceptual channel so that all three can be followed at
 * once: [pan] to stereo position, [pitch] to tone height, [proximity] to haptic rate.
 * Speech is serial and far too slow to carry this in real time, which is why it is
 * reserved for state changes.
 *
 * @param pan horizontal position, `-1f` at the far left through `1f` at the far right.
 * @param pitch vertical position, `0f` at the bottom of the frame through `1f` at the top.
 * @param proximity how close the code is to being readable, `0f` to `1f`.
 */
data class GuidanceCue(
    val pan: Float,
    val pitch: Float,
    val proximity: Float,
)

/**
 * Proximity at or above which a code counts as close enough to read.
 *
 * Shared by [com.sensescan.guidance.speech.VoiceGuide], which stops asking the user to
 * come closer at this point, and [com.sensescan.guidance.speech.SpeechAnnouncer], which
 * uses the same point the other way round: aligned and at or above this proximity for a
 * while without a read is "too close", not "hold still".
 */
const val CLOSE_ENOUGH_PROXIMITY: Float = 0.8f

/**
 * Derives a cue from a detection in the upright frame.
 *
 * Values are clamped because a partially visible code legitimately reports a centre
 * outside the frame, and an unclamped pan or pitch would be meaningless to a renderer.
 *
 * @param targetCoverage the fraction of the frame a code should span to count as close
 *   enough to read. Proximity reaches `1f` there.
 */
fun computeCue(box: NormalizedRect, targetCoverage: Float = 0.5f): GuidanceCue {
    require(targetCoverage > 0f) {
        "targetCoverage must be positive, was $targetCoverage"
    }

    // A code's larger extent governs how readable it is. Judging a wide, short 1D
    // barcode by its height would claim it is distant while it already fills the frame.
    val coverage = maxOf(box.width, box.height)

    return GuidanceCue(
        pan = ((box.centerX - 0.5f) * 2f).coerceIn(-1f, 1f),
        pitch = (1f - box.centerY).coerceIn(0f, 1f),
        proximity = (coverage / targetCoverage).coerceIn(0f, 1f),
    )
}

/**
 * Damps frame-to-frame jitter in a stream of cues.
 *
 * A detector's bounding box wobbles by several percent between frames even when the
 * device is held still. Rendered raw, that becomes an audible warble the user cannot
 * tell apart from real movement.
 *
 * This is a separate problem from the state machine's hysteresis: a hysteresis band
 * stabilises a discrete state and does nothing for a continuous value, which needs a
 * filter instead. The filter is an exponential moving average, chosen for being
 * predictable and cheap. Its one weakness is that a single factor must trade
 * responsiveness against smoothness; if that trade proves audible in practice, a
 * one-euro filter adapts the factor to movement speed and is the natural upgrade.
 *
 * Not thread-safe; drive it from a single analysis thread.
 *
 * @param smoothingFactor how much of each new cue is taken, in `0f` exclusive to `1f`
 *   inclusive. Higher follows movement faster and damps less; `1f` disables smoothing.
 */
class CueSmoother(private val smoothingFactor: Float = 0.35f) {

    init {
        require(smoothingFactor > 0f && smoothingFactor <= 1f) {
            "smoothingFactor must be greater than 0 and at most 1, was $smoothingFactor"
        }
    }

    private var previous: GuidanceCue? = null

    /** Discards the filter's history so the next cue is emitted unchanged. */
    fun reset() {
        previous = null
    }

    /**
     * Applies one cue and returns the damped result.
     *
     * The first cue after construction or [reset] passes through untouched. Starting
     * from zero instead would drag it towards the frame centre and briefly point the
     * user the wrong way.
     */
    fun smooth(cue: GuidanceCue): GuidanceCue {
        val last = previous
        val result = if (last == null) {
            cue
        } else {
            GuidanceCue(
                pan = ease(last.pan, cue.pan),
                pitch = ease(last.pitch, cue.pitch),
                proximity = ease(last.proximity, cue.proximity),
            )
        }
        previous = result
        return result
    }

    private fun ease(from: Float, to: Float): Float = from + smoothingFactor * (to - from)
}
