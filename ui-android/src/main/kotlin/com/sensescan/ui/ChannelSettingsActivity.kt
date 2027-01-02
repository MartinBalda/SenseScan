package com.sensescan.ui

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CompoundButton
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import com.sensescan.feedback.haptics.HapticRenderer
import com.sensescan.feedback.haptics.SystemVibrationState
import com.sensescan.feedback.haptics.VibrationSettingsProbe
import com.sensescan.feedback.speech.EngineVoice
import com.sensescan.feedback.speech.SpeechRenderer
import com.sensescan.feedback.speech.SpeechStatus
import com.sensescan.feedback.speech.speaksLanguageOf
import com.sensescan.guidance.audio.AudioChannel
import com.sensescan.guidance.audio.SearchSound
import com.sensescan.guidance.channels.Channel
import com.sensescan.guidance.channels.GuidanceChannels
import com.sensescan.guidance.haptics.planHaptics
import com.sensescan.guidance.speech.SpeechSettings
import com.sensescan.guidance.state.GuidanceState
import com.sensescan.guidance.torch.TorchMode
import com.sensescan.guidance.wording.LookupKeys
import com.sensescan.guidance.wording.NoticeKeys
import kotlin.math.roundToInt

/**
 * "Settings" (once "Sound and vibration"): four
 * independent switches over [GuidanceChannels],
 * persisted through [ChannelSettingsStore]; a "Torch" section choosing a
 * [TorchMode], persisted through [TorchSettingsStore]; and a "Voice" section
 * over [SpeechSettings], persisted through [SpeechSettingsStore].
 *
 * A channel toggle that would leave the user with no guidance at all (guidance tones,
 * vibration and voice guidance all off) is refused by [GuidanceChannels.with]. When
 * that happens the switch is reverted to its previous state and the refusal is
 * explained with [android.view.View.announceForAccessibility]; this screen has no
 * competing speech of its own outside the voice section, unlike the live guidance
 * screen, so a direct announcement is appropriate here.
 *
 * Below the vibration switch, [vibrationWarningText] warns when vibration is on
 * but [VibrationSettingsProbe] reports the system's notification vibration setting
 * off — re-checked in [onResume], since the user can go set it from system Settings
 * and come back. The probe is best-effort on an undocumented vendor setting, so a
 * "Test vibration" button next to it always lets the user check by feel regardless of
 * what the probe says.
 *
 * The switches are the platform [Switch], not AppCompat's `SwitchCompat`: with
 * `SwitchCompat` the tester heard TalkBack announce the opposite of each switch's state
 * on the A21s.
 *
 * [torchRadioGroup] carries [torchSectionHeading]'s text as its own `contentDescription`
 * (WCAG 1.3.1), tying the group's purpose to its heading programmatically rather
 * than relying on the two views merely sitting next to each other visually. This is not
 * a duplicate reading of the heading: a plain `RadioGroup` is not itself a clickable or
 * otherwise actionable view, so it gets no swipe stop of its own the way the heading
 * [TextView] or a [Button] does; the description instead becomes the group's
 * accessible name, which TalkBack reports as context together with whichever radio
 * button receives focus first, the way a form field's group label is announced once for
 * the group rather than repeated by every field in it. Unverified on the device (see
 * T12's "needs a device check" items) -- this is TalkBack's documented grouping
 * behaviour for a described, non-actionable container, not something this change could
 * confirm without the tester.
 *
 * The screen's title is no longer the default action bar title, which cannot be marked
 * as an accessibility heading. It now owns a [Toolbar] with an up button (its own
 * [SpeechRenderer] is unrelated to that navigation) and a title [TextView] marked as a
 * heading via [ViewCompat.setAccessibilityHeading]. TalkBack still announces the window
 * title (from this activity's `android:label`) once on entry and focuses the up button;
 * the in-layout heading is only reached by swiping or heading navigation from there, so
 * it is not read a second time on entry the way an earlier in-layout duplicate was.
 *
 * Public: moved into `:ui-android`, launchable by Intent. The host app's own
 * tuning screen (`MainActivity` in `:app`) launches this screen directly, the
 * same way [ScanActivity] does, so it cannot be `internal`.
 */
@Suppress("UseSwitchCompatOrMaterialCode")
class ChannelSettingsActivity : AppCompatActivity() {

    private lateinit var store: ChannelSettingsStore
    private lateinit var channels: GuidanceChannels

    private lateinit var torchSettingsStore: TorchSettingsStore
    private lateinit var audioChannelSettingsStore: AudioChannelSettingsStore
    private val searchSoundStore by lazy { SearchSoundSettingsStore(applicationContext) }

    /** Plays a search sound for «Escuchar sonido»; stopped by [stopSearchSoundPreview]. */
    private val searchSoundPreview = com.sensescan.feedback.audio.ToneRenderer()
    private val stopSearchSoundPreview = Runnable { searchSoundPreview.stop() }
    private lateinit var torchRadioGroup: RadioGroup

    private lateinit var languageSettingsStore: LanguageSettingsStore
    private lateinit var languageRadioGroup: RadioGroup
    private lateinit var themeSettingsStore: ThemeSettingsStore
    private lateinit var themeRadioGroup: RadioGroup

    private lateinit var lookupSettingsStore: LookupSettingsStore
    private lateinit var lookupSwitch: Switch

    private lateinit var speechSettingsStore: SpeechSettingsStore
    private lateinit var speechSettings: SpeechSettings
    private lateinit var speechRenderer: SpeechRenderer

