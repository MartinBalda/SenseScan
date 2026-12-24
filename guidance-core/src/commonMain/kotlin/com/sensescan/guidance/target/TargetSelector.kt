package com.sensescan.guidance.target

import com.sensescan.guidance.geometry.NormalizedRect
import kotlin.math.hypot

/**
 * Chooses which of several detected codes the guidance follows.
 *
 * With more than one code in view, picking afresh every frame would let the target jump
 * between codes, and the guidance would point left and then right while the user holds
 * still. So the selector locks onto one code and keeps following it as it moves: each
 * frame, the candidate nearest the previous target is kept, provided it is within
 * [lockRadius]. Only when no candidate is that close is a new target acquired, and then
 * the one nearest the frame centre wins, since that is where the user is already aiming.
 *
 * A frame with nothing in view keeps the lock, because detectors drop frames routinely
 * and the code is usually still there.
 *
 * @param lockRadius how far, as a fraction of the frame, the target may move between
 *   frames and still count as the same code.
 */
class TargetSelector(private val lockRadius: Float = 0.15f) {

    init {
        require(lockRadius > 0f) { "lockRadius must be positive, was $lockRadius" }
    }

    private var lockedX: Float? = null
    private var lockedY: Float? = null

    /** Drops the lock, so the next selection starts from the frame centre. */
    fun reset() {
        lockedX = null
        lockedY = null
    }

    /** Returns the index of the code to follow in [boxes], or null when there is none. */
    fun select(boxes: List<NormalizedRect>): Int? {
        if (boxes.isEmpty()) return null

        val index = lockedIndex(boxes) ?: nearestTo(boxes, FRAME_CENTER, FRAME_CENTER)
        lockedX = boxes[index].centerX
        lockedY = boxes[index].centerY
        return index
    }

    private fun lockedIndex(boxes: List<NormalizedRect>): Int? {
        val x = lockedX ?: return null
        val y = lockedY ?: return null
        val index = nearestTo(boxes, x, y)
        return index.takeIf { distance(boxes[it], x, y) <= lockRadius }
    }

    private fun nearestTo(boxes: List<NormalizedRect>, x: Float, y: Float): Int =
        boxes.indices.minBy { distance(boxes[it], x, y) }

    private fun distance(box: NormalizedRect, x: Float, y: Float): Float =
        hypot(box.centerX - x, box.centerY - y)

    private companion object {
        const val FRAME_CENTER = 0.5f
    }
}
