package com.sensescan.guidance.torch

/**
 * One reading of the battery: the level as a whole percentage, and whether the phone is charging
 * or plugged in. Never logged.
 *
 * Low means below [LOW_PERCENT] and not charging; a phone on a charger is never low. When the
 * platform rounds the level to the closest 5 % ([roundedToFivePercent], iOS since iOS 17), a
 * reported 20 % may be 18 % or 19 %, so 20 % counts as low too.
 */
data class BatteryReading(
    val levelPercent: Int,
    val charging: Boolean,
    val roundedToFivePercent: Boolean = false,
) {

    val isLow: Boolean
        get() = !charging && if (roundedToFivePercent) levelPercent <= LOW_PERCENT else levelPercent < LOW_PERCENT

    companion object {
        const val LOW_PERCENT = 20
    }
}