    private lateinit var vibrationSettingsProbe: VibrationSettingsProbe
    private lateinit var hapticRenderer: HapticRenderer
    private lateinit var vibrationWarningText: TextView

    private lateinit var voiceButton: Button
    private lateinit var rateValueText: TextView
    private lateinit var volumeValueText: TextView

    /** The voice-choice dialog outlives its Activity across a rotation unless
     * dismissed in [onDestroy] -- rotation recreates the Activity but not the dialog's
     * window token, which would otherwise leak. Re-showing it after rotation is not
     * required. */
    private var voiceDialog: AlertDialog? = null

    /** Every installed engine's voices, once [SpeechRenderer.loadAllVoices] has answered. */
    private var allVoices: List<EngineVoice>? = null
    private var loadingVoices = false

    /** Set when a preview's sample is due while the renderer is not ready: it plays once ready. */
    private var sampleWhenReady = false
    private val previewHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /** The accessibility focus [focusForScreenReader] has not given yet. */
    private var pendingFocus: Runnable? = null

    /** When the voice was tapped; the pending sample's waits count from it. */
    private var sampleTappedAt = 0L
    private var quietChecks = 0
    private var heardScreenReader = false

    /** Whether media speech has been playing without a break since the tap. */
    private var mediaSpeechAtTap = false

    /** How long the screen reader has to start speaking after this tap. */
    private var startWait = SCREEN_READER_START_WAIT_MS

    /** The search sound marked last; it plays in place of the voice sample once the wait ends. */
    private var pendingSearchSound: SearchSound? = null
    private val pendingSample: Runnable = Runnable {
        if (waitForScreenReader()) return@Runnable
        val sound = pendingSearchSound
        if (sound != null) {
            pendingSearchSound = null
            listenToSearchSound(sound)
        } else if (!speechRenderer.isReady) {
            // The renderer is (still) restarting on the voice's engine; speaking now would be
            // dropped, so the sample waits for it (onSpeechStatusChanged).
            sampleWhenReady = true
        } else {
            speechRenderer.speakSample()
        }
    }

    /** Set when opened for the lookup shortcut; consumed by [onWindowFocusChanged]. */
    private var pendingLookupFocus = false

    /**
     * Every `:ui-android` screen that shows text resolves SenseScan's own chosen
     * language through [SenseScanLanguage.wrap] here, rather than the host app's own
     * locale -- see [SenseScanLanguage]'s KDoc for why this is not Android's per-app
     * language mechanism.
     */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(SenseScanLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        SenseScanTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channel_settings)
        applySystemBarInsets()
        title = getString(R.string.sensescan_channel_settings_title)

        // The toolbar's own title is off (the heading below carries the visible title and can be
        // marked as an accessibility heading) and the up arrow is labelled with this library's
        // own words, so AppCompat's default ("Desplazarse hacia arriba") never wins.
        installUpToolbar()

        val toolbarHeading: TextView = findViewById(R.id.toolbarHeading)
        ViewCompat.setAccessibilityHeading(toolbarHeading, true)

        val guidanceSectionHeading: TextView = findViewById(R.id.guidanceSectionHeading)
        ViewCompat.setAccessibilityHeading(guidanceSectionHeading, true)
        ViewCompat.setAccessibilityHeading(findViewById<TextView>(R.id.searchSoundHeading), true)

        val torchSectionHeading: TextView = findViewById(R.id.torchSectionHeading)
        ViewCompat.setAccessibilityHeading(torchSectionHeading, true)

        val voiceSectionHeading: TextView = findViewById(R.id.voiceSectionHeading)
        ViewCompat.setAccessibilityHeading(voiceSectionHeading, true)

        ViewCompat.setAccessibilityHeading(findViewById<TextView>(R.id.audioChannelSectionHeading), true)

        val languageSectionHeading: TextView = findViewById(R.id.languageSectionHeading)
        ViewCompat.setAccessibilityHeading(languageSectionHeading, true)
        val themeSectionHeading: TextView = findViewById(R.id.themeSectionHeading)
        ViewCompat.setAccessibilityHeading(themeSectionHeading, true)

        val lookupSectionHeading: TextView = findViewById(R.id.lookupSectionHeading)
        ViewCompat.setAccessibilityHeading(lookupSectionHeading, true)

        ViewCompat.setAccessibilityHeading(findViewById<TextView>(R.id.resultSectionHeading), true)
        val detailsReadingStore = DetailsReadingStore(applicationContext)
        findViewById<Switch>(R.id.readDetailsSwitch).apply {
            isChecked = detailsReadingStore.isEnabled()
            setOnCheckedChangeListener { _, checked -> detailsReadingStore.setEnabled(checked) }
        }

        store = ChannelSettingsStore(applicationContext)
        channels = store.load()

        bindSwitch(findViewById(R.id.guidanceTonesSwitch), Channel.GUIDANCE_TONES)
        bindSearchSoundRadioGroup()
        bindSwitch(findViewById(R.id.vibrationSwitch), Channel.HAPTICS)
        bindSwitch(findViewById(R.id.voiceGuidanceSwitch), Channel.VOICE_GUIDANCE)

        vibrationSettingsProbe = VibrationSettingsProbe(applicationContext)
        hapticRenderer = HapticRenderer(applicationContext)
        vibrationWarningText = findViewById(R.id.vibrationWarningText)
        updateVibrationWarning()
        findViewById<Button>(R.id.testVibrationButton).setOnClickListener {
            hapticRenderer.play(planHaptics(GuidanceState.DECODED, DECODED_TEST_PROXIMITY))
        }

