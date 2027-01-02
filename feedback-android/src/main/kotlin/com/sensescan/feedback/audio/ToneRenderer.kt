package com.sensescan.feedback.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.sensescan.guidance.audio.AudioChannel
import com.sensescan.guidance.audio.AudioCuePlan
import com.sensescan.guidance.audio.GlideDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Drives an [AudioTrack] from a stream of [AudioCuePlan] updates.
 *
 * The track plays continuously from [start] to [stop]; [update] only swaps which
 * parameters the render thread reads for its next sample, so a stepper change or a
 * live guidance update never restarts playback.
 *
 * Phase continuity is the whole point of this class. The oscillator phase is a single
 * accumulator that advances sample by sample and is never recomputed per buffer or per
 * plan change — recomputing it would reintroduce a discontinuity at every buffer
 * boundary, which is audible as a click on every parameter change. On this project a
 * click reads as a defect in the guidance itself, not as an audio engineering detail.
 *
 * A pulsed cue ([AudioCuePlan.pulseHz] greater than `0f`) is never hard-gated for the
 * same reason: the envelope ramps up and down with a short raised-cosine, not a step.
 *
 * Not thread-safe from the outside beyond [update], [start] and [stop] themselves,
 * which are safe to call from any thread. Everything else is private state read only by
 * the render thread.
 */
class ToneRenderer {

    @Volatile
    private var activePlan: AudioCuePlan = SILENT_PLAN

    @Volatile
    private var running = false

    private var audioTrack: AudioTrack? = null

    /**
     * The channel the tones play on; [AudioChannel.DEFAULT] unless the user chose another.
     * Read when playback starts, so a change takes effect at the next [start].
     */
    @Volatile
    var channel: AudioChannel = AudioChannel.DEFAULT

    /** The attributes the next [start] gives its track: [channel] for a sonification. */
    internal fun audioAttributes(): AudioAttributes = channel.audioAttributes(AudioAttributes.CONTENT_TYPE_SONIFICATION)

    private var renderThread: Thread? = null

    /** Swaps the plan the render thread uses for its next samples. Safe while playing. */
    fun update(plan: AudioCuePlan) {
        loop = null
        activePlan = plan
    }

    /**
     * Loops [samples] (mono, 44.1 kHz, already at the level to play) on both channels in place
     * of the plan, until the next [update]. Passing the same array again keeps its place, so a
     * screen can push it on every frame. Used for the «Grave» search sound. Refuses an empty array.
     */
    fun loopSample(samples: ShortArray) {
        require(samples.isNotEmpty()) { "an empty sample would report a sound while the last plan plays" }
        loop = samples
    }

    @Volatile
    private var loop: ShortArray? = null

    /** Whether a sample from [loopSample] is playing in place of the plan. */
    val isLoopingSample: Boolean get() = loop != null

    /** Whether playback is currently running; lets a screen (and its tests) confirm [stop] took effect. */
    val isRunning: Boolean get() = running

    /** Whether the plan now set makes no sound (both channels at zero gain); lets a screens tests confirm a pause. */
    val isSilent: Boolean get() = loop == null && activePlan.leftGain == 0f && activePlan.rightGain == 0f

    /** Starts continuous playback. Safe to call again while already running; a no-op then. */
    fun start() {
        if (running) return

        val track = buildAudioTrack()
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            return
        }

        audioTrack = track
        running = true
        track.play()

