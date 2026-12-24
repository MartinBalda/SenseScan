package com.sensescan.guidance.zoom

import com.sensescan.guidance.geometry.NormalizedRect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One zoom change the camera should apply, and how to tell the person about it. */
data class ZoomStep(val ratio: Float, val change: Change) {
    enum class Change { ZOOM_IN, BACK_TO_NORMAL }
}

/**
 * Decides the camera zoom on platforms whose detector suggests none.
 *
 * Android gets zoom suggestions from ML Kit; iOS ML Kit has no such option, so iOS asks this
 * policy. On 2026-11-29 the products that failed showed
 * codes only 0.10 to 0.20 of the frame wide, seen for under a second and lost.
 *
 * When a code's longer side is below [smallSide], the zoom grows so that side reaches
 * [targetSide], but never past [CEILING_RATIO], the camera's [maxRatio], or the ratio that
 * would push the code out of view: zoom crops around the frame's centre, so an off-centre code
 * only gets as much as keeps it, plus [EDGE_MARGIN], inside. After a step the next one waits
 * [settleMillis], because the boxes of the frames in between still come from the ramp. Once
 * no code has been seen for [lostMillis], the view goes back to 1x so the search is wide again.
 *
 * Boxes are in the zoomed frame, normalized and upright, as the guidance uses them.
 */
class ZoomPolicy(
    maxRatio: Float,
    private val smallSide: Float = 0.25f,
    private val targetSide: Float = 0.4f,
    private val settleMillis: Long = 1_000L,
    private val lostMillis: Long = 3_000L,
) {
    init {
        require(maxRatio >= NORMAL) { "maxRatio must be at least 1, was $maxRatio" }
        require(smallSide > 0f && targetSide > smallSide) {
            "targetSide must exceed smallSide, were $targetSide and $smallSide"
        }
    }

    private val limit = min(maxRatio, CEILING_RATIO)
    private var lastStepMillis: Long? = null
    private var lastSeenMillis: Long? = null

    /** The ratio the camera should be at now. */
    var ratio: Float = NORMAL
        private set

    /** Records one frame's code box, or null for none, and returns a change to apply now. */
    fun onFrame(box: NormalizedRect?, nowMillis: Long): ZoomStep? {
        if (box == null) return backToNormalIfLost(nowMillis)
        lastSeenMillis = nowMillis

        val side = max(box.width, box.height)
        if (side <= 0f || side >= smallSide) return null
        val settled = lastStepMillis?.let { nowMillis - it >= settleMillis } ?: true
        if (!settled) return null

        val target = minOf(ratio * targetSide / side, ratio * fitFactor(box), limit)
        if (target < ratio + MIN_STEP) return null
        ratio = target
        lastStepMillis = nowMillis
        return ZoomStep(target, ZoomStep.Change.ZOOM_IN)
    }

    /** Back to 1x for a new scan, without a change to announce. */
    fun reset() {
        ratio = NORMAL
        lastStepMillis = null
        lastSeenMillis = null
    }

    private fun backToNormalIfLost(nowMillis: Long): ZoomStep? {
        if (ratio <= NORMAL) return null
        val seen = lastSeenMillis ?: return null
        if (nowMillis - seen < lostMillis) return null
        ratio = NORMAL
        lastStepMillis = nowMillis
        return ZoomStep(NORMAL, ZoomStep.Change.BACK_TO_NORMAL)
    }

    /** How much more zoom keeps the box, plus the margin, inside the frame. */
    private fun fitFactor(box: NormalizedRect): Float {
        val reachX = abs(box.centerX - HALF) + box.width / 2f + EDGE_MARGIN
        val reachY = abs(box.centerY - HALF) + box.height / 2f + EDGE_MARGIN
        return HALF / max(reachX, reachY)
    }

    companion object {
        /**
         * A starting ceiling, to tune on the device: the iPhone SE (2022) has one rear camera, so
         * every zoom step is a crop of the same sensor.
         */
        const val CEILING_RATIO = 3f

        private const val NORMAL = 1f
        private const val HALF = 0.5f
        private const val EDGE_MARGIN = 0.05f
        private const val MIN_STEP = 0.1f
    }
}
