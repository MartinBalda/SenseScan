package com.sensescan.guidance.audio

import com.sensescan.guidance.haptics.HapticTuning

/**
 * Tuning for [planSearchTone].
 *
 * @param pitchAboveGuidance ratio of the ping to the highest guidance tone. The default,
 *   4/3, is a perfect fourth: clearly separate from guidance, still comfortable to hear.
 * @param gain loudness of the ping, softer than guidance so it recedes once a code is
 *   found and the guidance tone takes over. Lowered from 0.35 after the tester reported
 *   the ping as the loudest sound in the app; see
 *   [com.sensescan.guidance.channels.GuidanceChannels] for switching it off.
 */
data class SearchToneTuning(
    val pitchAboveGuidance: Float = 4f / 3f,
    val gain: Float = 0.15f,
) {
    init {
        require(pitchAboveGuidance > 1f) {
            "pitchAboveGuidance must exceed 1 so the ping sits above guidance, was $pitchAboveGuidance"
        }
        require(gain > 0f && gain < 1f) { "gain must be within (0, 1), was $gain" }
    }
}

/**
 * The tone played while nothing is in view, telling the user the scan is running.
 *
 * It must not be mistaken for guidance. In mono the pulse rate already means "how far
 * off centre", and a slow search pulse would read as "slightly off centre". So the ping
 * sits above the entire guidance range, is softer, carries no pan or glide, and pulses
 * in step with the searching vibration so the two channels agree. High also suits a
 * phone loudspeaker, which reproduces low frequencies poorly.
 */
fun planSearchTone(
    guidance: AudioTuning,
    haptics: HapticTuning = HapticTuning(),
    tuning: SearchToneTuning = SearchToneTuning(),
): AudioCuePlan = AudioCuePlan(
    frequencyHz = guidance.maxFrequencyHz * tuning.pitchAboveGuidance,
    leftGain = tuning.gain,
    rightGain = tuning.gain,
    pulseHz = MILLIS_PER_SECOND / haptics.maxPeriodMillis,
    glide = GlideDirection.NONE,
)

private const val MILLIS_PER_SECOND = 1000f