        torchSettingsStore = TorchSettingsStore(applicationContext)
        torchRadioGroup = findViewById(R.id.torchRadioGroup)
        bindTorchRadioGroup()

        speechSettingsStore = SpeechSettingsStore(applicationContext)
        speechSettings = speechSettingsStore.load()
        // See ImageScanActivity's own construction of SpeechRenderer for why the locale
        // is passed explicitly here rather than left for SpeechRenderer to derive from
        // its own (never-wrapped) appContext.
        speechRenderer = SpeechRenderer(applicationContext, SpeechLanguage.localeFor(this)) { onSpeechStatusChanged(it) }
        speechRenderer.apply(speechSettings)
        audioChannelSettingsStore = AudioChannelSettingsStore(applicationContext)
        speechRenderer.setChannel(audioChannelSettingsStore.load())
        bindAudioChannelRadioGroup()

        voiceButton = findViewById(R.id.voiceButton)
        voiceButton.setOnClickListener { showVoiceDialog() }
        updateVoiceButtonText()

        rateValueText = findViewById(R.id.rateValueText)
        volumeValueText = findViewById(R.id.volumeValueText)
        updateRateText()
        updateVolumeText()

        findViewById<Button>(R.id.rateSlowerButton).setOnClickListener { changeRate { it.slower() } }
        findViewById<Button>(R.id.rateFasterButton).setOnClickListener { changeRate { it.faster() } }
        findViewById<Button>(R.id.volumeQuieterButton).setOnClickListener { changeVolume { it.quieter() } }
        findViewById<Button>(R.id.volumeLouderButton).setOnClickListener { changeVolume { it.louder() } }
        findViewById<Button>(R.id.testVoiceButton).setOnClickListener { speechRenderer.speakSample() }

        languageSettingsStore = LanguageSettingsStore(applicationContext)
        languageRadioGroup = findViewById(R.id.languageRadioGroup)
        bindLanguageRadioGroup()

        themeSettingsStore = ThemeSettingsStore(applicationContext)
        themeRadioGroup = findViewById(R.id.themeRadioGroup)
        bindThemeRadioGroup()

        lookupSettingsStore = LookupSettingsStore(applicationContext)
        lookupSwitch = findViewById(R.id.lookupSwitch)
        lookupSwitch.isChecked = lookupSettingsStore.isEnabled()
        lookupSwitch.setOnCheckedChangeListener { _, checked -> lookupSettingsStore.setEnabled(checked) }
        findViewById<Button>(R.id.clearSavedDataButton).setOnClickListener { confirmClearSavedData(it) }

