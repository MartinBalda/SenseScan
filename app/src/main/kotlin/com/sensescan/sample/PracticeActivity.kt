package com.sensescan.sample

import android.content.Context
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import com.sensescan.feedback.audio.AudioOutputDetector
import com.sensescan.feedback.audio.ToneRenderer
import com.sensescan.feedback.haptics.HapticRenderer
import com.sensescan.feedback.speech.SpeechRenderer
import com.sensescan.feedback.speech.SpeechStatus
import com.sensescan.guidance.audio.planAudioCue
import com.sensescan.guidance.cue.GuidanceCue
import com.sensescan.guidance.haptics.HapticSequencer
import com.sensescan.guidance.haptics.planHaptics
import com.sensescan.guidance.speech.SpeechEvent
import com.sensescan.guidance.speech.VoiceDirection
import com.sensescan.guidance.state.GuidanceState
import com.sensescan.ui.SenseScanLanguage
import com.sensescan.ui.SenseScanSettings
import com.sensescan.ui.SenseScanTheme
import com.sensescan.ui.SpeechLanguage
import com.sensescan.ui.SpeechSettingsStore
import com.sensescan.ui.applySystemBarInsets
import com.sensescan.ui.focusHeadingOnFirstEntry
import kotlin.math.roundToInt

/**
 * TalkBack-first practice screen for the guidance sensory mapping (moved off the home
 * screen by H2; behaviour unchanged, apart from the tone stopping on pause, H1).
 *
 * The speech status line lives here, where the voice is actually used, and keeps its
 * quiet start (see [isQuietSpeechStart]): opening this screen never announces "speech
 * ready" by itself, only a real problem or a return after a language change does.
 *
 * This is not a scan screen. It lets the tester evaluate the whole [GuidanceCue] to
 * [com.sensescan.guidance.audio.AudioCuePlan] mapping — including the mono encoding —
 * with one Play/Stop toggle per tone position and a distance stepper, without a camera or ML Kit involved. That
 * is the fastest way to find out whether the design works, because its users are blind
 * and their judgement of how the guidance *feels* is the actual acceptance criterion.
 *
 * Every control here is reachable and nameable by TalkBack: action-describing text
 * instead of icons (the device report moved to About), and a live announcement any
 * time a stepper value changes so the tester hears the change without hunting for a
 * label.
 */
class PracticeActivity : AppCompatActivity() {

    private lateinit var audioOutputDetector: AudioOutputDetector
    internal lateinit var toneRenderer: ToneRenderer

    private lateinit var hapticRenderer: HapticRenderer
    private lateinit var speechRenderer: SpeechRenderer
    private lateinit var speechSettingsStore: SpeechSettingsStore

    private lateinit var proximityLabel: TextView
    private lateinit var stateLabel: TextView
    private lateinit var speechStatusText: TextView

    /** The one tone button currently playing, or null. Only one tone plays at a time. */
    private var activeToneButton: ToneButton? = null

    private var currentPan = 0f
    private var currentPitch = 0.5f
    private var currentProximity = 0.5f
    private var isPlaying = false

    /** A tone position button, with the pan and pitch it plays and its readable position name. */
    private class ToneButton(val button: Button, val positionName: String, val pan: Float, val pitch: Float)

    /**
     * Whether this instance's speech-status announcements should start quiet -- see
     * [isQuietSpeechStart] and [onSpeechStatusChanged]. Computed once in [onCreate] from
     * [savedInstanceState] and never changes afterwards; degraded per call by
     * [hasResolvedSpeechStatusOnce] instead, since a later status change is always worth
     * announcing even within an otherwise quiet instance.
     */
    private var isQuietSpeechStart = true

    /**
     * Set once [onSpeechStatusChanged] has processed a real ([SpeechStatus.READY] or
     * [SpeechStatus.UNAVAILABLE]) status for this instance. [SpeechStatus.INITIALIZING]
     * never sets it -- it is the transient placeholder reported synchronously in
     * [onCreate], not "the first status" a quiet start is about.
     */
    private var hasResolvedSpeechStatusOnce = false

    /** The pattern currently looping, so a proximity change can re-play it at the new rate. */
    private var activePattern: GuidanceState? = null

