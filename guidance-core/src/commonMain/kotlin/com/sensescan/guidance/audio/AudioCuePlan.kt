package com.sensescan.guidance.audio

import com.sensescan.guidance.cue.GuidanceCue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * How the device is currently playing audio.
 *
 * This is not a preference. A phone with a single loudspeaker cannot render a stereo
 * image at all, so the horizontal axis has to be carried some other way when no
 * headphones are attached.
 */
enum class AudioOutputMode {
    /** Headphones or another genuinely two-channel output. */
    STEREO,

    /** A single loudspeaker. Both channels are summed by the hardware. */
    MONO,
}

/** The direction a tone slides, used to signal which way to move in mono. */
enum class GlideDirection {
    NONE,

    /** Rising: the code is to the right, so the camera must swing right. */
    UP,

    /** Falling: the code is to the left. */
    DOWN,
}

/**
 * Concrete synthesis parameters for one frame of guidance.
 *
 * @param frequencyHz base tone, carrying the vertical axis in both output modes.
 * @param leftGain left channel gain, `0f..1f`.
 * @param rightGain right channel gain, `0f..1f`.
 * @param pulseHz how often the tone restarts; `0f` means a continuous tone.
 * @param glide which way the tone slides within each pulse.
 */
data class AudioCuePlan(
    val frequencyHz: Float,
    val leftGain: Float,
    val rightGain: Float,
    val pulseHz: Float,
    val glide: GlideDirection,
)

/**
 * Tuning for [planAudioCue]. Every value here is a starting point to be adjusted
 * against how the guidance actually sounds on the device, not a derived constant.
 *
 * @param minFrequencyHz tone at the bottom of the frame.
 * @param maxFrequencyHz tone at the top of the frame.
 * @param maxPulseHz pulse rate in mono when the code is at the edge of the frame.
 * @param glideDeadZone how far off centre the code must be before the glide engages.
 */
data class AudioTuning(
    val minFrequencyHz: Float = 220f,
    val maxFrequencyHz: Float = 880f,
    val maxPulseHz: Float = 8f,
    val glideDeadZone: Float = 0.05f,
) {
    init {
        require(minFrequencyHz > 0f) {
            "minFrequencyHz must be positive because the mapping is geometric, was $minFrequencyHz"
        }
        require(maxFrequencyHz > minFrequencyHz) {
            "maxFrequencyHz ($maxFrequencyHz) must exceed minFrequencyHz ($minFrequencyHz)"
        }
        require(maxPulseHz > 0f) { "maxPulseHz must be positive, was $maxPulseHz" }
        require(glideDeadZone >= 0f) { "glideDeadZone must not be negative, was $glideDeadZone" }
    }
}

/**
 * Turns a cue into synthesis parameters for the active [outputMode].
 *
 * The vertical axis is the base frequency in both modes. The horizontal axis is stereo
 * gain when there are two real channels, and pulse rate plus glide direction when
 * there is only one speaker: rate carries how far off centre the code is, and the
 * glide carries which side it is on.
 *
 * Proximity is deliberately absent. It is the haptic channel, and loading it onto the
 * tone as well would leave the user with two audio rates to disentangle.
 */
fun planAudioCue(
    cue: GuidanceCue,
    outputMode: AudioOutputMode,
    tuning: AudioTuning = AudioTuning(),
): AudioCuePlan {
    val frequencyHz = geometricFrequency(cue.pitch, tuning)
    val pan = cue.pan.coerceIn(-1f, 1f)

    return when (outputMode) {
        AudioOutputMode.STEREO -> {
            // Constant-power panning. Linear gains lose about 3 dB at the centre, which
            // reads as the code receding exactly when the user has centred it.
            val angle = (pan + 1f) * (PI.toFloat() / 4f)
            AudioCuePlan(
                frequencyHz = frequencyHz,
                leftGain = cos(angle).coerceIn(0f, 1f),
                rightGain = sin(angle).coerceIn(0f, 1f),
                pulseHz = 0f,
                glide = GlideDirection.NONE,
            )
        }

        AudioOutputMode.MONO -> AudioCuePlan(
            frequencyHz = frequencyHz,
            // The hardware sums the channels, so both carry the same signal at full gain.
            leftGain = 1f,
            rightGain = 1f,
            pulseHz = abs(pan) * tuning.maxPulseHz,
            // The dead zone keeps the glide from flipping side on jitter alone, which
            // would be the audible equivalent of a flapping state.
            glide = when {
                pan > tuning.glideDeadZone -> GlideDirection.UP
                pan < -tuning.glideDeadZone -> GlideDirection.DOWN
                else -> GlideDirection.NONE
            },
        )
    }
}

/**
 * Maps `0f..1f` onto the frequency range geometrically.
 *
 * Pitch is perceived logarithmically. A linear map would bunch most of the usable
 * resolution at the top of the range, where it helps least.
 */
private fun geometricFrequency(pitch: Float, tuning: AudioTuning): Float {
    val clamped = pitch.coerceIn(0f, 1f)
    val ratio = tuning.maxFrequencyHz / tuning.minFrequencyHz
    return tuning.minFrequencyHz * ratio.pow(clamped)
}
