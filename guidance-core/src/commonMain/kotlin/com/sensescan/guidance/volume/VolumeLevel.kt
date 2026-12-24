package com.sensescan.guidance.volume

/** How audible the guidance is at the current volume of the stream the app plays on. */
enum class VolumeLevel {
    /** Loud enough; nothing to say. */
    NONE,

    /** Up to [LOW_VOLUME_PERCENT] of the range: quiet, but not silent. */
    LOW,

    /** At the stream's minimum: nothing can be heard. */
    ZERO,
}

/** The highest share of the volume range, in percent, still reported as [VolumeLevel.LOW]. */
const val LOW_VOLUME_PERCENT = 20

/**
 * Classifies [current] within [min]..[max] (the stream's own limits). At or below [min] is
 * [VolumeLevel.ZERO]; up to [LOW_VOLUME_PERCENT] of the range above it is [VolumeLevel.LOW].
 * Integer arithmetic, so 3 of 15 is exactly 20% and low.
 */
fun classifyVolume(current: Int, min: Int, max: Int): VolumeLevel {
    if (current <= min) return VolumeLevel.ZERO
    val range = max - min
    if (range <= 0) return VolumeLevel.NONE
    return if ((current - min) * 100 <= LOW_VOLUME_PERCENT * range) VolumeLevel.LOW else VolumeLevel.NONE
}
