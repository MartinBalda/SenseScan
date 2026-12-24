package com.sensescan.guidance.speech

import kotlin.math.roundToInt

/**
 * How the app's own voice speaks: which installed voice, how fast and how loud.
 *
 * Rate runs from normal speed up to five times, in quarter steps, as requested by the
 * tester: screen-reader users commonly listen well above normal speed, and nobody asked
 * for slower than normal. Quarter steps keep the whole range within sixteen presses
 * while staying fine around the commonly used 1.5x to 2.5x. The engine may cap the rate
 * below 5x; the spoken sample is how the user finds that out.
 *
 * Rate and volume are held as whole hundredths and tenths, so repeated steps land exactly
 * on 1.25 rather than drifting as accumulated floating-point additions do, which a screen
 * reader would then read aloud.
 *
 * Volume has a floor above zero. Speech carries the decoded content, so a silent voice
 * would turn every successful scan into no result at all; switching speech off is a
 * different decision from turning it down. The volume is relative to the accessibility
 * stream the speech plays on, so it can make the app quieter than TalkBack but never
 * louder than that stream allows.
 *
 * @param voiceName an installed voice's name, or null for the engine's default voice.
 * @param voiceEngine the package of the text-to-speech engine [voiceName] belongs to, or
 * null for the system's default engine. Settings stored before engines could be chosen
 * have none, so their voice keeps coming from the default engine.
 */
data class SpeechSettings(
    val voiceName: String? = null,
    val rateHundredths: Int = MIN_RATE_HUNDREDTHS,
    val volumeTenths: Int = MAX_VOLUME_TENTHS,
    val voiceEngine: String? = null,
) {
    init {
        require(rateHundredths in MIN_RATE_HUNDREDTHS..MAX_RATE_HUNDREDTHS) {
            "rateHundredths must be within $MIN_RATE_HUNDREDTHS..$MAX_RATE_HUNDREDTHS, was $rateHundredths"
        }
        require((rateHundredths - MIN_RATE_HUNDREDTHS) % RATE_STEP_HUNDREDTHS == 0) {
            "rateHundredths must fall on a $RATE_STEP_HUNDREDTHS step, was $rateHundredths"
        }
        require(volumeTenths in MIN_VOLUME_TENTHS..MAX_VOLUME_TENTHS) {
            "volumeTenths must be within $MIN_VOLUME_TENTHS..$MAX_VOLUME_TENTHS, was $volumeTenths"
        }
    }

    /** Speech rate as a multiplier, where 1.0 is the engine's normal rate. */
    val rate: Float get() = rateHundredths / HUNDREDTHS

    /** Speech volume from the floor up to 1.0, full volume of the accessibility stream. */
    val volume: Float get() = volumeTenths / TENTHS

    fun faster(): SpeechSettings =
        copy(rateHundredths = (rateHundredths + RATE_STEP_HUNDREDTHS).coerceAtMost(MAX_RATE_HUNDREDTHS))

    fun slower(): SpeechSettings =
        copy(rateHundredths = (rateHundredths - RATE_STEP_HUNDREDTHS).coerceAtLeast(MIN_RATE_HUNDREDTHS))

    fun louder(): SpeechSettings = copy(volumeTenths = (volumeTenths + 1).coerceAtMost(MAX_VOLUME_TENTHS))

    fun quieter(): SpeechSettings = copy(volumeTenths = (volumeTenths - 1).coerceAtLeast(MIN_VOLUME_TENTHS))

    /**
     * Chooses voice [name] of [engine] (null: the default engine). A null [name] is the
     * system default voice, which always comes from the default engine.
     */
    fun withVoice(name: String?, engine: String? = null): SpeechSettings =
        copy(voiceName = name, voiceEngine = if (name == null) null else engine)

    companion object {
        const val MIN_RATE_HUNDREDTHS = 100
        const val MAX_RATE_HUNDREDTHS = 500
        const val RATE_STEP_HUNDREDTHS = 25
        const val MIN_VOLUME_TENTHS = 3
        const val MAX_VOLUME_TENTHS = 10

        private const val HUNDREDTHS = 100f
        private const val TENTHS = 10f

        /**
         * Rebuilds settings from storage, clamping out-of-range values and snapping the
         * rate to the nearest step instead of rejecting them, so a corrupted or older
         * preference file cannot stop speech.
         */
        fun fromStored(
            voiceName: String?,
            rateHundredths: Int,
            volumeTenths: Int,
            voiceEngine: String? = null,
        ): SpeechSettings {
            val clampedRate = rateHundredths.coerceIn(MIN_RATE_HUNDREDTHS, MAX_RATE_HUNDREDTHS)
            val steps = ((clampedRate - MIN_RATE_HUNDREDTHS) / RATE_STEP_HUNDREDTHS.toFloat()).roundToInt()
            return SpeechSettings(
                voiceName = voiceName,
                rateHundredths = MIN_RATE_HUNDREDTHS + steps * RATE_STEP_HUNDREDTHS,
                volumeTenths = volumeTenths.coerceIn(MIN_VOLUME_TENTHS, MAX_VOLUME_TENTHS),
                voiceEngine = voiceEngine,
            )
        }
    }
}
