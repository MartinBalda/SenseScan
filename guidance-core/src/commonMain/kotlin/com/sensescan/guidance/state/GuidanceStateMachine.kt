package com.sensescan.guidance.state

import com.sensescan.guidance.geometry.NormalizedRect
import kotlin.math.hypot

/** Where the user is in the process of finding and reading a code. */
enum class GuidanceState {
    /** Nothing is in view. The user is sweeping for a code. */
    SEARCHING,

    /** A code is in view but is not yet framed well enough to read. */
    SIGHTED,

    /** The code is centred and close enough; the user should hold still. */
    ALIGNED,

    /** The code has been read. The task is finished. */
    DECODED,
}

/**
 * One frame's worth of detector output, already mapped into the upright frame.
 *
 * [box] is null when the detector saw nothing. [decoded] is authoritative: when the
 * detector manages to read the code, the machine finishes regardless of framing.
 */
data class DetectionFrame(
    val box: NormalizedRect?,
    val decoded: Boolean = false,
    val timestampMillis: Long,
)

/**
 * Tuning for [GuidanceStateMachine].
 *
 * Each criterion has a separate threshold for entering and for leaving, forming a
 * Schmitt trigger. The gap between them is what stops a jittering bounding box from
 * oscillating the state, which would make the audio and haptic guidance unusable.
 *
 * @param centeringEnter how close to the frame centre a code must be to become aligned.
 * @param centeringExit how far it must drift before alignment is given up. Must exceed
 *   [centeringEnter].
 * @param coverageEnter the fraction of the frame a code must span to become aligned.
 * @param coverageExit the fraction below which alignment is given up. Must be smaller
 *   than [coverageEnter].
 * @param detectionLossGraceMillis how long a detection may be missing before the search
 *   restarts. Detectors drop frames routinely, and resetting on every gap would make
 *   the tool feel broken.
 */
data class GuidanceThresholds(
    val centeringEnter: Float = 0.08f,
    val centeringExit: Float = 0.14f,
    val coverageEnter: Float = 0.25f,
    val coverageExit: Float = 0.18f,
    val detectionLossGraceMillis: Long = 400L,
) {
    init {
        require(centeringExit > centeringEnter) {
            "centeringExit ($centeringExit) must exceed centeringEnter ($centeringEnter); " +
                "without a gap there is no hysteresis and the state will flap"
        }
        require(coverageExit < coverageEnter) {
            "coverageExit ($coverageExit) must be below coverageEnter ($coverageEnter); " +
                "without a gap there is no hysteresis and the state will flap"
        }
        require(detectionLossGraceMillis >= 0L) {
            "detectionLossGraceMillis must not be negative, was $detectionLossGraceMillis"
        }
    }
}

/**
 * Tracks the user's progress towards reading a code, frame by frame.
 *
 * Feed every detector frame to [onFrame], in order. The machine is not thread-safe;
 * drive it from a single analysis thread.
 */
class GuidanceStateMachine(
    private val thresholds: GuidanceThresholds = GuidanceThresholds(),
) {

    var state: GuidanceState = GuidanceState.SEARCHING
        private set

    private var lastDetectionMillis: Long? = null

    /** Returns the machine to [GuidanceState.SEARCHING], ready to scan again. */
    fun reset() {
        state = GuidanceState.SEARCHING
        lastDetectionMillis = null
    }

    /** Applies one frame and returns the resulting state. */
    fun onFrame(frame: DetectionFrame): GuidanceState {
        // Reading the code ends the task. Letting a later frame undo that would be
        // actively confusing, so the result is latched until reset.
        if (state == GuidanceState.DECODED) return state
        if (frame.decoded) {
            state = GuidanceState.DECODED
            return state
        }

        val box = frame.box
        if (box == null) {
            state = if (hasLostDetection(frame.timestampMillis)) GuidanceState.SEARCHING else state
            return state
        }

        lastDetectionMillis = frame.timestampMillis
        state = if (isAligned(box)) GuidanceState.ALIGNED else GuidanceState.SIGHTED
        return state
    }

    /**
     * The grace period runs from the last actual detection, never from the last frame,
     * so a run of empty frames cannot keep extending it.
     */
    private fun hasLostDetection(nowMillis: Long): Boolean {
        val last = lastDetectionMillis ?: return true
        return nowMillis - last > thresholds.detectionLossGraceMillis
    }

    /**
     * Applies the looser exit thresholds while already aligned and the tighter enter
     * thresholds otherwise. That asymmetry is the whole point: it costs more to gain
     * alignment than to keep it.
     */
    private fun isAligned(box: NormalizedRect): Boolean {
        // Distance from the frame centre, so the criterion is direction-neutral.
        val offset = hypot(box.centerX - 0.5f, box.centerY - 0.5f)
        // The code's larger extent, which is what governs whether it can be decoded.
        val coverage = maxOf(box.width, box.height)

        return if (state == GuidanceState.ALIGNED) {
            offset <= thresholds.centeringExit && coverage >= thresholds.coverageExit
        } else {
            offset <= thresholds.centeringEnter && coverage >= thresholds.coverageEnter
        }
    }
}
