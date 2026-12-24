package com.sensescan.guidance.speech

/** How the camera's automatic zoom changed against the ratio it had before. */
enum class ZoomChange { ZOOM_IN, ZOOM_OUT, BACK_TO_NORMAL }

/**
 * Decides which automatic-zoom changes are worth saying: each kind at most once per scan, so
 * several small adjustments in the same direction stay quiet. [reset] starts a new scan.
 */
class ZoomHintPolicy {
    private val said = mutableSetOf<ZoomChange>()

    /** The change to say, or null when it was already said during this scan. */
    fun onChange(change: ZoomChange): ZoomChange? = if (said.add(change)) change else null

    fun reset() = said.clear()
}