        val thread = Thread(::renderLoop, THREAD_NAME)
        renderThread = thread
        thread.start()
    }

    /** Stops playback, joins the render thread and releases the [AudioTrack]. Safe to call twice. */
    fun stop() {
        if (!running) return
        running = false

        renderThread?.join(THREAD_JOIN_TIMEOUT_MS)
        renderThread = null

        audioTrack?.let { track ->
            track.stop()
            track.flush()
            track.release()
        }
        audioTrack = null
    }

    private fun buildAudioTrack(): AudioTrack {
        val audioFormat = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE_HZ)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()

        val audioAttributes = audioAttributes()

        val minBufferBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferBytes = maxOf(minBufferBytes, RENDER_BUFFER_FRAMES * CHANNEL_COUNT * BYTES_PER_SAMPLE * 4)

        return AudioTrack.Builder()
            .setAudioAttributes(audioAttributes)
            .setAudioFormat(audioFormat)
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    /**
     * Fills and writes buffers back-to-back until [running] is cleared.
     *
     * [phase] is the carrier's running phase in `0f..1f` (a fraction of a full cycle)
     * and [pulsePhase] is the same idea for the pulse envelope. Both persist across
     * buffers and across plan changes: only their *rate* of advance reacts to the
     * active plan, never their position, which is what keeps the waveform continuous.
     */
    private fun renderLoop() {
        val track = audioTrack ?: return
        val buffer = ShortArray(RENDER_BUFFER_FRAMES * CHANNEL_COUNT)

        var phase = 0.0
        var pulsePhase = 0f

        var playingLoop: ShortArray? = null
        var loopPosition = 0

        while (running) {
            val sampleLoop = loop
            if (sampleLoop != null && sampleLoop.isNotEmpty()) {
                if (sampleLoop !== playingLoop) {
                    playingLoop = sampleLoop
                    loopPosition = 0
                }
                for (frame in 0 until RENDER_BUFFER_FRAMES) {
                    val sample = sampleLoop[loopPosition]
                    buffer[frame * CHANNEL_COUNT] = sample
                    buffer[frame * CHANNEL_COUNT + 1] = sample
                    loopPosition = (loopPosition + 1) % sampleLoop.size
                }
                track.write(buffer, 0, buffer.size)
                continue
            }
            playingLoop = null
            val plan = activePlan

            for (frame in 0 until RENDER_BUFFER_FRAMES) {
                val frequencyHz = instantaneousFrequencyHz(plan, pulsePhase)
                val envelope = pulseEnvelope(plan.pulseHz, pulsePhase)
                val carrier = sin(2.0 * PI * phase).toFloat()

                val leftSample = carrier * envelope * plan.leftGain * AMPLITUDE
                val rightSample = carrier * envelope * plan.rightGain * AMPLITUDE

                buffer[frame * CHANNEL_COUNT] = toPcm16(leftSample)
                buffer[frame * CHANNEL_COUNT + 1] = toPcm16(rightSample)

                phase += frequencyHz / SAMPLE_RATE_HZ
                if (phase >= 1.0) phase -= 1.0

                if (plan.pulseHz > 0f) {
                    pulsePhase += plan.pulseHz / SAMPLE_RATE_HZ
                    if (pulsePhase >= 1f) pulsePhase -= 1f
                }
            }

            track.write(buffer, 0, buffer.size)
        }
    }

    /**
     * The oscillator frequency for the current position in the pulse cycle.
     *
     * Outside a glide (continuous tone, or [GlideDirection.NONE]) this is just the
     * plan's base frequency. During a glide it slides linearly in semitone space across
     * the pulse's "on" portion, which is what makes the slide audible as pitch motion
     * rather than a frequency jump.
     */
    private fun instantaneousFrequencyHz(plan: AudioCuePlan, pulsePhase: Float): Float {
        if (plan.pulseHz <= 0f || plan.glide == GlideDirection.NONE) return plan.frequencyHz

        val glideFraction = (pulsePhase / DUTY_CYCLE).coerceIn(0f, 1f)
        val direction = if (plan.glide == GlideDirection.UP) 1f else -1f
        val semitones = glideFraction * GLIDE_SEMITONES * direction
        return plan.frequencyHz * 2f.pow(semitones / 12f)
    }

    /**
     * Amplitude envelope for the current position in the pulse cycle, `0f..1f`.
     *
     * A continuous tone ([AudioCuePlan.pulseHz] `0f`) is always at full envelope.
     * Otherwise the cycle is on for [DUTY_CYCLE] of its period, ramped in and out with a
     * short raised-cosine rather than gated, and silent for the rest.
     */
    private fun pulseEnvelope(pulseHz: Float, pulsePhase: Float): Float {
        if (pulseHz <= 0f) return 1f

        val attackFraction = (ATTACK_SECONDS * pulseHz).coerceIn(0f, DUTY_CYCLE / 2f)
        val releaseFraction = (RELEASE_SECONDS * pulseHz).coerceIn(0f, DUTY_CYCLE / 2f)

        return when {
            pulsePhase < attackFraction -> raisedCosine(pulsePhase / attackFraction)
            pulsePhase < DUTY_CYCLE - releaseFraction -> 1f
            pulsePhase < DUTY_CYCLE -> raisedCosine((DUTY_CYCLE - pulsePhase) / releaseFraction)
            else -> 0f
        }
    }

    private fun raisedCosine(x: Float): Float = 0.5f * (1f - cos(PI.toFloat() * x))

    private fun toPcm16(sample: Float): Short =
        (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()

    private companion object {
        const val THREAD_NAME = "ToneRenderer"
        const val THREAD_JOIN_TIMEOUT_MS = 500L

        const val SAMPLE_RATE_HZ = 44100
        const val CHANNEL_COUNT = 2
        const val BYTES_PER_SAMPLE = 2
        const val RENDER_BUFFER_FRAMES = 1024

        /** Headroom below full scale so gain and envelope rounding never clips. */
        const val AMPLITUDE = 0.85f

        const val ATTACK_SECONDS = 0.008f
        const val RELEASE_SECONDS = 0.008f

        /** Fraction of each pulse period the tone is audible for. */
        const val DUTY_CYCLE = 0.5f

        /** How far a glide slides the tone within a pulse: "roughly a few semitones". */
        const val GLIDE_SEMITONES = 3f

        val SILENT_PLAN = AudioCuePlan(
            frequencyHz = 440f,
            leftGain = 0f,
            rightGain = 0f,
            pulseHz = 0f,
            glide = GlideDirection.NONE,
        )
    }
}
