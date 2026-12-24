package com.sensescan.scanner

import com.sensescan.guidance.speech.ZoomChange

/**
 * Classifies each zoom ratio ML Kit asks for against the one the camera has now. The camera
 * starts at 1x, which is never reported; [reset] returns to it silently.
 */
class ZoomChangeClassifier {
    private var current = NORMAL

    fun classify(ratio: Float): ZoomChange? {
        val previous = current
        current = ratio
        return when {
            ratio <= NORMAL + EPSILON -> if (previous > NORMAL + EPSILON) ZoomChange.BACK_TO_NORMAL else null
            ratio > previous + EPSILON -> ZoomChange.ZOOM_IN
            ratio < previous - EPSILON -> ZoomChange.ZOOM_OUT
            else -> null
        }
    }

    fun reset() {
        current = NORMAL
    }

    private companion object {
        const val NORMAL = 1f
        const val EPSILON = 0.01f
    }
}
