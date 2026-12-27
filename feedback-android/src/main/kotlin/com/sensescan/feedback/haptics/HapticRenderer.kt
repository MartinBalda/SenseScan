package com.sensescan.feedback.haptics

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.sensescan.guidance.haptics.HapticPlan
import com.sensescan.guidance.haptics.NO_REPEAT

/**
 * Plays a [HapticPlan] as real vibration.
 *
 * There is deliberately no amplitude parameter anywhere in this class, mirroring
 * [HapticPlan] itself. The target device (a Galaxy A21s) was measured directly: it has
 * no amplitude control and no composition primitives, so the amplitude array that
 * `VibrationEffect.createWaveform` accepts is silently ignored by this hardware, and
 * `VibrationEffect.startComposition()` plays nothing at all. Timing is the only channel
 * that actually reaches the motor. Adding amplitude support here would compile and look
 * like a real feature while doing nothing on the one device this was built for — do not
 * "fix" this by wiring one in without re-measuring the hardware first.
 *
 * The [Vibrator] is obtained the same way as
 * [com.sensescan.feedback.capability.DeviceCapabilitiesReporter.obtainVibrator]: a
 * [VibratorManager] on API 31+, the deprecated single-vibrator service below that. A
 * device with no vibrator, or a null service, makes every call here a safe no-op.
 */
class HapticRenderer(context: Context) {

    private val vibrator: Vibrator? = obtainVibrator(context)

    /** The last plan played ends by itself. */
    private var endsByItself = false
    private var leftPlaying = false

    /**
     * True when this device can vibrate at all.
     *
     * Callers need this to say so rather than leaving the user wondering whether the
     * haptics are broken or simply absent.
     */
    val isAvailable: Boolean get() = vibrator?.hasVibrator() == true

    /**
     * Plays [plan], replacing whatever pattern is currently vibrating.
     *
     * The current pattern is cancelled explicitly first. [Vibrator.vibrate] does not
     * reliably replace it: on Android 12 the system drops a one-shot vibration while a
     * repeating one is ongoing, recording it as `ignored_for_ongoing` in
     * `dumpsys vibrator_manager`. That was observed on the A21s, where the decode pattern
     * never played over the looping search, sighted or aligned patterns. A missing or
     * hardware-less vibrator makes this a no-op.
     */
    fun play(plan: HapticPlan) {
        val vibrator = vibrator ?: return
        if (!vibrator.hasVibrator()) return

        endsByItself = plan.repeatIndex == NO_REPEAT
        leftPlaying = false
        vibrator.cancel()
        val effect = VibrationEffect.createWaveform(plan.timingsMillis.toLongArray(), plan.repeatIndex)
        vibrator.vibrate(effect, ACCESSIBILITY_AUDIO_ATTRIBUTES)
    }

    /**
     * Lets a pattern that plays once reach its end although the screen closes: [stop] leaves it
     * alone until the next [play]. A repeating pattern is still stopped, or it would never end.
     */
    fun leavePlaying() {
        leftPlaying = endsByItself
    }

    /** Cancels whatever is currently vibrating. Safe to call when nothing is playing. */
    fun stop() {
        if (leftPlaying) return
        val vibrator = vibrator ?: return
        if (!vibrator.hasVibrator()) return

        vibrator.cancel()
    }

    private companion object {
        /**
         * Marks this vibration as accessibility feedback rather than, say, a ringtone or
         * a game effect. [AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY] is the vibrator
         * counterpart used here; `VibrationAttributes.USAGE_ACCESSIBILITY` would be the
         * more direct equivalent but requires API 33, above this project's target device
         * (API 31), so it is intentionally not used.
         */
        val ACCESSIBILITY_AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
            .build()

        fun obtainVibrator(context: Context): Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
