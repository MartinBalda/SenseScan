package com.sensescan.guidance.text

/**
 * When the live camera may spend extra recognitions on turned pictures, so four are never run on
 * every frame. A full cycle (every rotation) is allowed once per [intervalMillis]; after a rotation
 * won, only that one is tried on the frames in between, so the reading stays steady while the person
 * still holds the product that way. Report each result with [record]. Thread-safe.
 */
class RotationAttemptPolicy(private val intervalMillis: Long = 1500L) {

    private val turned = TextOrientation.entries.filter { it != TextOrientation.UPRIGHT }
    private var lastCycleAt: Long? = null
    private var remembered: TextOrientation = TextOrientation.UPRIGHT

    /** The orientations to try on a frame whose upright reading was poor, at [nowMillis]; may be empty. */
    @Synchronized
    fun rotationsToTry(nowMillis: Long): List<TextOrientation> {
        val last = lastCycleAt
        if (last == null || nowMillis - last >= intervalMillis) {
            lastCycleAt = nowMillis
            return turned
        }
        return if (remembered == TextOrientation.UPRIGHT) emptyList() else listOf(remembered)
    }

    /** Remembers the orientation of the latest reading ([TextOrientation.UPRIGHT] when none won). */
    @Synchronized
    fun record(orientation: TextOrientation) {
        remembered = orientation
    }

    @Synchronized
    fun reset() {
        lastCycleAt = null
        remembered = TextOrientation.UPRIGHT
    }
}
