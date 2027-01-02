package com.sensescan.feedback.speech

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.sensescan.feedback.audio.audioAttributes
import com.sensescan.guidance.audio.AudioChannel
import com.sensescan.guidance.speech.SpeechEvent
import com.sensescan.guidance.speech.SpeechSettings
import com.sensescan.guidance.speech.VoiceDirection
import com.sensescan.guidance.wording.GuideKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.guidance.wording.SenseScanWording
import com.sensescan.guidance.wording.WordingLanguage
import java.util.Locale

/**
 * How [SpeechRenderer] can currently be used.
 *
 * [TextToSpeech] construction is asynchronous — the engine connects on a background
 * thread and reports back through [TextToSpeech.OnInitListener] — so there is a real
 * window between "renderer created" and "renderer can actually speak". Exposing that
 * window as a status, rather than pretending the renderer is always ready, is what lets
 * the tuning screen tell the user "speech unavailable" instead of silently doing
 * nothing.
 */
enum class SpeechStatus {
    /** The engine has not reported back yet. [SpeechRenderer.speak] drops calls silently. */
    INITIALIZING,

    /** The engine connected and can speak. See [SpeechRenderer.languageSupported] for locale fit. */
    READY,

    /** Engine construction failed, or [SpeechRenderer.shutdown] was called. */
    UNAVAILABLE,
}

/**
 * One voice offered in the voice list, with the engine it belongs to: [engine] is the
 * engine's package (what [SpeechSettings.voiceEngine] stores) and [engineLabel] the name
 * Android gives it, in the system language.
 */
data class EngineVoice(val engine: String, val engineLabel: String, val voice: Voice)

/**
 * How [SpeechRenderer] reaches the system's text-to-speech engines. A seam for tests:
 * Robolectric's [TextToSpeech] shadow neither records the engine an instance was made
 * for nor lists engines.
 */
internal interface TtsEngines {
    /** A new [TextToSpeech] on [engine], or on the default engine when null or not installed. */
    fun create(context: Context, engine: String?, listener: TextToSpeech.OnInitListener): TextToSpeech

    fun engines(tts: TextToSpeech): List<TextToSpeech.EngineInfo>

    fun defaultEngine(tts: TextToSpeech): String?

    object System : TtsEngines {
        override fun create(context: Context, engine: String?, listener: TextToSpeech.OnInitListener) =
            TextToSpeech(context, listener, engine)

        override fun engines(tts: TextToSpeech): List<TextToSpeech.EngineInfo> = tts.engines.orEmpty()

        override fun defaultEngine(tts: TextToSpeech): String? = tts.defaultEngine
    }
}

/**
 * Speaks [SpeechEvent]s produced by [com.sensescan.guidance.speech.SpeechAnnouncer].
 *
 * This deliberately owns its own [TextToSpeech] instance rather than calling
 * `View.announceForAccessibility`. The latter queues behind whatever TalkBack is
 * already saying and can be delayed or dropped entirely, which is unacceptable for
 * live guidance where an announcement describes the state *right now* — by the time a
 * queued announcement plays, the user may have already moved past the state it
 * described. A dedicated [TextToSpeech] engine speaks immediately and lets this class
 * control queuing itself via [TextToSpeech.QUEUE_FLUSH]: a new announcement replaces
 * whatever this renderer was saying, the same "stale speech is worse than none" policy
 * [com.sensescan.guidance.speech.SpeechAnnouncer] already applies to when an event
 * fires at all. (TalkBack itself keeps speaking its own UI feedback independently —
 * this renderer does not attempt to suppress or coordinate with it, since the two
 * remain on separate audio streams.)
 *
 * The wording lives in the shared core, [SenseScanWording] under [GuideKeys], so every
 * platform announces the same cues; this renderer only picks the language from [locale]
 * with [WordingLanguage.of], as the `values`/`values-es` resources used to.
 *
 * SenseScan language setting: [appContext] alone is not enough to know which
 * language to speak in. On API 26-32, `appContext.resources.configuration.locales[0]`
 * never reflects a per-activity locale override -- only the Activity's own `resources`
 * do -- so a caller in `:ui-android` that has already resolved SenseScan's chosen
 * locale (see `com.sensescan.ui.SenseScanLanguage`) passes it in as [locale] rather than
 * this class re-deriving a possibly-stale one from [appContext] itself. That locale picks
 * both the wording [language] and the engine's own [TextToSpeech.setLanguage] call.
 *
 * @param locale The locale this renderer's phrases and TTS language use. Null (the
 * default) falls back to [appContext]'s own current locale, i.e. today's unchanged
 * behaviour for a caller that does not (yet) resolve one of its own.
 * @param onStatusChanged Called on the main thread once engine initialisation resolves
 * (ready or failed), and again if [languageSupported] is relevant to report. Lets a
 * caller such as the tuning screen update a status label without polling; the initial
 * [status] is [SpeechStatus.INITIALIZING] until this fires.
 *
 * Engines: the renderer speaks with the engine of
 * [SpeechSettings.voiceEngine], the system default when null. [apply] with a different
 * engine shuts the current one down and starts that one; [loadAllVoices] opens the
 * other installed engines only to list their voices.
 */
