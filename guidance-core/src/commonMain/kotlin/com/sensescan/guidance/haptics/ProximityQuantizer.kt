package com.sensescan.guidance.haptics

import kotlin.math.roundToInt

/**
 * Rounds a continuous proximity value into one of a small number of evenly spaced
 * buckets.
 *
 * [planHaptics] maps `SIGHTED` proximity continuously onto a pulse period between
 * roughly 120 ms and 700 ms. Feeding it the raw, damped proximity from every analysed
 * camera frame produces a marginally different period practically every frame, which
 * makes every frame's [HapticPlan] compare unequal to the last one played -- defeating
 * the whole point of only replaying the vibration when the plan actually changes, and
 * on an ERM motor (see the haptic tuning notes in this module) restarting the pattern
 * that often reads as one continuous buzz instead of the intended rate-encoded pulses.
 *
 * [steps] defaults to 5, matching the five proximity descriptors already used on the
 * tuning screen (`proximity_descriptors` in `strings.xml`: "far away" through "close
 * enough to read") -- the same granularity the tester already validated as
 * distinguishable, reused here rather than picking a new number.
 */
fun quantizeProximity(proximity: Float, steps: Int = 5): Float {
    require(steps > 1) { "steps must be greater than 1, was $steps" }

    val clamped = proximity.coerceIn(0f, 1f)
    val stepSize = 1f / (steps - 1)
    val bucket = (clamped / stepSize).roundToInt()
    return (bucket * stepSize).coerceIn(0f, 1f)
}
