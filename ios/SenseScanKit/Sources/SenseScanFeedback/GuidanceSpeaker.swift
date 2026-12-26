import AVFoundation
import SenseScanCore
@_spi(SenseScanApp) import SenseScanLog
import UIKit

/// Speaks what the shared core decides to say.
///
/// With VoiceOver running, phrases go through VoiceOver announcements so the user hears one
/// voice at their own speech rate, and a braille display shows them. Only the camera guidance
/// (`speakGuidance`) uses the app voice instead once the person has chosen one, and an announcement
/// cuts it. Without VoiceOver, the app speaks with `AVSpeechSynthesizer`, as Android's
/// `SpeechRenderer` speaks with its own engine. A state phrase interrupts the previous one, like
/// Android's `QUEUE_FLUSH`: stale guidance is worse than none.
public final class GuidanceSpeaker {
    private let synthesizer = AVSpeechSynthesizer()
    private let completion = UtteranceCompletion()

    private var announcementObserver: NSObjectProtocol?

    private let voiceOverRunning: () -> Bool
    private let post: (NSAttributedString) -> Void
    private let hasChosenVoice: (WordingLanguage) -> Bool
    /// The voice, speed and volume of the app voice, asked for at each phrase.
    private let settings: () -> SpeechSettings
    /// Told each text the app voice is given, for the tests.
    private let onAppVoice: (String) -> Void
    /// Told each time the guidance is cut, for the tests.
    private let onQuiet: () -> Void

    /// `settings` is asked for at each phrase, so a change is heard at once. `voiceName` is the
    /// `identifier` of an `AVSpeechSynthesisVoice`, or nil for the language's default voice.
    public convenience init(settings: @escaping () -> SpeechSettings) {
        self.init(settings: settings,
                  voiceOverRunning: { UIAccessibility.isVoiceOverRunning },
                  post: { UIAccessibility.post(notification: .announcement, argument: $0) },
                  hasChosenVoice: { language in
                      GuidanceSpeaker.chosenVoice(settings().voiceName, language: language) != nil
                  },
                  onAppVoice: { _ in }, onQuiet: {})
    }

    init(settings: @escaping () -> SpeechSettings = { GuidanceSpeaker.normalSettings },
         voiceOverRunning: @escaping () -> Bool, post: @escaping (NSAttributedString) -> Void,
         hasChosenVoice: @escaping (WordingLanguage) -> Bool, onAppVoice: @escaping (String) -> Void,
         onQuiet: @escaping () -> Void) {
        self.settings = settings
        self.voiceOverRunning = voiceOverRunning
        self.post = post
        self.hasChosenVoice = hasChosenVoice
        self.onAppVoice = onAppVoice
        self.onQuiet = onQuiet
        synthesizer.delegate = completion
        // Whether VoiceOver said each announcement or dropped it; only lengths are
        // logged, never the text, which can hold personal data.
        announcementObserver = NotificationCenter.default.addObserver(
            forName: UIAccessibility.announcementDidFinishNotification, object: nil, queue: .main
        ) { [weak self] note in
            let said = note.userInfo?[UIAccessibility.announcementWasSuccessfulUserInfoKey] as? Bool
            let text = note.userInfo?[UIAccessibility.announcementStringValueUserInfoKey] as? String
            DiagnosticLog.log.notice("announce finished ok=\(said.map { String($0) } ?? "nil", privacy: .public) len=\(text?.count ?? -1, privacy: .public)")
            self?.announcementFinished(text, said: said ?? false)
        }
    }

    /// The default voice at normal speed and full volume.
    static let normalSettings = SpeechSettings(
        voiceName: nil, rateHundredths: SpeechSettings.companion.MIN_RATE_HUNDREDTHS,
        volumeTenths: SpeechSettings.companion.MAX_VOLUME_TENTHS, voiceEngine: nil)

    /// The announcement being repeated until VoiceOver says it, how many times it was posted, and
    /// what runs once it was said or given up.
    private var untilSaid: (text: String, attempt: Int, onEnd: (@MainActor () -> Void)?)?

    /// The automatic details: VoiceOver drops an announcement posted while it reads the
    /// focused result, so after the control's feedback it is posted again every half second until
    /// VoiceOver says it, at most AnnouncementRetry.maxAttempts times. The app voice queues it.
    @_spi(SenseScanApp) public func speakUntilSaid(_ text: String, language: WordingLanguage, onAppVoiceDone: @escaping @MainActor () -> Void) {
        guard voiceOverRunning() else {
            readAloud(text, language: language, queued: true, onDone: onAppVoiceDone)
            return
        }
        untilSaid = (text, 1, nil)
        DispatchQueue.main.asyncAfter(deadline: .now() + GuidanceSpeaker.controlFeedbackDelay) { [weak self] in
            guard let self, self.untilSaid?.text == text else { return }
            self.announce(text, queued: true)
        }
    }

