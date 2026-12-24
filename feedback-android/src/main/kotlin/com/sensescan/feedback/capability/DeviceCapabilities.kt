package com.sensescan.feedback.capability

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.sensescan.feedback.audio.AudioOutputDetector
import com.sensescan.guidance.audio.AudioOutputMode

/**
 * Whether one `VibrationEffect.Composition` primitive is supported on this device.
 *
 * Android documents that a composition containing an unsupported primitive plays
 * nothing at all — no vibration, no exception. This exists so the haptic renderer can
 * check facts about the actual device instead of assuming, and so a human can see the
 * facts, since a budget device such as the project's test phone typically carries an
 * ERM motor rather than an LRA and may not support every primitive.
 */
data class PrimitiveSupport(
    val primitiveId: Int,
    val name: String,
    val supported: Boolean,
)

/** A snapshot of what this device can actually do for feedback rendering. */
data class DeviceCapabilities(
    val hasVibrator: Boolean,
    val hasAmplitudeControl: Boolean,
    /** Empty below API 30, where there is no API to ask this question at all. */
    val primitiveSupport: List<PrimitiveSupport>,
    val audioOutputMode: AudioOutputMode,
    /** Raw enumeration of output devices, so a wrong stereo verdict is visible instead of silent. */
    val audioOutputDevices: String,
    val sdkInt: Int,
    val deviceModel: String,
)

/**
 * Gathers [DeviceCapabilities] for the current device.
 *
 * Construct once and call [gather] again whenever the report should be refreshed —
 * most importantly after the user plugs in or removes headphones, which changes
 * [DeviceCapabilities.audioOutputMode] but nothing else here.
 */
class DeviceCapabilitiesReporter(private val context: Context) {

    private val audioOutputDetector = AudioOutputDetector(context)

    fun gather(): DeviceCapabilities {
        val vibrator = obtainVibrator()
        val hasVibrator = vibrator?.hasVibrator() == true
        val hasAmplitudeControl = vibrator?.hasAmplitudeControl() == true

        val primitiveSupport = if (vibrator != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            PROBED_PRIMITIVES.map { (id, name) ->
                PrimitiveSupport(
                    primitiveId = id,
                    name = name,
                    supported = vibrator.areAllPrimitivesSupported(id),
                )
            }
        } else {
            emptyList()
        }

        return DeviceCapabilities(
            hasVibrator = hasVibrator,
            hasAmplitudeControl = hasAmplitudeControl,
            primitiveSupport = primitiveSupport,
            audioOutputMode = audioOutputDetector.currentMode(),
            audioOutputDevices = audioOutputDetector.describeOutputs(),
            sdkInt = Build.VERSION.SDK_INT,
            deviceModel = Build.MODEL,
        )
    }

    private fun obtainVibrator(): Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private companion object {
        /** Checked individually, per primitive, via [Vibrator.areAllPrimitivesSupported]. */
        val PROBED_PRIMITIVES: List<Pair<Int, String>> = listOf(
            VibrationEffect.Composition.PRIMITIVE_CLICK to "PRIMITIVE_CLICK",
            VibrationEffect.Composition.PRIMITIVE_TICK to "PRIMITIVE_TICK",
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK to "PRIMITIVE_LOW_TICK",
            VibrationEffect.Composition.PRIMITIVE_THUD to "PRIMITIVE_THUD",
            VibrationEffect.Composition.PRIMITIVE_SPIN to "PRIMITIVE_SPIN",
            VibrationEffect.Composition.PRIMITIVE_QUICK_RISE to "PRIMITIVE_QUICK_RISE",
            VibrationEffect.Composition.PRIMITIVE_SLOW_RISE to "PRIMITIVE_SLOW_RISE",
            VibrationEffect.Composition.PRIMITIVE_QUICK_FALL to "PRIMITIVE_QUICK_FALL",
        )
    }
}
