package com.sensescan.guidance.haptics

import com.sensescan.guidance.state.GuidanceState
import kotlin.math.roundToLong

/** Repeat index meaning "play the pattern once", matching `VibrationEffect.createWaveform`. */
const val NO_REPEAT: Int = -1

/**
 * A vibration pattern expressed purely as timing.
 *
 * [timingsMillis] alternates off and on durations starting with off, which is the shape
 * `VibrationEffect.createWaveform` expects. Amplitude is deliberately absent: the target
 * device has no amplitude control, so the array it would take is ignored, and pretending
 * otherwise would hide a limitation rather than design around it.
 */
data class HapticPlan(
    val timingsMillis: List<Long>,
    val repeatIndex: Int,
) {
    /** The on-durations, that is the odd-indexed entries. */
    fun onDurations(): List<Long> = timingsMillis.filterIndexed { index, _ -> index % 2 == 1 }
}

/**
 * Tuning for [planHaptics]. The defaults are shaped by an ERM motor, which takes roughly
 * 50 ms to spin up and about as long to stop.
 *
 * @param minOnMillis shortest pulse the motor can actually produce. Below this the motor
 *   is switched off before it has spun up and the user feels nothing at all.
 * @param minPeriodMillis fastest cycle that still reads as separate pulses rather than an
 *   undifferentiated buzz.
 * @param maxPeriodMillis slowest cycle, used when the code is far away.
 */
data class HapticTuning(
    val minOnMillis: Long = 45L,
    val minPeriodMillis: Long = 120L,
    val maxPeriodMillis: Long = 700L,
) {
    init {
        require(minOnMillis > 0L) { "minOnMillis must be positive, was $minOnMillis" }
        require(maxPeriodMillis > minPeriodMillis) {
            "maxPeriodMillis ($maxPeriodMillis) must exceed minPeriodMillis ($minPeriodMillis)"
        }
        require(minPeriodMillis > minOnMillis) {
            "minPeriodMillis ($minPeriodMillis) must exceed minOnMillis ($minOnMillis); " +
                "the motor cannot be on for longer than the whole cycle"
        }
    }
}

/** Duration of the steady buzz that signals "hold still". */
private const val ALIGNED_BUZZ_MILLIS = 250L

/** The two pulses of the success pattern, and the gap between them. */
private const val DECODED_FIRST_PULSE_MILLIS = 150L
private const val DECODED_GAP_MILLIS = 80L
private const val DECODED_SECOND_PULSE_MILLIS = 250L

/**
 * Chooses a vibration pattern for the current [state].
 *
 * [proximity] only matters while a code is in view but not yet framed: it shortens the
 * cycle as the code fills more of the frame, so the pulse quickens as the user closes in.
 * Values outside `0f..1f` are clamped rather than rejected, since a partially visible code
 * legitimately produces them.
 *
 * Alignment is a steady buzz rather than a fast pulse, so that "hold still" cannot be
 * mistaken for "nearly there". A decode plays once; repeating it would nag after the task
 * is already done.
 */
fun planHaptics(
    state: GuidanceState,
    proximity: Float,
    tuning: HapticTuning = HapticTuning(),
): HapticPlan = when (state) {
    GuidanceState.SEARCHING -> repeating(
        onMillis = tuning.minOnMillis,
        periodMillis = tuning.maxPeriodMillis,
    )

    GuidanceState.SIGHTED -> repeating(
        onMillis = tuning.minOnMillis,
        periodMillis = periodFor(proximity, tuning),
    )

    GuidanceState.ALIGNED -> HapticPlan(
        timingsMillis = listOf(0L, ALIGNED_BUZZ_MILLIS),
        repeatIndex = 0,
    )

    GuidanceState.DECODED -> HapticPlan(
        timingsMillis = listOf(
            0L,
            DECODED_FIRST_PULSE_MILLIS,
            DECODED_GAP_MILLIS,
            DECODED_SECOND_PULSE_MILLIS,
        ),
        repeatIndex = NO_REPEAT,
    )
}

/** Interpolates the cycle from slowest at a distance to fastest when the code fills the frame. */
private fun periodFor(proximity: Float, tuning: HapticTuning): Long {
    val clamped = proximity.coerceIn(0f, 1f)
    val span = (tuning.minPeriodMillis - tuning.maxPeriodMillis).toFloat()
    return (tuning.maxPeriodMillis + span * clamped).roundToLong()
        .coerceIn(tuning.minPeriodMillis, tuning.maxPeriodMillis)
}

private fun repeating(onMillis: Long, periodMillis: Long) = HapticPlan(
    timingsMillis = listOf(periodMillis - onMillis, onMillis),
    repeatIndex = 0,
)