    /// A camera notice (the opening hint, «Todavía no encuentro ningún código…», the zoom): with
    /// VoiceOver it is posted at once and again every half second until VoiceOver says it, since
    /// VoiceOver drops it while it reads the screen; the app voice queues it.
    /// `onEnd` runs once VoiceOver said it or the reposts gave up, or once the app voice finished
    /// or was stopped; a later phrase or `stop()` drops it with VoiceOver.
    public func noticeUntilSaid(_ text: String, language: WordingLanguage, onEnd: (@MainActor () -> Void)? = nil) {
        guard voiceOverRunning() else {
            if let onEnd {
                readAloud(text, language: language, queued: true, onDone: onEnd)
            } else {
                speakWithAppVoice(text, language: language, queued: true)
            }
            return
        }
        untilSaid = (text, 1, onEnd)
        announce(text, queued: true)
    }

    /// Whether a phrase drops the notice still being posted again: a state phrase interrupts,
    /// so the notice is stale; a queued phrase leaves it.
    @_spi(SenseScanApp) public static func cancelsPendingRepost(queued: Bool) -> Bool { !queued }

    private func announcementFinished(_ text: String?, said: Bool) {
        guard let pending = untilSaid, pending.text == text else { return }
        guard !AnnouncementRetry.ends(said: said, attempt: pending.attempt) else {
            untilSaid = nil
            if let onEnd = pending.onEnd { Task { @MainActor in onEnd() } }
            return
        }
        untilSaid = (pending.text, pending.attempt + 1, pending.onEnd)
        DispatchQueue.main.asyncAfter(deadline: .now() + AnnouncementRetry.interval) { [weak self] in
            // A new scan or a stop in the meantime cancels it.
            guard let self, self.untilSaid?.text == pending.text else { return }
            self.announce(pending.text, queued: true)
        }
    }

    deinit {
        announcementObserver.map(NotificationCenter.default.removeObserver)
    }

    /// `queued` waits for the current phrase instead of cutting it, as Android's `QUEUE_ADD` does
    /// for direction words and the no-code hint.
    public func speak(_ text: String, language: WordingLanguage, queued: Bool = false) {
        if GuidanceSpeaker.cancelsPendingRepost(queued: queued) { untilSaid = nil }
        if voiceOverRunning() {
            announce(text, queued: queued)
        } else {
            speakWithAppVoice(text, language: language, queued: queued)
        }
    }

    /// Whether the app voice says the camera guidance: without VoiceOver always, and with it once
    /// the person chose a voice, as Android's app voice beside TalkBack.
    public func guidesWithAppVoice(language: WordingLanguage) -> Bool {
        !voiceOverRunning() || hasChosenVoice(language)
    }

    /// A phrase of the camera guidance, such as «Izquierda» or «Centrado».
    public func speakGuidance(_ text: String, language: WordingLanguage, queued: Bool = false) {
        guard guidesWithAppVoice(language: language) else {
            speak(text, language: language, queued: queued)
            return
        }
        if GuidanceSpeaker.cancelsPendingRepost(queued: queued) { untilSaid = nil }
        speakWithAppVoice(text, language: language, queued: queued)
        appVoiceGuides = true
    }

    /// The phrase of `event`; false when it is left to VoiceOver, which reads the result of a code
    /// read. A chosen voice still guiding is cut then, so it does not talk over the result.
    @_spi(SenseScanApp) public func speakGuidance(_ text: String, for event: SpeechEvent, language: WordingLanguage) -> Bool {
        guard GuidanceSpeaker.speaksEvent(event, voiceOverRunning: voiceOverRunning()) else {
            quietGuidance()
            return false
        }
        speakGuidance(text, language: language)
        return true
    }

    /// Whether the app says `event`. «Escaneado» alone only without VoiceOver: with it, the
    /// focus reads the result line «Escaneado: <result>.» as one element.
    @_spi(SenseScanApp) public static func speaksEvent(_ event: SpeechEvent, voiceOverRunning: Bool) -> Bool {
        event != .codeDecoded || !voiceOverRunning
    }

    /// Whether the last thing given to the app voice was guidance, not a sample or the details.
    private var appVoiceGuides = false

    /// Cuts the guidance the app voice may still be saying; the details read aloud go on.
    private func quietGuidance() {
        guard appVoiceGuides else { return }
        appVoiceGuides = false
        onQuiet()
        synthesizer.stopSpeaking(at: .immediate)
    }

