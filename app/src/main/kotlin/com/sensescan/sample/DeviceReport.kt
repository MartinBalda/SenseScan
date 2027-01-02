package com.sensescan.sample

import android.content.Context
import com.sensescan.feedback.capability.DeviceCapabilities
import com.sensescan.feedback.haptics.SystemVibrationState
import com.sensescan.guidance.audio.AudioOutputMode

/**
 * The device report lines (H5, moved to About): the phone model, the Android version,
 * the audio output and the vibration support, which explain how guidance sounds and vibrates on this
 * phone. No personal data.
 */
internal fun deviceReportLines(context: Context, capabilities: DeviceCapabilities, notificationVibration: SystemVibrationState): List<String> {
    fun yesNo(value: Boolean) = context.getString(if (value) R.string.capability_value_yes else R.string.capability_value_no)

    val lines = mutableListOf<String>()
    lines += context.getString(R.string.capability_line_device, capabilities.deviceModel)
    lines += context.getString(R.string.capability_line_sdk, capabilities.sdkInt)
    val audioOutputText = when (capabilities.audioOutputMode) {
        AudioOutputMode.STEREO -> context.getString(R.string.audio_output_stereo)
        AudioOutputMode.MONO -> context.getString(R.string.audio_output_mono)
    }
    lines += context.getString(R.string.capability_line_audio_output, audioOutputText)
    // Diagnostic, deliberately untranslated: it exists so a wrong stereo verdict is
    // visible rather than silently disabling the horizontal axis.
    lines += "Output devices: ${capabilities.audioOutputDevices}"
    lines += context.getString(R.string.capability_line_vibrator_present, yesNo(capabilities.hasVibrator))
    lines += context.getString(R.string.capability_line_amplitude_control, yesNo(capabilities.hasAmplitudeControl))
    lines += context.getString(R.string.capability_primitives_heading)
    if (capabilities.primitiveSupport.isEmpty()) {
        lines += context.getString(R.string.capability_primitives_unavailable)
    } else {
        capabilities.primitiveSupport.forEach { primitive ->
            val template = if (primitive.supported) R.string.capability_primitive_supported else R.string.capability_primitive_not_supported
            lines += context.getString(template, primitive.name)
        }
    }
    // See VibrationSettingsProbe: best-effort, since the underlying settings key
    // is undocumented and may not be readable on every device or SDK.
    val vibrationStateText = when (notificationVibration) {
        SystemVibrationState.ON -> context.getString(R.string.notification_vibration_state_on)
        SystemVibrationState.OFF -> context.getString(R.string.notification_vibration_state_off)
        SystemVibrationState.UNKNOWN -> context.getString(R.string.notification_vibration_state_unknown)
    }
    lines += context.getString(R.string.capability_line_notification_vibration, vibrationStateText)
    return lines
}

/** What «Copiar informe» puts on the clipboard: the app version and language first, then every report line. */
internal fun deviceReportText(context: Context, lines: List<String>): String =
    (
        listOf(
            context.getString(R.string.device_info_app_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
            context.getString(R.string.device_info_app_language, context.resources.configuration.locales[0].toLanguageTag()),
        ) + lines
        ).joinToString("\n")
