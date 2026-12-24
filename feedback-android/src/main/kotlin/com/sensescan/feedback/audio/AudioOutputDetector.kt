package com.sensescan.feedback.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import com.sensescan.guidance.audio.AudioOutputMode

/**
 * Detects whether the current audio output can render a real stereo image.
 *
 * A phone with a single loudspeaker sums both channels in hardware, so a horizontal
 * axis carried as stereo pan is simply inaudible there; [com.sensescan.guidance.audio.planAudioCue]
 * needs to know which mode is active to choose an encoding that actually survives the
 * device it is playing on.
 *
 * Headphones can be plugged in or removed at any point during a scanning session, so
 * this is not queried once and cached: call [currentMode] again whenever the answer
 * might have changed.
 */
class AudioOutputDetector(context: Context) {

    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /**
     * Returns the mode that should drive cue planning, based on where guidance audio
     * would actually be routed right now.
     *
     * Availability is not the question. `getDevices(GET_DEVICES_OUTPUTS)` enumerates
     * every output the device *could* use, and on at least one Samsung handset that
     * includes a Bluetooth A2DP sink whenever the profile service is enabled — with no
     * headset paired at all. Asking which outputs exist therefore reports stereo on a
     * phone playing through its own mono loudspeaker, and the horizontal axis silently
     * vanishes.
     *
     * So this asks where audio carrying the guidance attributes would be sent, and
     * treats only wired headphones, a wired headset, a USB headset or a Bluetooth A2DP
     * sink as genuinely two-channel.
     */
    fun currentMode(): AudioOutputMode {
        val wiredAttached = audioManager
            .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .any { it.type in WIRED_STEREO_DEVICE_TYPES }

        // Bluetooth is asked about separately and by routing, not by enumeration. That
        // is the part that got this wrong: isBluetoothA2dpOn reflects where audio is
        // actually going, whereas the enumeration can list an A2DP sink that nothing is
        // connected to.
        @Suppress("DEPRECATION")
        val bluetoothRouted = audioManager.isBluetoothA2dpOn

        return if (wiredAttached || bluetoothRouted) AudioOutputMode.STEREO else AudioOutputMode.MONO
    }

    /**
     * Lists the enumerated output devices as `type name (id)`, for the capability
     * report. This exists because a wrong stereo verdict is otherwise invisible: the
     * horizontal axis simply stops working with no error anywhere.
     */
    fun describeOutputs(): String =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .joinToString(separator = ", ") { device ->
                "${deviceTypeName(device.type)}(${device.type})"
            }
            .ifEmpty { "none" }

    private fun deviceTypeName(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "builtin_speaker"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "builtin_earpiece"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "wired_headphones"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "wired_headset"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "usb_headset"
        AudioDeviceInfo.TYPE_USB_DEVICE -> "usb_device"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "bluetooth_a2dp"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "bluetooth_sco"
        AudioDeviceInfo.TYPE_TELEPHONY -> "telephony"
        else -> "type"
    }

    private companion object {
        /**
         * Only physically attached outputs. These are enumerated when connected and not
         * before, unlike Bluetooth, which is handled by routing above.
         */
        val WIRED_STEREO_DEVICE_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
        )
    }
}