        // Opened from a result's "Turn on in Settings": land on the lookup section and
        // let a screen reader start there. Only on a fresh open, so a rotation keeps the
        // position the person had scrolled to.
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_SCROLL_TO_LOOKUP_SECTION, false)) {
            val scroll: ScrollView = findViewById(R.id.settingsScroll)
            pendingLookupFocus = true
            scroll.post { scroll.scrollTo(0, lookupSectionHeading.top) }
        } else {
            // The lookup shortcut above starts on its own section; every other first open, on the title.
            focusHeadingOnFirstEntry(toolbarHeading, savedInstanceState)
        }
    }

    /**
     * The accessibility focus is requested once the window has input focus, because an
     * earlier request is dropped when the window is first shown.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && pendingLookupFocus) {
            pendingLookupFocus = false
            findViewById<TextView>(R.id.lookupSectionHeading)
                .performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /** The user may have just come back from the system vibration settings. */
    override fun onResume() {
        super.onResume()
        updateVibrationWarning()
    }

    override fun onPause() {
        cancelPendingSample()
        stopSearchSoundPreviewNow()
        speechRenderer.stop()
        hapticRenderer.stop()
        super.onPause()
    }

    override fun onDestroy() {
        previewHandler.removeCallbacks(pendingSample)
        voiceDialog?.dismiss()
        voiceDialog = null
        pendingFocus?.let(previewHandler::removeCallbacks)
        speechRenderer.shutdown()
        super.onDestroy()
    }

    /** Shown only while vibration is on and the system setting reads off; see [VibrationSettingsProbe]. */
    private fun updateVibrationWarning() {
        val show = channels.isEnabled(Channel.HAPTICS) &&
            vibrationSettingsProbe.notificationVibration() == SystemVibrationState.OFF
        vibrationWarningText.visibility = if (show) View.VISIBLE else View.GONE
    }

    /**
     * Wires [switchView] to [channel], with a listener that reverts the switch without
     * re-triggering itself when [GuidanceChannels.with] refuses the change: the
     * listener is detached before the programmatic revert and reattached straight
     * after, so setting `isChecked` back does not recurse into this same handler.
     */
    private fun bindSwitch(switchView: Switch, channel: Channel) {
        switchView.isChecked = channels.isEnabled(channel)
        val listener = CompoundButton.OnCheckedChangeListener { _, isChecked ->
            onToggled(switchView, channel, isChecked)
        }
        switchView.setOnCheckedChangeListener(listener)
        switchView.tag = listener
    }

    private fun onToggled(switchView: Switch, channel: Channel, isChecked: Boolean) {
        val updated = channels.with(channel, isChecked)
        if (updated == null) {
            revertWithoutLoop(switchView, !isChecked)
            switchView.announceForAccessibility(resources.wordingText(NoticeKeys.channelRefusal))
            return
        }
        channels = updated
        store.save(channels)
        if (channel == Channel.HAPTICS) updateVibrationWarning()
    }

    private fun revertWithoutLoop(switchView: Switch, previousChecked: Boolean) {
        val listener = switchView.tag as CompoundButton.OnCheckedChangeListener
        switchView.setOnCheckedChangeListener(null)
        switchView.isChecked = previousChecked
        switchView.setOnCheckedChangeListener(listener)
    }

    /**
     * Restores the stored [TorchMode] as the checked radio button and saves the new
     * choice as soon as the user picks one. No revert-on-refusal handling is needed
     * here, unlike [bindSwitch]: every [TorchMode] is always a valid choice.
     */
    private fun bindTorchRadioGroup() {
        // WCAG 1.3.1: see this class's KDoc for why this is not a duplicate of
        // torchSectionHeading's own text.
        torchRadioGroup.contentDescription = getString(R.string.sensescan_torch_section_heading)
        val checkedId = when (torchSettingsStore.load()) {
            TorchMode.AUTOMATIC -> R.id.torchAutomaticRadio
            TorchMode.ALWAYS_ON -> R.id.torchAlwaysOnRadio
            TorchMode.OFF -> R.id.torchOffRadio
        }
        torchRadioGroup.check(checkedId)
        torchRadioGroup.setOnCheckedChangeListener { _, checkedRadioId ->
            val mode = when (checkedRadioId) {
                R.id.torchAlwaysOnRadio -> TorchMode.ALWAYS_ON
                R.id.torchOffRadio -> TorchMode.OFF
                else -> TorchMode.AUTOMATIC
            }
            torchSettingsStore.save(mode)
        }
    }

    /**
     * «Sonido de búsqueda»: «Sonido agudo» and «Sonido grave» turn the search ping on with that sound, «Sin
     * sonido» turns it off and keeps the sound chosen before. The search ping never counts for
     * the "not everything off" rule, so no choice here is refused. Saved at once; the scan
     * screens pick it up when they resume.
     */
    private fun bindSearchSoundRadioGroup() {
        val group: RadioGroup = findViewById(R.id.searchSoundRadioGroup)
        // WCAG 1.3.1: see this class's KDoc, same technique as torchRadioGroup.
        group.contentDescription = getString(R.string.sensescan_search_sound_heading)
        group.check(
            when {
                !channels.isEnabled(Channel.SEARCH_PING) -> R.id.searchSoundOffRadio
                searchSoundStore.load() == SearchSound.LOW -> R.id.searchSoundLowRadio
                else -> R.id.searchSoundHighRadio
            },
        )
        // A RadioButton's click runs after its checked change, so the change listener notes it for
        // the click: a tap on the sound already chosen still plays it, with the shorter wait.
        var justMarked = false
        group.setOnCheckedChangeListener { _, checkedRadioId ->
            justMarked = true
            val on = checkedRadioId != R.id.searchSoundOffRadio
            channels.with(Channel.SEARCH_PING, on)?.let {
                channels = it
                store.save(it)
            }
            when (checkedRadioId) {
                R.id.searchSoundHighRadio -> searchSoundStore.save(SearchSound.HIGH)
                R.id.searchSoundLowRadio -> searchSoundStore.save(SearchSound.LOW)
            }
        }
        val label = getString(R.string.sensescan_search_sound_listen)
        mapOf(R.id.searchSoundHighRadio to SearchSound.HIGH, R.id.searchSoundLowRadio to SearchSound.LOW)
            .forEach { (id, sound) ->
                findViewById<RadioButton>(id).setOnClickListener {
                    previewSearchSound(sound, alreadyMarked = !justMarked)
                    justMarked = false
                }
                ViewCompat.addAccessibilityAction(findViewById(id), label) { _, _ ->
                    listenToSearchSound(sound)
                    true
                }
            }
        findViewById<RadioButton>(R.id.searchSoundOffRadio).setOnClickListener {
            justMarked = false
            cancelPendingSample()
            stopSearchSoundPreviewNow()
        }
    }

    /**
     * «Escuchar sonido» ("Listen to sound"): plays [sound] for [SEARCH_SOUND_PREVIEW_MS] without
     * choosing it, on the chosen audio channel (users asked to hear the sounds before choosing).
     */
    private fun listenToSearchSound(sound: SearchSound) {
        android.util.Log.i(DIAG_TAG, "listen action: search sound $sound")
        cancelPendingSample()
        stopSearchSoundPreviewNow()
        speechRenderer.stop()
        val sample = sound.sampleRes()?.let { loadSearchSample(applicationContext, it) }
        if (sample != null) {
            searchSoundPreview.loopSample(sample)
        } else {
            searchSoundPreview.update(com.sensescan.guidance.audio.planSearchTone(com.sensescan.guidance.audio.AudioTuning()))
        }
        searchSoundPreview.channel = audioChannelSettingsStore.load()
        searchSoundPreview.start()
        previewHandler.postDelayed(stopSearchSoundPreview, SEARCH_SOUND_PREVIEW_MS)
    }

    /**
     * Restores the stored [AudioChannel] as the checked radio button, and saves a new
     * choice as soon as it is made. This screen's own voice sample follows the choice at
     * once, so «Probar voz» is heard on the volume just chosen; the scan screens pick it
     * up when they resume.
     */
    private fun bindAudioChannelRadioGroup() {
        val group: RadioGroup = findViewById(R.id.audioChannelRadioGroup)
        // WCAG 1.3.1: see this class's KDoc, same technique as torchRadioGroup.
        group.contentDescription = getString(R.string.sensescan_audio_channel_section_heading)
        group.check(
            when (audioChannelSettingsStore.load()) {
                AudioChannel.ACCESSIBILITY -> R.id.audioChannelAccessibilityRadio
                AudioChannel.MEDIA -> R.id.audioChannelMediaRadio
            },
        )
        group.setOnCheckedChangeListener { _, checkedRadioId ->
            val channel = if (checkedRadioId == R.id.audioChannelMediaRadio) AudioChannel.MEDIA else AudioChannel.ACCESSIBILITY
            audioChannelSettingsStore.save(channel)
            speechRenderer.setChannel(channel)
        }
    }

    /**
     * Restores the stored [SenseScanLanguage] as the checked radio button. Unlike
     * [bindTorchRadioGroup], picking a different language calls [recreate] straight
     * away: every string on every SenseScan screen is resolved through
     * [SenseScanLanguage.wrap] in [attachBaseContext], so a new choice needs a fresh
     * `attachBaseContext` pass -- not just a changed field -- to actually apply, and the
     * acceptance criteria call for the change to apply immediately, not on next launch.
     */
    private fun bindLanguageRadioGroup() {
        // WCAG 1.3.1, same technique and same reason as torchRadioGroup above.
        languageRadioGroup.contentDescription = getString(R.string.sensescan_language_section_heading)
        val checkedId = when (languageSettingsStore.load()) {
            SenseScanLanguage.SYSTEM -> R.id.languageSystemRadio
            SenseScanLanguage.ENGLISH -> R.id.languageEnglishRadio
            SenseScanLanguage.SPANISH -> R.id.languageSpanishRadio
        }
        languageRadioGroup.check(checkedId)
        languageRadioGroup.setOnCheckedChangeListener { _, checkedRadioId ->
            val language = when (checkedRadioId) {
                R.id.languageEnglishRadio -> SenseScanLanguage.ENGLISH
                R.id.languageSpanishRadio -> SenseScanLanguage.SPANISH
                else -> SenseScanLanguage.SYSTEM
            }
            languageSettingsStore.save(language)
            recreate()
        }
    }

    /**
     * Restores the stored [SenseScanTheme] as the checked radio button. Like the
     * language, a new choice calls [recreate] straight away so it applies immediately.
     */
    private fun bindThemeRadioGroup() {
        // WCAG 1.3.1, same technique and same reason as languageRadioGroup above.
        themeRadioGroup.contentDescription = getString(R.string.sensescan_theme_section_heading)
        val checkedId = when (themeSettingsStore.load()) {
            SenseScanTheme.SYSTEM -> R.id.themeSystemRadio
            SenseScanTheme.DARK -> R.id.themeDarkRadio
            SenseScanTheme.LIGHT -> R.id.themeLightRadio
        }
        themeRadioGroup.check(checkedId)
        themeRadioGroup.setOnCheckedChangeListener { _, checkedRadioId ->
            val theme = when (checkedRadioId) {
                R.id.themeDarkRadio -> SenseScanTheme.DARK
                R.id.themeLightRadio -> SenseScanTheme.LIGHT
                else -> SenseScanTheme.SYSTEM
            }
            themeSettingsStore.save(theme)
            recreate()
        }
    }

    /**
     * Once the engine is ready: lists every engine's voices for the dialog and the
     * button label, and speaks the sample a voice of another engine was waiting for.
     */
    private fun onSpeechStatusChanged(status: SpeechStatus) {
        if (status == SpeechStatus.READY && sampleWhenReady) {
            sampleWhenReady = false
            speechRenderer.speakSample()
        }
        if (status == SpeechStatus.READY && allVoices == null) loadVoices {}
        updateVoiceButtonText()
    }

    private fun loadVoices(then: () -> Unit) {
        if (loadingVoices) return
        loadingVoices = true
        speechRenderer.loadAllVoices { voices ->
            loadingVoices = false
            if (isDestroyed) return@loadAllVoices
            // An engine that is not ready lists nothing; keep the cache empty so the
            // list is read again once it is (onSpeechStatusChanged).
            if (voices.isNotEmpty()) allVoices = voices
            updateVoiceButtonText()
            then()
        }
    }

    /** [allVoices] in the dialog's order, each with its [VoiceLabeling] label. */
    private fun labelledVoices(): List<Pair<EngineVoice, String>> {
        val uiLocale = SpeechLanguage.localeFor(this)
        val voices = VoiceLabeling.sorted(VoiceLabeling.offered(allVoices.orEmpty(), uiLocale), uiLocale)
        val networkSuffix = getString(R.string.sensescan_voice_requires_internet_suffix)
        val engineNames = mapOf(
            "com.google.android.tts" to getString(R.string.sensescan_voice_engine_google),
            "com.samsung.SMT" to getString(R.string.sensescan_voice_engine_samsung),
        )
        return voices.zip(VoiceLabeling.labels(voices, uiLocale, networkSuffix, engineNames))
    }

    /** Whether [item] is the voice [speechSettings] holds; no stored engine means the default one. */
    private fun isChosen(item: EngineVoice): Boolean =
        item.voice.name == speechSettings.voiceName &&
            (speechSettings.voiceEngine == null || item.engine == speechSettings.voiceEngine)

    /**
     * Opens a single-choice list of voices: "System default" first, then every
     * installed engine's voices ([SpeechRenderer.loadAllVoices]), ordered and labelled by
     * [VoiceLabeling]. It works like Android's ringtone picker (a user's suggestion): tapping an option marks it and speaks the sample in
     * that voice, and the list stays open to compare voices; moving through the list speaks
     * nothing. «Aceptar» keeps the marked voice; «Cancelar», back or leaving the screen keep the
     * voice there was. If the voices are not listed yet, the dialog opens once they are.
     */
    private fun showVoiceDialog() {
        if (allVoices == null && speechRenderer.isReady) {
            loadVoices { if (!isFinishing) showVoiceList() }
        } else {
            showVoiceList()
        }
    }

    private fun showVoiceList() {
        val voices = labelledVoices()
        val optionLabels = arrayOf(getString(R.string.sensescan_voice_system_default), *voices.map { it.second }.toTypedArray())
        val chosen = if (speechSettings.voiceName == null) -1 else voices.indexOfFirst { isChosen(it.first) }
        val currentIndex = chosen + 1

        val kept = speechSettings
        var marked = kept

        /** The voice the renderer runs: the marked one, or the last one listened to. */
        var applied = kept
        var accepted = false

        fun voiceAt(which: Int): SpeechSettings {
            val item = voices.getOrNull(which - 1)?.first
            return kept.withVoice(item?.voice?.name, item?.engine)
        }
        // Every engine stays bound while the list is open, so a voice of another engine
        // does not wait for that engine to start cold.
        speechRenderer.holdEngines()
        voiceDialog = AlertDialog.Builder(this)
            .setTitle(R.string.sensescan_voice_dialog_title)
            .setSingleChoiceItems(optionLabels, currentIndex) { _, which ->
                val tapped = voiceAt(which)
                val alreadyMarked = tapped == marked
                marked = tapped
                applied = marked
                previewVoice(marked, alreadyMarked)
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                accepted = true
                selectVoice(marked)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener {
                voiceDialog = null
                // Back to «Voz», which says the voice kept: TalkBack does it by itself, Aru went
                // to the toolbar's back button.
                if (!isFinishing) focusForScreenReader(voiceButton)
                speechRenderer.releaseEngines()
                // Cancel, back or leaving the screen: the renderer goes back to the kept voice.
                cancelPendingSample()
                if (!accepted && applied != kept) {
                    // A sample still playing in the previewed voice would suggest it was kept.
                    speechRenderer.stop()
                    speechRenderer.apply(kept)
                }
            }
            .showWithHeadingTitle()
        // TalkBack started on the first voice; the heading comes first, since the voice button
        // already says which one is marked.
        voiceDialog?.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.let { focusForScreenReader(it) }
        voiceDialog?.listView?.let { list ->
            addListenAction(list) { which ->
                applied = voiceAt(which)
                listenToVoice(applied)
            }
        }
    }

    /**
     * Gives every row of [list] «Escuchar muestra» ("Listen to sample"), a screen reader action
     * as on the iPhone: it plays the sample
     * at once without marking the voice. Rows are recycled, so the action looks up its row's
     * position when it runs; and a row put aside while scrolling loses its accessibility
     * delegate, the action with it, so rows get it again after each scroll.
     */
    private fun addListenAction(list: android.widget.ListView, listen: (Int) -> Unit) {
        val label = getString(R.string.sensescan_voice_listen_sample)
        val withAction = java.util.Collections.newSetFromMap(java.util.WeakHashMap<View, Boolean>())

        fun addTo(row: View) {
            if (!withAction.add(row)) return
            android.util.Log.i(DIAG_TAG, "listen action: added to row ${list.getPositionForView(row)}, ${withAction.size} rows")
            ViewCompat.addAccessibilityAction(row, label) { view, _ ->
                val which = list.getPositionForView(view)
                android.util.Log.i(DIAG_TAG, "listen action: row $which")
                if (which != android.widget.AdapterView.INVALID_POSITION) listen(which)
                true
            }
        }
        list.setOnHierarchyChangeListener(object : android.view.ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View?, child: View?) {
                child?.let(::addTo)
            }

            override fun onChildViewRemoved(parent: View?, child: View?) = Unit
        })
        list.setRecyclerListener { row -> withAction.remove(row) }
        list.setOnScrollListener(object : android.widget.AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: android.widget.AbsListView?, scrollState: Int) = Unit

            override fun onScroll(view: android.widget.AbsListView?, first: Int, visible: Int, total: Int) {
                for (i in 0 until list.childCount) addTo(list.getChildAt(i))
            }
        })
        for (i in 0 until list.childCount) addTo(list.getChildAt(i))
    }

    /**
     * «Escuchar muestra»: speaks the sample in [voice] at once. The screen reader says nothing
     * after an action, so there is nothing to wait for (unlike [previewVoice]).
     */
    private fun listenToVoice(voice: SpeechSettings) {
        speechRenderer.stop()
        speechRenderer.apply(voice)
        cancelPendingSample()
        val ready = speechRenderer.isReady
        android.util.Log.i(DIAG_TAG, "listen action: sample ${if (ready) "spoken" else "waits for the engine"}")
        if (ready) speechRenderer.speakSample() else sampleWhenReady = true
    }

    /**
     * Asks before deleting the saved products, names and PDFs ("Clear saved data"); only the confirming
     * button deletes, Cancel and dismissing leave everything as it was. The result is
     * announced on [anchor] the same way this screen already explains a refused switch.
     */
    private fun confirmClearSavedData(anchor: View) {
        AlertDialog.Builder(this)
            .setTitle(R.string.sensescan_lookup_clear_button)
            .setMessage(R.string.sensescan_lookup_clear_confirm_message)
            .setPositiveButton(R.string.sensescan_lookup_clear_confirm_delete) { _, _ ->
                SenseScanSettings(applicationContext).clearSavedProducts()
                anchor.announceForAccessibility(resources.wordingText(LookupKeys.cleared))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .showWithHeadingTitle()
    }

    /** Speaks the sample in [marked] without saving it; the renderer already runs it for «Aceptar». */
    private fun previewVoice(marked: SpeechSettings, alreadyMarked: Boolean) {
        speechRenderer.stop()
        speechRenderer.apply(marked)
        cancelPendingSample()
        awaitScreenReader(alreadyMarked)
    }

    /**
     * Plays the search sound just marked once the screen reader's «marcado» ends, as the voice
     * sample does (not every user knows the
     * actions menu or gesture).
     */
    private fun previewSearchSound(sound: SearchSound, alreadyMarked: Boolean) {
        speechRenderer.stop()
        stopSearchSoundPreviewNow()
        cancelPendingSample()
        pendingSearchSound = sound
        awaitScreenReader(alreadyMarked)
    }

    private fun stopSearchSoundPreviewNow() {
        previewHandler.removeCallbacks(stopSearchSoundPreview)
        searchSoundPreview.stop()
    }

    private fun awaitScreenReader(alreadyMarked: Boolean) {
        // The screen reader says «seleccionado» right after the tap. Starting the sample then
        // either mixes both (another engine) or gets the sample cut (the same engine), so the
        // sample always comes after it.
        sampleTappedAt = android.os.SystemClock.uptimeMillis()
        quietChecks = 0
        heardScreenReader = false
        mediaSpeechAtTap = audioPlaying { it.isMediaSpeech() }
        // On the voice already marked Jieshuo often says nothing, so the sample waits less
        // for it to start; TalkBack's «marcado» still starts within that (L64: 1.1-1.4 s).
        startWait = if (alreadyMarked) ALREADY_MARKED_START_WAIT_MS else SCREEN_READER_START_WAIT_MS
        // The first check comes one step early, so a quiet screen reader still hears the sample
        // at PREVIEW_SAMPLE_DELAY_MS.
        previewHandler.postDelayed(pendingSample, PREVIEW_SAMPLE_DELAY_MS - SCREEN_READER_CHECK_MS)
    }

    /**
     * True while the sample must keep waiting for the screen reader's «seleccionado». A fixed wait
     * let a Google sample talk over it or made TalkBack cut it, and only audio already
     * playing can be seen: on the A21s Samsung's engine is silent for 1.1-1.4 s while it prepares
     * the announcement. So with a screen reader on, the sample waits for its speech to start
     * (at most [SCREEN_READER_START_WAIT_MS], or [ALREADY_MARKED_START_WAIT_MS] on the voice
     * already marked) and then to end: two quiet checks in a row, so a
     * pause between two phrases does not count as the end. It plays at
     * [PREVIEW_SAMPLE_MAX_WAIT_MS] whatever happens.
     */
    private fun waitForScreenReader(): Boolean {
        val elapsed = android.os.SystemClock.uptimeMillis() - sampleTappedAt
        if (mediaSpeechAtTap && !audioPlaying { it.isMediaSpeech() }) mediaSpeechAtTap = false
        if (mediaSpeechAtTap && elapsed >= SCREEN_READER_START_WAIT_MS) {
            // Media speech that has not stopped once since the tap is a podcast or an audiobook,
            // not the screen reader, which pauses between the item and «seleccionado».
            android.util.Log.i(DIAG_TAG, "voice sample: media speech never stopped, played $elapsed ms after the tap")
            return false
        }
        if (screenReaderSpeaking()) {
            heardScreenReader = true
            quietChecks = 0
        } else {
            quietChecks++
        }
        if (elapsed >= PREVIEW_SAMPLE_MAX_WAIT_MS) {
            android.util.Log.i(DIAG_TAG, "voice sample: screen reader still speaking, played at the deadline")
            return false
        }
        val awaitingStart = !heardScreenReader && elapsed < startWait && screenReaderOn()
        if (!awaitingStart && quietChecks >= QUIET_CHECKS_NEEDED) {
            android.util.Log.i(DIAG_TAG, "voice sample: played $elapsed ms after the tap, screen reader heard: $heardScreenReader")
            return false
        }
        previewHandler.postDelayed(pendingSample, SCREEN_READER_CHECK_MS)
        return true
    }

    private fun screenReaderOn(): Boolean =
        getSystemService(android.view.accessibility.AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

    /**
     * TalkBack speaks as accessibility audio. Jieshuo speaks as media speech (USAGE_MEDIA with
     * CONTENT_TYPE_SPEECH, A21s log of 2026-12-19), so that counts too, also when it was already
     * speaking at the tap: Jieshuo may still be reading the tapped item and say «seleccionado»
     * with no quiet check in between (A21s log of 2026-12-20). Media speech that never stops is
     * let go at [SCREEN_READER_START_WAIT_MS] (see [waitForScreenReader]). Music never counts.
     */
    private fun screenReaderSpeaking(): Boolean = audioPlaying {
        it.usage == android.media.AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY ||
            it.isMediaSpeech()
    }

    private fun audioPlaying(matches: (android.media.AudioAttributes) -> Boolean): Boolean {
        val audio = getSystemService(android.media.AudioManager::class.java) ?: return false
        return audio.activePlaybackConfigurations.any { matches(it.audioAttributes) }
    }

    private fun android.media.AudioAttributes.isMediaSpeech(): Boolean =
        usage == android.media.AudioAttributes.USAGE_MEDIA &&
            contentType == android.media.AudioAttributes.CONTENT_TYPE_SPEECH

    private fun cancelPendingSample() {
        previewHandler.removeCallbacks(pendingSample)
        sampleWhenReady = false
        pendingSearchSound = null
    }

    /**
     * With a screen reader on, gives [view] accessibility focus after [VOICE_LIST_FOCUS_DELAY_MS],
     * once the dialog that opened or closed has settled; a view gone by then is skipped. Only the
     * last view asked for gets it: a list reopened at once overtakes the focus still on its way to
     * «Voz».
     */
    private fun focusForScreenReader(view: View) {
        pendingFocus?.let(previewHandler::removeCallbacks)
        pendingFocus = null
        val manager = getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        if (manager?.isEnabled != true || !manager.isTouchExplorationEnabled) return
        val focus = Runnable {
            pendingFocus = null
            if (view.isAttachedToWindow) view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        }
        pendingFocus = focus
        previewHandler.postDelayed(focus, VOICE_LIST_FOCUS_DELAY_MS)
    }

    /** Keeps the voice marked in the dialog: saved, applied and shown on the voice button. */
    private fun selectVoice(marked: SpeechSettings) {
        speechSettings = marked
        persistAndApplySpeechSettings()
        updateVoiceButtonText()
    }

    private fun changeRate(step: (SpeechSettings) -> SpeechSettings) {
        speechSettings = step(speechSettings)
        persistAndApplySpeechSettings()
        updateRateText()
        speechRenderer.speakSample()
    }

    private fun changeVolume(step: (SpeechSettings) -> SpeechSettings) {
        speechSettings = step(speechSettings)
        persistAndApplySpeechSettings()
        updateVolumeText()
        speechRenderer.speakSample()
    }

    private fun persistAndApplySpeechSettings() {
        speechSettingsStore.save(speechSettings)
        speechRenderer.apply(speechSettings)
    }

    /**
     * Labels the voice button from [speechSettings.voiceName]: "System default" for
     * null, or the chosen voice's label as the dialog reads it. Before the voices are
     * listed (or if the stored voice is no longer installed) the raw stored name is
     * shown rather than nothing, since some label is more useful to a TalkBack user than
     * a button whose text has not caught up yet.
     */
    private fun updateVoiceButtonText() {
        val voiceName = speechSettings.voiceName
        val uiLocale = SpeechLanguage.localeFor(this)
        // A stored voice of another language is not used, so it reads as the default.
        val otherLanguage = allVoices.orEmpty().firstOrNull(::isChosen)?.let { !it.voice.speaksLanguageOf(uiLocale) } == true
        val label = if (voiceName == null || otherLanguage) {
            getString(R.string.sensescan_voice_system_default)
        } else {
            labelledVoices().firstOrNull { isChosen(it.first) }?.second ?: voiceName
        }
        voiceButton.text = getString(R.string.sensescan_voice_button_label, label)
    }

    private fun updateRateText() {
        val uiLocale = resources.configuration.locales[0]
        // Only the decimals the step needs: "1", "1,25", "1,5". A fixed one-decimal
        // format would show 1.25 as "1,3", a speed the user never selected.
        val formattedRate = java.text.NumberFormat.getNumberInstance(uiLocale).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 2
        }.format(speechSettings.rate)
        rateValueText.text = getString(R.string.sensescan_speech_rate_label, formattedRate)
    }

    private fun updateVolumeText() {
        val percent = (speechSettings.volume * PERCENT).roundToInt()
        volumeValueText.text = getString(R.string.sensescan_speech_volume_label, percent)
    }

    private companion object {
        const val PERCENT = 100f

        /**
         * How long the voice sample waits after a tap in the voice list, so TalkBack's
         * «seleccionado» is said first. Jieshuo's «marcada» was measured at 100-250 ms,
         * so 1 s made a long list slow. If the screen reader is still speaking on the same
         * engine, the renderer's retry of a cut sample still covers it. It is the shortest wait:
         * while the screen reader is still speaking, the sample waits for it.
         */
        const val PREVIEW_SAMPLE_DELAY_MS = 400L

        /** How often the sample checks whether the screen reader is still speaking. */
        const val SCREEN_READER_CHECK_MS = 100L

        /** Quiet checks in a row before the sample plays. */
        const val QUIET_CHECKS_NEEDED = 2

        /** Diagnostic log tag the device checks read with `adb logcat -s SenseScanDiag`. */
        const val DIAG_TAG = "SenseScanDiag"

        /** How long a screen reader has to start saying «seleccionado» before the sample plays anyway. */
        const val SCREEN_READER_START_WAIT_MS = 2500L

        /** The same wait on the voice already marked, where Jieshuo often says nothing. */
        const val ALREADY_MARKED_START_WAIT_MS = 1500L

        /**
         * How long a search sound plays in the settings: five of the wood block's 0.7 s beats, so
         * its end is heard in full when the screen reader lowers its start.
         */
        const val SEARCH_SOUND_PREVIEW_MS = 3500L

        /**
         * When the voice list opens or closes, its heading or «Voz» takes accessibility focus this
         * late: a focus given at once is lost by the dialog's first pass (Robolectric).
         * Checked on the phones with TalkBack and Aru.
         */
        const val VOICE_LIST_FOCUS_DELAY_MS = 300L

        /** The sample plays after this long even if the screen reader never goes quiet. */
        const val PREVIEW_SAMPLE_MAX_WAIT_MS = 6000L

        /** [planHaptics] ignores proximity for [GuidanceState.DECODED]; this value is unused. */
        const val DECODED_TEST_PROXIMITY = 1f
    }
}