    /** Adds a short pause when switching to a different state's pattern, so each is felt as distinct. */
    private val hapticSequencer = HapticSequencer()

    /** The [SenseScanLanguage] choice [attachBaseContext] resolved this instance with --
     * see [SenseScanLanguage.isStale]'s KDoc for why [onResume] compares against this
     * rather than any locale. */
    private var appliedLanguage: SenseScanLanguage = SenseScanLanguage.SYSTEM

    /** The [SenseScanTheme] choice [onCreate] applied; [onResume] compares against it. */
    private var appliedTheme: SenseScanTheme = SenseScanTheme.SYSTEM

    /**
     * The sample app opts this screen in to SenseScan's language choice through
     * this public `:ui-android` entry point, exactly as every `:ui-android` screen does
     * -- see [ChannelSettingsActivity.attachBaseContext]'s KDoc. Not required of a host
     * app; the sample app does it so the tester sees the whole app change language.
     */
    override fun attachBaseContext(newBase: Context) {
        val applied = SenseScanLanguage.wrapAndRemember(newBase)
        appliedLanguage = applied.choice
        super.attachBaseContext(applied.context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Opts this screen in to SenseScan's theme choice (this activity only, never the app).
        appliedTheme = SenseScanTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_practice)
        applySystemBarInsets()
        // The window title is what TalkBack announces when this screen opens. Set in code,
        // not left to the manifest label, so it follows SenseScan's language, not the phone's.
        title = getString(R.string.practice_title)

        // The visible screen title, exposed to TalkBack as a heading --
        // the default action bar title cannot carry accessibilityHeading, so this
        // Toolbar's own title is disabled and practiceTitleHeading (a plain TextView)
        // carries it instead, the same pattern ChannelSettingsActivity already uses.
        val toolbar: Toolbar = findViewById(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        labelUpArrow()
        val practiceTitleHeading: TextView = findViewById(R.id.practiceTitleHeading)
        ViewCompat.setAccessibilityHeading(practiceTitleHeading, true)
        focusHeadingOnFirstEntry(practiceTitleHeading, savedInstanceState)

        audioOutputDetector = AudioOutputDetector(applicationContext)
        toneRenderer = ToneRenderer()
        hapticRenderer = HapticRenderer(applicationContext)
        speechRenderer = SpeechRenderer(applicationContext, SpeechLanguage.localeFor(this)) { status ->
            onSpeechStatusChanged(status)
        }
        speechSettingsStore = SpeechSettingsStore(applicationContext)

        proximityLabel = findViewById(R.id.proximityLabel)
        stateLabel = findViewById(R.id.stateLabel)
        speechStatusText = findViewById(R.id.speechStatusText)
        buildToneButtons()

        findViewById<Button>(R.id.moveCloserButton).setOnClickListener { setProximity(currentProximity + STEP) }
        findViewById<Button>(R.id.moveFartherButton).setOnClickListener { setProximity(currentProximity - STEP) }
        findViewById<Button>(R.id.stateSearchingButton).setOnClickListener { playAndAnnounce(GuidanceState.SEARCHING) }
        findViewById<Button>(R.id.stateSightedButton).setOnClickListener { playAndAnnounce(GuidanceState.SIGHTED) }
        findViewById<Button>(R.id.stateAlignedButton).setOnClickListener { playAndAnnounce(GuidanceState.ALIGNED) }
        findViewById<Button>(R.id.stateDecodedButton).setOnClickListener { playAndAnnounce(GuidanceState.DECODED) }
        findViewById<Button>(R.id.stopVibrationButton).setOnClickListener { stopPattern() }

        // These four buttons trigger a SpeechEvent directly, as a user action, so the
        // tester can hear each announcement on demand. In the real scan flow speech is
        // driven by SpeechAnnouncer reacting to guidance state changes, not by button
        // presses — pressing a button here also makes TalkBack speak the button's own
        // label, which is expected on this tuning screen but would not happen that way
        // during an actual scan.
        findViewById<Button>(R.id.speakSightedButton).setOnClickListener { speechRenderer.speak(SpeechEvent.CODE_SIGHTED) }
        findViewById<Button>(R.id.speakAlignedButton).setOnClickListener { speechRenderer.speak(SpeechEvent.CODE_ALIGNED) }
        findViewById<Button>(R.id.speakDecodedButton).setOnClickListener { speechRenderer.speak(SpeechEvent.CODE_DECODED) }
        findViewById<Button>(R.id.speakLostButton).setOnClickListener { speechRenderer.speak(SpeechEvent.CODE_LOST) }

        // H9: the live guidance's own direction phrases through the same renderer calls,
        // plus the too-close warning it speaks when the code fills the frame.
        findViewById<Button>(R.id.speakDirectionLeftButton).setOnClickListener { speechRenderer.speakDirection(VoiceDirection.LEFT) }
        findViewById<Button>(R.id.speakDirectionRightButton).setOnClickListener { speechRenderer.speakDirection(VoiceDirection.RIGHT) }
        findViewById<Button>(R.id.speakDirectionUpButton).setOnClickListener { speechRenderer.speakDirection(VoiceDirection.UP) }
        findViewById<Button>(R.id.speakDirectionDownButton).setOnClickListener { speechRenderer.speakDirection(VoiceDirection.DOWN) }
        findViewById<Button>(R.id.speakDirectionCloserButton).setOnClickListener { speechRenderer.speakDirection(VoiceDirection.CLOSER) }
        findViewById<Button>(R.id.speakTooCloseButton).setOnClickListener { speechRenderer.speak(SpeechEvent.CODE_TOO_CLOSE) }

        // Rotation recreates this Activity. currentProximity and the selected haptic
        // pattern are restored before the labels below are first rendered, so the tester
        // does not lose their tuning position on a rotation.
        if (savedInstanceState != null) {
            currentProximity = savedInstanceState.getFloat(STATE_PROXIMITY, currentProximity)
            activePattern = savedInstanceState.getString(STATE_ACTIVE_PATTERN)
                ?.let { name -> runCatching { GuidanceState.valueOf(name) }.getOrNull() }
        }

        // Tells a plain rotation (same SenseScan locale) apart from a recreation caused by
        // a language change (see attachBaseContext's KDoc and ChannelSettingsActivity) --
        // both go through this same savedInstanceState path. See isQuietSpeechStart's KDoc.
        isQuietSpeechStart = isQuietSpeechStart(
            hasSavedState = savedInstanceState != null,
            savedLocaleTag = savedInstanceState?.getString(STATE_LOCALE),
            currentLocaleTag = resources.configuration.locales[0].toLanguageTag(),
        )

        renderProximityLabel()
        // The haptic pattern selection is restored above so a later proximity change
        // still follows it (see setProximity), but the motor itself is not restarted
        // here: onPause already stopped it deliberately -- "leaving the screen must not
        // leave the phone buzzing" applies to a rotation's pause too.
        renderStateLabel(activePattern)
        onSpeechStatusChanged(speechRenderer.status)
        // The tone is not restored: onPause stops it (H1), rotation included, so a
        // recreated screen starts with "Play tone" and silence, like the vibration motor.
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putFloat(STATE_PROXIMITY, currentProximity)
        outState.putString(STATE_ACTIVE_PATTERN, activePattern?.name)

        // Read back by the next instance's isQuietSpeechStart check -- see its KDoc.
        outState.putString(STATE_LOCALE, resources.configuration.locales[0].toLanguageTag())
    }

    /** Applies the tester's chosen voice, rate and volume, same as the live guidance screen. */
    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    override fun onResume() {
        super.onResume()
        // The language may have been changed in the settings screen while this one
        // sat in the back stack; its resources and voice were built for the old one.
        if (SenseScanLanguage.isStale(appliedLanguage, this) || SenseScanTheme.isStale(appliedTheme, this)) {
            recreate()
            return
        }
        speechRenderer.apply(speechSettingsStore.load())
        // «Canal de audio» may have been changed in Configuración: the voice takes it at
        // once, the tone at its next start.
        val audioChannel = SenseScanSettings(this).audioChannel
        speechRenderer.setChannel(audioChannel)
        toneRenderer.channel = audioChannel
    }

    /** Leaving the screen must not leave the phone buzzing — or talking — in the user's pocket. */
    override fun onPause() {
        stopTone()
        hapticRenderer.stop()
        hapticSequencer.reset()
        speechRenderer.stop()
        // The pattern stopped with the haptics, so the distance stepper must start over.
        activePattern = null
        renderStateLabel(null)
        super.onPause()
    }

    override fun onDestroy() {
        toneRenderer.stop()
        hapticRenderer.stop()
        hapticSequencer.reset()
        speechRenderer.shutdown()
        super.onDestroy()
    }

    /**
     * Reports speech readiness and locale fit as text, since a tester relying on
     * TalkBack cannot see a silently-failed TTS engine any other way. Called once from
     * [onCreate] with whatever status is already known, and again whenever
     * [SpeechRenderer]'s async initialisation resolves.
     *
     * The on-screen text is always updated, but the announcement is gated by
     * [shouldAnnounceSpeechStatus]: a fresh launch or a same-locale rotation
     * ([isQuietSpeechStart]) must not announce "ready in your language" the instant the
     * screen appears -- that was the original complaint -- while a genuine
     * problem (engine unavailable, or ready in an unsupported language) and a return from
     * the settings screen after a language change still speak, and a later status change
     * within this same instance ([hasResolvedSpeechStatusOnce]) always does too.
     */
    private fun onSpeechStatusChanged(status: SpeechStatus) {
        if (isFinishing || isDestroyed) return
        val text = when (status) {
            SpeechStatus.INITIALIZING -> getString(R.string.speech_status_initializing)

            SpeechStatus.READY -> if (speechRenderer.languageSupported) {
                getString(R.string.speech_status_ready_language_supported)
            } else {
                getString(R.string.speech_status_ready_language_unsupported)
            }

            SpeechStatus.UNAVAILABLE -> getString(R.string.speech_status_unavailable)
        }
        speechStatusText.text = text

        val isQuiet = isQuietSpeechStart && !hasResolvedSpeechStatusOnce
        if (status != SpeechStatus.INITIALIZING) {
            hasResolvedSpeechStatusOnce = true
        }
        if (shouldAnnounceSpeechStatus(status, speechRenderer.languageSupported, isQuiet)) {
            speechStatusText.announceForAccessibility(text)
        }
    }

    /**
     * Proximity drives the haptic pulse rate rather than the tone, so changing it
     * re-plays the current pattern. That is how the tester judges whether the range of
     * rates is actually distinguishable on this motor.
     */
    private fun setProximity(newProximity: Float) {
        currentProximity = newProximity.coerceIn(PROXIMITY_MIN, PROXIMITY_MAX)
        val proximity = renderProximityLabel()
        // H9: with no pattern running, the distance stepper starts "searching" so it is felt.
        // One announcement for both, so the second never cuts off the first.
        val pattern = playPattern(activePattern ?: GuidanceState.SEARCHING)
        proximityLabel.announceForAccessibility("$proximity. $pattern")
    }

    private fun renderProximityLabel(): String {
        val text = getString(R.string.proximity_label, proximityDescriptor(currentProximity))
        proximityLabel.text = text
        return text
    }

    private fun proximityDescriptor(proximity: Float): String {
        val descriptors = resources.getStringArray(R.array.proximity_descriptors)
        val index = ((proximity / STEP).roundToInt()).coerceIn(0, descriptors.size - 1)
        return descriptors[index]
    }

    private fun playAndAnnounce(state: GuidanceState) {
        stateLabel.announceForAccessibility(playPattern(state))
    }

    /** Starts the pattern and returns the text describing it; the caller announces it. */
    private fun playPattern(state: GuidanceState): String {
        if (!hapticRenderer.isAvailable) {
            stateLabel.text = getString(R.string.vibration_unavailable)
            return getString(R.string.vibration_unavailable)
        }
        activePattern = state
        hapticRenderer.play(hapticSequencer.next(state, planHaptics(state, currentProximity)))
        return renderStateLabel(state)
    }

    private fun stopPattern() {
        hapticRenderer.stop()
        hapticSequencer.reset()
        activePattern = null
        val announcement = renderStateLabel(null)
        stateLabel.announceForAccessibility(announcement)
    }

    private fun renderStateLabel(state: GuidanceState?): String {
        val name = when (state) {
            null -> getString(R.string.state_none)
            GuidanceState.SEARCHING -> getString(R.string.state_searching)
            GuidanceState.SIGHTED -> getString(R.string.state_sighted)
            GuidanceState.ALIGNED -> getString(R.string.state_aligned)
            GuidanceState.DECODED -> getString(R.string.state_decoded)
        }
        val text = getString(R.string.state_label, name)
        stateLabel.text = text
        return text
    }

    /**
     * One toggle button per tone position (nine left-to-right, five top-to-bottom), so
     * a button's label says what pressing it does next and a second press stops the tone
     * where the tester is, instead of stepping to another position. Each button plays its
     * position with the other axis centred, so every tone is self-contained.
     */
    private fun buildToneButtons() {
        val panNames = resources.getStringArray(R.array.pan_descriptors)
        addToneButtons(
            R.id.panToneButtons,
            panNames.indices.map { index ->
                Triple(panNames[index], PAN_MIN + index * STEP, PITCH_CENTER)
            }
        )
        val pitchNames = resources.getStringArray(R.array.pitch_descriptors)
        addToneButtons(
            R.id.pitchToneButtons,
            pitchNames.indices.reversed().map { index ->
                Triple(pitchNames[index], PAN_CENTER, PITCH_MIN + index * STEP)
            }
        )
    }

    private fun addToneButtons(containerId: Int, tones: List<Triple<String, Float, Float>>) {
        val container: LinearLayout = findViewById(containerId)
        val spacing = (REPORT_LINE_SPACING_DP * resources.displayMetrics.density).roundToInt()
        tones.forEach { (name, pan, pitch) ->
            val button = Button(this).apply {
                minWidth = (MIN_TOUCH_TARGET_DP * resources.displayMetrics.density).roundToInt()
                minHeight = minWidth
            }
            val tone = ToneButton(button, name, pan, pitch)
            renderToneButton(tone, playing = false)
            button.setOnClickListener { toggleTone(tone) }
            val params = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = spacing }
            container.addView(button, params)
        }
    }

