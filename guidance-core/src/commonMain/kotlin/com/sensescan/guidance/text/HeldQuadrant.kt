package com.sensescan.guidance.text

import kotlin.math.abs

/**
 * How the phone is held, snapped to a quarter turn from the raw device angle of
 * `OrientationEventListener` (0..359 clockwise, -1 when unknown, for example lying flat).
 *
 * The first reading snaps to the nearest quarter turn. After that the quadrant only changes when the
 * angle is within [SWITCH_MARGIN] degrees of the new quadrant, so a phone resting near 45 degrees
 * does not flicker between two. An unknown or out of range reading changes nothing: the last known
 * quadrant is kept.
 */
class HeldQuadrant {
    /** The current quadrant in degrees (0, 90, 180 or 270), or null before the first usable reading. */
    var quadrant: Int? = null
        private set

    /** Feeds a raw angle; returns the new quadrant when it changed, null otherwise. */
    fun update(degrees: Int): Int? {
        if (degrees !in 0..359) return null
        val current = quadrant
        val next = if (current == null) {
            ((degrees + 45) / 90 % 4) * 90
        } else {
            QUADRANTS.firstOrNull { it != current && distance(degrees, it) <= SWITCH_MARGIN } ?: return null
        }
        if (next == current) return null
        quadrant = next
        return next
    }

    private fun distance(a: Int, b: Int): Int {
        val d = abs(a - b)
        return minOf(d, 360 - d)
    }

    private companion object {
        const val SWITCH_MARGIN = 30
        val QUADRANTS = listOf(0, 90, 180, 270)
    }
}
