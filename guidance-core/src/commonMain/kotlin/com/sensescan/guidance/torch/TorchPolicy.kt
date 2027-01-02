package com.sensescan.guidance.torch

/** How the user wants the rear flash handled while scanning. */
enum class TorchMode {
    /** Lit only when the frames stay dark. */
    AUTOMATIC,

    /** Lit for the whole scan. */
    ALWAYS_ON,

    /** Never lit by the app. */
    OFF,
}

/**
 * Decides when to light the torch.
 *
 * A blind user has no reason to switch a light on and may not know whether one is on;
 * a dusk run in an unlit room gave twelve minutes of frames with no
 * detection at all. In [TorchMode.AUTOMATIC] the torch is lit once the frames have
 * stayed darker than [darkLuma] for [darkForMillis], so a passing shadow does not light
 * it. It is then left on for the session and never switched off automatically: with the
 * torch lit, the frame shows the torch's light, not whether the room is dark, so there
 * is nothing trustworthy to switch it off on.
 *
 * Once the user toggles the torch by hand, automatic control stops for the session:
 * overriding the user's explicit choice a second later would make the toggle useless.
 *
 * With [lowBattery] true, the app never lights the torch by itself: [startsLit] is false in
 * [TorchMode.ALWAYS_ON], and the darkness rule stays off for the rest of the session. The
 * level is read when the scan starts and again when the rule would fire. The person is told
 * once per session ([takeWithheldNotice]); a manual toggle is never blocked.
 *
 * @param darkLuma mean luma, 0 to 255, below which a frame counts as dark.
 */
class TorchPolicy(
    private val mode: TorchMode,
    private val darkLuma: Int = 50,
    private val darkForMillis: Long = 1_000L,
    private val lowBattery: () -> Boolean = { false },
) {

    init {
        require(darkLuma in 1..255) { "darkLuma must be within 1..255, was $darkLuma" }
        require(darkForMillis >= 0L) { "darkForMillis must not be negative, was $darkForMillis" }
    }

    private var darkSinceMillis: Long? = null
    private var lit = false
    private var userOverride = false

    /** When the light was withheld for a low battery in this session, if it was. */
    private enum class Withheld { NO, AT_START, IN_DARK }

    private var withheldWhen = Withheld.NO
    private val withheld get() = withheldWhen != Withheld.NO
    private var noticeTaken = false

    /**
     * Whether the light was withheld because the darkness rule fired ([TorchMode.AUTOMATIC]),
     * so the notice can say it is dark. [TorchMode.ALWAYS_ON] withholds at the start, before
     * any frame, so it never claims darkness.
     */
    val withheldInDark: Boolean get() = withheldWhen == Withheld.IN_DARK

    /**
     * True while dark frames are counting toward the darkness rule in [TorchMode.AUTOMATIC]: the
     * rule may still fire, and with a low battery that opens the low-battery notice. A screen can
     * hold what it would say over that notice until this clears.
     */
    val darknessPending: Boolean
        get() = mode == TorchMode.AUTOMATIC && !lit && !withheld && !userOverride && darkSinceMillis != null

    /** Whether the torch should be lit as soon as the camera starts. */
    fun startsLit(): Boolean {
        if (mode != TorchMode.ALWAYS_ON) return false
        if (lowBattery()) {
            withheldWhen = Withheld.AT_START
            return false
        }
        return true
    }

    /** Records one frame's brightness and returns true exactly when the torch should be lit now. */
    fun onFrame(meanLuma: Int, nowMillis: Long): Boolean {
        if (mode != TorchMode.AUTOMATIC || lit || withheld || userOverride) return false
        if (meanLuma >= darkLuma) {
            darkSinceMillis = null
            return false
        }
        val since = darkSinceMillis ?: nowMillis.also { darkSinceMillis = it }
        if (nowMillis - since < darkForMillis) return false

        if (lowBattery()) {
            withheldWhen = Withheld.IN_DARK
            return false
        }
        lit = true
        return true
    }

    /** Whether a light was withheld for a low battery that the person has not been told about yet. Consumed once per session. */
    fun takeWithheldNotice(): Boolean {
        val pending = withheld && !noticeTaken
        if (pending) noticeTaken = true
        return pending
    }

    /** The user switched the torch by hand; automatic control stops for this session. */
    fun onUserToggle() {
        userOverride = true
    }

    /** Starts a new session: automatic control resumes and darkness is measured afresh. */
    fun reset() {
        darkSinceMillis = null
        lit = false
        userOverride = false
        withheldWhen = Withheld.NO
        noticeTaken = false
    }
}