    private fun renderToneButton(tone: ToneButton, playing: Boolean) {
        tone.button.text = getString(
            if (playing) R.string.stop_tone_position else R.string.play_tone_position,
            tone.positionName,
        )
    }

    /** Presses on the playing button stop it; any other press moves the single tone there. */
    private fun toggleTone(tone: ToneButton) {
        if (activeToneButton === tone) {
            stopTone()
            tone.button.announceForAccessibility(getString(R.string.tone_stopped_announcement))
            return
        }
        stopTone()
        currentPan = tone.pan
        currentPitch = tone.pitch
        activeToneButton = tone
        startTone()
        renderToneButton(tone, playing = true)
        tone.button.announceForAccessibility(getString(R.string.tone_playing_announcement, tone.positionName))
    }

    private fun startTone() {
        isPlaying = true
        toneRenderer.start()
        pushPlanIfPlaying()
    }

    /**
     * Stops the practice tone and resets the playing button to "Play tone: ...". Also called
     * from [onPause]: the tone used to keep playing after this screen was left, straight into
     * live scanning, on top of the search tones. Clearing [isPlaying] here means a rotation
     * (whose pause also lands here) restores the screen silent, like haptics.
     */
    private fun stopTone() {
        isPlaying = false
        toneRenderer.stop()
        activeToneButton?.let { renderToneButton(it, playing = false) }
        activeToneButton = null
    }

    /** Pushes the current stepper values to the renderer, re-reading the live output mode. */
    private fun pushPlanIfPlaying() {
        if (!isPlaying) return
        val cue = GuidanceCue(pan = currentPan, pitch = currentPitch, proximity = 0f)
        val plan = planAudioCue(cue, audioOutputDetector.currentMode())
        toneRenderer.update(plan)
    }

    private companion object {
        const val REPORT_LINE_SPACING_DP = 8
        const val STEP = 0.25f
        const val PAN_MIN = -1f
        const val PITCH_MIN = 0f
        const val PAN_CENTER = 0f
        const val PITCH_CENTER = 0.5f
        const val MIN_TOUCH_TARGET_DP = 48
        const val PROXIMITY_MIN = 0f
        const val PROXIMITY_MAX = 1f

        const val STATE_PROXIMITY = "currentProximity"
        const val STATE_ACTIVE_PATTERN = "activePattern"

        const val STATE_LOCALE = "speechStatusLocale"
    }
}