class SpeechRenderer internal constructor(
    context: Context,
    locale: Locale?,
    private val onStatusChanged: (SpeechStatus) -> Unit,
    private val ttsEngines: TtsEngines,
) {

    constructor(
        context: Context,
        locale: Locale? = null,
        onStatusChanged: (SpeechStatus) -> Unit = {},
    ) : this(context, locale, onStatusChanged, TtsEngines.System)

    private val appContext = context.applicationContext

    /** See this class's own KDoc and the [locale] constructor parameter. */
    private val locale: Locale = locale ?: appContext.resources.configuration.locales[0]

    /**
     * The language of the cues, from [locale]: Spanish for any Spanish locale, English for
     * every other one. Fixed at construction; a language change recreates the
     * `:ui-android` activity that constructs this renderer, which builds a fresh one (see
     * `com.sensescan.ui.ChannelSettingsActivity.bindLanguageRadioGroup`).
     */
    private val language: WordingLanguage = WordingLanguage.of(this.locale)

    /** Current usability of this renderer. See [SpeechStatus]. */
    @Volatile
    var status: SpeechStatus = SpeechStatus.INITIALIZING
        private set

    /**
     * True once the engine confirmed it can speak the UI locale
     * ([Context.getResources]` .configuration.locales[0]`), false if it fell back to
     * its own default language. Meaningless while [status] is not [SpeechStatus.READY].
     *
     * A user on the Spanish UI whose engine has no Spanish voice installed still gets
     * *some* speech rather than none — better than silence — but the app needs to be
     * able to say so rather than let the tester assume speech is simply broken.
     */
    @Volatile
    var languageSupported: Boolean = false
        private set

    /** Convenience for `status == SpeechStatus.READY`. */
    val isReady: Boolean get() = status == SpeechStatus.READY

    private var textToSpeech: TextToSpeech? = null

    /** The engine [textToSpeech] was asked for; null is the system default. */
    private var engine: String? = null

    /** Counts started engines, so a callback from a replaced engine is ignored. */
    private var engineGeneration = 0

    /**
     * The last settings passed to [apply], applied to every outgoing [speak] /
     * [speakDecodedText] / [speakSample] call's volume parameter regardless of engine
     * readiness. Defaults to [SpeechSettings]'s own defaults (full rate, full volume) so
     * speech triggered before [apply] is ever called — for example from the tuning
     * screen, which does not use [SpeechSettings] at all — behaves exactly as it did
     * before this class knew about settings.
     */
    @Volatile
    private var currentSettings: SpeechSettings = SpeechSettings()

    /**
     * Set by [apply] when it runs before the engine reaches [SpeechStatus.READY], since
     * [TextToSpeech.setSpeechRate] and [TextToSpeech.setVoice] are no-ops (or worse,
     * undefined) against an engine that has not finished connecting. [onInit] applies it
     * once the engine is actually ready.
     */
    private var pendingSettings: SpeechSettings? = null

    /** The channel the voice plays on; see [setChannel]. */
    var channel: AudioChannel = AudioChannel.DEFAULT
        private set

    init {
        startEngine(null)
    }

    /**
     * Shuts the current engine down and starts [engine] in its place. Until it reports
     * back, [status] is [SpeechStatus.INITIALIZING] and speech calls are dropped, as at
     * construction.
     *
     * [afterLoss] marks a restart of an engine that died ([engineLost]); [sampleAfter] plays
     * the sample once the restarted engine is ready. Any other start clears both.
     */
    private fun startEngine(engine: String?, afterLoss: Boolean = false, sampleAfter: Boolean = false) {
        this.engine = engine
        textToSpeech?.let {
            it.stop()
            it.shutdown()
        }
        textToSpeech = null
        sampleAfterRestart = sampleAfter
        restartedAfterLoss = afterLoss
        status = SpeechStatus.INITIALIZING
        val generation = ++engineGeneration
        textToSpeech = ttsEngines.create(appContext, engine) { result ->
            if (generation == engineGeneration) onInit(result)
        }
    }

    private fun onInit(result: Int) {
        val tts = textToSpeech
        if (result != TextToSpeech.SUCCESS || tts == null) {
            status = SpeechStatus.UNAVAILABLE
            onStatusChanged(status)
            return
        }

        tts.setAudioAttributes(audioAttributes())
        tts.setOnUtteranceProgressListener(progressListener)

        val languageResult = tts.setLanguage(locale)
        // Both of these mean "no usable voice for this locale", not "engine broken".
        // The engine keeps whatever default language it started with, so it stays
        // usable — this is recorded, not treated as failure.
        languageSupported = languageResult != TextToSpeech.LANG_MISSING_DATA &&
            languageResult != TextToSpeech.LANG_NOT_SUPPORTED

        status = SpeechStatus.READY
        pendingSettings?.let { applySettingsNow(it) }
        pendingSettings = null
        onStatusChanged(status)
        if (sampleAfterRestart && status == SpeechStatus.READY) {
            sampleAfterRestart = false
            startSample(tts)
        }
    }

    /** Set when the engine died during a sample: the restarted engine plays it. */
    private var sampleAfterRestart = false

    /** Set by a restart after a loss, so an engine that keeps dying is not restarted in a loop. */
    private var restartedAfterLoss = false

    /**
     * The engine's process died (Phonon on the A21s): every `speak` now fails, so the
     * same engine is started again with the current settings. Speech other than the sample
     * is not replayed; the next phrase speaks on the new engine. Only one restart until
     * the user asks for the sample again or another engine starts.
     */
    private fun engineLost(utteranceId: String) {
        if (restartedAfterLoss) return
        pendingSettings = currentSettings
        startEngine(engine, afterLoss = true, sampleAfter = utteranceId.startsWith(SAMPLE_ID_PREFIX))
    }

    /**
     * Whether a failed `speak` came from a dead engine rather than a live one turning the
     * request down (text over its input limit, for one). A dead engine's binder
     * answers nothing, so it lists no voices, as Phonon's did after its crash.
     */
    private fun engineDead(tts: TextToSpeech): Boolean = tts.voices == null

    /**
     * Plays the voice on [channel] from now on: applied to a ready engine at once, and
     * otherwise when the engine finishes starting. [AudioChannel.DEFAULT] until called.
     */
    fun setChannel(channel: AudioChannel) {
        this.channel = channel
        if (status == SpeechStatus.READY) textToSpeech?.setAudioAttributes(audioAttributes())
    }

    /** The attributes the voice plays with: [channel] for spoken language. */
    internal fun audioAttributes(): AudioAttributes = channel.audioAttributes(AudioAttributes.CONTENT_TYPE_SPEECH)

    /**
     * Applies [settings]' voice, rate and volume to this renderer.
     *
     * Rate is set on the engine immediately when ready. Volume is not an engine-wide
     * property in [TextToSpeech] — it has to be passed as a parameter on every
     * individual `speak` call — so it is only remembered here and applied by [speak],
     * [speakDecodedText] and [speakSample] each time they run.
     *
     * If the engine is not [SpeechStatus.READY] yet, the voice/rate half is deferred and
     * applied once [onInit] resolves; [currentSettings] (and therefore the volume used
     * by any call made in the meantime) is updated immediately regardless, since a call
     * made before readiness is dropped anyway.
     */
    fun apply(settings: SpeechSettings) {
        currentSettings = settings
        if (!sameEngine(settings.voiceEngine, engine) && textToSpeech != null) {
            pendingSettings = settings
            startEngine(settings.voiceEngine)
            return
        }
        if (status != SpeechStatus.READY) {
            pendingSettings = settings
            return
        }
        applySettingsNow(settings)
    }

    /**
     * Whether [a] and [b] name the same engine, null standing for the default one: a voice
     * of the default engine stored with its name must not restart that engine.
     */
    private fun sameEngine(a: String?, b: String?): Boolean {
        if (a == b) return true
        val default = textToSpeech?.let { ttsEngines.defaultEngine(it) } ?: return false
        return (a ?: default) == (b ?: default)
    }

    /**
     * Sets rate and voice on the live engine. [settings.voiceName] is looked up by name
     * in [TextToSpeech.getVoices] because [android.speech.tts.Voice] is not
     * serialisable to a simple preference value; a name that no longer resolves — the
     * engine's installed voices changed since it was chosen — falls back to the
     * UI-locale default exactly as a null [SpeechSettings.voiceName] does, rather than
     * leaving the engine on whatever voice happened to be active before.
     */
    private fun applySettingsNow(settings: SpeechSettings) {
        val tts = textToSpeech ?: return
        tts.setSpeechRate(settings.rate)

        val voiceName = settings.voiceName
        // A voice of another language than [locale] is not used: it would mispronounce the
        // app's phrases. It stays stored, so switching back to its language brings it back.
        val voice = voiceName?.let { name -> tts.voices?.firstOrNull { it.name == name } }
            ?.takeIf { it.speaksLanguageOf(locale) }
        if (voice != null) {
            tts.setVoice(voice)
        } else {
            tts.setLanguage(locale)
        }
    }

    /**
     * Voices this renderer can offer the user to pick from: the engine's installed
     * voices, minus those requiring a just-in-time download
     * ([TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED]). Voices that need network at
     * synthesis time ([Voice.isNetworkConnectionRequired]) are kept — they still work,
     * just not offline — and left for the caller to label as such.
     *
     * Returns an empty list before the engine is [SpeechStatus.READY], since
     * [TextToSpeech.getVoices] is undefined before then.
     */
    fun installedVoices(): List<Voice> {
        val tts = textToSpeech ?: return emptyList()
        if (status != SpeechStatus.READY) return emptyList()
        return usableVoices(tts)
    }

    private fun usableVoices(tts: TextToSpeech): List<Voice> = tts.voices.orEmpty().filterNot { voice ->
        voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true
    }

    /**
     * Lists the voices of every installed engine and passes them to [onLoaded] on the
     * main thread: this renderer's own engine first, from [installedVoices], then each
     * other engine's, read from a [TextToSpeech] opened only for that and shut down at
     * once. An engine that has not answered within [ENGINE_LIST_TIMEOUT_MS] is left out
     * and shut down, so one stuck engine cannot hold the list back. Before this renderer
     * is ready the list is empty.
     */
    fun loadAllVoices(onLoaded: (List<EngineVoice>) -> Unit) {
        val tts = textToSpeech
        if (tts == null || status != SpeechStatus.READY) {
            onLoaded(emptyList())
            return
        }
        val engines = ttsEngines.engines(tts)
        val installed = engines.map { it.name }
        val current = engine?.takeIf { it in installed } ?: ttsEngines.defaultEngine(tts)
        val currentLabel = engines.firstOrNull { it.name == current }?.label ?: current.orEmpty()
        val own = installedVoices().map { EngineVoice(current.orEmpty(), currentLabel, it) }
        val others = engines.filter { it.name != current }
        if (others.isEmpty()) {
            onLoaded(own)
            return
        }

        val found = mutableMapOf<String, List<EngineVoice>>()
        val probes = mutableMapOf<String, TextToSpeech>()
        var finished = false

        fun finish() {
            if (finished) return
            finished = true
            probes.values.forEach { it.shutdown() }
            probes.clear()
            onLoaded(own + others.flatMap { found[it.name].orEmpty() })
        }
        others.forEach { info ->
            probes[info.name] = ttsEngines.create(appContext, info.name) { result ->
                // Posted: an engine that fails to bind answers inside the constructor,
                // before the probe is stored.
                mainHandler.post {
                    val probe = probes.remove(info.name) ?: return@post
                    if (result == TextToSpeech.SUCCESS) {
                        found[info.name] = usableVoices(probe).map { EngineVoice(info.name, info.label, it) }
                    }
                    probe.shutdown()
                    if (probes.isEmpty()) finish()
                }
            }
        }
        mainHandler.postDelayed({ finish() }, ENGINE_LIST_TIMEOUT_MS)
    }

    /** Bundle carrying [currentSettings]' volume, passed to every outgoing `speak` call. */
    private fun volumeParams(): Bundle = Bundle().apply {
        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, currentSettings.volume)
    }

    /**
     * Speaks the wording for [event], replacing any announcement currently playing.
     *
     * Calls made before the engine finishes initialising (or after it failed) are
     * dropped rather than queued or retried, mirroring
     * [com.sensescan.guidance.speech.SpeechAnnouncer]'s own policy: an announcement
     * queued from before the engine was ready would, by the time it actually played,
     * describe a state the user has since left.
     */
    fun speak(event: SpeechEvent) {
        val tts = textToSpeech ?: return
        if (status != SpeechStatus.READY) return

        val text = cue(GuideKeys.of(event))
        say(tts, text, TextToSpeech.QUEUE_FLUSH, event.name)
    }

    /**
     * Speaks [text] -- the finished sentence describing what was decoded, built by
     * `com.sensescan.ui.ScannedContentWording.contentDescriptionFor` in `:ui-android`
     * (which is where the wording and its string resources live; `:feedback-android`
     * cannot see them) -- queued to play *after* whatever this renderer is currently
     * saying.
     *
     * This is the one place in [SpeechRenderer] that uses [TextToSpeech.QUEUE_ADD]
     * rather than [TextToSpeech.QUEUE_FLUSH]. [speak] flushes because a live guidance
     * announcement describes the state *right now* -- a stale one is worse than none.
     * The decoded description is different: the pipeline already spoke
     * [SpeechEvent.CODE_DECODED] ("Scanned") through [speak] moments earlier, and this
     * announcement's entire point is to follow it, not race or cut it off. Flushing
     * here would either silently drop "Scanned" if this call landed first, or truncate
     * the description if it landed second; either way the user is left not knowing
     * *what* was scanned, which is the failure this method exists to fix.
     *
     * Same readiness rule as [speak]: dropped when the engine is not
     * [SpeechStatus.READY], rather than queued for later.
     */
    fun speakDecodedText(text: String) {
        val tts = textToSpeech ?: return
        if (status != SpeechStatus.READY) return

        say(tts, text, TextToSpeech.QUEUE_ADD, "decoded_value")
    }

    /**
     * Speaks [direction] as a word ("Left", "Closer", ...), queued to play *after*
     * whatever this renderer is currently saying.
     *
     * Uses [TextToSpeech.QUEUE_ADD] rather than [TextToSpeech.QUEUE_FLUSH] for the same
     * reason as [speakDecodedText]: [com.sensescan.guidance.speech.VoiceGuide] already
     * spaces its directions at least 1.2 seconds after any other speech it is told
     * about (see [com.sensescan.guidance.speech.VoiceGuide.onSpeech]), so the queue
     * does not build up, and a state announcement such as "Code found" must never be
     * cut off by a direction landing on top of it.
     *
     * With [namesPhone] the first direction of a scan is spoken as a full phrase that
     * names the phone ("Move the phone left") instead of the short word, so a new user
     * knows it is the phone that moves.
     *
     * Same readiness rule as [speak]: dropped when the engine is not
     * [SpeechStatus.READY].
     */
    fun speakDirection(direction: VoiceDirection, namesPhone: Boolean = false) {
        val tts = textToSpeech ?: return
        if (status != SpeechStatus.READY) return

        val text = cue(if (namesPhone) GuideKeys.movePhone(direction) else GuideKeys.direction(direction))
        say(tts, text, TextToSpeech.QUEUE_ADD, "direction_${direction.name}")
    }

    /**
     * Speaks a short warning that the system has turned off notification vibration,
     * queued to play after whatever this renderer is currently saying (see
     * [speakDecodedText] for why [TextToSpeech.QUEUE_ADD] is used here rather than
     * [TextToSpeech.QUEUE_FLUSH]). Used once per resume by the live guidance screen
     * when haptics are on but the system setting reads off; see
     * [com.sensescan.feedback.haptics.VibrationSettingsProbe].
     *
     * Same readiness rule as [speak]: dropped when the engine is not
     * [SpeechStatus.READY].
     */
    fun speakVibrationOffWarning() {
        val tts = textToSpeech ?: return
        if (status != SpeechStatus.READY) return

        val text = cue(GuideKeys.vibrationOff)
        say(tts, text, TextToSpeech.QUEUE_ADD, "vibration_off_warning")
    }

    /**
     * Speaks a short "Torch on" announcement, queued to play after whatever this
     * renderer is currently saying (see [speakDecodedText] for why [TextToSpeech.QUEUE_ADD]
     * is used here rather than [TextToSpeech.QUEUE_FLUSH]). Used by the live guidance
     * screen the moment `TorchPolicy.onFrame` reports the rear flash should be lit, so a
     * blind user who cannot see the flash still learns it came on.
     *
     * Same readiness rule as [speak]: dropped when the engine is not
     * [SpeechStatus.READY].
     */
    fun speakTorchOn() {
        val tts = textToSpeech ?: return
        if (status != SpeechStatus.READY) return

        val text = cue(GuideKeys.torchOn)
        say(tts, text, TextToSpeech.QUEUE_ADD, "torch_on")
    }

    /**
     * Speaks a short localised sample sentence describing how the guidance voice
     * currently sounds, flushing whatever is playing. Used by the voice/rate/volume
     * settings so a change is heard immediately, in the voice, rate and volume it was
     * just set to — the sample itself is the confirmation that the change took effect.
     *
     * Same readiness rule as [speak]: dropped when the engine is not
     * [SpeechStatus.READY].
     */
    fun speakSample() {
        val tts = textToSpeech ?: return
        if (status != SpeechStatus.READY) return

        // Asked for again: an engine that died once more may be started again.
        restartedAfterLoss = false
        startSample(tts)
    }

    private fun startSample(tts: TextToSpeech) {
        sampleRetriesLeft = SAMPLE_RETRIES
        requestSample(tts)
    }

    /** Speaks the sample under a new id, so a late callback of an earlier one cannot retry it. */
    private fun requestSample(tts: TextToSpeech) {
        val id = SAMPLE_ID_PREFIX + (++sampleCount)
        sampleId = id
        say(tts, cue(GuideKeys.voiceSample), TextToSpeech.QUEUE_FLUSH, id)
    }

    /**
     * Asks again for the sample [utteranceId] when something other than this renderer cut
     * it: TalkBack speaking on the same engine stops it on some engines (Samsung's), and a
     * new request then plays once TalkBack is done.
     */
    private fun sampleCut(utteranceId: String?) {
        if (utteranceId == null || !utteranceId.startsWith(SAMPLE_ID_PREFIX)) return
        mainHandler.post {
            val tts = textToSpeech ?: return@post
            if (utteranceId != sampleId || sampleRetriesLeft <= 0 || status != SpeechStatus.READY) return@post
            sampleRetriesLeft--
            mainHandler.postDelayed({
                if (utteranceId == sampleId && textToSpeech === tts) requestSample(tts)
            }, SAMPLE_RETRY_DELAY_MS)
        }
    }

    /**
     * Every `speak` of this renderer. Anything other than the sample ends the sample's
     * retries, as it replaced the sample on purpose.
     */
    private fun say(tts: TextToSpeech, text: CharSequence, queueMode: Int, id: String): Int {
        if (!id.startsWith(SAMPLE_ID_PREFIX)) sampleId = null
        val params = volumeParams().apply { putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id) }
        val result = tts.speak(text, queueMode, params, id)
        if (result == TextToSpeech.ERROR && tts === textToSpeech && status == SpeechStatus.READY && engineDead(tts)) {
            engineLost(id)
        }
        return result
    }

    /**
     * Speaks [text] verbatim, flushing whatever is playing.
     *
     * The generic counterpart to [speak]'s fixed [SpeechEvent] vocabulary: a caller that
     * already has its own on-screen wording -- [com.sensescan.ui.ImageScanActivity] speaks its outcome text through this, so the screen reads and says
     * exactly the same sentence -- has nowhere else in this class to say it without
     * duplicating that wording as a second, parallel string resource here.
     *
     * Same readiness rule as [speak]: dropped when the engine is not [SpeechStatus.READY].
     */
    fun speakText(text: String) {
        val tts = textToSpeech ?: return
        if (status != SpeechStatus.READY) return

        say(tts, text, TextToSpeech.QUEUE_FLUSH, "generic_text")
    }

    /**
     * Speaks [text] verbatim, queued to play after whatever this renderer is currently
     * saying (see [speakDecodedText] for why [TextToSpeech.QUEUE_ADD] is used here rather
     * than [TextToSpeech.QUEUE_FLUSH]).
     *
     * The queued counterpart to [speakText]: used by
     * [com.sensescan.ui.ScanActivity] to explain a refused Sounds-switch toggle without
     * cutting off the state announcement this screen may already be speaking -- the same
     * reason [speakVibrationOffWarning] and [speakTorchOn] are queued rather than
     * flushed. The caller resolves its own wording (here, the same refusal string
     * [com.sensescan.ui.ChannelSettingsActivity] announces) since that string lives in
     * `:ui-android`, a module this one does not depend on.
     *
     * Same readiness rule as [speak]: dropped when the engine is not [SpeechStatus.READY].
     */
    fun speakTextQueued(text: String) {
        val tts = textToSpeech ?: return
        if (status != SpeechStatus.READY) return

        say(tts, text, TextToSpeech.QUEUE_ADD, "generic_text_queued")
    }

    /**
     * Speaks the details of a result, flushing what is playing unless [queued], and calls
     * [onFinished] on the main thread once these details are no longer playing or waiting: they
     * finished, failed, or were dropped by [stop], a flush from other speech, or [shutdown]. A
     * newer call replaces the callback of an older one, whose end is then ignored.
     *
     * Returns false, and never calls [onFinished], when the engine is not [SpeechStatus.READY].
     */
    fun speakDetails(text: String, queued: Boolean, onFinished: () -> Unit): Boolean {
        val tts = textToSpeech ?: return false
        if (status != SpeechStatus.READY) return false

        val id = "details_reading_${++detailsReadingCount}"
        detailsReadingId = id
        detailsFinished = onFinished
        say(tts, text, if (queued) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH, id)
        return true
    }

    /** Id of the latest [speakDetails] utterance, or null once it ended. Read on the main thread. */
    private var detailsReadingId: String? = null
    private var detailsReadingCount = 0
    private var detailsFinished: (() -> Unit)? = null

    /** Id of the sample being played, or null once something else replaced it. Main thread. */
    private var sampleId: String? = null
    private var sampleCount = 0
    private var sampleRetriesLeft = 0

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) = detailsEnded(utteranceId)

        override fun onStop(utteranceId: String?, interrupted: Boolean) {
            if (interrupted) sampleCut(utteranceId)
            detailsEnded(utteranceId)
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) = onError(utteranceId, TextToSpeech.ERROR)

        override fun onError(utteranceId: String?, errorCode: Int) {
            sampleCut(utteranceId)
            detailsEnded(utteranceId)
        }
    }

    private fun detailsEnded(utteranceId: String?) {
        if (utteranceId == null || !utteranceId.startsWith("details_reading_")) return
        mainHandler.post {
            if (utteranceId != detailsReadingId) return@post
            detailsReadingId = null
            detailsFinished?.invoke()
            detailsFinished = null
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    /** Engines kept bound by [holdEngines]. */
    private val heldEngines = mutableListOf<TextToSpeech>()

    /**
     * Keeps every installed engine bound until [releaseEngines], as the voice list does while
     * it is open: an engine nobody is bound to unloads its voices, and starting it again took
     * 3-5 s on the A21s before the sample played. Once per hold; needs a started engine.
     */
    fun holdEngines() {
        val tts = textToSpeech ?: return
        if (heldEngines.isNotEmpty()) return
        ttsEngines.engines(tts).forEach { info -> heldEngines += ttsEngines.create(appContext, info.name) { } }
    }

    /** Lets the engines held by [holdEngines] go. */
    fun releaseEngines() {
        heldEngines.forEach { it.shutdown() }
        heldEngines.clear()
    }

    /** Stops whatever is currently being spoken. Safe to call when not initialised or init failed. */
    fun stop() {
        sampleId = null
        sampleAfterRestart = false
        textToSpeech?.stop()
    }

    /**
     * Releases the underlying engine. Safe to call when not initialised or init
     * failed, and safe to call more than once. After this, [speak] is a silent no-op
     * and [status] becomes [SpeechStatus.UNAVAILABLE].
     */
    fun shutdown() {
        sampleId = null
        releaseEngines()
        detailsFinished = null
        detailsReadingId = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        status = SpeechStatus.UNAVAILABLE
    }

    private fun cue(key: PhraseKey): String = SenseScanWording.catalog.text(key, language)

    private companion object {
        /** How long [loadAllVoices] waits for another engine to start. */
        const val ENGINE_LIST_TIMEOUT_MS = 5_000L

        /** How often a sample cut by another app is asked for again, and after how long. */
        private const val SAMPLE_RETRIES = 3
        private const val SAMPLE_RETRY_DELAY_MS = 250L
        private const val SAMPLE_ID_PREFIX = "voice_sample_"
    }
}
