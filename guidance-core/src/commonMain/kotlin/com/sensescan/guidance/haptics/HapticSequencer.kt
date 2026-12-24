package com.sensescan.guidance.haptics

import com.sensescan.guidance.state.GuidanceState

/**
 * Inserts a short silence when the vibration switches to a different state's pattern.
 *
 * Without it, the old pattern is cut and the new one starts at once, and on an ERM motor,
 * which takes about 50 ms to stop, the two run together. The tester asked for a pause
 * so that each new pattern is felt as distinct.
 *
 * The gap is added only on a state change. Updates within the same state play as they
 * are: while a code is sighted its pattern is refreshed as proximity changes, and a pause
 * on every refresh would break the very rhythm that conveys the distance.
 *
 * For a repeating pattern, only the first cycle is delayed; the loop keeps the original
 * timings, so the rhythm is unchanged once it starts.
 */
class HapticSequencer(private val gapMillis: Long = 150L) {

    init {
        require(gapMillis >= 0L) { "gapMillis must not be negative, was $gapMillis" }
    }

    private var previous: GuidanceState? = null

    /** Forgets the previous state, so the next pattern plays without a gap. */
    fun reset() {
        previous = null
    }

    /** Returns [plan] as it should be played for [state], with the gap when the state changed. */
    fun next(state: GuidanceState, plan: HapticPlan): HapticPlan {
        val changed = previous != null && previous != state
        previous = state
        return if (changed && gapMillis > 0L) withLeadingGap(plan) else plan
    }

    private fun withLeadingGap(plan: HapticPlan): HapticPlan {
        val timings = plan.timingsMillis
        val delayed = listOf(timings.first() + gapMillis) + timings.drop(1)

        // When the loop starts after the first entry, the gap sits in the intro and the
        // loop is unaffected. When the loop starts at the first entry, delaying it would
        // lengthen every cycle, so the delayed cycle is played once as an intro and the
        // original timings follow as the loop.
        if (plan.repeatIndex != 0) return plan.copy(timingsMillis = delayed)

        // Entries alternate off and on, so the loop must start at an even index or its
        // off and on durations would swap. A zero-length on entry pads the intro.
        val intro = if (delayed.size % 2 == 0) delayed else delayed + 0L
        return HapticPlan(timingsMillis = intro + timings, repeatIndex = intro.size)
    }
}