    /// How long a notice answering a control waits, so VoiceOver first says the control's own
    /// state (a refusal posted at the tap was cut by it).
    @_spi(SenseScanApp) public static let controlFeedbackDelay: TimeInterval = 0.5

    /// A notice answering a control just used, such as a refused switch. With VoiceOver it waits
    /// for the control's feedback and then queues behind it; the app voice says it at once.
    public func speakAfterControl(_ text: String, language: WordingLanguage) {
        guard voiceOverRunning() else {
            speakWithAppVoice(text, language: language, queued: false)
            return
        }
        // Held strongly for the short wait: a screen closed right after the tap must not drop it.
        DispatchQueue.main.asyncAfter(deadline: .now() + GuidanceSpeaker.controlFeedbackDelay) { [self] in
            announce(text, queued: true)
        }
    }

    /// A progress line, such as «Leyendo página 3 de 7», that replaces the one before instead of
    /// waiting behind it: an announcement that interrupts with VoiceOver, else the app voice.
    @_spi(SenseScanApp) public func sayProgress(_ text: String, language: WordingLanguage) {
        if voiceOverRunning() {
            announce(text, queued: false)
        } else {
            speakWithAppVoice(text, language: language, queued: false)
        }
    }

    /// Stops the app voice and drops a notice not said yet. The audio session is kept: see
    /// `AudioSessionSetup.deactivate()`.
    public func stop() {
        untilSaid = nil
        sampleWait += 1
        synthesizer.stopSpeaking(at: .immediate)
    }

    /// Reads `text` in the app voice whether or not VoiceOver runs, cutting what it was saying,
    /// and calls `onDone` once that utterance finishes or is stopped. For «Leer detalles»,
    /// whose button reads «Detener lectura» until then.
    public func readAloud(_ text: String, language: WordingLanguage, queued: Bool = false,
                          onDone: @escaping @MainActor () -> Void) {
        let utterance = speakWithAppVoice(text, language: language, queued: queued)
        completion.watch(utterance, onDone: onDone)
    }

    private func announce(_ text: String, queued: Bool) {
        quietGuidance()
        // false interrupts what VoiceOver is saying; true waits behind it.
        let attributed = NSAttributedString(
            string: text,
            attributes: [.accessibilitySpeechQueueAnnouncement: queued]
        )
        DiagnosticLog.log.notice("announce posted queued=\(queued, privacy: .public) len=\(text.count, privacy: .public)")
        post(attributed)
    }

    @discardableResult
    private func speakWithAppVoice(_ text: String, language: WordingLanguage, queued: Bool,
                                   speech custom: SpeechSettings? = nil) -> AVSpeechUtterance {
        let speech = custom ?? settings()
        onAppVoice(text)
        appVoiceGuides = false
        AudioSessionSetup.activate()
        if !queued && synthesizer.isSpeaking {
            synthesizer.stopSpeaking(at: .immediate)
        }
        let utterance = AVSpeechUtterance(string: text)
        // The voice, speed and volume chosen in «Configuración»; VoiceOver keeps its own.
        // `voiceName` holds the voice's identifier, under Android's key name; one no longer
        // installed, or of another language (Android), falls back to the language's voice.
        utterance.voice = GuidanceSpeaker.chosenVoice(speech.voiceName, language: language)
            ?? GuidanceSpeaker.voice(for: language)
        utterance.rate = GuidanceSpeaker.utteranceRate(speech.rate)
        utterance.volume = speech.volume
        synthesizer.speak(utterance)
        return utterance
    }

    /// The voice stored as `identifier`, or nil when there is none, it is no longer installed or it
    /// speaks another language.
    @_spi(SenseScanApp) public static func chosenVoice(_ identifier: String?, language: WordingLanguage) -> AVSpeechSynthesisVoice? {
        identifier.flatMap(AVSpeechSynthesisVoice.init(identifier:))
            .flatMap { speaks($0.language, appLanguage: code(language)) ? $0 : nil }
    }

    /// The voices installed on this iPhone that speak `language`.
    public static func installedVoices(for language: WordingLanguage) -> [AVSpeechSynthesisVoice] {
        installedVoices().filter { speaks($0.language, appLanguage: code(language)) }
    }

    /// Every installed voice, without the novelty voices (iOS 17), which are effects rather than
    /// voices to read with.
    @_spi(SenseScanApp) public static func installedVoices() -> [AVSpeechSynthesisVoice] {
        AVSpeechSynthesisVoice.speechVoices().filter { voice in
            if #available(iOS 17.0, *) { return !voice.voiceTraits.contains(.isNoveltyVoice) }
            return true
        }
    }

