package com.sensescan.guidance.speech

import com.sensescan.guidance.cue.CLOSE_ENOUGH_PROXIMITY
import com.sensescan.guidance.cue.GuidanceCue
import com.sensescan.guidance.state.GuidanceState
import kotlin.math.abs

/** A spoken instruction for moving the phone towards the code. */
enum class VoiceDirection {
    LEFT,
    RIGHT,
    UP,
    DOWN,
    CLOSER,
}

/**
 * One spoken instruction: which way to move the phone, and how to word it.
 *
 * @param namesPhone true for the first instruction of a scan, which is worded as a full
 *   phrase that names the phone ("Move the phone left") so a new user knows it is the
 *   phone that moves; later ones are the short word ("Left").
 */
data class VoiceInstruction(val direction: VoiceDirection, val namesPhone: Boolean)

/**
 * Turns the continuous cue into occasional spoken instructions, for users who prefer
 * words to tones.
 *
 * Speech is slow: a single word takes most of a second, and the user has moved on by
 * the time it ends. So this never narrates continuously. It speaks only while a code is
 * sighted but not yet framed (alignment already has its own "hold still" announcement),
 * corrects the larger error first, asks to come closer only once the code is centred,
 * and keeps quiet for [minGapMillis] after anything is spoken, including the state
 * announcements reported through [onSpeech]. Repeating the same instruction waits for
 * [repeatMillis], so a user still moving the right way is not nagged. The first
 * instruction after [reset] names the phone ([VoiceInstruction.namesPhone]): testers did
 * not know whether to move the phone or the product, nor what "up" meant.
 *
 * Directions describe how to move the phone, and the phone must move towards the code:
 * a code in the right of the frame means "right", one near the top means "up".
 *
 * @param centerDeadZone offset from centre, as a fraction of the half-frame, that counts
 *   as centred on an axis.
 * @param closeEnough proximity at or above which the code is near enough to read.
 */
class VoiceGuide(
    private val centerDeadZone: Float = 0.15f,
    private val closeEnough: Float = CLOSE_ENOUGH_PROXIMITY,
    private val minGapMillis: Long = 1_200L,
    private val repeatMillis: Long = 2_500L,
) {

    init {
        require(centerDeadZone > 0f && centerDeadZone < 1f) { "centerDeadZone must be within (0, 1), was $centerDeadZone" }
        require(closeEnough > 0f && closeEnough <= 1f) { "closeEnough must be within (0, 1], was $closeEnough" }
        require(minGapMillis >= 0L) { "minGapMillis must not be negative, was $minGapMillis" }
        require(repeatMillis >= minGapMillis) {
            "repeatMillis ($repeatMillis) must be at least minGapMillis ($minGapMillis)"
        }
    }

    private var lastSpeechMillis: Long? = null
    private var lastDirection: VoiceDirection? = null
    private var lastDirectionMillis: Long = 0L

    /** Whether an instruction was already spoken in this scan; [reset] starts a new one. */
    private var spokeInScan = false

    /** Set by [suppressCloser], cleared by [onCodeLost] and [reset]. */
    private var closerSuppressed = false

    /** When the full phrase naming the phone was handed to speech, until something cuts it off. */
    private var fullPhraseMillis: Long? = null

    /**
     * Records that something else was just spoken, so instructions hold back. State
     * announcements flush the speech queue, and "Code detected" comes in the same frame as
     * the first instruction, so the full phrase was never heard. One
     * that is cut off within [FULL_PHRASE_MILLIS] is not counted: the next one is full again.
     */
    fun onSpeech(nowMillis: Long) {
        lastSpeechMillis = nowMillis
        val spokenAt = fullPhraseMillis ?: return
        fullPhraseMillis = null
        if (nowMillis - spokenAt < FULL_PHRASE_MILLIS) {
            spokeInScan = false
            lastDirection = null
        }
    }

    /** Forgets everything said, for a new scanning session. */
    fun reset() {
        spokeInScan = false
        fullPhraseMillis = null
        lastSpeechMillis = null
        lastDirection = null
        closerSuppressed = false
    }

    /**
     * Marks that [SpeechEvent.CODE_TOO_CLOSE] was just spoken for the code currently
     * being followed: [onCue] stops asking to come closer until [onCodeLost] or [reset].
     * Being aligned and close but unreadable, then told to come closer anyway, would
     * bounce the user back and forth between the two instructions.
     */
    fun suppressCloser() {
        closerSuppressed = true
    }

    /** The code being followed was lost: a new sighting may ask to come closer again. */
    fun onCodeLost() {
        closerSuppressed = false
    }

    /** Returns the instruction to speak for this frame, or null to stay quiet. */
    fun onCue(state: GuidanceState, cue: GuidanceCue, nowMillis: Long): VoiceInstruction? {
        if (state != GuidanceState.SIGHTED) return null
        val direction = directionFor(cue) ?: return null

        val last = lastSpeechMillis
        if (last != null && nowMillis - last < minGapMillis) return null
        if (direction == lastDirection && nowMillis - lastDirectionMillis < repeatMillis) return null

        lastSpeechMillis = nowMillis
        lastDirection = direction
        lastDirectionMillis = nowMillis
        val namesPhone = !spokeInScan
        spokeInScan = true
        fullPhraseMillis = if (namesPhone) nowMillis else null
        return VoiceInstruction(direction, namesPhone)
    }

    private fun directionFor(cue: GuidanceCue): VoiceDirection? {
        val horizontal = cue.pan
        // Pitch runs 0 at the bottom to 1 at the top; rescale to the same -1..1 as pan.
        val vertical = (cue.pitch - CENTRE) * 2f
        val horizontalOff = abs(horizontal) > centerDeadZone
        val verticalOff = abs(vertical) > centerDeadZone

        return when {
            horizontalOff && (!verticalOff || abs(horizontal) >= abs(vertical)) ->
                if (horizontal > 0f) VoiceDirection.RIGHT else VoiceDirection.LEFT

            verticalOff -> if (vertical > 0f) VoiceDirection.UP else VoiceDirection.DOWN

            cue.proximity < closeEnough && !closerSuppressed -> VoiceDirection.CLOSER

            else -> null
        }
    }

    private companion object {
        const val CENTRE = 0.5f

        /** Roughly how long "Mueve el teléfono a la izquierda" takes to say. */
        const val FULL_PHRASE_MILLIS = 2_500L
    }
}
