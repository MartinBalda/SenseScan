package com.sensescan.guidance.haptics

import com.sensescan.guidance.state.GuidanceState

/**
 * Decides, frame by frame, whether the vibration needs to change.
 *
 * A live scan computes a plan on every camera frame, but restarting the motor every
 * frame would turn any pattern into one continuous buzz. So a plan is played only when
 * the state or the plan itself changed, and `null` means "leave the motor alone".
 *
 * Change detection works on the plan as computed, before [HapticSequencer] adds its
 * state-change gap. Comparing the sequenced plan instead is the trap this class exists
 * to avoid: the frame after a state change yields the same plan without the gap, which
 * compares unequal, replays at once and cuts the gap short a few milliseconds after it
 * began.
 */
class HapticDriver(gapMillis: Long = 150L) {

    private val sequencer = HapticSequencer(gapMillis)
    private var lastState: GuidanceState? = null
    private var lastPlan: HapticPlan? = null

    /** Returns the plan to play for this frame, or null when the current vibration should continue. */
    fun next(state: GuidanceState, plan: HapticPlan): HapticPlan? {
        if (state == lastState && plan == lastPlan) return null
        lastState = state
        lastPlan = plan
        return sequencer.next(state, plan)
    }

    /**
     * Forgets what is playing, after the vibration was stopped from outside, for example
     * when the screen is left. The next frame then plays its plan again, without a gap,
     * since the motor is already still.
     */
    fun invalidate() {
        lastState = null
        lastPlan = null
        sequencer.reset()
    }
}