    /// The language code voices are matched against: «es» or «en».
    @_spi(SenseScanApp) public static func code(_ language: WordingLanguage) -> String {
        language == .spanish ? "es" : "en"
    }

    /// Whether a voice's BCP 47 language («es-MX») speaks the app's language («es»).
    @_spi(SenseScanApp) public static func speaks(_ voiceLanguage: String, appLanguage: String) -> Bool {
        voiceLanguage.lowercased().hasPrefix(appLanguage.lowercased())
    }

    /// Counts the samples, so one VoiceOver has not said yet is dropped by the next or by `stop()`.
    private var sampleWait = 0

    /// Android's speakSample: the sample phrase in the voice that says the guidance, cutting what
    /// it was saying, so a new speed or volume can be heard at once.
    public func speakSample(language: WordingLanguage) {
        speakSample(language: language, voice: settings().voiceName)
    }

    /// The sample in `voice` (nil: the system default) with the saved speed and volume, without
    /// saving it: the preview of «Elegir voz». With VoiceOver on, the system default is VoiceOver's
    /// own voice, so VoiceOver says it, as it says the guidance of a voice that is gone.
    @_spi(SenseScanApp) public func speakSample(language: WordingLanguage, voice: String?) {
        let text = GuidancePhrase.text(GuideKeys.shared.voiceSample, language: language)
        sampleWait += 1
        guard GuidanceSpeaker.chosenVoice(voice, language: language) != nil || !voiceOverRunning() else {
            synthesizer.stopSpeaking(at: .immediate)
            let wait = sampleWait
            DispatchQueue.main.asyncAfter(deadline: .now() + GuidanceSpeaker.controlFeedbackDelay) { [weak self] in
                guard let self, self.sampleWait == wait else { return }
                self.announce(text, queued: true)
            }
            return
        }
        speakWithAppVoice(text, language: language, queued: false,
                          speech: settings().withVoice(name: voice, engine: nil))
    }

    /// Android's speed (1x to 5x) on iOS's rate scale: 1x is iOS's default rate and 5x its
    /// maximum, in even steps. Assumption to confirm on the device: the steps sound as Android's.
    static func utteranceRate(_ rate: Float) -> Float {
        let fraction = min(max((rate - 1) / 4, 0), 1)
        return AVSpeechUtteranceDefaultSpeechRate
            + (AVSpeechUtteranceMaximumSpeechRate - AVSpeechUtteranceDefaultSpeechRate) * fraction
    }


    /// The device's preferred voice when it speaks the wording language, otherwise a default
    /// voice for that language. Keeping the user's own regional voice avoids switching accents.
    private static func voice(for language: WordingLanguage) -> AVSpeechSynthesisVoice? {
        let code = GuidanceSpeaker.code(language)
        if let preferred = Locale.preferredLanguages.first,
           preferred.lowercased().hasPrefix(code),
           let voice = AVSpeechSynthesisVoice(language: preferred) {
            return voice
        }
        return AVSpeechSynthesisVoice(language: code == "es" ? "es-MX" : "en-US")
    }
}

/// Tells one watched utterance's owner when it ends, finished or stopped. Any other utterance
/// (guidance phrases) passes unnoticed.
private final class UtteranceCompletion: NSObject, AVSpeechSynthesizerDelegate {
    private let lock = NSLock()
    private var watched: AVSpeechUtterance?
    private var onDone: (@MainActor () -> Void)?

    func watch(_ utterance: AVSpeechUtterance, onDone: @escaping @MainActor () -> Void) {
        // Replaces any earlier watch: its owner only starts a reading once the last one ended.
        lock.lock()
        watched = utterance
        self.onDone = onDone
        lock.unlock()
    }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        end(utterance)
    }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didCancel utterance: AVSpeechUtterance) {
        end(utterance)
    }

    private func end(_ utterance: AVSpeechUtterance) {
        lock.lock()
        guard utterance === watched, let done = onDone else {
            lock.unlock()
            return
        }
        watched = nil
        onDone = nil
        lock.unlock()
        Task { @MainActor in done() }
    }
}

/// How a dropped announcement is posted again: every half second, at most twenty
/// times in all, so ten seconds of result reading are covered.
@_spi(SenseScanApp) public enum AnnouncementRetry {
    public static let maxAttempts = 20
    public static let interval: TimeInterval = 0.5

    /// Whether to post again after the `attempt`-th post (from 1) finished, said or dropped.
    static func retries(said: Bool, attempt: Int) -> Bool {
        !said && attempt < maxAttempts
    }

    /// Whether the notice is over after the `attempt`-th post: said, or given up.
    static func ends(said: Bool, attempt: Int) -> Bool {
        !retries(said: said, attempt: attempt)
    }
}
