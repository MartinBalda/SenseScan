package com.sensescan.ui

import android.content.Context
import com.sensescan.feedback.audio.AudioOutputDetector
import com.sensescan.feedback.audio.ToneRenderer
import com.sensescan.feedback.haptics.HapticRenderer
import com.sensescan.guidance.audio.AudioCuePlan
import com.sensescan.guidance.audio.AudioTuning
import com.sensescan.guidance.audio.GlideDirection
import com.sensescan.guidance.audio.SearchSound
import com.sensescan.guidance.audio.planAudioCue
import com.sensescan.guidance.audio.planSearchTone
import com.sensescan.guidance.channels.Channel
import com.sensescan.guidance.channels.GuidanceChannels
import com.sensescan.guidance.cue.GuidanceCue
import com.sensescan.guidance.haptics.HapticDriver
import com.sensescan.guidance.haptics.planHaptics
import com.sensescan.guidance.haptics.quantizeProximity
import com.sensescan.guidance.state.GuidanceState

/** The tone and the vibration of the camera screen, each only while its switch in [channels] is on. */
internal class ScanSignals(private val context: Context) {

    val tone = ToneRenderer()
    val haptics = HapticRenderer(context)

    /** Which feedback channels are on; the screen reads them again whenever it comes back. */
    var channels = GuidanceChannels()

    private val audioOutput = AudioOutputDetector(context)
    private val hapticDriver = HapticDriver()

    /** One tuning for both, so the search ping stays above the range the guidance tone really uses. */
    private val audioTuning = AudioTuning()

    /** Whether the previous frame vibrated, so turning the vibration off stops it once and not on every frame. */
    private var hapticsWasActive = false

    /** The «Sonido grave» search sound's samples, or null for the synthesized «Sonido agudo» ping. */
    private var searchSample: ShortArray? = null
    private var searchSampleSound: SearchSound? = null

    /** The search sound may have been changed in Settings. */
    fun loadSearchSound() {
        val sound = SearchSoundSettingsStore(context).load()
        if (sound == searchSampleSound) return
        searchSampleSound = sound
        searchSample = sound.sampleRes()?.let { loadSearchSample(context, it) }
    }

    /**
     * Nothing in view: a soft sound, above the guidance range, says the scan is running. Silence
     * would sound the same as an app doing nothing, so it is only for who turned the sound off.
     */
    fun search() {
        val sample = searchSample
        when {
            !channels.isEnabled(Channel.SEARCH_PING) -> silenceTone()
            sample != null -> tone.loopSample(sample)
            else -> tone.update(planSearchTone(audioTuning))
        }
    }

    /** A code in view: the tone says where it is. */
    fun guide(cue: GuidanceCue) {
        if (channels.isEnabled(Channel.GUIDANCE_TONES)) {
            tone.update(planAudioCue(cue, audioOutput.currentMode(), audioTuning))
        } else {
            silenceTone()
        }
    }

    fun silenceTone() {
        tone.update(
            AudioCuePlan(
                frequencyHz = SILENT_FREQUENCY_HZ,
                leftGain = 0f,
                rightGain = 0f,
                pulseHz = 0f,
                glide = GlideDirection.NONE,
            ),
        )
    }

    /**
     * Restarts the vibration only when [HapticDriver] says the state or the plan changed.
     *
     * [proximity] is quantised first (see [quantizeProximity]) so a `SIGHTED` pulse
     * period that would otherwise drift by a millisecond every frame settles into a
     * small number of genuinely distinct plans, each of which restarts the pattern
     * exactly once instead of every frame.
     */
    fun vibrate(state: GuidanceState, proximity: Float) {
        if (!channels.isEnabled(Channel.HAPTICS)) {
            // Only on the change from on to off: stopping the vibrator is a binder call, and
            // frames come about 13 times a second. The driver then starts clean when it is back on.
            if (hapticsWasActive) stopVibration()
            return
        }
        hapticsWasActive = true
        val plan = planHaptics(state, quantizeProximity(proximity))
        hapticDriver.next(state, plan)?.let { haptics.play(it) }
    }

    /** The vibration of a code read, outside the frames: a code chosen from several, or a warning. */
    fun vibrateOnce() {
        if (channels.isEnabled(Channel.HAPTICS)) haptics.play(planHaptics(GuidanceState.DECODED, 1f))
    }

    /** A new scan starts: the next frame vibrates afresh. */
    fun resetVibration() {
        hapticDriver.invalidate()
        hapticsWasActive = false
    }

    /** Nothing is heard or felt, but the tone is ready to go on. */
    fun pause() {
        silenceTone()
        stopVibration()
    }

    fun stop() {
        tone.stop()
        stopVibration()
    }

    private fun stopVibration() {
        haptics.stop()
        resetVibration()
    }

    private companion object {
        const val SILENT_FREQUENCY_HZ = 440f
    }
}
